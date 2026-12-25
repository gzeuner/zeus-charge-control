const { test, expect } = require("@playwright/test");

test("energy history shows measurements and limits day navigation to five days", async ({
  page,
}) => {
  const errors = [];
  page.on("pageerror", (error) => errors.push(error.message));
  await page.goto("/charging-status?lang=de");

  const history = page.locator(".energy-history");
  await expect(history).toBeVisible();
  await expect(page.locator("#energyHistoryChartContainer")).toBeVisible();
  await expect
    .poll(() =>
      page.evaluate(
        () => Chart.getChart("energyHistoryChart")?.data.datasets.length,
      ),
    )
    .toBe(5);
  const chartValues = await page.evaluate(() => {
    const historyChart = Chart.getChart("energyHistoryChart");
    const priceChart = Chart.getChart("marketPricesChart");
    return {
      solarKw: historyChart.data.datasets[0].data.at(-1).y,
      chargeKw: historyChart.data.datasets[2].data.at(-1).y,
      stateOfCharge: historyChart.data.datasets[4].data.at(-1).y,
      stateOfChargePointRadius: historyChart.data.datasets[4].pointRadius,
      pricePoints: priceChart.data.datasets[0].data.length,
      historyZone: historyChart.options.scales.x.adapters.date.zone,
      serverZone: window.AppData.timeZone,
    };
  });
  expect(chartValues).toMatchObject({
    solarKw: 3.2,
    chargeKw: 2.04,
    stateOfCharge: 64,
    stateOfChargePointRadius: 5,
    pricePoints: 30,
  });
  expect(chartValues.historyZone).toBe(chartValues.serverZone);
  await expect(page.locator("#historyDate")).toHaveText("Heute");
  await expect(page.locator("#historyNext")).toBeDisabled();

  for (let day = 0; day < 5; day++) {
    await page.locator("#historyPrevious").click();
  }
  await expect(page.locator("#historyPrevious")).toBeDisabled();
  await expect(page.locator("#historyDate")).not.toHaveText("Heute");
  await expect(page.locator("#energyHistoryMessage")).toBeVisible();
  await page.locator("#historyNext").click();
  await expect(page.locator("#historyPrevious")).toBeEnabled();
  expect(errors).toEqual([]);
});

test("energy history draws a multi-point charge trend and follows the theme", async ({
  page,
}) => {
  const errors = [];
  page.on("pageerror", (error) => errors.push(error.message));
  const now = Date.now();
  const samples = Array.from({ length: 12 }, (_, index) => ({
    timestampMillis: now - (11 - index) * 5 * 60 * 1000,
    productionW: 500 + index * 100,
    gridImportW: index % 2 ? 200 : 0,
    gridExportW: 0,
    batteryChargeW: 300 + index * 50,
    batteryDischargeW: 0,
    stateOfCharge: 55 + index,
    gridToBattery: index % 2 === 1,
    productionToBattery: true,
  }));
  await page.route("**/api/energy-history?*", (route) =>
    route.fulfill({ json: samples }),
  );
  await page.goto("/charging-status?lang=de");
  await expect(page.locator("#energyHistoryChartContainer")).toBeVisible();
  await expect
    .poll(() =>
      page.evaluate(
        () =>
          Chart.getChart("energyHistoryChart")?.data.datasets[4].data.length,
      ),
    )
    .toBe(12);
  const trend = await page.evaluate(() => {
    const chart = Chart.getChart("energyHistoryChart");
    return {
      start: chart.data.datasets[4].data[0].y,
      end: chart.data.datasets[4].data.at(-1).y,
      points: chart.getDatasetMeta(4).data.length,
    };
  });
  expect(trend).toEqual({ start: 55, end: 66, points: 12 });

  await page.selectOption("#themeSelector", "dark");
  await expect
    .poll(() =>
      page.evaluate(
        () =>
          Chart.getChart("energyHistoryChart")?.options.scales.x.ticks.color,
      ),
    )
    .toBe("#a9bac9");
  expect(errors).toEqual([]);
});
