---
title: Metriken
---

# Metriken für gespiegelte Repositories

Das Prometheus-Metrics-Plugin exportiert die Metriken unter `/api/v2/metrics/prometheus`. Das Monitoring-Konto benötigt
`metrics:read`. Alle Namen beginnen mit `scm_repository_mirror_` und tragen das Label `repository_type` mit dem Wert
`git` oder `svn`. Repositorybezogene Serien enthalten zusätzlich `repository_namespace` und `repository_name`. Dadurch
können Monitoring-Nutzer und Alarmempfänger interne Projektnamen sehen.

| Name                                     | Typ und Bedeutung                                                              |
|------------------------------------------|--------------------------------------------------------------------------------|
| `sync_repositories`                      | Gauge je Typ für konfigurierte Mirrors einschließlich manueller Spiegelungen   |
| `sync_total`                             | Counter je Repository, Ergebnis und Auslöser für abgeschlossene Versuche       |
| `sync_failures_total`                    | Counter je Repository und primärer Ursache für fehlgeschlagene Versuche        |
| `sync_duration_seconds`                  | Histogramm je Repository, Ergebnis und Auslöser für die Ausführung in Sekunden |
| `sync_last_success_timestamp_seconds`    | Zeitpunkt des letzten vollständigen Erfolgs                                    |
| `sync_interval_seconds`                  | Konfiguriertes Intervall, bei manuellen Mirrors null Sekunden                  |
| `sync_running`                           | Gauge je Typ für laufende Versuche                                             |
| `sync_pending`                           | Gauge je Typ für eingereichte, noch wartende Aufträge                          |
| `sync_last_completion_timestamp_seconds` | Zeitpunkt des letzten gespeicherten Abschlusses                                |
| `sync_last_result`                       | Letzter Status, 0 vor dem ersten Lauf, 1 Erfolg, 2 Warnung, 3 Fehler           |

Bei `sync_total` und `sync_duration_seconds` werden die Ergebnisse als Tags `success`, `warning` und `failure` gesetzt, Auslöser als `initial`,
`manual` und `scheduled`. Fehlerursachen je nach verfügbarer Backend-Information sind `authentication`, `authorization`,
`connection`, `timeout`, `tls`, `remote_not_found`, `storage`, `internal`, `cancelled` und `unknown`. Die Zeitmessung umfasst die
eigentliche Spiegelung. Reguläre Filterausschlüsse und manuelles LFS-Nachladen folgen dem bestehenden fachlichen Status.
Eine interne SVN-Initialisierung gehört zum auslösenden Versuch.

Counter und Histogramme beginnen nach Neustarts neu. Die Histogrammgrenzen betragen 1, 5, 10, 30, 60, 120, 300, 600,
1800, 3600, 7200 und 14400 Sekunden. Jede beobachtete Kombination aus Repository, Ergebnis und Auslöser erzeugt ein
Histogramm. Zeitraumauswertungen benötigen genügend Scrapes. Bei Umbenennung beginnen neue Serien mit erhaltenem Status.
Das Aufheben der Spiegelung entfernt Serien und Status. Wiederverwendete Namen können historische Daten in Prometheus
verbinden. Die Alarmbedingungen `scm_repository_mirror_sync_last_result == 3` und `== 2` liefern `repository_namespace`
und `repository_name`. Ein einzelner Mirror lässt sich zum Beispiel mit
`scm_repository_mirror_sync_last_result{repository_namespace="team", repository_name="mirror"}` auswählen.

Die Core-Counter gelten instanzweit je Typ für jeden Mirror-Befehl. Git meldet bestätigte Ref-Änderungen und Löschungen
als sync_refs_updated_total und sync_refs_deleted_total sowie abgelehnte Änderungen mit Ursache als
sync_refs_rejected_total. SVN zählt beobachtete importierte Revisionen in sync_revisions_imported_total. Git LFS zählt
vollständige Downloads und deren Nutzdaten in sync_lfs_objects_total und sync_lfs_transferred_bytes_total. Bereits
vorhandene Objekte und unvollständige Downloads entfallen. Auch Teilerfolge eines fehlgeschlagenen Laufs können zählen.
Allgemeine Transportbytes sind protokollübergreifend nicht zuverlässig messbar.

Die begrenzten Git-Ablehnungsursachen sind filtered, non_fast_forward, missing_signature, invalid_signature,
untrusted_key und unknown. SVN beobachtet kopierte Revisionseigenschaften neu importierter Revisionen. Scheitert die
Synchronisierung zwischen Commit und Kopieren der Eigenschaften, kann eine importierte Revision unerfasst bleiben.
