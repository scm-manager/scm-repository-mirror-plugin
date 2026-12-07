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

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.Meter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Tags;
import io.micrometer.core.instrument.Timer;
import sonia.scm.repository.Repository;
import sonia.scm.repository.api.MirrorFailureReason;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.LongStream;

import static sonia.scm.repository.spi.MirrorCommand.METRICS_PREFIX;
import static sonia.scm.repository.spi.MirrorCommand.metricsRepositoryTags;

final class MirrorMetrics {

  private static final String REPOSITORY_TYPE = "repository_type";
  private static final Duration[] BUCKETS = LongStream.of(
    1, 5, 10, 30, 60, 120, 300, 600, 1800, 3600, 7200, 14400
  ).mapToObj(Duration::ofSeconds).toArray(Duration[]::new);

  private final MeterRegistry registry;
  private final Map<String, State> mirrors = new HashMap<>();
  private final Map<String, AtomicInteger> repositories = new HashMap<>();
  private final Map<String, AtomicInteger> pending = new HashMap<>();
  private final Map<String, AtomicInteger> running = new HashMap<>();

  MirrorMetrics(MeterRegistry registry) {
    this.registry = registry;
    for (String type : new String[]{"git", "svn"}) {
      repositories.put(type, gauge("repositories", type));
      pending.put(type, gauge("pending", type));
      running.put(type, gauge("running", type));
    }
  }

  private AtomicInteger gauge(String name, String type) {
    AtomicInteger value = new AtomicInteger();
    Gauge.builder(METRICS_PREFIX + name, value, AtomicInteger::get).tag(REPOSITORY_TYPE, type).register(registry);
    return value;
  }

  synchronized void configure(Repository repo, MirrorConfiguration config, MirrorStatus status) {
    if (!repositories.containsKey(repo.getType())) {
      return;
    }
    State state = mirrors.computeIfAbsent(repo.getId(), _ -> {
      repositories.get(repo.getType()).incrementAndGet();
      return new State(repo);
    });
    state.interval = config.getSynchronizationPeriod() == null ? 0 : TimeUnit.MINUTES.toSeconds(config.getSynchronizationPeriod());
    state.status = status;
    state.registerGauges();
  }

  synchronized State state(Repository repo) {
    return mirrors.get(repo.getId());
  }

  synchronized void rename(Repository repo) {
    State state = state(repo);
    if (state != null && !state.repo.getNamespaceAndName().equals(repo.getNamespaceAndName())) {
      state.clear();
      state.repo = repo;
      state.registerGauges();
    }
  }

  synchronized void remove(Repository repo) {
    State state = mirrors.remove(repo.getId());
    if (state != null) {
      state.clear();
      repositories.get(repo.getType()).decrementAndGet();
    }
  }

  void pending(Repository repo, int delta) {
    adjust(pending, repo, delta);
  }

  void running(Repository repo, int delta) {
    adjust(running, repo, delta);
  }

  private void adjust(Map<String, AtomicInteger> counts, Repository repo, int delta) {
    AtomicInteger value = counts.get(repo.getType());
    if (value != null) {
      value.addAndGet(delta);
    }
  }

  final class State {
    private Repository repo;
    private final Map<String, GaugeValue> gauges = new HashMap<>();
    private long interval;
    private MirrorStatus status;
    private final Set<Meter> meters = new HashSet<>();

    State(Repository repo) {
      this.repo = repo;
    }

    void saved(MirrorStatus updated) {
      status = updated;
      registerGauges();
    }

    private void registerGauges() {
      setGauge("interval.seconds", interval);
      setGauge("last.result", status == null || status.getResult() == null ? Double.NaN : code(status.getResult()));
      setGauge("last.completion.timestamp.seconds", seconds(status == null ? null : status.getEnded()));
      setGauge("last.success.timestamp.seconds", seconds(status == null ? null : status.getLastSuccess()));
    }

    private void setGauge(String name, double value) {
      if (Double.isNaN(value)) {
        GaugeValue previous = gauges.remove(name);
        if (previous != null) {
          registry.remove(previous.meter);
        }
      } else {
        GaugeValue gauge = gauges.computeIfAbsent(name, key -> new GaugeValue(key, value, metricsRepositoryTags(repo)));
        gauge.value = value;
      }
    }

    void completed(MirrorStatus.Result result, String trigger, MirrorFailureReason reason, long nanos) {
      String outcome = switch (result) {
        case SUCCESS -> "success";
        case FAILED_UPDATES -> "warning";
        case FAILED -> "failure";
        default -> throw new IllegalArgumentException("Expected completed mirror status");
      };
      Tags labels = metricsRepositoryTags(repo).and("result", outcome, "trigger", trigger);
      Counter counter = registry.counter(METRICS_PREFIX, labels);
      meters.add(counter);
      counter.increment();
      Timer timer = Timer.builder(METRICS_PREFIX + "duration").tags(labels).serviceLevelObjectives(BUCKETS).register(registry);
      meters.add(timer);
      timer.record(nanos, TimeUnit.NANOSECONDS);
      if (result == MirrorStatus.Result.FAILED) {
        Counter failures = registry.counter(
          METRICS_PREFIX + "failures",
          metricsRepositoryTags(repo).and("reason", reason.name().toLowerCase(Locale.ROOT))
        );
        meters.add(failures);
        failures.increment();
      }
    }

    private void clear() {
      meters.forEach(registry::remove);
      meters.clear();
      gauges.values().forEach(gauge -> registry.remove(gauge.meter));
      gauges.clear();
    }
  }

  private final class GaugeValue {
    private volatile double value;
    private final Gauge meter;

    GaugeValue(String name, double value, Tags labels) {
      this.value = value;
      this.meter = Gauge.builder(METRICS_PREFIX + name, this, holder -> holder.value).tags(labels).register(registry);
    }
  }

  private static int code(MirrorStatus.Result result) {
    return switch (result) {
      case NOT_YET_RUN -> 0;
      case SUCCESS -> 1;
      case FAILED_UPDATES -> 2;
      case FAILED -> 3;
    };
  }

  private static double seconds(Instant time) {
    return time == null ? Double.NaN : time.getEpochSecond() + time.getNano() / 1e9;
  }
}
