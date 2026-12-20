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
  await expect(convite).toHaveCount(0);

  // Passo 1 no passe: balão com contorno no progresso; fora do destaque nada responde.
  const balao = page.locator(".lc-tour-balao");
  await expect(page.getByRole("dialog", { name: "Este é o seu passe" })).toContainText("Passo 1 de 6");
  await expect(page.getByRole("heading", { name: "Este é o seu passe" })).toBeFocused();
  await expect(page.locator(".lc-tour-buraco")).toBeVisible();
  await page.getByRole("navigation", { name: "Navegação da loja" }).getByRole("link", { name: "Catálogo" }).click();
  await expect(page).toHaveURL(/\/passe$/);
  await expect(balao).toHaveAttribute("data-chamada", "a");

  // Tocar no link destacado leva às missões e avança o tour.
  await page.locator(".lc-level-pass-progress").getByRole("link", { name: "Ver missões" }).click();
  await expect(page).toHaveURL(/\/passe\/missoes$/);
  await expect(page.getByRole("dialog", { name: "Comece por uma missão fácil" })).toContainText("Passo 2 de 6");
  // O passo fica salvo na aba: recarregar continua de onde parou.
  await page.reload();
  await expect(page.getByRole("dialog", { name: "Comece por uma missão fácil" })).toBeVisible();
  await page.getByRole("button", { name: "Voltar", exact: true }).click();
  await expect(page).toHaveURL(/\/passe$/);
  await expect(page.getByRole("dialog", { name: "Este é o seu passe" })).toBeVisible();
  await expect(page.getByRole("dialog", { name: "Primeira vez no Passe?" })).toHaveCount(0);
  await page.getByRole("button", { name: "Próximo", exact: true }).click();
  // Próximo passo em outra página: o balão aponta o link que leva até lá.
  await expect(page.getByRole("dialog", { name: "Próximo: Comece por uma missão fácil" })).toContainText("Toque no destaque");
  await expect(page.locator(".lc-tour-buraco")).toBeVisible();
  await page.locator(".lc-level-pass-progress").getByRole("link", { name: "Ver missões" }).click();
  await expect(page.getByRole("dialog", { name: "Comece por uma missão fácil" })).toBeVisible();
  await page.getByRole("button", { name: "Próximo", exact: true }).click();

  // XP: o destaque é a barra do cabeçalho, que leva de volta ao passe (trilha).
  await expect(page.getByRole("dialog", { name: "Seu XP fica sempre à vista" })).toBeVisible();
  await expect(page.locator(".lc-tour-buraco")).toBeVisible();
  await page.locator("a.lc-hud").click();
  await expect(page).toHaveURL(/\/passe$/);
  await expect(page.getByRole("dialog", { name: "Cada nível libera um prêmio" })).toBeVisible();
  await page.screenshot({ path: "test-results/tutorial-trilha.png" });
  await page.getByRole("button", { name: "Próximo", exact: true }).click();

  // Baú: sem link visível no passe, o balão oferece "Ir".
  await page.getByRole("dialog", { name: "Próximo: Tudo vai para o Baú" }).getByRole("button", { name: "Ir para o Baú" }).click();
  await expect(page).toHaveURL(/\/conta\/beneficios$/);
  await expect(page.getByRole("dialog", { name: "Tudo vai para o Baú" })).toBeVisible();
  await page.getByRole("button", { name: "Próximo", exact: true }).click();
  // VIP: o destaque é "Meu VIP" no menu da conta.
  await expect(page.getByRole("dialog", { name: "Próximo: Suba também no VIP" })).toBeVisible();
  await expect(page.locator(".lc-tour-buraco")).toBeVisible();
  await page.locator('.lc-account-side a[href="/conta/vip"]').click();
  await expect(page).toHaveURL(/\/conta\/vip$/);
  await expect(page.getByRole("dialog", { name: "Suba também no VIP" })).toContainText("Passo 6 de 6");
  await page.screenshot({ path: "test-results/tutorial-desktop.png" });
  await page.getByRole("button", { name: "Concluir e ganhar +50 XP" }).click();
  await expect(page.locator(".lc-tour")).toHaveCount(0);
  await expect(page.locator(".lc-gain-toast, .lc-levelup").first()).toContainText(/Bônus do tutorial|Subiu de nível/);
  await expect.poll(async () => (await (await page.request.get("/api/pass/current")).json()).xpTotal).toBe(xpAntes + 50);
  // Fora do tour, a página volta ao normal: os links respondem.
  await page.getByRole("navigation", { name: "Navegação da loja" }).getByRole("link", { name: "Passe mensal" }).click();
  await expect(page).toHaveURL(/\/passe$/);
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
