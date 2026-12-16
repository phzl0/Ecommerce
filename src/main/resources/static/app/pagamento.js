import { currency, html } from "./common.js";

const TEXTS = {
  pix: ["Pix", "Aprovação em poucos segundos"],
  cartao: ["Cartão de crédito", "Em até 12x, com juros"],
};

/** Pix ou cartão. {@code options}: forma, economia e, quando já há um pedido, total e motivo de indisponível. */
export function PaymentOptions({ options, value, onChange }) {
  return html`<div className="lc-payment-options" role="group" aria-label="Forma de pagamento">
    ${options.map(option => {
      const [label, hint] = TEXTS[option.forma];
      return html`<button key=${option.forma} type="button" disabled=${Boolean(option.indisponivel)} aria-pressed=${value === option.forma}
        className=${`lc-payment-option ${value === option.forma ? "ativo" : ""}`} onClick=${() => onChange(option.forma)}>
        <span><strong>${label}</strong><small>${option.indisponivel || hint}</small></span>
        <span>${option.total != null ? html`<strong>${currency(option.total)}</strong>` : null}
          ${option.economia > 0 ? html`<small className="lc-payment-saving">Economize ${currency(option.economia)}</small>` : null}</span>
      </button>`;
    })}
  </div>`;
}
