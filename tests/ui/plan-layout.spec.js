const { test, expect } = require("@playwright/test");

test("plan windows, disclosure and responsive layout across themes", async ({
  page,
}) => {
  const now = Date.now();
  await page.route("**/current-status", async (route) => {
    const response = await route.fetch();
    const status = await response.json();
    status.adaptivePlan = {
      active: true,
      plannedSoc: 76,
      preferredSoc: 80,
      maximumSoc: 90,
      minimumSoc: 25,
      nextWindowStart: now + 3600000,
      windows: [{ startTimestamp: now + 3600000, endTimestamp: now + 7200000 }],
    };
    status.marketPrices = Array.from({ length: 12 }, (_, i) => ({
      startTimestamp: now + i * 3600000,
      endTimestamp: now + (i + 1) * 3600000,
      marketPrice: 10,
      displayPriceNettoCt: 10,
      displayPriceBruttoCt: 15,
    }));
    await route.fulfill({ response, json: status });
  });
  const errors = [];
  page.on("pageerror", (e) => errors.push(e.message));
  await page.goto("/charging-status?lang=de");
  await expect(page.locator("#adaptivePlanMode")).toHaveText(
    "Adaptiver Ladeplan aktiv",
  );
  await expect(page.locator("#plannedWindowLegend")).toBeVisible();
  for (const width of [320, 390, 768, 834, 1024, 1440]) {
    await page.setViewportSize({ width, height: 900 });
    for (const theme of ["default", "dark", "energy", "solar", "ember"]) {
      await page.evaluate((theme) => {
        document.documentElement.dataset.theme = theme;
      }, theme);
      const summary = page.locator(".adaptive-plan summary");
      if (!(await page.locator(".adaptive-plan").evaluate((el) => el.open)))
        await summary.click();
      await expect(page.locator("#adaptivePlanDetails")).toBeVisible();
      const bounds = await page.evaluate(() => {
        const panel = document
          .querySelector(".adaptive-plan")
          .getBoundingClientRect();
        const elements = [
          ...document.querySelectorAll(
            ".adaptive-plan summary > *, .adaptive-plan-details > div",
          ),
        ].filter((el) => el.getClientRects().length);
        return {
          pageWidth: document.documentElement.scrollWidth,
          viewport: innerWidth,
          inside: elements.every((el) => {
            const r = el.getBoundingClientRect();
            return r.left >= panel.left - 1 && r.right <= panel.right + 1;
          }),
          overlap: elements.some((el, i) =>
            elements.slice(i + 1).some((other) => {
              const a = el.getBoundingClientRect(),
                b = other.getBoundingClientRect();
              return (
                Math.min(a.right, b.right) - Math.max(a.left, b.left) > 1 &&
                Math.min(a.bottom, b.bottom) - Math.max(a.top, b.top) > 1
              );
            }),
          ),
        };
      });
      expect(bounds.pageWidth).toBeLessThanOrEqual(bounds.viewport + 1);
      expect(bounds.inside).toBeTruthy();
      expect(bounds.overlap).toBeFalsy();
    }
  }
  await page.locator(".adaptive-plan summary").click();
  await expect(page.locator("#adaptivePlanDetails")).toBeHidden();
  await page.locator("#toggleMarketPrices").click();
  await expect(page.locator("#plannedWindowLegend")).toBeHidden();
  await page.locator("#toggleMarketPrices").click();
  await expect(page.locator("#plannedWindowLegend")).toBeVisible();
  expect(errors).toEqual([]);
});

test("disconnection hides planned values and overlay", async ({ page }) => {
  await page.goto("/charging-status?lang=de");
  await expect(page.locator("#adaptivePlanMode")).not.toHaveText("");
  await page.route("**/current-status", (route) => route.abort());
  await page.locator("#refreshStatus").click();
  await expect(page.locator("#adaptivePlanMode")).toHaveText(
    "Planung nicht verfügbar",
  );
  await expect(page.locator("#adaptivePlanDetails")).toBeHidden();
  await expect(page.locator("#plannedWindowLegend")).toBeHidden();
});

test("current window follows server time and expires into the next window", async ({
  page,
}) => {
  const server = Date.now() + 2 * 3600000;
  let later = false;
  await page.route("**/current-status", async (route) => {
    const response = await route.fetch();
    const status = await response.json();
    status.serverTime = server + (later ? 7200000 : 0);
    status.adaptivePlan = {
      active: true,
      plannedSoc: 76,
      preferredSoc: 80,
      maximumSoc: 90,
      minimumSoc: 25,
      windows: [
        { startTimestamp: server - 60000, endTimestamp: server + 60000 },
        { startTimestamp: server + 10800000, endTimestamp: server + 14400000 },
      ],
    };
    await route.fulfill({ response, json: status });
  });
  await page.goto("/charging-status?lang=de");
  await expect(page.locator("#adaptivePlanStatus")).toHaveText(
    "Ladefenster läuft jetzt",
  );
  later = true;
  await page.locator("#refreshStatus").click();
  await expect(page.locator("#adaptivePlanStatus")).toContainText(
    "Nächster Start",
  );
});
