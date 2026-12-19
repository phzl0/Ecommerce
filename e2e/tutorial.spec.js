import { expect, test } from "@playwright/test";
import { testCpf } from "./titular.js";

// Tutorial do passe (etapa 6): só na primeira entrada; concluir dá o bônus fixo e ele não volta.
test("pass tutorial walks through the steps, credits the bonus once and never returns", async ({ page }) => {
  test.setTimeout(120_000);
  await page.goto("/login");
  const token = (await page.context().cookies()).find(c => c.name === "XSRF-TOKEN").value;
  const email = "tutorial@example.test", password = "disposable-tutorial-password-1";
  const signup = await page.request.post("/auth/cadastro", {
    form: { nome: "Cliente Tutorial", email, senha: password, cpfTitular: testCpf(200000007), maioridade: "true",
      aceiteTermos: "true", _csrf: decodeURIComponent(token) },
    maxRedirects: 0,
  });
  expect(signup.status()).toBe(302);
  await page.getByLabel("E-mail", { exact: true }).fill(email);
  await page.getByLabel("Senha", { exact: true }).fill(password);
  await page.getByRole("button", { name: "Entrar", exact: true }).click();
  await expect(page).not.toHaveURL(/\/login/);

  await page.goto("/passe");
  const convite = page.getByRole("dialog", { name: "Primeira vez no Passe?" });
  await expect(convite).toContainText("+50 XP");
  await expect(convite).toContainText("Se pular, você ganha os +50 XP do mesmo jeito.");
  const xpAntes = (await (await page.request.get("/api/pass/current")).json()).xpTotal;
  await convite.getByRole("button", { name: "Começar tour" }).click();

  const tour = page.getByRole("dialog", { name: "Este é o seu passe" });
  await expect(tour).toContainText("Passo 1 de 6");
  await expect(tour.getByRole("heading", { name: "Este é o seu passe" })).toBeFocused();
  await expect(page.locator(".lc-level-pass-progress.lc-tutorial-alvo")).toHaveCount(1);
  await page.getByRole("button", { name: "Próximo", exact: true }).click();
  await expect(page.getByRole("dialog", { name: "Comece por uma missão fácil" })).toContainText("Passo 2 de 6");
  await expect(page.locator(".lc-level-pass-progress.lc-tutorial-alvo")).toHaveCount(0);
  await expect(page.locator('a[href="/passe/missoes"].lc-tutorial-alvo')).toHaveCount(1);
  await page.getByRole("button", { name: "Voltar", exact: true }).click();
  await expect(page.getByRole("dialog", { name: "Este é o seu passe" })).toBeVisible();
  for (const titulo of ["Comece por uma missão fácil", "Seu XP fica sempre à vista", "Cada nível libera um prêmio",
    "Tudo vai para o Baú", "Suba também no VIP"]) {
    await page.getByRole("button", { name: "Próximo", exact: true }).click();
    await expect(page.getByRole("heading", { name: titulo })).toBeVisible();
  }
  await expect(page.locator(".lc-tutorial-alvo")).toHaveCount(0);
  await page.screenshot({ path: "test-results/tutorial-desktop.png" });
  await page.getByRole("button", { name: "Concluir e ganhar +50 XP" }).click();
  await expect(page.locator(".lc-tutorial")).toHaveCount(0);
  await expect(page.locator(".lc-gain-toast, .lc-levelup").first()).toContainText(/Bônus do tutorial|Subiu de nível/);
  await expect.poll(async () => (await (await page.request.get("/api/pass/current")).json()).xpTotal).toBe(xpAntes + 50);
  await expect(page.locator(".lc-pass-xp-history")).toContainText("Bônus do tutorial do passe");

  // Concluído, não volta nem baixa o módulo do tutorial.
  const modulos = [];
  page.on("request", request => { if (request.url().includes("tutorial.js")) modulos.push(request.url()); });
  await page.setViewportSize({ width: 390, height: 844 });
  await page.reload();
  await expect(page.getByRole("heading", { name: "Passe LEVEL", exact: true })).toBeVisible();
  await expect(page.getByRole("region", { name: "Níveis e recompensas do passe" })).toBeVisible();
  await expect(page.locator(".lc-tutorial")).toHaveCount(0);
  expect(modulos).toEqual([]);
  // Uma segunda tentativa pela API não dá o bônus de novo.
  const csrf = decodeURIComponent((await page.context().cookies()).find(c => c.name === "XSRF-TOKEN").value);
  const repetida = await page.request.post("/api/pass/tutorial", { headers: { "X-XSRF-TOKEN": csrf }, data: { concluido: true, passo: 6 } });
  expect((await repetida.json()).creditado).toBe(false);
  expect((await (await page.request.get("/api/pass/current")).json()).xpTotal).toBe(xpAntes + 50);
});
