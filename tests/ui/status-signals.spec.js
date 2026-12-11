const { test, expect } = require("@playwright/test");
const AxeBuilder = require("@axe-core/playwright").default;
let browserErrors;

test.beforeEach(async ({ request, page }) => {
  browserErrors = [];
  page.on("pageerror", (error) => browserErrors.push(error.message));
  await request.post("/__test/reset");
});
test.afterEach(() => {
  expect(browserErrors).toEqual([]);
});

async function statusFixture(page, overrides = {}) {
  let state = overrides;
  await page.route("**/current-status", async (route) => {
    const response = await route.fetch();
    await route.fulfill({ json: { ...(await response.json()), ...state } });
  });
  return async (next) => {
    state = next;
    await page.locator("#refreshStatus").click();
  };
}

async function expectAlignedNightSignals(page) {
  const positions = await page
    .locator(".night-signals > div")
    .evaluateAll((rows) =>
      rows.map((row) => ({
        led: row.querySelector(".status-led").getBoundingClientRect().left,
        text: row.querySelector("dd > span:last-child").getBoundingClientRect()
          .left,
      })),
    );
  expect(positions).toHaveLength(2);
  expect(Math.abs(positions[0].led - positions[1].led)).toBeLessThan(1);
  expect(Math.abs(positions[0].text - positions[1].text)).toBeLessThan(1);
}

test("switching quiet hours updates the short explanation and visible LED in both languages", async ({
  page,
}) => {
  for (const language of ["de", "en"]) {
    await page.goto(`/charging-status?lang=${language}`);
    await expect(page.locator("#connectionLabel")).toHaveText(
      language === "de" ? "Auf aktuellem Stand" : "Up to date",
    );
    const off =
      language === "de"
        ? "Aus · Ladeplan bleibt aktiv."
        : "Off · charging plan stays active.";
    const on =
      language === "de"
        ? "An · Entladeschutz im Ruhezeitfenster. Netzladen nach Plan."
        : "On · discharge protection during quiet hours. Grid charging follows the plan.";
    const led = page.locator(".night-state .status-led");
    await expect(led).toBeVisible();
    await expect(led).toHaveCSS("width", "12px");
    await expect(led).toHaveCSS("height", "12px");
    await expect(page.locator(".night-signals")).toHaveCSS("display", "grid");
    await expect(page.locator("#nightPanel > .panel-description")).toHaveCount(
      0,
    );
    for (let cycle = 0; cycle < 2; cycle++) {
      await expect(page.locator("#nightExplanation")).toHaveText(off);
      await expectAlignedNightSignals(page);
      await expect(led).toHaveCSS("background-color", "rgba(0, 0, 0, 0)");
      await page.locator("#nightChargingBtn").click();
      await expect(page.locator("#nightChargingBtn")).toHaveAttribute(
        "aria-checked",
        "true",
      );
      await expect(page.locator("#nightExplanation")).toHaveText(on);
      await expectAlignedNightSignals(page);
      await expect(led).toHaveCSS("background-color", "rgb(230, 164, 56)");
      await page.locator("#nightChargingBtn").click();
      await expect(page.locator("#nightChargingBtn")).toHaveAttribute(
        "aria-checked",
        "false",
      );
      await expect(page.locator("#nightExplanation")).toHaveText(off);
    }
  }
});

test("dashboard bypasses old asset URLs with content fingerprints", async ({
  page,
}) => {
  const legacyRequests = [];
  page.on("request", (request) => {
    const path = new URL(request.url()).pathname.split(";")[0];
    if (["/css/darkmode.css", "/js/main.js"].includes(path))
      legacyRequests.push(path);
  });
  await page.goto("/charging-status?lang=de");
  await expect(page.locator("#connectionLabel")).toHaveText(
    "Auf aktuellem Stand",
  );
  await expect(page.locator('link[href*="/css/darkmode-"]')).toHaveAttribute(
    "href",
    /\/css\/darkmode-[a-f0-9]{32}\.css(?:;jsessionid=[\w.-]+)?$/,
  );
  await expect(page.locator('script[src*="/js/main-"]')).toHaveAttribute(
    "src",
    /\/js\/main-[a-f0-9]{32}\.js(?:;jsessionid=[\w.-]+)?$/,
  );
  expect(legacyRequests).toEqual([]);
});

test("night protection yields to planned and manual charging and resumes afterwards", async ({
  page,
}) => {
  const night = {
    nightChargingIdle: true,
    nightWindowActive: true,
    nightIdleActive: true,
    batteryDischarging: false,
  };
  const update = await statusFixture(page, night);
  await page.goto("/charging-status?lang=de");
  await expect(page.locator("#protectionValue")).toHaveText("Jetzt aktiv");
  await expect(page.locator("#nightPanel")).toHaveAttribute(
    "data-signal",
    "protected",
  );
  await expect(page.locator("#nightExplanation")).toContainText(
    "Netzladen nach Plan.",
  );
  await update({
    ...night,
    nightIdleActive: false,
    scheduledChargingActive: true,
    operatingMode: "1",
  });
  await expect(page.locator("#gridValue")).toHaveText("Planladung läuft");
  await expect(page.locator("#gridSignal")).toHaveAttribute(
    "data-signal",
    "charging",
  );
  await expect(page.locator("#protectionSignal")).toHaveAttribute(
    "data-signal",
    "off",
  );
  await expect(page.locator("#nightExplanation")).toContainText(
    "danach wieder Entladeschutz.",
  );
  await expect(page.locator("#modeStatus")).toHaveText("Manuell");
  await update({ ...night, nightIdleActive: false, isCharging: true });
  await expect(page.locator("#gridValue")).toHaveText("Manuell gestartet");
  await expect(page.locator("#gridSignal .status-led")).toHaveCSS(
    "background-color",
    "rgb(37, 196, 134)",
  );
  await expect(page.locator("#chargingBtn")).toHaveAttribute(
    "data-signal",
    "charging",
  );
  await update(night);
  await expect(page.locator("#protectionValue")).toHaveText("Jetzt aktiv");
  await expect(page.locator("#gridValue")).toHaveText("Nach Ladeplan");
  await expect(page.locator("#nightChargingBtn")).toHaveAttribute(
    "aria-checked",
    "true",
  );
  await update({
    ...night,
    nightChargingIdle: false,
    nightIdleActive: false,
    isCharging: true,
  });
  await expect(page.locator("#nightPanel")).toHaveAttribute(
    "data-signal",
    "off",
  );
  await expect(page.locator("#gridValue")).toHaveText("Manuell gestartet");
  await expect(page.locator("#gridSignal .status-led")).toHaveCSS(
    "background-color",
    "rgb(37, 196, 134)",
  );
  await expect(page.locator("#protectionSignal .status-led")).toHaveCSS(
    "background-color",
    "rgba(0, 0, 0, 0)",
  );
});

test("disabled, waiting, paused, discharging and pending night states stay truthful", async ({
  page,
}) => {
  const night = {
    nightChargingIdle: true,
    nightWindowActive: true,
    nightIdleActive: true,
  };
  const update = await statusFixture(page, {
    ...night,
    nightChargingIdle: false,
  });
  await page.goto("/charging-status?lang=de");
  await expect(page.locator("#protectionValue")).toHaveText("Aus");
  await expect(page.locator("#nightExplanation")).toContainText(
    "Aus · Ladeplan bleibt aktiv.",
  );
  await update({ ...night, nightWindowActive: false });
  await expect(page.locator("#protectionValue")).toHaveText("Vorgemerkt");
  await expect(page.locator("#nightExplanation")).toContainText(
    "Netzladen nach Plan.",
  );
  await update({ ...night, currentMode: "idle" });
  await expect(page.locator("#nightExplanation")).toContainText(
    "Für Planladung Automatik wählen.",
  );
  await expect(page.locator("#modeBtn")).toHaveAttribute(
    "data-signal",
    "waiting",
  );
  await expect(page.locator("#protectionSignal")).toHaveAttribute(
    "data-signal",
    "off",
  );
  await update({ ...night, batteryCharging: false, batteryDischarging: true });
  await expect(page.locator("#nightExplanation")).toContainText(
    "Entladung erkannt",
  );
  await expect(page.locator("#protectionValue")).toHaveText("Nicht bestätigt");
  await expect(page.locator("#batteryActivity")).toHaveAttribute(
    "data-signal",
    "waiting",
  );
  await expect(page.locator("#batteryActivity .live-dot")).toHaveCSS(
    "background-color",
    "rgb(230, 164, 56)",
  );
  await expect(page.locator("#nightPanel")).toHaveAttribute(
    "data-signal",
    "waiting",
  );
  await update({ ...night, nightHandbackPending: true });
  await expect(page.locator("#protectionValue")).toHaveText("Nicht bestätigt");
  await expect(page.locator("#nightExplanation")).toContainText(
    "nicht bestätigt",
  );
  await update({ ...night, batteryAvailable: false });
  await expect(page.locator("#protectionValue")).toHaveText("Nicht verfügbar");
  await expect(page.locator("#nightPanel")).toHaveAttribute(
    "data-signal",
    "off",
  );
});

test("connection failure clears active signals and recovery restores them", async ({
  page,
}) => {
  await statusFixture(page, {
    nightChargingIdle: true,
    nightWindowActive: true,
    nightIdleActive: true,
  });
  await page.goto("/charging-status?lang=de");
  await expect(page.locator("#nightPanel")).toHaveAttribute(
    "data-signal",
    "protected",
  );
  const fail = (route) => route.fulfill({ status: 503, body: "{}" });
  await page.route("**/current-status", fail);
  await page.locator("#refreshStatus").click();
  await expect(page.locator("#connectionState")).toHaveAttribute(
    "data-signal",
    "error",
  );
  await expect(page.locator("#nightPanel")).toHaveAttribute(
    "data-signal",
    "off",
  );
  await expect(page.locator("#batteryActivity")).toHaveAttribute(
    "data-signal",
    "off",
  );
  await expect(page.locator("#nightExplanation")).toContainText(
    "Verbindung unterbrochen",
  );
  await page.unroute("**/current-status", fail);
  await page.locator("#retryStatus").click();
  await expect(page.locator("#nightPanel")).toHaveAttribute(
    "data-signal",
    "protected",
  );
});

test("next grid window uses server time, sorts plans and ignores expired windows", async ({
  page,
}) => {
  const now = Date.UTC(2026, 11, 11, 20);
  const periods = [
    { startTimestamp: now + 7200000, endTimestamp: now + 10800000 },
    { startTimestamp: now - 7200000, endTimestamp: now - 3600000 },
    { startTimestamp: now, endTimestamp: now + 3600000 },
  ];
  const update = await statusFixture(page, {
    serverTime: now,
    timeZone: "Europe/Berlin",
    scheduledChargingPeriods: periods,
  });
  await page.goto("/charging-status?lang=de");
  await expect(page.locator("#nextGridWindow")).toContainText("21:00");
  await expect(page.locator("#nextGridWindow")).toContainText("22:00");
  await update({ scheduledChargingPeriods: [] });
  await expect(page.locator("#nextGridWindow")).toHaveText(
    "Kein Ladefenster geplant",
  );
});

test("unchanged status does not repeatedly announce the quiet-hours summary", async ({
  page,
}) => {
  const update = await statusFixture(page);
  await page.goto("/charging-status?lang=de");
  await expect(page.locator("#connectionLabel")).toHaveText(
    "Auf aktuellem Stand",
  );
  await page.evaluate(() => {
    window.nightAnnouncements = 0;
    new MutationObserver((records) => {
      window.nightAnnouncements += records.length;
    }).observe(document.querySelector(".night-summary"), {
      childList: true,
      characterData: true,
      subtree: true,
    });
  });
  await Promise.all([
    page.waitForResponse("**/current-status"),
    page.locator("#refreshStatus").click(),
  ]);
  await expect(page.locator("#refreshStatus")).toBeEnabled();
  expect(await page.evaluate(() => window.nightAnnouncements)).toBe(0);
  await update({
    nightChargingIdle: true,
    nightWindowActive: true,
    nightIdleActive: true,
  });
  await expect(page.locator("#protectionValue")).toHaveText("Jetzt aktiv");
  expect(await page.evaluate(() => window.nightAnnouncements)).toBeGreaterThan(
    0,
  );
});

test("app wordmark and monitor load locally and fit phones and larger screens", async ({
  page,
}) => {
  await page.goto("/charging-status?lang=de");
  const mark = page.locator(".brand-wordmark");
  await expect(mark).toBeVisible();
  expect(
    await mark.evaluate((img) => img.complete && img.naturalWidth > 0),
  ).toBe(true);
  for (const width of [320, 768, 1440]) {
    await page.setViewportSize({ width, height: 1000 });
    const box = await mark.boundingBox();
    expect(box.width).toBeCloseTo(width <= 650 ? 130 : 170, 1);
    expect(box.height).toBeCloseTo(width <= 650 ? 46 : 60, 1);
    await expect
      .poll(() => page.evaluate(() => document.documentElement.scrollWidth))
      .toBeLessThanOrEqual(width);
    if (width > 650) {
      const monitor = page.locator(".rail-logo img");
      await expect(monitor).toBeVisible();
      expect(
        await monitor.evaluate((img) => img.complete && img.naturalWidth > 0),
      ).toBe(true);
    }
  }
});

test("night status fits all themes and breakpoints in both languages and has accessible contrast", async ({
  page,
}) => {
  test.setTimeout(120000);
  const update = await statusFixture(page, {
    nightChargingIdle: true,
    nightWindowActive: true,
    nightIdleActive: true,
  });
  for (const language of ["de", "en"]) {
    await page.goto(`/charging-status?lang=${language}`);
    await expect(page.locator("#protectionValue")).toHaveText(
      language === "de" ? "Jetzt aktiv" : "Active now",
    );
    for (const theme of ["default", "dark", "energy", "solar", "ember"]) {
      await page.selectOption("#themeSelector", theme);
      await expect(page.locator("#protectionSignal .status-led")).toHaveCSS(
        "background-color",
        "rgb(46, 207, 224)",
      );
      for (const width of [320, 390, 768, 834, 1024, 1440]) {
        await page.setViewportSize({ width, height: 1000 });
        await expectAlignedNightSignals(page);
        await expect
          .poll(() => page.evaluate(() => document.documentElement.scrollWidth))
          .toBeLessThanOrEqual(width);
        expect(
          await page
            .locator("#nightPanel")
            .evaluate((el) => el.scrollWidth <= el.clientWidth),
        ).toBe(true);
      }
      const results = await new AxeBuilder({ page })
        .include("#nightPanel")
        .withTags(["wcag2a", "wcag2aa", "wcag21aa", "wcag22aa"])
        .analyze();
      expect(results.violations).toEqual([]);
    }
  }
  await update({
    nightChargingIdle: true,
    nightWindowActive: true,
    nightIdleActive: false,
    scheduledChargingActive: true,
  });
  await expect(page.locator("#gridValue")).toHaveText("Planned charge running");
  await expect(page.locator("#nightExplanation")).toContainText(
    "discharge protection resumes afterwards",
  );
});
