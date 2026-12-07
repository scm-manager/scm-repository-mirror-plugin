---
title: Metrics
---

# Repository mirror metrics

Install the Prometheus Metrics plugin and scrape `/api/v2/metrics/prometheus` with the global `metrics:read` permission.
The following names use the prefix `scm_repository_mirror_`. All series carry `repository_type` (git or svn). Repository
series also carry `repository_namespace` and `repository_name`. Monitoring readers and alert recipients can therefore
see internal project names.

| Name                                     | Kind and scope                            | Observation                                           |
|------------------------------------------|-------------------------------------------|-------------------------------------------------------|
| `sync_repositories`                      | Gauge per type                            | Current configured mirrors, including manual mirrors  |
| `sync_total`                             | Counter per repository, result, trigger   | Completed attempts, including no-op successes         |
| `sync_failures_total`                    | Counter per repository, reason            | One primary cause per failed attempt                  |
| `sync_duration_seconds`                  | Histogram per repository, result, trigger | Execution time excluding queue time and notifications |
| `sync_last_success_timestamp_seconds`    | Gauge per repository                      | Last fully successful completion                      |
| `sync_interval_seconds`                  | Gauge per repository                      | Configured period, zero for manual mirrors            |
| `sync_running`                           | Gauge per type                            | Attempts executing                                    |
| `sync_pending`                           | Gauge per type                            | Submitted tasks awaiting execution or discard         |
| `sync_last_completion_timestamp_seconds` | Gauge per repository                      | Last persisted completion                             |
| `sync_last_result`                       | Gauge per repository                      | 0 before first run, 1 success, 2 warning, 3 failure   |

For `sync_total` and `sync_duration_seconds` the results as tags are `success`, `warning` and `failure`. Triggers are
`initial`, `manual` and `scheduled`. An internal SVN initialization fallback belongs to its originating attempt.
Failures use a bounded cause: `authentication`, `authorization`, `connection`, `timeout`, `tls`, `remote_not_found`, `storage`,
`internal`, `cancelled` or `unknown`. Attribution depends on typed backend evidence. An interrupted process has no inferred
outcome. Ordinary filter exclusions follow the existing mirror status, as does the manual Git LFS reload path.

Counters and histograms restart with the process. Histogram bucket boundaries in seconds are 1, 5, 10, 30, 60, 120, 300,
600, 1800, 3600, 7200 and 14400. Rate and percentile queries require sufficient scrape samples. Each observed
combination of repository, result and trigger has its own histogram. Timestamps are Unix seconds. Unknown values are
omitted. Upgrades recover a previous success from a stored successful completion. Following a persistence failure the
status gauges retain the last stored values. The elapsed time since success measures freshness of the check and cannot
establish source lag.

Core counters cover every Core mirror command and restart with the process. Git reports confirmed destination changes in
`sync_refs_updated_total` and `sync_refs_deleted_total`. Changed refs excluded by policy increment
`sync_refs_rejected_total` with a reason. SVN reports observed imported revisions in `sync_revisions_imported_total`.
Git LFS reports completed downloads and payload bytes in `sync_lfs_objects_total` and
`sync_lfs_transferred_bytes_total`. Already present objects and incomplete downloads contribute nothing. Completed
operations can contribute during a failed attempt. General transport bytes are unavailable across the supported
protocols.

The bounded Git rejection reasons are filtered, non_fast_forward, missing_signature, invalid_signature, untrusted_key
and unknown. SVN observes copied revision properties for newly imported revisions. A failure between committing a
revision and copying its properties can leave the import unobserved.
