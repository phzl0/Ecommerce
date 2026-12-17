import { expect } from "@playwright/test";

const MAILPIT = process.env.TEST_MAILPIT_URL || "http://localhost:8025";

/**
 * Depois do login de alguém da equipe: confirma o código de acesso ao painel (verificação em duas
 * etapas). Lê o código na caixa do Mailpit ou, no ambiente local sem e-mail, na própria tela. Com
 * {@code destino}, abre essa página no fim.
 */
export async function verificarAdmin(page, destino = null) {
  await page.goto("/admin/verificacao");
  if (new URL(page.url()).pathname !== "/admin/verificacao") {
    if (destino) await page.goto(destino);
    return;
  }
  const local = page.getByText("Ambiente local sem e-mail").locator("strong");
  const codigo = (await local.count()) ? await local.innerText() : await codigoDoEmail(page);
  await page.getByLabel("Código de acesso").fill(codigo);
  await page.getByRole("button", { name: "Entrar no painel" }).click();
  await expect(page).not.toHaveURL(/\/admin\/verificacao/);
  if (destino) await page.goto(destino);
}

/** Os testes rodam um de cada vez: o código mais recente (últimos 10 minutos) é o desta sessão. */
async function codigoDoEmail(page) {
  const desde = Date.now() - 10 * 60_000;
  let codigo;
  await expect.poll(async () => {
    const resposta = await page.request.get(MAILPIT + "/api/v1/messages?limit=20");
    const { messages } = await resposta.json();
    const mensagem = messages.find((m) => m.Subject.startsWith("Código de acesso ao painel") && Date.parse(m.Created) >= desde);
    codigo = mensagem?.Subject.match(/(\d{6})$/)?.[1];
    return codigo;
  }, { timeout: 15_000 }).toBeTruthy();
  return codigo;
}
