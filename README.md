<div align="center">
  <img src="./images/zeus-charge-control-640x480.png" alt="Zeus Charge Control – TT-Monitor und Schriftzug" width="320">

# Zeus Charge Control

**Intelligente Ladeplanung für deinen PV-Batteriespeicher.**<br>
**Smart charging schedules for your PV battery.**

[Deutsch](#-deutsche-dokumentation) · [English](#-english-documentation) · [Dokumentation / Documentation](./docs/README.md) · [Screenshots](./docs/screenshots.md)

![Java 21](https://img.shields.io/badge/Java-21-blue) ![Spring Boot 4.2.1](https://img.shields.io/badge/Spring%20Boot-4.2.1-brightgreen) ![Version 4.0.0](https://img.shields.io/badge/Version-4.0.0-teal) ![Apache 2.0](https://img.shields.io/badge/License-Apache%202.0-blue) ![Experimental](https://img.shields.io/badge/Status-Experimental-orange)
</div>

![Zeus Charge Control Dashboard in verschiedenen Themes auf mobilen Geräten](./images/zeus-charge-control-showcase.png)

*Produktvisualisierung mit echten GUI-Aufnahmen und Beispieldaten / Product visualization using actual UI captures and sample data.*

# 🇩🇪 Deutsche Dokumentation

Zeus Charge Control plant die Netzladung eines PV-Batteriespeichers anhand dynamischer Strompreise, des Batteriezustands und optionaler Wetterdaten. Das Dashboard zeigt aktuelle Werte und Ladepläne und erlaubt manuelle Eingriffe.

> **Vor dem Einsatz:** Unterstützt werden Batteriespeicher mit **Sonnen API v2**. Die Steuerung verwendet Betriebsmodus 1 zum Laden und Pausieren und Modus 2 zur Rückgabe an die Automatik. **Modus 2 ist für die sonnenBatterie 10 Hybrid nicht geeignet.** Prüfe Kompatibilität, Konfiguration und Überwachung deiner Anlage anhand der [Batteriesteuerung](./docs/battery-control.md). KOSTAL und ETREL INCH sind optionale, experimentelle Anbindungen.

### Das bietet Zeus

- **Ladeplanung:** günstige Preisfenster, regelmäßige Neuplanung und Bedarfsladung bei drohender Reserveunterschreitung.
- **Dashboard:** Live-Status, Batterie- und Leistungswerte, Diagramme, Ladeplan sowie manuelle Steuerung auf Desktop, Tablet und Smartphone.
- **Energieverlauf:** Tagesansicht für Solarproduktion, Netzbezug, Batterieleistung und Ladestand. Messungen werden alle fünf Minuten gespeichert und nach 120 Stunden automatisch gelöscht.
- **Nachtruhe:** schützt vor Entladung; PV-Laden und geplantes oder manuelles Netzladen bleiben möglich.
- **Preise und Wetter:** aWATTar oder Tibber als Preisquelle; Wetterdaten von Open-Meteo optional.
- **Optionale Geräte:** ETREL-INCH-Wallbox mit ECO, SMART und POWER; KOSTAL-Wechselrichter lesend über Modbus.
- **Oberfläche:** Deutsch und Englisch sowie fünf Themes: Nord, Midnight, Forest, Solar und Ember.

Der adaptive Planer erzeugt direkt ausführbare Ladefenster. Er vergleicht Netzladekosten inklusive Tarifaufschlägen mit dem voraussichtlichen Verbrauch und dem Ladestand am Ende des Preisfensters. Die konfigurierten saisonalen Ladeziele sind dabei Richtwerte; Sicherheitsreserve und saisonale Ladegrenze bleiben feste Grenzen. Fehlt PV für Verbrauch und Richtwert, vor allem im Winter, wird die fehlende Energie höher bewertet. Es werden dann auch mäßig teure Stunden gekauft, aber weiter die günstigsten ausreichenden. Ein Preis über diesem Wert wird abgelehnt. Liegt eine stündliche Prognose vor, wird jede Stunde für sich mit der Hauslast verrechnet und Überschuss bis zur saisonalen Grenze eingerechnet. Eine dunkle Stunde zeigt weiter den vollen Verbrauch, auch wenn später Sonne erwartet wird. Der Planer ist ohne zusätzliche Properties aktiv. Wetterdaten beeinflussen den Richtwert, wenn `weather.api.enabled`, Koordinaten und `scheduling.preview.pv-kwp` konfiguriert sind. Die Hauslast kommt aus der Messung, mindestens `scheduling.adaptive.min.household.watts`. Ein positiver Wert `scheduling.preview.household-watts` ersetzt diese Messung. Fehlen benötigte Preis- oder Wetterdaten, übernimmt die bisherige Ladeplanung. Manuelle Eingriffe und die vorhandenen Schutzmechanismen bleiben wirksam. Optionale Einstellungen stehen in der Konfigurationsvorlage unter `scheduling.adaptive.*`.

Eine Bedarfsladung startet nur, wenn die Reserve innerhalb des mit `scheduling.demand.lookahead.minutes` begrenzten Vorlaufs gefährdet ist. Sie lädt bis zu einem berechneten Überbrückungswert mit Puffer, höchstens bis zur saisonalen Ladegrenze. Ein weit entferntes günstiges Fenster allein löst damit keine dauernden Nachladungen nahe dem saisonalen Richtwert aus.

Der Energieverlauf beginnt mit dem ersten Start dieser Version; frühere Werte können ohne vorhandene Messdaten nicht nachträglich rekonstruiert werden. Die angezeigten Stromflüsse und Ladestandsänderungen sind zeitlich verbunden, aber keine exakte Zuordnung jeder Ladung zu einer einzelnen Quelle.

### Unterstützte Geräte und Grenzen

| Bereich | Unterstützung und Einschränkungen |
| --- | --- |
| Batteriespeicher | Sonnen API v2; die Eignung des konkreten Modells und Firmwarestands muss geprüft werden. Der standardmäßige Moduswechsel 1/2 ist für die sonnenBatterie 10 Hybrid nicht geeignet. |
| KOSTAL | PLENTICORE / PIKO IQ über Modbus TCP, **nur lesend**; optional, experimentell und standardmäßig deaktiviert. |
| Wallbox | ETREL INCH über Modbus TCP; ECO, SMART und POWER sind optional, experimentell und standardmäßig deaktiviert. |
| Strompreise und Wetter | aWATTar und Tibber; Open-Meteo optional. Tibber benötigt ein Token. |
| Andere Batteriespeicher und Geräte | Andere Batterieprotokolle sowie eine allgemeine Wechselrichter- oder Wallboxsteuerung werden nicht unterstützt. |

Zeus ist kein vollständiges Energiemanagementsystem und ersetzt weder zertifizierte Schutz- und Steuerungseinrichtungen noch eine fachkundige Anlagenprüfung. Automatisierte Tests mit simulierten Diensten belegen keine Kompatibilität mit jeder realen Anlage oder Firmwareversion. Details: [Batteriesteuerung](./docs/battery-control.md) und [optionale Schnittstellen](./docs/kostal-integration.md).

### Voraussetzungen

Java **21 oder neuer**, Maven **3.9 oder neuer**, ein kompatibler Sonnen-Speicher mit API-v2-Zugriff sowie eine an die Anlage angepasste Konfiguration. Node.js **22 oder neuer** wird nur für GUI-Tests und die Verwaltung der Browser-Abhängigkeiten benötigt.

Vor dem Build mit `mvn -version` prüfen, dass Maven Java 21 oder neuer verwendet. Falls dort Java 17 steht, `JAVA_HOME` auf ein JDK 21 setzen und dessen `bin`-Verzeichnis im selben Terminal an den Anfang von `PATH` stellen.

### Konfigurieren und starten

1. Projekt bauen:

   ```bash
   mvn clean package
   ```

2. Die [Konfigurationsvorlage](./deployment/application.properties.example) als `config/application.properties` im Arbeitsverzeichnis anlegen. Mindestens Batterie-URL, API-Token, Leistungsgrenzen und nutzbare Batteriekapazität passend zur Anlage setzen. Auch saisonale Ladeziele, Reserve und Tarifwerte prüfen. Zugangsdaten und lokale Adressen privat halten.

3. Anwendung starten:

   ```bash
   java -jar target/zeus-charge-control-4.0.0.jar
   ```

4. Das Dashboard unter [localhost:8080/charging-status](http://localhost:8080/charging-status) öffnen. `/` leitet dorthin weiter.

Die Vorlage bindet die Weboberfläche standardmäßig an `localhost`. Eine Freigabe im Netzwerk sollte bewusst konfiguriert werden. Weitere Einzelheiten und ein fertiges ZIP mit Startskripten: [Deployment](./docs/deployment.md).

### Oberfläche ansehen und prüfen

Unter Windows startet `./scripts/verify.ps1 -Preview` eine isolierte Vorschau mit simulierten Daten auf [localhost:18080/charging-status?lang=de](http://localhost:18080/charging-status?lang=de). Sie verbindet sich nicht mit einer Batterie und wird mit `Strg+C` beendet.

```bash
mvn -B clean verify
npm ci --ignore-scripts
npx playwright install chromium
npm run test:ui
npm run format:check
```

Für GUI-Tests muss Port 18080 frei sein. Weitere Ansichten: [Screenshots aller Themes und Geräte](./docs/screenshots.md). Die abgebildeten Daten sind Beispieldaten.

### Dokumentation

| Thema | Weiterführende Informationen |
| --- | --- |
| Batteriesteuerung, Reserve, Nachtruhe und Wetter | [Batteriesteuerung](./docs/battery-control.md) |
| Installation, ZIP und Betrieb | [Deployment](./docs/deployment.md) |
| Dashboard, Themes und Bedienung | [GUI](./docs/gui-improvements.md) |
| Optionale Wallbox und KOSTAL-Anbindung | [Wallbox und KOSTAL](./docs/kostal-integration.md) |
| Tests, Abhängigkeiten und Lizenzen | [Prüfbericht](./docs/verification.md) · [Abhängigkeiten](./docs/dependencies.md) |

### Verantwortung und Haftung

Zeus ist ein kostenlos bereitgestelltes, experimentelles Open-Source-Projekt und kein offizielles Produkt der genannten Geräte- oder API-Anbieter. Jede Betreiberin und jeder Betreiber setzt die eigene Installation eigenverantwortlich ein: Dazu gehören die Prüfung ihrer Eignung, sichere Einrichtung, Kontrolle und Überwachung, die Bewertung der Ladeentscheidungen sowie die Einhaltung geltender Vorgaben. Kostenersparnis und fehlerfreier Betrieb werden nicht garantiert.

**Fremde Schnittstellen:** Sonnen API v2, aWATTar, Tibber und das optional aktivierte Open-Meteo sind Dienste beziehungsweise Schnittstellen Dritter. Für Zugang, Zugangsdaten, Datenschutz, Abrufhäufigkeit und Einhaltung der jeweils aktuellen Bedingungen ist die Betreiberin oder der Betreiber verantwortlich. Zeus verschafft keine Nutzungsrechte und garantiert weder Verfügbarkeit noch Richtigkeit der Daten. Die optionale Wetterabfrage übermittelt konfigurierte Standortkoordinaten an Open-Meteo. Dessen [kostenloser API-Zugang](https://open-meteo.com/en/terms) ist an Bedingungen gebunden, darunter nichtkommerzielle Nutzung; für Wetterdaten gelten [Quellen- und Lizenzhinweise](https://open-meteo.com/en/license). Auch [aWATTar](https://www.awattar.at/services/api) nennt ein Fair-Use-Limit. Bedingungen und gegebenenfalls Kosten können sich ändern und sind für den eigenen Einsatz zu prüfen.

Die Software wird im Rahmen der [Apache License 2.0](./LICENSE) ohne Gewährleistung bereitgestellt; die Haftung ist nach Maßgabe der Lizenz und soweit gesetzlich zulässig beschränkt. Gesetzlich zwingende Haftung bleibt unberührt. Keine Nutzung für sicherheitskritische, medizinische oder netzrelevante Steuerungsaufgaben. [Ausführliche rechtliche Hinweise](./docs/legal-notice.md).

---

# 🇬🇧 English Documentation

Zeus Charge Control schedules grid charging for a PV battery using dynamic electricity prices, battery state and optional weather forecasts. Its dashboard shows live readings and charging plans and provides manual controls.

> **Before use:** Battery control supports **Sonnen API v2**. It uses operating mode 1 for charging and pausing and mode 2 to return to automatic control. **Mode 2 is unsuitable for sonnenBatterie 10 Hybrid.** Check compatibility, configuration and monitoring in the [battery control guide](./docs/battery-control.en.md). The KOSTAL and ETREL INCH integrations are optional and experimental.

### Features

- Price-based scheduling, periodic replanning and demand charging when the reserve is at risk.
- Live battery readings, charts, charging plans and manual controls across desktop, tablet and phone.
- A daily energy history for solar production, grid import, battery power and charge level. Samples are stored every five minutes and automatically removed after 120 hours.
- Quiet hours that prevent discharge while allowing solar, scheduled and manual charging.
- aWATTar or Tibber prices and optional Open-Meteo weather data.
- Optional ETREL INCH wallbox control and read-only KOSTAL Modbus integration.
- German and English interface with five themes.

The adaptive planner directly creates executable charging windows. It weighs gross grid prices against expected demand and the projected charge level at the end of the price horizon. The configured seasonal charge targets are guidelines; the reserve and seasonal charge ceiling remain hard limits. When solar cannot cover demand and the guideline, especially in winter, the missing energy is worth more. Moderately expensive hours are then bought, still choosing the cheapest hours that can supply them. A price above that raised value is refused. An hourly forecast is applied hour by hour against household load, and surplus is counted up to the seasonal ceiling. A dark hour still shows the full load, even when sun is expected later. The planner is enabled without additional properties. Weather can lower the guideline when `weather.api.enabled`, coordinates and `scheduling.preview.pv-kwp` are configured. Household load comes from the live measurement, at least `scheduling.adaptive.min.household.watts`. A positive `scheduling.preview.household-watts` replaces that measurement. If required prices or forecast data are missing, the existing planner takes over. Manual controls and existing charging guards still apply. Optional settings are listed under `scheduling.adaptive.*` in the properties template.

Demand charging starts only when the reserve is at risk within the lookahead capped by `scheduling.demand.lookahead.minutes`. It stops at a calculated bridge level with a buffer, never above the seasonal charge ceiling. A distant cheap window alone therefore does not cause repeated top-ups near the seasonal guideline.

Energy history starts collecting when this version first runs; earlier readings cannot be reconstructed without existing measurements. The power flows and charge level are shown together, but a change in charge level cannot always be attributed to one source.

### Supported devices and limitations

| Area | Support and limitations |
| --- | --- |
| Battery storage | Sonnen API v2; check the specific model and firmware. The default 1/2 operating-mode control is unsuitable for sonnenBatterie 10 Hybrid. |
| KOSTAL | PLENTICORE / PIKO IQ via Modbus TCP, **read-only**; optional, experimental and disabled by default. |
| Wallbox | ETREL INCH via Modbus TCP; ECO, SMART and POWER are optional, experimental and disabled by default. |
| Prices and weather | aWATTar and Tibber; Open-Meteo is optional. Tibber requires a token. |
| Other batteries and devices | Other battery protocols and general-purpose inverter or wallbox control are not supported. |

Zeus is not a complete energy management system and does not replace certified protection and control equipment or professional assessment. Automated tests with simulated services do not establish compatibility with every physical installation or firmware version. See [battery control](./docs/battery-control.en.md) and [optional integrations](./docs/kostal-integration.md).

### Requirements and quick start

You need Java **21 or newer**, Maven **3.9 or newer**, a compatible Sonnen battery with API v2 access and settings suited to your installation. Node.js **22 or newer** is only needed for UI tests and browser asset maintenance.

Before building, run `mvn -version` and confirm that Maven uses Java 21 or newer. If it reports Java 17, point `JAVA_HOME` to a JDK 21 and place its `bin` directory first in `PATH` in the same terminal.

```bash
mvn clean package
```

Copy [the configuration template](./deployment/application.properties.example) to `config/application.properties` in your working directory. Configure the battery URL, API token, power limits and usable capacity; review reserve, seasonal targets and tariff settings. Keep credentials and local addresses private.

```bash
java -jar target/zeus-charge-control-4.0.0.jar
```

Open [localhost:8080/charging-status](http://localhost:8080/charging-status). The template binds the web UI to localhost by default; configure network access deliberately. See [deployment instructions](./docs/deployment.md) for the distribution ZIP and launchers.

### Preview, tests and documentation

On Windows, `./scripts/verify.ps1 -Preview` starts an isolated preview with simulated services at [localhost:18080/charging-status?lang=en](http://localhost:18080/charging-status?lang=en). Stop it with `Ctrl+C`.

```bash
mvn -B clean verify
npm ci --ignore-scripts
npx playwright install chromium
npm run test:ui
npm run format:check
```

The UI tests require port 18080. Explore [screenshots](./docs/screenshots.md), [battery control](./docs/battery-control.en.md), [the GUI guide](./docs/gui-improvements.en.md), [optional integrations](./docs/kostal-integration.md), and the [documentation index](./docs/README.md).

### Responsibility and liability

Zeus is a free, experimental open-source project and is not an official product of the named device or API providers. Each operator uses their installation at their own responsibility: they must assess its suitability, configure and monitor it safely, evaluate charging decisions and comply with applicable requirements. Savings and uninterrupted or error-free operation are not guaranteed.

**Third-party interfaces:** Sonnen API v2, aWATTar, Tibber and the optionally enabled Open-Meteo are third-party services or interfaces. Each operator is responsible for access, credentials, privacy, request frequency and compliance with the applicable current terms. Zeus grants no rights to use those services and does not guarantee their availability or accuracy. The optional weather request sends configured location coordinates to Open-Meteo. Its [free API](https://open-meteo.com/en/terms) has conditions including non-commercial use; weather data is subject to [attribution and licensing requirements](https://open-meteo.com/en/license). [aWATTar](https://www.awattar.at/services/api) also states a fair-use limit. Terms and possible costs can change and must be checked for each deployment.

The software is provided without warranty under the [Apache License 2.0](./LICENSE); liability is limited subject to the license and applicable law. Mandatory statutory liability remains unaffected. Do not use it for safety-critical, medical or grid-critical control. [Full legal notices](./docs/legal-notice.md).

---

## Lizenz / License

[Apache License 2.0](./LICENSE) · [Abhängigkeiten und Lizenzen / Dependencies and licences](./docs/dependencies.md). In der Anwendung / In the application: `/license?lang=de` · `/license?lang=en`.
