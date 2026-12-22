import { test, expect } from "@playwright/test";

// Cabeçalho no padrão Mercado Livre (etapa C): selo PassLevel, menu do perfil com a faixa do passe e menu de favoritos.
test("header shows the PassLevel badge, the profile menu and the favorites menu", async ({ page }) => {
  await page.setViewportSize({ width: 1366, height: 800 });
  await page.goto("/");
  const tools = page.getByRole("navigation", { name: "Sua conta e compras" });
  await expect(tools.getByRole("link", { name: "PassLevel: suba de nível e ganhe prêmios" })).toHaveAttribute("href", "/passe");
  await expect(tools.getByRole("link", { name: "Crie a sua conta" })).toHaveAttribute("href", "/cadastro");
  await expect(tools.getByRole("link", { name: "Entre", exact: true })).toHaveAttribute("href", "/login");

  await page.goto("/login");
  await page.getByLabel("E-mail", { exact: true }).fill("admin@level.local");
  await page.getByLabel("Senha", { exact: true }).fill("AdminLocal123!");
  await page.getByRole("button", { name: "Entrar", exact: true }).click();
  await expect(page).not.toHaveURL(/\/login/);

  await page.goto("/catalogo");
  await page.locator(".lc-product-card a").first().click();
  await expect(page).toHaveURL(/\/produto\/\d+/);
  const nome = (await page.getByRole("heading", { level: 1 }).textContent()).trim();
  const favorito = page.getByRole("button", { name: /^(Adicionar aos|Remover dos) favoritos/ }).first();
  if ((await favorito.getAttribute("aria-pressed")) !== "true") await favorito.click();
  await expect(favorito).toHaveAttribute("aria-pressed", "true");

  await expect(tools.getByRole("link", { name: /^PassLevel: nível \d+ de \d+/ })).toBeVisible();
  await tools.getByRole("button", { name: "Minha conta" }).or(tools.locator(".lc-menu-perfil summary")).first().click();
  const conta = page.getByRole("navigation", { name: "Menu da conta" });
  await expect(conta.getByText("admin@level.local")).toBeVisible();
  await expect(conta.locator("a.lc-faixa-passlevel")).toHaveAttribute("href", "/passe");
  await expect(conta.getByRole("link", { name: "Administração" })).toBeVisible();
  const caixa = await conta.boundingBox();
  expect(Math.round(caixa.width)).toBe(304);
  await page.keyboard.press("Escape");
  await expect(conta).toBeHidden();

  await tools.locator(".lc-menu-favoritos summary").click();
  const lista = page.locator(".lc-favoritos-painel");
  await expect(lista.getByRole("link", { name: nome })).toBeVisible();
  await lista.getByRole("button", { name: `Excluir dos favoritos: ${nome}` }).click();
  await expect(lista.getByRole("link", { name: nome })).toHaveCount(0);
  await expect(favorito).toHaveAttribute("aria-pressed", "false");
});
