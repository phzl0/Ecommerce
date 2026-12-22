import React, { htm, useEffect } from "./vendor/react-bundle.js";

export const html = htm.bind(React.createElement);

export const BRAND = "LEVEL COMMERCE";

/** Título da aba: nome da página e da loja. */
export function usePageTitle(title) {
  useEffect(() => { if (title != null) document.title = title ? `${title} | ${BRAND}` : BRAND; }, [title]);
}

export function navigate(path) {
  const target = path;
  window.history.pushState({}, "", target);
  window.dispatchEvent(new PopStateEvent("popstate"));
  const section = document.getElementById(target.split("#")[1] || "");
  if (section) section.scrollIntoView();
  else window.scrollTo(0, 0);
}

export function parseRoute(route) {
  const [path, query = ""] = route.split("#", 1)[0].split("?");
  return { path, params: new URLSearchParams(query) };
}

export function readStorage(key, fallback, storage = localStorage) {
  try {
    return JSON.parse(storage.getItem(key) || JSON.stringify(fallback));
  } catch {
    return fallback;
  }
}

export function getCookie(name) {
  return document.cookie
    .split("; ")
    .find((row) => row.startsWith(`${name}=`))
    ?.split("=")[1];
}

export function getCsrfToken() {
  return decodeURIComponent(getCookie("XSRF-TOKEN") || "");
}

export async function requestJson(url, options = {}) {
  const response = await fetch(url, {
    credentials: "same-origin",
    ...options,
    headers: {
      ...(options.body instanceof FormData ? {} : { "Content-Type": "application/json" }),
      ...(options.headers || {}),
    },
  });

  if (response.status === 401) {
    const error = new Error("AUTH_REQUIRED");
    error.code = "AUTH_REQUIRED";
    throw error;
  }

  if (!response.ok) {
    const body = await response.text();
    let message = "Não foi possível concluir a solicitação.";
    let code = "REQUEST_FAILED";
    let campos;
    try {
      const parsed = JSON.parse(body);
      message = parsed.message || message;
      code = parsed.code || code;
      campos = parsed.campos;
    } catch {}
    const error = new Error(message || "Falha ao processar a solicitacao.");
    error.code = code;
    error.campos = campos;
    error.status = response.status;
    throw error;
  }

  if (response.status === 204 || response.headers.get("content-length") === "0")
    return null;
  const text = await response.text();
  return text ? JSON.parse(text) : null;
}

export function getJson(url) {
  return requestJson(url, { method: "GET" });
}

export function postJson(url, body) {
  return requestJson(url, {
    method: "POST",
    headers: { "X-XSRF-TOKEN": getCsrfToken() },
    body: JSON.stringify(body),
  });
}

export function postForm(url, form) {
  return requestJson(url, { method: "POST", headers: { "X-XSRF-TOKEN": getCsrfToken() }, body: form });
}

export function deleteJson(url) {
  return requestJson(url, { method: "DELETE", headers: { "X-XSRF-TOKEN": getCsrfToken() } });
}

export function putJson(url, body, options = {}) {
  return requestJson(url, {
    ...options,
    method: "PUT",
    headers: { "X-XSRF-TOKEN": getCsrfToken() },
    body: JSON.stringify(body),
  });
}

export function trackPassAction(acao, valor = 1, referencia = "") {
  return postJson("/api/pass/actions", {
    acao,
    valor,
    referencia,
  }).then(() => window.dispatchEvent(new Event("level-pass-action"))).catch(() => null);
}

const formatadores = new Map();
/**
 * Formatador do Intl criado no primeiro uso e reaproveitado: criar um é caro (principalmente datas,
 * que carregam fusos horários), e em celular fraco isso travava a abertura da loja.
 */
export function formatador(tipo, opcoes) {
  const chave = tipo + JSON.stringify(opcoes);
  if (!formatadores.has(chave))
    formatadores.set(chave, tipo === "data" ? new Intl.DateTimeFormat("pt-BR", opcoes) : new Intl.NumberFormat("pt-BR", opcoes));
  return formatadores.get(chave);
}

/**
 * Real em texto, igual ao Intl ("R$ 1.234,56", com espaço não separável), sem criar o formatador:
 * o de moeda levava ~220 ms para nascer num celular fraco, em toda página com preço.
 */
/** Inteiro com ponto nos milhares ("15.000"), escrito à mão como o currency(): XP e pontos VIP. */
export function pontos(valor) {
  const n = Math.round(Number(valor) || 0);
  const s = String(Math.abs(n)).replace(/\B(?=(\d{3})+(?!\d))/g, ".");
  return n < 0 ? `-${s}` : s;
}

export function currency(value) {
  const numero = Number(value || 0);
  const valor = Number.isFinite(numero) ? numero : 0;
  const abs = Math.abs(valor);
  // Arredonda pelo número escrito (1,005 → 1,01), como o Intl, e não pelo binário.
  const centavosTotais = Math.round(String(abs).includes("e") ? abs * 100 : Number(`${abs}e2`));
  const [inteiro, centavos] = (centavosTotais / 100).toFixed(2).split(".");
  return `${valor < 0 ? "-" : ""}R$\u00a0${inteiro.replace(/\B(?=(\d{3})+(?!\d))/g, ".")},${centavos}`;
}

export const dataBr = value => new Date(value + (String(value).length === 10 ? "T12:00:00" : "")).toLocaleDateString("pt-BR");

export function formatCep(cep) {
  return cep.replace(/^(\d{5})(\d{3})$/, "$1-$2");
}

export function buildLoginUrl(
  returnUrl = window.location.pathname + window.location.search,
) {
  return `/login?returnUrl=${encodeURIComponent(returnUrl)}`;
}

export function requireLogin(
  navigateTo = window.location.pathname + window.location.search,
) {
  navigate(buildLoginUrl(navigateTo));
}

export function moveCarousel(track, direction) {
  track?.scrollBy({
    left: direction * track.clientWidth * 0.8,
    behavior: matchMedia("(prefers-reduced-motion: reduce)").matches ? "instant" : "smooth",
  });
}

export const reviewReminderIntervals = [3, 6, 12].map(hours => hours * 60 * 60 * 1000);

export const reviewReminderMemory = new Map();

export function takeReviewReminder(accountId, missions, now = Date.now()) {
  let due = false;
  for (const mission of missions) {
    const key = `level-commerce-review-reminder-${accountId}-${mission.id}`;
    const previous = readStorage(key, reviewReminderMemory.get(key), localStorage);
    const current = previous?.period === mission.resetaEm && previous.nextAt > now;
    if (current) continue;

    const step = previous?.period === mission.resetaEm
      ? ((previous.step + 1) % reviewReminderIntervals.length) : 0;
    const state = { period: mission.resetaEm, step, nextAt: now + reviewReminderIntervals[step] };
    reviewReminderMemory.set(key, state);
    try { localStorage.setItem(key, JSON.stringify(state)); } catch {}
    due = true;
  }
  return due;
}

export function reviewMissionLabel(missions) {
  const xp = missions.filter(mission => mission.progressoAtual + 1 >= mission.metaValor)
    .reduce((total, mission) => total + mission.xpRecompensa, 0);
  return xp ? `Avalie e ganhe ${pontos(xp)} XP` : "Avalie e avance na missão";
}

export function AppLink({ href, className = "", current, children, ...rest }) {
  return html`
    <a
      ...${rest}
      href=${href}
      className=${className}
      aria-current=${current ? "page" : undefined}
      onClick=${(event) => {
        if (href.startsWith("/") && !event.metaKey && !event.ctrlKey
            && !event.shiftKey && !event.altKey && event.button === 0) {
          event.preventDefault();
          navigate(href);
        }
      }}
    >
      ${children}
    </a>
  `;
}

export function SectionHeader({
  title,
  description,
  actionHref = "/catalogo",
  actionLabel = "Ver mais",
}) {
  return html`
    <div className="lc-section-header">
      <div>
        <h2>${title}</h2>
        ${description ? html`<p>${description}</p>` : null}
      </div>
      <${AppLink} href=${actionHref}>${actionLabel}<//>
    </div>
  `;
}

/** Preço normal e, quando houver, o preço só para pagamento com Pix. */
export function Price({ product, className }) {
  const off = product.precoPix ? Math.floor((1 - product.precoPix / product.preco) * 100 + 1e-6) : 0;
  return html`<strong className=${className}>${product.temVariacoes ? html`<small>A partir de </small>` : null}${currency(product.preco)}</strong>
    ${product.precoPix ? html`<span className="lc-price-pix"><strong>${currency(product.precoPix)}</strong> no Pix${off > 0 ? ` (${off}% OFF)` : ""}</span>` : null}`;
}

/** Cinco estrelas; sem avaliações, todas vazias. */
export const starsOf = value => "★".repeat(Math.round(value || 0)) + "☆".repeat(5 - Math.round(value || 0));

export function ProductCard({ product, href = `/produto/${product.id}`, badge }) {
  return html`<article className="lc-product-card lc-shelf-card" data-soldout=${product.estoque <= 0}>
    <${AppLink} href=${href} className="lc-product-card-link">
      <div className="lc-product-visual">
        <img src=${product.imagemUrl || "/images/sem-foto.png"} alt="" loading="lazy" decoding="async"
          onError=${event => {
            if (!event.currentTarget.src.endsWith("/images/sem-foto.png")) event.currentTarget.src = "/images/sem-foto.png";
          }} />
      </div>
      <div className="lc-product-copy">
        ${badge ? html`<span className="lc-mission-product-tag">${badge}</span>` : null}
        <h3>${product.nome}</h3>
        <p>${product.descricaoCurta?.trim() || "Veja os detalhes do produto."}</p>
        ${product.xpExtra > 0 ? html`<span className="lc-mission-product-tag">${product.temVariacoes ? "Até " : "+"}${pontos(product.xpExtra)} XP extra</span>` : null}
        <span className="lc-card-rating" role="img" data-vazia=${!product.totalAvaliacoes} aria-label=${product.totalAvaliacoes ? `Nota ${product.mediaAvaliacoes.toLocaleString("pt-BR")} de 5, ${product.totalAvaliacoes} ${product.totalAvaliacoes === 1 ? "avaliação" : "avaliações"}` : "Sem avaliações"}>${starsOf(product.mediaAvaliacoes)} <small>(${product.totalAvaliacoes || 0})</small></span>
        <div className="lc-card-offer"><${Price} product=${product} className="lc-card-price" />
          ${product.estoque <= 0 ? html`<span className="lc-card-soldout">Esgotado</span>`
            : product.freteGratis ? html`<span className="lc-card-shipping">Frete grátis</span>` : null}</div>
      </div>
    <//>
  </article>`;
}

export function orderStatusLabel(status) {
  const labels = {
    PENDENTE: "Pendente",
    CONFIRMADO: "Confirmado",
    ENVIADO: "Enviado",
    ENTREGUE: "Entregue",
    CANCELADO: "Cancelado",
  };
  return labels[status] || status;
}

export function paymentStatusLabel(status) {
  const labels = {
    PENDENTE: "Pagamento pendente",
    APROVADO: "Pagamento aprovado",
    RECUSADO: "Pagamento recusado",
    CANCELADO: "Pagamento cancelado",
    REEMBOLSADO: "Pagamento reembolsado",
    SEM_PAGAMENTO: "Pagamento não iniciado",
    ISENTO: "Entrega gratuita de recompensa",
    TROCA_ISENTA: "Troca sem cobrança",
  };
  return labels[status] || status;
}
