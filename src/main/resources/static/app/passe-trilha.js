/**
 * Trilha de recompensas da página do passe (21/12/2026):
 * - título num cartaz pendurado no banner;
 * - no começo da trilha, um card do Premium (compra e comparação) e um do gratuito;
 * - o último nível fica fixo à direita, com o baú aberto (dourado no Premium, madeira no gratuito) e as opções;
 * - prêmio com várias opções abre a janela de escolha (passe-escolha.js), com confirmação;
 * - "Comparar trilhas" abre a janela Gratuito × Premium (passe-premium.js, carregada só ao abrir; etapa 5);
 * - fundo animado meio escuro atrás dos cards e o olho do 3D só nos lendários.
 */
import React, { useEffect, useRef, useState } from "./vendor/react-bundle.js";
import { AppLink, buildLoginUrl, currency, html, moveCarousel, pontos, requireLogin } from "./common.js";
import { Icon } from "./experience.js";
import { ARTE, EtiquetaRaridade, calmo } from "./jogo.js";
import { BauDourado, BauMadeiraAberta } from "./passe-arte.js";
import { BotaoVerDePerto } from "./ver-de-perto.js";
import { claimPassReward, comprarPremium } from "./passe-dados.js";
import { EscolhaPremio } from "./passe-escolha.js";

const arteDe = r => r.imagemUrl || ARTE[r.categoria] || ARTE.digital;
const variasOpcoes = r => (r.opcoes?.length || 0) > 1;

/** Card do começo da trilha Premium: o que o Premium dá, a compra e o link para comparar as trilhas. */
function EntradaPremium({ auth, pass, comprando, aoComprar, aoComparar }) {
  const ativo = Boolean(pass?.premiumAtivo);
  return html`<div className=${`lc-entrada premium${ativo ? " ativo" : ""}`}>
    <span className="lc-entrada-selo"><${Icon} name=${ativo ? "shield" : "star"} /> Premium</span>
    <strong>${ativo ? "Premium ativo" : "Desbloqueie o Premium"}</strong>
    <small>${ativo ? "Prêmios lendários e missões extras liberados." : "Lendários garantidos e +700 mil XP em missões."}</small>
    ${ativo ? null : !pass ? html`<${AppLink} href=${buildLoginUrl("/passe")} className="lc-btn lc-btn-primary">Entrar<//>`
      : auth.compraPremium ? html`<button type="button" className="lc-btn lc-btn-primary" disabled=${comprando} onClick=${aoComprar}>
          ${comprando ? "Abrindo…" : `Liberar · ${currency(pass.precoPremium)}`}</button>`
      : html`<em>Em breve</em>`}
    <button type="button" className="lc-entrada-link" onClick=${aoComparar}>Comparar trilhas →</button>
  </div>`;
}

/** Card do começo da trilha gratuita: simples, com o link para ver as diferenças. */
function EntradaGratis({ aoComparar }) {
  return html`<div className="lc-entrada gratis">
    <span className="lc-entrada-selo">Grátis</span>
    <strong>Trilha gratuita</strong>
    <small>Missões todo dia e um prêmio lendário no último nível.</small>
    <button type="button" className="lc-entrada-link" onClick=${aoComparar}>Ver diferenças →</button>
  </div>`;
}

export function RewardTrail({ auth, overview, notifyGain }) {
  const { pass, levels } = overview;
  const [claimedItem, setClaimedItem] = useState(null);
  const [busy, setBusy] = useState(null);
  const [error, setError] = useState("");
  const [erroEscolha, setErroEscolha] = useState("");
  const [justClaimed, setJustClaimed] = useState(null);
  const [escolha, setEscolha] = useState(null);
  const [Comparacao, setComparacao] = useState(null);
  const comparar = () => import("./passe-premium.js").then(m => setComparacao(() => m.ComparacaoPasse));
  // Endereço antigo /passe/premium chega como /passe?comparar=1 e abre a janela.
  useEffect(() => {
    const url = new URL(window.location.href);
    if (!url.searchParams.has("comparar")) return;
    // Tira o parâmetro: se a trilha montar de novo (ao carregar o passe), a janela já fechada não reabre.
    url.searchParams.delete("comparar");
    window.history.replaceState(window.history.state, "", url.pathname + url.search + url.hash);
    comparar();
  }, []);
  const track = useRef(null);
  const centered = useRef(false);
  const ultimo = levels?.length ? Math.max(...levels.map(r => r.nivel)) : null;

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

  async function claim(reward, produtoId = null) {
    if (busy !== null || !reward.disponivelParaResgate) return false;
    setBusy(reward.recompensaId);
    setError("");
    setErroEscolha("");
    try {
      const result = await claimPassReward(reward.recompensaId, produtoId
        || (reward.opcoes?.length === 1 ? reward.opcoes[0].produtoId : null));
      setClaimedItem(result.itemBauId);
      setJustClaimed(reward.recompensaId);
      window.setTimeout(() => setJustClaimed(null), 1600);
      notifyGain("Recompensa recebida", result.titulo, "prize");
      overview.updatePass(current => ({ ...current, niveis: current.niveis.map(item =>
        item.recompensaId === reward.recompensaId ? { ...item, resgatado: true, disponivelParaResgate: false } : item) }));
      return true;
    } catch (failure) {
      if (failure.code === "AUTH_REQUIRED") requireLogin();
      else (produtoId ? setErroEscolha : setError)(failure.message || "Não foi possível atualizar o passe.");
      return false;
    } finally {
      setBusy(null);
    }
  }

  async function comprar() {
    if (busy !== null) return;
    setBusy("premium");
    setError("");
    try { await comprarPremium(); } catch (failure) {
      setError(failure.message || "Não foi possível iniciar a compra do passe.");
      setBusy(null);
    }
  }

  const disponivel = r => r.disponivelParaResgate && !r.resgatado;
  const motivo = r => r.premium && !pass?.premiumAtivo ? "Libera com o Premium, ao chegar no nível " + r.nivel + "."
    : r.resgatado ? "Prêmio já recebido." : `Libera no nível ${r.nivel} (${pontos(r.xpNecessario)} XP no total).`;
  // Várias opções: abre a janela; uma só: recebe direto.
  const acionar = r => variasOpcoes(r) || !disponivel(r) ? setEscolha(r) : claim(r);
  const rotulo = r => busy === r.recompensaId ? "Recebendo…" : r.resgatado ? "Recebido"
    : disponivel(r) ? variasOpcoes(r) ? "Escolher" : "Receber" : "Bloqueado";

  // "Requer X XP" no próximo prêmio que o cliente pode liberar (sem Premium, a trilha Premium não conta).
  const proximoNivel = levels?.filter(r => !r.desbloqueado && (pass?.premiumAtivo || !r.premium))
    .reduce((menor, r) => Math.min(menor, r.nivel), Infinity);

  const rewardCell = (reward, premium) => {
    if (!reward || reward.premium !== premium) return html`<div className=${`lc-rail-reward ${premium ? "premium" : "free"} empty`} aria-hidden="true"></div>`;
    const available = disponivel(reward);
    const blockedReason = premium && !pass?.premiumAtivo ? "Requer Premium" : `Requer ${pontos(reward.xpNecessario)} XP`;
    // "Requer X XP" só no próximo nível a liberar; ele anda conforme a pessoa sobe.
    const mostraRequisito = !(premium && !pass?.premiumAtivo) && reward.nivel === proximoNivel;
    const estado = reward.resgatado ? "resgatado" : available ? "disponivel" : "bloqueado";
    return html`<div className=${`lc-rail-reward ${premium ? "premium" : "free"} ${available ? "available" : ""}`}
      data-destaque=${reward.destaque || "comum"} data-estado=${estado}>
      ${justClaimed === reward.recompensaId && !calmo() ? html`<span className="lc-explosao" aria-hidden="true">
        ${[0, 1, 2, 3, 4, 5, 6, 7, 8, 9].map(i => html`<i key=${i} style=${{ "--r": `${i * 36}deg` }}></i>`)}</span>` : null}
      <span className="lc-rail-arte">${reward.etiqueta ? html`<${EtiquetaRaridade} destaque=${reward.destaque} />` : null}
        <img src=${arteDe(reward)} alt="" loading="lazy" decoding="async" />
        ${reward.destaque === "lendario" ? html`<${BotaoVerDePerto} olho titulo=${reward.titulo} angulos=${reward.angulos} arte=${arteDe(reward)} />` : null}</span>
      <span className="lc-rail-tipo">${reward.tipoDigital === "Fisico" ? "Físico" : reward.tipoDigital || "Recompensa"}</span>
      <strong title=${reward.descricao}>${reward.titulo}</strong>
      ${variasOpcoes(reward) && !reward.resgatado ? html`<button type="button" className="lc-rail-opcoes"
        onClick=${() => setEscolha(reward)}>Ver ${reward.opcoes.length} opções</button>` : null}
      <button type="button" className=${`lc-reward-state ${available ? "available" : reward.resgatado ? "received" : "locked"}`}
        disabled=${!available || busy !== null}
        aria-label=${`${rotulo(reward)} · nível ${reward.nivel} · ${reward.titulo}${!available && !reward.resgatado ? ` · ${blockedReason}` : ""}`}
        onClick=${() => acionar(reward)}>${rotulo(reward)}</button>
      ${!available && !reward.resgatado && mostraRequisito ? html`<small className="lc-rail-requer">${blockedReason}</small>` : null}
    </div>`;
  };

  // Último nível, fixo à direita: baú aberto com as opções do prêmio.
  const celulaFinal = (reward, premium) => {
    if (!reward) return html`<div className=${`lc-final-celula ${premium ? "premium" : "free"} vazia`} aria-hidden="true"></div>`;
    const fotos = reward.opcoes?.length ? reward.opcoes.map(o => o.imagemUrl || ARTE.fisico) : [arteDe(reward)];
    const available = disponivel(reward);
    return html`<div className=${`lc-final-celula ${premium ? "premium" : "free"}`} data-estado=${reward.resgatado ? "resgatado" : available ? "disponivel" : "bloqueado"}>
      ${premium ? html`<${BauDourado} minis=${fotos} />` : html`<${BauMadeiraAberta} minis=${fotos} />`}
      <span className="lc-final-tipo">Lendário · ${premium ? "Premium" : "Grátis"}</span>
      <strong title=${reward.descricao}>${reward.titulo}</strong>
      <button type="button" className=${`lc-reward-state ${available ? "available" : reward.resgatado ? "received" : "locked"}`}
        disabled=${busy !== null || reward.resgatado}
        aria-label=${`${available ? rotulo(reward) : reward.resgatado ? "Recebido" : "Ver prêmios"} · nível ${reward.nivel} · ${reward.titulo}`}
        onClick=${() => acionar(reward)}>${available || reward.resgatado ? rotulo(reward) : variasOpcoes(reward) ? `Ver ${reward.opcoes.length} opções` : "Ver prêmio"}</button>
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
        disabled=${busy !== null} onClick=${comprar}>Liberar Premium</button>` : null}
  </div>`;
  const prontos = (levels || []).filter(disponivel).length;

  return html`<section id="trilha-do-passe" className="lc-level-trail lc-page" aria-labelledby="level-trail-title">
      <div className="lc-cartaz">
        <span className="lc-cartaz-corda esquerda" aria-hidden="true"></span><span className="lc-cartaz-corda direita" aria-hidden="true"></span>
        <div className="lc-cartaz-placa">
          <h2 id="level-trail-title">Trilha de recompensas</h2>
          <p>Os prêmios de cada trilha liberam conforme você alcança os níveis.</p>
        </div>
      </div>
      ${claimedItem ? html`<div className="lc-form-notice" role="status">Prêmio guardado no Baú.
        <${AppLink} href=${`/conta/bau/${claimedItem}/entrega`}>Receber agora →<//>
        <${AppLink} href="/conta/beneficios">Ver Baú<//></div>` : null}
      ${error || overview.error ? html`<p className="lc-form-notice error" role="alert">${error || overview.error}</p>` : null}
      ${!levels ? !overview.error ? html`<p role="status" className="lc-rail-carregando">Carregando temporada…</p>` : null : html`
      ${pass?.premiumAtivo ? premiumAccess : null}
      <div className="lc-rail-toolbar">
        <span>Deslize a trilha para explorar os níveis.</span>
        ${prontos ? html`<button type="button" className="lc-btn lc-btn-primary lc-rail-pegar"
          onClick=${() => {
            const primeiro = track.current?.closest(".lc-rail")?.querySelector(".lc-rail-reward.available, .lc-final-celula[data-estado='disponivel']");
            primeiro?.scrollIntoView({ block: "nearest", inline: "center", behavior: calmo() ? "instant" : "smooth" });
            primeiro?.querySelector("button.lc-reward-state")?.focus({ preventScroll: true });
          }}>Pegar ${prontos === 1 ? "prêmio liberado" : `${prontos} prêmios liberados`}</button>` : null}
        <div>
          <button type="button" className="lc-btn lc-btn-ghost" aria-label="Níveis anteriores" onClick=${() => moveCarousel(track.current, -1)}>←</button>
          <button type="button" className="lc-btn lc-btn-ghost" aria-label="Próximos níveis" onClick=${() => moveCarousel(track.current, 1)}>→</button>
        </div>
      </div>
      <div className=${`lc-rail lc-rail-com-final ${pass?.premiumAtivo ? "" : "lc-rail-locked"}`}>
        ${!pass?.premiumAtivo ? html`<div className="lc-premium-overlay">${premiumAccess}</div>` : null}
        <div className="lc-rail-labels lc-rail-entradas">
          <${EntradaPremium} auth=${auth} pass=${pass} comprando=${busy === "premium"} aoComprar=${comprar} aoComparar=${comparar} />
          <span aria-hidden="true">Nível</span>
          <${EntradaGratis} aoComparar=${comparar} />
        </div>
        <div className="lc-rail-track" ref=${track} tabIndex="0" role="region" aria-label="Níveis e recompensas do passe">
          ${[...new Set(levels.map(r => r.nivel))].filter(nivel => nivel !== ultimo).map(nivel => html`
            <div className=${`lc-rail-level ${levels.some(r => r.nivel === nivel && r.desbloqueado) ? "unlocked" : ""}${nivel === pass?.nivelAtual ? " atual" : ""}`} key=${nivel} aria-label=${`Nível ${nivel}`}
              style=${{ "--fill": `${levels.find(r => r.nivel === nivel)?.progressoPercentual ?? 0}%` }}>
              ${rewardCell(levels.find(r => r.nivel === nivel && r.premium), true)}
              <span className="lc-rail-node" aria-current=${nivel === pass?.nivelAtual ? "step" : undefined}>${nivel}</span>
              ${rewardCell(levels.find(r => r.nivel === nivel && !r.premium), false)}
              ${nivel === pass?.nivelAtual ? html`<small className="lc-rail-voce" aria-hidden="true">Você está aqui</small>` : null}
            </div>`)}
        </div>
        <div className=${`lc-rail-final${levels.some(r => r.nivel === ultimo && r.desbloqueado) ? " unlocked" : ""}`} aria-label=${`Nível ${ultimo}, o último`}>
          ${celulaFinal(levels.find(r => r.nivel === ultimo && r.premium), true)}
          <span className="lc-rail-node final" aria-current=${ultimo === pass?.nivelAtual ? "step" : undefined}><${Icon} name="star" />${ultimo}</span>
          ${celulaFinal(levels.find(r => r.nivel === ultimo && !r.premium), false)}
        </div>
      </div>
      `}
      ${pass && !pass.premiumAtivo ? html`<p className="lc-pass-footnote"><small>XP de compras conta na temporada do mês em que o pagamento é aprovado.</small></p>` : null}
      ${escolha ? html`<${EscolhaPremio} reward=${escolha} podeResgatar=${disponivel(escolha)} motivo=${motivo(escolha)}
        ocupado=${busy === escolha.recompensaId} erro=${erroEscolha}
        aoConfirmar=${async produtoId => { if (await claim(escolha, produtoId)) setEscolha(null); }}
        aoFechar=${() => { setEscolha(null); setErroEscolha(""); }} />` : null}
    ${Comparacao ? html`<${Comparacao} auth=${auth} overview=${overview} aoFechar=${() => setComparacao(null)} />` : null}
  </section>`;
}
