import { useState } from "./vendor/react-bundle.js";
import { couponRules, couponValue, useStoreCoupons } from "./ofertas.js";
import { AppLink, currency, formatCep, getJson, html, readStorage } from "./common.js";

const PLACE_KEY = "level-commerce-cep";

/** CEP consultado nesta visita {cep, uf, cidade}: vale no carrinho e nos produtos, e some ao fechar a aba. */
export const rememberedPlace = () => readStorage(PLACE_KEY, null, sessionStorage);
export function rememberPlace(place) {
  try { sessionStorage.setItem(PLACE_KEY, JSON.stringify(place)); } catch {}
}

/** Frete do carrinho para quem ainda não tem endereço, sem precisar entrar na conta. */
export function CartShipping({ place, onPlace }) {
  const [cep, setCep] = useState("");
  const [editing, setEditing] = useState(!place);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const digits = cep.replace(/\D/g, "");
  async function submit(event) {
    event.preventDefault();
    setBusy(true); setError("");
    try {
      const found = await getJson(`/api/cep/${digits}`);
      const next = { cep: digits, uf: found.uf, cidade: found.localidade };
      rememberPlace(next); onPlace(next); setEditing(false); setCep("");
    } catch (failure) {
      setError(failure.status === 400 ? "CEP não encontrado. Confira os números." : "Não foi possível consultar o CEP agora. Tente de novo.");
    } finally { setBusy(false); }
  }
  if (!editing) return html`<p className="lc-cart-place">Frete para <strong>${place.cidade}/${place.uf}</strong> · <span>${formatCep(place.cep)}</span>
    <button type="button" className="lc-link-button" onClick=${() => setEditing(true)}>Trocar CEP</button></p>`;
  return html`<form className="lc-cart-cep" onSubmit=${submit}>
    <label>CEP para calcular frete e prazo<input inputMode="numeric" autoComplete="postal-code" placeholder="00000-000" maxLength="9" value=${cep} onChange=${event => setCep(event.target.value)} /></label>
    <button className="lc-btn lc-btn-soft" disabled=${busy || digits.length !== 8}>${busy ? "Calculando…" : "Calcular"}</button>
    ${error ? html`<p role="alert" className="lc-field-error">${error}</p>` : null}
  </form>`;
}

export function FreeShippingGoal({ quote }) {
  if (quote?.faltaFreteGratis == null) return null;
  const missing = Number(quote.faltaFreteGratis);
  if (!missing) return html`<p className="lc-free-shipping done" role="status"><strong>Você ganhou frete grátis</strong></p>`;
  const products = Number(quote.subtotal) + Number(quote.descontoPix) + Number(quote.descontoCombo || 0);
  return html`<div className="lc-free-shipping"><p role="status">Faltam <strong>${currency(missing)}</strong> em produtos para o <strong>frete grátis</strong>.</p>
    <span className="lc-free-shipping-bar" aria-hidden="true"><i style=${{ width: `${Math.round(products / (products + missing) * 100)}%` }}></i></span>
    <${AppLink} href="/catalogo">Ver mais produtos<//></div>`;
}

export function SavedItems({ items, onMove, onRemove }) {
  if (!items.length) return null;
  return html`<section className="lc-checkout-card lc-saved-items" aria-labelledby="salvos-titulo">
    <h2 id="salvos-titulo">Salvos para depois (${items.length})</h2>
    <ul>${items.map(item => html`<li key=${item.id}>
      <img src=${item.imagemUrl || "/images/sem-foto.png"} alt="" loading="lazy" onError=${event => {
        if (!event.currentTarget.src.endsWith("/images/sem-foto.png")) event.currentTarget.src = "/images/sem-foto.png";
      }} />
      <div><${AppLink} href=${`/produto/${item.id}`}>${item.nome}<//><strong>${currency(item.preco)}</strong>
        <p><button type="button" className="lc-link-button" aria-label=${`Mover para o carrinho: ${item.nome}`} onClick=${() => onMove(item.id)}>Mover para o carrinho</button>
          <button type="button" className="lc-link-button" aria-label=${`Remover dos salvos: ${item.nome}`} onClick=${() => onRemove(item.id)}>Remover</button></p></div>
    </li>`)}</ul>
  </section>`;
}

export function CartCoupons({ auth, onApply }) {
  const coupons = useStoreCoupons(auth);
  if (!coupons?.length) return null;
  return html`<div className="lc-cart-coupons"><h3>Cupons da loja</h3><ul>${coupons.map(coupon => html`<li key=${coupon.codigo}>
    <div><strong>${couponValue(coupon)}</strong> <span>${coupon.codigo}</span><small>${couponRules(coupon) || coupon.descricao}</small></div>
    <button type="button" className="lc-link-button" aria-label=${`Aplicar o cupom ${coupon.codigo}`} onClick=${() => onApply(coupon.codigo)}>Aplicar</button></li>`)}</ul></div>`;
}
