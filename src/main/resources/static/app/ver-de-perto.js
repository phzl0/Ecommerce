import React, { useState } from "./vendor/react-bundle.js";
import { html } from "./common.js";

/** O visualizador (zoom e 3D) só baixa quando alguém abre. */
const Visualizador = React.lazy(() => import("./visualizador.js").then(m => ({ default: m.Visualizador })));

/** Monta o visualizador por cima da página; `dados` null = fechado. */
export function JanelaVisualizador({ dados, aoFechar }) {
  if (!dados) return null;
  // Fora do cartão de onde abriu, para não herdar cores, filtros nem cortes dele.
  return React.createPortal(html`<${React.Suspense} fallback=${null}><${Visualizador} ...${dados} aoFechar=${aoFechar} /><//>`,
    document.body);
}

/** Botão pequeno "Ver em 3D"/"Ver de perto" que abre o visualizador com os dados do prêmio ou produto. */
/** {olho}: ícone pequeno de olho, sem texto (lendários da trilha do passe, etapa 5 de 22/12/2026). */
export function BotaoVerDePerto({ titulo, angulos, fotos, arte, compacto = false, olho = false }) {
  const [aberto, setAberto] = useState(false);
  const tem3d = angulos && Object.keys(angulos).length > 0;
  return html`<button type="button" className=${`lc-ver-perto lc-claro${compacto ? " lc-ver-perto-compacto" : ""}${olho ? " lc-ver-perto-olho" : ""}`} data-3d=${tem3d ? "sim" : "nao"}
    aria-label=${`${tem3d ? "Ver em 3D" : "Ver de perto"}: ${titulo}`} title=${tem3d ? "Ver em 3D" : "Ver de perto"}
    onClick=${event => { event.preventDefault(); event.stopPropagation(); setAberto(true); }}>
    <svg viewBox="0 0 24 24" aria-hidden="true">${olho
      ? html`<path d="M2 12s3.6-6.5 10-6.5S22 12 22 12s-3.6 6.5-10 6.5S2 12 2 12Z" /><circle cx="12" cy="12" r="3" />`
      : tem3d
      ? html`<path d="M12 3 4 7.5v9L12 21l8-4.5v-9L12 3Zm0 0v9m0 0 8-4.5M12 12l-8-4.5" />`
      : html`<circle cx="10.5" cy="10.5" r="6.5" /><path d="m15.5 15.5 5 5M10.5 7.5v6M7.5 10.5h6" />`}</svg>
    ${olho ? null : html`<span>${tem3d ? "3D" : "Zoom"}</span>`}
  </button>
  ${aberto ? html`<${JanelaVisualizador} dados=${{ titulo, angulos, fotos, arte }} aoFechar=${() => setAberto(false)} />` : null}`;
}
