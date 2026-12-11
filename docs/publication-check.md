# Veröffentlichungsprüfung / Publication audit · 2026-12-11

[Dokumentation / Documentation](README.md) · [Tests / Verification](verification.md)

## Deutsch

Prüfumfang sind der aktuelle Repository-Inhalt, der zum Commit vorgemerkte Stand und die noch nicht auf `origin/main` veröffentlichten Commits. Bereits veröffentlichte Historie wird nicht umgeschrieben.

- Gitleaks prüft einen isolierten Export des vollständigen Git-Index sowie den vorgemerkten Diff mit vollständig redigierter Ausgabe. Lokale Scanner-Konfigurationen und Ignore-Dateien werden dabei nicht übernommen; Allow-Kommentare werden nicht als Ausnahme verwendet.
- Zusätzliche Musterprüfungen suchen nach numerischen IP-Adressen, Standortkoordinaten, Zugangsdaten in URLs, privaten lokalen Pfaden und privaten Schlüsseln.
- Private Anwendungskonfiguration, Umgebungsdateien, Schlüsseldateien, lokale Agent-Konfiguration, Datenbanken, Logs, Build-Artefakte, Toolchains und lokale Prüfberichte sind vom Veröffentlichungskandidaten ausgeschlossen.
- Die Konfigurationsvorlage enthält Umgebungsvariablen und neutrale Beispielwerte; ihre Standardbindung ist `localhost`. Bestehende private Betreiberkonfiguration wird nicht verändert.
- PNG-/JPEG-Metadaten wurden geprüft. Dashboard-Aufnahmen enthalten gekennzeichnete Beispieldaten; Token-Illustrationen zeigen keine lesbaren Zugangsdaten.
- Prüfsummenmanifest und ausführliche, redigierte Scanner-Berichte bleiben lokal. Sie werden nicht in das Repository übernommen. Der geprüfte Git-Baum wird vor dem Commit und vor dem Push abgeglichen.

Ergebnis: Die ausgeführten Secret- und Datenschutzprüfungen meldeten keine Befunde. Die Build- und GUI-Ergebnisse stehen im verlinkten Prüfbericht. Öffentliche Projekt-/Herstellerangaben, erforderliche Lizenzattributionen, Konfigurationsschlüssel und synthetische Testwerte sind keine privaten Betreiber-Zugangsdaten.

## English

The scope is the current repository content, the staged commit candidate and commits not yet published on `origin/main`. Previously published history is not rewritten.

- Gitleaks scans an isolated export of the complete Git index and the staged diff with fully redacted output. Local scanner configurations/ignore files are not inherited; allow comments are not accepted as exceptions.
- Additional checks look for numeric IP addresses, site coordinates, credentials embedded in URLs, private local paths and private keys.
- Private application configuration, environment/key files, local agent settings, databases, logs, build artifacts, toolchains and local audit reports are excluded from the publication candidate.
- The example configuration uses environment variables and neutral examples, binding to `localhost` by default. Existing private operator configuration is not changed.
- PNG/JPEG metadata was checked. Dashboard captures use labelled sample data; token illustrations contain no readable credentials.
- The checksum manifest and detailed redacted reports stay local. The audited Git tree is checked again before commit and push.

Result: The executed secret/privacy checks reported no findings. Build and GUI results are recorded in the linked verification report. Public project/vendor identities, required licence attributions, configuration keys and synthetic test values are not private operator credentials.
