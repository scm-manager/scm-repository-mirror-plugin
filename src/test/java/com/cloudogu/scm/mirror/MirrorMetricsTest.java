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

import io.micrometer.prometheus.PrometheusConfig;
import io.micrometer.prometheus.PrometheusMeterRegistry;
import org.junit.jupiter.api.Test;
import sonia.scm.repository.Repository;
import sonia.scm.repository.RepositoryTestData;
import sonia.scm.repository.api.MirrorFailureReason;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class MirrorMetricsTest {
  @Test
  void exportsCurrentMirrorAndDiscardsItsOldSeries() {
    PrometheusMeterRegistry registry = new PrometheusMeterRegistry(PrometheusConfig.DEFAULT);
    MirrorMetrics metrics = new MirrorMetrics(registry);
    Repository repo = RepositoryTestData.createHeartOfGold();
    repo.setType("git");
    MirrorConfiguration config = new MirrorConfiguration();
    metrics.configure(repo, config, MirrorStatus.initialStatus());
    MirrorMetrics.State state = metrics.state(repo);
    state.completed(MirrorStatus.Result.FAILED, "scheduled", MirrorFailureReason.AUTHENTICATION, 1000);
    state.saved(MirrorStatus.create(MirrorStatus.Result.FAILED, Instant.EPOCH));
    assertThat(registry.scrape()).contains("scm_repository_mirror_sync_total", "scm_repository_mirror_sync_duration_seconds_bucket",
      "reason=\"authentication\"", "scm_repository_mirror_sync_last_result",
      "repository_namespace=\"" + repo.getNamespace() + "\"", "repository_name=\"" + repo.getName() + "\"", "repository_type=\"git\"")
      .doesNotContain("repository_id=", "last_success_timestamp");
    assertThat(registry.get("scm.repository.mirror.sync.last.result").gauge().value()).isEqualTo(3);
    state.saved(MirrorStatus.create(MirrorStatus.Result.FAILED_UPDATES, Instant.EPOCH));
    assertThat(registry.get("scm.repository.mirror.sync.last.result").gauge().value()).isEqualTo(2);
    assertThat(registry.get("scm.repository.mirror.sync.repositories").tag("repository_type", "git").gauge().value()).isEqualTo(1);
    assertThat(registry.get("scm.repository.mirror.sync.interval.seconds").gauge().value()).isZero();
    config.setSynchronizationPeriod(5);
    metrics.configure(repo, config, MirrorStatus.create(MirrorStatus.Result.SUCCESS, Instant.EPOCH));
    assertThat(registry.get("scm.repository.mirror.sync.interval.seconds").gauge().value()).isEqualTo(300);
    Repository renamed = repo.clone();
    renamed.setName("renamed-mirror");
    metrics.rename(renamed);
    assertThat(registry.scrape()).contains("repository_name=\"renamed-mirror\"").doesNotContain("repository_name=\"" + repo.getName() + "\"");
    state.completed(MirrorStatus.Result.SUCCESS, "manual", MirrorFailureReason.UNKNOWN, 1000);
    metrics.remove(renamed);
    assertThat(registry.scrape()).doesNotContain("renamed-mirror");
  }
}
