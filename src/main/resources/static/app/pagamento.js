import { currency, html } from "./common.js";

// Logos: svg-credit-card-payment-icons (Apache 2.0) e Simple Icons (CC0). Cada marca pertence ao seu dono.
const CARDS = [["visa", "Visa"], ["mastercard", "Mastercard"], ["elo", "Elo"], ["amex", "American Express"], ["hipercard", "Hipercard"]];
const LOGOS = { pix: [["pix", "Pix"]], cartao: CARDS, provedor: [["mercadopago", "Mercado Pago"]] };

export function PaymentLogos({ of = ["pix", "cartao", "provedor"] }) {
  return html`<span className="lc-pay-logos">${of.flatMap(group => LOGOS[group]).map(([file, name]) =>
    html`<img key=${file} src=${`/app/pagamento/${file}.svg`} alt=${name} title=${name} width="38" height="24" loading="lazy" />`)}</span>`;
}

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
        <span><strong>${label}</strong><small>${option.indisponivel || hint}</small><${PaymentLogos} of=${[option.forma]} /></span>
        <span>${option.total != null ? html`<strong>${currency(option.total)}</strong>` : null}
          ${option.economia > 0 ? html`<small className="lc-payment-saving">Economize ${currency(option.economia)}</small>` : null}</span>
      </button>`;
    })}
  </div>`;
}
