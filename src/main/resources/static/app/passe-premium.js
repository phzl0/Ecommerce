/**
 * Comparação Gratuito × Premium do PassLevel: janela aberta pelos cards do começo da trilha (a página /passe/premium
 * saiu; o endereço antigo abre a trilha com esta janela). Desde 22/12/2026 a janela é toda escura: cada carta traz
 * os prêmios da sua trilha em miniatura e "O que muda" é uma tabela (XP, pontos VIP, recompensas e moedas). Os
 * números vêm da trilha, das missões e da configuração VIP da temporada; as moedas D, P e S são exemplo (nomes e
 * quantidades a definir). Animação leve: entrada da janela e das linhas, só transform/opacity, parada com movimento
 * reduzido. Estilos em passe-premium.css.
 */
import React, { useEffect, useRef, useState } from "./vendor/react-bundle.js";
import { buildLoginUrl, currency, html, pontos } from "./common.js";
import { Icon } from "./experience.js";
import { ARTE } from "./jogo.js";
import { XP_POR_REAL, comprarPremium } from "./passe-dados.js";

const arteDe = r => r.imagemUrl || ARTE[r.categoria] || ARTE.digital;
const limpo = nome => (nome || "").replace(/ · demonstração$/i, "");
const ORDEM = { lendario: 0, epico: 1, raro: 2, comum: 3 };
const RARIDADE = { lendario: "Lendário", epico: "Épico", raro: "Raro", comum: "Comum" };

/** Moeda da loja (exemplo): disco com a letra. Cores em --lc-moeda-* (level-brand.css). */
export function Moeda({ letra }) {
  return html`<svg className="lc-moeda" data-moeda=${letra} viewBox="0 0 40 40" aria-hidden="true">
    <circle cx="20" cy="20" r="18" className="lc-moeda-borda" />
    <circle cx="20" cy="20" r="13.5" className="lc-moeda-face" />
    <text x="20" y="25.5" textAnchor="middle">${letra}</text>
  </svg>`;
}

/** Moedas por temporada, só de exemplo (nomes e quantidades ainda serão definidos com o cliente). */
const MOEDAS = [["D", "Moeda D", 1000, 6000], ["P", "Moeda P", 0, 800], ["S", "Moeda S", 0, 250]];

/** Prêmios da trilha em miniatura, os mais raros primeiro. */
function Miniaturas({ premios, rotulo, max = 8 }) {
  const lista = [...premios].sort((a, b) => (ORDEM[a.destaque] ?? 3) - (ORDEM[b.destaque] ?? 3) || a.nivel - b.nivel);
  if (!lista.length) return null;
  return html`<div className="lc-pp-minis" aria-label=${rotulo}>
    <ul>${lista.slice(0, max).map((r, i) => html`<li key=${r.recompensaId} data-destaque=${r.destaque} style=${{ "--i": i }}
        title=${`${limpo(r.titulo)} · nível ${r.nivel}`}>
      <img src=${arteDe(r)} alt="" loading="lazy" decoding="async" />
      <span className="lc-pp-mini-nivel">${r.nivel}</span>
      <span className="lc-sr-only">${limpo(r.titulo)}, nível ${r.nivel}, ${RARIDADE[r.destaque] || "Comum"}</span>
    </li>`)}</ul>
    ${lista.length > max ? html`<small>+${lista.length - max} prêmios na trilha</small>` : null}
  </div>`;
}

const sim = html`<${Icon} name="check" /><span className="lc-sr-only">Sim</span>`;
const nao = html`<span className="lc-cmp-nao" aria-label="Não tem">—</span>`;

function Linha({ titulo, gratis, premium, nota, i }) {
  return html`<tr style=${{ "--i": i }}>
    <th scope="row">${titulo}${nota ? html`<small>${nota}</small>` : null}</th>
    <td>${gratis === true ? sim : gratis === false ? nao : gratis}</td>
    <td className="premium">${premium === true ? sim : premium === false ? nao : premium}</td>
  </tr>`;
}

function Grupo({ icone, titulo, exemplo }) {
  return html`<tr className="lc-cmp-grupo"><th colSpan="3" scope="colgroup"><${Icon} name=${icone} />${titulo}
    ${exemplo ? html`<em className="lc-cmp-exemplo">exemplo</em>` : null}</th></tr>`;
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
  const fisicos = tipo => lendarios(tipo).filter(r => r.categoria === "fisico");
  const soma = missoes => missoes.reduce((total, m) => total + m.xpRecompensa, 0);
  const deTodos = missoes => (missoes || []).filter(m => !m.premium);
  const extras = pass ? [...pass.missoesDiarias, ...pass.missoesSemanais, ...pass.missoesMensais].filter(m => m.premium) : [];
  const xpExtras = soma(extras);
  const vip = pass?.vip;
  const ativo = Boolean(pass?.premiumAtivo);

  async function comprar() {
    if (!auth.authenticated) { window.location.assign(buildLoginUrl("/passe")); return; }
    setComprando(true); setErro("");
    try { await comprarPremium(); } catch (falha) { setErro(falha.message || "Não foi possível iniciar a compra."); setComprando(false); }
  }
  const botao = ativo ? html`<span className="lc-pp-ativo"><${Icon} name="shield" /> Premium ativo nesta temporada</span>`
    : auth.ready && auth.authenticated && !auth.compraPremium ? html`<span className="lc-pp-ativo">O Premium abre em breve.</span>`
    : html`<button type="button" className="lc-pp-comprar" disabled=${comprando} onClick=${comprar}>
        <span className="lc-pp-comprar-brilho" aria-hidden="true"></span>
        <span className="lc-pp-comprar-icone" aria-hidden="true"><${Icon} name="star" /></span>
        <span className="lc-pp-comprar-texto"><strong>${comprando ? "Abrindo…" : auth.authenticated ? "Liberar Premium" : "Entrar e liberar Premium"}</strong>
          <small>Lendário físico garantido</small></span>
        ${pass?.precoPremium && !comprando ? html`<span className="lc-pp-comprar-preco">${currency(pass.precoPremium)}</span>` : null}
      </button>`;

  let i = 0;
  const linha = (props, chave = props.titulo) => html`<${Linha} key=${chave} i=${i++} ...${props} />`;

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
        <h3>Trilha gratuita</h3>
        <p className="lc-pp-preco">R$ 0</p>
        <${Miniaturas} premios=${gratis} rotulo="Prêmios da trilha gratuita" />
        <ul>
          <li><${Icon} name="check" /> ${gratis.length || "Vários"} prêmios na temporada</li>
          <li><${Icon} name="check" /> Missões todo dia</li>
          <li><${Icon} name="check" /> Prêmio lendário no último nível</li>
        </ul>
        <small>Já está ativa na sua conta.</small>
      </article>
      <article className=${`lc-pp-carta premium${ativo ? " ativo" : ""}`}>
        <span className="lc-pp-brilho" aria-hidden="true"></span>
        <span className="lc-pp-particulas" aria-hidden="true">${[0, 1, 2, 3, 4, 5].map(n => html`<i key=${n} style=${{ "--i": n }}></i>`)}</span>
        <span className="lc-pp-selo">Premium</span>
        <h3>Trilha Premium</h3>
        <p className="lc-pp-preco">${pass?.precoPremium ? currency(pass.precoPremium) : "Por temporada"}</p>
        <${Miniaturas} premios=${premium} rotulo="Prêmios da trilha Premium" />
        <ul>
          <li><${Icon} name="check" /> Tudo do gratuito e mais ${premium.length || "vários"} prêmios</li>
          <li><${Icon} name="check" /> ${lendarios(premium).length || "Vários"} prêmios lendários</li>
          <li><${Icon} name="check" /> ${extras.length ? `${extras.length} missões extras com ${pontos(xpExtras)} XP` : "Missões extras exclusivas"}</li>
        </ul>
        ${botao}
      </article>
    </div>

    <section className="lc-cmp-muda" aria-labelledby="lc-cmp-muda">
      <h3 id="lc-cmp-muda">O que muda</h3>
      <div className="lc-cmp-tabela-caixa">
      <table className="lc-cmp-tabela">
        <thead><tr><td></td><th scope="col">Gratuito</th><th scope="col" className="premium">Premium</th></tr></thead>
        <tbody>
          <${Grupo} icone="bolt" titulo="Ganhos de XP" />
          ${pass ? [
            linha({ titulo: "Missões do dia", gratis: `${pontos(soma(deTodos(pass.missoesDiarias)))} XP`, premium: `${pontos(soma(deTodos(pass.missoesDiarias)))} XP` }),
            linha({ titulo: "Missões da semana", gratis: `${pontos(soma(deTodos(pass.missoesSemanais)))} XP`, premium: `${pontos(soma(deTodos(pass.missoesSemanais)))} XP` }),
            linha({ titulo: "Missões do mês", gratis: `${pontos(soma(deTodos(pass.missoesMensais)))} XP`, premium: `${pontos(soma(deTodos(pass.missoesMensais)))} XP` }),
            linha({ titulo: "Missões extras Premium", gratis: false, premium: extras.length ? `+${pontos(xpExtras)} XP` : true,
              nota: extras.length ? `${extras.length} missões só do Premium` : null }),
          ] : linha({ titulo: "Missões do dia, da semana e do mês", gratis: true, premium: html`${sim} + extras` })}
          ${linha({ titulo: "Compras", gratis: `${pontos(XP_POR_REAL)} XP por real`, premium: `${pontos(XP_POR_REAL)} XP por real`, nota: "Depois do pagamento aprovado" })}

          <${Grupo} icone="shield" titulo="Pontos VIP" />
          ${vip ? [
            linha({ titulo: "Por missão concluída", gratis: `${pontos(vip.porMissao)} pontos`, premium: `${pontos(vip.porMissao)} pontos` }),
            linha({ titulo: "Missões extras Premium", gratis: false, premium: extras.length ? `+${pontos(extras.length * vip.porMissao)} pontos` : true }),
            linha({ titulo: "Bônus ao liberar o Premium", gratis: false, premium: `+${pontos(vip.bonusPremium)} pontos`,
              nota: vip.bonusPrimeiroPremium ? `+${pontos(vip.bonusPrimeiroPremium)} no primeiro Premium da conta` : null }),
          ] : [
            linha({ titulo: "Missões e compras", gratis: true, premium: true }),
            linha({ titulo: "Bônus ao liberar o Premium", gratis: false, premium: true }),
          ]}

          <${Grupo} icone="gift" titulo="Recompensas" />
          ${linha({ titulo: "Prêmios na trilha", gratis: `${gratis.length}`, premium: `${gratis.length + premium.length}` })}
          ${linha({ titulo: "Prêmios lendários", gratis: `${lendarios(gratis).length}`, premium: `${lendarios(gratis).length + lendarios(premium).length}` })}
          ${linha({ titulo: "Lendários físicos", gratis: `${fisicos(gratis).length}`, premium: `${fisicos(gratis).length + fisicos(premium).length}` })}
          ${linha({ titulo: "Lendário físico garantido ao comprar", gratis: false, premium: true })}

          <${Grupo} icone="tag" titulo="Moedas da loja" exemplo=${true} />
          ${MOEDAS.map(([letra, nome, livre, pago]) => linha({ titulo: html`<span className="lc-cmp-moeda"><${Moeda} letra=${letra} />${nome}</span>`,
            gratis: livre ? pontos(livre) : nao, premium: pontos(pago) }, letra))}
        </tbody>
      </table>
      </div>
      <p className="lc-pp-nota"><small>Moedas: nomes e quantidades de exemplo, ainda a definir. O Premium vale para a temporada do mês; o XP das compras é o mesmo nas duas trilhas.</small></p>
    </section>

    ${erro || overview.error ? html`<p className="lc-form-notice error" role="alert">${erro || overview.error}</p>` : null}
    <div className="lc-pp-final">${botao}<button type="button" className="lc-btn lc-btn-ghost" onClick=${fechar}>Ver a trilha</button></div>
    </div>
  </dialog>`, document.body);
}
