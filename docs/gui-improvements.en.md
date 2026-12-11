# Dashboard, status lights and quiet hours · 4.0.0

[Deutsch](gui-improvements.md) · [Documentation index](README.md)

Updated: 11 December 2026.

## Dashboard and controls

The dashboard serves its browser dependencies locally and offers five themes: Nord, Midnight, Forest, Solar and Ember. German and English labels, keyboard navigation, visible focus and reduced-motion preferences are supported. A small TT monitor vector mark appears in the header at 44 px, at 34 px on phones, and at 40 px in the navigation rail.

The storage panel shows state of charge, available energy, seasonal target, solar production, household demand and battery power. Automatic control, manual pause and manual grid charging are distinct actions. Starting grid charging requires confirmation. The interface displays acknowledged server state and prevents duplicate pending commands.

## Status lights

The 12 px LEDs complement readable text and selection marks; they do not blink.

| Colour          | Meaning                                                      |
| --------------- | ------------------------------------------------------------ |
| Green           | Charging or current connection data                          |
| Amber           | Discharging, manual pause, waiting or unconfirmed protection |
| Cyan            | Active night discharge protection                            |
| Red             | Connection failure                                           |
| Unfilled circle | Inactive or unavailable signal                               |

Quiet-hours rows use identical column widths, so LEDs and status text align vertically. Long values wrap within their column. Active control buttons also have a coloured border.

## Quiet hours

One short explanation changes with actual state. Separate rows show discharge protection and grid charging. Disabled quiet hours do not invalidate the charging plan. Enabled quiet hours prevent discharge within the configured window; solar charging remains possible. Scheduled and manual grid charging take priority, and discharge protection resumes afterwards. An explicit manual pause blocks planned charging until automatic control is resumed.

The next planned grid-charge window includes date and time in the server's time zone. Expired entries are ignored, unsorted plans are ordered, and an ongoing window can be shown. An empty plan has an explicit message.

Use distinct whole start/end hours from 0 to 23, including overnight windows. GUI hour changes apply until restart; persistent startup hours are `night.start` and `night.end`. The enabled state and pending handback are stored separately in `data/night-idle.state`, configurable with `battery.night.state.path`. Keep this file writable and persistent across upgrades.

`GET /current-status` exposes `nightWindowActive` from the server's existing time-window check and `scheduledChargingActive` from current control ownership. The GUI does not replace the battery policy. Unexpected discharge during quiet hours, pending handback, unavailable battery data and stale connections are not displayed as confirmed active protection. These are service-reported states, not additional measurements at the device.

Unchanged live text is not rewritten during polling, avoiding repeated announcements to screen readers. Unsaved hour edits survive refreshes.

## Browser cache and upgrades

Spring MVC and `ResourceUrlEncodingFilter` give static resources content-versioned URLs. Changing a file changes its URL; cache revalidation is also required. This prevents a new template from loading old unversioned CSS or JavaScript. Valid servlet session suffixes on these URLs remain supported.

Restart the application with the updated JAR, then reload the page. A changed server configuration becomes active after restart. The UI needs no CDN or Node.js in production.

## Verification

Playwright uses Chromium with desktop, iPad Mini and iPhone 13 profiles. Checks cover both languages, all five themes, widths of 320, 390, 768, 834, 1024 and 1440 CSS pixels, measured LED/text positions, actual colours, repeated switching, stale connections, charging priorities, empty/expired plans and local asset loading. Axe checks complement functional tests. [Results](verification.md) and [18 screenshots](screenshots.md) are maintained separately.

Hardware-facing services are simulated. Chromium emulation does not establish physical-device, Safari or Firefox compatibility, and automated accessibility checks do not replace manual review.
