const { test, expect } = require("@playwright/test");

test("adaptive plan fits the dashboard and shows its direct-control limits", async ({
  page,
}) => {
  const errors = [];
  page.on("pageerror", (error) => errors.push(error.message));
  await page.route("**/current-status", async (route) => {
    const response = await route.fetch();
    const status = await response.json();
    status.adaptivePlan = {
      active: true,
      plannedSoc: 76,
      preferredSoc: 80,
      maximumSoc: 90,
      minimumSoc: 25,
      projectedCostCt: 80,
      horizonEnd: Date.now() + 12 * 60 * 60 * 1000,
      nextWindowStart: Date.now() + 60 * 60 * 1000,
      validUntil: Date.now() + 60 * 60 * 1000,
    };
    await route.fulfill({ response, json: status });
  });

  await page.goto("/charging-status?lang=de");
  await expect(page.locator("#adaptivePlanMode")).toHaveText(
    "Adaptiver Ladeplan aktiv",
  );
  await expect(page.locator("#adaptivePlanDetails")).toBeHidden();
  await page.locator(".adaptive-plan summary").click();
  await expect(page.locator("#adaptivePlanDetails")).toBeVisible();
  await expect(page.locator("#adaptiveProjected")).toHaveText("76 %");
  await expect(page.locator("#adaptiveReference")).toHaveText("80 %");
  await expect(page.locator("#adaptiveLimit")).toHaveText("90 %");
  await expect(page.locator("#adaptiveReserve")).toHaveText("25 %");
  await expect(page.locator("#adaptiveNext")).toContainText("Nächster Start");
  await expect(page.locator("#energyHistoryChartContainer")).toBeVisible();
  await expect(page.locator("#marketPricesChart")).toBeVisible();

  const geometry = await page.locator(".adaptive-plan").evaluate((element) => {
    const box = element.getBoundingClientRect();
    return { left: box.left, right: box.right, viewport: innerWidth };
  });
  expect(geometry.left).toBeGreaterThanOrEqual(0);
  expect(geometry.right).toBeLessThanOrEqual(geometry.viewport + 1);
  expect(errors).toEqual([]);
});

test("dashboard shows standard schedule when adaptive plan is unavailable", async ({
  page,
}) => {
  await page.goto("/charging-status?lang=de");
  await expect(page.locator("#adaptivePlanMode")).toHaveText(
    "Standard-Ladeplan aktiv",
  );
  await expect(page.locator("#adaptivePlanDetails")).toBeHidden();
});
