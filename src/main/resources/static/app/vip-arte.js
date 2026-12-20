/** Arte do VIP em SVG desenhado no código: moedas numeradas (VIP 0 a 15) e os selos Ouro, Diamante, Esmeralda
 *  e Rubi. Cores pelas classes de vip.css (variáveis de level-brand.css); efeito 3D só com transform. */
import { useState } from "./vendor/react-bundle.js";
import { html } from "./common.js";

export const SELOS = { OURO: "Ouro", DIAMANTE: "Diamante", ESMERALDA: "Esmeralda", RUBI: "Rubi" };

let sequencia = 0;
/** Id único por desenho: vários selos iguais na mesma página não podem dividir degradê nem recorte. */
const useId = prefixo => useState(() => `${prefixo}-${++sequencia}`)[0];

// Facetas de cada gema (viewBox 100×100): [pontos, tom] — tom 1 claro, 2 médio, 3 escuro.
const FACETAS = {
  OURO: [
    ["50,6 88,28 50,50", 1], ["88,28 88,72 50,50", 2], ["88,72 50,94 50,50", 3],
    ["50,94 12,72 50,50", 2], ["12,72 12,28 50,50", 1], ["12,28 50,6 50,50", 1]],
  DIAMANTE: [
    ["30,18 70,18 60,34 40,34", 1], ["30,18 40,34 10,38", 2], ["70,18 90,38 60,34", 2],
    ["10,38 40,34 50,94", 2], ["40,34 60,34 50,94", 1], ["60,34 90,38 50,94", 3]],
  ESMERALDA: [
    ["32,8 68,8 60,22 40,22", 1], ["68,8 88,28 74,34 60,22", 2], ["88,28 88,72 74,66 74,34", 2],
    ["88,72 68,92 60,78 74,66", 3], ["68,92 32,92 40,78 60,78", 3], ["32,92 12,72 26,66 40,78", 2],
    ["12,72 12,28 26,34 26,66", 1], ["12,28 32,8 40,22 26,34", 1], ["40,22 60,22 74,34 74,66 60,78 40,78 26,66 26,34", 1]],
  RUBI: [
    ["50,8 80,20 50,50", 1], ["80,20 92,50 50,50", 2], ["92,50 80,80 50,50", 3], ["80,80 50,92 50,50", 3],
    ["50,92 20,80 50,50", 2], ["20,80 8,50 50,50", 2], ["8,50 20,20 50,50", 1], ["20,20 50,8 50,50", 1]],
};
const CONTORNO = {
  OURO: "50,6 88,28 88,72 50,94 12,72 12,28",
  DIAMANTE: "30,18 70,18 90,38 50,94 10,38",
  ESMERALDA: "32,8 68,8 88,28 88,72 68,92 32,92 12,72 12,28",
  RUBI: "50,8 80,20 92,50 80,80 50,92 20,80 8,50 20,20",
};

/** Selo VIP facetado com brilho que atravessa; gira em 3D (vip.css). Apagado enquanto não é conquistado. */
export function SeloGema({ tipo, tamanho = 64, apagado = false, parado = false }) {
  const id = useId("lc-gema");
  return html`<span className=${`lc-gema lc-gema-${tipo.toLowerCase()}`} data-apagado=${apagado ? "sim" : null}
    data-parado=${parado ? "sim" : null} style=${{ width: `${tamanho}px`, height: `${tamanho}px` }} aria-hidden="true">
    <svg viewBox="0 0 100 100" focusable="false">
      <defs><clipPath id=${id}><polygon points=${CONTORNO[tipo]} /></clipPath></defs>
      ${FACETAS[tipo].map(([pontos, tom], i) => html`<polygon key=${i} className=${`lc-gema-t${tom}`} points=${pontos} />`)}
      <polygon className="lc-gema-contorno" points=${CONTORNO[tipo]} />
      ${tipo === "OURO" ? html`<path className="lc-gema-estrela" d="M50 30 l5.9 12 13.1 1.9 -9.5 9.3 2.3 13 -11.8 -6.2 -11.8 6.2 2.3 -13 -9.5 -9.3 13.1 -1.9Z" />` : null}
      <g clip-path=${`url(#${id})`}><rect className="lc-gema-brilho" x="-60" y="-10" width="26" height="120" /></g>
    </svg>
  </span>`;
}

/** Moeda hexagonal "VIP n" na cor da faixa (último selo alcançado até esse número). */
export function MoedaVip({ numero, faixa, estado = "alcancado", grande = false }) {
  return html`<span className=${`lc-vip-moeda${grande ? " grande" : ""}`} data-faixa=${faixa || "base"} data-estado=${estado} aria-hidden="true">
    <svg viewBox="0 0 100 112" focusable="false">
      <polygon className="lc-moeda-borda" points="50,2 96,28 96,84 50,110 4,84 4,28" />
      <polygon className="lc-moeda-face" points="50,12 87,33 87,79 50,100 13,79 13,33" />
      <polygon className="lc-moeda-luz" points="50,12 87,33 50,56 13,33" />
      <text className="lc-moeda-vip" x="50" y="40" text-anchor="middle">VIP</text>
      <text className="lc-moeda-numero" x="50" y="80" text-anchor="middle">${numero}</text>
    </svg>
  </span>`;
}

/** Faixa de cor de cada número: o último selo alcançado até ele (VIP 0 a 2 sem selo ficam prata). */
export function faixaDe(numero, niveis) {
  return niveis.filter(n => n.selo && n.numero <= numero).reduce((atual, n) => n.selo, null);
}
