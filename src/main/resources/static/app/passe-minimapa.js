/**
 * Mini mapa do progresso no PassLevel da página inicial (etapa 6 de 22/12/2026), no lugar do card do lendário:
 * o caminho da temporada em onda, a parte já percorrida em verde, a foto do jogador no nível atual, os prêmios
 * lendários nos níveis em que ficam e um X no último, sobre fundo preto em degradê. Sem Premium, o botão de compra
 * fica embaixo. O mapa grande da página do passe saiu em 22/12/2026. SVG que se ajusta à largura; animação só de
 * transform/opacity (parada com movimento reduzido). Estilos em passe-inicio.css.
 */
import { useState } from "./vendor/react-bundle.js";
import { AppLink, currency, html, requireLogin } from "./common.js";
import { ARTE } from "./jogo.js";
import { Avatar } from "./cabecalho.js";
import { comprarPremium } from "./passe-dados.js";

const L = 320, A = 150, MARGEM = 36, MEIO = 84, ONDA = 30;
const ponto = (nivel, total) => {
  const t = total <= 1 ? 0 : (nivel - 1) / (total - 1);
  return { x: MARGEM + t * (L - MARGEM * 2), y: MEIO + Math.sin(t * Math.PI * 2.4) * ONDA };
};
const caminho = total => Array.from({ length: total }, (_, i) => ponto(i + 1, total))
  .map((p, i) => `${i ? "L" : "M"}${p.x.toFixed(1)} ${p.y.toFixed(1)}`).join(" ");
const arteDe = r => r.imagemUrl || ARTE[r.categoria] || ARTE.digital;
const pos = p => ({ left: `${(p.x / L) * 100}%`, top: `${(p.y / A) * 100}%` });

/** Um lendário por nível (Premium antes do gratuito). */
function lendarios(levels) {
  const porNivel = new Map();
  for (const r of levels || []) {
    if (r.destaque !== "lendario") continue;
    const atual = porNivel.get(r.nivel);
    if (!atual || (r.premium && !atual.premium)) porNivel.set(r.nivel, r);
  }
  return [...porNivel.values()].sort((a, b) => a.nivel - b.nivel);
}

export function MiniMapa({ auth, pass, levels }) {
  const [comprando, setComprando] = useState(false);
  const [erro, setErro] = useState("");
  const lista = pass?.niveis || levels || [];
  const total = pass?.totalNiveis || (lista.length ? Math.max(...lista.map(r => r.nivel)) : 30);
  const atual = pass ? Math.min(Math.max(pass.nivelAtual, 1), total) : null;
  const feito = atual ? Math.round(((atual - 1) / Math.max(1, total - 1)) * 100) : 0;
  const premios = lendarios(lista);
  const proximoLendario = premios.find(r => !atual || r.nivel > atual);
  const ativo = Boolean(pass?.premiumAtivo);

  async function comprar() {
    if (!auth.authenticated) { requireLogin(); return; }
    setComprando(true); setErro("");
    try { await comprarPremium(); } catch (falha) {
      setErro(falha.message || "Não foi possível iniciar a compra do passe.");
      setComprando(false);
    }
  }

  return html`<div className="lc-pl-minimapa">
    <header><small>Seu caminho na temporada</small>
      <strong>${proximoLendario ? html`Próximo lendário: <span>nível ${proximoLendario.nivel}</span>` : atual ? "Todos os lendários alcançados" : `${total} níveis`}</strong></header>
    <div className="lc-pl-minimapa-area" role="img"
      aria-label=${`Mapa da temporada: ${atual ? `você está no nível ${atual} de ${total}` : `${total} níveis`}${premios.length ? `; prêmios lendários nos níveis ${premios.map(r => r.nivel).join(", ")}` : ""}.`}>
      <svg viewBox=${`0 0 ${L} ${A}`} aria-hidden="true">
        <path className="lc-pl-mm-trilha" d=${caminho(total)} pathLength="100" />
        ${atual ? html`<path className="lc-pl-mm-feito" d=${caminho(total)} pathLength="100" strokeDasharray=${`${feito} 100`} />` : null}
        ${[5, 10, 15, 20, 25].filter(n => n < total).map(n => {
          const p = ponto(n, total);
          return html`<g key=${n} className=${`lc-pl-mm-marco${atual && n <= atual ? " feito" : ""}`}>
            <circle cx=${p.x} cy=${p.y} r="4.5" /><text x=${p.x} y=${p.y + 15} textAnchor="middle">${n}</text></g>`;
        })}
        ${(() => { const p = ponto(total, total); return html`<g className="lc-pl-mm-x"><path d=${`M${p.x - 6} ${p.y - 6}l12 12m0-12-12 12`} /></g>`; })()}
      </svg>
      ${premios.map((r, i) => html`<span key=${r.recompensaId} className="lc-pl-mm-premio" data-premium=${r.premium ? "sim" : null}
        data-pego=${atual && r.nivel <= atual ? "sim" : null} style=${{ ...pos(ponto(r.nivel, total)), "--i": i }}>
        <img src=${arteDe(r)} alt="" loading="lazy" decoding="async" /></span>`)}
      ${atual ? html`<span className="lc-pl-mm-voce" style=${pos(ponto(atual, total))}><${Avatar} auth=${auth} className="lc-pl-mm-foto" /></span>` : null}
    </div>
    <footer>
      <${AppLink} href="/passe#trilha-do-passe" className="lc-pl-link">Ver a trilha completa →<//>
      ${ativo || !pass ? null : !auth.compraPremium ? html`<em>Premium em breve</em>`
        : html`<button type="button" className="lc-pl-cta mini" disabled=${comprando} onClick=${comprar}>
            ${comprando ? "Abrindo…" : `Liberar Premium${pass.precoPremium ? ` · ${currency(pass.precoPremium)}` : ""}`}</button>`}
    </footer>
    ${erro ? html`<em role="alert">${erro}</em>` : null}
  </div>`;
}
