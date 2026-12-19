import { test, expect } from "@playwright/test";
import { verificarAdmin } from "./admin.js";

test("announcement reaches the mailbox, opens in full and is withdrawn after the site dialog", async ({ page }) => {
  await page.goto("/login?returnUrl=%2Fadmin%2Fanuncios");
  await page.getByLabel("E-mail", { exact: true }).fill("admin@level.local");
  await page.getByLabel("Senha", { exact: true }).fill("AdminLocal123!");
  await page.getByRole("button", { name: "Entrar", exact: true }).click();
  await expect(page).not.toHaveURL(/\/login/);
  await verificarAdmin(page, "/admin/anuncios");
  await expect(page.getByRole("heading", { name: "Anúncios", exact: true })).toBeVisible();

  const title = `Novidade ${Date.now()}`;
  await page.getByLabel("Título").fill(title);
  await page.getByLabel("Página da loja (opcional)").fill("/ofertas");
  await page.getByLabel("Mensagem").fill(`Começo do texto. ${"Detalhe. ".repeat(40)}Fim do texto.`);
  await page.getByRole("button", { name: "Enviar anúncio" }).click();
  const dialog = page.getByRole("dialog", { name: "Enviar este anúncio para todos os clientes?" });
  await dialog.getByRole("button", { name: "Cancelar" }).click();
  await expect(page.getByText("Nenhum anúncio enviado ainda.").or(page.locator(".admin-service-entry").first())).toBeVisible();
  await expect(page.getByRole("heading", { name: title })).toHaveCount(0);
  await page.getByRole("button", { name: "Enviar anúncio" }).click();
  await dialog.getByRole("button", { name: "Confirmar" }).click();
  await expect(page.getByText(/Anúncio entregue no Correio de/)).toBeVisible();

  await page.goto("/");
  await page.getByLabel(/Notificações, \d+ não lida/).click();
  await page.locator(".lc-notification-menu").getByRole("link", { name: new RegExp(title) }).click();
  await expect(page).toHaveURL(/\/conta\/correio\?mensagem=\d+$/);
  const reader = page.getByRole("region", { name: "Mensagem aberta" });
  await expect(reader.getByRole("heading", { name: title })).toBeVisible();
  await expect(reader.getByText(/Fim do texto\./)).toBeVisible();
  await expect(reader.getByRole("link", { name: "Ver ofertas" })).toBeVisible();
  await page.getByRole("button", { name: "Pedidos", exact: true }).click();
  await expect(page.getByRole("region", { name: "Mensagens" }).getByText(title)).toHaveCount(0);

  await page.setViewportSize({ width: 320, height: 740 });
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBeTruthy();
  await page.getByRole("link", { name: "‹ Voltar ao correio" }).click();
  await expect(page.getByRole("region", { name: "Mensagens" })).toBeVisible();
  await page.setViewportSize({ width: 1280, height: 800 });

  await page.goto("/admin/anuncios");
  await page.getByRole("button", { name: "Modo claro" }).click();
  await expect(page.locator(".admin-sidebar")).toHaveCSS("background-color", "rgb(255, 255, 255)");
  await page.reload();
  await expect(page.locator(".admin-sidebar")).toHaveCSS("background-color", "rgb(255, 255, 255)");
  await page.getByRole("button", { name: "Modo escuro" }).click();
  await expect(page.locator(".admin-sidebar")).toHaveCSS("background-color", "rgb(20, 26, 20)");
  await page.locator(".admin-service-entry").filter({ hasText: title }).getByRole("button", { name: "Retirar" }).click();
  await page.getByRole("dialog").getByRole("button", { name: "Confirmar" }).click();
  await expect(page.getByText("Anúncio retirado do Correio dos clientes.")).toBeVisible();
});
