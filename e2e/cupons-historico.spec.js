import { test, expect } from "@playwright/test";
import { testCpf } from "./titular.js";

// PNG 1x1 válido, para a foto de perfil.
const PNG = Buffer.from("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNkYAAAAAYAAjCB0C8AAAAASUVORK5CYII=", "base64");

// Etapa D4: Cupons, Histórico de navegação e foto de perfil.
test("history, coupons and profile photo in the account", async ({ page }) => {
  const email = `historico-${Date.now()}@example.test`;
  const senha = "historico-test-password-1";
  await page.goto("/cadastro");
  await page.getByLabel("Nome completo", { exact: true }).fill("Hugo Histórico");
  await page.getByLabel("CPF do titular", { exact: true }).fill(testCpf(200000779));
  await page.getByLabel(/Declaro que tenho 18 anos/).check();
  await page.getByLabel(/Li e aceito os/).check();
  await page.getByLabel("E-mail", { exact: true }).fill(email);
  await page.getByLabel("Senha", { exact: true }).fill(senha);
  await page.getByLabel("Confirme a senha", { exact: true }).fill(senha);
  await page.getByRole("button", { name: "Criar conta", exact: true }).click();
  await expect(page).toHaveURL(/\/conta$/, { timeout: 15_000 });

  // Histórico: o produto aberto aparece, pode sair da lista, e pausado não guarda.
  const { produtos } = await (await page.request.get("/api/store/catalog")).json();
  await page.goto(`/produto/${produtos[0].id}`);
  await expect(page.getByRole("heading", { level: 1 })).toBeVisible();
  await page.goto("/conta/historico");
  const card = page.locator(".lc-historico-item").filter({ hasText: produtos[0].nome });
  await expect(card).toHaveCount(1);
  await card.getByRole("button", { name: /Tirar .* do histórico/ }).click();
  await expect(card).toHaveCount(0);
  await page.getByRole("switch", { name: "Guardar histórico" }).click();
  await page.goto(`/produto/${produtos[1].id}`);
  await expect(page.getByRole("heading", { level: 1 })).toBeVisible();
  await page.goto("/conta/historico");
  await expect(page.getByText("O histórico está pausado")).toBeVisible();

  // Cupons: a página abre com as abas, mesmo sem cupom pessoal.
  await page.goto("/conta/cupons");
  await expect(page.getByRole("heading", { name: "Cupons", level: 1 })).toBeVisible();
  await expect(page.getByRole("tab", { name: /Ativos/ })).toBeVisible();

  // Foto de perfil: enviada no Meu perfil, aparece no cabeçalho e pode ser removida.
  await page.goto("/perfil");
  await page.getByLabel("Escolher foto de perfil").setInputFiles({ name: "foto.png", mimeType: "image/png", buffer: PNG });
  await expect(page.locator(".lc-avatar-mini img")).toHaveCount(1);
  await expect(page.locator(".lc-foto-perfil-atual img")).toBeVisible();
  await page.locator(".lc-foto-perfil").getByRole("button", { name: "Remover" }).click();
  await page.getByRole("dialog").getByRole("button", { name: "Remover" }).click();
  await expect(page.locator(".lc-avatar-mini img")).toHaveCount(0);
});
