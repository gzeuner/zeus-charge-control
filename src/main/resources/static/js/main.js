"use strict";

const app = window.AppData || {};
const t = app.translations || {};
const locale = document.documentElement.lang === "de" ? "de-DE" : "en-GB";
const themes = ["default", "dark", "energy", "solar", "ember"];
const tabs = [
  "market-prices",
  "scheduled-charging-periods",
  "cheapest-periods",
];
const views = [
  {
    key: "market-prices",
    prefix: "marketPrices",
    toggle: "toggleMarketPrices",
    type: "line",
  },
  {
    key: "scheduled-charging-periods",
    prefix: "chargingSchedule",
    toggle: "toggleChargingSchedule",
    type: "bar",
  },
  {
    key: "cheapest-periods",
    prefix: "cheapestPeriods",
    toggle: "toggleCheapestPeriods",
    type: "bar",
  },
];
const charts = new Map();
let datasets = {
  "market-prices": Array.isArray(app.marketPrices) ? app.marketPrices : [],
  "scheduled-charging-periods": Array.isArray(app.scheduledChargingPeriods)
    ? app.scheduledChargingPeriods
    : [],
  "cheapest-periods": Array.isArray(app.cheapestPeriods)
    ? app.cheapestPeriods
    : [],
};
let statusData = null;
let statusReceivedAt = 0;
let actionBusy = false;
let connected = false;
let dirtyHours = false;
let activeTab = "market-prices";
let statusRequest = null;
let requestGeneration = 0;
let priceMode = readStorage("priceMode") === "BRUTTO" ? "BRUTTO" : "NETTO";
let timeZone;

function readStorage(key) {
  try {
    return localStorage.getItem(key);
  } catch (_) {
    return null;
  }
}
function writeStorage(key, value) {
  try {
    localStorage.setItem(key, value);
  } catch (_) {
    /* Preferences are optional. */
  }
}
function readUiState() {
  try {
    const value = JSON.parse(readStorage("chargeControlUiState") || "{}");
    return value && typeof value === "object" && !Array.isArray(value)
      ? value
      : {};
  } catch (_) {
    return {};
  }
}
function saveUiState(patch) {
  writeStorage(
    "chargeControlUiState",
    JSON.stringify({ ...readUiState(), ...patch }),
  );
}
function number(value) {
  if (
    value == null ||
    typeof value === "boolean" ||
    (typeof value === "string" && value.trim() === "")
  )
    return null;
  const result = Number(value);
  return Number.isFinite(result) ? result : null;
}
function format(value, decimals = 2) {
  const parsed = number(value);
  return parsed == null
    ? "—"
    : new Intl.NumberFormat(locale, {
        minimumFractionDigits: decimals,
        maximumFractionDigits: decimals,
      }).format(parsed);
}
function text(id, value) {
  const el = document.getElementById(id);
  const content = value == null ? "" : String(value);
  // Avoid repeated screen-reader announcements when polling unchanged status.
  if (el && el.textContent !== content) el.textContent = content;
}
function css(name) {
  return getComputedStyle(document.documentElement)
    .getPropertyValue(name)
    .trim();
}
function dateTime(value, withDate = true) {
  const timestamp = number(value);
  if (timestamp == null) return "—";
  const date = new Date(timestamp);
  return Number.isNaN(date.getTime())
    ? "—"
    : new Intl.DateTimeFormat(locale, {
        ...(withDate ? { day: "2-digit", month: "2-digit" } : {}),
        hour: "2-digit",
        minute: "2-digit",
        ...(timeZone ? { timeZone } : {}),
      }).format(date);
}
function displayedPrice(item) {
  if (!item) return null;
  // A missing total must stay unavailable; a net price must never be presented as a total.
  return priceMode === "BRUTTO"
    ? number(item.displayPriceBruttoCt)
    : number(
        item.displayPriceNettoCt ??
          item.marketPrice ??
          item.price ??
          item.currentPrice,
      );
}
function basis() {
  return priceMode === "BRUTTO" ? t.totalBasis : t.marketBasis;
}
function notice(message, error = false) {
  const el = document.getElementById("actionNotice");
  el.hidden = false;
  el.classList.toggle("notice-error", error);
  el.setAttribute("role", error ? "alert" : "status");
  el.textContent = message;
}
function setControls() {
  const unavailable = !connected || !statusData?.batteryAvailable;
  document.querySelectorAll("[data-ui-action]").forEach((el) => {
    el.disabled =
      actionBusy ||
      (unavailable &&
        !(
          el.id === "nightChargingBtn" &&
          connected &&
          statusData?.nightChargingIdle
        ));
  });
  document.querySelectorAll("#nightWindowForm input").forEach((el) => {
    el.disabled = actionBusy || unavailable;
  });
  document.body.classList.toggle("is-busy", actionBusy);
  document
    .getElementById("controlPanelTitle")
    .closest("section")
    .setAttribute("aria-busy", String(actionBusy));
}
function connection(ok) {
  connected = ok;
  document.getElementById("connectionNotice").hidden = ok;
  document.getElementById("connectionState").classList.toggle("stale", !ok);
  document.body.classList.toggle("is-stale", !ok);
  text(
    "connectionLabel",
    ok
      ? statusData?.batteryAvailable
        ? t.connected
        : t.batteryUnavailable
      : t.stale,
  );
  if (!ok) {
    renderSignals();
    renderAdaptivePlan();
    charts.get("market-prices")?.update("none");
    const legend = document.getElementById("plannedWindowLegend");
    if (legend) legend.hidden = true;
  }
  setControls();
}
function selectAction(id, selected) {
  const button = document.getElementById(id);
  button.classList.toggle("selected", selected);
  button.setAttribute("aria-pressed", String(selected));
}
function renderStatus() {
  if (!statusData) return;
  const s = statusData;
  const available = s.batteryAvailable === true;
  const paused = s.currentMode === "idle";
  const forced = s.isCharging === true;
  selectAction(
    "automaticBtn",
    !paused && !forced && s.operatingMode !== "1" && available,
  );
  selectAction("modeBtn", paused && available);
  selectAction("chargingBtn", forced && available);
  text(
    "modeStatus",
    available
      ? forced
        ? t.charging
        : paused
          ? t.idle
          : s.operatingMode === "1"
            ? t.manual
            : t.automatic
      : t.unknown,
  );
  text(
    "activityValue",
    !available
      ? t.unknown
      : s.batteryCharging
        ? t.charging
        : s.batteryDischarging
          ? t.discharging
          : t.standby,
  );
  text("capacityPercentValue", available ? format(s.stateOfCharge, 0) : "—");
  text(
    "capacityKwhValue",
    available && number(s.remainingCapacityWh) != null
      ? format(s.remainingCapacityWh / 1000, 1)
      : "—",
  );
  text(
    "totalCapacityKwh",
    number(s.totalCapacityWh) != null
      ? format(s.totalCapacityWh / 1000, 1)
      : "—",
  );
  text("productionValue", available ? format(s.productionW, 0) : "—");
  text("consumptionValue", available ? format(s.consumptionW, 0) : "—");
  text("batteryPowerValue", available ? format(s.batteryPowerW, 0) : "—");
  text("setpointValue", available ? format(s.lastSetpointW, 0) : "—");
  text("targetValue", format(s.targetStateOfCharge, 0));
  text("seasonLabel", s.activeSeasonLabel || "—");
  const soc = available ? number(s.stateOfCharge) : null;
  const ring = document.getElementById("chargeRing");
  ring.style.setProperty(
    "--charge",
    soc == null ? 0 : Math.max(0, Math.min(100, soc)),
  );
  if (soc == null) {
    ring.removeAttribute("aria-valuenow");
    ring.setAttribute("aria-valuetext", t.unknown);
  } else {
    ring.setAttribute("aria-valuenow", String(Math.max(0, Math.min(100, soc))));
    ring.removeAttribute("aria-valuetext");
  }
  document.getElementById("targetProgress").style.width =
    `${Math.max(0, Math.min(100, number(s.targetStateOfCharge) ?? 0))}%`;
  text("dropRateValue", available ? format(s.dropRate) : "—");
  text(
    "estimatedTimeToTargetValue",
    available ? format(s.estimatedTimeToTarget) : "—",
  );
  document.querySelector("#modeBtn [data-role=label]").textContent = paused
    ? t.resume
    : t.pause;
  document.querySelector("#chargingBtn [data-role=label]").textContent = forced
    ? t.stopCharging
    : t.startCharging;
  document
    .getElementById("nightChargingBtn")
    .setAttribute("aria-checked", String(s.nightChargingIdle === true));
  if (!dirtyHours) {
    document.getElementById("nightStartInput").value = s.nightStartHour;
    document.getElementById("nightEndInput").value = s.nightEndHour;
  }
  document.getElementById("batteryWarning").hidden = available;
  text(
    "batteryWarningText",
    s.batteryNotConfigured ? t.configured : t.batteryUnavailable,
  );
  renderAdaptivePlan();
  renderSignals();
  renderPriceSummary();
  setControls();
}
function serverNow() {
  const reported = number(statusData?.serverTime);
  return reported == null
    ? Date.now()
    : reported + (performance.now() - statusReceivedAt);
}
function planWindows() {
  if (!connected || !statusData?.batteryAvailable) return [];
  const plan = statusData.adaptivePlan;
  const windows = plan?.active
    ? plan.windows
    : datasets["scheduled-charging-periods"];
  return (Array.isArray(windows) ? windows : [])
    .filter(
      (w) =>
        number(w.startTimestamp) != null &&
        number(w.endTimestamp) > number(w.startTimestamp),
    )
    .sort((a, b) => a.startTimestamp - b.startTimestamp);
}
function renderAdaptivePlan() {
  const available = connected && statusData?.batteryAvailable;
  const plan = available ? statusData.adaptivePlan : null;
  const details = document.getElementById("adaptivePlanDetails");
  const chip = document.getElementById("adaptivePlanChip");
  details.hidden = !plan?.active;
  chip.hidden = !plan?.active || number(plan.maximumSoc) == null;
  text(
    "adaptivePlanMode",
    !available
      ? t.adaptiveUnavailable
      : plan?.active
        ? t.adaptiveActive
        : t.adaptiveFallback,
  );
  const now = serverNow();
  const windows = planWindows();
  const current = windows.find(
    (w) => w.startTimestamp <= now && w.endTimestamp > now,
  );
  const next = windows.find((w) => w.startTimestamp > now);
  // Older payloads may only provide the next start. Never infer an active window from it.
  const nextStart = number(plan?.nextWindowStart);
  const nextLabel = current
    ? t.adaptiveNow
    : next
      ? `${t.adaptiveNext}: ${dateTime(next.startTimestamp)} \u2013 ${dateTime(next.endTimestamp)}`
      : nextStart != null && nextStart > now
        ? `${t.adaptiveNext}: ${dateTime(nextStart)}`
        : t.adaptiveNone;
  text(
    "adaptivePlanStatus",
    !available
      ? t.unknown
      : plan?.active || windows.length
        ? nextLabel
        : t.adaptiveFallback,
  );
  if (!plan?.active) return;
  text(
    "adaptivePlanChip",
    `${t.adaptiveLimit}: ${format(plan.maximumSoc, 0)} %`,
  );
  text("adaptiveProjected", `${format(plan.plannedSoc, 0)} %`);
  text("adaptiveReference", `${format(plan.preferredSoc, 0)} %`);
  text("adaptiveLimit", `${format(plan.maximumSoc, 0)} %`);
  text("adaptiveReserve", `${format(plan.minimumSoc, 0)} %`);
  text("adaptiveNext", nextLabel);
}
function signal(id, value) {
  document.getElementById(id).dataset.signal = value;
}
function renderSignals() {
  const s = statusData;
  const available = connected && s?.batteryAvailable === true;
  const enabled = s?.nightChargingIdle === true;
  const pending = s?.nightHandbackPending || s?.automaticHandbackPending;
  const unexpectedDischarge =
    enabled && s?.nightWindowActive === true && s?.batteryDischarging === true;
  const unconfirmed = pending || unexpectedDischarge;
  const scheduled = s?.scheduledChargingActive === true;
  const forced = s?.isCharging === true;
  const paused = s?.currentMode === "idle";
  const protectedNow =
    enabled &&
    s?.nightWindowActive === true &&
    s?.nightIdleActive === true &&
    !pending &&
    !paused &&
    !scheduled &&
    !forced &&
    !s?.batteryDischarging;
  signal(
    "connectionState",
    !connected ? "error" : available ? "charging" : "waiting",
  );
  document.querySelector(".energy-flow").dataset.flow = !available
    ? "off"
    : s.batteryCharging
      ? "charging"
      : s.batteryDischarging
        ? "discharging"
        : "off";
  signal(
    "batteryActivity",
    !available
      ? "off"
      : s.batteryCharging
        ? "charging"
        : s.batteryDischarging
          ? "waiting"
          : "off",
  );
  signal(
    "automaticBtn",
    available &&
      document.getElementById("automaticBtn").getAttribute("aria-pressed") ===
        "true"
      ? "charging"
      : "off",
  );
  signal("modeBtn", available && paused ? "waiting" : "off");
  signal("chargingBtn", available && forced ? "charging" : "off");
  signal(
    "nightPanel",
    !available
      ? "off"
      : pending
        ? "waiting"
        : protectedNow
          ? "protected"
          : enabled
            ? "waiting"
            : "off",
  );
  signal(
    "protectionSignal",
    !available
      ? "off"
      : unconfirmed
        ? "waiting"
        : protectedNow
          ? "protected"
          : "off",
  );
  signal("gridSignal", available && (scheduled || forced) ? "charging" : "off");
  text(
    "nightState",
    !connected
      ? t.stale
      : !available
        ? t.unknown
        : unconfirmed
          ? t.protectionPending
          : protectedNow
            ? t.nightActive
            : enabled
              ? t.nightEnabled
              : t.nightDisabled,
  );
  text(
    "protectionValue",
    !available
      ? t.unknown
      : unconfirmed
        ? t.protectionPending
        : protectedNow
          ? t.protectionActive
          : enabled
            ? t.protectionWaiting
            : t.protectionOff,
  );
  text(
    "gridValue",
    !available
      ? t.unknown
      : scheduled
        ? t.gridPlannedActive
        : forced
          ? t.gridManualActive
          : t.gridAllowed,
  );
  text(
    "nightExplanation",
    !connected
      ? t.stale
      : !available
        ? t.batteryUnavailable
        : pending
          ? t.nightPending
          : !enabled
            ? t.nightDisabledHelp
            : paused
              ? t.nightPaused
              : unexpectedDischarge
                ? t.nightDischarging
                : s.nightWindowActive && (scheduled || forced)
                  ? t.nightGridCharging
                  : protectedNow
                    ? t.nightProtection
                    : t.nightWaiting,
  );
  if (!available) text("activityValue", connected ? t.unknown : t.stale);
  const next = datasets["scheduled-charging-periods"]
    .filter(
      (item) =>
        number(item.startTimestamp) != null &&
        number(item.endTimestamp) > (number(s?.serverTime) ?? Date.now()),
    )
    .sort((a, b) => a.startTimestamp - b.startTimestamp)[0];
  text(
    "nextGridWindow",
    !connected
      ? t.stale
      : next
        ? `${dateTime(next.startTimestamp)} – ${dateTime(next.endTimestamp)}`
        : t.noGridWindow,
  );
}
function renderPriceSummary() {
  document.querySelectorAll(".price-basis").forEach((el) => {
    el.textContent = basis();
  });
  text("currentPriceValue", format(displayedPrice(statusData)));
  text("confirmationPrice", format(displayedPrice(statusData)));
  const upcoming = datasets["market-prices"].filter(
    (item) =>
      number(item.endTimestamp) > Date.now() &&
      number(item.marketPrice) != null,
  );
  const cheapest = upcoming.reduce(
    (best, item) =>
      !best || item.marketPrice < best.marketPrice ? item : best,
    null,
  );
  text("cheapestPriceValue", format(displayedPrice(cheapest)));
  text(
    "cheapestWindow",
    cheapest
      ? `${dateTime(cheapest.startTimestamp)} – ${dateTime(cheapest.endTimestamp)}`
      : t.noOpportunity,
  );
}
function buildChartOptions() {
  return {
    responsive: true,
    maintainAspectRatio: false,
    animation: false,
    interaction: { mode: "index", intersect: false },
    plugins: {
      legend: { display: false },
      tooltip: {
        backgroundColor: css("--surface"),
        titleColor: css("--text"),
        bodyColor: css("--text"),
        borderColor: css("--border"),
        borderWidth: 1,
        padding: 12,
        callbacks: {
          label: (context) =>
            `${format(context.parsed.y)} ${t.unit} · ${basis()}`,
        },
      },
    },
    scales: {
      x: {
        type: "time",
        adapters: { date: { locale, ...(timeZone ? { zone: timeZone } : {}) } },
        time: {
          unit: "hour",
          displayFormats: { hour: "HH:mm" },
          tooltipFormat: "dd.MM. HH:mm",
        },
        grid: { display: false },
        border: { display: false },
        ticks: {
          color: css("--chart-text"),
          maxTicksLimit: 9,
          font: { size: 10 },
          maxRotation: 0,
        },
      },
      y: {
        beginAtZero: true,
        border: { display: false },
        grid: { color: css("--chart-grid"), drawTicks: false },
        ticks: {
          color: css("--chart-text"),
          maxTicksLimit: 6,
          padding: 12,
          font: { size: 10 },
        },
      },
    },
  };
}
// Tint planned intervals over the price area, clipped to the visible time scale.
const plannedWindowOverlay = {
  id: "plannedWindowOverlay",
  afterDatasetsDraw(chart) {
    const { ctx, chartArea, scales } = chart;
    if (!chartArea || !scales.x) return;
    ctx.save();
    ctx.beginPath();
    ctx.rect(chartArea.left, chartArea.top, chartArea.width, chartArea.height);
    ctx.clip();
    ctx.fillStyle = css("--plan-overlay");
    for (const window of planWindows()) {
      const left = Math.max(
        chartArea.left,
        scales.x.getPixelForValue(window.startTimestamp),
      );
      const right = Math.min(
        chartArea.right,
        scales.x.getPixelForValue(window.endTimestamp),
      );
      if (right > left)
        ctx.fillRect(left, chartArea.top, right - left, chartArea.height);
    }
    ctx.restore();
  },
};
function drawChart(view) {
  if (view.key !== activeTab) return;
  const container = document.getElementById(`${view.prefix}ChartContainer`);
  if (container.hidden) return;
  const data = datasets[view.key].map((item) => ({
    x: item.startTimestamp,
    y: displayedPrice(item),
  }));
  const options = buildChartOptions();
  if (view.key === "market-prices" && datasets[view.key].length) {
    const starts = datasets[view.key]
      .map((p) => number(p.startTimestamp))
      .filter((v) => v != null);
    const ends = datasets[view.key]
      .map((p) => number(p.endTimestamp))
      .filter((v) => v != null);
    if (
      starts.length &&
      ends.length &&
      Math.max(...ends) > Math.min(...starts)
    ) {
      options.scales.x.min = Math.min(...starts);
      options.scales.x.max = Math.max(...ends);
    }
  }
  let chart = charts.get(view.key);
  const dataset = {
    data,
    label: basis(),
    borderColor: css("--chart-line"),
    backgroundColor: css("--chart-fill"),
    borderWidth: 2,
    pointRadius: 0,
    pointHitRadius: 15,
    pointHoverRadius: 4,
    tension: 0,
    stepped: view.type === "line" ? "after" : false,
    fill: view.type === "line",
    borderRadius: view.type === "bar" ? 5 : 0,
    maxBarThickness: 45,
  };
  if (!chart) {
    chart = new Chart(document.getElementById(`${view.prefix}Chart`), {
      type: view.type,
      plugins: view.key === "market-prices" ? [plannedWindowOverlay] : [],
      data: { datasets: [dataset] },
      options,
    });
    charts.set(view.key, chart);
  } else {
    chart.data.datasets[0] = dataset;
    chart.options = options;
    chart.update("none");
    chart.resize();
  }
}
function viewMode(key) {
  return readUiState().viewModes?.[key] === "table" ? "table" : "chart";
}
function renderData(view) {
  const data = datasets[view.key];
  const empty = data.length === 0;
  const tableMode = viewMode(view.key) === "table";
  const table = document.getElementById(`${view.prefix}Table`);
  const tbody = document.getElementById(`${view.prefix}Tbody`);
  const emptyEl = document.getElementById(`${view.prefix}Empty`);
  emptyEl.hidden = !empty;
  emptyEl.textContent =
    view.key === "scheduled-charging-periods" ? t.emptyPlan : t.empty;
  table.hidden = empty || !tableMode;
  document.getElementById(`${view.prefix}ChartContainer`).hidden =
    empty || tableMode;
  if (view.key === "market-prices") {
    const legend = document.getElementById("plannedWindowLegend");
    legend.hidden =
      empty ||
      tableMode ||
      !planWindows().some((w) =>
        data.some(
          (p) =>
            p.startTimestamp < w.endTimestamp &&
            p.endTimestamp > w.startTimestamp,
        ),
      );
  }
  const button = document.getElementById(view.toggle);
  button.hidden = empty;
  button.setAttribute("aria-pressed", String(tableMode));
  button.querySelector("span").textContent = tableMode ? t.chart : t.table;
  button.querySelector("i").className =
    `fas ${tableMode ? "fa-chart-simple" : "fa-table"}`;
  tbody.replaceChildren(
    ...data.map((item) => {
      const row = document.createElement("tr");
      if (item.startTimestamp <= Date.now() && item.endTimestamp > Date.now())
        row.className = "highlight";
      for (const value of [
        dateTime(item.startTimestamp),
        dateTime(item.endTimestamp),
        format(displayedPrice(item)),
      ]) {
        const cell = document.createElement("td");
        cell.textContent = value;
        row.append(cell);
      }
      return row;
    }),
  );
  if (!empty && !tableMode) drawChart(view);
}
function renderAllData() {
  renderPriceSummary();
  views.forEach(renderData);
}
function applyTheme(theme) {
  const resolved = themes.includes(theme) ? theme : "default";
  document.documentElement.dataset.theme = resolved;
  document.getElementById("themeSelector").value = resolved;
  writeStorage("chargeControlTheme", resolved);
  renderAllData();
}
function validHours() {
  const inputs = ["nightStartInput", "nightEndInput"].map((id) =>
    document.getElementById(id),
  );
  const values = inputs.map((input) =>
    /^\d{1,2}$/.test(input.value) ? Number(input.value) : NaN,
  );
  const valid =
    values.every(
      (value) => Number.isInteger(value) && value >= 0 && value <= 23,
    ) && values[0] !== values[1];
  inputs.forEach((input) => input.setAttribute("aria-invalid", String(!valid)));
  if (!valid) {
    text("nightWindowStatus", t.invalidHours);
    document.getElementById("nightWindowStatus").classList.add("error");
    inputs
      .find(
        (_, i) =>
          !Number.isInteger(values[i]) || values[i] < 0 || values[i] > 23,
      )
      ?.focus();
    return null;
  }
  return { startHour: values[0], endHour: values[1] };
}
async function jsonRequest(url, options = {}) {
  const response = await fetch(url, {
    ...options,
    signal: options.signal || AbortSignal.timeout(8000),
    cache: "no-store",
  });
  if (!response.ok) throw new Error(`HTTP ${response.status}`);
  return response.json();
}
async function fetchStatus(force = false) {
  if (document.hidden && !force) return;
  if (statusRequest) {
    if (!force) return;
    statusRequest.abort();
  }
  const controller = new AbortController();
  const generation = ++requestGeneration;
  statusRequest = controller;
  const timeout = setTimeout(() => controller.abort(), 8000);
  const refresh = document.getElementById("refreshStatus");
  refresh.disabled = true;
  try {
    const data = await jsonRequest("/current-status", {
      signal: controller.signal,
    });
    if (generation !== requestGeneration) return;
    if (
      !data ||
      typeof data.batteryAvailable !== "boolean" ||
      typeof data.currentMode !== "string"
    )
      throw new Error("Invalid status payload");
    statusData = data;
    statusReceivedAt = performance.now();
    timeZone = data.timeZone;
    for (const view of views) {
      const key =
        view.key === "market-prices"
          ? "marketPrices"
          : view.key === "cheapest-periods"
            ? "cheapestPeriods"
            : "scheduledChargingPeriods";
      if (Array.isArray(data[key])) datasets[view.key] = data[key];
    }
    connection(true);
    renderStatus();
    if (data.nightHandbackPending || data.automaticHandbackPending)
      notice(t.nightHandbackPending, true);
    renderAllData();
    text("lastUpdated", `${t.lastUpdated} ${dateTime(Date.now(), false)}`);
  } catch (error) {
    if (generation === requestGeneration) connection(false);
  } finally {
    clearTimeout(timeout);
    if (generation === requestGeneration) {
      statusRequest = null;
      refresh.disabled = false;
    }
  }
}
async function executeAction(url, body, onSuccess) {
  if (
    actionBusy ||
    !connected ||
    (!statusData?.batteryAvailable &&
      !(url === "/toggle-night-charging" && body.nightChargingIdle === false))
  )
    return;
  actionBusy = true;
  // Retire any earlier status request so it cannot overwrite the acknowledged result.
  ++requestGeneration;
  statusRequest?.abort();
  statusRequest = null;
  setControls();
  try {
    const result = await jsonRequest(url, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(body),
    });
    if (result.success !== true) {
      if (
        url === "/toggle-night-charging" &&
        body.nightChargingIdle === false &&
        result.message ===
          "Night idle disabled; return to automatic control failed"
      ) {
        notice(t.nightHandbackPending, true);
        return;
      }
      throw new Error("Action rejected by battery service");
    }
    if (onSuccess) onSuccess();
    notice(t.actionSuccess);
  } catch (error) {
    notice(t.actionFailed, true);
  } finally {
    actionBusy = false;
    await fetchStatus(true);
    setControls();
  }
}
document.addEventListener("DOMContentLoaded", () => {
  const stored = readUiState();
  activeTab = tabs.includes(stored.activeTab)
    ? stored.activeTab
    : "market-prices";
  document
    .getElementById("themeSelector")
    .addEventListener("change", (event) => applyTheme(event.target.value));
  document
    .getElementById("languageSelector")
    .addEventListener("change", (event) => {
      const url = new URL(window.location.href);
      url.searchParams.set("lang", event.target.value);
      window.location.assign(url);
    });
  const priceToggle = document.getElementById("priceModeToggle");
  priceToggle.checked = priceMode === "BRUTTO";
  priceToggle.addEventListener("change", () => {
    priceMode = priceToggle.checked ? "BRUTTO" : "NETTO";
    writeStorage("priceMode", priceMode);
    renderAllData();
  });
  document
    .getElementById("refreshStatus")
    .addEventListener("click", () => fetchStatus(true));
  document
    .getElementById("retryStatus")
    .addEventListener("click", () => fetchStatus(true));
  document
    .getElementById("automaticBtn")
    .addEventListener("click", () =>
      executeAction("/toggle-mode", { mode: "standard" }),
    );
  document.getElementById("modeBtn").addEventListener("click", () =>
    executeAction("/toggle-mode", {
      mode: statusData?.currentMode === "idle" ? "standard" : "idle",
    }),
  );
  const modalEl = document.getElementById("confirmationModal");
  const modal = bootstrap.Modal.getOrCreateInstance(modalEl);
  document.getElementById("chargingBtn").addEventListener("click", () => {
    if (statusData?.isCharging)
      executeAction("/toggle-charging", { charging: "stop" });
    else if (!actionBusy) {
      text("confirmationPrice", format(displayedPrice(statusData)));
      modal.show();
    }
  });
  modalEl.addEventListener("shown.bs.modal", () =>
    document.getElementById("cancelStart").focus(),
  );
  modalEl.addEventListener("hidden.bs.modal", () =>
    document.getElementById("chargingBtn").focus(),
  );
  document.getElementById("confirmStart").addEventListener("click", () => {
    modal.hide();
    executeAction("/toggle-charging", { charging: "start" });
  });
  ["nightStartInput", "nightEndInput"].forEach((id) => {
    document.getElementById(id).addEventListener("input", (event) => {
      dirtyHours = true;
      text("nightWindowStatus", t.unsaved);
      document.getElementById("nightWindowStatus").classList.remove("error");
      event.target.removeAttribute("aria-invalid");
    });
  });
  const savedHours = () => {
    dirtyHours = false;
    text("nightWindowStatus", t.saved);
    document.getElementById("nightWindowStatus").classList.remove("error");
  };
  document
    .getElementById("nightWindowForm")
    .addEventListener("submit", (event) => {
      event.preventDefault();
      const hours = validHours();
      if (hours) executeAction("/night-charging-window", hours, savedHours);
    });
  document.getElementById("nightChargingBtn").addEventListener("click", () => {
    const next = !statusData?.nightChargingIdle;
    const hours = next ? validHours() : {};
    if (hours)
      executeAction(
        "/toggle-night-charging",
        { nightChargingIdle: next, ...hours },
        next ? savedHours : null,
      );
  });
  views.forEach((view) => {
    bootstrap.Tab.getOrCreateInstance(
      document.getElementById(`${view.key}-tab`),
    );
    document.getElementById(view.toggle).addEventListener("click", () => {
      saveUiState({
        viewModes: {
          ...(readUiState().viewModes || {}),
          [view.key]: viewMode(view.key) === "chart" ? "table" : "chart",
        },
      });
      renderData(view);
    });
    document
      .getElementById(`${view.key}-tab`)
      .addEventListener("shown.bs.tab", () => {
        activeTab = view.key;
        saveUiState({ activeTab });
        renderData(view);
      });
  });
  applyTheme(readStorage("chargeControlTheme"));
  bootstrap.Tab.getOrCreateInstance(
    document.getElementById(`${activeTab}-tab`),
  ).show();
  setControls();
  fetchStatus(true);
  setInterval(() => {
    if (!actionBusy) fetchStatus();
  }, 10000);
  document.addEventListener("visibilitychange", () => {
    if (!document.hidden && !actionBusy) fetchStatus(true);
  });
});
