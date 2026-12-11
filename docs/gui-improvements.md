# GUI-Überarbeitung · 11. Dezember 2026

[English version](gui-improvements.en.md) · [Dokumentationsübersicht](README.md)

## Analyse und Umsetzung

Das vorhandene Dashboard mit fünf Themes, lokal ausgelieferten Browser-Ressourcen und isolierten Spring-/Playwright-Tests bleibt die Grundlage. Die Überarbeitung konzentriert sich auf die Erkennbarkeit der Betriebszustände und die Erklärung der Nachtruhe.

- **TT-Marke:** Kleine SVG-Adaption des TT-Monitor-Motivs aus der Logo-Vorlage im Kopfbereich (44 px, auf Smartphones 34 px) und in der seitlichen Navigation (40 px). Der bestehende Produktname bleibt erhalten. Die vereinfachte Vektormarke ist bei dieser Größe lesbar und benötigt keine zusätzliche Bibliothek oder externe Anfrage.
- **Statuslichter:** Grün für Laden/Aktualität, Amber für Entladen/Pause beziehungsweise wartende Zustände, Cyan für laufenden Nachtschutz, Rot für Verbindungsfehler. Inaktive LEDs erscheinen als ungefüllter Kreis. Beschriftung, Auswahlhaken und `aria-pressed`/`aria-checked` ergänzen die Farben. Die LEDs blinken nicht.
- **Bedienung:** Aktive Steuerungsbuttons bekommen einen farbigen Rand. Eine Auswahl wird erst nach Rückmeldung des Backends angezeigt; vorhandene Bestätigungsdialoge und Fehlerrückmeldungen bleiben erhalten.
- **Nachtruhe:** Ein kurzer, zustandsabhängiger Hinweis erklärt Entladeschutz und Netzladung. Beide haben getrennte Live-Anzeigen. Das nächste geplante Ladefenster wird mit Datum und Uhrzeit angezeigt; die Anzeige berücksichtigt auch ein bereits laufendes Fenster und überspringt abgelaufene Einträge.

## Korrektur nach Rückmeldung

Die LEDs sind jetzt 12 statt 8 Pixel groß. Der feste Erklärungstext wurde entfernt; es gibt nur noch einen kurzen, zustandsabhängigen Hinweis, beispielsweise „Aus · Ladeplan bleibt aktiv.“ oder „Entladeschutz aktiv. Netzladen nach Plan.“

Die beiden Statuszeilen verwenden gleich breite Spalten. LEDs und Status-Texte beginnen dadurch in beiden Zeilen jeweils an derselben Position. Längere Beschriftungen können innerhalb ihrer Spalte umbrechen. Browser-Tests prüfen die tatsächlichen Positionen bei An/Aus und über alle Themes, Sprachen und Bildschirmbreiten.

Der gemeldete Screenshot zeigte eine neue HTML-Struktur mit alten CSS-/JavaScript-Dateien; der Browser-Cache wurde vom Nutzer als Ursache bestätigt. Die statischen Ressourcen erhalten deshalb inhaltsabhängige Versionspfade über Spring MVC und `ResourceUrlEncodingFilter`. Thymeleaf erzeugt die passenden URLs automatisch. Änderungen am Dateiinhalt ändern auch die URL; zusätzlich verlangen die Ressourcen eine Cache-Revalidierung. Damit können alte unversionierte Browser-Dateien die neuen Statusanzeigen nicht mehr überlagern. Integrationstests prüfen die URLs und HTTP-Header; Browser-Tests prüfen mehrfaches Ein-/Ausschalten, den kurzen Hinweis und die sichtbare LED in beiden Sprachen.

## Daten und Zustandsanzeige

`GET /current-status` liefert zusätzlich `nightWindowActive` aus der vorhandenen serverseitigen Zeitfensterprüfung und `scheduledChargingActive` aus der aktuellen Steuerungszuständigkeit. Die GUI verändert weder Ladeplanung noch Batteriekommandos. Für Zeitangaben verwendet sie weiterhin die vom Server gelieferte Zeitzone.

Eine aktivierte Nachtruhe außerhalb ihres Zeitfensters erscheint als vorgemerkt. Während einer Plan- oder manuellen Netzladung erklärt die Karte die anschließende Rückkehr zum Entladeschutz. Eine manuelle Pause bekommt einen eigenen Hinweis, weil sie geplantes Laden blockiert. Eine gemeldete Entladung im Ruhezeitfenster oder eine ausstehende Rückgabe an die Automatik wird nicht als aktiver Schutz dargestellt. Bei fehlender Verbindung oder Batterie werden aktive Statuslichter ausgeschaltet und der Zustand als nicht verfügbar angezeigt. Die Anzeige stützt sich auf die vorhandenen Statusmeldungen; sie ist keine zusätzliche Messung am Gerät.

Unveränderte Texte werden beim Polling nicht erneut in den DOM geschrieben. So wird die Live-Zusammenfassung für Screenreader nur bei einer Änderung aktualisiert. Auch dieser Unterschied zwischen unverändertem Status und echtem Zustandswechsel wird im Browser getestet.

## Responsive Darstellung und Tests

Der Kopfbereich darf auf schmalen Geräten kontrolliert in mehrere Zeilen umbrechen. Die Nachtruhe-Zeilen und längere Texte können innerhalb der Karte umbrechen. Bestehende Raster, Tabellenansichten und Gerätepanels bleiben Teil der Browser-Regressionstests.

Die Playwright-Konfiguration enthält Desktop-, iPad-Mini- und iPhone-13-Profile mit Chromium. Neue Tests prüfen Nachtschutz, Vorrang und Ende von Netzladungen, manuelle Pause, ausstehende Rückgabe, Verbindungsabbruch und Wiederherstellung, fehlende Batterie, leere/unsortierte/abgelaufene Ladepläne sowie die lokale SVG-Datei. Zusätzlich werden beide Sprachen, alle fünf Themes und Breiten von 320, 390, 768, 834, 1024 und 1440 CSS-Pixeln auf Überlauf geprüft. Axe prüft die Nachtruhe-Karte in allen Themes; die vorhandene vollständige Accessibility-Prüfung bleibt erhalten.

Ergebnisse und Einschränkungen stehen in [verification.md](verification.md); die Bildübersicht steht in [screenshots.md](screenshots.md). Die Tests verwenden simulierte Hardware. Browser-Emulation ersetzt keine Prüfung auf physischen Geräten oder in Safari/Firefox.
