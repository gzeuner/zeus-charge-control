# Verification - Zeus Charge Control 4.0.0

## Aktueller Stand / Current publication baseline — 2026-12-11

| Prüfung / Check | Ergebnis / Result |
| --- | --- |
| Vollständiger Java-Build / Full Java verification | **166 passed**, zero failures/errors/skips; `mvn -B -o verify` |
| Vollständige Browser-Suite / Full browser suite | **102 passed**, zero failures; desktop, tablet and mobile |
| Lizenzseiten / Licence pages | DE/EN, installed browser versions, all seven local original notices, all five themes, responsive layouts and axe checks: PASS |
| Formatierung / Formatting | `npm run format:check` and `git diff --check`: PASS |
| Veröffentlichungsprüfung / Publication audit | See [DE/EN audit record](publication-check.md) |

Die README, Betriebsanleitung, GUI-Beschreibung und Lizenzhinweise wurden aktualisiert; für die Detailbeschreibungen zu Batterie und GUI gibt es deutsche und englische Fassungen. Die Roboto-Metadaten belegen Version 3.009 mit Open Font License; der Originaltext wird lokal ausgeliefert. Lizenzlinks sind zusätzlich unterstrichen. Nach dieser reinen Ressourcen-Korrektur wurde das JAR mit `mvn -o package -DskipTests` neu erstellt und die gesamte Browser-Suite erneut erfolgreich ausgeführt. Die Java-Quellen änderten sich seit dem erfolgreichen Java-Lauf nicht.

The README, operation guide, GUI description and licence notices were refreshed. Battery and GUI details have German and English versions. Roboto metadata identifies version 3.009 and the Open Font License; its original notice is bundled locally. Licence links are underlined as well as coloured. The resource-only correction was packaged after the successful Java verification and before the final full browser run; Java sources did not change afterwards.

Alle Hardwaredienste sind simuliert. Chromium-Geräteemulation ersetzt keine Prüfung auf echten Geräten oder in Safari/Firefox. / Hardware-facing services are simulated; Chromium emulation does not establish physical-device, Safari or Firefox compatibility.

Die folgenden Abschnitte dokumentieren frühere Prüfschritte. / The sections below retain earlier verification records.

## LED column alignment — 2026-12-11

The two quiet-hours status rows now use identical column widths, aligning LEDs and status text independently of text length. The focused status/screenshot suite passed **30 tests** across desktop, tablet and mobile, including measured horizontal positions in both languages and all five themes at 320–1440 CSS px. Formatting and whitespace checks passed; the executable JAR and all 18 screenshots were refreshed. This follow-up changes CSS only; Java tests were not repeated.

## Cache and concise quiet-hours follow-up — 2026-12-11

| Check | Result |
| --- | --- |
| `mvn -B -o verify` | **166 passed**, zero failures/errors/skips; updated executable JAR produced |
| Final `npx playwright test` | **96 passed**, zero failures; desktop, tablet and mobile |
| `npm run format:check` and `git diff --check` | PASS |

Quiet hours now have one short state-dependent explanation instead of a fixed paragraph plus a second explanation. LEDs are 12 px. Browser tests repeatedly toggle the real fixture endpoint in both languages and verify the switch, explanation, rendered LED dimensions and colour. Existing responsive, theme and accessibility checks pass, and all 18 review captures were refreshed.

Spring MVC now serves content-versioned asset URLs through `ResourceUrlEncodingFilter` and requires cache revalidation. Integration tests verify versioned resources and HTTP headers, including production wiring. Browser tests verify that unversioned dashboard CSS/JS URLs are not requested; valid servlet session suffixes on versioned URLs are supported. The user confirmed browser caching as the cause of the originally reported mixed old/new dashboard.

## GUI, status lights and quiet hours — 2026-12-11

| Check | Result |
| --- | --- |
| `mvn -B -o verify` | **165 passed**, zero failures/errors/skips; executable JAR produced |
| Final `npx playwright test` | **90 passed**, zero failures; desktop, tablet and mobile |
| `npm run format:check` and `git diff --check` | PASS |
| Responsive checks | PASS at 320, 390, 768, 834, 1024 and 1440 CSS px, both languages and all five themes |
| Axe WCAG A/AA checks | PASS for all themes, the confirmation dialog and active quiet-hours states |
| JAR resources | Current JS, CSS and TT SVG verified against source SHA-256; no UI fixture classes included |
| Review images | 18 updated captures: five themes plus active quiet hours across three device profiles |

The final resource-only update was packaged with `mvn -B -o package -DskipTests` after the successful Java verification and before the final 90-test browser run. Browser checks cover actual LED colours, independent night/grid signals, planned and manual charging during quiet hours, restored protection, manual pause, unexpected discharge, pending handback, stale/missing battery data, schedule ordering/expiry and unchanged live-text announcements. New status scenarios also assert that no uncaught JavaScript errors occur.

The existing local battery-control implementation was retained. No production service or physical device was operated. The device profiles use Chromium emulation; physical devices, Safari and Firefox were not tested. See [GUI analysis and implementation](gui-improvements.md) and [screenshots](screenshots.md).

## Battery control update — 2026-12-05

| Check | Result |
| --- | --- |
| Maven clean build before final rechecks, followed by final `mvn -B -o verify` | PASS; executable JAR produced |
| Final backend suite | **164 passed**, zero failures/errors/skips |
| Final full Playwright desktop/mobile suite | **46 passed** |
| Formatting (`npm run format:check`) and whitespace (`git diff --check`) | PASS |

Coverage includes the actual HTTP/form contract for Manual (1) and Automatic (2), readback failures, rejected writes, duplicate suppression, zero-watt pause, recovery of a previous user pause, pending handbacks, restart reconciliation and stale scheduled callbacks. Charging-plan tests cover reserve risk without price data, current household demand, recent discharge, efficiency, gaps/overlaps, hysteresis and night transitions. Browser checks include German/English actual manual-mode display, wallbox controls, accessibility and responsive layouts.

The follow-up night/weather recheck adds separate night ownership, PV charging under discharge protection, scheduled/manual charging with night protection on and off, return to night protection at cycle completion, subsequent cycles, daily end-task renewal and no 05:45 cutoff. Combined policy tests request **5 kW battery charging and 3 × 16 A EV charging simultaneously**. Forecast tests cover cloud cover, minimum radiation, the current sunny hour and sufficient remaining grid-charge time. The clean build and final repeat both passed; the full desktop/mobile suite again passed all 46 tests.

Hardware-facing services are simulated. No live battery/wallbox command or production deployment was performed. [Analysis, behavior and operator configuration](battery-control.md).

## Earlier dashboard verification

Verification date: **2026-10-25**.

## Results

| Check | Result |
| --- | --- |
| Clean Maven build and standalone executable JAR | PASS |
| Backend, HTTP clients, controllers, persistence and production context | **53 tests passed**, zero failures/errors/skips |
| Playwright desktop and mobile suite | **36 tests passed** |
| Automated WCAG A/AA checks | PASS in all five themes and the confirmation dialog |
| Responsive page overflow | PASS at widths 320, 390, 768, 1024 and 1440 |
| JavaScript, CSS and template formatting | PASS |
| Browser assets reproduced from lockfile | PASS, byte-for-byte |
| Demo/test endpoints and jQuery absent from application artifact | PASS |
| npm dependency audit | Zero known vulnerabilities at verification time |
| Theme screenshots | Five desktop and five mobile captures |
| Deployment ZIP integrity and launchers | PASS; see [packaging-verification.md](packaging-verification.md) |

Verification baseline: Java 21, Maven 3.9, Node.js 22 and Playwright 1.64.1 with Chromium.

## Coverage

- Battery commands, charging management, capacity, seasonal targets, price calculations and metrics.
- Rejected charging starts preserve manual pause; reaching the target does not silently clear pause.
- Real Spring MVC, Thymeleaf, Jackson serialization, authenticated HTTP converters and Hibernate/H2 persistence.
- German and English labels with an existing configuration using `spring.messages.basename=messages`.
- Successful and rejected pause, automatic, start, stop and night-control requests.
- Quiet-hour validation; invalid requests do not change the active window.
- Charts, tables, price basis, negative prices and exclusion of expired price opportunities.
- Keyboard navigation, theme persistence, language switching and license pages.
- Confirmation cancellation, Escape and focus restoration without an automatic dismissal timeout.
- Polling updates without losing unsaved edits or submitting duplicate pending commands.
- Connection failure, stale values, disabled controls and recovery without navigation.
- Missing battery configuration, missing metrics, empty prices/schedules and invalid browser preferences.

Tests use simulated hardware-facing services and never send commands to a physical battery. Production wiring is checked separately from the UI fixture. Test-only configurations and endpoints are excluded from the application JAR.

## Standalone JAR

`mvn clean package` produces the complete executable JAR, including Java dependencies, templates, browser assets and translations. GUI messages share the established `messages.properties`, `messages_de.properties` and `messages_en.properties` bundles, preserving compatibility with existing operator configuration.

The package smoke test replaces the internal `BOOT-INF/classes/application.properties` in a disposable JAR copy and starts it with `java -jar`. It loads configuration from the classpath, uses an isolated database and loopback tariff fixture, and verifies both languages without unresolved message markers. Windows and Git Bash launchers are also checked with external configuration.

## Reproduce

With Java 21 selected through `JAVA_HOME`:

```bash
mvn -B clean verify
npm ci --ignore-scripts
npx playwright install chromium
npm run test:ui
npm run format:check
npm run vendor
git diff --exit-code -- src/main/resources/static
```

Windows PowerShell helpers:

```powershell
.\scripts\verify.ps1 -Clean -Ui
.\scripts\package.ps1 -Ui -SmokeTest
```

Java reports are written to `target/surefire-reports`; the browser report is `playwright-report/index.html`. Theme captures are listed in [screenshots.md](screenshots.md).

## Scope

No physical battery, live tariff account or real firmware was used. Chromium mobile emulation does not establish Safari/Firefox or physical-device compatibility. Automated accessibility scans do not replace human and screen-reader review. Runtime quiet-hour changes last until restart. Back up and migration-test an existing database before deploying across Hibernate/H2 major versions.
