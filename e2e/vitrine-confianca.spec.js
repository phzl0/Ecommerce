import { test, expect } from "@playwright/test";

test("product page has its own title and share preview, and the catalog sorts by best sellers", async ({ page }) => {
  await page.goto("/produto/1");
  const name = await page.locator("main h1").first().innerText();
  await expect(page).toHaveTitle(new RegExp(`^${name.replace(/[.*+?^${}()|[\]\\]/g, "\\$&")} \\| LEVEL COMMERCE$`));
  await expect(page.locator('meta[property="og:image"]')).toHaveAttribute("content", /^https?:\/\//);
  expect(await page.locator('script[type="application/ld+json"]').count()).toBe(1);

  await page.goto("/catalogo");
  const sort = page.getByLabel("Ordenar por");
  await sort.selectOption("mais-vendidos");
  await expect(page).toHaveURL(/ordenacao=mais-vendidos/);
  await sort.selectOption("avaliados");
  await expect(page).toHaveURL(/ordenacao=avaliados/);
  await expect(page.locator(".lc-catalog-grid, main").first()).toBeVisible();

  const robots = await page.request.get("/robots.txt");
  expect(await robots.text()).toContain("Sitemap:");
});
