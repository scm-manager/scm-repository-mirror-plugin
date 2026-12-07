/*
 * Copyright (c) 2020 - present Cloudogu GmbH
 *
 * This program is free software: you can redistribute it and/or modify it under
 * the terms of the GNU Affero General Public License as published by the Free
 * Software Foundation, version 3.
 *
 * This program is distributed in the hope that it will be useful, but WITHOUT
 * ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS
 * FOR A PARTICULAR PURPOSE. See the GNU Affero General Public License for more
 * details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program. If not, see https://www.gnu.org/licenses/.
 */

package com.cloudogu.scm.mirror;

import com.google.common.annotations.VisibleForTesting;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import lombok.extern.slf4j.Slf4j;
import sonia.scm.event.ScmEventBus;
import sonia.scm.metrics.Metrics;
import sonia.scm.notifications.Notification;
import sonia.scm.notifications.NotificationSender;
import sonia.scm.notifications.Type;
import sonia.scm.repository.Repository;
import sonia.scm.repository.api.MirrorCommandBuilder;
import sonia.scm.repository.api.MirrorCommandResult;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

import static com.cloudogu.scm.mirror.MirrorStatus.Result.FAILED;
import static com.cloudogu.scm.mirror.MirrorStatus.Result.FAILED_UPDATES;
import static com.cloudogu.scm.mirror.MirrorStatus.Result.SUCCESS;
import static java.util.Collections.singletonList;

@Slf4j
@Singleton
@SuppressWarnings("UnstableApiUsage")
class MirrorWorker {

  private final MirrorMetrics metrics;
  private final ScheduledExecutorService scheduler;
  private final ExecutorService syncExecutor;
  private final MirrorStatusStore statusStore;
  private final NotificationSender notificationSender;
  private final ScmEventBus eventBus;
  private final MirrorCommandCaller mirrorCommandCaller;
  private final TaskDecoratorFactory taskDecoratorFactory;

  private final ConcurrentMap<String, MirrorProgressTracker> runningSynchronizations = new ConcurrentHashMap<>();

  @Inject
  MirrorWorker(MeterRegistry registry,
               MirrorStatusStore statusStore,
               NotificationSender notificationSender,
               ScmEventBus eventBus,
               MirrorCommandCaller mirrorCommandCaller,
               TaskDecoratorFactory taskDecoratorFactory) {
    this(registry, Executors.newScheduledThreadPool(2), Executors.newCachedThreadPool(), statusStore, notificationSender, eventBus, mirrorCommandCaller, taskDecoratorFactory);
  }

  @VisibleForTesting
  MirrorWorker(MeterRegistry registry,
               ScheduledExecutorService scheduler,
               ExecutorService syncExecutor,
               MirrorStatusStore statusStore,
               NotificationSender notificationSender,
               ScmEventBus eventBus,
               MirrorCommandCaller mirrorCommandCaller,
               TaskDecoratorFactory taskDecoratorFactory) {
    this.metrics = new MirrorMetrics(registry);
    this.scheduler = scheduler;
    this.syncExecutor = syncExecutor;
    this.statusStore = statusStore;
    this.notificationSender = notificationSender;
    this.eventBus = eventBus;
    this.mirrorCommandCaller = mirrorCommandCaller;
    this.taskDecoratorFactory = taskDecoratorFactory;
    Metrics.executor(registry, syncExecutor, "mirror", "cached");
  }

  void configured(Repository repository, MirrorConfiguration configuration) {
    synchronized (metrics) {
      metrics.configure(repository, configuration, statusStore.getStatus(repository));
    }
  }

  void renamed(Repository repository) {
    metrics.rename(repository);
  }

  void removed(Repository repository, boolean clearStatus) {
    synchronized (metrics) {
      metrics.remove(repository);
      if (clearStatus) {
        statusStore.remove(repository);
      }
    }
  }

  void startInitialSync(Repository repository, MirrorConfiguration configuration) {
    MirrorMetrics.State state = metrics.state(repository);
    taskDecoratorFactory.decorate(() -> {
      synchronized (metrics) {
        // don't publish state for stale mirror run
        if (metrics.state(repository) == state) {
          MirrorStatus initial = MirrorStatus.initialStatus();
          statusStore.setStatus(repository, initial);
          if (state != null) {
            state.saved(initial);
          }
        }
      }
    }).run();
    log.debug("enqueuing initial sync for mirror {} from url {}", repository, configuration.getUrl());
    startAsynchronously(repository, configuration, state, "initial", MirrorCommandBuilder::initialCall);
  }

  void startUpdate(Repository repository, MirrorConfiguration configuration, boolean reloadLfs) {
    log.debug("enqueuing update for mirror {} from url {}", repository, configuration.getUrl());
    startAsynchronously(repository, configuration, metrics.state(repository), "manual", mirrorCommandBuilder -> {
      if (reloadLfs) {
        mirrorCommandBuilder.setIgnoreLfs(false);
      }
      mirrorCommandBuilder.setReloadLfs(reloadLfs);
      return mirrorCommandBuilder.update();
    });
  }

  MirrorProgress getProgress(Repository repository) {
    MirrorProgressTracker progressTracker = runningSynchronizations.get(repository.getId());
    if (progressTracker == null) {
      return MirrorProgress.idle();
    }
    return progressTracker.getProgress();
  }


  CancelableSchedule scheduleUpdate(Repository repository, MirrorConfiguration configuration, int delay) {
    log.debug("scheduling update for mirror {} from url {} in {} minutes every {} minutes", repository, configuration.getUrl(), delay, configuration.getSynchronizationPeriod());
    MirrorMetrics.State state = metrics.state(repository);
    ScheduledFuture<?> scheduledFuture =
      scheduler.scheduleAtFixedRate(
        () -> startAsynchronously(repository, configuration, state, "scheduled", MirrorCommandBuilder::update),
        delay,
        configuration.getSynchronizationPeriod(),
        TimeUnit.MINUTES);
    return () -> {
      log.debug("cancelling schedule for repository {}", repository);
      scheduledFuture.cancel(false);
    };
  }

  private void startAsynchronously(Repository repository, MirrorConfiguration configuration, MirrorMetrics.State state,
                                   String trigger, Function<MirrorCommandBuilder, MirrorCommandResult> callback) {
    metrics.pending(repository, 1);
    try {
      syncExecutor.submit(() -> {
        metrics.pending(repository, -1);
        taskDecoratorFactory.decorate(() -> startSynchronously(repository, configuration, state, trigger, callback)).run();
      });
    } catch (java.util.concurrent.RejectedExecutionException e) {
      metrics.pending(repository, -1);
      throw e;
    }
  }

  private void startSynchronously(Repository repository, MirrorConfiguration configuration, MirrorMetrics.State state,
                                  String trigger, Function<MirrorCommandBuilder, MirrorCommandResult> callback) {
    log.debug("running sync for mirror {}", repository);
    MirrorProgressTracker progressTracker = new MirrorProgressTracker(repository);
    if (runningSynchronizations.putIfAbsent(repository.getId(), progressTracker) == null) {
      Instant startTime = Instant.now();
      long startNanos = System.nanoTime();
      metrics.running(repository, 1);
      try {
        MirrorCommandResult result;
        MirrorStatus.Result outcome;
        try {
          var response = mirrorCommandCaller.call(repository, configuration, progressTracker, callback);
          result = response.getResultFromCallback();
          outcome = getFor(result.getResult(), response.getAppliedFilter());
        } catch (Exception e) {
          log.warn("got exception while syncing {}", repository, e);
          result = new MirrorCommandResult(MirrorCommandResult.ResultType.FAILED, singletonList(e.getMessage()),
            Duration.ZERO, null, sonia.scm.repository.api.MirrorFailureReason.from(e));
          outcome = FAILED;
        }
        MirrorStatus status = MirrorStatus.create(outcome, startTime);
        long duration = System.nanoTime() - startNanos;
        synchronized (metrics) {
          if (metrics.state(repository) != state) {
            return;
          }
          if (state != null) {
            state.completed(outcome, trigger, result.getFailureReason(), duration);
          }
        }
        try {
          eventBus.post(new MirrorSyncEvent(repository, result, status));
          sendNotificationWhenChanged(repository, configuration, outcome);
        } finally {
          synchronized (metrics) {
            if (metrics.state(repository) == state) {
              statusStore.setStatus(repository, status);
              if (state != null) {
                state.saved(status);
              }
            }
          }
        }
      } finally {
        metrics.running(repository, -1);
        runningSynchronizations.remove(repository.getId(), progressTracker);
      }
    } else {
      log.debug("skipping sync for mirror {}; other sync still running", repository);
    }
  }

  static MirrorStatus.Result getFor(MirrorCommandResult.ResultType type, ConfigurableFilter appliedFilter) {
    switch (type) {
      case OK:
        return SUCCESS;
      case FAILED:
        return FAILED;
      case REJECTED_UPDATES:
        return checkFilter(appliedFilter);
      default:
        log.warn("got unknown return type: {}", type);
        // If we do not know the result, we better prepare for the worst
        return FAILED;
    }
  }

  private static MirrorStatus.Result checkFilter(ConfigurableFilter appliedFilter) {
    if (appliedFilter.hadIssues()) {
      return FAILED_UPDATES;
    } else {
      return SUCCESS;
    }
  }

  private void sendNotificationWhenChanged(Repository repository, MirrorConfiguration configuration, MirrorStatus.Result status) {
    if (getLatestStatus(repository) != status) {
      sendNotifications(repository, configuration, status.getNotificationType(), status.getNotificationKey());
    }
  }

  private void sendNotifications(Repository repository, MirrorConfiguration configuration, Type type, String mirrorUpdatesRejected) {
    for (String user : configuration.getManagingUsers()) {
      notificationSender.send(buildNotification(repository, type, mirrorUpdatesRejected), user);
    }
  }

  private Notification buildNotification(Repository repository, Type error, String mirrorFailed) {
    return new Notification(error, "/repo/" + repository.getNamespaceAndName() + "/mirror-logs", mirrorFailed);
  }

  private MirrorStatus.Result getLatestStatus(Repository repository) {
    MirrorStatus status = statusStore.getStatus(repository);
    if (status == null) {
      return null;
    } else {
      return status.getResult();
    }
  }


  interface CancelableSchedule {
    void cancel();
  }
}
