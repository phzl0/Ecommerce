import { expect, test } from "@playwright/test";
import { verificarAdmin } from "./admin.js";
import { testCpf } from "./titular.js";

// Etapa 7: o dono vê o jogo como o cliente, ajusta XP com motivo, edita o tutorial e abre o calendário.
test("owner sees the game as the customer, adjusts XP with a reason, edits the tutorial and opens the calendar", async ({ page, browser }) => {
  test.setTimeout(150_000);
  await page.goto("/login");
  const token = (await page.context().cookies()).find(c => c.name === "XSRF-TOKEN").value;
  const email = "ajuste@example.test", password = "disposable-adjust-password-1";
  const signup = await page.request.post("/auth/cadastro", {
    form: { nome: "Cliente Ajuste", email, senha: password, cpfTitular: testCpf(200000008), maioridade: "true",
      aceiteTermos: "true", _csrf: decodeURIComponent(token) },
    maxRedirects: 0,
  });
  expect(signup.status()).toBe(302);
  await page.getByLabel("E-mail", { exact: true }).fill(email);
  await page.getByLabel("Senha", { exact: true }).fill(password);
  await page.getByRole("button", { name: "Entrar", exact: true }).click();
  await expect(page).not.toHaveURL(/\/login/);
  const xpAntes = (await (await page.request.get("/api/pass/current")).json()).xpTotal;

  const admin = await browser.newPage();
  try {
    await admin.goto("/login");
    await admin.getByLabel("E-mail", { exact: true }).fill("admin@level.local");
    await admin.getByLabel("Senha", { exact: true }).fill("AdminLocal123!");
    await admin.getByRole("button", { name: "Entrar", exact: true }).click();
    await expect(admin).not.toHaveURL(/\/login/);
    await verificarAdmin(admin, "/admin/clientes?busca=" + encodeURIComponent(email));
    await admin.getByRole("link", { name: "Cliente Ajuste" }).first().click();
    await admin.getByRole("link", { name: "Ver como cliente" }).click();
    await expect(admin.getByRole("heading", { name: "Ver como cliente", level: 1 })).toBeVisible();
    await expect(admin.getByRole("heading", { name: "Passe da temporada" })).toBeVisible();

    const ajuste = admin.locator("#ajuste");
    await ajuste.getByLabel("O que ajustar").selectOption("XP");
    await ajuste.getByLabel("Quantidade").fill("4000");
    await ajuste.getByLabel("Motivo").fill("Compensação: check-in não contou");
    await ajuste.getByRole("button", { name: "Registrar ajuste" }).click();
    await expect(admin.getByRole("status")).toContainText("Ajuste registrado: +4.000 XP.");
    await expect(admin.getByRole("region", { name: "Ajustes da conta" })).toContainText("Compensação: check-in não contou");
    await expect(admin.getByRole("region", { name: "Ajustes da conta" })).toContainText("admin@level.local");

    // O cliente vê o XP novo e "Ajuste da loja", sem o motivo.
    const passe = await (await page.request.get("/api/pass/current")).json();
    expect(passe.xpTotal).toBe(xpAntes + 4000);
    expect(passe.historico.some(h => h.descricao === "Ajuste da loja" && h.xpGanho === 4000)).toBeTruthy();
    expect(JSON.stringify(passe)).not.toContain("check-in não contou");

    // Texto do tutorial editado no admin aparece para quem ainda não o viu.
    await admin.goto("/admin/tutorial");
    await expect(admin.getByRole("heading", { name: "Tutorial do passe", level: 1 })).toBeVisible();
    await expect(admin.getByRole("region", { name: "Onde quem pulou parou" })).toBeVisible();
    const primeiro = admin.locator("form.admin-tutorial-passo").first();
    const tituloOriginal = await primeiro.getByLabel("Título").inputValue();
    await primeiro.getByLabel("Título").fill("Bem-vindo ao Passe LEVEL");
    await primeiro.getByRole("button", { name: "Salvar passo 1" }).click();
    await expect(admin.getByRole("status")).toContainText("Passo salvo");
    await page.goto("/passe");
    await page.getByRole("dialog", { name: "Primeira vez no Passe?" }).getByRole("button", { name: "Começar tour" }).click();
    await expect(page.getByRole("heading", { name: "Bem-vindo ao Passe LEVEL" })).toBeVisible();
    await admin.goto("/admin/tutorial");
    await admin.locator("form.admin-tutorial-passo").first().getByLabel("Título").fill(tituloOriginal);
    await admin.locator("form.admin-tutorial-passo").first().getByRole("button", { name: "Salvar passo 1" }).click();
    await expect(admin.getByRole("status")).toContainText("Passo salvo");

    await admin.getByRole("link", { name: "Calendário" }).click();
    await expect(admin.getByRole("heading", { name: /^Calendário · / , level: 1 })).toBeVisible();
    await expect(admin.getByRole("region", { name: "Calendário do mês" })).toBeVisible();
    await admin.getByRole("link", { name: "Próximo mês ›" }).click();
    await expect(admin).toHaveURL(/mes=\d{4}-\d{2}/);
    await admin.setViewportSize({ width: 390, height: 844 });
    await admin.screenshot({ path: "test-results/admin-calendario-mobile.png", fullPage: true });
  } finally {
    await admin.close();
  }
});
