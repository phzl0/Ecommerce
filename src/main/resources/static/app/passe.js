/** Passe, trilha de recompensas e missões. Carregado só quando aberto (e na página inicial, pela trilha). */
import { useEffect, useRef, useState } from "./vendor/react-bundle.js";
import {
  AppLink, ProductCard, buildLoginUrl, currency, getJson, html, moveCarousel, postJson, requireLogin, reviewMissionLabel, trackPassAction,
} from "./common.js";
import { ProductShelf } from "./home.js";
import { PassEvents, Icon } from "./experience.js";
import { RewardCard, RewardCardVazio, XpBar, calmo } from "./jogo.js";

const PASS_GUIDE_INTERVAL = 5 * 60 * 1000;
const passGuideSeenAt = new Map();

function shouldShowPassGuide(accountId) {
  if (accountId == null) return false;
  const now = Date.now();
  const key = `level-commerce-pass-guide-${accountId}`;
  let previous = passGuideSeenAt.get(accountId) || 0;
  try { previous = Math.max(previous, Number(localStorage.getItem(key)) || 0); } catch {}
  if (previous <= now && now - previous < PASS_GUIDE_INTERVAL) return false;
  passGuideSeenAt.set(accountId, now);
  try { localStorage.setItem(key, String(now)); } catch {}
  return true;
}

function pendingReviewMissions(dashboard) {
  if (!dashboard) return [];
  return [...dashboard.missoesDiarias, ...dashboard.missoesSemanais, ...dashboard.missoesMensais]
    .filter(mission => mission.acao === "REVIEW_SUBMITTED" && !mission.concluida);
}

function claimPassReward(rewardId, produtoId) {
  return postJson(`/api/pass/rewards/${rewardId}/claim`, { produtoId });
}

function usePassOverview(auth) {
  const [state, setState] = useState(null);
  const account = auth.authenticated ? auth.id : "visitor";

  useEffect(() => {
    if (!auth.ready) return;
    let active = true;
    const request = auth.authenticated
      ? trackPassAction("CHECKIN").then(() => getJson("/api/pass/current"))
      : getJson("/api/pass/preview");
    request.then(data => {
      if (active) setState({ account, data, error: "" });
    }).catch(() => {
      if (active) setState({ account, data: null, error: "Não foi possível carregar o passe." });
    });
    return () => { active = false; };
  }, [auth.ready, auth.authenticated, account]);

  const data = state?.account === account ? state.data : null;
  return {
    pass: auth.authenticated ? data : null,
    levels: auth.authenticated ? data?.niveis : data,
    error: state?.account === account ? state.error : "",
    updatePass: update => setState(current => ({ ...current, data: update(current.data) })),
  };
}

const rewardExamples = [
  "Notebook", "Monitor", "Fone sem fio", "Caixa de som", "Tênis", "Relógio",
  "Garrafa térmica", "Kit para setup", "Mochila", "Acessório para jogos",
];

/** "13 dias e 4 h" até o fim do último dia da temporada; null se já acabou. Sem relógio correndo (leveza). */
function tempoRestante(fim) {
  if (!fim) return null;
  const ms = new Date(`${fim}T23:59:59`) - Date.now();
  if (ms <= 0) return null;
  const dias = Math.floor(ms / 864e5);
  const horas = Math.floor((ms % 864e5) / 36e5);
  return { texto: dias ? `${dias} ${dias === 1 ? "dia" : "dias"} e ${horas} h` : `${horas} h`, urgente: dias < 3 };
}

/** Próxima recompensa que a pessoa pode liberar, com o XP que falta. */
function NextReward({ pass }) {
  const proximo = pass.niveis.filter(r => !r.desbloqueado && (!r.premium || pass.premiumAtivo))
    .sort((a, b) => a.nivel - b.nivel)[0];
  if (!proximo) return null;
  const falta = Math.max(0, proximo.xpNecessario - pass.xpTotal);
  return html`<a href="#trilha-do-passe" className="lc-pass-next" data-destaque=${proximo.destaque || "comum"}>
    <img src=${proximo.imagemUrl || "/app/level-free.webp"} alt="" decoding="async" />
    <span><small>Próximo prêmio · nível ${proximo.nivel}</small><strong>${proximo.titulo}</strong>
      <em>Faltam ${falta} XP</em></span>
  </a>`;
}

const ORDEM_DESTAQUE = { lendario: 0, epico: 1, raro: 2, comum: 3 };

/** As melhores recompensas da temporada primeiro: prêmios físicos, depois digitais e cupons. */
function BestRewards({ levels, target }) {
  // Sem dados ainda: cartões vazios do mesmo tamanho, para a página não pular quando chegarem.
  if (!levels) return html`<section className="lc-best-rewards" aria-label="Melhores recompensas da temporada" aria-busy="true">
    <h2>Melhores recompensas da temporada</h2>
    <div className="lc-best-rewards-grid">${[0, 1, 2, 3, 4, 5].map(i => html`<${RewardCardVazio} key=${i} />`)}</div>
  </section>`;
  const melhores = [...levels]
    .sort((a, b) => (ORDEM_DESTAQUE[a.destaque] ?? 9) - (ORDEM_DESTAQUE[b.destaque] ?? 9) || b.nivel - a.nivel)
    .slice(0, 6);
  return html`<section className="lc-best-rewards" aria-labelledby="melhores-recompensas">
    <h2 id="melhores-recompensas">Melhores recompensas da temporada</h2>
    <div className="lc-best-rewards-grid">
      ${melhores.map(recompensa => html`<${RewardCard} key=${recompensa.recompensaId} recompensa=${recompensa} href=${target} />`)}
    </div>
  </section>`;
}

function RewardHighlights({ products, target, levels }) {
  if (!levels || levels.some(level => level.destaque)) return html`<${BestRewards} levels=${levels} target=${target} />`;
  const highlights = rewardExamples.map((label, index) => ({
    label: products[index]?.nome || label,
    image: products[index]?.imagemUrl || (index % 2 ? "/app/level-free.webp" : "/app/level-premium.webp"),
  }));
  const rows = [highlights.slice(0, 4), highlights.slice(4, 7), highlights.slice(7)];
  return html`<section className="lc-reward-highlights" aria-label="Vitrine ilustrativa de prêmios">
    ${rows.map((row, index) => html`<div key=${index} className="lc-reward-highlights-row">
      <div className="lc-reward-highlights-track" data-direction=${index === 1 ? "left" : "right"}>
        ${[false, true].map(copy => html`<div className="lc-reward-highlight-set" key=${String(copy)}
          aria-hidden=${copy ? "true" : undefined}>
          ${row.map(({ image, label }, itemIndex) => html`<a href=${target} className="lc-reward-highlight"
            key=${itemIndex} tabIndex=${copy ? -1 : undefined} aria-label=${`${label} · Ver passe`}>
            <img src=${image} alt="" decoding="async" onError=${event => {
              if (!event.currentTarget.src.endsWith("/app/level-free.webp")) event.currentTarget.src = "/app/level-free.webp";
            }} />
            <strong>${label}</strong>
          </a>`)}
        </div>`)}
      </div>
    </div>`)}
  </section>`;
}

export function PassPage({ auth, route, notify, notifyGain, products }) {
  const overview = usePassOverview(auth);
  const { pass, levels } = overview;
  const showEvents = route.endsWith("#eventos");
  const trailReady = Boolean(levels?.length);
  useEffect(() => {
    if (showEvents) document.getElementById("eventos")?.scrollIntoView();
  }, [showEvents, trailReady]);
  const guided = useRef(false);
  const [showIntro, setShowIntro] = useState(false);

  useEffect(() => {
    if (!auth.ready) return;
    const key = `level-commerce-pass-intro-${auth.id ?? "visitor"}`;
    try {
      if (localStorage.getItem(key)) return;
      localStorage.setItem(key, "seen");
    } catch {}
    setShowIntro(true);
  }, [auth.ready, auth.id]);

  useEffect(() => {
    if (!pass || guided.current) return;
    guided.current = true;
    if (!shouldShowPassGuide(auth.id)) return;
    if (pass.niveis.some(reward => reward.disponivelParaResgate && !reward.resgatado)) {
      notify("Você tem prêmios para resgatar", "Veja os níveis liberados na trilha.");
    } else if (pass.xpParaProximoNivel > 0) {
      const xp = pass.xpParaProximoNivel;
      notify(`${xp === 1 ? "Falta" : "Faltam"} ${xp} XP para o próximo nível`, "Veja as missões disponíveis.");
    } else {
      notify("Você alcançou o último nível", "Confira as recompensas da temporada.");
    }
  }, [pass, notify, auth.id]);
  return html`<main className="lc-level-pass">
    <header className="lc-rewards-banner lc-level-pass-header">
      <div className=${`lc-page lc-rewards-banner-content${!levels || levels.some(level => level.destaque) ? " lc-com-recompensas" : ""}`}>
        <div className="lc-pass-banner-copy">
          <span className="lc-eyebrow">LEVEL REWARDS</span>
          <h1>Passe LEVEL</h1>
          ${pass ? html`<p className="lc-pass-season">${pass.temporadaNome} <span>· ${pass.temporadaPeriodo}</span></p>`
            : html`<p>Suba de nível com suas compras e missões e desbloqueie recompensas na temporada.</p>`}
          ${pass ? html`<div className="lc-level-pass-progress">
            <div>
              <strong>Nível ${pass.nivelAtual} de ${pass.totalNiveis} <span>· ${pass.xpTotal} XP</span></strong>
              <${XpBar} atual=${Math.min(pass.xpNoNivelAtual, pass.xpPorNivel)} total=${pass.xpPorNivel} grande />
              <small>${pass.nivelAtual >= pass.totalNiveis ? "Último nível alcançado" : `${pass.xpParaProximoNivel} XP para o próximo nível`}</small>
            </div>
            <${AppLink} href="/passe/missoes" className="lc-btn lc-btn-primary">Ver missões<//>
          </div>
          <div className="lc-pass-extras">
            ${tempoRestante(pass.temporadaFim) ? html`<p className=${`lc-pass-countdown${tempoRestante(pass.temporadaFim).urgente ? " urgente" : ""}`}>
              <${Icon} name="clock" /> A temporada termina em <strong>${tempoRestante(pass.temporadaFim).texto}</strong></p>` : null}
            <${NextReward} pass=${pass} />
          </div>` : auth.ready && !auth.authenticated
            ? html`<${AppLink} href=${buildLoginUrl("/passe")} className="lc-btn lc-btn-primary">Entrar para ver meu passe<//>`
            // Ainda carregando: guarda o lugar da barra (ou do botão), para a página não pular.
            : html`<div className=${`lc-pass-banner-reserva${auth.authenticated ? " lc-level-pass-progress" : ""}`} aria-hidden="true">
              ${auth.authenticated ? html`<div><strong>${"\u00a0"}</strong><${XpBar} atual=${0} total=${1} grande /><small>${"\u00a0"}</small></div>` : null}
              <span className="lc-btn">${"\u00a0"}</span>
            </div>`}
        </div>
        <${RewardHighlights} products=${products} target="#trilha-do-passe" levels=${levels} />
      </div>
    </header>
    ${showIntro ? html`<div className="lc-page lc-rewards-content">
    ${showIntro ? html`<aside className="lc-pass-intro" aria-label="Como subir de nível">
      <p>Suba de nível com compras, missões e eventos para liberar recompensas.</p>
      <${AppLink} href="/passe/missoes">Ver missões<//>
      <button type="button" className="lc-btn lc-btn-ghost" onClick=${() => setShowIntro(false)}>Entendi</button>
    </aside>` : null}
    </div>` : null}
    <${RewardTrail} auth=${auth} overview=${overview} notifyGain=${notifyGain} standalone />
    <${PassEvents} auth=${auth} getJson=${getJson} postJson=${postJson}
      notify=${(title, text) => notifyGain(title, text, "prize")} />
    ${products.length ? html`<div className="lc-page lc-pass-products">
      <${ProductShelf} title="Produtos da loja" products=${products} />
    </div>` : null}
  </main>`;
}

const DESTAQUE_NOME = { lendario: "Lendário", epico: "Épico", raro: "Raro", comum: "Comum" };

function RewardTrail({ auth, overview, notifyGain, standalone = false }) {
  const [choices, setChoices] = useState({});
  const [claimedItem, setClaimedItem] = useState(null);
  const { pass, levels } = overview;
  const [busy, setBusy] = useState(null);
  const [error, setError] = useState("");
  const [justClaimed, setJustClaimed] = useState(null);
  const track = useRef(null);
  const centered = useRef(false);
  // A trilha abre já no nível em que a pessoa está (sem animar a rolagem).
  useEffect(() => {
    if (!levels || centered.current || !track.current) return;
    centered.current = true;
    const atual = track.current.querySelector('[aria-current="step"]')?.closest(".lc-rail-level");
    if (!atual) return;
    const caixa = track.current.getBoundingClientRect();
    const alvo = atual.getBoundingClientRect();
    track.current.scrollLeft += alvo.left - caixa.left - (caixa.width - alvo.width) / 2;
  }, [levels]);
  async function claim(reward) {
    if (busy !== null || !reward.disponivelParaResgate) return;
    setBusy(reward.recompensaId);
    setError("");
    try {
      const result = await claimPassReward(reward.recompensaId, choices[reward.recompensaId]
        || (reward.opcoes?.length === 1 ? reward.opcoes[0].produtoId : null));
      setClaimedItem(result.itemBauId);
      setJustClaimed(reward.recompensaId);
      window.setTimeout(() => setJustClaimed(null), 1600);
      notifyGain("Recompensa recebida", result.titulo, "prize");
      overview.updatePass(current => ({ ...current, niveis: current.niveis.map(item =>
        item.recompensaId === reward.recompensaId
          ? { ...item, resgatado: true, disponivelParaResgate: false }
          : item
      ) }));
    } catch (failure) {
      if (failure.code === "AUTH_REQUIRED") requireLogin();
      else setError(failure.message || "Não foi possível atualizar o passe.");
    } finally {
      setBusy(null);
    }
  }

  async function buyPremium() {
    if (busy !== null) return;
    setBusy("premium");
    setError("");
    try {
      const response = await postJson("/api/pass/premium", {});
      window.location.assign(response.redirectUrl);
    } catch (failure) {
      setError(failure.message || "Não foi possível iniciar a compra do passe.");
      setBusy(null);
    }
  }

  const rewardCell = (reward, premium) => {
    if (!reward || reward.premium !== premium) return html`<div className=${`lc-rail-reward ${premium ? "premium" : "free"} empty`} aria-hidden="true"></div>`;
    const available = reward.disponivelParaResgate && !reward.resgatado;
    const blockedReason = premium && !pass?.premiumAtivo ? "Requer Premium" : `Requer ${reward.xpNecessario} XP`;
    const estado = reward.resgatado ? "resgatado" : available ? "disponivel" : "bloqueado";
    return html`<div className=${`lc-rail-reward ${premium ? "premium" : "free"} ${available ? "available" : ""}`}
      data-destaque=${reward.destaque || "comum"} data-estado=${estado}>
      ${justClaimed === reward.recompensaId && !calmo() ? html`<span className="lc-explosao" aria-hidden="true">
        ${[0, 1, 2, 3, 4, 5, 6, 7, 8, 9].map(i => html`<i key=${i} style=${{ "--r": `${i * 36}deg` }}></i>`)}</span>` : null}
      <span className="lc-rail-arte"><img src=${reward.imagemUrl || (reward.categoria === "fisico" ? "/app/level-premium.webp" : "/app/level-free.webp")}
        alt="" loading="lazy" decoding="async" /></span>
      <span className="lc-rail-tipo">${DESTAQUE_NOME[reward.destaque] || ""}${reward.tipoDigital ? ` · ${reward.tipoDigital === "Fisico" ? "Físico" : reward.tipoDigital}` : ""}</span>
      <strong title=${reward.descricao}>${reward.titulo}</strong>
      ${reward.opcoes?.length && !reward.resgatado ? html`<select aria-label=${`Escolher prêmio do nível ${reward.nivel}`}
        value=${choices[reward.recompensaId] || (reward.opcoes.length === 1 ? reward.opcoes[0].produtoId : "")}
        onChange=${e => setChoices(current => ({ ...current, [reward.recompensaId]: Number(e.target.value) }))}>
        ${reward.opcoes.length > 1 ? html`<option value="">Escolha seu prêmio</option>` : null}
        ${reward.opcoes.map(option => html`<option key=${option.produtoId} value=${option.produtoId}
          disabled=${!option.disponivel}>${option.nome}${option.disponivel ? "" : " · indisponível"}</option>`)}
      </select>` : null}
      <button type="button" className=${`lc-reward-state ${available ? "available" : reward.resgatado ? "received" : "locked"}`}
        disabled=${!available || busy !== null} aria-label=${`${available ? "Receber" : reward.resgatado ? "Recebido" : "Bloqueado"} · nível ${reward.nivel} · ${reward.titulo}${!available && !reward.resgatado ? ` · ${blockedReason}` : ""}`}
        onClick=${() => claim(reward)}>
        ${busy === reward.recompensaId ? "Recebendo…" : available ? "Receber" : reward.resgatado ? "Recebido" : "Bloqueado"}
      </button>
      ${!available && !reward.resgatado ? html`<small>${blockedReason}</small>` : null}
    </div>`;
  };

  const premiumAccess = html`<div className=${`lc-premium-access ${pass?.premiumAtivo ? "active" : "locked"}`}>
    <span className="lc-premium-badge"><${Icon} name=${pass?.premiumAtivo ? "shield" : "lock"} /></span>
    <div><strong>${pass?.premiumAtivo ? "Premium ativo" : "Trilha Premium bloqueada"}</strong>
      <small>${pass?.premiumAtivo ? `Acesso até ${new Date(pass.premiumValidoAte).toLocaleDateString("pt-BR")}`
        : pass && !auth.ambienteLocal ? "O Passe Premium chega em breve. Por enquanto, aproveite a trilha gratuita."
        : pass ? `${currency(pass.precoPremium)} nesta temporada · ${pass.temporadaPeriodo} · ativação de teste`
          : "Entre para acompanhar a trilha e resgatar prêmios."}</small></div>
    ${!pass ? html`<${AppLink} href=${buildLoginUrl()} className="lc-btn lc-btn-primary">Entrar<//>`
      : !pass.premiumAtivo && auth.ambienteLocal ? html`<button type="button" className="lc-btn lc-btn-primary"
        disabled=${busy !== null} onClick=${buyPremium}>Liberar Premium</button>` : null}
  </div>`;

  return html`<section id="trilha-do-passe" className=${`lc-level-trail ${standalone ? "lc-page" : ""}`} aria-label=${standalone ? undefined : "Trilha de recompensas"}
    aria-labelledby=${standalone ? "level-trail-title" : undefined}>
      ${standalone ? html`<div className="lc-level-trail-heading">
        <div><h2 id="level-trail-title">Trilha de recompensas</h2>
          <p>Os prêmios de cada trilha liberam conforme você alcança os níveis.</p></div>
      </div>` : null}
      ${claimedItem ? html`<div className="lc-form-notice" role="status">Prêmio guardado no Baú.
        <${AppLink} href=${`/conta/bau/${claimedItem}/entrega`}>Receber agora →<//>
        <${AppLink} href="/conta/beneficios">Ver Baú<//></div>` : null}
      ${error || overview.error ? html`<p className="lc-form-notice error" role="alert">${error || overview.error}</p>` : null}
      ${!levels ? !overview.error ? html`<p role="status">Carregando temporada…</p>` : null : html`
      ${standalone && pass?.premiumAtivo ? premiumAccess : null}
      <div className="lc-rail-toolbar">
        ${standalone ? html`<span>Deslize a trilha para explorar os níveis.</span>` : null}
        ${levels.some(r => r.disponivelParaResgate && !r.resgatado) ? html`<button type="button" className="lc-btn lc-btn-primary lc-rail-pegar"
          onClick=${() => {
            const primeiro = track.current?.querySelector(".lc-rail-reward.available");
            primeiro?.scrollIntoView({ block: "nearest", inline: "center", behavior: calmo() ? "instant" : "smooth" });
            primeiro?.querySelector("button")?.focus({ preventScroll: true });
          }}>Pegar ${levels.filter(r => r.disponivelParaResgate && !r.resgatado).length === 1 ? "prêmio liberado"
            : `${levels.filter(r => r.disponivelParaResgate && !r.resgatado).length} prêmios liberados`}</button>` : null}
        <div>
          <button type="button" className="lc-btn lc-btn-ghost" aria-label="Níveis anteriores" onClick=${() => moveCarousel(track.current, -1)}>←</button>
          <button type="button" className="lc-btn lc-btn-ghost" aria-label="Próximos níveis" onClick=${() => moveCarousel(track.current, 1)}>→</button>
        </div>
      </div>
      <div className=${`lc-rail ${pass?.premiumAtivo ? "" : "lc-rail-locked"}`}>
        ${!pass?.premiumAtivo ? html`<div className="lc-premium-overlay">${premiumAccess}</div>` : null}
        <div className="lc-rail-labels" aria-hidden="true"><strong className="premium">Premium</strong><span>Nível</span><strong className="free">Gratuito</strong></div>
        <div className="lc-rail-track" ref=${track} tabIndex="0" role="region" aria-label="Níveis e recompensas do passe">
          ${[...new Set(levels.map(r => r.nivel))].map(nivel => html`
            <div className=${`lc-rail-level ${levels.some(r => r.nivel === nivel && r.desbloqueado) ? "unlocked" : ""}${nivel === pass?.nivelAtual ? " atual" : ""}`} key=${nivel} aria-label=${`Nível ${nivel}`}
              style=${{ "--fill": `${levels.find(r => r.nivel === nivel)?.progressoPercentual ?? 0}%` }}>
              ${rewardCell(levels.find(r => r.nivel === nivel && r.premium), true)}
              <span className="lc-rail-node" aria-current=${nivel === pass?.nivelAtual ? "step" : undefined}>${nivel}</span>
              ${rewardCell(levels.find(r => r.nivel === nivel && !r.premium), false)}
              ${nivel === pass?.nivelAtual ? html`<small className="lc-rail-voce" aria-hidden="true">Você está aqui</small>` : null}
            </div>`)}
        </div>
      </div>
      `}
      ${standalone && pass ? html`<details className="lc-pass-regras">
        <summary>Regras do passe</summary>
        <p>Compra única válida na temporada ${pass.temporadaPeriodo}. O progresso encerra com a temporada.</p>
        ${!pass.premiumAtivo && auth.ambienteLocal ? html`<p>Compra do Premium válida nesta temporada. Bônus VIP seguem as regras atuais; reembolso integral revoga o Premium e reverte os bônus vinculados.</p>` : null}
        <p className="lc-pass-xp-rule"><strong>Importante:</strong> o XP de cada compra entra na temporada do mês em que o pagamento é aprovado, não no mês do pedido. Um Pix pago depois da virada do mês conta para a temporada seguinte.</p>
      </details>` : null}
      ${standalone && pass?.historico.length ? html`<details className="lc-pass-xp-history">
        <summary>Últimos ganhos de XP</summary>
        ${pass.historico.map((item, index) => html`<div className="lc-summary-line" key=${index}>
          <span>${item.descricao}</span><strong>+${item.xpGanho} XP</strong>
        </div>`)}
      </details>` : null}
      ${standalone && pass && !pass.premiumAtivo ? html`<p className="lc-pass-footnote"><small>XP de compras conta na temporada do mês em que o pagamento é aprovado.</small></p>` : null}
  </section>`;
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

export function PassMissionsPage({ auth, demoProducts }) {
  const [dashboard, setDashboard] = useState(null);
  const [events, setEvents] = useState([]);
  const [selected, setSelected] = useState(0);
  const [error, setError] = useState("");
  const tabs = ["Diárias", "Semanais", "Mensais", "Especiais", "Premium"];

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
      .then(data => setEvents(data.filter(event => event.estado !== "Encerrado").slice(0, 4)))
      .catch(() => {});
  }, []);

  const missionGroups = dashboard ? [dashboard.missoesDiarias, dashboard.missoesSemanais, dashboard.missoesMensais] : [];
  const allMissions = missionGroups.flat();
  const missions = selected === 4 ? allMissions.filter(m => m.premium)
    : selected === 3 ? allMissions.filter(m => m.especial && !m.premium)
    : (missionGroups[selected] || []).filter(m => !m.premium && !m.especial);
  return html`<main className="lc-missions-page">
    <header className="lc-rewards-banner lc-missions-banner">
      <div className="lc-page lc-rewards-banner-content">
        <span className="lc-eyebrow">LEVEL REWARDS</span>
        <h1>Missões do passe</h1>
        <p>Escolha uma missão, acompanhe o progresso e ganhe XP.</p>
        <${AppLink} href="/passe" className="lc-btn lc-btn-primary">Ver passe mensal<//>
      </div>
    </header>
    <div className="lc-page lc-rewards-content">
    ${auth.ready && !auth.authenticated ? html`<p><${AppLink} href=${buildLoginUrl("/passe/missoes")}
      className="lc-btn lc-btn-primary">Entrar para ver minhas missões<//></p>` : null}
    ${error ? html`<p className="lc-form-notice error" role="alert">${error}</p>` : null}
    <div className="lc-mission-tabs" role="tablist" aria-label="Tipos de missão">
      ${tabs.map((label, index) => html`<button key=${label} type="button" role="tab"
        id=${`mission-tab-${index}`} aria-controls="mission-panel" aria-selected=${selected === index}
        tabIndex=${selected === index ? 0 : -1}
        onClick=${() => setSelected(index)}
        onKeyDown=${event => {
          const delta = event.key === "ArrowRight" ? 1 : event.key === "ArrowLeft" ? -1 : 0;
          if (!delta) return;
          event.preventDefault();
          const next = (index + delta + tabs.length) % tabs.length;
          setSelected(next);
          event.currentTarget.parentElement.querySelectorAll("button")[next].focus();
        }}>${label}</button>`)}
    </div>
    <section id="mission-panel" className="lc-mission-panel" role="tabpanel" aria-labelledby=${`mission-tab-${selected}`}>
      ${selected === 3 && missions.length === 0 ? html`
        <div className="lc-missions-grid">
          ${events.map(event => html`<article key=${event.id} className="lc-mission-row">
            <div><h2>${event.titulo}</h2><p>${event.descricao}</p></div>
            <div className="lc-mission-meta"><strong>${event.estado}</strong>
              <${AppLink} href="/passe#eventos" className="lc-btn lc-btn-ghost lc-mission-cta">Ver evento<//></div>
          </article>`)}
        </div>
        ${events.length === 0 ? html`<p className="lc-muted">Nenhuma missão especial disponível no momento.</p>` : null}`

        : !dashboard ? !error ? html`<p role="status">Carregando missões…</p>` : null
        : html`<div className="lc-missions-grid">
          ${(missions || []).map(mission => html`<article key=${mission.id} className="lc-mission-row">
            <div><h2>${mission.titulo}${mission.premium ? " · Premium" : ""}</h2><p>${mission.descricao}</p>
              <progress aria-label=${`Progresso de ${mission.titulo}`} value=${mission.progressoAtual}
                max=${mission.metaValor}></progress>
              <small>${mission.especial ? "Termina" : "Renova"} em ${mission.resetaEm}</small>
            </div>
            <div className="lc-mission-meta">
              <strong>+${mission.xpRecompensa} XP</strong>
              <span>${mission.concluida ? "Concluída" : `${mission.progressoAtual}/${mission.metaValor}`}</span>
              ${mission.premium && !dashboard.premiumAtivo ? html`<span>🔒 Requer Premium</span>`
                : !mission.concluida && mission.ctaHref ? html`<${AppLink} href=${mission.ctaHref}
                className="lc-btn lc-btn-ghost lc-mission-cta">${mission.ctaLabel}<//>`
                : !mission.concluida && mission.ctaLabel ? html`<small>${mission.ctaLabel}</small>` : null}
            </div>
          </article>`)}
        </div>`}
    </section>
    <${MissionProductShelf} dashboard=${dashboard} demoProducts=${demoProducts} />
    </div>
  </main>`;
}

export function HomeTrail({ auth, notifyGain }) {
  return html`<${RewardTrail} auth=${auth} overview=${usePassOverview(auth)} notifyGain=${notifyGain} />`;
}

/** Páginas com produtos e a conta: fundo claro (claro.css). */
