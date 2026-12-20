/** Artes da página do passe em SVG desenhado no código (leve, sem foto): emblemas das trilhas e banner animado.
 *  Cores pelas classes de passe.css (variáveis de level-brand.css); animação só de transform/opacity. */
import { html } from "./common.js";

/** Baú da trilha: prata com anel verde (gratuita) ou ouro com coroa e chamas (Premium). */
export function EmblemaTrilha({ premium = false, tamanho }) {
  const tipo = premium ? "ouro" : "prata";
  return html`<svg className=${`lc-emblema lc-emblema-${tipo}`} viewBox="0 0 120 120" width=${tamanho} height=${tamanho} aria-hidden="true" focusable="false">
    <defs>
      <linearGradient id=${`lc-emb-${tipo}-corpo`} x1="0" y1="0" x2="0" y2="1">
        <stop className="lc-emb-c1" offset="0" /><stop className="lc-emb-c2" offset="1" />
      </linearGradient>
      <linearGradient id=${`lc-emb-${tipo}-tampa`} x1="0" y1="0" x2="1" y2="1">
        <stop className="lc-emb-c1" offset="0" /><stop className="lc-emb-c2" offset=".7" /><stop className="lc-emb-c3" offset="1" />
      </linearGradient>
    </defs>
    ${premium ? html`<g className="lc-emb-chamas">
        <path className="lc-emb-chama lc-emb-chama-a" d="M30 92 C18 72 30 58 34 44 C40 58 48 62 44 80 Z" />
        <path className="lc-emb-chama lc-emb-chama-b" d="M90 92 C102 72 90 58 86 44 C80 58 72 62 76 80 Z" />
        <path className="lc-emb-chama lc-emb-chama-c" d="M60 96 C40 80 48 54 60 34 C72 54 80 80 60 96 Z" />
      </g>`
      : html`<g className="lc-emb-anel"><circle cx="60" cy="66" r="48" /><circle className="lc-emb-anel-giro" cx="60" cy="66" r="54" /></g>`}
    <g className="lc-emb-bau">
      <rect className="lc-emb-corpo" x="26" y="62" width="68" height="36" rx="5" fill=${`url(#lc-emb-${tipo}-corpo)`} />
      <path className="lc-emb-tampa" d="M26 64 V52 Q26 38 40 38 H80 Q94 38 94 52 V64 Z" fill=${`url(#lc-emb-${tipo}-tampa)`} />
      <rect className="lc-emb-faixa" x="38" y="38" width="7" height="60" />
      <rect className="lc-emb-faixa" x="75" y="38" width="7" height="60" />
      <rect className="lc-emb-faixa" x="26" y="61" width="68" height="5" />
      <rect className="lc-emb-tranca" x="53" y="56" width="14" height="17" rx="3" />
      <circle className="lc-emb-furo" cx="60" cy="63" r="2.6" />
    </g>
    ${premium ? html`<g className="lc-emb-coroa">
        <path d="M40 34 L44 14 L53 26 L60 8 L67 26 L76 14 L80 34 Z" />
        <circle className="lc-emb-gema" cx="60" cy="26" r="3.4" />
        <circle className="lc-emb-gema" cx="47" cy="29" r="2.2" /><circle className="lc-emb-gema" cx="73" cy="29" r="2.2" />
      </g>` : null}
    <g className="lc-emb-faiscas">
      <path d="M100 30 l3 7 7 3 -7 3 -3 7 -3 -7 -7 -3 7 -3 Z" />
      <path className="lc-emb-faisca-2" d="M16 40 l2 5 5 2 -5 2 -2 5 -2 -5 -5 -2 5 -2 Z" />
    </g>
  </svg>`;
}

/** Arte de exemplo do banner: portal hexagonal girando, baú no centro e gemas de XP subindo. */
export function BannerPasseArte() {
  return html`<div className="lc-pass-arte" aria-hidden="true">
    <svg viewBox="0 0 320 240" focusable="false">
      <g className="lc-arte-portal">
        <polygon className="lc-arte-hex lc-arte-hex-fora" points="160,14 254,66 254,174 160,226 66,174 66,66" />
        <polygon className="lc-arte-hex lc-arte-hex-dentro" points="160,44 228,82 228,158 160,196 92,158 92,82" />
      </g>
      <g className="lc-arte-raios">
        ${[0, 45, 90, 135, 180, 225, 270, 315].map(angulo => html`<rect key=${angulo} x="158" y="40" width="4" height="34" rx="2"
          transform=${`rotate(${angulo} 160 120)`} />`)}
      </g>
      <g className="lc-arte-centro"><g transform="translate(100 64)"><${EmblemaTrilha} premium tamanho="120" /></g></g>
      <g className="lc-arte-gemas">
        ${[[54, 0], [96, 1.2], [226, .6], [268, 1.8], [140, 2.4], [190, 3]].map(([x, atraso]) => html`<g key=${x}
          className="lc-arte-gema" style=${{ "--atraso": `${atraso}s` }}>
          <path transform=${`translate(${x} 200)`} d="M0 -10 L8 0 L0 10 L-8 0 Z" />
        </g>`)}
      </g>
      <text className="lc-arte-xp" x="246" y="54">+XP</text>
    </svg>
  </div>`;
}
