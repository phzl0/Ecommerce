import { test, expect } from "@playwright/test";

/** Etapa 8: visualizador com zoom e 3D no produto e nos prêmios da trilha (dados de demonstração: mochilas). */
test("product and pass prize open the viewer, rotate between angles, zoom and close", async ({ page }) => {
  const busca = await (await page.request.get("/api/store/catalog?busca=Commute")).json();
  const mochila = busca.produtos.find(p => /Commute/i.test(p.nome));
  expect(mochila, "produto de demonstração com o visualizador ligado").toBeTruthy();

  await page.goto(`/produto/${mochila.id}`);
  await page.getByRole("button", { name: "Ver em 3D" }).click();
  const janela = page.getByRole("dialog", { name: mochila.nome });
  await expect(janela).toBeVisible();
  const vista = janela.locator('.lc-vis-vistas button[aria-pressed="true"]');
  await expect(vista).toHaveText("Frente");

  // Teclado: seta para a direita mostra o lado esquerdo; arrastar para a esquerda volta à frente.
  const palco = janela.locator(".lc-vis-palco");
  await palco.focus();
  await page.keyboard.press("ArrowRight");
  await expect(vista).toHaveText("Lado esquerdo");
  const caixa = await palco.boundingBox();
  await page.mouse.move(caixa.x + caixa.width / 2, caixa.y + caixa.height / 2);
  await page.mouse.down();
  for (let i = 1; i <= 10; i++) await page.mouse.move(caixa.x + caixa.width / 2 - i * 15, caixa.y + caixa.height / 2);
  await page.mouse.up();
  await expect(vista).toHaveText("Frente");

  await janela.getByRole("button", { name: "De cima" }).click();
  await expect(vista).toHaveText("De cima");
  await janela.getByRole("button", { name: "Aumentar zoom" }).click();
  await expect(janela.locator(".lc-vis-zoom output")).toHaveText("150%");
  await janela.getByRole("button", { name: "Ajustar" }).click();
  await expect(janela.locator(".lc-vis-zoom output")).toHaveText("100%");
  await page.keyboard.press("Escape");
  await expect(page.locator(".lc-vis")).toHaveCount(0);

  // Foto comum: clicar abre o visualizador com zoom, sem os ângulos.
  await page.locator(".lc-pdp-photo").click();
  await expect(page.getByRole("dialog", { name: mochila.nome })).toContainText("Ver de perto");
  await page.getByRole("button", { name: "Fechar ×" }).click();
  await expect(page.locator(".lc-vis")).toHaveCount(0);

  // Prêmio físico da trilha usa as fotos do produto; prêmio digital mostra a arte.
  await page.goto("/passe");
  // A mochila é uma das opções do nível 30 (fixo à direita da trilha): o 3D fica na janela de escolha.
  await page.getByRole("button", { name: /nível 30 · Escolha seu prêmio LEVEL/ }).first().click();
  const escolha = page.getByRole("dialog", { name: "Escolha seu prêmio LEVEL" });
  await escolha.getByRole("button", { name: /^Ver em 3D: / }).first().focus();
  await page.keyboard.press("Enter");
  await expect(page.locator(".lc-vis .lc-vis-vistas")).toContainText("Lado direito");
  await page.keyboard.press("Escape");
  await expect(page.locator(".lc-vis")).toHaveCount(0);
  // Conforme o navegador, o mesmo Esc fecha também a janela de escolha; se ela ficou, outro Esc a fecha.
  await expect(async () => {
    if (await escolha.count()) await page.keyboard.press("Escape");
    await expect(escolha).toHaveCount(0, { timeout: 1000 });
  }).toPass();
  // Pelo teclado: na trilha rolada, o aviso "Trilha Premium bloqueada" pode ficar por cima do botão.
  await page.getByRole("button", { name: /^Ver de perto: / }).first().focus();
  await page.keyboard.press("Enter");
  await expect(page.locator(".lc-vis")).toContainText("Ver de perto");
  await expect(page.locator(".lc-vis .lc-vis-vistas")).toHaveCount(0);
  // O Esc pode chegar antes de a janela aberta pelo teclado escutar o teclado: tenta de novo.
  await expect(async () => {
    await page.keyboard.press("Escape");
    await expect(page.locator(".lc-vis")).toHaveCount(0, { timeout: 1000 });
  }).toPass();
});
