import { useEffect, useRef, useState } from "./vendor/react-bundle.js";
import { AppLink, currency, getJson, html, navigate, parseRoute, paymentStatusLabel, postJson, requireLogin, pontos } from "./common.js";
import { EmailNotice } from "./conta.js";
import { OrderOperation } from "./pedido-acompanhar.js";
import { PaymentOptions } from "./pagamento.js";

function paymentMethodLabel(method) {
  const labels = {
    PIX: "Pix",
    BOLETO: "Boleto",
    CARTAO_CREDITO: "Cartão de crédito",
    CARTAO_DEBITO: "Cartão de débito",
  };
  return labels[method] || "Não definido";
}

function OrderProduct({ item }) {
  return html`<li className="lc-order-product">
    <img src=${item.imagemUrl || "/images/sem-foto.png"} alt="" loading="lazy" onError=${event => {
      if (!event.currentTarget.src.endsWith("/images/sem-foto.png")) event.currentTarget.src = "/images/sem-foto.png";
    }} />
    <div>
      <strong>${item.nome}</strong>
      ${item.descricaoCurta ? html`<p>${item.descricaoCurta}</p>` : null}
      <small>Quantidade ${item.quantidade} · ${currency(item.subtotal)}</small>
    </div>
    ${item.produtoDisponivel ? html`<${AppLink} href=${`/produto/${item.produtoId}`} className="lc-order-product-link">Ver produto<//>` : null}
  </li>`;
}

export function OrdersPage({ auth, addToCart, notify }) {
  const [orders, setOrders] = useState(null);
  const [error, setError] = useState(false);
  const [search, setSearch] = useState("");
  const [days, setDays] = useState("");

  useEffect(() => {
    let active = true;
    getJson("/api/account/orders").then(data => { if (active) setOrders(data); })
      .catch(failure => {
        if (!active) return;
        if (failure.code === "AUTH_REQUIRED") requireLogin("/pedidos");
        else setError(true);
      });
    return () => { active = false; };
  }, []);

  const term = search.trim().toLowerCase();
  const visible = (orders || []).filter(order => {
    const [day, month, year] = order.dataPedido.slice(0, 10).split("/").map(Number);
    return (!days || Date.now() - new Date(year, month - 1, day) <= Number(days) * 86_400_000)
      && (!term || [order.numero, ...order.itens.map(item => item.nome)].some(text => String(text).toLowerCase().includes(term)));
  });

  return html`<main className="lc-page lc-orders-page">
    <header className="lc-account-head"><h1>Meus pedidos</h1></header>
    <${EmailNotice} auth=${auth} />
    ${orders?.length ? html`<div className="lc-orders-filter">
      <input type="search" aria-label="Buscar nos pedidos" placeholder="Buscar por produto ou número" maxLength="100" value=${search} onChange=${event => setSearch(event.target.value)} />
      <select aria-label="Data da compra" value=${days} onChange=${event => setDays(event.target.value)}>
        <option value="">Todas as datas</option><option value="30">Últimos 30 dias</option><option value="180">Últimos 6 meses</option><option value="365">Último ano</option></select>
      <span role="status">${visible.length} ${visible.length === 1 ? "compra" : "compras"}</span></div>` : null}
    ${error ? html`<p role="alert">Não foi possível carregar os pedidos.</p>`
      : !orders ? html`<p role="status">Carregando pedidos…</p>`
      : !orders.length ? html`<div className="lc-empty-state"><p>Você ainda não tem pedidos.</p><${AppLink} href="/catalogo" className="lc-btn lc-btn-primary">Ver produtos<//></div>`
      : !visible.length ? html`<p className="lc-empty-state">Nenhum pedido encontrado com esses filtros.</p>`
      : html`<div className="lc-orders-list">
        ${visible.map(order => html`<article key=${order.id} className="lc-order-card">
          <header><span>${order.dataPedido.slice(0, 10)}</span><h2>Pedido ${order.numero}</h2></header>
          <div className="lc-order-body">
            <div className="lc-order-main">
              <p className="lc-order-state" data-status=${order.status}>${order.situacao.titulo}</p>
              ${order.situacao.detalhe ? html`<p className="lc-order-detail-line">${order.situacao.detalhe}</p>` : null}
              <p className="lc-order-summary">${paymentStatusLabel(order.pagamentoStatus)} · ${order.totalItens} ${order.totalItens === 1 ? "item" : "itens"} · ${currency(order.total)}</p>
              ${order.itens?.length ? html`<ul className="lc-order-products">
                ${order.itens.slice(0, 3).map((item, index) => html`<${OrderProduct} key=${index} item=${item} />`)}
              </ul>` : null}
              ${order.itens?.length > 3 ? html`<details className="lc-order-more">
                <summary>Ver todos os itens (${order.itens.length})</summary>
                <ul className="lc-order-products">${order.itens.slice(3).map((item, index) => html`<${OrderProduct} key=${index} item=${item} />`)}</ul>
              </details>` : null}
            </div>
            <div className="lc-order-actions">
              <${AppLink} href=${`/pedidos/${order.id}`} className="lc-btn lc-btn-primary">Ver detalhes do pedido<//>
              <${BuyAgain} order=${order} addToCart=${addToCart} notify=${notify} />
            </div>
          </div>
        </article>`)}
      </div>`}
  </main>`;
}

/** Repõe no carrinho o que ainda está à venda, com preço e estoque atuais. */
function BuyAgain({ order, addToCart, notify }) {
  const [busy, setBusy] = useState(false);
  if (!["ENVIADO", "ENTREGUE", "CONFIRMADO"].includes(order.status) || !(Number(order.total) > 0)) return null;
  async function run() {
    if (busy) return; setBusy(true);
    const found = await Promise.all(order.itens.map(item =>
      getJson(`/api/store/products/${item.produtoId}`).then(product => ({ product, quantity: item.quantidade })).catch(() => null)));
    const added = found.filter(Boolean).filter(({ product, quantity }) =>
      addToCart({ ...product, nome: product.nome + (product.opcao ? ` · ${product.opcao}` : "") }, Math.min(quantity, product.estoque)));
    setBusy(false);
    if (!added.length) return notify("Nenhum item disponível agora", "Os produtos deste pedido estão esgotados ou fora de venda.", true);
    if (added.length < order.itens.length) notify("Alguns itens não estão mais disponíveis", "Confira o carrinho antes de continuar.", true);
    navigate("/sacola");
  }
  return html`<button type="button" className="lc-btn lc-btn-ghost" disabled=${busy} onClick=${run}>${busy ? "Adicionando…" : "Comprar novamente"}</button>`;
}

/** Escolha de Pix ou cartão num pedido pendente; o total de cada forma vem do servidor. */
function PayOrder({ order, onError }) {
  const options = order.formasPagamento;
  const current = order.metodoPagamento === "CARTAO_CREDITO" ? "cartao" : "pix";
  const [choice, setChoice] = useState(options.find(option => option.forma === current && !option.indisponivel)?.forma
    || options.find(option => !option.indisponivel)?.forma);
  const [busy, setBusy] = useState(false);
  // O passe tem preço único: a forma é escolhida no Mercado Pago.
  const selected = options.length ? options.find(option => option.forma === choice) : order;
  async function pay() {
    if (busy) return;
    setBusy(true);
    onError("");
    try {
      const response = await postJson(`/api/account/orders/${order.id}/payment`, options.length ? { pagamento: choice } : {});
      window.location.href = response.redirectUrl;
    } catch (error) {
      if (error.code === "AUTH_REQUIRED") return requireLogin(`/pedidos/${order.id}`);
      onError(error.message || "Não foi possível abrir o pagamento. Tente de novo.");
      setBusy(false);
    }
  }
  return html`<h2>${options.length ? "Como você quer pagar?" : "Pagamento"}</h2>
    ${options.length ? html`<${PaymentOptions} options=${options} value=${choice} onChange=${setChoice} />` : null}
    <button type="button" className="lc-btn lc-btn-primary" onClick=${pay} disabled=${busy || !selected}>
      ${busy ? "Abrindo pagamento…" : `Pagar ${currency(selected?.total)}`}</button>`;
}

export function OrderDetailPage({ orderId, route, notify, addToCart }) {
  const [order, setOrder] = useState(null);
  const [failed, setFailed] = useState(false);
  const { params } = parseRoute(route);
  const [message, setMessage] = useState(
    params.get("paymentsDisabled") ? "Modo demonstração: nenhuma cobrança foi feita."
      : params.get("paymentError") ? "Não foi possível abrir o pagamento. Seu pedido está salvo: tente de novo abaixo." : "");
  const [canceling, setCanceling] = useState(false);

  const loadOrder = () => getJson(`/api/account/orders/${orderId}`)
    .then(data => { setOrder(data); setFailed(false); })
    .catch(error => {
      if (error.code === "AUTH_REQUIRED") requireLogin(`/pedidos/${orderId}`);
      else setFailed(true);
    });
  useEffect(() => { loadOrder(); }, [orderId]);

  async function cancelOrder() {
    setCanceling(true);
    setMessage("");
    try {
      setOrder(await postJson(`/api/account/orders/${orderId}/cancel`, {}));
      notify("Pedido cancelado com sucesso.");
    } catch (error) {
      if (error.code === "AUTH_REQUIRED") return requireLogin(`/pedidos/${orderId}`);
      setMessage("Não foi possível cancelar o pedido.");
    } finally {
      setCanceling(false);
    }
  }

  if (!order) return html`<main className="lc-page">${failed
    ? html`<p role="alert">Não foi possível carregar este pedido. <${AppLink} href="/pedidos">Ver meus pedidos<//></p>`
    : html`<p role="status">Carregando pedido…</p>`}</main>`;
  const pending = order.status === "PENDENTE";
  const physical = order.itens.some(item => item.tipo === "FISICO");

  return html`<main className="lc-page lc-order-page" data-status=${order.status}>
    <${AppLink} href="/pedidos" className="lc-order-back">← Meus pedidos<//>
    <section className="lc-order-detail-shell">
      <div className="lc-order-detail-main">
        <header className="lc-checkout-card lc-order-headline" data-status=${order.status}>
          <p>Pedido ${order.numero} · ${order.dataPedido.slice(0, 10)}</p>
          <h1>${order.situacao.titulo}</h1>
          ${order.situacao.detalhe ? html`<p>${order.situacao.detalhe}</p>` : null}
          ${order.entrega ? html`<p className="lc-delivery-estimate"><strong>${order.entrega.chegada}</strong>. ${order.entrega.condicao}</p>` : null}
        </header>
        <${OrderOperation} order=${order} notify=${notify} onChanged=${loadOrder} focusReview=${params.get("avaliar") === "1"}>
          <div className="lc-checkout-card">
            <h2>${order.itens.length === 1 ? "Produto" : "Produtos"}</h2>
            ${order.itens.some(item => item.tipo === "DIGITAL") ? html`<p><${AppLink} href="/conta/digitais">Acessar meus produtos digitais →<//></p>` : null}
            <div className="lc-order-items">
              ${order.itens.map((item, index) => html`<div key=${index} className="lc-order-item-row">
                <img src=${item.imagemUrl || "/images/sem-foto.png"} alt="" loading="lazy" decoding="async" />
                <div><strong>${item.nome}</strong><span>${item.quantidade} ${item.quantidade === 1 ? "unidade" : "unidades"}</span></div>
                <strong>${currency(item.subtotal)}</strong>
              </div>`)}
            </div>
          </div>
          ${physical && order.enderecoEntrega ? html`<div className="lc-checkout-card">
            <h2>Endereço de entrega</h2>
            <p>${order.enderecoEntrega}</p>
            <p className="lc-checkout-note">Recebe: ${order.nomeDestinatario}${order.telefoneContato ? ` · ${order.telefoneContato}` : ""}</p>
          </div>` : null}
        <//>
      </div>
      <aside className="lc-cart-summary" aria-label="Pagamento do pedido">
        ${pending ? html`<${PayOrder} key=${order.total} order=${order} onError=${setMessage} />` : html`<h2>Pagamento</h2>
          <p className="lc-order-payment"><strong>${paymentStatusLabel(order.pagamentoStatus)}</strong>
            ${order.metodoPagamento ? html`<span>${paymentMethodLabel(order.metodoPagamento)}${order.pagoEm ? ` · ${order.pagoEm}` : ""}</span>` : null}</p>`}
        ${message ? html`<p className="lc-checkout-note" role="status">${message}</p>` : null}
        <div className="lc-summary-line"><span>Produtos</span><strong>${currency(Number(order.subtotal) + Number(order.descontoPix) + Number(order.descontoCombo || 0))}</strong></div>
        ${order.descontoCombo > 0 ? html`<div className="lc-summary-line lc-summary-discount"><span>Desconto compre junto</span><strong>− ${currency(order.descontoCombo)}</strong></div>` : null}
        ${order.descontoPix > 0 ? html`<div className="lc-summary-line lc-summary-discount"><span>Desconto no Pix</span><strong>− ${currency(order.descontoPix)}</strong></div>` : null}
        ${physical ? html`<div className="lc-summary-line"><span>Frete</span><strong>${Number(order.frete) === 0 ? "Grátis" : currency(order.frete)}</strong></div>` : null}
        ${order.desconto > 0 ? html`<div className="lc-summary-line lc-summary-discount"><span>Cupom</span><strong>− ${currency(order.desconto)}</strong></div>` : null}
        <div className="lc-summary-line lc-summary-total"><span>Total</span><strong>${currency(order.total)}</strong></div>
        ${order.xpGanho ? html`<p className="lc-checkout-note">Esta compra rendeu <strong>+${pontos(order.xpGanho)} XP</strong> no passe.</p>` : null}
        ${pending ? html`<button type="button" className="lc-btn lc-btn-ghost" onClick=${cancelOrder} disabled=${canceling}>
          ${canceling ? "Cancelando…" : "Cancelar pedido"}</button>` : null}
        <${BuyAgain} order=${order} addToCart=${addToCart} notify=${notify} />
        ${order.pagoEm || ["APROVADO", "REEMBOLSADO"].includes(order.pagamentoStatus)
          ? html`<a className="lc-btn lc-btn-ghost" href=${`/pedidos/${order.id}/comprovante`}>Ver comprovante</a>` : null}
      </aside>
    </section>
  </main>`;
}

const POLL_MS = 3000;
const POLL_LIMIT = 40; // 2 minutos

/**
 * Volta do Mercado Pago. O que vale é o pedido no servidor: a tela consulta até a confirmação chegar,
 * e o "status" do endereço serve só para escolher o texto enquanto ela não chega.
 */
export function PaymentResultPage({ route }) {
  const { params } = parseRoute(route);
  const id = /^\d{1,18}$/.test(params.get("pedidoId") || "") ? params.get("pedidoId") : null;
  const refused = params.get("status") === "falha";
  const [order, setOrder] = useState(null);
  const [stopped, setStopped] = useState(false);
  const [missing, setMissing] = useState(false);
  const [round, setRound] = useState(0);
  const title = useRef(null);

  useEffect(() => {
    if (!id) return;
    let active = true, timer, count = 0;
    setStopped(false);
    const check = () => getJson(`/api/account/orders/${id}`).then(data => {
      if (!active) return;
      setOrder(data);
      if (data.status !== "PENDENTE" || data.pagamentoStatus === "RECUSADO") return;
      next();
    }).catch(error => {
      if (!active) return;
      if (error.code === "AUTH_REQUIRED") requireLogin();
      else if (error.status >= 400 && error.status < 500) setMissing(true);
      else next();
    });
    const next = () => { if (++count < POLL_LIMIT) timer = window.setTimeout(check, POLL_MS); else setStopped(true); };
    check();
    return () => { active = false; window.clearTimeout(timer); };
  }, [id, round]);

  const approved = order && ["CONFIRMADO", "ENVIADO", "ENTREGUE"].includes(order.status);
  const canceled = order?.status === "CANCELADO";
  const declined = !approved && !canceled && (order?.pagamentoStatus === "RECUSADO" || refused);
  const state = approved ? "ok" : canceled || declined ? "erro" : "espera";
  useEffect(() => { if (state === "ok") title.current?.focus(); }, [state]);
  const physical = order?.itens.some(item => item.tipo === "FISICO");
  const digital = order?.itens.some(item => item.tipo === "DIGITAL");

  return html`<main className="lc-page"><section className="lc-payment-result" data-state=${state}>
    <div className="lc-checkout-card">
      <span className="lc-result-mark" aria-hidden="true">${state === "ok" ? "✓" : state === "erro" ? "!" : "…"}</span>
      <div role="status">
        <h1 ref=${title} tabIndex="-1">${approved ? "Compra aprovada!" : canceled ? "Este pedido foi cancelado"
          : declined ? "O pagamento não foi aprovado" : "Estamos confirmando seu pagamento"}</h1>
        ${approved ? html`${physical ? html`<p className="lc-result-date"><strong>${order.situacao.titulo}</strong></p>` : null}
            ${digital ? html`<p>Seus produtos digitais já estão na sua conta.</p>` : null}
            <p>Enviamos a confirmação por e-mail.${physical ? " Você recebe outro quando o pacote sair." : ""}</p>`
          : canceled ? html`<p>Se algum valor foi cobrado, fale com o atendimento do pedido.</p>`
          : declined ? html`<p>Nada foi cobrado. Seu pedido continua reservado: tente de novo ou troque entre Pix e cartão.</p>`
          : !id || missing ? html`<p>Acompanhe a confirmação em Meus pedidos.</p>`
          : stopped ? html`<p>A confirmação está demorando mais que o normal. Não pague de novo: avisamos por e-mail assim que ela chegar.</p>`
          : html`<p>Costuma levar alguns segundos. No Pix, a confirmação vem logo depois que você paga. Pode fechar esta tela: avisamos por e-mail.</p>`}
      </div>
      ${order ? html`<div className="lc-result-summary">
        <div className="lc-summary-line"><span>Pedido</span><strong>${order.numero}</strong></div>
        <div className="lc-summary-line"><span>Total</span><strong>${currency(order.total)}</strong></div>
        ${approved && order.metodoPagamento ? html`<div className="lc-summary-line"><span>Pagamento</span><strong>${paymentMethodLabel(order.metodoPagamento)}</strong></div>` : null}
        ${approved && order.xpGanho ? html`<div className="lc-summary-line lc-summary-discount"><span>Você ganhou</span><strong>+${pontos(order.xpGanho)} XP</strong></div>` : null}
      </div>` : null}
      <div className="lc-inline-actions">
        ${!approved && !declined && stopped && id ? html`<button type="button" className="lc-btn lc-btn-primary" onClick=${() => setRound(value => value + 1)}>Verificar de novo</button>` : null}
        <${AppLink} href=${id && !missing ? `/pedidos/${id}` : "/pedidos"} className=${`lc-btn ${state === "espera" && stopped && id ? "lc-btn-ghost" : "lc-btn-primary"}`}>
          ${declined ? "Escolher forma de pagamento" : id && !missing ? "Acompanhar pedido" : "Ver meus pedidos"}<//>
        ${approved && digital ? html`<${AppLink} href="/conta/digitais" className="lc-btn lc-btn-ghost">Acessar produtos digitais<//>`
          : approved && order.xpGanho ? html`<${AppLink} href="/passe" className="lc-btn lc-btn-ghost">Ver meu passe<//>` : null}
        <${AppLink} href="/catalogo" className="lc-btn lc-btn-ghost">Continuar comprando<//>
      </div>
    </div>
  </section></main>`;
}
