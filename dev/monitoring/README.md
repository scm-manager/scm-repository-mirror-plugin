# Mirror stability dashboard

Import [mirror-stability.json](mirror-stability.json) in Grafana under
**Dashboards → New → Import**. Select the Prometheus data source that scrapes
SCM-Manager, then use **Job** and **Instance** to select a server. The repository
filters apply to panels with per-repository metrics.

- **Mirror stability** shows the latest persisted result and flags scheduled
  mirrors whose last full success is older than twice the configured interval.
  Scheduled mirrors without a recorded success appear separately. These
  indicators measure sync freshness. Use the Mirror Log for individual runs.
- **Synchronization trends** shows outcomes, failure causes, estimated median
  and p95 durations, and server-wide running and pending counts. Trend
  calculations use a rolling one-hour window.
- **Repository size** shows the largest repositories, storage by component,
  and the age of the last successful size measurement. These panels need the
  Repository Size plugin and a successful measurement.

Use builds that export the `repository_namespace`, `repository_name`, and
`repository_type` labels. Older series with the previous label names are
outside the dashboard's repository filters.
