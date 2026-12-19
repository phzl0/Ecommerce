import { expect, test } from "@playwright/test";
import { testCpf } from "./titular.js";

// Etapa 8: nome de exibição com filtro, moldura, perfil público e a chave para escondê-lo.
test("customer sets a display name, sees the public profile with a frame and can hide it", async ({ page }) => {
  test.setTimeout(120_000);
  await page.goto("/login");
  const token = (await page.context().cookies()).find(c => c.name === "XSRF-TOKEN").value;
  const email = "jogador@example.test", password = "disposable-player-password-1";
  const signup = await page.request.post("/auth/cadastro", {
    form: { nome: "Cliente Jogador", email, senha: password, cpfTitular: testCpf(200000010), maioridade: "true",
      aceiteTermos: "true", _csrf: decodeURIComponent(token) },
    maxRedirects: 0,
  });
  expect(signup.status()).toBe(302);
  await page.getByLabel("E-mail", { exact: true }).fill(email);
  await page.getByLabel("Senha", { exact: true }).fill(password);
  await page.getByRole("button", { name: "Entrar", exact: true }).click();
  await expect(page).not.toHaveURL(/\/login/);

  await page.goto("/perfil?aba=jogador");
  await expect(page.getByRole("heading", { name: "Perfil de jogador", level: 1 })).toBeVisible();
  await expect(page.getByText("Cliente J.", { exact: true })).toBeVisible();
  const nome = page.getByLabel("Nome de exibição");
  await nome.fill("p0rr4 total");
  await page.getByRole("button", { name: "Salvar", exact: true }).click();
  await expect(page.getByRole("alert")).toContainText("não pode ser usado");
  await nome.fill("JogadorTeste");
  await expect(page.getByRole("group", { name: "Moldura" }).getByRole("radio", { name: /Coroa do Campeão/ })).toBeDisabled();
  await page.getByRole("button", { name: "Salvar", exact: true }).click();
  await expect(page.getByText("Perfil de jogador salvo")).toBeVisible();

  await page.getByRole("link", { name: "Ver meu perfil" }).click();
  await expect(page).toHaveURL(/\/jogador\/[a-z0-9]{10}$/);
  const url = page.url();
  await expect(page.getByRole("heading", { name: "JogadorTeste", level: 1 })).toBeVisible();
  await expect(page.getByRole("heading", { name: /Molduras/ })).toContainText("1 de 4");
  await expect(page.locator("main")).not.toContainText(email);
  await page.screenshot({ path: "test-results/perfil-jogador.png", fullPage: true });

  await page.goto("/perfil?aba=jogador");
  await page.getByLabel("Mostrar meu perfil de jogador para outras pessoas").uncheck();
  await page.getByRole("button", { name: "Salvar", exact: true }).click();
  await expect(page.getByText("Perfil de jogador salvo")).toBeVisible();
  await expect(page.getByRole("link", { name: "Ver meu perfil" })).toHaveCount(0);
  await page.goto(url);
  await expect(page.getByRole("heading", { name: "Perfil não encontrado" })).toBeVisible();
});
