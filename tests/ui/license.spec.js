const { test, expect } = require("@playwright/test");
const AxeBuilder = require("@axe-core/playwright").default;
const { dependencies } = require("../../package.json");

test("licence pages show installed browser versions and serve every bundled original notice", async ({
  page,
  request,
}) => {
  for (const language of ["de", "en"]) {
    await page.goto(`/license?lang=${language}`);
    await expect(page.getByRole("heading", { level: 1 })).toHaveText(
      language === "de" ? "Lizenzbedingungen" : "License Terms",
    );
    const body = page.locator("main");
    for (const [name, version] of [
      ["Bootstrap", dependencies.bootstrap],
      ["Font Awesome Free", dependencies["@fortawesome/fontawesome-free"]],
      ["Chart.js", dependencies["chart.js"]],
      ["Luxon", dependencies.luxon],
      ["chartjs-adapter-luxon", dependencies["chartjs-adapter-luxon"]],
    ])
      await expect(body).toContainText(`${name} ${version}`);
    await expect(body).toContainText("Roboto 3.009");
    await expect(
      body.locator("li").filter({ hasText: "Roboto" }),
    ).toContainText("SIL OFL 1.1");
    await expect(body).not.toContainText("??");
    const notices = page.locator('a[href*="/vendor-licenses/"]');
    await expect(notices).toHaveCount(7);
    for (const url of await notices.evaluateAll((links) =>
      links.map((link) => link.href),
    )) {
      const response = await request.get(url);
      expect(response.ok(), url).toBe(true);
      expect((await response.text()).length).toBeGreaterThan(500);
    }
    await page
      .getByRole("link", {
        name: language === "de" ? "English" : "Deutsch",
        exact: true,
      })
      .click();
    await expect(page.locator("html")).toHaveAttribute(
      "lang",
      language === "de" ? "en" : "de",
    );
  }
});

test("licence information fits phones and tablets in both languages and all themes", async ({
  page,
}) => {
  test.setTimeout(120000);
  for (const language of ["de", "en"]) {
    await page.goto(`/license?lang=${language}`);
    for (const theme of ["default", "dark", "energy", "solar", "ember"]) {
      await page.evaluate((value) => {
        document.documentElement.dataset.theme = value;
      }, theme);
      for (const width of [320, 390, 768, 834, 1024, 1440]) {
        await page.setViewportSize({ width, height: 1000 });
        await expect
          .poll(() => page.evaluate(() => document.documentElement.scrollWidth))
          .toBeLessThanOrEqual(width);
      }
      const result = await new AxeBuilder({ page })
        .withTags(["wcag2a", "wcag2aa", "wcag21aa", "wcag22aa"])
        .analyze();
      expect(result.violations).toEqual([]);
    }
  }
});
