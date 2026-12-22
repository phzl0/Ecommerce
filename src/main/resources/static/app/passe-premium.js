/**
 * Comparação Gratuito × Premium do PassLevel (etapa 5 de 22/12/2026): janela aberta pelos cards do começo da
 * trilha (a página /passe/premium saiu; o endereço antigo abre a trilha com esta janela). Os números vêm da trilha
 * e das missões da temporada. "O que muda" em cartões claros, com as moedas da loja (D, P e S: nomes e valores de
 * exemplo, a definir) e as fotos dos lendários físicos. Animação leve: entrada da janela e dos cartões, só
 * transform/opacity, parada com movimento reduzido. Estilos em passe-premium.css.
 */
import React, { useEffect, useRef, useState } from "./vendor/react-bundle.js";
import { buildLoginUrl, currency, html, pontos } from "./common.js";
import { Icon } from "./experience.js";
import { ARTE } from "./jogo.js";
import { BauDourado, BauMadeiraAberta } from "./passe-arte.js";
import { comprarPremium } from "./passe-dados.js";

const arteDe = r => r.imagemUrl || ARTE[r.categoria] || ARTE.digital;
const limpo = nome => (nome || "").replace(/ · demonstração$/i, "");

/** Moeda da loja (exemplo): disco com a letra. Cores em --lc-moeda-* (level-brand.css). */
export function Moeda({ letra }) {
  return html`<svg className="lc-moeda" data-moeda=${letra} viewBox="0 0 40 40" aria-hidden="true">
    <circle cx="20" cy="20" r="18" className="lc-moeda-borda" />
    <circle cx="20" cy="20" r="13.5" className="lc-moeda-face" />
    <text x="20" y="25.5" textAnchor="middle">${letra}</text>
  </svg>`;
}

const MOEDAS = [["D", "Moeda D"], ["P", "Moeda P"], ["S", "Moeda S"]];

function Cartao({ icone, titulo, gratis, premium, i }) {
  const celula = v => v === true ? html`<${Icon} name="check" />` : v === false ? html`<span aria-label="Não tem">—</span>` : v;
  return html`<li className="lc-cmp-cartao" style=${{ "--i": i }}>
    <span className="lc-cmp-icone" aria-hidden="true"><${Icon} name=${icone} /></span>
    <strong>${titulo}</strong>
    <dl>
      <div><dt>Gratuito</dt><dd>${celula(gratis)}</dd></div>
      <div className="premium"><dt>Premium</dt><dd>${celula(premium)}</dd></div>
    </dl>
  </li>`;
}

export function ComparacaoPasse({ auth, overview, aoFechar }) {
  const dialogo = useRef(null);
  const { pass, levels } = overview;
  const [comprando, setComprando] = useState(false);
  const [erro, setErro] = useState("");
  useEffect(() => {
    const d = dialogo.current;
    if (d && !d.open) d.showModal();
    return () => { if (d?.open) d.close(); };
  }, []);
  const fechar = () => dialogo.current?.close();
  const lista = levels || [];
  const gratis = lista.filter(r => !r.premium);
  const premium = lista.filter(r => r.premium);
  const lendarios = tipo => tipo.filter(r => r.destaque === "lendario");
  const fisicos = lendarios(lista).filter(r => r.categoria === "fisico" || r.tipoDigital === "Fisico")
    .sort((a, b) => b.premium - a.premium || a.nivel - b.nivel).slice(0, 6);
  const missoes = pass ? [...pass.missoesDiarias, ...pass.missoesSemanais, ...pass.missoesMensais] : [];
  const missoesPremium = missoes.filter(m => m.premium);
  const xpPremium = missoesPremium.reduce((soma, m) => soma + m.xpRecompensa, 0);
  const ativo = Boolean(pass?.premiumAtivo);

  async function comprar() {
    if (!auth.authenticated) { window.location.assign(buildLoginUrl("/passe")); return; }
    setComprando(true); setErro("");
    try { await comprarPremium(); } catch (falha) { setErro(falha.message || "Não foi possível iniciar a compra."); setComprando(false); }
  }
  const botao = ativo ? html`<span className="lc-pp-ativo"><${Icon} name="shield" /> Premium ativo nesta temporada</span>`
    : auth.ready && auth.authenticated && !auth.compraPremium ? html`<span className="lc-pp-ativo">O Premium abre em breve.</span>`
    : html`<button type="button" className="lc-btn lc-btn-primary lc-pp-comprar" disabled=${comprando} onClick=${comprar}>
      ${comprando ? "Abrindo…" : auth.authenticated ? `Liberar Premium${pass?.precoPremium ? ` · ${currency(pass.precoPremium)}` : ""}` : "Entrar e liberar Premium"}</button>`;

  return React.createPortal(html`<dialog className="lc-dialog lc-comparacao" ref=${dialogo} aria-labelledby="lc-cmp-titulo"
    onClose=${aoFechar} onClick=${event => { if (event.target === dialogo.current) fechar(); }}>
    <div className="lc-jogo-painel lc-cmp-jogo">
    <header className="lc-cmp-topo">
      <div><span className="lc-eyebrow">PASSLEVEL</span><h2 id="lc-cmp-titulo">Gratuito ou Premium?</h2>
        <p>Compare as duas trilhas e escolha como jogar a temporada.</p></div>
      <button type="button" className="lc-escolha-fechar" aria-label="Fechar" onClick=${fechar}>×</button>
    </header>

    <div className="lc-pp-cartas">
      <article className="lc-pp-carta gratis">
        <span className="lc-pp-selo">Grátis</span>
        <${BauMadeiraAberta} minis=${lendarios(gratis).slice(0, 3).map(arteDe)} />
        <h3>Trilha gratuita</h3>
        <p className="lc-pp-preco">R$ 0</p>
        <ul>
          <li><${Icon} name="check" /> ${gratis.length || "Vários"} prêmios na temporada</li>
          <li><${Icon} name="check" /> Missões todo dia</li>
          <li><${Icon} name="check" /> Prêmio lendário no último nível</li>
        </ul>
        <small>Já está ativa na sua conta.</small>
      </article>
      <article className=${`lc-pp-carta premium${ativo ? " ativo" : ""}`}>
        <span className="lc-pp-brilho" aria-hidden="true"></span>
        <span className="lc-pp-particulas" aria-hidden="true">${[0, 1, 2, 3, 4, 5].map(i => html`<i key=${i} style=${{ "--i": i }}></i>`)}</span>
        <span className="lc-pp-selo">Premium</span>
        <${BauDourado} minis=${lendarios(premium).sort((a, b) => a.nivel - b.nivel).slice(0, 3).map(arteDe)} />
        <h3>Trilha Premium</h3>
        <p className="lc-pp-preco">${pass?.precoPremium ? currency(pass.precoPremium) : "Por temporada"}</p>
        <ul>
          <li><${Icon} name="check" /> Tudo do gratuito e mais ${premium.length || "vários"} prêmios</li>
          <li><${Icon} name="check" /> ${lendarios(premium).length || "Vários"} prêmios lendários</li>
          <li><${Icon} name="check" /> ${missoesPremium.length ? `${missoesPremium.length} missões extras com ${pontos(xpPremium)} XP` : "Missões extras exclusivas"}</li>
          <li><${Icon} name="check" /> Lendário físico garantido ao comprar</li>
        </ul>
        ${botao}
      </article>
    </div>
    </div>

    <section className="lc-cmp-muda lc-claro" aria-labelledby="lc-cmp-muda">
      <h3 id="lc-cmp-muda">O que muda</h3>
      <ul className="lc-cmp-cartoes">
        <${Cartao} i=${0} icone="gift" titulo="Prêmios da trilha" gratis=${`${gratis.length} prêmios`} premium=${`+${premium.length} prêmios`} />
        <${Cartao} i=${1} icone="star" titulo="Prêmios lendários" gratis=${`${lendarios(gratis).length}`} premium=${`+${lendarios(premium).length}`} />
        <${Cartao} i=${2} icone="bolt" titulo="Missões Premium" gratis=${false}
          premium=${missoesPremium.length ? `${missoesPremium.length} · ${pontos(xpPremium)} XP` : "Exclusivas"} />
        <${Cartao} i=${3} icone="box" titulo="Lendário físico ao comprar" gratis=${false} premium=${true} />
        <${Cartao} i=${4} icone="check" titulo="Missões do dia, da semana e do mês" gratis=${true} premium=${true} />
        <${Cartao} i=${5} icone="cart" titulo="XP das compras" gratis=${true} premium=${true} />
        <li className="lc-cmp-cartao lc-cmp-moedas" style=${{ "--i": 6 }}>
          <strong>Moedas da loja <em className="lc-cmp-exemplo">exemplo</em></strong>
          <ul>${MOEDAS.map(([letra, nome]) => html`<li key=${letra}><${Moeda} letra=${letra} /><span>${nome}</span>
            <span className="lc-cmp-barras" role="img" aria-label=${`${nome}: o Premium rende muito mais que o gratuito`}>
              <i className="gratis"></i><i className="premium"></i></span></li>`)}</ul>
          <small><span className="lc-cmp-legenda gratis">Gratuito</span> <span className="lc-cmp-legenda premium">Premium</span>
            No Premium você ganha muito mais moedas. Nomes e valores ainda serão definidos.</small>
        </li>
      </ul>

      ${fisicos.length ? html`<div className="lc-cmp-fisicos">
        <h3>Lendários físicos da temporada</h3>
        <ul>${fisicos.map((r, i) => html`<li key=${r.recompensaId} style=${{ "--i": i }}>
          <span className="lc-cmp-foto"><img src=${arteDe(r)} alt="" loading="lazy" decoding="async" /></span>
          <small>${r.premium ? "Premium" : "Grátis"} · nível ${r.nivel}</small><strong>${limpo(r.titulo)}</strong></li>`)}</ul>
      </div>` : null}
      <p className="lc-pp-nota"><small>O Premium vale para a temporada do mês. O XP é o mesmo nas duas trilhas: o Premium libera os prêmios e as missões extras.</small></p>
    </section>

    ${erro || overview.error ? html`<p className="lc-form-notice error" role="alert">${erro || overview.error}</p>` : null}
    <div className="lc-pp-final">${botao}<button type="button" className="lc-btn lc-btn-ghost" onClick=${fechar}>Ver a trilha</button></div>
  </dialog>`, document.body);
}
