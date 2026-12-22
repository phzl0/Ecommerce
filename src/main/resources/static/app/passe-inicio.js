/** PassLevel na página inicial (etapa 4 do passe e marca): painel preto com hexágonos, a foto do jogador com o VIP
 * atual, nível e XP, prêmios prontos e o lendário do Premium com brilho (compra ou "chegue ao nível 30").
 * A trilha inteira fica em /passe (passe.js). Animações só de transform/opacity, desligadas com movimento reduzido. */
import { useEffect, useState } from "./vendor/react-bundle.js";
import { AppLink, buildLoginUrl, currency, getJson, html, requireLogin, pontos } from "./common.js";
import { ARTE, EtiquetaRaridade, ProgressoNivel } from "./jogo.js";
import { Avatar } from "./cabecalho.js";
import { Icon } from "./experience.js";
import { claimPassReward, comprarPremium, lendarioPremium, tempoRestante, usePassOverview } from "./passe-dados.js";

const arte = r => r.imagemUrl || ARTE[r.categoria] || ARTE.digital;
const nomes = r => (r.opcoes || []).map(o => o.nome.replace(/ · demonstração$/, ""));

/** "A", "A e B", "A, B e C". */
function lista(itens) {
  return itens.length < 2 ? itens[0] || "" : `${itens.slice(0, -1).join(", ")} e ${itens[itens.length - 1]}`;
}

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

/** "R$ 1 = 5.000 XP": quanto cada real de compra aprovada rende no passe (o mesmo número do servidor). */
export const XP_POR_REAL = 5000;
function XpPorReal() {
  return html`<${AppLink} href="/catalogo" className="lc-pl-xpreal" aria-label=${`Cada R$ 1 em compras rende ${pontos(XP_POR_REAL)} XP`}>
    <span className="lc-pl-moeda" aria-hidden="true">R$1</span>
    <span><strong>= ${pontos(XP_POR_REAL)} XP</strong><small>em cada compra aprovada</small></span>
  <//>`;
}

/** Card do lendário do Premium: compra (sem Premium) ou meta do último nível (com Premium). */
function CardLendario({ auth, pass, levels }) {
  const [comprando, setComprando] = useState(false);
  const [erro, setErro] = useState("");
  const alvo = lendarioPremium(pass?.niveis || levels, pass);
  if (!alvo) return null;
  const r = alvo.premio;
  const opcoes = nomes(r);
  let titulo, texto, nota;
  if (alvo.ativo) {
    titulo = r.resgatado ? "Prêmio lendário no Baú" : `Chegue ao nível ${r.nivel}`;
    texto = r.resgatado ? r.titulo : opcoes.length > 1 ? `e escolha entre ${lista(opcoes)}` : `e ganhe ${opcoes[0] || r.titulo}`;
  } else {
    titulo = "Recompensa ao adquirir o passe";
    texto = opcoes.length > 1 ? `Escolha entre ${lista(opcoes)}` : opcoes[0] || r.titulo;
    nota = alvo.garantido ? "Já é seu ao comprar o Premium." : `No nível ${r.nivel} da trilha Premium.`;
  }

  async function comprar() {
    if (!auth.authenticated) { requireLogin(); return; }
    setComprando(true);
    setErro("");
    try { await comprarPremium(); } catch (falha) {
      setErro(falha.message || "Não foi possível iniciar a compra do passe.");
      setComprando(false);
    }
  }

  return html`<div className="lc-pl-lendario" data-ativo=${alvo.ativo ? "true" : "false"}>
    <span className="lc-pl-moldura" aria-hidden="true"></span>
    <span className="lc-pl-fita" aria-hidden="true"><${Icon} name="star" /> ${alvo.ativo ? "Premium ativo" : "Passe Premium"}</span>
    <span className="lc-pl-brilhos" aria-hidden="true"><i></i><i></i><i></i><i></i></span>
    <span className="lc-pl-lendario-arte"><span className="lc-pl-raios" aria-hidden="true"></span><${EtiquetaRaridade} destaque="lendario" />
      <img src=${arte(r)} alt="" loading="lazy" decoding="async" onError=${e => { e.currentTarget.src = ARTE.fisico || ARTE.digital; }} /></span>
    <span className="lc-pl-lendario-texto">
      <small>${titulo}</small>
      <strong>${texto}</strong>
      ${nota ? html`<em>${nota}</em>` : null}
      ${alvo.ativo ? null : html`<ul className="lc-pl-vantagens"><li>Lendários garantidos</li><li>+5 missões Premium</li></ul>`}
      ${alvo.ativo ? html`<${AppLink} href="/passe#trilha-do-passe" className="lc-pl-cta secundario">Ver a trilha<//>`
        : !auth.compraPremium ? html`<em>O Passe Premium abre em breve.</em>`
        : html`<button type="button" className="lc-pl-cta" disabled=${comprando} onClick=${comprar}>
            ${comprando ? "Abrindo pagamento…" : pass?.precoPremium ? `Liberar Premium · ${currency(pass.precoPremium)}` : "Entrar e liberar Premium"}</button>`}
      ${erro ? html`<em role="alert">${erro}</em>` : null}
    </span>
  </div>`;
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
            <${XpPorReal} />
            <${AppLink} href=${buildLoginUrl("/")} className="lc-pl-cta">Entrar e começar<//></div>
          <${CardLendario} auth=${auth} pass=${null} levels=${overview.levels} />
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
          <${XpPorReal} />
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
          ${erro ? html`<p className="lc-form-notice error" role="alert">${erro}</p>` : null}
        </div>
        <${CardLendario} auth=${auth} pass=${pass} levels=${pass.niveis} />
      </div>
    </div>
  </section>`;
}
