/** Missões do passe como cartões de jogo. Carregado só quando a página de missões é aberta. */
import { useEffect, useState } from "./vendor/react-bundle.js";
import {
  AppLink,
  ProductCard,
  buildLoginUrl,
  getJson,
  html,
  requireLogin,
  reviewMissionLabel,
  trackPassAction,
  pontos,
} from "./common.js";
import { Icon } from "./experience.js";
import { BannerMissoesArte } from "./passe-arte.js";

const ICONE = {
  CHECKIN: "home", STREAK_DAYS: "flame", VIEW_PRODUCT: "search", ADD_TO_CART: "cart", FAVORITE_ADDED: "heart",
  REVIEW_SUBMITTED: "star", PURCHASE_APPROVED: "box", SPEND_APPROVED_CENTS: "box", PROFILE_COMPLETED: "user",
  EMAIL_CONFIRMED: "mail",
};
const ABAS = ["Diárias", "Semanais", "Mensais", "Especiais", "Premium"];

function pendingReviewMissions(dashboard) {
  if (!dashboard) return [];
  return [...dashboard.missoesDiarias, ...dashboard.missoesSemanais, ...dashboard.missoesMensais]
    .filter(mission => mission.acao === "REVIEW_SUBMITTED" && !mission.concluida);
}

/** Missões de cada aba, com as que ainda faltam primeiro. */
function missoesDaAba(dashboard, aba) {
  if (!dashboard) return [];
  const grupos = [dashboard.missoesDiarias, dashboard.missoesSemanais, dashboard.missoesMensais];
  const todas = grupos.flat();
  const lista = aba === 4 ? todas.filter(m => m.premium)
    : aba === 3 ? todas.filter(m => m.especial && !m.premium)
    : (grupos[aba] || []).filter(m => !m.premium && !m.especial);
  return [...lista].sort((a, b) => Number(a.concluida) - Number(b.concluida));
}

/** Barra fixa (sem animação): com muitos cartões, a barra animada do jogo.js pesava no celular. */
function MissionCard({ mission, bloqueada }) {
  const compra = mission.acao === "PURCHASE_APPROVED" || mission.acao === "SPEND_APPROVED_CENTS";
  return html`<article className=${`lc-mission-card${mission.concluida ? " feita" : ""}${compra ? " compra" : ""}${mission.lendaria ? " lendaria" : ""}`}>
    <span className="lc-mission-icone" aria-hidden="true"><${Icon} name=${ICONE[mission.acao] || "star"} /></span>
    <div className="lc-mission-corpo">
      ${mission.lendaria ? html`<span className="lc-mission-lendaria">Lendária</span>` : null}
      <h2>${mission.titulo}${mission.premium ? " · Premium" : ""}</h2>
      <p>${mission.descricao}</p>
      <div className="lc-mission-progresso">
        <div className="lc-xpbar" role="progressbar" aria-label=${`Progresso de ${mission.titulo}`}
          aria-valuemin="0" aria-valuemax=${mission.metaValor} aria-valuenow=${Math.min(mission.progressoAtual, mission.metaValor)}>
          <span className="lc-xpbar-fill" style=${{ transform: `scaleX(${Math.min(1, mission.progressoAtual / (mission.metaValor || 1))})` }}></span>
        </div>
        <span>${mission.concluida ? "Concluída" : `${mission.progressoAtual}/${mission.metaValor}`}</span>
      </div>
      <small>${mission.especial ? "Termina" : "Renova"} em ${mission.resetaEm}</small>
    </div>
    <div className="lc-mission-premio">
      <strong className="lc-mission-xp">+${pontos(mission.xpRecompensa)} XP</strong>
      ${mission.concluida ? html`<span className="lc-mission-ok"><${Icon} name="check" /> XP recebido</span>`
        : bloqueada ? html`<span>🔒 Requer Premium</span>`
        : mission.ctaHref ? html`<${AppLink} href=${mission.ctaHref} className="lc-btn lc-btn-primary lc-mission-cta">${mission.ctaLabel}<//>`
        : mission.ctaLabel ? html`<small>${mission.ctaLabel}</small>` : null}
    </div>
  </article>`;
}

function MissionProductShelf({ dashboard, demoProducts }) {
  const reviewMissions = pendingReviewMissions(dashboard);
  const reviews = dashboard?.produtosParaAvaliar || [];
  const demos = demoProducts.filter(product => !reviews.some(review => review.id === product.id))
    .slice(0, 2);
  if (!reviews.length && !demos.length) return null;

  const items = [
    ...reviews.map(product => ({ product, label: reviewMissionLabel(reviewMissions), review: true })),
    ...demos.map(product => ({ product, label: "XP extra · exemplo", review: false })),
  ];
  return html`<section className="lc-mission-products" aria-labelledby="mission-products">
    <h2 id="mission-products">Produtos e missões</h2>
    <div className="lc-mission-product-grid">
      ${items.map(({ product, label, review }) => html`<${ProductCard} key=${product.id}
        product=${product} badge=${label} href=${`/produto/${product.id}${review ? "?avaliar=1" : ""}`} />`)}
    </div>
  </section>`;
}

/** Resumo no topo: sequência de dias, o que falta hoje e a dica de que comprar rende mais. */
function MissionSummary({ dashboard }) {
  const diarias = dashboard.missoesDiarias.filter(m => !m.premium || dashboard.premiumAtivo);
  const faltam = diarias.filter(m => !m.concluida);
  const xpHoje = faltam.reduce((total, m) => total + m.xpRecompensa, 0);
  const dias = dashboard.sequenciaDias || 0;
  return html`<div className="lc-mission-resumo">
    <div className=${`lc-mission-chip lc-mission-sequencia${dias ? " acesa" : ""}`}>
      <${Icon} name="flame" />
      <span><strong>${dias} ${dias === 1 ? "dia" : "dias"}</strong> seguidos</span>
    </div>
    <div className="lc-mission-chip">
      <${Icon} name="star" />
      <span>${faltam.length ? html`<strong>+${pontos(xpHoje)} XP</strong> esperando hoje` : html`<strong>Diárias completas!</strong> Volte amanhã`}</span>
    </div>
    <${AppLink} href="/catalogo" className="lc-mission-chip lc-mission-dica">
      <${Icon} name="box" />
      <span><strong>Comprar rende muito mais XP</strong> e pontos VIP</span>
    <//>
  </div>`;
}

export function PassMissionsPage({ auth, demoProducts }) {
  const [dashboard, setDashboard] = useState(null);
  const [events, setEvents] = useState([]);
  const [selected, setSelected] = useState(0);
  const [error, setError] = useState("");

  useEffect(() => {
    if (!auth.ready) return;
    let active = true;
    const request = auth.authenticated
      ? trackPassAction("CHECKIN").then(() => getJson("/api/pass/current"))
      : getJson("/api/pass/missions/preview");
    request
      .then(data => { if (active) setDashboard(data); })
      .catch(failure => {
        if (!active) return;
        if (failure.code === "AUTH_REQUIRED") requireLogin("/passe/missoes");
        else setError("Não foi possível carregar as missões.");
      });
    return () => { active = false; };
  }, [auth.authenticated, auth.ready]);

  useEffect(() => {
    getJson("/api/events")
      // Ao vivo primeiro (o que termina antes), depois os próximos (o que começa antes).
      .then(data => setEvents([
        ...data.filter(event => event.estado === "Em andamento").sort((a, b) => new Date(a.fim) - new Date(b.fim)),
        ...data.filter(event => event.estado === "Agendado").sort((a, b) => new Date(a.inicio) - new Date(b.inicio)),
      ].slice(0, 4)))
      .catch(() => {});
  }, []);

  const missions = missoesDaAba(dashboard, selected);
  const pendentes = ABAS.map((_, aba) => missoesDaAba(dashboard, aba).filter(m => !m.concluida).length);
  return html`<main className="lc-missions-page">
    <header className="lc-rewards-banner lc-missions-banner">
      <div className="lc-page lc-rewards-banner-content com-arte">
        <div>
          <span className="lc-eyebrow">LEVEL REWARDS</span>
          <h1>Missões do passe</h1>
          <p>Cumpra missões e o XP entra sozinho na sua barra.</p>
        </div>
        <${BannerMissoesArte} />
      </div>
      <span className="lc-banner-degrade" aria-hidden="true"></span>
    </header>
    <div className="lc-page lc-rewards-content">
    ${auth.ready && !auth.authenticated ? html`<p><${AppLink} href=${buildLoginUrl("/passe/missoes")}
      className="lc-btn lc-btn-primary">Entrar para ver minhas missões<//></p>` : null}
    ${error ? html`<p className="lc-form-notice error" role="alert">${error}</p>` : null}
    ${dashboard && auth.authenticated ? html`<${MissionSummary} dashboard=${dashboard} />`
      : !auth.ready || auth.authenticated ? html`<div className="lc-mission-resumo" aria-hidden="true"></div>` : null}
    <div className="lc-mission-tabs" role="tablist" aria-label="Tipos de missão">
      ${ABAS.map((label, index) => html`<button key=${label} type="button" role="tab"
        id=${`mission-tab-${index}`} aria-controls="mission-panel" aria-selected=${selected === index}
        tabIndex=${selected === index ? 0 : -1}
        onClick=${() => setSelected(index)}
        onKeyDown=${event => {
          const delta = event.key === "ArrowRight" ? 1 : event.key === "ArrowLeft" ? -1 : 0;
          if (!delta) return;
          event.preventDefault();
          const next = (index + delta + ABAS.length) % ABAS.length;
          setSelected(next);
          event.currentTarget.parentElement.querySelectorAll("button")[next].focus();
        }}>${label}${dashboard && pendentes[index] ? html`<span className="lc-mission-conta" aria-hidden="true">${pendentes[index]}</span>` : null}</button>`)}
    </div>
    <section id="mission-panel" className="lc-mission-panel" role="tabpanel" aria-labelledby=${`mission-tab-${selected}`}>
      ${!dashboard ? !error ? html`<p role="status">Carregando missões…</p>` : null
        : html`<div className="lc-missions-grid">
          ${missions.map(mission => html`<${MissionCard} key=${mission.id} mission=${mission}
            bloqueada=${mission.premium && !dashboard.premiumAtivo} />`)}
          ${selected === 3 ? events.map(event => html`<article key=${`evento-${event.id}`} className="lc-mission-card evento">
            <span className="lc-mission-icone" aria-hidden="true"><${Icon} name="gift" /></span>
            <div className="lc-mission-corpo"><h2>${event.titulo}</h2><p>${event.descricao}</p></div>
            <div className="lc-mission-premio"><strong>${event.estado}</strong>
              <${AppLink} href="/eventos" className="lc-btn lc-btn-ghost lc-mission-cta">Ver evento<//></div>
          </article>`) : null}
        </div>
        ${!missions.length && !(selected === 3 && events.length) ? html`<p className="lc-muted">Nenhuma missão disponível nesta aba agora.</p>` : null}`}
    </section>
    <${MissionProductShelf} dashboard=${dashboard} demoProducts=${demoProducts} />
    </div>
  </main>`;
}
