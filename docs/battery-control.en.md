# Battery control and charging planning · 4.0.0

[Deutsch](battery-control.md) · [Documentation index](README.md)

Updated: 28 December 2026.

## Operating modes

Zeus uses Sonnen API v2 and controls the optional Modbus wallbox independently. With operating-mode control enabled, it writes only **Manual (1)** for charging/pause and **Automatic self-consumption (2)** for handback. It never writes or restores mode 11. Changing a mode does not by itself specify charging power; a separate setpoint is required.

Before a mode change, the previous power request is neutralised. Zeus writes the requested mode, checks readback and only then submits a limited charge setpoint. Identical setpoints are not repeatedly refreshed. Monitoring continues to check state of charge, changing PV surplus, requested power and failed handbacks.

| Situation                                               | Behaviour                                                                                                                                                                    |
| ------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Scheduled or manually started grid charging             | Confirm Manual (1), then apply a bounded charging setpoint.                                                                                                                  |
| Explicit user pause                                     | Set Manual (1) with zero watts, pausing charging and discharge.                                                                                                              |
| Night discharge protection                              | Prevent discharge while allowing available solar surplus to charge. Planned, manual and necessary demand charging take priority.                                             |
| Charge ends or target is reached                        | Resume enabled night protection inside its window; otherwise neutralise the external setpoint and confirm Automatic (2).                                                     |
| Write or readback fails                                 | Do not report a successful charge. Restore a previous user pause when possible; otherwise attempt handback. Pending handbacks are retried and block new automatic takeovers. |
| Restart                                                 | Neutralise any orphaned persistent manual command before automatic control. An explicit user action can take over directly.                                                  |
| Orderly shutdown                                        | Attempt handback. After an abrupt termination, reconciliation occurs at the next startup.                                                                                    |
| User resumes automatic control during a charging window | Retire old hold callbacks. Configured night protection remains relevant; later independent charging decisions remain possible.                                               |

The documented Sonnen API restrictions exclude mode 2 on **sonnenBatterie 10 Hybrid**. The described 1/2 control must not be used for that model. `battery.operating-mode.enabled=false` retains setpoint compatibility mode; disabling mode writes does not restore a previously abandoned mode 11. Verify device/API support for the installation.

Manual mode can leave a persistent setpoint on the battery if the control host loses power. Monitoring, appropriate power availability and a way to intervene remain operational requirements. Automated tests cannot establish the behaviour of a particular battery firmware.

## Price preference and reserve demand

Cheaper periods are preferred only when the projected reserve plus buffer remains adequate and remaining charging windows can deliver enough usable energy. Planning considers recent discharge, current household demand minus solar production, historical consumption, charging efficiency and actual interval durations. Gaps between windows are included and overlapping windows are not counted twice. When a forecast shows that solar cannot cover household load and the gap to the seasonal guideline, that missing energy is valued higher, so moderately expensive grid hours are used. The cheapest sufficient hours are still chosen, and prices above that raised value are refused. Winter without a weather forecast is treated as no solar. A forecast that covers the gap keeps the lower fair-weather value, so sunny periods do not buy dear grid energy. Hourly forecast slices are applied one hour at a time, and surplus is counted up to the seasonal ceiling. A dark hour keeps the full household load even when a later hour is sunny.

The state-of-charge monitor can request demand charging outside a planned window, even without price data, when reserve is already low or projected to be at risk before the next charge. Without a plan, the configurable demand horizon applies. After reserve recovery, control returns to the configured automatic/night policy. A second buffer reduces repeated starting/stopping. The seasonal target remains the grid-charge upper bound; night protection does not apply that grid target to available solar charging.

Explicit user pause and manual charging retain priority. A temporary active grid-guard limit must expire before charging takes over. Forecasting is conservative but cannot guarantee future household load or solar generation.

## Night protection and parallel charging

Protection applies only between `night.start` and `night.end`, including windows crossing midnight. It is separate from manual pause. With no solar surplus, zero watts in Manual mode prevents discharge. With surplus, the available power is permitted up to the battery inverter limit. Scheduled, manual and necessary demand charging may take ownership; protection resumes after completion inside the night window. An ongoing charge is not cancelled merely because quiet hours end.

There is no fixed early-morning cutoff. The removed `scheduling.night.latestStart.offset.minutes` setting is no longer needed. Night end tasks are renewed for subsequent days.

Battery power limits apply to the battery. Wallbox `POWER` mode can independently request its configured and hardware-allowed maximum. For unrestricted parallel requests, configure the actual battery maximum in `battery.inverter.max.watts` and `battery.grid.import.limit.watts`, and leave `wallbox.grid-limit-watts=0`. A positive aggregate connection limit is still respected. `ECO` and `SMART` retain solar/reserve policies. Physical connection capacity and device permissions remain the actual limits.

## Weather-aware deferral

Waiting for solar requires acceptable cloud cover, sufficient radiation, reserve and usable time left to complete grid charging. The currently sunny hour is included. Deteriorating forecasts cancel the deferral. Waiting remains bounded by the original charging window and does not slide indefinitely.

Missing coordinates, unavailable or stale forecasts fall back to ordinary price/demand planning. Explicit manual charging does not wait for weather or cheaper prices. A complete forecast lowers the adaptive guideline for that plan and supplies solar hour by hour. The stored seasonal targets stay unchanged. Without the adaptive plan, the same preview is only logged.

## Configuration

Keep battery addresses, tokens, site coordinates and private infrastructure settings in external configuration or environment variables. The [deployment template](../deployment/application.properties.example) contains neutral examples.

```properties
battery.operating-mode.enabled=true
battery.charging.efficiency=0.9
battery.rsoc.min.floor=20
scheduling.reserve.buffer.pct=5
scheduling.demand.lookahead.minutes=120
battery.automatic.mode.check.interval=60000
battery.hold.interval.seconds=15
battery.setpoint.refresh.ms=0

battery.nightChargingIdle=true
night.start=22
night.end=6
wallbox.grid-limit-watts=0

weather.api.enabled=false
# Enable only after supplying private site coordinates.
# weather.api.latitude=<LATITUDE>
# weather.api.longitude=<LONGITUDE>
weather.sunny-threshold=40
weather.wait.min.radiation.wm2=150
weather.wait.max.minutes=120
weather.wait.min.rsoc=45
```

The numerical values illustrate policy settings; choose suitable limits, usable capacity, targets and reserve for the actual installation. `battery.setpoint.refresh.ms=0` uses the hold-check interval rather than disabling monitoring. `battery.night.pause.watts` applies to compatibility mode without operating-mode control.

GUI hour changes last until restart. The enabled state and pending handback persist separately in `data/night-idle.state`; preserve that writable file across upgrades. Stored wallbox preferences can override startup defaults. See [deployment](deployment.md) and [GUI behaviour](gui-improvements.en.md).

## Verification

Tests cover the HTTP/form contract, readback failures, rejected writes, duplicate suppression, zero-watt pause, startup reconciliation, pending handbacks, stale callbacks, reserve demand without prices, charging efficiency and consumption changes. Additional cases cover solar charging during night protection, repeated grid charging cycles, independent battery/wallbox requests, renewed night-end tasks and weather deferral.

The current [verification report](verification.md) records exact test counts and dates. Hardware-facing services are simulated; no physical battery or wallbox is commanded by these checks.
