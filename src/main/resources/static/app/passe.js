/** Passe e trilha de recompensas. Carregado só quando aberto (e na página inicial, pela trilha). As missões ficam em missoes.js. */
import React, { useEffect, useRef, useState } from "./vendor/react-bundle.js";
import {
  AppLink,
  buildLoginUrl,
  currency,
  getJson,
  html,
  moveCarousel,
  postJson,
  requireLogin,
  trackPassAction,
  pontos,
} from "./common.js";
import { ProductShelf } from "./home.js";
import { Icon } from "./experience.js";
import { ARTE, EtiquetaRaridade, XpBar, calmo } from "./jogo.js";
import { BannerPasseArte, BauDourado, BauMadeira } from "./passe-arte.js";
import { BotaoVerDePerto } from "./ver-de-perto.js";
import { MapaTesouro } from "./passe-mapa.js";
import { claimPassReward, comprarPremium, lendarioPremium, tempoRestante, usePassOverview } from "./passe-dados.js";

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

// Tutorial só na primeira entrada (a conta guarda que já viu); quem já viu nunca baixa o módulo.
const TutorialPasse = React.lazy(() => import("./tutorial.js").then(modulo => ({ default: modulo.TutorialPasse })));

/** Próxima recompensa que a pessoa pode liberar, com o XP que falta. */
function NextReward({ pass }) {
  const proximo = pass.niveis.filter(r => !r.desbloqueado && (!r.premium || pass.premiumAtivo))
    .sort((a, b) => a.nivel - b.nivel)[0];
  // Trilha completa: cartão do mesmo tamanho (o lugar já foi reservado; sem ele a página sobe).
  if (!proximo) return html`<a href="#trilha-do-passe" className="lc-pass-next lc-pass-next-completo" data-destaque="lendario">
    <img src=${ARTE.fisico} alt="" decoding="async" />
    <span><small>Trilha da temporada</small><strong>Todos os prêmios liberados</strong><em>Resgate o que faltar na trilha</em></span>
  </a>`;
  const falta = Math.max(0, proximo.xpNecessario - pass.xpTotal);
  return html`<a href="#trilha-do-passe" className="lc-pass-next" data-destaque=${proximo.destaque || "comum"}>
    <img src=${proximo.imagemUrl || ARTE[proximo.categoria] || ARTE.digital} alt="" decoding="async" />
    <span><small>Próximo prêmio · nível ${proximo.nivel}</small><strong>${proximo.titulo}</strong>
      <em>Faltam ${pontos(falta)} XP</em></span>
  </a>`;
}

/** As melhores recompensas da temporada primeiro: prêmios físicos, depois digitais e cupons (embaixo da trilha). */
/** Card do banner: o prêmio físico lendário que o Premium garante, com o botão de compra (sem Premium). */
function CardPremiumBanner({ auth, pass, levels }) {
  const [comprando, setComprando] = useState(false);
  const [erro, setErro] = useState("");
  // Enquanto a trilha carrega: o mesmo card, invisível, para o banner não crescer depois (celular).
  if (!levels) return html`<aside className="lc-pl-banner-card reserva" aria-hidden="true">
    <span className="lc-pl-banner-arte"></span><span className="lc-pl-banner-texto"><small>${"\u00a0"}</small><strong>${"\u00a0"}</strong>
      <em>${"\u00a0"}</em><span className="lc-btn">${"\u00a0"}</span></span></aside>`;
  const alvo = lendarioPremium(levels, pass);
  if (!alvo) return null;
  const r = alvo.premio;
  const limpo = nome => nome.replace(/ · demonstração$/i, "");
  const nome = limpo(r.opcoes?.[0]?.nome || r.titulo);
  // Com Premium: a meta do último lendário, sem botão de compra (mesmo tamanho do card de compra).
  if (alvo.ativo) {
    const opcoes = (r.opcoes || []).map(o => limpo(o.nome));
    return html`<aside className="lc-pl-banner-card" aria-label="Passe Premium ativo">
      <span className="lc-pl-banner-arte"><${EtiquetaRaridade} destaque="lendario" />
        <img src=${r.imagemUrl || ARTE.fisico} alt="" decoding="async" /></span>
      <span className="lc-pl-banner-texto">
        <small>Premium ativo · ${r.resgatado ? "prêmio no Baú" : `nível ${r.nivel}`}</small>
        <strong>${r.resgatado ? r.titulo : `Chegue ao nível ${r.nivel}`}</strong>
        <em>${r.resgatado ? "Prêmio lendário garantido." : opcoes.length > 1
          ? `e escolha entre ${opcoes.slice(0, -1).join(", ")} e ${opcoes[opcoes.length - 1]}.` : `e ganhe ${opcoes[0] || r.titulo}.`}</em>
        <a href="#trilha-do-passe" className="lc-btn lc-btn-ghost">Ver a trilha</a>
      </span>
    </aside>`;
  }
  async function comprar() {
    if (!auth.authenticated) { window.location.assign(buildLoginUrl("/passe")); return; }
    setComprando(true); setErro("");
    try { await comprarPremium(); } catch (falha) { setErro(falha.message || "Não foi possível iniciar a compra."); setComprando(false); }
  }
  return html`<aside className="lc-pl-banner-card" aria-label="Passe Premium">
    <span className="lc-pl-banner-arte"><${EtiquetaRaridade} destaque="lendario" />
      <img src=${r.imagemUrl || ARTE.fisico} alt="" decoding="async" /></span>
    <span className="lc-pl-banner-texto">
      <small>Premium · ${alvo.garantido ? "garantido na compra" : `nível ${r.nivel}`}</small>
      <strong>${nome}</strong>
      <em>${alvo.garantido ? "Prêmio físico lendário que já é seu ao comprar." : "Prêmio físico lendário na trilha Premium."}</em>
      ${auth.authenticated && !auth.compraPremium ? html`<span className="lc-pl-banner-breve">O Premium abre em breve.</span>`
        : html`<button type="button" className="lc-btn lc-btn-primary" disabled=${comprando} onClick=${comprar}>
          ${comprando ? "Abrindo…" : auth.authenticated ? `Liberar Premium${pass?.precoPremium ? ` · ${currency(pass.precoPremium)}` : ""}` : "Entrar e liberar Premium"}</button>`}
      ${erro ? html`<span className="lc-pl-banner-erro" role="alert">${erro}</span>` : null}
    </span>
  </aside>`;
}

/** Regras e últimos ganhos de XP, pequenos, no fim da página (antes dos produtos). */
function PassInfo({ auth, pass }) {
  if (!pass) return null;
  // "Hoje" vem do servidor (fuso da loja), não do relógio do navegador.
  const hoje = pass.historico.filter(item => item.hoje).slice(0, 5);
  return html`<section className="lc-page lc-pass-info" aria-label="Regras e histórico do passe">
    <details className="lc-pass-regras">
      <summary>Regras do passe</summary>
      <p>Compra única válida na temporada ${pass.temporadaPeriodo}. O progresso encerra com a temporada.</p>
      ${!pass.premiumAtivo && auth.compraPremium ? html`<p>Compra do Premium válida nesta temporada. Bônus VIP seguem as regras atuais; reembolso integral revoga o Premium e reverte os bônus vinculados.</p>` : null}
      <p className="lc-pass-xp-rule"><strong>Importante:</strong> o XP de cada compra entra na temporada do mês em que o pagamento é aprovado, não no mês do pedido. Um Pix pago depois da virada do mês conta para a temporada seguinte.</p>
      <p><a href="/regulamento">Ler o regulamento completo do programa</a></p>
    </details>
    <details className="lc-pass-xp-history" open>
      <summary>Ganhos de XP de hoje</summary>
      ${hoje.length ? hoje.map((item, index) => html`<div className="lc-summary-line" key=${index}>
        <span>${item.descricao} <small>${item.criadoEm.slice(6)}</small></span><strong>${item.xpGanho > 0 ? "+" : ""}${pontos(item.xpGanho)} XP</strong>
      </div>`) : html`<p>Nenhum ganho de XP hoje.</p>`}
      <${AppLink} href="/passe/historico" className="lc-pass-xp-todos">Ver histórico completo →<//>
    </details>
  </section>`;
}

export function PassPage({ auth, route, notify, notifyGain, products }) {
  const overview = usePassOverview(auth);
  const { pass, levels } = overview;
  // Antes de a conta responder, a página diz se há sessão (meta do servidor), para reservar o lugar certo.
  const comSessao = auth.ready ? auth.authenticated : Boolean(document.querySelector('meta[name="lc-sessao"]'));
  const guided = useRef(false);
  const [tutorialEncerrado, setTutorialEncerrado] = useState(false);
  // Com o tour guiado aberto (tutorial.js, montado pelo app), o convite some; no fim, o passe é lido de novo.
  const [emTour, setEmTour] = useState(() => Boolean(sessionStorage.getItem("level-commerce-tour")));
  useEffect(() => {
    const ouvir = event => {
      setEmTour(Boolean(sessionStorage.getItem("level-commerce-tour")));
      if (event.detail?.estado === "fim") { setTutorialEncerrado(true); overview.reload().catch(() => {}); }
    };
    window.addEventListener("lc-tour", ouvir);
    return () => window.removeEventListener("lc-tour", ouvir);
  }, []);
  const tutorial = !tutorialEncerrado && !emTour && pass?.tutorial?.passos?.length ? pass.tutorial : null;

  function terminarTutorial(resultado) {
    setTutorialEncerrado(true);
    if (!resultado?.creditado || !resultado.xp) return;
    const subiu = resultado.nivelAtual > resultado.nivelAnterior;
    notifyGain("Bônus do tutorial", [`+${pontos(resultado.xp)} XP`, subiu ? `Nível ${resultado.nivelAtual} alcançado` : null,
      resultado.recompensaLiberada ? "Recompensa disponível" : null].filter(Boolean).join(" · "), "xp");
    overview.reload().catch(() => {});
  }

  useEffect(() => {
    // Com o tutorial aberto, o aviso de boas-vindas fica para a próxima visita.
    if (!pass || guided.current || pass.tutorial || emTour) return;
    guided.current = true;
    if (!shouldShowPassGuide(auth.id)) return;
    if (pass.niveis.some(reward => reward.disponivelParaResgate && !reward.resgatado)) {
      notify("Você tem prêmios para resgatar", "Veja os níveis liberados na trilha.");
    } else if (pass.xpParaProximoNivel > 0) {
      const xp = pass.xpParaProximoNivel;
      notify(`${xp === 1 ? "Falta" : "Faltam"} ${pontos(xp)} XP para o próximo nível`, "Veja as missões disponíveis.");
    } else {
      notify("Você alcançou o último nível", "Confira as recompensas da temporada.");
    }
  }, [pass, notify, auth.id]);
  // O card ocupa o lugar da arte sempre que a trilha tem um lendário físico Premium (e enquanto carrega).
  const cardPremium = !levels || Boolean(lendarioPremium(levels, pass));
  return html`<main className="lc-level-pass">
    <header className="lc-rewards-banner lc-level-pass-header">
      <div className=${`lc-page lc-rewards-banner-content${cardPremium ? " com-card" : ""}`}>
        <div className="lc-pass-banner-copy">
          <span className="lc-eyebrow">LEVEL REWARDS</span>
          <h1 className="lc-passlevel-titulo"><span>Pass</span>Level</h1>
          ${pass ? html`<p className="lc-pass-season">${pass.temporadaNome} <span>· ${pass.temporadaPeriodo}</span></p>`
            // Com sessão, enquanto carrega: o lugar da linha da temporada (uma linha), não o texto do visitante (duas).
            : comSessao && !auth.ready || auth.authenticated ? html`<p className="lc-pass-season">${"\u00a0"}</p>`
            : html`<p>Suba de nível com suas compras e missões e desbloqueie recompensas na temporada.</p>`}
          ${pass ? html`<${AppLink} href="/passe/missoes" className="lc-level-pass-progress">
            <div>
              <strong>Nível ${pass.nivelAtual} de ${pass.totalNiveis} <span>· ${pontos(pass.xpTotal)} XP</span></strong>
              <${XpBar} atual=${Math.min(pass.xpNoNivelAtual, pass.xpPorNivel)} total=${pass.xpPorNivel} grande />
              <small>${pass.nivelAtual >= pass.totalNiveis ? "Último nível alcançado" : `${pontos(pass.xpParaProximoNivel)} XP para o próximo nível`}</small>
            </div>
            <span className="lc-level-pass-link">Ver missões →</span>
          <//>
          <div className="lc-pass-extras">
            ${tempoRestante(pass.temporadaFim) ? html`<p className=${`lc-pass-countdown${tempoRestante(pass.temporadaFim).urgente ? " urgente" : ""}`}>
              <${Icon} name="clock" /> A temporada termina em <strong>${tempoRestante(pass.temporadaFim).texto}</strong></p>` : null}
            <${NextReward} pass=${pass} />
          </div>` : auth.ready && !auth.authenticated
            ? html`<${AppLink} href=${buildLoginUrl("/passe")} className="lc-level-pass-link">Entrar para ver meu passe →<//>`
            // Ainda carregando: guarda o lugar da barra (ou do botão), para a página não pular.
            : html`<div className=${`lc-pass-banner-reserva${comSessao ? " lc-level-pass-progress" : ""}`} aria-hidden="true">
              ${comSessao ? html`<div><strong>${"\u00a0"}</strong><${XpBar} atual=${0} total=${1} grande /><small>${"\u00a0"}</small></div>` : null}
              <span className="lc-level-pass-link">${"\u00a0"}</span>
            </div>
            ${comSessao ? html`<div className="lc-pass-extras lc-pass-banner-reserva" aria-hidden="true">
              <p className="lc-pass-countdown"><${Icon} name="clock" /> A temporada termina em <strong>00 dias e 00 h</strong></p>
              <span className="lc-pass-next"><img src=${ARTE.digital} alt="" decoding="async" />
                <span><small>Próximo prêmio · nível 00</small><strong>Recompensa do nível</strong><em>Faltam 000 XP</em></span></span>
            </div>` : null}`}
        </div>
        ${cardPremium ? html`<${CardPremiumBanner} auth=${auth} pass=${pass} levels=${levels} />`
          : html`<${BannerPasseArte} />`}
      </div>
      <span className="lc-banner-degrade" aria-hidden="true"></span>
    </header>
    ${tutorial ? html`<${React.Suspense} fallback=${null} key="tutorial">
      <${TutorialPasse} tutorial=${tutorial} conta=${auth.id} aoTerminar=${terminarTutorial} />
    <//>` : null}
    <${RewardTrail} auth=${auth} overview=${overview} notifyGain=${notifyGain} standalone />
    <${MapaTesouro} auth=${auth} pass=${pass} levels=${levels} />
    <${PassInfo} auth=${auth} pass=${pass} />
    ${products.length ? html`<div className="lc-page lc-pass-products">
      <${ProductShelf} title="Produtos da loja" products=${products} />
    </div>` : null}
  </main>`;
}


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

  const proximoNivel = levels?.filter(r => !r.desbloqueado).reduce((menor, r) => Math.min(menor, r.nivel), Infinity);
  const minis = (levels || []).filter(r => r.premium && r.destaque === "lendario").sort((a, b) => a.nivel - b.nivel).slice(0, 3)
    .map(r => r.imagemUrl || ARTE[r.categoria] || ARTE.fisico);
  const rewardCell = (reward, premium) => {
    if (!reward || reward.premium !== premium) return html`<div className=${`lc-rail-reward ${premium ? "premium" : "free"} empty`} aria-hidden="true"></div>`;
    const available = reward.disponivelParaResgate && !reward.resgatado;
    const blockedReason = premium && !pass?.premiumAtivo ? "Requer Premium" : `Requer ${pontos(reward.xpNecessario)} XP`;
    // "Requer X XP" só no próximo nível a liberar; ele anda conforme a pessoa sobe.
    const mostraRequisito = !(premium && !pass?.premiumAtivo) && reward.nivel === proximoNivel;
    const estado = reward.resgatado ? "resgatado" : available ? "disponivel" : "bloqueado";
    return html`<div className=${`lc-rail-reward ${premium ? "premium" : "free"} ${available ? "available" : ""}`}
      data-destaque=${reward.destaque || "comum"} data-estado=${estado}>
      ${justClaimed === reward.recompensaId && !calmo() ? html`<span className="lc-explosao" aria-hidden="true">
        ${[0, 1, 2, 3, 4, 5, 6, 7, 8, 9].map(i => html`<i key=${i} style=${{ "--r": `${i * 36}deg` }}></i>`)}</span>` : null}
      <span className="lc-rail-arte">${reward.etiqueta ? html`<${EtiquetaRaridade} destaque=${reward.destaque} />` : null}<img src=${reward.imagemUrl || ARTE[reward.categoria] || ARTE.digital}
        alt="" loading="lazy" decoding="async" />
        <${BotaoVerDePerto} compacto titulo=${reward.titulo} angulos=${reward.angulos}
          arte=${reward.imagemUrl || ARTE[reward.categoria] || ARTE.digital} /></span>
      <span className="lc-rail-tipo">${reward.tipoDigital === "Fisico" ? "Físico" : reward.tipoDigital || "Recompensa"}</span>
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
      ${!available && !reward.resgatado && mostraRequisito ? html`<small className="lc-rail-requer">${blockedReason}</small>` : null}
    </div>`;
  };

  const premiumAccess = html`<div className=${`lc-premium-access ${pass?.premiumAtivo ? "active" : "locked"}`}>
    <span className="lc-premium-badge"><${Icon} name=${pass?.premiumAtivo ? "shield" : "lock"} /></span>
    <div><strong>${pass?.premiumAtivo ? "Premium ativo" : "Trilha Premium bloqueada"}</strong>
      <small>${pass?.premiumAtivo ? `Acesso até ${new Date(pass.premiumValidoAte).toLocaleDateString("pt-BR")}`
        : pass && !auth.compraPremium ? "O Passe Premium chega em breve. Por enquanto, aproveite a trilha gratuita."
        : pass ? `${currency(pass.precoPremium)} nesta temporada · ${pass.temporadaPeriodo}`
          : "Entre para acompanhar a trilha e resgatar prêmios."}</small></div>
    ${!pass ? html`<${AppLink} href=${buildLoginUrl()} className="lc-btn lc-btn-primary">Entrar<//>`
      : !pass.premiumAtivo && auth.compraPremium ? html`<button type="button" className="lc-btn lc-btn-primary"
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
      ${!levels ? !overview.error ? html`<p role="status" className="lc-rail-carregando">Carregando temporada…</p>` : null : html`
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
        <div className="lc-rail-labels" aria-hidden="true">
          <strong className="premium"><${BauDourado} minis=${minis} /><span>Premium</span></strong><span>Nível</span>
          <strong className="free"><${BauMadeira} /><span>Gratuito</span></strong></div>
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
      ${standalone && pass && !pass.premiumAtivo ? html`<p className="lc-pass-footnote"><small>XP de compras conta na temporada do mês em que o pagamento é aprovado.</small></p>` : null}
  </section>`;
}


/** Páginas com produtos e a conta: fundo claro (claro.css). */
