import { expect, test } from "@playwright/test";
import { confirmarAparelho, verificarAdmin } from "./admin.js";
import { testCpf } from "./titular.js";

async function login(page, email, password, destination = "/conta") {
  await page.goto("/login?returnUrl=" + encodeURIComponent(destination));
  await page.getByLabel("E-mail", { exact: true }).fill(email);
  await page.getByLabel("Senha", { exact: true }).fill(password);
  await page.getByRole("button", { name: "Entrar", exact: true }).click();
  await page.waitForURL(url => url.pathname !== "/login");
  await confirmarAparelho(page); // outro navegador: confirma o código do e-mail (etapa D2)
  await expect(page).toHaveURL(new RegExp(destination + "$"));
}

test("registers, earns event XP from a local purchase and claims a badge", async ({ page, browser }) => {
  test.setTimeout(150_000);
  const email = "evento@example.test";
  const password = "a-memorable-test-password-1";
  await page.setViewportSize({ width: 390, height: 844 });
  await page.goto("/cadastro");
  await expect(page.getByRole("heading", { name: "Criar conta" })).toBeVisible();
  await expect(page.getByRole("search")).toHaveCount(0);
  await page.screenshot({ path: "test-results/registro-mobile.png", fullPage: true });
  await page.getByLabel("Nome completo", { exact: true }).fill("Cliente Evento");
  await page.getByLabel("CPF do titular", { exact: true }).fill(testCpf(200000003));
  await page.getByLabel(/Declaro que tenho 18 anos/).check();
  await page.getByLabel(/Li e aceito os/).check();
  await page.getByLabel("E-mail", { exact: true }).fill(email);
  await page.getByLabel("Senha", { exact: true }).fill(password);
  await page.getByLabel("Confirme a senha", { exact: true }).fill("outra-senha-de-teste");
  await page.getByRole("button", { name: "Criar conta", exact: true }).click();
  await expect(page.getByRole("alert")).toContainText("A confirmação deve ser igual");
  await page.getByLabel("Confirme a senha", { exact: true }).fill(password);
  await page.getByRole("button", { name: "Criar conta", exact: true }).click();
  // A conta nova já entra, sem digitar a senha de novo.
  await expect(page.getByRole("link", { name: /Enviar para Adicionar endereço/ })).toBeVisible({ timeout: 15_000 });

  const drawer = page.getByRole("dialog", { name: "Menu da loja" });
  await expect(page.locator(".lc-nav-bottom")).toBeHidden();
  await page.getByRole("button", { name: "Abrir menu da loja" }).click();
  await expect(drawer.getByRole("link", { name: "Passe mensal" })).toBeVisible();
  await expect(drawer.getByRole("link", { name: "Eventos", exact: true })).toBeVisible();
  await page.keyboard.press("Escape");
  await expect(drawer).toBeHidden();

  await page.getByRole("link", { name: /Enviar para Adicionar endereço/ }).click();
  for (const [label, value] of [
    ["CEP", "01001000"], ["Rua ou avenida", "Rua Teste"], ["Número", "10"],
    ["Bairro", "Centro"], ["Cidade", "São Paulo"], ["UF", "SP"],
  ]) {
    await page.getByLabel(label, { exact: true }).fill(value);
  }
  await page.getByRole("button", { name: "Salvar endereço" }).click();
  const deliveryLink = page.getByRole("navigation", { name: "Navegação da loja" })
    .getByRole("link", { name: /São Paulo · 01001-000/ });
  await expect(deliveryLink).toBeVisible();
  await page.reload();
  await expect(deliveryLink).toBeVisible();

  const admin = await browser.newPage();
  try {
    await login(admin, "admin@level.local", "AdminLocal123!", "/");
    await verificarAdmin(admin, "/admin");
    await expect(admin.getByRole("heading", { name: "Atenção agora" })).toBeVisible();
    await expect(admin.getByRole("link", { name: "Novo produto" })).toBeVisible();
    await admin.getByRole("link", { name: /Produtos sem estoque/ }).click();
    await expect(admin.getByRole("checkbox", { name: "Apenas sem estoque" })).toBeChecked();
    await admin.getByRole("link", { name: "Integrações", exact: true }).click();
    await expect(admin.getByText("Aguardando provedor")).toBeVisible();
    expect((await page.request.get("/admin/integracoes")).status()).toBe(403);
    await admin.getByRole("link", { name: "Eventos", exact: true }).click();
    await admin.getByRole("button", { name: "Prévia", exact: true }).click();
    await expect(admin.getByRole("heading", { name: "Prévia do evento" })).toBeVisible();
    // A demonstração já traz os eventos do mês; o publicado aqui ainda não existe.
    expect((await (await page.request.get("/api/events")).json()).some(item => item.titulo === "Semana XP em Dobro")).toBe(false);
    await admin.getByRole("button", { name: "Publicar evento" }).click();
    await expect(admin.getByRole("status")).toHaveText("Evento publicado.");

    await page.goto("/eventos");
    await expect(page).toHaveURL(/\/eventos$/);
    await expect(page.getByRole("heading", { level: 1, name: "Eventos LEVEL" })).toBeVisible();
    await expect(page.getByRole("region", { name: "Eventos da loja" })).toBeVisible();
    // Calendário do mês e o evento publicado nos cartões de "Acontecendo agora".
    await expect(page.getByRole("heading", { name: /^Eventos de / })).toBeVisible();
    const event = page.getByRole("region", { name: "Acontecendo agora" }).getByRole("article").filter({ hasText: "Semana XP em Dobro" });
    await expect(event).toContainText(/Termina em/);
    await expect(event.getByRole("link", { name: "Comprar e ganhar XP" })).toBeVisible();
    await expect(page.getByRole("heading", { name: "Selos de eventos" })).toHaveCount(0);
    // Cards largos com a regra de participação e, na demonstração, faixas de produtos com o multiplicador.
    await expect(event.getByText("Basta comprar 1 produto no período")).toBeVisible();
    await expect(event.getByText("Limite por cliente")).toHaveCount(0);
    const vitrine = page.getByRole("region", { name: /^Produtos em destaque: / }).first();
    await expect(vitrine.getByRole("article").first()).toBeVisible();
    await expect(vitrine.getByText(/^\dx XP$/).first()).toBeVisible();
    await expect(page.getByRole("heading", { name: "Perguntas rápidas" })).toBeVisible();
    // Só os eventos ao vivo têm cartão; ao lado do calendário, os 4 eventos do mês com a situação de cada um e a
    // janela de detalhes de cada tipo (edição, ganhos, edições passadas, como funciona e avaliações).
    await expect(page.getByRole("region", { name: "Em breve" })).toHaveCount(0);
    await expect(page.getByRole("region", { name: "Encerrados recentemente" })).toHaveCount(0);
    const doMes = page.getByRole("complementary", { name: "Os 4 eventos do mês" });
    await expect(doMes.getByRole("listitem")).toHaveCount(4);
    await doMes.getByRole("button", { name: "Ver detalhes: Corrida XP" }).click();
    const detalhes = page.getByRole("dialog", { name: "Corrida XP" });
    for (const titulo of ["Ganhos", "Edições passadas e prêmios", "Como funciona", "Avaliações"])
      await expect(detalhes.getByRole("heading", { name: titulo, exact: true })).toBeVisible();
    await page.keyboard.press("Escape");
    await expect(detalhes).toHaveCount(0);
    // Curtir e avaliar o evento (etapa 2): a curtida e a média aparecem na loja; o comentário só no admin.
    await event.getByRole("button", { name: /^Curtir Semana XP em Dobro/ }).click();
    await expect(event.getByRole("button", { name: "Descurtir Semana XP em Dobro (1 curtida)" })).toBeVisible();
    await event.getByRole("button", { name: "Avaliar evento" }).click();
    await event.getByRole("radio", { name: "4 estrelas" }).click();
    await event.getByLabel(/^Comentário/).fill("Gostei do evento de teste");
    await event.getByRole("button", { name: "Enviar avaliação" }).click();
    await expect(event.getByText(/^Obrigado! Sua opinião/)).toBeVisible();
    await expect(event.getByLabel("Nota 4,0 de 5, 1 avaliação")).toBeVisible();
    await expect(event.getByRole("button", { name: "Sua nota: 4" })).toBeVisible();
    // O comentário é público: aparece na lista do evento, marcado como seu, sem botão de responder nem de curtir o próprio.
    await event.getByRole("button", { name: "Comentários (1)" }).click();
    const comentarios = event.getByRole("region", { name: "Comentários sobre Semana XP em Dobro" });
    await expect(comentarios.getByRole("button", { name: "Mais relevantes" })).toHaveAttribute("aria-pressed", "true");
    await expect(comentarios.getByText("Gostei do evento de teste")).toBeVisible();
    await expect(comentarios.getByText(/\(você\)$/)).toBeVisible();
    await expect(comentarios.getByRole("button", { name: /Responder|Curtir o comentário/ })).toHaveCount(0);
    await admin.goto("/admin/eventos");
    await admin.getByRole("listitem").filter({ hasText: "Semana XP em Dobro" }).getByRole("link", { name: /^Opiniões · 1 curtida · 4,0 \(1\)$/ }).click();
    await expect(admin.getByRole("cell", { name: "Gostei do evento de teste" })).toBeVisible();
    // No passe, o evento aparece só como aviso: a faixa do topo com a contagem regressiva; fechada, fica fechada nesta sessão.
    await page.goto("/passe");
    await expect(page.locator("#eventos")).toHaveCount(0);
    // Com vários eventos ao vivo (a demonstração tem os do mês), a faixa mostra um deles.
    const faixa = page.getByRole("complementary", { name: "Evento da loja" });
    await expect(faixa).toBeVisible();
    await expect(faixa).toContainText(/Termina em \d/);
    await faixa.getByRole("button", { name: "Fechar aviso do evento" }).click();
    await expect(faixa).toHaveCount(0);
    await page.reload();
    await expect(page.getByRole("heading", { level: 1, name: "PassLevel" })).toBeVisible();
    await expect(faixa).toHaveCount(0);
    await page.goto("/eventos");
    await expect(page.getByRole("region", { name: "Eventos da loja" })).toBeVisible();

    const catalog = await (await page.request.get("/api/store/catalog")).json();
    const product = catalog.produtos.find((item) => item.sku === "THERMAL-ELITE");
    expect(product).toBeDefined();
    expect(product.imagemUrl).toBe("/app/demo/produto-garrafa.svg");
    const productPath = "/produto/" + product.id;
    const reviewEndpoint = "/api/pass/missions/review/" + product.id;
    await page.goto(productPath);
    await expect(deliveryLink).toBeVisible();
    expect(await (await page.request.get(reviewEndpoint)).json()).toEqual([]);
    await page.locator(".lc-detail-actions").getByRole("button", { name: "Adicionar ao carrinho", exact: true }).click();
    await expect(page.getByText("Adicionado ao carrinho", { exact: true })).toBeVisible();
    await page.getByRole("button", { name: "Comprar agora", exact: true }).first().click();
    await expect(page.getByLabel("CEP", { exact: true })).toHaveValue("01001-000");
    for (const [label, value] of [
      ["Telefone", "11999999999"],
    ]) {
      await page.getByLabel(label, { exact: true }).fill(value);
    }
    await page.getByRole("button", { name: "Continuar para o pagamento" }).click();
    await page.getByRole("button", { name: "Revisar compra" }).click();
    await page.getByRole("button", { name: "Criar pedido de demonstração" }).click();
    await expect(page).toHaveURL(/\/pedidos\/\d+/);
    const orderId = new URL(page.url()).pathname.split("/").pop();
    await page.getByRole("button", { name: "Abrir menu da loja" }).click();
    const accountMenu = page.getByRole("navigation", { name: "Menu lateral" });
    await expect(accountMenu.getByRole("link", { name: "Meu perfil" })).toBeVisible();
    await accountMenu.getByRole("link", { name: "Meus pedidos" }).click();
    const orderCard = page.locator(".lc-orders-page .lc-order-card").first();
    await expect(orderCard.getByRole("heading", { name: /^Pedido / })).toBeVisible();
    await expect(orderCard.locator(".lc-order-product img")).toBeVisible();
    await expect(orderCard.locator(".lc-order-product p")).toBeVisible();
    await expect(orderCard.getByRole("link", { name: "Ver produto" })).toHaveAttribute("href", productPath);
    await expect(orderCard.getByRole("link", { name: "Ver detalhes do pedido" })).toHaveAttribute("href", "/pedidos/" + orderId);
    await page.getByRole("link", { name: /Carrinho/ }).click();
    const cartItems = page.getByRole("region", { name: "Produtos do carrinho" });
    await expect(cartItems.getByText(product.nome, { exact: true })).toBeVisible();
    await expect(cartItems).toHaveCSS("grid-template-columns", /^\d+px$/);
    await expect(page.getByRole("region", { name: "Endereço de entrega" })).toContainText("Rua Teste");
    await cartItems.getByRole("button", { name: "Remover", exact: true }).click();
    await expect(cartItems).toHaveCount(0);
    await page.getByRole("button", { name: "Desfazer", exact: true }).click();
    await expect(cartItems.getByText(product.nome, { exact: true })).toBeVisible();
    await page.getByLabel("Cupom de desconto").fill("INVALIDO");
    await page.getByRole("button", { name: "Aplicar cupom" }).click();
    await expect(page.getByRole("alert")).toHaveText("Cupom não encontrado nesta conta.");
    await page.getByRole("button", { name: "Limpar cupom" }).click();
    expect((await page.request.get("/admin/eventos")).status()).toBe(403);
    await admin.goto("/admin");
    await admin.getByRole("link", { name: /Aguardando pagamento/ }).click();
    await expect(admin.getByRole("combobox", { name: "Status", exact: true })).toHaveValue("PENDENTE");
    await admin.getByLabel("Buscar pedidos").fill(orderId);
    await admin.getByRole("button", { name: "Filtrar", exact: true }).click();
    await expect(admin.getByRole("row").filter({ hasText: "Cliente Evento" })).toHaveCount(1);
    await admin.getByRole("link", { name: "Detalhes →" }).click();
    await admin.getByRole("button", { name: "Simular pagamento aprovado" }).click();
    await expect(admin.getByText("Pagamento simulado. Nenhuma cobrança foi realizada.")).toBeVisible();
    await page.goto("/pedidos/" + orderId);
    // Com 5.000 XP por real, uma compra anterior pode já ter completado o passe (o aviso de ganho só sai com
    // XP novo); a compra fica sempre no histórico de XP.
    await expect.poll(async () => (await (await page.request.get("/api/pass/history?dias=1")).json()).itens
      .some(item => /Compra aprovada do pedido/.test(item.descricao))).toBe(true);
    // O prêmio liberado pode ter vindo antes, pela missão "Complete seu perfil"
    // (titular + endereço salvo no checkout), então ele é conferido no cabeçalho e não num aviso específico.
    await expect(page.getByRole("link", { name: /prêmios? para pegar/ })).toBeVisible();
    const history = admin.getByRole("region", { name: "Histórico do pedido" });
    await expect(history.getByText("Pagamento confirmado", { exact: true })).toBeVisible();
    await admin.getByRole("button", { name: "Iniciar separação" }).click();
    const quantities = admin.locator('form[action$="/conferir"] input[type="number"]');
    for (const input of await quantities.all()) await input.fill(await input.getAttribute("max"));
    await admin.getByRole("button", { name: "Confirmar conferência" }).click();
    await admin.getByLabel("Transportadora", { exact: true }).fill("Transportadora demo");
    await admin.getByLabel("Código de rastreio", { exact: true }).fill("EVENTO-DEMO-123");
    await admin.getByRole("button", { name: "Registrar envio" }).click();
    await expect(history.getByText("Pedido enviado", { exact: true })).toBeVisible();
    await admin.goto("/admin/pedidos?pagamento=APROVADO&busca=" + orderId);
    await expect(admin.getByRole("combobox", { name: "Pagamento", exact: true })).toHaveValue("APROVADO");
    await expect(admin.getByRole("row").filter({ hasText: "Cliente Evento" })).toContainText("Enviado");

    await page.goto("/passe/missoes");
    await expect(page.getByRole("link", { name: /Avalie e ganhe 9.000 XP/ }))
      .toHaveAttribute("href", productPath + "?avaliar=1");
    await expect(page.getByText("XP extra · exemplo").first()).toBeVisible();

    const hour = 60 * 60 * 1000;
    const start = Date.now();
    const openProduct = async offset => {
      await page.clock.setFixedTime(start + offset);
      const response = page.waitForResponse(value => value.url().endsWith(reviewEndpoint));
      await page.goto(productPath);
      expect((await response).ok()).toBeTruthy();
      await expect(page.locator(".lc-review-form").getByText("Avalie e ganhe 9.000 XP")).toBeVisible();
    };
    const reminder = page.locator(".lc-toast-region").getByText("Missão de avaliação", { exact: true });
    await openProduct(0);
    await expect(reminder).toBeVisible();
    await openProduct(3 * hour - 1);
    await expect(reminder).toHaveCount(0);
    await openProduct(3 * hour);
    await expect(reminder).toBeVisible();
    await openProduct(9 * hour - 1);
    await expect(reminder).toHaveCount(0);
    await openProduct(9 * hour);
    await expect(reminder).toBeVisible();
    await openProduct(21 * hour - 1);
    await expect(reminder).toHaveCount(0);
    await openProduct(21 * hour);
    await expect(reminder).toBeVisible();
    await page.getByRole("link", { name: "Ir para avaliação →" }).click();
    await expect(page.locator(".lc-review-form")).toBeFocused();
    await page.getByRole("button", { name: "Enviar avaliação" }).click();
    // Com 5.000 XP por real a compra acima já completa o passe: a avaliação conta para a missão, mas não
    // há XP novo para mostrar no aviso. A missão é contada depois do commit.
    await expect.poll(async () => (await (await page.request.get(reviewEndpoint)).json()).length).toBe(0);

    await page.goto("/");
    // Na página inicial, o resumo do passe recebe o prêmio pronto (o primeiro é o do nível 1).
    const homePass = page.getByRole("region", { name: "PassLevel" });
    const prontos = homePass.getByRole("button", { name: /^Receber / });
    await expect(prontos.first()).toBeEnabled();
    // A lista mostra até 3; o total fica no título "Prontos para receber (N)".
    const titulo = homePass.getByText(/^Prontos para receber \(\d+\)$/);
    const antes = Number((await titulo.textContent()).match(/\d+/)[0]);
    await expect(homePass.locator(".lc-pl-prontos li").first()).toContainText("Nível 1");
    await prontos.first().click();
    await expect(titulo).toHaveText(antes > 1 ? `Prontos para receber (${antes - 1})` : /.*/);
    const gains = page.locator(".lc-gain-region");
    await expect(gains.getByText("Recompensa recebida", { exact: true })).toBeVisible();
    const rewards = await (await page.request.get("/api/pass/rewards")).json();
    const coupon = rewards.find(item => item.tipo === "Cupom");
    await page.goto("/sacola");
    const quantity = Math.ceil(Number(coupon.minimo) / Number(product.preco));
    for (let count = 1; count < quantity; count++) {
      await page.getByRole("button", { name: /^Aumentar quantidade/ }).click();
    }
    await page.getByLabel("Cupom de desconto").fill(coupon.codigo);
    await page.getByRole("button", { name: "Aplicar cupom" }).click();
    await expect(page.getByText(/Cupom aplicado: LC-/)).toBeVisible();
    const summary = page.getByRole("complementary", { name: "Resumo da compra" });
    await expect(summary).toContainText("Desconto");
    await summary.getByRole("button", { name: "Continuar para pagamento" }).click();
    await expect(page).toHaveURL(/\/checkout$/);
    await page.getByLabel("Telefone", { exact: true }).fill("11999999999");
    await page.getByRole("button", { name: "Continuar para o pagamento" }).click();
    await expect(page.getByLabel("Cupom de desconto")).toHaveValue(coupon.codigo);
    await expect(summary).toContainText("Desconto");

    await page.goto("/eventos");
    await event.getByRole("button", { name: "Resgatar selo" }).click();
    await expect(event.getByText("Selo na sua coleção")).toBeVisible();
    await page.getByLabel(/Notificações, \d+ não lidas/).click();
    await expect(page.getByText("Selo resgatado", { exact: true }).last()).toBeVisible();
    await page.getByRole("button", { name: "Marcar como lidas" }).click();
    await expect(page.getByLabel("Notificações", { exact: true })).toBeVisible();

    await page.goto("/perfil");
    await expect(page.getByRole("heading", { name: "Meu perfil" })).toBeVisible();
    await expect(page.getByLabel("Tipo de conta")).toHaveCount(0);
    await page.getByRole("link", { name: "Progresso e XP" }).click();
    await expect(page.getByRole("heading", { name: "Últimos ganhos de XP" })).toBeVisible();
    await expect(page.getByText("XP na temporada")).toBeVisible();
    // Progresso em dois cards; a coleção de selos de eventos saiu da aba e fica na página de eventos.
    await expect(page.getByRole("region", { name: "Seu progresso" })).toBeVisible();
    await expect(page.getByRole("region", { name: "Últimos ganhos de XP" })).toBeVisible();
    // A coleção de selos de eventos fica no perfil (saiu da página /eventos em 22/12/2026).
    await expect(page.getByRole("heading", { name: "Selos de eventos" })).toBeVisible();
    const selos = page.getByRole("region", { name: "Selos de eventos" });
    await expect(selos.getByText("Veterano da Semana LEVEL")).toBeVisible();
    await expect(selos.getByText(/^Conquistado em/)).toBeVisible();
    expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBeTruthy();

    await page.goto("/passe/missoes");
    await expect(page.getByRole("heading", { name: "Missões do passe" })).toBeVisible();
    for (const tab of ["Diárias", "Semanais", "Mensais"]) {
      await page.getByRole("tab", { name: tab }).click();
      // 5 por aba: as da etapa 3 (favoritar e sequências de dias) entraram nas diárias, semanais e mensais.
      await expect(page.getByRole("tabpanel").getByRole("article")).toHaveCount(5);
    }
    await page.getByRole("tab", { name: "Especiais" }).click();
    await expect(page.getByRole("tabpanel").getByText("Semana XP em Dobro")).toBeVisible();

    await page.goto("/passe");
    await expect(page.getByText(/R\$\s?79,00 nesta temporada/)).toBeVisible();
    await page.locator(".lc-premium-overlay").getByRole("button", { name: "Liberar Premium" }).click();
    await expect(page).toHaveURL(/\/pedidos\/\d+/);
    const premiumId = new URL(page.url()).pathname.split("/").pop();
    const subscription = await (await page.request.get("/api/account/orders/" + premiumId)).json();
    expect(Number(subscription.total)).toBe(79);
    await admin.goto("/admin/pedidos/" + premiumId);
    await admin.getByRole("button", { name: "Simular pagamento aprovado" }).click();
    await expect(admin.getByText("Pagamento simulado. Nenhuma cobrança foi realizada.")).toBeVisible();
    await page.goto("/passe");
    await expect(page.getByText("Premium ativo", { exact: true }).first()).toBeVisible();
    await expect(page.locator(".lc-premium-overlay")).toHaveCount(0);
    await expect(page.getByRole("button", { name: "Liberar Premium" })).toHaveCount(0);

    await admin.goto("/admin/produtos/" + product.id + "/editar");
    const preview = admin.getByRole("img", { name: "Imagem atual" });
    await expect(preview).toHaveCSS("height", "64px");
    const originalImage = await preview.getAttribute("src");
    await admin.getByLabel("Descrição curta", { exact: true }).fill("Descrição atualizada no painel.");
    await admin.getByRole("button", { name: "Salvar produto" }).click();
    await expect(admin.getByText("Produto salvo com sucesso!")).toBeVisible();
    expect((await (await page.request.get("/api/store/products/" + product.id)).json()).imagemUrl).toBe(originalImage);
    await admin.goto("/admin/produtos?busca=" + encodeURIComponent(product.nome));
    await admin.getByRole("button", { name: "Desativar", exact: true }).click();
    await admin.goto("/admin/produtos?visibilidade=inativos&busca=" + encodeURIComponent(product.nome));
    await expect(admin.getByRole("row").filter({ hasText: product.nome })).toContainText("Desativado");
    await admin.getByRole("button", { name: "Ativar", exact: true }).click();
    await expect(admin.getByText("Produto ativado.", { exact: true })).toBeVisible();
  } finally {
    await admin.close();
  }
});

test("recovers a password by local email and rejects a reused link", async ({ page }) => {
  const mailpit = process.env.TEST_MAILPIT_URL;
  test.skip(!mailpit, "This journey requires the Compose mail inbox.");
  const email = "recuperacao@example.test";
  const original = "original-test-password-1";
  const replacement = "replacement-test-password-1";
  await page.goto("/cadastro");
  await page.getByLabel("Nome completo", { exact: true }).fill("Cliente Recuperação");
  await page.getByLabel("CPF do titular", { exact: true }).fill(testCpf(200000004));
  await page.getByLabel(/Declaro que tenho 18 anos/).check();
  await page.getByLabel(/Li e aceito os/).check();
  await page.getByLabel("E-mail", { exact: true }).fill(email);
  await page.getByLabel("Senha", { exact: true }).fill(original);
  await page.getByLabel("Confirme a senha", { exact: true }).fill(original);
  await page.getByRole("button", { name: "Criar conta", exact: true }).click();
  await expect(page).toHaveURL(/\/conta$/, { timeout: 15_000 });
  await page.context().clearCookies(); // outro aparelho, sem sessão
  await page.goto("/login");
  await page.getByRole("link", { name: "Esqueci minha senha" }).click();
  await page.getByLabel("E-mail", { exact: true }).fill(email);
  await page.getByRole("button", { name: "Enviar link" }).click();
  await expect(page.getByText(/Se o e-mail estiver cadastrado/)).toBeVisible();

  let messageId;
  await expect.poll(async () => {
    const response = await page.request.get(mailpit + "/api/v1/messages");
    const { messages } = await response.json();
    messageId = messages.find((item) => item.Subject.startsWith("Redefina sua senha")
      && item.To.some((recipient) => recipient.Address === email))?.ID;
    return messageId;
  }).toBeTruthy();
  const response = await page.request.get(mailpit + "/api/v1/message/" + messageId);
  const { Text } = await response.json();
  const link = Text.match(/http[^\s]+\/redefinir-senha#token=[A-Za-z0-9_-]+/)?.[0];
  expect(link).toBeTruthy();
  const setPassword = async () => {
    await page.goto(link);
    await page.getByLabel("Nova senha", { exact: true }).fill(replacement);
    await page.getByLabel("Confirme a senha", { exact: true }).fill(replacement);
    await page.getByRole("button", { name: "Redefinir senha", exact: true }).click();
  };
  await setPassword();
  await expect(page.getByText("Senha atualizada. Entre com sua nova senha.")).toBeVisible();
  await setPassword();
  await expect(page.getByRole("alert")).toContainText("expirou ou já foi usado");
  await login(page, email, replacement);
});

test("terms and privacy pages are public and linked from signup", async ({ page }) => {
  await page.goto("/cadastro");
  const terms = page.getByRole("link", { name: "Termos de uso" }).first();
  await expect(terms).toHaveAttribute("href", "/termos");
  await page.goto("/termos");
  await expect(page.getByRole("heading", { name: "Termos de uso", level: 1 })).toBeVisible();
  await expect(page.getByText("18 anos ou mais").first()).toBeVisible();
  await page.goto("/privacidade");
  await expect(page.getByRole("heading", { name: "Política de privacidade", level: 1 })).toBeVisible();
});

test("requires the current password to change it and ends other sessions", async ({ page, browser }) => {
  const email = "troca-senha@example.test";
  const original = "original-profile-password-1";
  const replacement = "replacement-profile-password-1";
  await page.goto("/cadastro");
  await page.getByLabel("Nome completo", { exact: true }).fill("Cliente Troca Senha");
  await page.getByLabel("E-mail", { exact: true }).fill(email);
  await page.getByLabel("Senha", { exact: true }).fill(original);
  await page.getByLabel("Confirme a senha", { exact: true }).fill(original);
  await page.getByLabel("CPF do titular", { exact: true }).fill(testCpf(200000009));
  await page.getByLabel(/Declaro que tenho 18 anos/).check();
  await page.getByLabel(/Li e aceito os/).check();
  await page.getByRole("button", { name: "Criar conta", exact: true }).click();
  await expect(page).toHaveURL(/\/conta$/, { timeout: 15_000 });
  await page.goto("/perfil");

  const other = await browser.newContext();
  const otherPage = await other.newPage();
  await login(otherPage, email, original, "/perfil");

  await page.getByRole("link", { name: "Segurança", exact: true }).click();
  await expect(page.getByLabel("Senha atual", { exact: true })).toHaveCount(0);
  await page.getByLabel("Nova senha", { exact: true }).fill(replacement);
  await page.getByLabel("Senha atual", { exact: true }).fill("not-the-current-password");
  await page.getByRole("button", { name: "Salvar alterações" }).click();
  await expect(page.getByRole("alert")).toContainText("Senha atual incorreta.");

  await page.getByLabel("Senha atual", { exact: true }).fill(original);
  await page.getByRole("button", { name: "Salvar alterações" }).click();
  await expect(page.getByText("Senha alterada. Outras sessões foram encerradas.")).toBeVisible();

  const otherResponse = await otherPage.request.get("/api/auth/me");
  expect(JSON.stringify(await otherResponse.json().catch(() => ({})))).not.toContain(email);
  await other.close();

  const fresh = await browser.newContext();
  const freshPage = await fresh.newPage();
  await login(freshPage, email, replacement, "/perfil");
  await fresh.close();
});
