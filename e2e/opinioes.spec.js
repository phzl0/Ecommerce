import { test, expect } from "@playwright/test";
import { testCpf } from "./titular.js";

// Etapa D3: Opiniões, Perguntas e Comunicações da conta.
test("account lists questions, lets the customer delete a pending one and choose optional emails", async ({ page }) => {
  const email = `opinioes-${Date.now()}@example.test`;
  const senha = "opinioes-test-password-1";
  await page.goto("/cadastro");
  await page.getByLabel("Nome completo", { exact: true }).fill("Olga Opinião");
  await page.getByLabel("CPF do titular", { exact: true }).fill(testCpf(200000778));
  await page.getByLabel(/Declaro que tenho 18 anos/).check();
  await page.getByLabel(/Li e aceito os/).check();
  await page.getByLabel("E-mail", { exact: true }).fill(email);
  await page.getByLabel("Senha", { exact: true }).fill(senha);
  await page.getByLabel("Confirme a senha", { exact: true }).fill(senha);
  await page.getByRole("button", { name: "Criar conta", exact: true }).click();
  await expect(page).toHaveURL(/\/conta$/, { timeout: 15_000 });

  // Opiniões: sem compras, nada para avaliar.
  await page.getByRole("link", { name: "Opiniões" }).first().click();
  await expect(page.getByRole("heading", { name: "Opiniões", level: 1 })).toBeVisible();
  await expect(page.getByText("Nada para avaliar agora.")).toBeVisible();
  await page.getByRole("tab", { name: /Feitas/ }).click();
  await expect(page.getByText("Você ainda não avaliou nenhum produto.")).toBeVisible();

  // Pergunta feita no produto aparece em "Perguntas" e pode ser excluída enquanto não tem resposta.
  const catalogo = await (await page.request.get("/api/store/catalog")).json();
  const produto = catalogo.produtos[0];
  await page.goto(`/produto/${produto.id}`);
  const pergunta = `Funciona no PS5? ${Date.now()}`;
  await page.getByLabel("Pergunte à loja").fill(pergunta);
  await page.getByRole("button", { name: "Perguntar" }).click();
  await expect(page.getByText(pergunta)).toBeVisible();
  await page.goto("/conta/perguntas");
  const item = page.locator(".lc-opinioes-lista li").filter({ hasText: pergunta });
  await expect(item).toContainText("Aguardando resposta");
  await item.getByRole("button", { name: "Excluir" }).click();
  await page.getByRole("dialog").getByRole("button", { name: "Excluir" }).click();
  await expect(page.getByText(pergunta)).toHaveCount(0);

  // Comunicações: essenciais fixos; opcional desliga e continua desligado depois de recarregar.
  await page.goto("/conta/comunicacoes");
  await expect(page.getByText("Sempre ligado")).toHaveCount(3);
  const lembrete = page.getByRole("switch", { name: "Pedidos de avaliação" });
  await expect(lembrete).toBeChecked();
  await lembrete.click();
  await expect(lembrete).not.toBeChecked();
  await page.reload();
  await expect(page.getByRole("switch", { name: "Pedidos de avaliação" })).not.toBeChecked();

  // Reclamações (etapa D5): vazio, e "Tive um problema" pede a compra.
  await page.getByRole("link", { name: "Reclamações" }).first().click();
  await expect(page.getByRole("heading", { name: "Reclamações", level: 1 })).toBeVisible();
  await expect(page.getByText("Nenhuma reclamação em andamento.")).toBeVisible();
  await page.getByRole("button", { name: "Tive um problema com uma compra" }).click();
  await expect(page.getByText("Você ainda não tem compras pagas.")).toBeVisible();
});
