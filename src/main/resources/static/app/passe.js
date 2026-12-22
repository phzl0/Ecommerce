/** Passe e trilha de recompensas. Carregado só quando aberto (e na página inicial, pela trilha). As missões ficam em missoes.js. */
import React, { useEffect, useRef, useState } from "./vendor/react-bundle.js";
import {
  AppLink,
  buildLoginUrl,
  html,
  pontos,
} from "./common.js";
import { ProductShelf } from "./home.js";
import { Icon } from "./experience.js";
import { ARTE, ProgressoNivel, XpBar } from "./jogo.js";
import { BannerPasseArte } from "./passe-arte.js";
import { MapaTesouro } from "./passe-mapa.js";
import { RewardTrail } from "./passe-trilha.js";
import { tempoRestante, usePassOverview } from "./passe-dados.js";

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
  return html`<main className="lc-level-pass">
    <header className="lc-rewards-banner lc-level-pass-header">
      <div className="lc-page lc-rewards-banner-content com-arte">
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
              <${ProgressoNivel} pass=${pass} grande />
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
              ${comSessao ? html`<div><strong>${"\u00a0"}</strong><div className="lc-pnivel grande"><div className="lc-pnivel-topo"><strong><b>${"\u00a0"}</b></strong></div>
                <${XpBar} atual=${0} total=${1} grande /><small className="lc-pnivel-falta">${"\u00a0"}</small></div></div>` : null}
              <span className="lc-level-pass-link">${"\u00a0"}</span>
            </div>
            ${comSessao ? html`<div className="lc-pass-extras lc-pass-banner-reserva" aria-hidden="true">
              <p className="lc-pass-countdown"><${Icon} name="clock" /> A temporada termina em <strong>00 dias e 00 h</strong></p>
              <span className="lc-pass-next"><img src=${ARTE.digital} alt="" decoding="async" />
                <span><small>Próximo prêmio · nível 00</small><strong>Recompensa do nível</strong><em>Faltam 000 XP</em></span></span>
            </div>` : null}`}
        </div>
        <${BannerPasseArte} />
      </div>
      <span className="lc-banner-degrade" aria-hidden="true"></span>
    </header>
    ${tutorial ? html`<${React.Suspense} fallback=${null} key="tutorial">
      <${TutorialPasse} tutorial=${tutorial} conta=${auth.id} aoTerminar=${terminarTutorial} />
    <//>` : null}
    <${RewardTrail} auth=${auth} overview=${overview} notifyGain=${notifyGain} />
    <${MapaTesouro} auth=${auth} pass=${pass} levels=${levels} />
    <${PassInfo} auth=${auth} pass=${pass} />
    ${products.length ? html`<div className="lc-page lc-pass-products">
      <${ProductShelf} title="Produtos da loja" products=${products} />
    </div>` : null}
  </main>`;
}


/** Páginas com produtos e a conta: fundo claro (claro.css). */
