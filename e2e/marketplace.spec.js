import { expect, test } from "@playwright/test";

// Marketplace: loja parceira de exemplo (só com DEMO_DATA_ENABLED), "Vendido por" no produto e a página da loja.
test("shows the partner store, its reputation and the seller card on the product page", async ({ page, request }) => {
  const loja = await (await request.get("/api/store/sellers/arena-parceira-exemplo")).json();
  expect(loja.produtos.length).toBeGreaterThanOrEqual(5);
  expect(loja.vendedor.cnpj).toBeUndefined();

  await page.goto("/loja/arena-parceira-exemplo");
  await expect(page.getByRole("heading", { level: 1, name: /Arena Parceira/ })).toBeVisible();
  await expect(page.getByRole("img", { name: /Reputação:/ })).toBeVisible();
  await expect(page.locator(".lc-loja-grade .lc-product-card")).toHaveCount(loja.produtos.length);

  const full = loja.produtos.find(p => p.nome.includes("SUPERLIGHT 2")) || loja.produtos[0];
  await page.goto(`/produto/${full.id}`);
  const vendedor = page.getByRole("region", { name: "Informações do vendedor" });
  await expect(vendedor).toContainText("Arena Parceira");
  await expect(page.locator(".lc-pdp-seller")).toContainText("Vendido por");
  await vendedor.getByRole("link", { name: "Ir para a loja" }).click();
  await expect(page).toHaveURL(/\/loja\/arena-parceira-exemplo$/);
  await page.screenshot({ path: "test-results/marketplace-loja.png", fullPage: true });
});

test("an unknown store answers not found without breaking the page", async ({ page }) => {
  await page.goto("/loja/nao-existe-esta-loja");
  await expect(page.getByRole("heading", { name: "Loja não encontrada" })).toBeVisible();
});
