# Wallbox and KOSTAL configuration

> **DE: Die Anbindung des Wechselrichters KOSTAL und der Wallbox ETREL INCH ist EXPERIMENTELL und optional. Nutzung auf eigene Verantwortung.**
>
> **EN: Support for the KOSTAL inverter and the ETREL INCH wallbox is EXPERIMENTAL and optional. Use at your own risk.**

The wallbox and inverter features use independent switches: `wallbox.enabled` and `kostal.enabled`. Both default to `false` in the example configuration and in code. With wallbox control disabled, the application runs in monitoring mode and does not poll or control the charger. With KOSTAL disabled, PV surplus continues to use the Sonnen battery values.

## KOSTAL PLENTICORE / PIKO IQ

Enable Modbus/SunSpec (TCP) in the inverter web UI under **Settings > Modbus/SunSpec (TCP)**. Configure the local inverter host in `config/application.properties`; no Modbus credentials are required. Defaults are TCP port `1502`, Unit-ID `71`, byte order `CDAB`, and a 5-second poll interval. `ABCD` is also supported.

The client is read-only and uses Modbus function `0x03` only. It reads register `172` for total AC active power (W). Register `1066` for total DC power (W) is read for diagnostics by default and can be disabled with `kostal.read-dc-power=false`. Powermeter register `252` and battery SoC register `210` are optional and off by default. No control registers, register `2`, or battery setpoints are written.

Set `kostal.pv-source=SONNEN` to keep Sonnen values as the source for wallbox surplus calculations. `KOSTAL` selects the inverter AC value while it is fresh and valid. The app falls back automatically to Sonnen when the inverter is disabled, disconnected, stale, or reports invalid data. Values older than three poll intervals are not used for control. After three consecutive errors the persistent connection is closed and retried with backoff (2, 5, 10, then at most 30 seconds). Modbus exception `02` disables that register for the current run.

The dashboard shows AC/DC PV readings, the active PV source, connection state, and the timestamp of the last valid value. Invalid placeholder hosts or out-of-range settings stop the affected device integration and log a clear configuration error; the application continues to run.

The example configuration contains placeholders only. Keep the real `application.properties` outside source control; `.gitignore` excludes it.

## Deutsche Beschreibung

Wallbox und Wechselrichter werden unabhängig über `wallbox.enabled` und `kostal.enabled` aktiviert. Beide Funktionen sind im Code und in der Beispielkonfiguration standardmäßig ausgeschaltet. Ohne Wallbox-Steuerung wird das Ladegerät nicht abgefragt oder gesteuert. Ohne KOSTAL stammen PV-Werte weiterhin von Sonnen.

Für KOSTAL PLENTICORE / PIKO IQ Modbus/SunSpec (TCP) in der Geräteoberfläche aktivieren und den tatsächlichen Hostnamen nur in der privaten Konfiguration setzen. Standardwerte sind Port `1502`, Unit-ID `71`, Byte-Reihenfolge `CDAB` und fünf Sekunden Prüfintervall; `ABCD` wird ebenfalls unterstützt.

Die Anbindung verwendet ausschließlich die lesende Modbus-Funktion `0x03`. Register `172` liefert AC-Gesamtleistung; Register `1066` liefert optional DC-Leistung für die Diagnose. Powermeter-Register `252` und Batterie-SoC-Register `210` sind optional und standardmäßig aus. Es werden weder Steuerregister noch Batterie-Sollwerte geschrieben.

`kostal.pv-source=SONNEN` erhält die Sonnen-Werte als Quelle für die Wallbox-Überschussregelung. `KOSTAL` verwendet frische, gültige AC-Werte des Wechselrichters. Bei deaktivierter Verbindung, Fehlern, ungültigen oder mehr als drei Prüfintervalle alten Werten wird Sonnen verwendet. Nach drei Fehlern wird die Verbindung mit wachsender Wartezeit neu aufgebaut; Modbus-Fehler `02` deaktiviert das betroffene Register für den aktuellen Lauf.

Das Dashboard zeigt AC-/DC-Leistung, aktive PV-Quelle, Verbindungszustand und letzten gültigen Zeitstempel. Ungültige Platzhalter oder Einstellungen stoppen die betroffene Integration mit einem Konfigurationshinweis; die übrige Anwendung läuft weiter. Echte Adressen und Zugangsdaten gehören ausschließlich in private Konfiguration.

Die Wallbox-Modi `ECO`, `SMART` und `POWER` sowie Nachtruhe und paralleles Laden sind in [Batteriesteuerung](battery-control.md) bzw. [Battery control](battery-control.en.md) beschrieben.
