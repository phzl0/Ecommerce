import { test, expect } from "@playwright/test";
import { confirmarAparelho } from "./admin.js";
import { testCpf } from "./titular.js";

// Etapa D2: cliente que entra por um aparelho novo confirma com o código do e-mail; depois o aparelho fica reconhecido.
test("new device asks for the emailed code once and then remembers the device", async ({ browser, page }) => {
  const email = `aparelho-${Date.now()}@example.test`;
  const senha = "aparelho-test-password-1";
  await page.goto("/cadastro");
  await page.getByLabel("Nome completo", { exact: true }).fill("Ana Aparelho");
  await page.getByLabel("CPF do titular", { exact: true }).fill(testCpf(200000777));
  await page.getByLabel(/Declaro que tenho 18 anos/).check();
  await page.getByLabel(/Li e aceito os/).check();
  await page.getByLabel("E-mail", { exact: true }).fill(email);
  await page.getByLabel("Senha", { exact: true }).fill(senha);
  await page.getByLabel("Confirme a senha", { exact: true }).fill(senha);
  await page.getByRole("button", { name: "Criar conta", exact: true }).click();
  await expect(page).toHaveURL(/\/conta$/, { timeout: 15_000 }); // a conta nova entra sem código

  const novo = await browser.newContext();
  const outro = await novo.newPage();
  await entrar(outro, email, senha);
  await expect(outro).toHaveURL(/\/verificar-acesso$/);
  await expect(outro.getByRole("heading", { name: "Confirme que é você" })).toBeVisible();
  await outro.goto("/perfil");
  await expect(outro).toHaveURL(/\/verificar-acesso$/);
  await outro.getByLabel("Código de acesso").fill("000000");
  await outro.getByRole("button", { name: "Confirmar e entrar" }).click();
  await expect(outro.getByRole("alert")).toContainText(/Código incorreto|Restam/);
  await confirmarAparelho(outro);
  await expect(outro).not.toHaveURL(/verificar-acesso|login/);

  // Sai e entra de novo no mesmo navegador: o aparelho já é conhecido.
  await outro.goto("/perfil");
  await outro.locator(".lc-menu-perfil summary").click();
  await outro.getByRole("button", { name: "Sair" }).first().click();
  await expect(outro).toHaveURL(/\/login/);
  await entrar(outro, email, senha);
  await expect(outro).not.toHaveURL(/verificar-acesso|login/);
  await novo.close();
});

async function entrar(page, email, senha) {
  await page.goto("/login");
  await page.getByLabel("E-mail", { exact: true }).fill(email);
  await page.getByLabel("Senha", { exact: true }).fill(senha);
  await page.getByRole("button", { name: "Entrar", exact: true }).click();
  await page.waitForURL(url => url.pathname !== "/login");
}
