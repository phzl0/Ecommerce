import { test, expect } from "@playwright/test";
import { verificarAdmin } from "./admin.js";

test("imports products, sells them together with a discount, compares them and shows the team", async ({ page }) => {
  test.setTimeout(150_000);
  const id = Date.now().toString(36).toUpperCase();
  await page.goto("/login");
  await page.getByLabel("E-mail", { exact: true }).fill("admin@level.local");
  await page.getByLabel("Senha", { exact: true }).fill("AdminLocal123!");
  await page.getByRole("button", { name: "Entrar", exact: true }).click();
  await expect(page).not.toHaveURL(/\/login/);
  await verificarAdmin(page, "/admin/produtos/importar");

  const csv = "SKU;Nome;Preço;Custo;Estoque;Publicar;Peso kg;Comprimento cm;Largura cm;Altura cm\n"
    + `CJ-MOUSE-${id};Mouse conjunto ${id};200,00;100,00;5;Sim;0,2;15;10;5\n`
    + `CJ-PAD-${id};Mousepad conjunto ${id};100,00;40,00;5;Sim;0,3;40;30;1\n`
    + `CJ-RUIM-${id};;;;;;;;;\n`;
  await page.getByLabel(/Planilha/).setInputFiles({ name: "produtos.csv", mimeType: "text/csv", buffer: Buffer.from(csv) });
  await page.getByRole("button", { name: "Ver prévia" }).click();
  await expect(page.getByRole("heading", { name: "Prévia da importação" })).toBeVisible();
  await expect(page.getByText("Produto novo precisa de nome e preço.")).toBeVisible();
  await page.getByRole("button", { name: "Importar as linhas sem erro" }).click();
  await page.getByRole("dialog").getByRole("button", { name: /Confirmar|Gravar|Sim/ }).click();
  await expect(page.getByRole("heading", { name: "Importação concluída" })).toBeVisible();

  await page.goto(`/admin/produtos?busca=CJ-MOUSE-${id}`);
  await page.getByRole("row").filter({ hasText: `Mouse conjunto ${id}` }).getByRole("link", { name: "Editar" }).click();
  await page.getByLabel("SKU sugerido 1").fill(`CJ-PAD-${id}`);
  await page.getByLabel("Desconto nos sugeridos (%)").fill("10");
  await page.getByRole("button", { name: "Salvar compre junto" }).click();
  await expect(page.getByText("Compre junto salvo.")).toBeVisible();

  await page.goto(`/catalogo?busca=${encodeURIComponent(`Mouse conjunto ${id}`)}`);
  await page.locator(".lc-product-card-link").first().click();
  const combo = page.getByRole("region", { name: "Compre junto" });
  await expect(combo).toContainText("R$ 90,00");
  await expect(combo).toContainText("Você economiza R$ 10,00");
  await page.getByRole("button", { name: "Comparar", exact: true }).click();
  await combo.getByRole("button", { name: "Adicionar os 2 ao carrinho" }).click();
  await page.goto("/sacola");
  await expect(page.getByText("Desconto compre junto")).toBeVisible();

  await page.goto(`/catalogo?busca=${encodeURIComponent(`Mousepad conjunto ${id}`)}`);
  await page.locator(".lc-product-card-link").first().click();
  await page.getByRole("button", { name: "Comparar", exact: true }).click();
  await page.getByRole("complementary", { name: "Comparar produtos" }).getByRole("link", { name: "Comparar agora" }).click();
  await expect(page.getByRole("heading", { name: "Comparar produtos" })).toBeVisible();
  await expect(page.locator(".lc-compare-table thead th")).toHaveCount(2);
  await page.getByLabel("Mostrar só as diferenças").check();
  await expect(page.getByRole("rowheader", { name: "Preço" })).toBeVisible();
  await page.setViewportSize({ width: 390, height: 844 });
  await expect.poll(() => page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)).toBe(true);
  await page.screenshot({ path: "test-results/comparar-celular.png", fullPage: true });
  await page.getByRole("button", { name: /Tirar da comparação/ }).first().click();
  await page.getByRole("button", { name: /Tirar da comparação/ }).first().click();
  await expect(page.getByText("Nenhum produto para comparar.")).toBeVisible();

  await page.setViewportSize({ width: 1440, height: 1000 });
  await page.goto("/admin/equipe");
  await expect(page.getByRole("heading", { name: "Pessoas com acesso" })).toBeVisible();
  await expect(page.getByText("admin@level.local")).toBeVisible();
});
