/** Mapa do tesouro do passe (etapa 6): caminho sinuoso com os níveis da temporada, a foto do jogador onde ele está
 *  e os prêmios lendários nos níveis em que ficam. Rola para os lados; abre já no nível atual.
 *  Desenho em SVG + posições calculadas aqui; cores e animações (só transform/opacity) em passe-mapa.css. */
import { useEffect, useRef } from "./vendor/react-bundle.js";
import { AppLink, buildLoginUrl, html, moveCarousel } from "./common.js";
import { ARTE, EtiquetaRaridade, calmo } from "./jogo.js";
import { Avatar } from "./cabecalho.js";

const PASSO = 118, MARGEM = 96, ALTURA = 330, MEIO = 175, ONDA = 60;
const ponto = nivel => ({ x: MARGEM + (nivel - 1) * PASSO, y: MEIO + Math.sin((nivel - 1) * 0.85) * ONDA });

/** Caminho suave pelos pontos (curvas cúbicas com controles na metade de cada trecho). */
function caminho(pontos) {
  if (!pontos.length) return "";
  let d = `M${pontos[0].x} ${pontos[0].y.toFixed(1)}`;
  for (let i = 1; i < pontos.length; i += 1) {
    const a = pontos[i - 1], b = pontos[i], meio = (a.x + b.x) / 2;
    d += ` C${meio} ${a.y.toFixed(1)} ${meio} ${b.y.toFixed(1)} ${b.x} ${b.y.toFixed(1)}`;
  }
  return d;
}

/** Um lendário por nível (Premium antes do gratuito), na ordem da trilha. */
function lendarios(levels) {
  const porNivel = new Map();
  for (const r of levels) {
    if (r.destaque !== "lendario") continue;
    const atual = porNivel.get(r.nivel);
    if (!atual || (r.premium && !atual.premium)) porNivel.set(r.nivel, r);
  }
  return [...porNivel.values()].sort((a, b) => a.nivel - b.nivel);
}

export function MapaTesouro({ auth, pass, levels }) {
  const trilho = useRef(null);
  const total = levels?.length ? Math.max(...levels.map(r => r.nivel)) : 30;
  const atual = pass ? Math.min(Math.max(pass.nivelAtual, 1), total) : null;
  // Abre centralizado no nível atual (sem animar a rolagem).
  useEffect(() => {
    const el = trilho.current;
    if (!el || !atual) return;
    el.scrollLeft = Math.max(0, ponto(atual).x - el.clientWidth / 2);
  }, [atual, levels ? levels.length : 0]);

  if (!levels) return html`<section className="lc-page lc-mapa" aria-label="Mapa do tesouro" aria-busy="true">
    <h2>Mapa do tesouro</h2><div className="lc-mapa-trilho lc-mapa-reserva"></div></section>`;

  const niveis = Array.from({ length: total }, (_, i) => i + 1);
  const pontos = niveis.map(ponto);
  const largura = MARGEM * 2 + (total - 1) * PASSO;
  const tesouros = lendarios(levels);
  const destino = tesouros[tesouros.length - 1];
  const parado = calmo();

  return html`<section className="lc-page lc-mapa" aria-labelledby="mapa-do-tesouro">
    <div className="lc-mapa-topo">
      <div><h2 id="mapa-do-tesouro">Mapa do tesouro</h2>
        <p>${atual ? `Você está no nível ${atual}. ${tesouros.length} ${tesouros.length === 1 ? "prêmio lendário espera" : "prêmios lendários esperam"} no caminho.`
          : "Os prêmios lendários da temporada e o caminho até eles."}</p></div>
      <div className="lc-mapa-setas">
        ${!pass && auth.ready && !auth.authenticated ? html`<${AppLink} href=${buildLoginUrl("/passe")} className="lc-btn lc-btn-ghost">Entrar e ver onde estou<//>` : null}
        <button type="button" className="lc-btn lc-btn-ghost" aria-label="Voltar no mapa" onClick=${() => moveCarousel(trilho.current, -1)}>←</button>
        <button type="button" className="lc-btn lc-btn-ghost" aria-label="Avançar no mapa" onClick=${() => moveCarousel(trilho.current, 1)}>→</button>
      </div>
    </div>
    <div className="lc-mapa-trilho" ref=${trilho} tabIndex="0" role="region" aria-label="Mapa dos níveis da temporada">
      <div className="lc-mapa-terreno" style=${{ width: `${largura}px`, height: `${ALTURA}px` }}>
        <svg className="lc-mapa-svg" width=${largura} height=${ALTURA} viewBox=${`0 0 ${largura} ${ALTURA}`} aria-hidden="true" focusable="false">
          <path className="lc-mapa-caminho" d=${caminho(pontos)} />
          ${atual && atual > 1 ? html`<path className="lc-mapa-feito" d=${caminho(pontos.slice(0, atual))} />` : null}
          ${destino ? html`<g className="lc-mapa-x" transform=${`translate(${ponto(destino.nivel).x + 30} ${ponto(destino.nivel).y + (ponto(destino.nivel).y >= MEIO ? 30 : -30)})`}>
            <path d="M-11 -11 11 11M11 -11 -11 11" /></g>` : null}
        </svg>
        ${niveis.map(nivel => {
          const p = pontos[nivel - 1];
          return html`<span key=${nivel} className=${`lc-mapa-no${atual && nivel <= atual ? " feito" : ""}`}
            style=${{ left: `${p.x}px`, top: `${p.y}px` }} aria-hidden="true">${nivel}</span>`;
        })}
        ${tesouros.map((r, i) => {
          const p = ponto(r.nivel);
          const pego = r.resgatado || (atual && r.nivel <= atual && (!r.premium || pass?.premiumAtivo));
          const acima = p.y >= MEIO;
          return html`<${AppLink} key=${r.recompensaId} href="#trilha-do-passe"
            className=${`lc-mapa-tesouro${acima ? " acima" : " abaixo"}${pego ? " pego" : ""}`}
            style=${{ left: `${p.x}px`, top: `${p.y}px`, "--atraso": `${-i * 0.7}s` }}
            aria-label=${`Nível ${r.nivel}: ${r.titulo} (lendário${r.premium ? ", Premium" : ""})${pego ? ", liberado" : ""}`}>
            <span className="lc-mapa-tesouro-caixa">
              <span className="lc-mapa-tesouro-arte"><${EtiquetaRaridade} destaque="lendario" />
                <img src=${r.imagemUrl || ARTE[r.categoria] || ARTE.fisico} alt="" decoding="async" loading="lazy" />
                ${!parado ? html`<i className="lc-mapa-faisca" aria-hidden="true"></i><i className="lc-mapa-faisca b" aria-hidden="true"></i>` : null}</span>
              <small>Nível ${r.nivel}${r.premium ? " · Premium" : ""}</small>
              <strong>${r.titulo}</strong>
            </span>
          <//>`;
        })}
        ${atual ? html`<span className=${`lc-mapa-voce${tesouros.some(r => r.nivel === atual && ponto(r.nivel).y >= MEIO) ? " abaixo" : ""}`} style=${{ left: `${ponto(atual).x}px`, top: `${ponto(atual).y}px` }}>
          <span className="lc-mapa-voce-pulso" aria-hidden="true"></span>
          <span className="lc-mapa-voce-pino">
            <svg className="lc-mapa-voce-anel" viewBox="0 0 100 100" aria-hidden="true"><path d="M50 3 91 26.5v47L50 97 9 73.5v-47z" /></svg>
            <${Avatar} auth=${auth} className="lc-mapa-voce-foto" />
          </span>
          <small>Você</small>
        </span>` : null}
        <span className="lc-mapa-inicio" style=${{ left: `${MARGEM - 58}px`, top: `${ponto(1).y}px` }} aria-hidden="true">Início</span>
      </div>
    </div>
  </section>`;
}
