/** PassLevel na página inicial (etapa 4 do passe e marca): painel preto com hexágonos, a foto do jogador com o VIP
 * atual, nível e XP, prêmios prontos e, à direita, o mini mapa do progresso (passe-minimapa.js; antes, o card do
 * lendário do Premium), com a compra do Premium para quem não tem. Embaixo dos prêmios, o evento da semana (ao vivo
 * ou o próximo), lido da própria página (meta lc-evento), para o bloco sair pronto, sem a tela pular.
 * A trilha inteira fica em /passe (passe.js). Animações só de transform/opacity, desligadas com movimento reduzido. */
import { useEffect, useState } from "./vendor/react-bundle.js";
import { AppLink, buildLoginUrl, currency, getJson, html, requireLogin, pontos } from "./common.js";
import { ARTE, ProgressoNivel, eventoDaPagina, tempoAte } from "./jogo.js";
import { Avatar } from "./cabecalho.js";
import { Icon } from "./experience.js";
import { XP_POR_REAL, claimPassReward, tempoRestante, usePassOverview } from "./passe-dados.js";
import { MiniMapa } from "./passe-minimapa.js";

const arte = r => r.imagemUrl || ARTE[r.categoria] || ARTE.digital;

function useVip(auth) {
  const [vip, setVip] = useState(null);
  useEffect(() => {
    if (!auth.authenticated) return undefined;
    let ativo = true;
    getJson("/api/account/vip/resumo").then(v => { if (ativo) setVip(v); }).catch(() => {});
    return () => { ativo = false; };
  }, [auth.authenticated, auth.id]);
  return vip;
}

/** Foto (ou inicial) num anel hexagonal que gira devagar. */
function Jogador({ auth, vip }) {
  return html`<div className="lc-pl-jogador">
    <span className="lc-pl-avatar">
      <svg className="lc-pl-anel" viewBox="0 0 100 100" aria-hidden="true"><path d="M50 3 91 26.5v47L50 97 9 73.5v-47z" /></svg>
      <${Avatar} auth=${auth} className="lc-pl-foto" />
    </span>
    <span className="lc-pl-quem"><strong>${auth.authenticated ? auth.nome.split(" ")[0] : "Jogador"}</strong>
      ${vip ? html`<${AppLink} href="/conta/vip" className="lc-pl-vip" data-selo=${vip.selo || ""}>VIP ${vip.numero}<//>`
        : auth.authenticated ? html`<span className="lc-pl-vip">VIP</span>` : null}</span>
  </div>`;
}

/** Quanto a compra rende, em frase com um exemplo (no lugar da moeda "R$ 1", etapa 6 de 22/12/2026).
 *  XP_POR_REAL fica em passe-dados.js (o mesmo número do servidor, PasseService.xpDaCompra). */
const EXEMPLO_REAIS = 50;
function XpDaCompra() {
  return html`<${AppLink} href="/catalogo" className="lc-pl-xpcompra">
    <${Icon} name="cart" />
    <span><strong>Compras também sobem o passe</strong>
      <small>Uma compra de ${currency(EXEMPLO_REAIS)} rende ${pontos(EXEMPLO_REAIS * XP_POR_REAL)} XP: são ${pontos(XP_POR_REAL)} XP por real, depois do pagamento aprovado.</small></span>
  <//>`;
}

/** Evento que está rolando (ou o próximo, até 48 h antes), com chama e brilho; leva à página de eventos. */
function EventoDoPasse() {
  const [evento] = useState(eventoDaPagina);
  const agora = Date.now();
  const valido = evento != null && new Date(evento.fim) > agora;
  const aoVivo = valido && new Date(evento.inicio) <= agora;
  const tempo = valido ? tempoAte(aoVivo ? evento.fim : evento.inicio, agora)?.texto : null;
  return html`<${AppLink} href="/eventos" className="lc-pl-evento" data-vivo=${aoVivo ? "sim" : null}>
    <span className="lc-pl-evento-icone" aria-hidden="true"><${Icon} name="flame" /></span>
    <span className="lc-pl-evento-texto">
      <small>${aoVivo ? html`<i aria-hidden="true"></i>Evento ao vivo` : valido ? "Evento em breve" : "Eventos da semana"}</small>
      <strong>${valido ? evento.titulo : "Um evento novo toda semana"}</strong>
      <em>${aoVivo ? `Termina em ${tempo}` : valido ? `Começa em ${tempo}` : "Compre no período e ganhe XP extra"}</em>
    </span>
    ${valido && evento.multiplicador > 1 ? html`<b className="lc-pl-evento-mult">${evento.multiplicador}×<small>XP</small></b>` : null}
    <span className="lc-pl-evento-brilho" aria-hidden="true"></span>
  <//>`;
}

export function PasseInicio({ auth, notifyGain }) {
  const overview = usePassOverview(auth);
  const vip = useVip(auth);
  const [ocupado, setOcupado] = useState(null);
  const [erro, setErro] = useState("");
  const pass = overview.pass;
  const cabecalho = html`<header className="lc-pl-topo"><h2><span>Pass</span>Level</h2>
    <${AppLink} href="/passe" className="lc-pl-link">${auth.authenticated ? "Ver passe completo" : "Conhecer o passe"} →<//></header>`;

  // Sem conta: convite com o lendário do Premium.
  if (auth.ready && !auth.authenticated) {
    return html`<section className="lc-section lc-passe-inicio" aria-label="PassLevel">
      <div className="lc-pl-painel lc-jogo-painel">${cabecalho}
        <div className="lc-pl-grade convite">
          <div className="lc-pl-coluna"><${Jogador} auth=${auth} vip=${null} />
            <p>Compre, cumpra missões e suba de nível: cada nível libera um prêmio.</p>
            <${XpDaCompra} />
            <${AppLink} href=${buildLoginUrl("/")} className="lc-pl-cta">Entrar e começar<//></div>
          <${MiniMapa} auth=${auth} pass=${null} levels=${overview.levels} />
        </div></div>
    </section>`;
  }

  // Carregando: mesmo tamanho, para a página não pular.
  if (!pass) return html`<section className="lc-section lc-passe-inicio" aria-label="PassLevel" aria-busy="true">
    <div className="lc-pl-painel lc-jogo-painel">${cabecalho}<div className=${`lc-pl-grade lc-pl-reserva${auth.ready ? "" : document.querySelector('meta[name="lc-sessao"]') ? "" : " convite"}`}></div></div></section>`;


  const prontos = pass.niveis.filter(r => r.disponivelParaResgate && !r.resgatado).sort((a, b) => a.nivel - b.nivel);
  const proximo = pass.niveis.filter(r => !r.desbloqueado && (!r.premium || pass.premiumAtivo)).sort((a, b) => a.nivel - b.nivel)[0];
  const fim = tempoRestante(pass.temporadaFim);

  async function receber(r) {
    setOcupado(r.recompensaId);
    setErro("");
    try {
      const resultado = await claimPassReward(r.recompensaId, r.opcoes?.length === 1 ? r.opcoes[0].produtoId : null);
      notifyGain("Recompensa recebida", resultado.titulo, "prize");
      overview.updatePass(atual => ({ ...atual, niveis: atual.niveis.map(item => item.recompensaId === r.recompensaId
        ? { ...item, resgatado: true, disponivelParaResgate: false } : item) }));
    } catch (falha) {
      if (falha.code === "AUTH_REQUIRED") requireLogin();
      else setErro(falha.message || "Não foi possível receber a recompensa.");
    } finally {
      setOcupado(null);
    }
  }

  return html`<section className="lc-section lc-passe-inicio" aria-label="PassLevel">
    <div className="lc-pl-painel lc-jogo-painel">${cabecalho}
      <div className="lc-pl-grade">
        <div className="lc-pl-coluna">
          <${Jogador} auth=${auth} vip=${vip} />
          <strong className="lc-pl-nivel">Nível ${pass.nivelAtual} de ${pass.totalNiveis} <span>· ${pontos(pass.xpTotal)} XP</span></strong>
          <${ProgressoNivel} pass=${pass} />
          ${fim ? html`<small className=${fim.urgente ? "urgente" : ""}>${pass.temporadaNome} termina em ${fim.texto}</small>` : null}
          <${XpDaCompra} />
        </div>
        <div className="lc-pl-coluna lc-pl-prontos">
          <h3>${prontos.length ? `Prontos para receber (${prontos.length})` : proximo ? "Próximo prêmio" : "Trilha completa"}</h3>
          ${prontos.length ? html`<ul>${prontos.slice(0, 3).map(r => html`<li key=${r.recompensaId}>
              <img src=${arte(r)} alt="" loading="lazy" decoding="async" />
              <span><small>Nível ${r.nivel}${r.premium ? " · Premium" : ""}</small><strong>${r.titulo}</strong></span>
              ${r.opcoes?.length > 1 ? html`<${AppLink} href="/passe#trilha-do-passe" className="lc-pl-receber">Escolher<//>`
                : html`<button type="button" className="lc-pl-receber" disabled=${ocupado !== null}
                  aria-label=${`Receber ${r.titulo}`} onClick=${() => receber(r)}>${ocupado === r.recompensaId ? "Recebendo…" : "Receber"}</button>`}
            </li>`)}</ul>
            ${prontos.length > 3 ? html`<${AppLink} href="/passe#trilha-do-passe" className="lc-pl-link">Ver os outros ${prontos.length - 3} →<//>` : null}`
          : proximo ? html`<ul><li><img src=${arte(proximo)} alt="" loading="lazy" decoding="async" />
              <span><small>Nível ${proximo.nivel}${proximo.premium ? " · Premium" : ""}</small><strong>${proximo.titulo}</strong></span>
</li></ul>
            <${AppLink} href="/passe/missoes" className="lc-pl-link">Ver missões de hoje →<//>`
          : html`<p>Todos os prêmios da temporada foram liberados.</p>`}
          <${EventoDoPasse} />
          ${erro ? html`<p className="lc-form-notice error" role="alert">${erro}</p>` : null}
        </div>
        <${MiniMapa} auth=${auth} pass=${pass} levels=${pass.niveis} />
      </div>
    </div>
  </section>`;
}
