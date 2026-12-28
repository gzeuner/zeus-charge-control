# Batteriesteuerung mit EM_OperatingMode

[English version](battery-control.en.md) · [Dokumentationsübersicht](README.md)

Zeus steuert die Sonnen-Batterie und die separat angebundene Modbus-Wallbox. Modus 11 muss dafür nicht erhalten bleiben. Diese Implementierung schaltet ausschließlich zwischen **1 (Manuell)** und **2 (Automatik/Eigenverbrauch)**. Sie schreibt weder 10 noch 11 und versucht insbesondere keine Wiederherstellung von 11.

## Analyse der bisherigen Versionen

Die lokale Git-Historie wurde mit der GitHub-Historie abgeglichen:

| Version / Commit | Verwendung |
| --- | --- |
| [efb6ac1](https://github.com/gzeuner/zeus-charge-control/commit/efb6ac1) / [39d3280](https://github.com/gzeuner/zeus-charge-control/commit/39d3280) | Frühere Implementierungen verwenden Konfigurationsschreibzugriffe für die Betriebsmodi. |
| [6074228, Juli 2025](https://github.com/gzeuner/zeus-charge-control/commit/6074228a38d670d6431ce591a1088d2213d3fc94) | Konstanten für 1, 2, 10 und 11. Tatsächlich wird zum Laden auf 1 und zur Rückgabe auf 2 geschaltet. 10 und 11 sind hier nur deklarierte Konstanten. Wetterabhängige Anpassungen können ebenfalls die Rückgabe an Automatik auslösen. |
| [370c2dd, Dezember 2025](https://github.com/gzeuner/zeus-charge-control/commit/370c2dd84e8ada740bdeb9337eace786c9ec775b) | Wechsel auf Setpoint-Steuerung: Aktivierung von Manuell wird zum No-op; Rückgabe erfolgt über einen 0-W-Setpoint. Regelmäßige Refreshes halten externe Steuerung in nichtmanuellen Modi aktiv. |
| [ee55d48](https://github.com/gzeuner/zeus-charge-control/commit/ee55d48) | Die spätere Schutzänderung sperrt alle Schreibzugriffe auf `EM_OperatingMode`, um den auf der Batterie gewählten Modus zu erhalten. Diese Sperre wird jetzt für 1 und 2 gezielt aufgehoben. |

Die API-Beschreibung der Sonnen-Schnittstelle nennt für `POST /api/v2/setpoint/{direction}/{watts}`: In nichtmanuellen Modi gilt der Remote-Timeout (standardmäßig 30 Sekunden); in Manuell entfällt diese Zeitbeschränkung. Betriebsmodus-Schreibzugriffe verwenden `PUT /api/v2/configurations` mit `application/x-www-form-urlencoded`. Ein aktives VPP kann Schreibzugriffe ablehnen. Die Spezifikation nennt 11 als schreibbar, was die beobachtete Einschränkung der konkreten Anlage nicht widerlegt. Zeus verlässt sich deshalb nicht auf eine Rückkehr zu 11.

## Neues Verhalten

| Situation | Verhalten |
| --- | --- |
| Geplante oder explizit gestartete Netzladung | Vorhandenen Sollwert vor dem Moduswechsel neutralisieren, Manuell (1) setzen, Modus zurücklesen, begrenzten Lade-Sollwert senden. |
| Explizite Benutzerpause | In Manuell (1) auf 0 W setzen; Laden und Entladen pausieren. |
| Nacht-Leerlauf / Nachtsperre | In Manuell (1) Entladung verhindern, aber verfügbaren PV-Überschuss als Ladeleistung zulassen. Geplantes und manuelles Laden haben Vorrang. |
| Ladeende, Ziel erreicht, explizite Rückgabe | Innerhalb der aktivierten Nachtsperre diese wieder aufnehmen; andernfalls externen Sollwert neutralisieren und Automatik (2) bestätigen. |
| Sollwert unverändert | Modus und Ladebedarf weiter prüfen; identischen Setpoint nicht erneut schreiben. Änderungen an PV-Überschuss oder Netzladegrenze können einen neuen Sollwert auslösen. |
| Fehlgeschlagener Moduswechsel oder Setpoint | Keine erfolgreiche Ladung melden. Eine vorherige explizite Benutzerpause möglichst durch bestätigte 0 W in Manuell wiederherstellen, sonst Rückgabe an Automatik versuchen. Fehlgeschlagene Rückgaben werden durch den Monitor wiederholt und blockieren neue Übernahmen. |
| Neustart | Vor der automatischen Steuerung einen eventuell dauerhaft verbliebenen manuellen Sollwert neutralisieren und an Automatik zurückgeben. Eine bewusste Benutzeraktion kann zuvor direkt neue Kontrolle übernehmen. |
| Reguläres Herunterfahren | Rückgabe an Automatik versuchen. Nach einem Prozessabbruch erfolgt diese beim nächsten Start. |
| Benutzer wechselt während eines Ladefensters auf Automatik | Alte Hold-Callbacks dürfen keine weitere Ladung übernehmen. Die konfigurierte Nachtsperre bleibt wirksam; spätere neue Ladeentscheidungen bleiben möglich. |

Die Leistung wird weiterhin über einen Setpoint vorgegeben: Der Modus allein legt keine Ladewattzahl fest. Die regelmäßige Prüfung bleibt für SoC-Grenzen, PV-Leistungsanpassungen und Fehlererkennung notwendig; identische Setpoint-Refreshes entfallen. Im Modus 2 übernimmt das Sonnen-Energiemanagement den Eigenverbrauch. Die Wallbox wird unabhängig davon weiter über Zeus/Modbus gesteuert.

**API-Einschränkung:** Laut der angehängten Spezifikation darf Modus 2 bei einer **sonnenBatterie 10 Hybrid** nicht verwendet werden. Die hier beschriebene 1/2-Steuerung ist dafür nicht geeignet. `battery.operating-mode.enabled=false` erhält den bisherigen Setpoint-Betrieb. Ein abgeschalteter Moduswechsel stellt einen zuvor verlassenen Modus 11 nicht wieder her.

## Ladeplanung: günstig bevorzugen, notwendigen Bedarf decken

- Ein günstigeres Fenster darf nur gewählt werden, wenn die prognostizierte Reserve einschließlich Puffer erhalten bleibt und die verbleibenden Fenster genügend nutzbare Energie liefern. Deckt die Prognose Hauslast und Abstand zum saisonalen Richtwert nicht durch PV, wird die fehlende Energie höher bewertet. Dann werden auch mäßig teure Netzstunden genutzt, weiterhin die günstigsten ausreichenden Stunden. Preise über diesem erhöhten Wert werden abgelehnt. Winter ohne Wetterprognose gilt als ohne PV. Deckt die Prognose den Bedarf, bleibt der niedrigere Schönwetter-Wert, damit teure Netzladung unterbleibt. Eine stündliche Prognose wird je Stunde mit der Hauslast verrechnet; Überschuss zählt bis zur saisonalen Grenze. Eine dunkle Stunde behält den vollen Verbrauch, auch wenn eine spätere Stunde Sonne bringt.
- Die Prognose berücksichtigt den historischen Verbrauch, einen jüngsten Entladetrend und die aktuelle Hauslast abzüglich PV. Frühere Ladephasen dürfen einen aktuellen hohen Verbrauch nicht verdecken.
- Ladeverluste, tatsächliche Intervalllängen und Verbrauch in Lücken zwischen späteren Fenstern werden berücksichtigt; überlappende Fenster werden energetisch nicht doppelt gezählt.
- Der SoC-Monitor prüft den Bedarf auch ohne aktives Ladefenster oder verfügbare Preise. Wenn die Reserve plus Puffer schon erreicht ist oder bis zum nächsten Planfenster gefährdet wäre, startet eine Bedarfsladung unabhängig vom Preis. Ohne Plan gilt der konfigurierbare Bedarfshorizont. Nach Erholung der Reserve wird wieder an die konfigurierte Automatik/Nachtsperre zurückgegeben; das saisonale Ladeziel bleibt die Obergrenze für Netzladung. PV-Ladung wird von der Nachtsperre nicht auf dieses Netzladeziel begrenzt.
- Eine explizite Benutzerpause und explizites manuelles Laden behalten Vorrang. Nacht-Leerlauf kann durch erforderliche Bedarfsladung unterbrochen werden. Ein noch aktives temporäres Grid-Guard-Limit muss vor Ladebeginn auslaufen.

Das ist eine konservative Prognose, keine Garantie zukünftiger Hauslast oder PV-Produktion. Ein vollständiger Stromausfall des Steuerungsrechners kann in Modus 1 einen dauerhaften Setpoint hinterlassen, bis die Anwendung wieder läuft oder extern eingegriffen wird. Eine abgesicherte Stromversorgung des Steuerungsrechners und Betriebsüberwachung sind deshalb bei dieser Betriebsart relevant.

## Nachtsperre, Parallelbetrieb und Wetter

Die aktivierte Nachtsperre gilt ausschließlich zwischen `night.start` und `night.end`, auch über Mitternacht. Sie hat einen eigenen Steuerungszustand und ist von der expliziten Benutzerpause getrennt. Ohne PV-Überschuss verhindert ein 0-W-Sollwert in Manuell die Entladung. Mit PV-Überschuss wird dieser bis zur Batterie-Wechselrichtergrenze zum Laden freigegeben. Geplantes, manuelles und notwendiges bedarfsabhängiges Netzladen dürfen die Nachtsperre übernehmen. Nach Ladeende oder Erreichen des Netzladeziels wird die Entladesperre innerhalb des Zeitfensters wiederhergestellt. Eine noch laufende Ladung wird am Ende der Nachtsperre nicht abgebrochen. Auch nachfolgende Ladezyklen bleiben möglich.

Es gibt keinen festen Abschaltpunkt um 05:45. Der frühere zusätzliche Abstand für späte Ladefenster (`scheduling.night.latestStart.offset.minutes`) wurde entfernt; dieser Eintrag kann aus vorhandenen Konfigurationen gelöscht werden. Die Nachtsperre endet ausschließlich zur eingestellten Endezeit. Ihre Endaufgabe wird für jede folgende Nacht erneut eingeplant.

Die Batterieleistungsgrenzen beziehen sich allein auf die Batterie. Die Wallbox kann im Modus `POWER` parallel ihre volle konfigurierte und von der Hardware freigegebene Leistung anfordern. Für diesen Betrieb müssen `battery.inverter.max.watts` und `battery.grid.import.limit.watts` zur tatsächlichen Batterie-Maximalleistung passen und die optionale gemeinsame Softwaregrenze `wallbox.grid-limit-watts` auf `0` stehen. Eine bewusst konfigurierte positive Anschlussgrenze wird weiter respektiert. `ECO` und `SMART` behalten ihre PV-/Reserve-Regeln. Die physisch verfügbare Anschlussleistung und Gerätefreigaben bleiben die tatsächlichen Grenzen; Software kann darüber hinaus keine Leistung bereitstellen.

Tagsüber beeinflusst Cloudcover die reale Ladeentscheidung bereits über das Warten auf PV. Die erweiterte Prüfung verlangt zusätzlich eine Mindeststrahlung (standardmäßig 150 W/m²), berücksichtigt auch die bereits laufende sonnige Stunde und prüft vor jeder weiteren Verzögerung Reserve und verbleibende nutzbare Ladezeit. Eine verschlechterte Prognose hebt eine vorherige Warteentscheidung wieder auf. Die Wartefrist bleibt an den ursprünglichen Ladefensterbeginn und dessen Ende gebunden; sie wandert nicht unbegrenzt mit. Wetterausfall, fehlende Koordinaten oder unvollständige/veraltete Prognosen führen zur regulären Preis-/Bedarfsplanung. Explizites manuelles Laden wartet nicht auf Wetter oder günstigere Preise. Eine vollständige Prognose senkt im adaptiven Plan den Richtwert für diese Planung und liefert die PV stundenweise. Die gespeicherten Saisonziele bleiben unverändert. Ohne adaptiven Plan wird dieselbe Vorschau nur protokolliert.

```properties
battery.nightChargingIdle=true
night.start=22
night.end=6

# Beispiel für 5-kW-Batterie; an die tatsächlichen Gerätegrenzen anpassen
battery.inverter.max.watts=5000
battery.grid.import.limit.watts=5000
wallbox.mode=POWER
wallbox.grid-limit-watts=0

battery.pv.only.enabled=true
weather.api.enabled=true
weather.api.latitude=<eigener Breitengrad>
weather.api.longitude=<eigener Laengengrad>
weather.sunny-threshold=40
weather.wait.min.radiation.wm2=150
weather.wait.max.minutes=120
weather.wait.min.rsoc=45
```

Die Koordinaten müssen durch echte Dezimalzahlen ersetzt werden. Vorhandene über die Oberfläche gespeicherte Nacht-/Wallbox-Einstellungen haben weiterhin Vorrang vor den Startvorgaben; sie sollten dort ebenfalls geprüft werden.

## application.properties

In der eigenen externen `config/application.properties` ergänzen bzw. prüfen:

```properties
# Neue Modussteuerung: Manuell (1) / Automatik (2), standardmäßig aktiv
battery.operating-mode.enabled=true

# Nutzbare Ladeenergie für die Planung (0 < Wert <= 1)
battery.charging.efficiency=0.9

# Beispielwerte: an die Anlage und gewünschte Reserve anpassen
battery.rsoc.min.floor=20
scheduling.reserve.buffer.pct=5
scheduling.demand.lookahead.minutes=120

# Vorhandene Überwachung beibehalten
battery.automatic.mode.check.interval=60000
battery.hold.interval.seconds=15
battery.setpoint.refresh.ms=0
```

20 % Untergrenze plus 5 Prozentpunkte Puffer ergibt eine Bedarfsschwelle von 25 %. Die Prüfung kann schon oberhalb davon Ladung anfordern, wenn die Prognose bis zum nächsten Planfenster unsicher wird. `battery.setpoint.refresh.ms=0` verwendet das Hold-Prüfintervall; es schaltet die Überwachung nicht ab. `battery.night.pause.watts` wird nur noch im Kompatibilitätsbetrieb ohne Modussteuerung verwendet. Batterieadresse, Token, tatsächliche Wechselrichterleistung, Netzladegrenze, nutzbare Kapazität und saisonale Ladeziele bleiben anlagenspezifisch einzustellen. Bestehende Zugangsdaten werden nicht geändert.

Eine laufende Bedarfsladung verwendet zum Beenden einen zusätzlichen Puffer derselben Größe (mindestens einen Prozentpunkt), um häufiges Ein-/Ausschalten zu vermeiden.

Die vollständige Vorlage steht in [deployment/application.properties.example](../deployment/application.properties.example).

## Prüfung

Automatisierte HTTP-Vertragstests prüfen Modus 11 → 1 → 2, Formulardaten und Authentifizierung, Modusrücklesung, unterdrückte Duplikate, 0-W-Pause, Fremdänderungen, Ablehnungen, Fehler beim Setpoint, Wiederholungen und Neustart. Planungstests decken Reservebedarf ohne Preise, Benutzerpriorität, temporäre Limits, Verbrauchssprünge, Ladeverluste und Lücken zwischen Fenstern ab. Die Folgeprüfung umfasst Nachtsperre mit PV-Ladung, wiederholte Nacht-Ladezyklen, unabhängige volle Batterie-/Wallbox-Leistung, täglichen Nachtabschluss und Cloudcover-Wartebedingungen. Der Stand vom 11. Dezember 2026 wurde mit **166 Backendtests und 102 Browserprüfungen** geprüft; die anschließende reine LED-Ausrichtung bestand zusätzlich 30 fokussierte Browserprüfungen. Neuere Prüfungen stehen im verlinkten Bericht. [Prüfbericht](verification.md).

Es werden keine Befehle an eine reale Batterie oder Wallbox gesendet. Die Wirkung auf die konkrete Hardware und deren Firmware muss im Anlagenbetrieb beobachtet werden.

## English summary

Zeus switches between Manual (1) for persistent charging/zero-watt pause and Automatic self-consumption (2) for handback. Mode 11 is never written or restored. Mode changes require status readback; failed handbacks are retried, startup clears orphaned persistent commands, and identical setpoints are not refreshed. Monitoring remains active for SoC and changing power targets. Reserve risk can override price/PV deferral and trigger charging outside the plan, while explicit user pause retains priority. Planning includes current net household load, recent discharge, charging efficiency and gaps between windows. A complete forecast credits solar hour by hour and raises the value of energy that remains uncovered, especially in winter. The stored seasonal targets stay unchanged. Configure the properties above for your installation. The attached API excludes mode 2 on sonnenBatterie 10 Hybrid; use the compatibility setting there. Offline tests cannot establish actual hardware/firmware behavior.

Night protection only prevents discharge and still permits PV, scheduled and manual charging. It resumes after a charging cycle until the configured end time, with no early-morning cutoff. POWER-mode EV charging has independent configured/hardware ceilings; the optional aggregate import cap remains configurable. Cloud-cover deferral also requires adequate radiation, reserve and remaining charging time.
