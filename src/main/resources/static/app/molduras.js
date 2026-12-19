/**
 * Molduras de avatar (etapa 8), desenhadas em SVG no próprio código: aro de metal, gemas, runas,
 * chifres, coroa e asas por raridade. Centro em 100,100; o avatar ocupa o círculo de raio 56 e os
 * enfeites podem passar do quadro. Animação só com transform/opacity (molduras.css); no tamanho
 * pequeno a moldura fica parada e sem os enfeites externos.
 */
import { useMemo } from "./vendor/react-bundle.js";
import { html } from "./common.js";

const P = (r, a) => { const t = (a - 90) * Math.PI / 180; return [100 + r * Math.cos(t), 100 + r * Math.sin(t)]; };
const f = n => Math.round(n * 10) / 10;
const GLIFOS = ["M0,-3.5 L0,3.5 M0,-3.5 L3,-0.5", "M-2.4,-3.5 L2.4,3.5 M2.4,-3.5 L-2.4,3.5", "M0,-3.5 L2.4,0 L0,3.5 L-2.4,0 Z",
  "M-2.4,3.5 L0,-3.5 L2.4,3.5 M-1.2,0.5 L1.2,0.5", "M-2,-3.5 L-2,3.5 M-2,0 L2.4,-3.5 M-2,0 L2.4,3.5", "M0,-3.5 L0,3.5 M-2.4,-1 L2.4,-1"];
const runas = (r, n, cor, w = 1.1) => Array.from({ length: n }, (_, i) =>
  `<path d="${GLIFOS[(i * 7) % GLIFOS.length]}" transform="rotate(${f(360 / n * i)} 100 100) translate(100 ${100 - r})" fill="none" stroke="${cor}" stroke-width="${w}" stroke-linecap="round" stroke-linejoin="round"/>`).join("");
const metal = (id, stops, x2 = 1, y2 = 1) => `<linearGradient id="${id}" x1="0" y1="0" x2="${x2}" y2="${y2}">${stops.map(([o, c]) => `<stop offset="${o}" stop-color="${c}"/>`).join("")}</linearGradient>`;
const BRONZE = [[0, "#f3c08a"], [.25, "#b8743a"], [.5, "#7a4520"], [.72, "#c98a4b"], [1, "#4a2810"]];
const PRATA = [[0, "#ffffff"], [.22, "#c9d3dc"], [.48, "#6e7b88"], [.7, "#dfe6ec"], [1, "#3c4550"]];
const OBSIDIANA = [[0, "#6d5487"], [.3, "#2b1d3b"], [.55, "#0f0916"], [.78, "#4a3463"], [1, "#0b0610"]];
const OURO = [[0, "#fff6c8"], [.2, "#ffd25e"], [.45, "#b8790f"], [.68, "#ffe08a"], [1, "#6b4206"]];

function gema(id, x, y, s, cor, mont) {
  const d = (k) => `M${x},${f(y - s * k)} L${f(x + s * .8 * k)},${y} L${x},${f(y + s * k)} L${f(x - s * .8 * k)},${y} Z`;
  return `<path d="${d(1.45)}" fill="url(#${mont})" stroke="#000" stroke-opacity=".45" stroke-width="1"/>
    <path d="${d(1)}" fill="url(#${id})"/>
    <path d="M${x},${f(y - s)} L${f(x + s * .8)},${y} L${x},${y} Z" fill="#fff" opacity=".35"/>
    <path class="lc-m-brilho" d="M${f(x - s * .35)},${f(y - s * .35)} L${x},${f(y - s * .75)} L${f(x + s * .2)},${f(y - s * .3)} Z" fill="#fff"/>`;
}
const gemaGrad = (id, cor) => `<radialGradient id="${id}" cx=".35" cy=".3" r=".9"><stop offset="0" stop-color="#fff"/><stop offset=".25" stop-color="${cor}"/><stop offset="1" stop-color="#000" stop-opacity=".9"/></radialGradient>`;
const aro = (grad, r, w, borda) => `<circle cx="100" cy="100" r="${r}" fill="none" stroke="url(#${grad})" stroke-width="${w}"/>
  <circle cx="100" cy="100" r="${f(r - w / 2)}" fill="none" stroke="${borda}" stroke-width="1.4"/>
  <circle cx="100" cy="100" r="${f(r + w / 2)}" fill="none" stroke="${borda}" stroke-width="1.4"/>
  <path d="M${P(r, 250).map(f)} A${r},${r} 0 0 1 ${P(r, 340).map(f)}" fill="none" stroke="#fff" stroke-opacity=".45" stroke-width="1.6" stroke-linecap="round"/>`;

function pena(ang, comp, larg, grad, lado) {
  const d = `M0,0 C${-comp * .35},${-larg} ${-comp * .8},${-larg * 1.1} ${-comp},${-larg * .25} C${-comp * .75},${larg * .35} ${-comp * .35},${larg * .55} 0,${larg * .45} Z`;
  return `<path d="${d}" transform="translate(${lado < 0 ? 46 : 154} 92) scale(${lado < 0 ? 1 : -1} 1) rotate(${ang})" fill="url(#${grad})" stroke="#3b2304" stroke-width="1"/>
    <path d="M0,0 L${-comp * .9},${-larg * .2}" transform="translate(${lado < 0 ? 46 : 154} 92) scale(${lado < 0 ? 1 : -1} 1) rotate(${ang})" stroke="#fff3c4" stroke-opacity=".55" stroke-width=".8"/>`;
}
const asas = (atras, frente) => [-1, 1].map(l =>
  [[62, 70, 12], [46, 86, 13], [30, 92, 13], [14, 84, 12], [-2, 66, 11]].map(([a, c, w]) => pena(a, c, w, atras, l)).join("") +
  [[54, 50, 10], [36, 62, 11], [18, 58, 10], [2, 44, 9]].map(([a, c, w]) => pena(a, c, w, frente, l)).join("")).join("");

const MOLDURAS = {
  bronze: { nome: "Aro de Bronze", raridade: "comum", desenhar: (u) => `
    <defs>${metal(u + "m", BRONZE)}${gemaGrad(u + "r", "#e0a060")}</defs>
    ${aro(u + "m", 66, 12, "#2a160a")}
    ${Array.from({ length: 8 }, (_, i) => { const [x, y] = P(66, i * 45 + 22.5); return `<circle cx="${f(x)}" cy="${f(y)}" r="2.6" fill="url(#${u}r)" stroke="#2a160a" stroke-width=".8"/>`; }).join("")}` },

  prata: { nome: "Guarda de Prata", raridade: "raro", desenhar: (u) => `
    <defs>${metal(u + "m", PRATA)}${gemaGrad(u + "g", "var(--lc-tier-raro)")}</defs>
    <path d="M100,22 L112,38 L100,34 L88,38 Z" fill="url(#${u}m)" stroke="#1d242b" stroke-width="1.2"/>
    <path d="M100,178 L110,164 L100,167 L90,164 Z" fill="url(#${u}m)" stroke="#1d242b" stroke-width="1.2"/>
    ${aro(u + "m", 66, 13, "#1d242b")}
    <circle cx="100" cy="100" r="66" fill="none" stroke="#1d242b" stroke-opacity=".5" stroke-width="9" stroke-dasharray="1.1 5.8"/>
    ${gema(u + "g", 34, 100, 9, "", u + "m")}${gema(u + "g", 166, 100, 9, "", u + "m")}` },

  runas: { nome: "Selo das Runas", raridade: "epico", desenhar: (u) => `
    <defs>${metal(u + "m", OBSIDIANA)}${metal(u + "c", [[0, "#e9d2ff"], [.5, "#8a4fc0"], [1, "#2a1240"]], 0, 1)}${gemaGrad(u + "g", "var(--lc-tier-epico)")}</defs>
    ${[-1, 1].map(l => `<path d="M${100 + l * 38},52 C${100 + l * 52},30 ${100 + l * 52},14 ${100 + l * 40},-2 C${100 + l * 66},14 ${100 + l * 72},42 ${100 + l * 58},66 Z" fill="url(#${u}c)" stroke="#16091f" stroke-width="1.4"/>
      <path d="M${100 + l * 44},48 C${100 + l * 54},34 ${100 + l * 54},22 ${100 + l * 44},6" fill="none" stroke="#f2e3ff" stroke-opacity=".5" stroke-width="1"/>
      <path d="M${100 + l * 56},150 L${100 + l * 76},170 L${100 + l * 62},146 Z" fill="url(#${u}c)" stroke="#16091f" stroke-width="1.2"/>`).join("")}
    <g class="lc-m-giro lc-m-externo"><circle cx="100" cy="100" r="81" fill="none" stroke="var(--lc-tier-epico)" stroke-opacity=".35" stroke-width=".8"/>${runas(81, 24, "var(--lc-tier-epico)")}</g>
    ${aro(u + "m", 66, 14, "var(--lc-tier-epico)")}
    ${runas(66, 16, "#d9b6ff", .9)}
    ${[0, 90, 180, 270].map(a => { const [x, y] = P(66, a); return gema(u + "g", f(x), f(y), 7, "", u + "m"); }).join("")}` },

  coroa: { nome: "Coroa do Campeão", raridade: "lendario", nivel: 30,
    fundo: (u) => `<defs><radialGradient id="${u}a"><stop offset=".5" stop-color="var(--lc-tier-lendario)" stop-opacity=".6"/><stop offset="1" stop-color="var(--lc-tier-lendario)" stop-opacity="0"/></radialGradient></defs>
      <circle class="lc-m-aura lc-m-externo" cx="100" cy="100" r="104" fill="url(#${u}a)"/>`,
    desenhar: (u, nivel = 30) => `
    <defs>${metal(u + "m", OURO)}${metal(u + "p", [[0, "#fff1b0"], [.5, "#e0a21c"], [1, "#7a4a05"]], 1, 0)}${gemaGrad(u + "g", "var(--lc-green)")}${gemaGrad(u + "r", "#ff4d6d")}</defs>
    <g class="lc-m-externo">${asas(u + "p", u + "m")}</g>
    <g class="lc-m-giro lc-m-giro-inverso lc-m-externo">${runas(83, 28, "var(--lc-tier-lendario)", 1.2)}</g>
    ${aro(u + "m", 66, 15, "#5a3604")}
    <circle cx="100" cy="100" r="57.5" fill="none" stroke="var(--lc-green)" stroke-width="2"/>
    <path d="M58,42 L62,2 L80,22 L100,-12 L120,22 L138,2 L142,42 Q100,30 58,42 Z" fill="url(#${u}m)" stroke="#5a3604" stroke-width="1.6" stroke-linejoin="round"/>
    <path d="M66,36 Q100,27 134,36" fill="none" stroke="#fff6c8" stroke-opacity=".7" stroke-width="1.2"/>
    ${gema(u + "g", 100, 18, 8, "", u + "m")}${gema(u + "r", 72, 26, 4.5, "", u + "m")}${gema(u + "r", 128, 26, 4.5, "", u + "m")}
    ${gema(u + "g", 34, 100, 6, "", u + "m")}${gema(u + "g", 166, 100, 6, "", u + "m")}
    <g class="lc-m-externo"><path d="M58,160 L142,160 L150,172 L142,184 L58,184 L50,172 Z" fill="#1a1204" stroke="url(#${u}m)" stroke-width="3"/>
    <text x="100" y="177.5" text-anchor="middle" font-size="13" font-weight="900" font-style="italic" fill="var(--lc-tier-lendario)" letter-spacing="1">NÍVEL ${Number(nivel) | 0}</text></g>
    ${Array.from({ length: 8 }, (_, i) => `<circle class="lc-m-faisca lc-m-externo lc-m-d${i}" cx="${i % 2 ? 168 + (i * 7) % 22 : 32 - (i * 7) % 22}" cy="${170 - (i % 3) * 10}" r="${1.4 + (i % 2)}" fill="${i % 2 ? "#fff6c8" : "var(--lc-tier-lendario)"}"/>`).join("")}` },
};

let seq = 0;
const escapar = texto => String(texto).replace(/[&<>"']/g, c => `&#${c.charCodeAt(0)};`);

function desenhar(chave, letra, tamanho, nivel) {
  const m = MOLDURAS[chave] || MOLDURAS.bronze, u = "lcm" + (++seq);
  return `<svg viewBox="0 0 200 200" width="${tamanho}" height="${tamanho}" aria-hidden="true" focusable="false">
    <defs><linearGradient id="${u}v" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#2f4a22"/><stop offset="1" stop-color="#0d140a"/></linearGradient></defs>
    ${m.fundo ? m.fundo(u) : ""}<circle cx="100" cy="100" r="57" fill="url(#${u}v)"/>
    <text x="100" y="120" text-anchor="middle" font-size="58" font-weight="900" font-style="italic" fill="#7cf03a">${escapar(letra)}</text>
    ${m.desenhar(u, nivel)}
  </svg>`;
}

/** Avatar com moldura. {@code tamanho} em px; abaixo de 72 px fica parada e sem enfeites externos. */
export function Moldura({ chave, letra = "?", tamanho = 160, nivel = 1, className = "" }) {
  const svg = useMemo(() => desenhar(chave, (letra || "?").slice(0, 1).toUpperCase(), tamanho, nivel), [chave, letra, tamanho, nivel]);
  return html`<span className=${`lc-moldura ${className}`} data-pequena=${tamanho < 72 ? "true" : "false"}
    data-raridade=${(MOLDURAS[chave] || MOLDURAS.bronze).raridade} dangerouslySetInnerHTML=${{ __html: svg }}></span>`;
}
