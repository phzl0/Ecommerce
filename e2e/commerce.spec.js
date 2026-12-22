import { test, expect } from "@playwright/test";
import { testCpf } from "./titular.js";
test("catalog, private pass, checkout without live charges and profile", async ({
  page,
}) => {
  const errors = [];
  page.on("pageerror", (e) => errors.push(e.message));
  await page.goto("/login");
  let csrf = (await page.context().cookies()).find(
    (c) => c.name === "XSRF-TOKEN",
  )?.value;
  expect(csrf).toBeTruthy();
  const email = "browser@example.test",
    password = "disposable-browser-password-1";
  const signup = await page.request.post("/auth/cadastro", {
    form: {
      nome: "Cliente navegador",
      email,
      senha: password,
      cpfTitular: testCpf(200000001),
      maioridade: "true",
      aceiteTermos: "true",
      _csrf: decodeURIComponent(csrf),
    },
    maxRedirects: 0,
  });
  expect(signup.status()).toBe(302);
  expect(signup.headers().location).toContain("sucesso=true");
  const login = await page.request.post("/auth/login", {
    form: { email, senha: password, _csrf: decodeURIComponent(csrf) },
    maxRedirects: 0,
  });
  expect(login.status()).toBe(302);
  await page.evaluate(() => {
    localStorage.setItem("level-commerce-checkout", "legacy-draft");
    localStorage.setItem("level-commerce-checkout-request", "legacy-request");
  });
  await page.goto("/passe");
  await expect(
    page.getByRole("heading", { name: "PassLevel", exact: true }),
  ).toBeVisible();
  await expect(
    page.locator(".lc-premium-overlay").getByRole("button", { name: "Liberar Premium" }),
  ).toBeVisible();
  await expect(page.getByRole("heading", { name: "Minha coleção" })).toHaveCount(0);
  await expect(page.getByRole("region", { name: "Níveis e recompensas do passe" })).toBeVisible();
  await expect(page.getByText("Trilha Premium bloqueada")).toBeVisible();
  await expect(page.locator(".lc-rail")).toHaveCSS("background-color", "rgb(20, 26, 20)");
  await expect(page.getByRole("button", { name: /^Bloqueado · nível 1 ·/ }).first()).toBeDisabled();
  // Primeira entrada: convite do tutorial. Pular também dá o bônus, e ele não volta.
  const tutorial = page.getByRole("dialog", { name: "Primeira vez no Passe?" });
  await expect(tutorial).toContainText("+5.000 XP");
  await tutorial.getByRole("button", { name: "Pular", exact: true }).click();
  await expect(tutorial).toHaveCount(0);
  await expect(page.locator(".lc-gain-toast").first()).toContainText("Bônus do tutorial");
  // Mapa do tesouro embaixo da trilha: os 30 níveis, os lendários nos níveis 1, 15 e 30 e a foto do jogador no nível atual.
  const mapa = page.getByRole("region", { name: "Mapa do tesouro" });
  await expect(mapa.locator(".lc-mapa-no")).toHaveCount(30);
  await expect(mapa.locator(".lc-mapa-tesouro")).toHaveCount(3);
  await expect(mapa.getByRole("link", { name: /^Nível 15: .*lendário/ })).toHaveAttribute("href", "#trilha-do-passe");
  await expect(mapa.locator(".lc-mapa-voce")).toHaveCount(1);
  expect(await mapa.evaluate(element => !element.closest("header")
    && Boolean(document.getElementById("trilha-do-passe").compareDocumentPosition(element) & Node.DOCUMENT_POSITION_FOLLOWING))).toBeTruthy();
  // Banner na altura padrão com a arte animada (300 × 225, igual à de missões e eventos), sem card de compra.
  await expect(page.locator(".lc-level-pass-header .lc-pl-banner-card")).toHaveCount(0);
  const arte = await page.locator(".lc-level-pass-header .lc-banner-arte > svg").boundingBox();
  expect([Math.round(arte.width), Math.round(arte.height)]).toEqual([300, 225]);
  expect((await page.locator(".lc-level-pass-header").boundingBox()).height).toBeLessThan(360);
  // Título num cartaz; no começo da trilha, os cards do Premium e do gratuito (com o link para comparar);
  // o último nível fica fixo à direita, com os baús abertos.
  await expect(page.locator(".lc-cartaz").getByRole("heading", { name: "Trilha de recompensas" })).toBeVisible();
  await expect(page.locator(".lc-rail-entradas .lc-entrada.premium")).toContainText("Desbloqueie o Premium");
  // Comparar abre uma janela (a página /passe/premium saiu): cartas das trilhas, "O que muda" e as moedas de exemplo.
  await page.locator(".lc-rail-entradas .lc-entrada.gratis").getByRole("button", { name: "Ver diferenças →" }).click();
  const comparacao = page.getByRole("dialog", { name: "Gratuito ou Premium?" });
  await expect(comparacao.getByRole("heading", { name: "O que muda" })).toBeVisible();
  await expect(comparacao.getByText("Moeda D")).toBeVisible();
  await page.keyboard.press("Escape");
  await expect(comparacao).toHaveCount(0);
  // O olho do 3D só nos lendários da trilha.
  await expect(page.locator(".lc-rail-track .lc-ver-perto")).toHaveCount(await page.locator(".lc-rail-track .lc-rail-reward[data-destaque='lendario']").count());
  // Link antigo da página de comparação abre a trilha com a janela.
  await page.goto("/passe/premium");
  await expect(page.getByRole("dialog", { name: "Gratuito ou Premium?" })).toBeVisible();
  await expect(page).toHaveURL(/\/passe$/);
  await page.keyboard.press("Escape");
  await expect(page.getByRole("dialog", { name: "Gratuito ou Premium?" })).toHaveCount(0);
  const final = page.locator(".lc-rail-final");
  await expect(final.locator(".lc-bau-dourado")).toHaveCount(2);
  await expect(final.locator(".lc-bau-madeira-aberta")).toHaveCount(1);
  await expect(page.locator(".lc-rail-track .lc-rail-level")).toHaveCount(29);
  // "Requer X XP" só no próximo nível a liberar.
  await expect(page.locator(".lc-rail-requer")).toHaveCount(1);
  // Eventos têm página própria: o passe não lista eventos.
  await expect(page.locator("#eventos")).toHaveCount(0);
  const overlay = page.locator(".lc-rail > .lc-premium-overlay");
  await expect(overlay.getByRole("button", { name: "Liberar Premium" })).toBeVisible();
  expect(await overlay.evaluate(element => {
    const layer = element.getBoundingClientRect();
    const premium = element.parentElement.querySelector(".lc-rail-reward.premium").getBoundingClientRect();
    const free = element.parentElement.querySelector(".lc-rail-reward.free").getBoundingClientRect();
    return layer.top === premium.top && layer.bottom === premium.bottom && layer.bottom < free.top;
  })).toBeTruthy();
  await page.emulateMedia({ reducedMotion: "reduce" });
  // Com "reduzir movimento", o mapa fica parado.
  await expect(mapa.locator(".lc-mapa-voce-pino")).toHaveCSS("animation-name", "none");
  await mapa.locator(".lc-mapa-tesouro").first().click();
  await expect(page).toHaveURL(/#trilha-do-passe$/);
  await page.emulateMedia({ reducedMotion: "no-preference" });
  await expect(page.getByRole("navigation", { name: "Navegação da loja" })
    .getByRole("link", { name: "Missões", exact: true })).toBeVisible();
  await expect(page.getByText(/Recompensa final ·/)).toHaveCount(0);
  await expect(page.locator(".lc-rail-reward").first()).toHaveCSS("background-image", "none");
  await page.reload();
  await expect(page.locator(".lc-premium-overlay").getByRole("button", { name: "Liberar Premium" })).toBeVisible();
  await expect(page.locator(".lc-toast-region .lc-toast")).toHaveCount(0);
  await expect(page.locator(".lc-tutorial")).toHaveCount(0);
  const account = await (await page.request.get("/api/auth/me")).json();
  await page.evaluate(id => {
    localStorage.setItem(`level-commerce-pass-guide-${id}`, String(Date.now() - 301_000));
  }, account.id);
  await page.reload();
  await expect(page.getByText(/Faltam [\d.]+ XP para o nível \d+/).first()).toBeVisible();
  await page.screenshot({
    path: "test-results/pass-desktop.png",
    fullPage: true,
  });
  const navigation = page.getByRole("navigation", { name: "Navegação da loja" });
  await navigation.getByRole("link", { name: "Início", exact: true }).click();
  await expect(page).toHaveURL(/\/$/);
  const home = page.getByRole("main");
  // Na página inicial, só o resumo do passe (nível, XP, prontos e próximo prêmio), sem a trilha.
  const homePass = home.getByRole("region", { name: "PassLevel" });
  await expect(homePass.getByText(/^Nível \d+ de \d+/)).toBeVisible();
  await expect(homePass.getByRole("heading", { name: /Próximo prêmio|Trilha completa|Prontos para receber/ })).toBeVisible();
  await expect(homePass.getByRole("link", { name: /Ver passe completo/ })).toHaveAttribute("href", "/passe");
  await expect(home.locator(".lc-rail")).toHaveCount(0);
  // No lugar do card do lendário, o mini mapa do progresso (com a foto no nível atual); a moeda "R$ 1" virou frase.
  await expect(homePass.getByRole("img", { name: /^Mapa da temporada: você está no nível \d+ de \d+/ })).toBeVisible();
  await expect(homePass.locator(".lc-pl-mm-voce")).toHaveCount(1);
  await expect(homePass.getByText("Compras também sobem o passe")).toBeVisible();
  await expect(homePass.locator(".lc-pl-moeda")).toHaveCount(0);
  await expect(home.getByRole("heading", { name: "Destaques da loja" })).toBeVisible();
  const sections = await home.locator("section").evaluateAll(sections =>
    sections.map(section => section.getAttribute("aria-label") || section.querySelector("h2")?.textContent));
  expect(sections).toEqual([
    "Campanhas em destaque", "Atalhos da loja", "PassLevel", "Destaques da loja", "Compre por categoria",
    "Campanhas da LEVEL", "Novidades",
  ]);
  await expect(navigation.getByRole("link", { name: "Meus pedidos", exact: true })).toHaveCount(0);
  // "Eventos" em destaque no menu; com evento ao vivo (a demonstração tem os do mês), o nome avisa.
  const linkEventos = navigation.getByRole("link", { name: /^Eventos( \(evento ao vivo\))?$/ });
  await expect(linkEventos).toHaveAttribute("href", "/eventos");
  await expect(linkEventos).toHaveClass(/lc-nav-eventos/);
  await expect(home.locator(".lc-product-card").first().locator(".lc-product-copy p")).toBeVisible();
  await expect(home.locator(".lc-product-card").getByRole("button", { name: /Comprar|carrinho/ })).toHaveCount(0);
  // Parceria com marca inventada, marcada como fictícia; banners com arte própria da loja, nada de foto de fora.
  // Banners sem botão: o banner inteiro é o link.
  await expect(home.getByRole("link", { name: "CineVerso", exact: true })).toContainText("PARCERIA FICTÍCIA");
  await expect(home.locator(".lc-hero .lc-btn, .lc-parceria-banner .lc-btn")).toHaveCount(0);
  await expect(home.locator(".lc-hero-full[data-tema] > img[src^='/app/demo/banner-']")).toHaveCount(5);
  await expect(home.getByRole("region", { name: "Campanhas em destaque" })).toContainText("PROMOÇÃO · EXEMPLO");
  await expect(home.locator("img[src*='unsplash']")).toHaveCount(0);
  const footer = page.getByRole("contentinfo");
  await expect(footer).toContainText("Endereço e cadastro fictícios");
  await expect(footer.getByRole("link", { name: "Acompanhar pedido" })).toHaveAttribute("href", "/pedidos");
  await home.getByRole("button", { name: /^Mostrar destaque 5/ }).click();
  await home.getByRole("link", { name: /: Ver eventos$/ }).click();
  await expect(page).toHaveURL(/\/eventos$/);
  await expect(page.getByRole("region", { name: "Eventos da loja" })).toBeVisible();
  await navigation.getByRole("link", { name: "Início", exact: true }).click();
  await expect(home.getByRole("heading", { name: "Destaques da loja" })).toBeVisible();
  await page.screenshot({ path: "test-results/home-desktop.png" });

  await page.goto("/conta");
  await page.getByRole("link", { name: /Cupons, prêmios e itens que você ganhou/ }).click();
  await expect(page.getByRole("heading", { name: "Meu Baú" })).toBeVisible();
  await expect(page.getByText(/Seu Baú ainda está vazio/)).toBeVisible();
  await page.reload();
  await expect(page.getByRole("heading", { name: "Meu Baú" })).toBeVisible();

  const catalog = await (await page.request.get("/api/store/catalog")).json();
  expect(catalog.produtos.length).toBeGreaterThan(0);
  await page.setViewportSize({ width: 390, height: 844 });
  await page.goto("/catalogo");
  const filterToggle = page.getByRole("button", { name: /^Filtros/ });
  const filters = page.getByRole("group", { name: "Filtrar catálogo" });
  await expect(filters).toBeHidden();
  await filterToggle.click();
  const firstCategory = filters.locator(".lc-filter-group").filter({ hasText: "Categorias" }).getByRole("link").first();
  const expected = Number((await firstCategory.innerText()).match(/\((\d+)\)/)[1]);
  await firstCategory.click();
  await expect(page).toHaveURL(/categoriaId=\d+/);
  await expect(page.getByText(`${expected} ${expected === 1 ? "produto encontrado" : "produtos encontrados"}`, { exact: true })).toBeVisible();
  await expect(filters).toBeHidden();
  await filterToggle.click();
  await filters.getByLabel("Preço mínimo").fill("999999");
  await filters.getByRole("button", { name: "Aplicar preço" }).click();
  await expect(page.getByText(/Nenhum produto encontrado/)).toBeVisible();
  await page.getByRole("link", { name: "Limpar filtros" }).click();
  await expect(page.locator(".lc-product-visual").first()).toHaveCSS("height", "142px");

  const longName = "Produto com título longo " + "SuperModelo".repeat(14);
  await page.route("**/api/store/catalog?*", async route => {
    const data = await (await route.fetch()).json();
    data.produtos[0].nome = longName;
    await route.fulfill({ json: data });
  });
  await page.goto("/catalogo");
  const longTitle = page.getByRole("heading", { name: longName, exact: true });
  await expect(longTitle).toBeVisible();
  expect(await longTitle.evaluate(link => {
    const card = link.closest("article");
    return card.scrollWidth <= card.clientWidth
      && link.getBoundingClientRect().height <= parseFloat(getComputedStyle(link).lineHeight) * 2 + 1;
  })).toBeTruthy();
  await page.unroute("**/api/store/catalog?*");
  await page.setViewportSize({ width: 1440, height: 1000 });
  const product =
    catalog.produtos.find((p) => p.nome === "Garrafa Thermal Elite") ||
    catalog.produtos[0];
  await page.goto("/catalogo");
  const card = page.locator(".lc-product-card").filter({ hasText: product.nome });
  await expect(card.getByRole("button", { name: /Comprar|carrinho/ })).toHaveCount(0);
  await card.getByRole("link").click();
  await expect(page).toHaveURL(new RegExp(`/produto/${product.id}$`));
  await page.locator(".lc-detail-actions").getByRole("button", { name: "Comprar agora", exact: true }).click();
  await expect(page).toHaveURL(/\/checkout\?modo=imediato$/);
  const summary = page.getByRole("complementary", { name: "Resumo da compra" });
  await expect(summary).toContainText(product.nome);
  await expect(summary).toContainText("Quantidade 1");
  await expect(summary.locator("img")).toBeVisible();
  await expect(
    page.getByRole("heading", { name: "Endereço de entrega" }),
  ).toBeVisible();
  for (const [label, value] of [
    ["Nome completo", "Cliente navegador"],
    ["Telefone", "11999999999"],
    ["CEP", "01001000"],
    ["Rua ou avenida", "Rua teste"],
    ["Número", "10"],
    ["Bairro", "Centro"],
    ["Cidade", "São Paulo"],
    ["UF", "SP"],
  ]) {
    const input = page.getByLabel(label, { exact: true });
    await input.fill(value);
  }
  await page.screenshot({
    path: "test-results/checkout-desktop.png",
    fullPage: true,
  });
  const checkoutStorage = () =>
    page.evaluate(() => ({
      draft: localStorage.getItem("level-commerce-checkout"),
      request: localStorage.getItem("level-commerce-checkout-request"),
    }));
  await expect.poll(checkoutStorage).toEqual({ draft: null, request: null });

  const checkout = page.getByRole("button", {
    name: /Ir para pagamento|Criar pedido de demonstração/,
  });
  await page.getByRole("button", { name: "Continuar para o pagamento" }).click();
  const coupon = page.getByLabel("Cupom de desconto");
  const review = page.getByRole("button", { name: "Revisar compra" });
  await coupon.fill("INVALIDO");
  await expect(page.getByRole("alert")).toHaveText("Cupom não encontrado nesta conta.");
  await review.click();
  await checkout.click();
  await expect(page.getByRole("alert")).toHaveText("Cupom não encontrado nesta conta.");
  const stock = async () => {
    const response = await page.request.get("/api/store/products/" + product.id);
    return (await response.json()).estoque;
  };
  expect(await stock()).toBe(product.estoque);
  await page.getByRole("button", { name: "Alterar pagamento" }).click();
  await coupon.clear();
  // Espera a tela registrar o campo vazio (e o aviso do cupom sumir) antes de revisar; sem isso, um clique
  // rápido podia enviar a compra ainda com o cupom inválido.
  await expect(coupon).toHaveValue("");
  await expect(page.getByText("Cupom não encontrado nesta conta.")).toHaveCount(0);
  await review.click();

  // The server accepts the first request, but the browser loses the response.
  const endpoint = "**/api/checkout/orders";
  let originalAttempt;
  await page.route(endpoint, async (route) => {
    originalAttempt = route.request().postDataJSON().idempotencyKey;
    const response = await route.fetch();
    expect(response.ok()).toBeTruthy();
    await route.abort();
  }, { times: 1 });
  await checkout.click();
  await expect(page.getByRole("alert")).toHaveText("Não foi possível iniciar o pagamento agora.");
  expect(await checkoutStorage()).toEqual({ draft: null, request: null });

  const retry = page.waitForRequest(endpoint);
  await checkout.click();
  expect((await retry).postDataJSON().idempotencyKey).toBe(originalAttempt);
  await expect(page).toHaveURL(/\/pedidos\/\d+/);
  await expect(
    page.getByText(/Modo demonstração: nenhuma cobrança foi feita/),
  ).toBeVisible();
  await page
    .getByRole("button", { name: "Cancelar pedido", exact: true })
    .click();
  await expect(
    page.getByText("Pedido cancelado com sucesso.", { exact: true }),
  ).toBeVisible();
  expect(await stock()).toBe(product.estoque);
  await page.setViewportSize({ width: 390, height: 844 });
  await page.goto("/passe");
  await expect(
    page.getByRole("heading", { name: "PassLevel", exact: true }),
  ).toBeVisible();
  await expect(page.getByRole("region", { name: "Níveis e recompensas do passe" })).toBeVisible();
  await page.getByRole("button", { name: "Abrir menu da loja" }).click();
  await page.getByRole("button", { name: "Fechar menu" }).click();
  await page.screenshot({
    path: "test-results/pass-mobile.png",
    fullPage: true,
  });
  expect(
    await page.evaluate(
      () => document.documentElement.scrollWidth <= innerWidth,
    ),
  ).toBeTruthy();
  const passProducts = page.locator(".lc-pass-products");
  await expect(passProducts.getByRole("heading", { name: "Produtos da loja" })).toBeVisible();
  const shelfCard = passProducts.locator("article").first();
  await expect(shelfCard.getByRole("button", { name: /Comprar|carrinho/ })).toHaveCount(0);
  const itemName = await shelfCard.getByRole("heading").innerText();
  await shelfCard.getByRole("link").click();
  await expect(page.getByRole("heading", { name: itemName, level: 1 })).toBeVisible();
  await expect(page.locator(".lc-detail-actions").getByRole("button", { name: "Comprar agora" })).toBeVisible();
  expect(errors).toEqual([]);
});
