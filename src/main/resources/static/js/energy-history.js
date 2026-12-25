"use strict";

document.addEventListener("DOMContentLoaded", () => {
  const labels = window.AppData?.translations || {};
  const container = document.getElementById("energyHistoryChartContainer");
  const message = document.getElementById("energyHistoryMessage");
  const previous = document.getElementById("historyPrevious");
  const next = document.getElementById("historyNext");
  const dateLabel = document.getElementById("historyDate");
  const canvas = document.getElementById("energyHistoryChart");
  if (!container || !window.Chart) return;

  const locale = document.documentElement.lang === "de" ? "de-DE" : "en-GB";
  const timeZone =
    window.AppData?.timeZone ||
    Intl.DateTimeFormat().resolvedOptions().timeZone;
  const retention = 120 * 60 * 60 * 1000;
  let dayOffset = 0;
  let chart = null;
  let request = null;
  let lastSamples = [];
  let lastBounds = null;

  function bounds() {
    const now = Date.now();
    const start = window.luxon.DateTime.fromMillis(now, { zone: timeZone })
      .minus({ days: dayOffset })
      .startOf("day");
    const end = start.plus({ days: 1 });
    return {
      from: Math.max(start.toMillis(), now - retention),
      to: Math.min(end.toMillis(), now),
      date: start.toJSDate(),
    };
  }

  function color(name) {
    return getComputedStyle(document.documentElement)
      .getPropertyValue(name)
      .trim();
  }

  function showMessage(value) {
    message.textContent = value;
    message.hidden = !value;
    container.hidden = !!value;
  }

  function draw(samples, range) {
    lastSamples = samples;
    lastBounds = range;
    if (chart) chart.destroy();
    chart = null;
    if (!samples.length) {
      showMessage(labels.historyEmpty);
      return;
    }
    showMessage("");
    const points = (field, scale = 1) =>
      samples.map((sample) => ({
        x: sample.timestampMillis,
        y: sample[field] / scale,
      }));
    const power = (label, field, fill) => ({
      type: "bar",
      label,
      data: points(field, 1000),
      yAxisID: "power",
      backgroundColor: fill,
      barThickness: 3,
    });
    chart = new Chart(canvas, {
      type: "bar",
      data: {
        datasets: [
          power(labels.historySolar, "productionW", "#e4ae32"),
          power(labels.historyGrid, "gridImportW", "#208ebc"),
          power(labels.historyCharge, "batteryChargeW", "#31b7b0"),
          power(labels.historyDischarge, "batteryDischargeW", "#ed8159"),
          {
            type: "line",
            label: labels.historySoc,
            data: points("stateOfCharge"),
            yAxisID: "soc",
            borderColor: "#84cf86",
            backgroundColor: "#84cf86",
            borderWidth: 3,
            pointRadius: samples.length === 1 ? 5 : 0,
            pointHoverRadius: 5,
            tension: 0.15,
          },
        ],
      },
      options: {
        responsive: true,
        maintainAspectRatio: false,
        animation: false,
        interaction: { mode: "index", intersect: false },
        plugins: {
          legend: {
            labels: {
              color: color("--chart-text"),
              boxWidth: 12,
              boxHeight: 12,
              padding: 10,
              font: { size: 11 },
            },
          },
          tooltip: {
            backgroundColor: color("--surface"),
            titleColor: color("--text"),
            bodyColor: color("--text"),
            borderColor: color("--border"),
            borderWidth: 1,
            callbacks: {
              label: (context) => {
                const value = new Intl.NumberFormat(locale, {
                  maximumFractionDigits: 2,
                }).format(context.parsed.y);
                const unit = context.dataset.yAxisID === "soc" ? "%" : "kW";
                return `${context.dataset.label}: ${value} ${unit}`;
              },
              afterBody: (items) => {
                const sample = samples[items[0]?.dataIndex];
                if (!sample) return "";
                const sources = [];
                if (sample.gridToBattery)
                  sources.push(labels.historySourceGrid);
                if (sample.productionToBattery)
                  sources.push(labels.historySourceSolar);
                return sources;
              },
            },
          },
        },
        scales: {
          x: {
            type: "time",
            adapters: { date: { locale, zone: timeZone } },
            min: range.from,
            max: range.to,
            time: { unit: "hour", displayFormats: { hour: "HH:mm" } },
            ticks: { color: color("--chart-text"), maxTicksLimit: 9 },
            grid: { color: color("--chart-grid") },
          },
          power: {
            position: "left",
            beginAtZero: true,
            title: { display: true, text: "kW", color: color("--chart-text") },
            ticks: { color: color("--chart-text") },
            grid: { color: color("--chart-grid") },
          },
          soc: {
            position: "right",
            min: 0,
            max: 100,
            title: { display: true, text: "%", color: color("--chart-text") },
            ticks: { color: color("--chart-text") },
            grid: { drawOnChartArea: false },
          },
        },
      },
    });
  }

  async function load() {
    request?.abort();
    request = new AbortController();
    const currentRequest = request;
    const range = bounds();
    previous.disabled = dayOffset >= 5;
    next.disabled = dayOffset === 0;
    dateLabel.textContent =
      dayOffset === 0
        ? labels.historyToday
        : new Intl.DateTimeFormat(locale, {
            dateStyle: "full",
            timeZone,
          }).format(range.date);
    container.setAttribute("aria-busy", "true");
    try {
      const url = new URL("/api/energy-history", window.location.origin);
      url.searchParams.set("from", String(range.from));
      url.searchParams.set("to", String(range.to));
      const response = await fetch(url, {
        signal: currentRequest.signal,
        cache: "no-store",
      });
      if (!response.ok) throw new Error("History request failed");
      const samples = await response.json();
      if (request === currentRequest) draw(samples, range);
    } catch (error) {
      if (error.name !== "AbortError" && request === currentRequest)
        showMessage(labels.historyError);
    } finally {
      if (request === currentRequest) {
        request = null;
        container.setAttribute("aria-busy", "false");
      }
    }
  }

  previous.addEventListener("click", () => {
    dayOffset = Math.min(5, dayOffset + 1);
    load();
  });
  next.addEventListener("click", () => {
    dayOffset = Math.max(0, dayOffset - 1);
    load();
  });
  new MutationObserver(() => {
    if (lastSamples.length && lastBounds) draw(lastSamples, lastBounds);
  }).observe(document.documentElement, {
    attributes: true,
    attributeFilter: ["data-theme"],
  });
  setInterval(() => {
    if (!document.hidden && dayOffset === 0) load();
  }, 300000);
  document.addEventListener("visibilitychange", () => {
    if (!document.hidden && dayOffset === 0) load();
  });
  load();
});
