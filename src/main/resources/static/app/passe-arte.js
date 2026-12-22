/** Artes da página do passe em SVG desenhado no código (leve, sem foto): emblemas das trilhas e banner animado.
 *  Cores pelas classes de passe.css (variáveis de level-brand.css); animação só de transform/opacity. */
import { html } from "./common.js";

/** Baú de ouro com coroa e chamas, no centro da arte do banner do passe (as trilhas usam BauMadeira e BauDourado). */
function EmblemaTrilha({ tamanho }) {
  const tipo = "ouro";
  return html`<svg className=${`lc-emblema lc-emblema-${tipo}`} viewBox="0 0 120 120" width=${tamanho} height=${tamanho} aria-hidden="true" focusable="false">
    <defs>
      <linearGradient id=${`lc-emb-${tipo}-corpo`} x1="0" y1="0" x2="0" y2="1">
        <stop className="lc-emb-c1" offset="0" /><stop className="lc-emb-c2" offset="1" />
      </linearGradient>
      <linearGradient id=${`lc-emb-${tipo}-tampa`} x1="0" y1="0" x2="1" y2="1">
        <stop className="lc-emb-c1" offset="0" /><stop className="lc-emb-c2" offset=".7" /><stop className="lc-emb-c3" offset="1" />
      </linearGradient>
    </defs>
    <g className="lc-emb-chamas">
        <path className="lc-emb-chama lc-emb-chama-a" d="M30 92 C18 72 30 58 34 44 C40 58 48 62 44 80 Z" />
        <path className="lc-emb-chama lc-emb-chama-b" d="M90 92 C102 72 90 58 86 44 C80 58 72 62 76 80 Z" />
        <path className="lc-emb-chama lc-emb-chama-c" d="M60 96 C40 80 48 54 60 34 C72 54 80 80 60 96 Z" />
      </g>
    <g className="lc-emb-bau">
      <rect className="lc-emb-corpo" x="26" y="62" width="68" height="36" rx="5" fill=${`url(#lc-emb-${tipo}-corpo)`} />
      <path className="lc-emb-tampa" d="M26 64 V52 Q26 38 40 38 H80 Q94 38 94 52 V64 Z" fill=${`url(#lc-emb-${tipo}-tampa)`} />
      <rect className="lc-emb-faixa" x="38" y="38" width="7" height="60" />
      <rect className="lc-emb-faixa" x="75" y="38" width="7" height="60" />
      <rect className="lc-emb-faixa" x="26" y="61" width="68" height="5" />
      <rect className="lc-emb-tranca" x="53" y="56" width="14" height="17" rx="3" />
      <circle className="lc-emb-furo" cx="60" cy="63" r="2.6" />
    </g>
    <g className="lc-emb-coroa">
        <path d="M40 34 L44 14 L53 26 L60 8 L67 26 L76 14 L80 34 Z" />
        <circle className="lc-emb-gema" cx="60" cy="26" r="3.4" />
        <circle className="lc-emb-gema" cx="47" cy="29" r="2.2" /><circle className="lc-emb-gema" cx="73" cy="29" r="2.2" />
      </g>
    <g className="lc-emb-faiscas">
      <path d="M100 30 l3 7 7 3 -7 3 -3 7 -3 -7 -7 -3 7 -3 Z" />
      <path className="lc-emb-faisca-2" d="M16 40 l2 5 5 2 -5 2 -2 5 -2 -5 -5 -2 5 -2 Z" />
    </g>
  </svg>`;
}

/** Arte de exemplo do banner: portal hexagonal girando, baú no centro e gemas de XP subindo. */
export function BannerPasseArte() {
  return html`<div className="lc-pass-arte lc-banner-arte" aria-hidden="true">
    <svg viewBox="0 0 320 240" focusable="false">
      <g className="lc-arte-portal">
        <polygon className="lc-arte-hex lc-arte-hex-fora" points="160,14 254,66 254,174 160,226 66,174 66,66" />
        <polygon className="lc-arte-hex lc-arte-hex-dentro" points="160,44 228,82 228,158 160,196 92,158 92,82" />
      </g>
      <g className="lc-arte-raios">
        ${[0, 45, 90, 135, 180, 225, 270, 315].map(angulo => html`<rect key=${angulo} x="158" y="40" width="4" height="34" rx="2"
          transform=${`rotate(${angulo} 160 120)`} />`)}
      </g>
      <g className="lc-arte-centro"><g transform="translate(100 64)"><${EmblemaTrilha} tamanho="120" /></g></g>
      <g className="lc-arte-gemas">
        ${[[54, 0], [96, 1.2], [226, .6], [268, 1.8], [140, 2.4], [190, 3]].map(([x, atraso]) => html`<g key=${x}
          className="lc-arte-gema" style=${{ "--atraso": `${atraso}s` }}>
          <path transform=${`translate(${x} 200)`} d="M0 -10 L8 0 L0 10 L-8 0 Z" />
        </g>`)}
      </g>
      <text className="lc-arte-xp lc-arte-msg" x="236" y="50">LVL UP!</text>
    </svg>
  </div>`;
}


/** Baú de madeira aberto, com luz e as miniaturas (último nível da trilha gratuita). */
export function BauMadeiraAberta({ minis = [] }) {
  return html`<span className="lc-bau-dourado lc-bau-madeira-aberta">
    <svg viewBox="0 0 120 110" aria-hidden="true" focusable="false">
      <g className="lc-bau-raios">
        <path d="M60 62 14 0h18z" /><path d="M60 62 50 0h20z" /><path d="M60 62 88 0h18z" />
        <path d="M60 62 0 16v16z" /><path d="M60 62 120 16v16z" />
      </g>
      <ellipse className="lc-bau-luz" cx="60" cy="60" rx="38" ry="12" />
      <path className="lc-mad-tampa" d="M18 58 27 26Q29 20 35 20H85Q91 20 93 26L102 58Z" />
      <path className="lc-our-dentro" d="M18 58H102L98 66H22Z" />
      <rect className="lc-mad-corpo" x="16" y="62" width="88" height="40" rx="4" />
      <path className="lc-mad-tabua" d="M16 76H104M16 89H104" />
      <rect className="lc-mad-ferro" x="28" y="62" width="7" height="40" />
      <rect className="lc-mad-ferro" x="85" y="62" width="7" height="40" />
      <rect className="lc-mad-tranca" x="52" y="66" width="16" height="16" rx="3" />
    </svg>
    ${minis.length ? html`<span className="lc-bau-minis">${minis.slice(0, 3).map((src, i) => html`<img key=${i} src=${src} alt="" decoding="async" />`)}</span>` : null}
  </span>`;
}

/** Baú da trilha Premium: dourado, aberto, com luz saindo e até 3 miniaturas dos melhores prêmios. */
export function BauDourado({ minis = [] }) {
  return html`<span className="lc-bau-dourado">
    <svg viewBox="0 0 120 110" aria-hidden="true" focusable="false">
      <g className="lc-bau-raios">
        <path d="M60 62 14 0h18z" /><path d="M60 62 50 0h20z" /><path d="M60 62 88 0h18z" />
        <path d="M60 62 0 16v16z" /><path d="M60 62 120 16v16z" />
      </g>
      <ellipse className="lc-bau-luz" cx="60" cy="60" rx="38" ry="12" />
      <path className="lc-our-tampa" d="M18 58 27 26Q29 20 35 20H85Q91 20 93 26L102 58Z" />
      <path className="lc-our-dentro" d="M18 58H102L98 66H22Z" />
      <rect className="lc-our-corpo" x="16" y="62" width="88" height="40" rx="5" />
      <rect className="lc-our-faixa" x="28" y="62" width="7" height="40" />
      <rect className="lc-our-faixa" x="85" y="62" width="7" height="40" />
      <rect className="lc-our-tranca" x="52" y="66" width="16" height="16" rx="3" />
    </svg>
    ${minis.length ? html`<span className="lc-bau-minis">${minis.slice(0, 3).map((src, i) => html`<img key=${i} src=${src} alt="" decoding="async" />`)}</span>` : null}
  </span>`;
}

/** Arte do banner de Missões: alvo com anéis girando, o "check" se desenhando e faíscas subindo. */
export function BannerMissoesArte() {
  return html`<div className="lc-pass-arte lc-missoes-arte lc-banner-arte" aria-hidden="true">
    <svg viewBox="0 0 320 240" focusable="false">
      <g className="lc-marte-alvo">
        <circle className="lc-marte-anel" cx="160" cy="120" r="96" />
        <circle className="lc-marte-anel lc-marte-anel-giro" cx="160" cy="120" r="72" />
        <circle className="lc-marte-anel lc-marte-anel-volta" cx="160" cy="120" r="48" />
        <path className="lc-marte-mira" d="M160 4V40M160 200V236M44 120H80M240 120H276" />
      </g>
      <g className="lc-marte-centro">
        <circle className="lc-marte-miolo" cx="160" cy="120" r="30" />
        <path className="lc-marte-check" d="M144 121 156 133 178 108" />
      </g>
      <g className="lc-marte-faiscas">
        ${[[58, 0], [100, 1.2], [222, .6], [266, 1.8], [136, 2.4], [192, 3]].map(([x, atraso]) => html`<g key=${x}
          className="lc-arte-gema" style=${{ "--atraso": `${atraso}s` }}>
          <path transform=${`translate(${x} 214)`} d="M0 -9 L7 0 L0 9 L-7 0 Z" />
        </g>`)}
      </g>
      <text className="lc-arte-xp lc-marte-xp lc-arte-msg" x="230" y="50">FEITO!</text>
    </svg>
  </div>`;
}
