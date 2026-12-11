# Dashboard-Screenshots / Dashboard screenshots — 4.0.0

18 aktuelle Ansichten: fünf Themes und aktive Nachtruhe auf Desktop, Tablet und Smartphone. Alle Daten sind als Demo gekennzeichnet. Die Aufnahmen stammen aus Chromium-Geräteemulation und belegen keine Prüfung auf echter Hardware oder in Safari/Firefox.

[Dokumentation / Documentation](README.md).

Generated locally with Playwright against real Spring/Thymeleaf pages and simulated battery services. Every capture includes a visible **DEMO / sample data** label. No real battery data or credentials are shown.

| Theme | Desktop · 1440 CSS px | Tablet · 768 CSS px | Mobile · 390 CSS px |
| --- | --- | --- | --- |
| Nord | [Open](../images/screenshots/dashboard-nord-desktop.png) | [Open](../images/screenshots/dashboard-nord-tablet.png) | [Open](../images/screenshots/dashboard-nord-mobile.png) |
| Midnight | [Open](../images/screenshots/dashboard-midnight-desktop.png) | [Open](../images/screenshots/dashboard-midnight-tablet.png) | [Open](../images/screenshots/dashboard-midnight-mobile.png) |
| Forest | [Open](../images/screenshots/dashboard-forest-desktop.png) | [Open](../images/screenshots/dashboard-forest-tablet.png) | [Open](../images/screenshots/dashboard-forest-mobile.png) |
| Solar | [Open](../images/screenshots/dashboard-solar-desktop.png) | [Open](../images/screenshots/dashboard-solar-tablet.png) | [Open](../images/screenshots/dashboard-solar-mobile.png) |
| Ember | [Open](../images/screenshots/dashboard-ember-desktop.png) | [Open](../images/screenshots/dashboard-ember-tablet.png) | [Open](../images/screenshots/dashboard-ember-mobile.png) |
| Active quiet hours | [Open](../images/screenshots/dashboard-night-desktop.png) | [Open](../images/screenshots/dashboard-night-tablet.png) | [Open](../images/screenshots/dashboard-night-mobile.png) |

Mobile and tablet captures use Chromium with iPhone 13 and iPad Mini device profiles. They are device emulation, not a test on physical iOS hardware or Safari. The quiet-hours captures explicitly simulate active discharge protection.

![Nord desktop](../images/screenshots/dashboard-nord-desktop.png)

![Midnight desktop](../images/screenshots/dashboard-midnight-desktop.png)

## Regenerate

With Java 21 selected and Maven/Node installed:

```bash
npm ci --ignore-scripts
npx playwright install chromium
npm run screenshots
```

The script prepares test classes, starts an isolated server at `localhost:18080`, captures all five themes and active quiet hours at all three sizes and stops its server. Dates follow the fixture's current time, so screenshots are reproducible through the same workflow rather than byte-identical across different days. Automated functional assertions and axe checks are the regression gates; these full-page captures are review artifacts, not pixel-baseline assertions.
