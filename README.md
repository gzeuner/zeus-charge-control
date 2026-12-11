# ⚡ Zeus Charge Control

**Batteriesteuerung / Battery control:** Zeus verwendet jetzt `EM_OperatingMode=1` (Manuell) für Laden und Pause sowie `2` (Automatik/Eigenverbrauch) für die Rückgabe. Günstige Zeitfenster werden bevorzugt; eine drohende Unterschreitung der Reserve löst auch außerhalb des Plans eine Bedarfsladung aus. [Konfiguration, Migration und Analyse der früheren Modi](./docs/battery-control.md).

Zeus now uses Manual (1) for charging/pausing and Automatic self-consumption (2) for handback. Low prices remain preferred; reserve risk can trigger demand charging outside planned windows. [Configuration and migration](./docs/battery-control.en.md).

**Nachtsperre und Parallelbetrieb:** Die Nachtsperre verhindert ausschließlich Entladung. PV-, geplantes und manuelles Batterieladen bleiben möglich; danach wird die Sperre bis `night.end` wieder aktiv. Wallbox `POWER` und Batterieladung können unabhängig ihre jeweilige konfigurierte Maximalleistung nutzen (`wallbox.grid-limit-watts=0` ohne zusätzliche gemeinsame Softwaregrenze). Tagsüber berücksichtigt die PV-Warteentscheidung Cloudcover, Mindeststrahlung, Reserve und verbleibende Ladezeit. [Details und Einstellungen](./docs/battery-control.md#nachtsperre-parallelbetrieb-und-wetter).

**Night protection and parallel charging:** Quiet hours prevent discharge while permitting solar, planned and manual charging; protection resumes until `night.end`. Wallbox POWER and battery charging have independent configured limits, with an optional aggregate cap. Weather deferral considers cloud cover, radiation, reserve and remaining charge time. [Details](./docs/battery-control.en.md).

![Java](https://img.shields.io/badge/Java-21-blue)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.1.2-brightgreen)
![Version](https://img.shields.io/badge/Version-4.0.0-teal)
![Maven](https://img.shields.io/badge/Maven-Build-orange)
![License](https://img.shields.io/badge/License-Apache%202.0-blue)
![Status](https://img.shields.io/badge/Status-Experimental-orange)
![Last Commit](https://img.shields.io/github/last-commit/gzeuner/zeus-charge-control)

**Intelligente Ladeplanung für PV-Batteriespeicher – automatisch zu günstigen Strompreis-Zeiten.**

**Smart charging control for PV battery storage systems – automatically using low-price electricity windows.**

---

![Zeus Charge Control 4.0 — neue mobile GUI in Solar, Forest, Midnight und Nord](./images/zeus-charge-control-showcase.png)

*Produktvisualisierung auf Basis echter GUI-Aufnahmen mit Beispieldaten. / Product visualization based on actual GUI captures with sample data.*

**4.0.0 · Energie-Dashboard · Fünf Themes · Live-Status · Desktop, Tablet & Smartphone**

**4.0.0 · Energy dashboard · Five themes · Live status · Desktop, tablet & phone**

[Dokumentationsübersicht / Documentation index](./docs/README.md) · [GUI Deutsch](./docs/gui-improvements.md) · [GUI English](./docs/gui-improvements.en.md) · [Screenshots aller Themes / All theme screenshots](./docs/screenshots.md) · [Abhängigkeiten / Dependencies](./docs/dependencies.md) · [Prüfbericht / Verification](./docs/verification.md)

> 💡 Dynamische Strompreise, automatische Ladeplanung und moderne Web-UI – gebündelt in einer Anwendung.  
> 💡 Dynamic electricity prices, automated charging logic and a modern web UI – bundled into one application.

---

# 🇩🇪 Deutsche Dokumentation

## ⚠️ Wichtiger Hinweis

**Zeus Charge Control unterstützt aktuell ausschließlich PV-Batteriespeicher mit Sonnen API v2.**

Andere Batteriesteuerungsprotokolle werden derzeit nicht unterstützt. Die separate KOSTAL-Leseanbindung und ETREL-INCH-Wallboxsteuerung sind optional und experimentell.

👉 **Produktiver Einsatz kann möglich sein, erfolgt aber immer eigenverantwortlich.**  
Ob die Anwendung für die eigene Anlage geeignet ist, hängt von der konkreten Installation, der Konfiguration, den verfügbaren Schnittstellen und dem laufenden Monitoring durch den Betreiber ab.

Konfiguration, Monitoring und Bewertung der automatisierten Ladeentscheidungen liegen beim jeweiligen Betreiber der Installation.

---

## 🧠 Was ist Zeus Charge Control?

**Zeus Charge Control** ist eine **Java-/Spring-Boot-Anwendung** zur intelligenten Ladeplanung eines PV-Batteriespeichers.

Die Anwendung nutzt dynamische Strompreise, den aktuellen Batteriezustand und optional Wetterdaten, um günstige Ladezeitfenster zu erkennen und den Speicher entsprechend zu steuern.

Kurz gesagt:  
**Wenn Strom besonders günstig ist, kann Zeus Charge Control den Speicher gezielt laden – sofern deine Konfiguration und deine Anlage dazu passen.**

---

## 👥 Für wen ist dieses Projekt gedacht?

Zeus Charge Control richtet sich an technisch versierte Betreiber eines unterstützten PV-Batteriespeichers mit **Sonnen API v2**, die dynamische Strompreise nutzen und ihre Ladeplanung eigenverantwortlich automatisieren möchten.

Geeignet ist das Projekt insbesondere für Nutzerinnen und Nutzer, die:

- einen unterstützten Sonnen-PV-Batteriespeicher betreiben
- Zugriff auf die Sonnen API v2 ihrer Anlage haben
- dynamische Stromtarife oder Marktpreisdaten nutzen möchten
- technische Konfigurationen sicher einschätzen können
- bereit sind, den Betrieb der Anwendung aktiv zu überwachen

Nicht geeignet ist das Projekt für Personen, die eine universelle Plug-and-play-Lösung ohne technische Prüfung, Konfiguration oder Monitoring erwarten.

---

## 🔋 Unterstützte Grundlage

Aktuell technisch unterstützt:

- ✅ PV-Batteriespeicher mit **Sonnen API v2**

Derzeit nicht unterstützt:

- ❌ andere Batteriespeicher ohne Sonnen API v2
- ❌ universelle Wechselrichtersteuerung
- ❌ vollständige Energiemanagementsysteme
- ❌ sicherheitskritische oder netzrelevante Steuerungsfunktionen

---

## 🚫 Was Zeus Charge Control nicht macht

Zeus Charge Control ist kein vollständiges Energiemanagementsystem und ersetzt keine fachliche Prüfung der eigenen Anlage.

Die Anwendung:

- garantiert keine Stromkostenersparnis
- erkennt nicht automatisch jede technische Besonderheit deiner Installation
- ersetzt kein Monitoring durch den Betreiber
- ist keine offizielle Software der Sonnen GmbH
- ist nicht für sicherheitskritische, medizinische oder netzrelevante Steuerungsaufgaben gedacht
- ersetzt keine zertifizierte Steuerung oder fachkundige Bewertung

---

## 🚀 Features

- ⚡ Dynamische Ladeplanung anhand von Strompreisen
- 📉 Optimierung auf günstige Marktpreis-Zeiträume
- 🔋 Steuerung unter Berücksichtigung des Batteriezustands
- 🌤️ Optionale Wetterintegration
- 🎛️ Manuelle Steuerung über die Web-UI
- 🎨 Mehrere moderne UI-Themes
- 🔄 Event- und zeitgesteuerte Re-Optimierung
- 🛡️ Robustes Verhalten bei API- oder Datenproblemen

---

## 🔧 Batterie-Konfiguration

Die Anwendung muss an deine reale Batterie angepasst werden. Besonders wichtig sind die Adresse deiner Batterie, die Authentifizierung und die technischen Leistungsdaten.
Die folgenden neutralen Beispielwerte entsprechen den Variablen der Deployment-Vorlage. Bitte passe sie an deine Anlage an.

```properties
battery.url=${BATTERY_URL:}
battery.authToken=${BATTERY_AUTH_TOKEN:}

battery.inverter.max.watts=${BATTERY_INVERTER_MAX_WATTS:5000}
battery.grid.import.limit.watts=${BATTERY_GRID_IMPORT_LIMIT_WATTS:5000}
battery.capacity.installed-modules=${BATTERY_INSTALLED_MODULES:1}
battery.capacity.module-usable-capacity-wh=${BATTERY_MODULE_USABLE_CAPACITY_WH:5000}
```

### Was bedeuten diese Werte?

| Einstellung | Bedeutung |
|---|---|
| `battery.url` | Adresse deiner Sonnen-Batterie im lokalen Netzwerk oder erreichbaren Netz |
| `battery.authToken` | Token für den Zugriff auf die Sonnen API |
| `battery.inverter.max.watts` | Maximale Lade-/Entladeleistung des Wechselrichters in Watt |
| `battery.grid.import.limit.watts` | Beispielgrenze für den Netzbezug der Batterie in Watt |
| `battery.capacity.installed-modules` | Anzahl der Beispielmodule |
| `battery.capacity.module-usable-capacity-wh` | Nutzbare Beispielkapazität pro Modul in Wattstunden |

👉 **Diese Werte müssen zu deiner realen Installation passen.**  
Falsche Kapazitäten, falsche Leistungswerte oder eine falsche API-Adresse können zu unzuverlässigen Ladeentscheidungen führen.

---

### Optionale Wallbox- und KOSTAL-Anbindung

> **Die Anbindung des Wechselrichters KOSTAL und der Wallbox ETREL INCH ist EXPERIMENTELL und optional. Nutzung auf eigene Verantwortung.**

Die Wallbox-Steuerung ist optional und standardmäßig ausgeschaltet. Aktiviere sie in der privaten Konfiguration, nachdem Hostname und Port geprüft sind. Modus und Smart-Grenzen lassen sich im Dashboard ändern und werden gespeichert. Eine gespeicherte Auswahl hat Vorrang vor `WALLBOX_MODE` und dem Property-Standard.

- **ECO** nutzt PV-Überschuss, ohne die Batterie gezielt zu entladen.
- **SMART** ergänzt den PV-Überschuss um erlaubte Batterieentladung bis zur eingestellten SoC-Reserve.
- **POWER** strebt den konfigurierten maximalen Ladestrom unabhängig vom PV-Überschuss an; ein aktiviertes Hauslimit gilt weiterhin.

ECO und SMART passen den Sollstrom in ganzen Ampere mit Hysterese an. Reicht die verfügbare Leistung länger als die konfigurierte Pausenverzögerung nicht für den Mindeststrom, pausiert die App. Sobald wieder genug Leistung verfügbar ist, setzt sie das Laden fort.

Beim Start und nach einem Neuaufbau der Verbindung führt die App einen lesenden Selbsttest aus. Modell und gemeldete Software-Version erscheinen in den Diagnose-Logs und im Diagnosebereich des Dashboards.

Ein Status-Chip zeigt, ob noch keine Session besteht, der Sollwert übernommen wird, aktiv ist oder ignoriert wird. Erkennt die App, dass die Wallbox trotz fließendem Strom nicht auf den Sollwert reagiert, zeigt sie eine rote Warnung mit der Empfehlung, den Ladestecker einmal abzuziehen und wieder anzustecken. Sie versucht keine automatische Gegenmaßnahme.

Die überarbeiteten Widgets zeigen Sollwert, angewendeten Strom und gemessene Ströme für L1/L2/L3 in einer Zeile. Die Phasenanzeige nutzt stabilisierte Messungen. Im Diagnosebereich stehen Modell, Version, der höchste gemessene Strom der Session und weitere Rohwerte.

Die KOSTAL-Anbindung bleibt lesend. Ist KOSTAL als PV-Quelle gewählt und liefert keine frischen Daten, nutzt die App den Sonnen-Wert. Der Fallback-Hinweis erklärt, dass das Überwachungsintervall aus der App-Konfiguration stammt; den Rückfallstrom konfigurierst du direkt an der Wallbox.

Verwende `deployment/application.properties.example` als Startpunkt. Die Vorlage nutzt `WALLBOX_ENABLED`, `WALLBOX_HOST`, `WALLBOX_PORT`, `KOSTAL_ENABLED`, `KOSTAL_HOST` und `KOSTAL_PORT`. Setze lokale Ziele nur privat mit Platzhaltern wie `<WALLBOX_IP>`, `<INVERTER_IP>` und `<PORT>`.

## 📊 RSOC – was ist das?

**RSOC** steht für **Relative State of Charge**.

Gemeint ist der aktuelle Ladezustand der Batterie in Prozent.

Beispiel:

- `RSOC = 20 %` → Batterie ist weitgehend leer
- `RSOC = 80 %` → Batterie ist gut gefüllt
- `RSOC = 100 %` → Batterie ist vollständig geladen

Zeus Charge Control nutzt diesen Wert, um Ladeentscheidungen zu treffen und Ladevorgänge automatisch zu beenden, wenn der Ziel-Ladezustand erreicht ist.

---

## ⚙️ Kernlogik

### 🔋 Dynamische Ladeplanung

Zeus Charge Control sucht günstige Strompreis-Zeitfenster und plant daraus mögliche Ladephasen.

Dabei werden unter anderem berücksichtigt:

- aktuelle und kommende Strompreise
- aktueller Ladezustand der Batterie
- konfigurierte Batteriekapazität
- maximale Ladeleistung
- optional verfügbare Wetterdaten

---

### 🔁 Automatische Re-Optimierung

Es gilt keine feste Preisobergrenze: Die Planung vergleicht verfügbare Preise und kann auch bei hohen Preisen Ladefenster auswählen.

Die Ladeplanung wird regelmäßig neu bewertet, zum Beispiel:

- bei neuen Preisupdates
- stündlich per Scheduler
- bei relevanten Zustandsänderungen der Batterie

So kann die Anwendung auf veränderte Preise, API-Daten oder Batteriezustände reagieren.

---

### 🧹 Automatische Entfernung geplanter Ladefenster

Zeus Charge Control kann geplante oder aktive Ladefenster automatisch entfernen beziehungsweise beenden, wenn sie nicht mehr sinnvoll sind.

Das kann zum Beispiel passieren, wenn:

- der gewünschte Ziel-RSOC bereits erreicht wurde
- ein Ladefenster abgelaufen ist
- neue Strompreise eine bessere Planung ermöglichen
- die Batterie oder API andere Zustände meldet als erwartet

**Warum ist das wichtig?**  
Ohne diese Bereinigung könnten alte oder überholte Ladeentscheidungen bestehen bleiben. Die automatische Entfernung sorgt dafür, dass die Planung aktuell bleibt und nicht unnötig weitergeladen wird.

---

## 📦 Voraussetzungen

- Java 21
- Maven 3.9 oder neuer
- PV-Batteriespeicher mit Sonnen API v2
- gültige lokale Konfiguration für Batterie, Strompreise und optionale Dienste

---

## ▶️ Build & Start

### Build

```bash
mvn clean package
```

Erzeugt ein vollständiges, ausführbares JAR unter `target/zeus-charge-control-4.0.0.jar`, einschließlich Java-Abhängigkeiten, Templates, CSS, JavaScript und sämtlicher Sprachdateien. `mvn clean verify` kann weiterhin für den vollständigen Maven-Lifecycle verwendet werden.

### Start im Entwicklungsmodus

Details zu den opt-in Wallbox- und KOSTAL-Funktionen: [Wallbox and KOSTAL configuration](./docs/kostal-integration.md).

```bash
mvn spring-boot:run
```

### Start als JAR

```bash
java -jar target/zeus-charge-control-4.0.0.jar
```

Die interne Konfiguration liegt unter `BOOT-INF/classes/application.properties`. Beim Austausch gegen eine vorhandene Konfiguration bleiben alle GUI-Texte im JAR verfügbar: Sie liegen zusammen mit den bisherigen Texten in `messages.properties`, `messages_de.properties` und `messages_en.properties`; `spring.messages.basename=messages` genügt weiterhin. Alternativ kann die eigene Konfiguration extern unter `config/application.properties` im Arbeitsverzeichnis liegen.

### Deployment-Paket erstellen

```powershell
.\scripts\package.ps1 -Ui -SmokeTest
```

Erstellt nach erfolgreichem Build und Tests **`dist/zeus-charge-control-4.0.0.zip`** samt SHA-256-Datei. Enthalten sind das ausführbare JAR, Windows-/Bash-Startskripte, Konfigurationsvorlage, Lizenzen und Build-Nachweis. Der Smoke-Test entpackt das echte ZIP in einen Pfad mit Leerzeichen und startet beide Launcher isoliert ohne Batterie-Zugriff. Für diesen zusätzlichen Test werden unter Windows Node.js ≥ 22 und Git Bash benötigt.

Auf dem Zielsystem genügt Java 21 oder neuer. ZIP entpacken, `config/application.properties.example` nach `config/application.properties` kopieren und anpassen, dann `start.bat` oder `bash start.sh` ausführen. Die Startskripte überschreiben keine Zugangsdaten. [Deployment-Anleitung](./docs/deployment.md)

---

## 🖥️ Web-UI

Öffne nach dem Start **http://localhost:8080/charging-status**; `/` leitet ebenfalls zur Übersicht weiter.

- **Speicherübersicht:** Ladezustand, verfügbare kWh, saisonales Ladeziel sowie Solarproduktion, Hausverbrauch und Batterieleistung.
- **Eindeutige Aktionen:** Automatik, Speicher pausieren und Netzladen starten/beenden. Netzladen benötigt eine ausdrückliche Bestätigung ohne Zeitlimit. Zustände wechseln nach der Rückmeldung des Dienstes.
- **Nachtruhe:** Kurzer, zustandsabhängiger Hinweis und bündige LED-/Textspalten für Entladeschutz und Netzladung. Die Nachtruhe verhindert Entladung; PV-, geplantes und manuelles Netzladen bleiben möglich. Nach dem Laden greift der Schutz erneut. Eine explizite Benutzerpause blockiert geplantes Laden. Start und Ende sind verschiedene ganze Stunden von 0 bis 23, auch über Mitternacht. GUI-Zeitänderungen gelten bis zum Neustart; An/Aus und ausstehende Rückgaben werden in `data/night-idle.state` gespeichert. `night.start`, `night.end` und `battery.nightChargingIdle` sind die Startvorgaben.
- **Preise & Planung:** Preisverlauf, Ladeplan und die fünf günstigsten zukünftigen Zeiträume, jeweils als Diagramm oder Tabelle. Die Preislinie zeigt die tatsächlichen Preisintervalle als Stufen. Abgelaufene Zeitfenster erscheinen nicht als nächste Preisempfehlung.
- **Preisbasis:** Börsenpreis netto oder Gesamtpreis mit konfigurierten Aufschlägen und Mehrwertsteuer, einheitlich für Karten, Tabellen, Diagramme und Bestätigungsdialog. Die Umschaltung verändert nur die Anzeige, nicht die Ladeoptimierung. Tarifwerte in `application.yml` prüfen.
- **Live-Status:** Aktualisierung alle zehn Sekunden ohne Seiten-Neuladen. Nicht gespeicherte Eingaben bleiben erhalten. Verbindungsprobleme werden sichtbar; Steueraktionen sind bis zur Wiederverbindung gesperrt. Fehlende Messwerte erscheinen als `—`.
- **Statuslichter und Logo:** 12-Pixel-LEDs ergänzen Klartext: Grün für Laden/Aktualität, Amber für Pause/Entladen/Warten, Cyan für aktiven Nachtschutz, Rot für Verbindungsfehler; inaktive LEDs sind ungefüllt. Eine kleine TT-Vektormarke erscheint im Kopfbereich und in der Navigation.
- **Browser-Cache:** CSS, JavaScript und Bilder haben inhaltsabhängige Versions-URLs und Cache-Revalidierung. Nach einem Update die Anwendung mit dem neuen JAR neu starten und die Seite laden.
- **Themes:** Nord, Midnight, Forest, Solar und Ember. Theme, Preisbasis, gewählter Tab und Tabellenansicht bleiben lokal im Browser gespeichert. Die bisherigen Theme-Schlüssel bleiben kompatibel.
- **Bedienbarkeit:** Deutsch/Englisch, Tastaturnavigation, sichtbarer Fokus, beschriftete Schalter, reduzierte Bewegung und Layouts von Smartphone bis Desktop.

### Lokal prüfen und ansehen

Java 21 mit aktuellem Sicherheits-Patch und Maven ≥ 3.9 verwenden. **`mvn -version` muss das gewünschte JDK zeigen**; ein altes `JAVA_HOME` kann trotz aktuellem `java -version` Java 17 auswählen.

Unter Windows wählt dieses Skript ein passendes JDK für den Prozess aus (zuerst `.tools/jdk21`, danach `JAVA_HOME` und Java im `PATH`):

```powershell
.\scripts\verify.ps1 -Clean       # Backend, Produktionskontext, HTTP/JSON und Datenbank
.\scripts\verify.ps1 -Ui          # zusätzlich Chromium-GUI-Tests und Screenshots
.\scripts\verify.ps1 -Preview     # isolierte Vorschau mit Beispieldaten auf Port 18080
```

Vorschau: **http://localhost:18080/charging-status?lang=de**. Sie verwendet ausschließlich simulierte Dienste und verbindet sich mit keiner Batterie. Mit `Strg+C` beenden. Diese Vorschau und ihre Test-Endpunkte sind nicht im ausgelieferten JAR enthalten.

Plattformübergreifend, mit korrekt gesetztem `JAVA_HOME` und Node.js ≥ 22 für die GUI-Tests:

```bash
mvn -B clean verify
npm ci --ignore-scripts
npx playwright install chromium
npm run test:ui
npm run format:check
```

Unter Linux bei Bedarf `npx playwright install --with-deps chromium` verwenden. Der Playwright-Server bindet nur an `localhost:18080`; der Port muss frei sein. Tests laufen auf echten Spring-/Thymeleaf-Seiten mit simulierten Hardwarediensten. Automatische Accessibility-Checks ergänzen die Funktionsprüfungen; sie ersetzen keine vollständige manuelle Barrierefreiheitsprüfung.

Screenshots neu erzeugen: `npm run screenshots`. Alle 18 Aufnahmen (fünf Themes und aktive Nachtruhe auf drei Geräteprofilen) liegen in [`images/screenshots`](./images/screenshots) und sind als Beispieldaten gekennzeichnet. Browserbibliotheken werden lokal ausgeliefert; Node.js und ein CDN sind für den Produktivbetrieb nicht erforderlich. Nach Paketupdates die eingebundenen Dateien mit `npm run vendor` synchronisieren.

---

## 🛡️ Stabilität & Fehlertoleranz

Die Anwendung ist darauf ausgelegt, bei externen Problemen möglichst kontrolliert zu reagieren.

Typische externe Fehlerquellen sind:

- nicht erreichbare Batterie-API
- fehlende oder fehlerhafte Strompreisdaten
- Ausfälle externer Dienste
- Netzwerkprobleme
- unvollständige Konfiguration

Trotzdem gilt:  
**Automatisierte Steuerung ersetzt kein Monitoring.** Der Betreiber sollte die Anlage regelmäßig prüfen.

---

## ⚠️ Rechtlicher Hinweis / Disclaimer

### Kein Produkt der Sonnen GmbH

Dieses Projekt steht in **keiner Verbindung zur Sonnen GmbH**.

Die Software:

- wurde **nicht** von der Sonnen GmbH entwickelt
- wird **nicht** von der Sonnen GmbH bereitgestellt
- wird **nicht** von der Sonnen GmbH unterstützt
- ist **kein offizielles Produkt** der Sonnen GmbH
- steht in **keinem Affiliate-, Partner- oder Sponsoring-Verhältnis** zur Sonnen GmbH

Alle Marken, Produktnamen und Unternehmensnamen gehören den jeweiligen Rechteinhabern und werden ausschließlich beschreibend verwendet.

Die Verwendung der Sonnen API erfolgt auf Grundlage der vom jeweiligen Betreiber eingerichteten und zugänglichen Schnittstellen. Der Betreiber ist selbst dafür verantwortlich, die Nutzungsbedingungen, technischen Vorgaben und rechtlichen Rahmenbedingungen der eingesetzten Schnittstellen einzuhalten.

---

### Nutzung auf eigene Verantwortung

Die Nutzung von Zeus Charge Control erfolgt **ausschließlich auf eigene Verantwortung**.

Der Betreiber der Installation ist insbesondere verantwortlich für:

- korrekte Konfiguration der Anwendung
- Prüfung der technischen Eignung der eigenen Anlage
- Überwachung des Betriebs
- Bewertung der automatisierten Ladeentscheidungen
- Einhaltung gesetzlicher, vertraglicher und technischer Vorgaben
- Prüfung möglicher Auswirkungen auf Garantie, Gewährleistung, Versicherung oder Herstellervorgaben

Automatisierte Steuerungen können unerwartetes Verhalten verursachen, insbesondere bei:

- fehlerhaften Konfigurationen
- falschen Leistungs- oder Kapazitätswerten
- unvollständigen oder fehlerhaften Marktdaten
- API-Ausfällen
- Kommunikationsproblemen
- Änderungen an externen Schnittstellen
- Firmware- oder Softwareänderungen am Batteriesystem

---

### Keine Gewährleistung

Diese Software wird **„wie sie ist“ („as is“) und ohne Gewährleistung** bereitgestellt.

Es wird insbesondere keine Gewähr übernommen für:

- Richtigkeit, Vollständigkeit oder Aktualität von Marktdaten
- Verfügbarkeit externer APIs oder Dienste
- fehlerfreie oder unterbrechungsfreie Funktion
- wirtschaftliche Vorteile oder Stromkosteneinsparungen
- technische Eignung für einen bestimmten Zweck
- Kompatibilität mit bestimmten Anlagen, Firmwareständen oder API-Versionen

---

### Haftungsbeschränkung

Soweit gesetzlich zulässig, ist eine Haftung der Projektbeteiligten für Schäden ausgeschlossen, die aus der Nutzung, Fehlkonfiguration oder Nichtverfügbarkeit der Software entstehen.

Dies umfasst insbesondere:

- Datenverluste
- Fehlfunktionen der Ladeplanung
- wirtschaftliche Nachteile
- höhere Stromkosten
- technische Störungen
- Betriebsunterbrechungen
- Schäden durch fehlerhafte oder unerwartete Steuerungsentscheidungen

Gesetzlich zwingende Haftungstatbestände bleiben unberührt.

---

### Kein Einsatz in sicherheitskritischen Bereichen

Zeus Charge Control ist **nicht für sicherheitskritische, medizinische, netzrelevante oder anderweitig kritische Anwendungen geeignet**.

Die Anwendung dient der privaten beziehungsweise eigenverantwortlichen Optimierung eines unterstützten PV-Batteriespeichers. Sie ersetzt keine zertifizierte Steuerung, kein Energiemanagementsystem mit Sicherheitsfunktion und keine fachliche Prüfung durch qualifizierte Personen.

---

## 📄 Lizenz

Die Infoseite unter `/license?lang=de` nennt die eingebundenen Komponenten und ihre Lizenzen. Originaltexte werden unter `/vendor-licenses/` lokal ausgeliefert; Roboto und die Font-Awesome-Schrift stehen unter SIL OFL 1.1. [Abhängigkeiten und Lizenzen](./docs/dependencies.md).

Dieses Projekt steht unter der **Apache License 2.0**.

Details findest du in der Lizenzdatei des Projekts.

---

# 🇬🇧 English Documentation

## ⚠️ Important Notice

**Zeus Charge Control currently supports only PV battery storage systems with Sonnen API v2.**

Other battery-control protocols are not supported. Separate KOSTAL readout and ETREL INCH wallbox control are optional and experimental.

👉 **Production use may be possible, but it is always at the operator's own responsibility.**  
Whether this application is suitable for a specific installation depends on the actual system, configuration, available interfaces and ongoing monitoring by the operator.

Configuration, monitoring and evaluation of automated charging decisions are the responsibility of the respective system operator.

---

## 🧠 What is Zeus Charge Control?

**Zeus Charge Control** is a **Java/Spring Boot application** for intelligent charging control of a PV battery storage system.

The application uses dynamic electricity prices, the current battery state and optional weather data to identify low-price charging windows and control the battery accordingly.

In short:  
**When electricity is particularly cheap, Zeus Charge Control can charge the battery in a targeted way – provided your configuration and installation are suitable.**

---

## 👥 Who is this project for?

Zeus Charge Control is intended for technically experienced operators of supported PV battery storage systems with **Sonnen API v2** who want to use dynamic electricity prices and automate charging decisions under their own responsibility.

The project is especially suitable for users who:

- operate a supported Sonnen PV battery storage system
- have access to the Sonnen API v2 of their installation
- want to use dynamic electricity tariffs or market price data
- can safely evaluate technical configuration parameters
- are willing to actively monitor the application during operation

This project is not intended for users expecting a universal plug-and-play solution without technical verification, configuration or monitoring.

---

## 🔋 Supported Basis

Currently technically supported:

- ✅ PV battery storage systems with **Sonnen API v2**

Currently not supported:

- ❌ other battery storage systems without Sonnen API v2
- ❌ universal inverter control
- ❌ full energy management systems
- ❌ safety-critical or grid-relevant control functions

---

## 🚫 What Zeus Charge Control does not do

Zeus Charge Control is not a full energy management system and does not replace professional verification of your own installation.

The application:

- does not guarantee electricity cost savings
- does not automatically detect every technical detail of your installation
- does not replace monitoring by the operator
- is not official software from Sonnen GmbH
- is not intended for safety-critical, medical or grid-relevant control tasks
- does not replace certified control systems or qualified professional assessment

---

## 🚀 Features

- ⚡ Dynamic charging planning based on electricity prices
- 📉 Optimization for low-price market periods
- 🔋 Control logic that considers the current battery state
- 🌤️ Optional weather integration
- 🎛️ Manual control via the web UI
- 🎨 Multiple modern UI themes
- 🔄 Event-based and scheduled re-optimization
- 🛡️ Robust behavior in case of API or data problems

---

## 🔧 Battery Configuration

The application must be adapted to your real battery installation. The battery address, authentication and technical performance values are especially important.
The neutral example values below match the deployment template. Please adjust them to your installation.

```properties
battery.url=${BATTERY_URL:}
battery.authToken=${BATTERY_AUTH_TOKEN:}

battery.inverter.max.watts=${BATTERY_INVERTER_MAX_WATTS:5000}
battery.grid.import.limit.watts=${BATTERY_GRID_IMPORT_LIMIT_WATTS:5000}
battery.capacity.installed-modules=${BATTERY_INSTALLED_MODULES:1}
battery.capacity.module-usable-capacity-wh=${BATTERY_MODULE_USABLE_CAPACITY_WH:5000}
```

### What do these values mean?

| Setting | Meaning |
|---|---|
| `battery.url` | Address of your Sonnen battery in the local or reachable network |
| `battery.authToken` | Token for accessing the Sonnen API |
| `battery.inverter.max.watts` | Maximum charging/discharging power of the inverter in watts |
| `battery.grid.import.limit.watts` | Example battery grid import limit in watts |
| `battery.capacity.installed-modules` | Number of example modules |
| `battery.capacity.module-usable-capacity-wh` | Example usable capacity per module in watt-hours |

👉 **These values must match your real installation.**  
Incorrect capacities, incorrect power values or a wrong API address may result in unreliable charging decisions.

---

### Optional Wallbox and KOSTAL integrations

> **Support for the KOSTAL inverter and the ETREL INCH wallbox is EXPERIMENTAL and optional. Use at your own risk.**

Wallbox control is optional and disabled by default. Enable it in the private configuration after checking the hostname and port. The dashboard lets you change the mode and Smart limits and saves those choices. A saved dashboard choice takes precedence over WALLBOX_MODE and the property default.

- **ECO** uses PV surplus without deliberately discharging the battery.
- **SMART** combines PV surplus with permitted battery discharge down to the configured SoC reserve.
- **POWER** aims for the configured maximum charging current regardless of PV surplus; an enabled site limit still applies.

ECO and SMART adjust the target in whole amps with hysteresis. If available power stays below the configured minimum current for the configured pause delay, the app pauses charging. It resumes as soon as enough power is available again.

At startup and after reconnecting, the app runs a read-only self-test. The reported model and software version appear in the diagnostic logs and the dashboard diagnostics panel.

A status chip shows whether there is no session, the setpoint is being applied, it is active, or the wallbox is ignoring it. If the app detects that current is still flowing while the wallbox does not respond to the target, it shows a prominent red warning recommending that you unplug and reconnect the charging connector once. The app does not take automatic corrective action.

The updated widgets show the requested target, the current applied by the wallbox, and measured L1/L2/L3 currents on one line. The phase display waits for stable measurements. Diagnostics include the model, version, the highest current measured in the session, and other raw readings.

KOSTAL integration remains read-only. If KOSTAL is selected as the PV source and fresh data is unavailable, the app falls back to Sonnen data. The fallback notice explains that the monitored interval comes from app configuration; configure the fallback current on the wallbox itself.

Use deployment/application.properties.example as a starting point. It uses `WALLBOX_ENABLED`, `WALLBOX_HOST`, `WALLBOX_PORT`, `KOSTAL_ENABLED`, `KOSTAL_HOST` and `KOSTAL_PORT`. Set local targets only in private configuration using placeholders such as `<WALLBOX_IP>`, `<INVERTER_IP>` and `<PORT>`.

## 📊 RSOC – what does it mean?

**RSOC** stands for **Relative State of Charge**.

It describes the current battery state of charge as a percentage.

Example:

- `RSOC = 20 %` → battery is mostly empty
- `RSOC = 80 %` → battery is well charged
- `RSOC = 100 %` → battery is fully charged

Zeus Charge Control uses this value to make charging decisions and to stop charging automatically once the target state of charge has been reached.

---

## ⚙️ Core Logic

### 🔋 Dynamic Charging Planning

Zeus Charge Control searches for low-price electricity windows and plans possible charging phases based on them.

Among other factors, the application considers:

- current and upcoming electricity prices
- current battery state of charge
- configured battery capacity
- maximum charging power
- optional weather data

---

### 🔁 Automatic Re-Optimization

There is no fixed price cap: the planner compares available prices and can select charging windows even when prices are high.

The charging plan is regularly re-evaluated, for example:

- when new price data becomes available
- hourly via scheduler
- when relevant battery state changes occur

This allows the application to react to changing prices, API data or battery states.

---

### 🧹 Automatic Removal of Planned Charging Windows

Zeus Charge Control can automatically remove or stop planned or active charging windows when they are no longer useful.

This may happen, for example, when:

- the desired target RSOC has already been reached
- a charging window has expired
- new electricity prices allow a better plan
- the battery or API reports unexpected states

**Why is this important?**  
Without this cleanup, outdated or obsolete charging decisions could remain active. Automatic removal helps keep the plan current and prevents unnecessary continued charging.

---

## 📦 Requirements

- Java 21
- Maven 3.9 or newer
- PV battery storage system with Sonnen API v2
- valid local configuration for battery, electricity prices and optional services

---

## ▶️ Build & Start

### Build

```bash
mvn clean package
```

Creates a complete executable `target/zeus-charge-control-4.0.0.jar`, including Java dependencies, templates, CSS, JavaScript and all translations. `mvn clean verify` remains available for the full Maven lifecycle.

### Start in development mode

```bash
mvn spring-boot:run
```

### Start as JAR

```bash
java -jar target/zeus-charge-control-4.0.0.jar
```

The internal configuration is `BOOT-INF/classes/application.properties`. Replacing it with an existing configuration preserves all GUI translations: they share the existing `messages.properties`, `messages_de.properties` and `messages_en.properties` bundles, so `spring.messages.basename=messages` still works. Alternatively, keep operator settings externally in `config/application.properties` relative to the working directory.

### Create a deployment package

```powershell
.\scripts\package.ps1 -Ui -SmokeTest
```

After a successful build and verification, this produces **`dist/zeus-charge-control-4.0.0.zip`** and its SHA-256 file. The ZIP contains the executable JAR, Windows/Bash launchers, configuration example, licenses and build metadata. The extra smoke test extracts the real archive into a path containing spaces and runs both launchers with isolated services. On Windows, this check needs Node.js ≥ 22 and Git Bash.

The target needs only Java 21 or newer. Extract, copy `config/application.properties.example` to `config/application.properties`, review the settings and run `start.bat` or `bash start.sh`. Launchers preserve existing credentials and environment variables. [Deployment instructions](./docs/deployment.md)

---

## 🖥️ Web UI

Open **http://localhost:8080/charging-status** after starting the application; `/` redirects to the dashboard.

- **Storage overview:** state of charge, remaining kWh, seasonal target, solar production, household consumption and battery power.
- **Clear actions:** automatic control, pause battery and start/stop grid charging. Starting requires explicit confirmation without a timeout. Controls reflect the service's acknowledged state.
- **Quiet hours:** a short state-dependent explanation and aligned LED/text columns distinguish discharge protection from grid charging. Protection permits solar, scheduled and manual grid charging and resumes afterwards. An explicit user pause blocks scheduled charging. Set distinct whole hours from 0 to 23, including overnight windows. GUI hour changes last until restart; the enabled state and pending handback persist in `data/night-idle.state`. Startup defaults remain `night.start`, `night.end` and `battery.nightChargingIdle`.
- **Prices & planning:** stepped interval prices, charging schedules and the five cheapest future windows, each available as a chart or table. Expired intervals are excluded from the next-price recommendation.
- **Price basis:** net market price or total price including configured surcharges and VAT, consistently applied to cards, tables, charts and confirmation. This is a display setting and does not change the charging optimizer. Review your tariff values in `application.yml`.
- **Live updates:** refresh every ten seconds without page navigation; unsaved input survives polling. A visible connection warning disables commands until recovery. Missing readings appear as `—`.
- **Status lights and branding:** 12-pixel LEDs complement text: green for charging/current data, amber for pause/discharge/waiting, cyan for active night protection and red for connection failure; inactive LEDs are unfilled. A small TT vector mark appears in the header and navigation.
- **Browser cache:** CSS, JavaScript and images use content-versioned URLs and cache revalidation. Restart with the updated JAR and reload the page after an update.
- **Themes:** Nord, Midnight, Forest, Solar and Ember. Theme, price basis, active tab and table view persist in browser storage. Previous theme keys remain compatible.
- **Accessibility:** German/English, keyboard navigation, visible focus, labelled switches, reduced motion and responsive layouts.

### Local verification and preview

Use Java 21 with current security updates and Maven ≥ 3.9. Check **`mvn -version`**, because an outdated `JAVA_HOME` may select Java 17 even when `java -version` shows Java 21.

On Windows, the helper selects a suitable JDK for the process, preferring `.tools/jdk21`, then `JAVA_HOME` and Java on `PATH`:

```powershell
.\scripts\verify.ps1 -Clean       # backend, production wiring, HTTP/JSON and database
.\scripts\verify.ps1 -Ui          # also Chromium UI tests and screenshots
.\scripts\verify.ps1 -Preview     # isolated sample-data preview on port 18080
```

Preview: **http://localhost:18080/charging-status?lang=en**. It uses simulated services and never connects to a battery. Stop with `Ctrl+C`. The preview and its test endpoints are excluded from the release JAR.

Cross-platform, with the correct `JAVA_HOME` and Node.js ≥ 22 for browser tests:

```bash
mvn -B clean verify
npm ci --ignore-scripts
npx playwright install chromium
npm run test:ui
npm run format:check
```

On Linux, use `npx playwright install --with-deps chromium` if browser system packages are missing. Port `localhost:18080` must be available. Tests exercise real Spring/Thymeleaf pages with simulated hardware services. Automated accessibility checks complement functional tests and do not constitute a complete manual accessibility audit.

Regenerate all 18 labelled sample screenshots (five themes and active quiet hours across three device profiles) with `npm run screenshots`; files are in [`images/screenshots`](./images/screenshots). Browser dependencies ship locally, so production requires neither Node.js nor a CDN. Run `npm run vendor` after browser package upgrades to update checked-in assets.

---

## 🛡️ Stability & Fault Tolerance

The application is designed to react as safely and predictably as possible to external problems.

Typical external error sources include:

- unreachable battery API
- missing or incorrect electricity price data
- outages of external services
- network problems
- incomplete configuration

Nevertheless:  
**Automated control does not replace monitoring.** The operator should check the system regularly.

---

## ⚠️ Legal Notice / Disclaimer

### Not a product of Sonnen GmbH

This project is **not affiliated with Sonnen GmbH**.

The software:

- was **not** developed by Sonnen GmbH
- is **not** provided by Sonnen GmbH
- is **not** supported by Sonnen GmbH
- is **not** an official product of Sonnen GmbH
- has **no affiliate, partner or sponsorship relationship** with Sonnen GmbH

All trademarks, product names and company names belong to their respective owners and are used for descriptive purposes only.

Use of the Sonnen API is based on the interfaces configured and made accessible by the respective operator. The operator is responsible for complying with the terms of use, technical requirements and legal framework of the interfaces being used.

---

### Use at your own responsibility

Use of Zeus Charge Control is **entirely at your own responsibility**.

The system operator is especially responsible for:

- correct configuration of the application
- verifying the technical suitability of the installation
- monitoring operation
- evaluating automated charging decisions
- complying with legal, contractual and technical requirements
- checking possible effects on warranty, insurance or manufacturer requirements

Automated control may cause unexpected behavior, especially in case of:

- incorrect configuration
- incorrect power or capacity values
- incomplete or incorrect market data
- API outages
- communication problems
- changes to external interfaces
- firmware or software changes in the battery system

---

### No warranty

This software is provided **“as is” and without warranty**.

In particular, no warranty is given for:

- correctness, completeness or timeliness of market data
- availability of external APIs or services
- error-free or uninterrupted operation
- economic benefits or electricity cost savings
- technical suitability for a specific purpose
- compatibility with specific installations, firmware versions or API versions

---

### Limitation of liability

To the extent permitted by law, liability of the project contributors for damages resulting from the use, misconfiguration or unavailability of the software is excluded.

This includes, in particular:

- data loss
- charging plan malfunctions
- economic disadvantages
- higher electricity costs
- technical faults
- operational interruptions
- damage caused by incorrect or unexpected control decisions

Mandatory statutory liability remains unaffected.

---

### No use in safety-critical areas

Zeus Charge Control is **not suitable for safety-critical, medical, grid-relevant or otherwise critical applications**.

The application is intended for private or self-responsible optimization of a supported PV battery storage system. It does not replace certified control systems, energy management systems with safety functions or professional assessment by qualified persons.

---

## 📄 License

The in-app page `/license?lang=en` lists bundled components and licences. Original notices are served locally under `/vendor-licenses/`; Roboto and the Font Awesome font use SIL OFL 1.1. [Dependencies and licences](./docs/dependencies.md).

This project is licensed under the **Apache License 2.0**.

See the project license file for details.
