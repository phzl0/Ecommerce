import { html } from "./common.js";

// Marketplace, etapa 6: termômetro de reputação do vendedor, no formato do Mercado Livre (5 faixas de cor).
// A regra fica no servidor (ReputacaoVendedorService); aqui só se desenha.

export function Termometro({ nivel, rotulo }) {
  return html`<div className="lc-termometro" data-nivel=${nivel} role="img" aria-label=${`Reputação: ${rotulo}`}>
    ${[1, 2, 3, 4, 5].map(n => html`<span key=${n} data-faixa=${n} data-ativa=${nivel === n}></span>`)}
  </div>`;
}

export const vendasTexto = n => n >= 1000 ? `+${Math.floor(n / 1000)} mil vendas` : n >= 100 ? `+${Math.floor(n / 100) * 100} vendas`
  : n >= 10 ? `+${Math.floor(n / 10) * 10} vendas` : n === 1 ? "1 venda" : `${n} vendas`;

export function SeloLoja({ vendedor }) {
  return html`${vendedor.lojaOficial ? html`<span className="lc-selo-oficial">Loja oficial</span>` : null}
    ${vendedor.lider ? html`<span className="lc-selo-lider">LEVEL Líder</span>` : null}`;
}
