import { useEffect, useRef, useState } from "./vendor/react-bundle.js";
import { html } from "./common.js";

/**
 * Visualizador com zoom e efeito 3D (etapa 8), carregado só quando alguém abre (ver-de-perto.js).
 * - Com fotos de ângulo: arrastar gira o produto entre frente, lados, cima e baixo (sem traseira).
 * - Sem elas: as fotos da galeria (ou a arte SVG do prêmio digital), com inclinação e zoom.
 * Só transform e opacity; com movimento reduzido, nada inclina (giro por botão e zoom continuam).
 */
export const NOMES = { frente: "Frente", esquerda: "Lado esquerdo", direita: "Lado direito", cima: "De cima", baixo: "De baixo" };
const ORDEM = ["frente", "esquerda", "direita", "cima", "baixo"];
// Arrastar para a direita mostra o lado esquerdo; para baixo, o de cima.
const VIZINHO = {
  frente: { direita: "esquerda", esquerda: "direita", baixo: "cima", cima: "baixo" },
  esquerda: { esquerda: "frente" }, direita: { direita: "frente" },
  cima: { cima: "frente" }, baixo: { baixo: "frente" },
};
const ZOOM_MAX = 4;
const PASSO = 90; // pixels de arrasto para trocar de ângulo
const limitar = (v, min, max) => Math.min(max, Math.max(min, v));
const semMovimento = () => window.matchMedia("(prefers-reduced-motion: reduce)").matches;

export function Visualizador({ titulo, angulos, fotos, arte, inicio = 0, aoFechar }) {
  const vistas = angulos && Object.keys(angulos).length
    ? ORDEM.filter(a => angulos[a]).map(a => ({ chave: a, url: angulos[a], nome: NOMES[a] }))
    : (fotos?.length ? fotos : [arte]).filter(Boolean).map((url, i, todas) => ({ chave: `foto-${i}`, url,
      nome: arte && !fotos?.length ? "Arte" : `Foto ${i + 1} de ${todas.length}` }));
  const modo3d = Boolean(angulos && Object.keys(angulos).length);
  const [atual, setAtual] = useState(Math.min(inicio, vistas.length - 1));
  const [zoom, setZoom] = useState(1);
  const dialogo = useRef(null);
  const palco = useRef(null);
  const objeto = useRef(null);
  const estado = useRef({ rx: 0, ry: 0, x: 0, y: 0, zoom: 1, toques: new Map(), arrasto: null, pinca: null });
  const vista = vistas[atual] || vistas[0];

  const aplicar = (suave) => {
    const e = estado.current;
    if (!objeto.current) return;
    objeto.current.style.transition = suave ? "" : "none";
    objeto.current.style.transform = `translate3d(${e.x}px, ${e.y}px, 0) scale(${e.zoom}) rotateX(${e.rx}deg) rotateY(${e.ry}deg)`;
    objeto.current.style.setProperty("--lc-vis-luz", `${50 + e.ry * 1.2}%`);
  };
  const inclinar = (rx, ry, suave) => {
    const e = estado.current;
    if (semMovimento()) { e.rx = 0; e.ry = 0; } else { e.rx = rx; e.ry = ry; }
    aplicar(suave);
  };
  const definirZoom = (valor, centro) => {
    const e = estado.current;
    const novo = limitar(valor, 1, ZOOM_MAX);
    if (centro && palco.current) {
      // Mantém o ponto sob o dedo/cursor no lugar.
      const caixa = palco.current.getBoundingClientRect();
      const cx = centro.x - caixa.left - caixa.width / 2, cy = centro.y - caixa.top - caixa.height / 2;
      e.x = cx - (cx - e.x) * (novo / e.zoom);
      e.y = cy - (cy - e.y) * (novo / e.zoom);
    }
    e.zoom = novo;
    prender();
    if (novo === 1) { e.x = 0; e.y = 0; }
    e.rx = 0; e.ry = 0;
    aplicar(true);
    setZoom(novo);
  };
  const prender = () => {
    const e = estado.current;
    const caixa = palco.current?.getBoundingClientRect();
    if (!caixa) return;
    const mx = (e.zoom - 1) * caixa.width / 2, my = (e.zoom - 1) * caixa.height / 2;
    e.x = limitar(e.x, -mx, mx);
    e.y = limitar(e.y, -my, my);
  };
  const irPara = (indice) => {
    if (indice < 0 || indice >= vistas.length) return;
    const e = estado.current;
    e.zoom = 1; e.x = 0; e.y = 0;
    setZoom(1);
    setAtual(indice);
  };
  const girar = (direcao) => {
    const destino = modo3d ? VIZINHO[vista.chave]?.[direcao] : null;
    if (modo3d) {
      const indice = vistas.findIndex(v => v.chave === destino);
      if (indice >= 0) { irPara(indice); return true; }
      return false;
    }
    if (direcao === "esquerda" || direcao === "direita") {
      const proximo = atual + (direcao === "esquerda" ? 1 : -1);
      if (proximo >= 0 && proximo < vistas.length) { irPara(proximo); return true; }
    }
    return false;
  };

  useEffect(() => {
    const d = dialogo.current;
    if (d && !d.open) d.showModal();
    const cancelar = event => { event.preventDefault(); aoFechar(); };
    d?.addEventListener("cancel", cancelar);
    // Pré-carrega os outros ângulos para o giro não piscar.
    vistas.forEach(v => { const img = new Image(); img.decoding = "async"; img.src = v.url; });
    const roda = event => {
      event.preventDefault();
      definirZoom(estado.current.zoom * (event.deltaY < 0 ? 1.15 : 1 / 1.15), { x: event.clientX, y: event.clientY });
    };
    const p = palco.current;
    p?.addEventListener("wheel", roda, { passive: false });
    return () => { d?.removeEventListener("cancel", cancelar); p?.removeEventListener("wheel", roda); };
  }, []);

  // Ao trocar de vista, a nova entra levemente inclinada para o lado de onde veio e assenta.
  useEffect(() => { aplicar(true); }, [atual]);

  const baixar = event => {
    const e = estado.current;
    palco.current.setPointerCapture?.(event.pointerId);
    e.toques.set(event.pointerId, { x: event.clientX, y: event.clientY });
    if (e.toques.size === 2) {
      const [a, b] = [...e.toques.values()];
      e.pinca = { distancia: Math.hypot(a.x - b.x, a.y - b.y), zoom: e.zoom };
      e.arrasto = null;
    } else {
      e.arrasto = { x: event.clientX, y: event.clientY, px: e.x, py: e.y };
    }
  };
  const mover = event => {
    const e = estado.current;
    if (e.toques.has(event.pointerId)) e.toques.set(event.pointerId, { x: event.clientX, y: event.clientY });
    if (e.pinca && e.toques.size === 2) {
      const [a, b] = [...e.toques.values()];
      definirZoom(e.pinca.zoom * Math.hypot(a.x - b.x, a.y - b.y) / e.pinca.distancia, { x: (a.x + b.x) / 2, y: (a.y + b.y) / 2 });
      return;
    }
    if (!e.arrasto) {
      // Cursor sobre o produto (sem botão): inclinação leve, como segurar na mão.
      if (event.pointerType !== "mouse" || e.zoom > 1) return;
      const caixa = palco.current.getBoundingClientRect();
      inclinar(((event.clientY - caixa.top) / caixa.height - 0.5) * -12, ((event.clientX - caixa.left) / caixa.width - 0.5) * 16, false);
      return;
    }
    const dx = event.clientX - e.arrasto.x, dy = event.clientY - e.arrasto.y;
    if (e.zoom > 1) {
      e.x = e.arrasto.px + dx; e.y = e.arrasto.py + dy;
      prender();
      aplicar(false);
      return;
    }
    const horizontal = Math.abs(dx) >= Math.abs(dy);
    const distancia = horizontal ? dx : dy;
    if (Math.abs(distancia) > PASSO) {
      const direcao = horizontal ? (dx > 0 ? "direita" : "esquerda") : (dy > 0 ? "baixo" : "cima");
      if (girar(direcao)) {
        e.arrasto = { x: event.clientX, y: event.clientY, px: 0, py: 0 };
        // Começa a nova vista inclinada para o lado de onde veio; o resto do arrasto a endireita.
        inclinar(horizontal ? 0 : (dy > 0 ? 18 : -18), horizontal ? (dx > 0 ? -22 : 22) : 0, false);
        return;
      }
    }
    inclinar(limitar(-dy * 0.3, -28, 28), limitar(dx * 0.3, -35, 35), false);
  };
  const soltar = event => {
    const e = estado.current;
    e.toques.delete(event.pointerId);
    if (e.toques.size < 2) e.pinca = null;
    if (e.toques.size === 0) e.arrasto = null;
    inclinar(0, 0, true);
  };
  const tecla = event => {
    const acoes = {
      ArrowLeft: () => girar("esquerda"), ArrowRight: () => girar("direita"),
      ArrowUp: () => girar("cima"), ArrowDown: () => girar("baixo"),
      "+": () => definirZoom(estado.current.zoom * 1.5), "=": () => definirZoom(estado.current.zoom * 1.5),
      "-": () => definirZoom(estado.current.zoom / 1.5), "0": () => definirZoom(1),
    };
    if (acoes[event.key]) { event.preventDefault(); acoes[event.key](); }
  };

  const zoomDica = window.matchMedia("(pointer: coarse)").matches ? "afaste dois dedos ou use + e − para o zoom"
    : "role ou use + e − para o zoom";
  const dica = `${modo3d ? "Arraste para girar o produto" : vistas.length > 1 ? "Arraste para inclinar ou trocar de foto"
    : "Arraste para inclinar"} · ${zoomDica}`;
  return html`<dialog className="lc-vis lc-claro" ref=${dialogo} aria-labelledby="lc-vis-titulo"
    onClick=${event => { if (event.target === dialogo.current) aoFechar(); }}>
    <header className="lc-vis-topo">
      <div><small>${modo3d ? "Visualizador 3D" : "Ver de perto"}</small><h2 id="lc-vis-titulo">${titulo}</h2></div>
      <button type="button" className="lc-btn lc-btn-ghost" onClick=${aoFechar}>Fechar ×</button>
    </header>
    <div className="lc-vis-palco" ref=${palco} tabIndex="0" role="img" data-zoom=${zoom > 1 ? "sim" : "nao"}
      aria-label=${`${titulo}, ${vista?.nome}. Use as setas para girar e + ou − para o zoom.`}
      onPointerDown=${baixar} onPointerMove=${mover} onPointerUp=${soltar} onPointerCancel=${soltar}
      onPointerLeave=${event => { if (!estado.current.arrasto) soltar(event); }}
      onDblClick=${event => definirZoom(estado.current.zoom > 1 ? 1 : 2.5, { x: event.clientX, y: event.clientY })}
      onKeyDown=${tecla}>
      <div className="lc-vis-cena">
        <div className="lc-vis-objeto" ref=${objeto}>
          <img key=${vista?.url} src=${vista?.url} alt="" draggable="false" decoding="async" />
          <span className="lc-vis-brilho" aria-hidden="true"></span>
        </div>
      </div>
      <p className="lc-sr-only" aria-live="polite">${vista?.nome}</p>
    </div>
    <div className="lc-vis-controles">
      ${vistas.length > 1 ? html`<div className="lc-vis-vistas" role="group" aria-label=${modo3d ? "Ângulos" : "Fotos"}>
        ${vistas.map((v, i) => html`<button key=${v.chave} type="button" className=${modo3d ? undefined : "lc-vis-miniatura"} aria-pressed=${i === atual} onClick=${() => irPara(i)}
          aria-label=${v.nome}>${modo3d ? v.nome : html`<img src=${v.url} alt="" loading="lazy" decoding="async" />`}</button>`)}
      </div>` : null}
      <div className="lc-vis-zoom" role="group" aria-label="Zoom">
        <button type="button" aria-label="Diminuir zoom" disabled=${zoom <= 1} onClick=${() => definirZoom(zoom / 1.5)}>−</button>
        <output aria-live="polite">${Math.round(zoom * 100)}%</output>
        <button type="button" aria-label="Aumentar zoom" disabled=${zoom >= ZOOM_MAX} onClick=${() => definirZoom(zoom * 1.5)}>+</button>
        <button type="button" disabled=${zoom === 1} onClick=${() => definirZoom(1)}>Ajustar</button>
      </div>
    </div>
    <p className="lc-vis-dica">${dica}</p>
  </dialog>`;
}
