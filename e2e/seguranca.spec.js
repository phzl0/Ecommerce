import { test, expect } from "@playwright/test";

// Etapa D1: Meu perfil → Segurança lista os aparelhos conectados e encerra a sessão de outro aparelho.
async function entrar(page) {
  await page.goto("/login");
  await page.getByLabel("E-mail", { exact: true }).fill("admin@level.local");
  await page.getByLabel("Senha", { exact: true }).fill("AdminLocal123!");
  await page.getByRole("button", { name: "Entrar", exact: true }).click();
  await expect(page).not.toHaveURL(/\/login/);
}

test("security tab lists connected devices and ends another session", async ({ browser }) => {
  const outro = await browser.newContext();
  const outraPagina = await outro.newPage();
  await entrar(outraPagina);
  const meu = await browser.newContext();
  const page = await meu.newPage();
  await entrar(page);

  await page.goto("/perfil?aba=seguranca");
  const aparelhos = page.getByRole("region", { name: "Aparelhos conectados" });
  await expect(aparelhos.getByText("Você está aqui")).toBeVisible();
  const encerrar = aparelhos.getByRole("button", { name: /^Encerrar sessão: / });
  await expect(encerrar.first()).toBeVisible();
  const antes = await encerrar.count();
  await encerrar.first().click();
  await page.getByRole("dialog").getByRole("button", { name: "Encerrar" }).click();
  await expect(encerrar).toHaveCount(antes - 1);
  await expect(page.getByRole("region", { name: "Atividade recente" }).getByText("Sessão encerrada em outro aparelho").first()).toBeVisible();

  // O outro aparelho perdeu a sessão: a conta pede login de novo.
  const resposta = await outraPagina.request.get("/api/auth/me");
  expect((await resposta.json()).authenticated).toBe(false);
  await outro.close();
  await meu.close();
});
