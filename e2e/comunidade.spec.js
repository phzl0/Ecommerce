import { expect, test } from "@playwright/test";
import { confirmarAparelho, verificarAdmin } from "./admin.js";
import { testCpf } from "./titular.js";

const local = data => new Date(data.getTime() - data.getTimezoneOffset() * 60_000).toISOString().slice(0, 16);

// Missão da Comunidade (22/12/2026): o admin publica, ajusta as regras e o prêmio das linhas de chegada; o cliente
// vê que basta comprar 1 produto e forma um grupo pela janela do pódio até a largada.
test("community mission: rules in the admin, group with invite code in the store", async ({ page, browser }) => {
  test.setTimeout(150_000);
  const titulo = `Missão Teste ${Date.now() % 100000}`;
  const admin = await browser.newPage();
  try {
    await admin.goto("/login?returnUrl=%2F");
    await admin.getByLabel("E-mail", { exact: true }).fill("admin@level.local");
    await admin.getByLabel("Senha", { exact: true }).fill("AdminLocal123!");
    await admin.getByRole("button", { name: "Entrar", exact: true }).click();
    await admin.waitForURL(url => url.pathname !== "/login");
    await confirmarAparelho(admin);
    await verificarAdmin(admin, "/admin/eventos");
    await admin.getByLabel("Título").fill(titulo);
    await admin.getByLabel("Tipo").selectOption("COMUNIDADE");
    await admin.getByLabel("Nome do selo").fill("Selo da comunidade");
    await admin.getByLabel("Descrição").fill("Exemplo: a loja inteira junta compras para bater a meta.");
    await admin.getByLabel("Início").fill(local(new Date(Date.now() + 2 * 86_400_000)));
    await admin.getByLabel("Fim").fill(local(new Date(Date.now() + 9 * 86_400_000)));
    await admin.getByRole("button", { name: "Prévia", exact: true }).click();
    await admin.getByRole("button", { name: "Publicar evento" }).click();
    await expect(admin.getByRole("status")).toHaveText("Evento publicado.");
    await admin.getByRole("listitem").filter({ hasText: titulo }).getByRole("link", { name: "Missão e grupos" }).click();
    await expect(admin.getByRole("heading", { name: titulo })).toBeVisible();
    await admin.getByLabel("Meta de compras da loja").fill("30");
    await admin.getByLabel("XP por marco (25/50/75/100%)").fill("5000");
    await admin.getByRole("button", { name: "Gravar regras" }).click();
    await expect(admin.getByRole("status")).toHaveText("Regras da missão gravadas.");
    await expect(admin.getByText("Nenhum grupo criado ainda.")).toBeVisible();
    await admin.getByLabel("Cupom da linha 50").fill("10");
    await admin.getByRole("row").filter({ hasText: "50% da meta" }).getByRole("button", { name: "Gravar" }).click();
    await expect(admin.getByRole("status")).toHaveText("Prêmio da linha gravado.");
    await expect(admin.getByLabel("Cupom da linha 50")).toHaveValue("10");

    // Visitante vê a meta, sem botões de participar.
    await page.goto("/eventos");
    const cartao = page.getByRole("article").filter({ hasText: titulo });
    const painel = cartao.getByRole("region", { name: `Missão da Comunidade: ${titulo}` });
    await expect(painel.getByText("de 30 compras da loja")).toBeVisible();
    await expect(painel.getByText("Para participar, basta comprar 1 produto")).toBeVisible();
    const linhas = painel.getByRole("list", { name: "Linhas de chegada" });
    await expect(linhas.getByRole("listitem")).toHaveCount(4);
    await expect(linhas.getByText("+5.000 XP + cupom de 10%", { exact: true })).toBeVisible();
    await expect(painel.getByRole("button", { name: "Criar grupo" })).toHaveCount(0);

    const email = `comunidade-${Date.now()}@example.test`;
    const senha = "comunidade-test-password-1";
    await page.goto("/cadastro");
    await page.getByLabel("Nome completo", { exact: true }).fill("Carla Comunidade");
    await page.getByLabel("CPF do titular", { exact: true }).fill(testCpf(200000780));
    await page.getByLabel(/Declaro que tenho 18 anos/).check();
    await page.getByLabel(/Li e aceito os/).check();
    await page.getByLabel("E-mail", { exact: true }).fill(email);
    await page.getByLabel("Senha", { exact: true }).fill(senha);
    await page.getByLabel("Confirme a senha", { exact: true }).fill(senha);
    await page.getByRole("button", { name: "Criar conta", exact: true }).click();
    await expect(page).toHaveURL(/\/conta$/, { timeout: 15_000 });

    await page.goto("/eventos");
    await expect(painel.getByText("+5.000 XP").first()).toBeVisible();
    await expect(painel.getByRole("button", { name: "Participar da missão" })).toHaveCount(0);
    await painel.getByRole("button", { name: "Criar grupo" }).click();
    const janela = page.getByRole("dialog", { name: "Criar grupo" });
    await janela.getByLabel("Nome do grupo").fill("Esquadrão Teste");
    await janela.getByRole("button", { name: "Criar grupo" }).click();
    const podio = page.getByRole("dialog", { name: "Esquadrão Teste" });
    await expect(podio.getByRole("list", { name: "Pódio do grupo" })).toBeVisible();
    await expect(podio.getByText("Carla C. (você)")).toBeVisible();
    await expect(podio.getByText("Vaga livre")).toHaveCount(5);
    await expect(podio.getByText(/Você ainda não comprou/)).toBeVisible();
    await expect(podio.getByRole("heading", { name: "Recompensas" })).toBeVisible();
    const codigo = (await podio.locator(".lc-comunidade-codigo code").textContent()).trim();
    expect(codigo).toMatch(/^[A-Z0-9]{6}$/);
    await page.screenshot({ path: "test-results/comunidade-podio.png" });
    await podio.getByRole("button", { name: "Fechar" }).click();
    await expect(painel.getByRole("button", { name: /Esquadrão Teste/ })).toBeVisible();

    await admin.reload();
    const linha = admin.getByRole("row").filter({ hasText: "Esquadrão Teste" });
    await expect(linha).toContainText(codigo);
    await expect(linha).toContainText("1 de 6");

    // Sair do grupo: o card volta às opções, e o grupo vazio some.
    await painel.getByRole("button", { name: /Esquadrão Teste/ }).click();
    await page.getByRole("dialog", { name: "Esquadrão Teste" }).getByRole("button", { name: "Sair do grupo" }).click();
    await expect(page.getByRole("dialog", { name: "Criar grupo" })).toBeVisible();
    await page.keyboard.press("Escape");
    await expect(painel.getByRole("button", { name: "Tenho um código" })).toBeVisible();
    await admin.reload();
    await expect(admin.getByText("Nenhum grupo criado ainda.")).toBeVisible();
  } finally {
    await admin.close();
  }
});
