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

/**
 * Cliente que entrou por um aparelho novo (etapa D2): confirma o código enviado ao e-mail. Lê na tela (local sem
 * e-mail) ou no Mailpit. Sem a tela do código, não faz nada.
 */
export async function confirmarAparelho(page) {
  if (new URL(page.url()).pathname !== "/verificar-acesso") return;
  const local = page.getByText("Ambiente local sem e-mail").locator("strong");
  let codigo = (await local.count()) ? await local.innerText() : null;
  if (!codigo) {
    const desde = Date.now() - 10 * 60_000;
    await expect.poll(async () => {
      const { messages } = await (await page.request.get(MAILPIT + "/api/v1/messages?limit=20")).json();
      const m = messages.find((x) => x.Subject.startsWith("Código de acesso: ") && Date.parse(x.Created) >= desde);
      codigo = m?.Subject.match(/(\d{6})$/)?.[1];
      return codigo;
    }, { timeout: 15_000 }).toBeTruthy();
  }
  await page.getByLabel("Código de acesso").fill(codigo);
  await page.getByRole("button", { name: "Confirmar e entrar" }).click();
  await expect(page).not.toHaveURL(/\/verificar-acesso/);
}
