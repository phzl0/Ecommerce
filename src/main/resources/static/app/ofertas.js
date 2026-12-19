import { useEffect, useState } from "./vendor/react-bundle.js";
import { AppLink, ProductCard, buildLoginUrl, currency, dataBr, getJson, html } from "./common.js";

export function useStoreCoupons(auth) {
  const [coupons, setCoupons] = useState(null);
  useEffect(() => {
    if (!auth.ready) return;
    let active = true;
    getJson("/api/store/coupons").then(data => { if (active) setCoupons(data); }).catch(() => { if (active) setCoupons([]); });
    return () => { active = false; };
  }, [auth.ready, auth.authenticated]);
  return coupons;
}

export const couponValue = coupon => coupon.tipo === "PERCENTUAL"
  ? `${Number(coupon.valor).toLocaleString("pt-BR")}% OFF` : `${currency(coupon.valor)} OFF`;

export const couponRules = coupon => [
  Number(coupon.pedidoMinimo) > 0 && `Compras a partir de ${currency(coupon.pedidoMinimo)}`,
  coupon.descontoMaximo && `desconto de até ${currency(coupon.descontoMaximo)}`,
  coupon.apenasPrimeiraCompra && "só na primeira compra",
].filter(Boolean).join(" · ");

function Coupon({ coupon, auth, onUse, notify }) {
  const copy = () => navigator.clipboard.writeText(coupon.codigo)
    .then(() => notify("Código copiado", coupon.codigo)).catch(() => notify("Não foi possível copiar", `O código é ${coupon.codigo}.`, true));
  return html`<li className="lc-coupon"><strong>${couponValue(coupon)}</strong>
    <div><p>${coupon.descricao}</p><small>${[couponRules(coupon), `válido até ${dataBr(coupon.fimEm)}`].filter(Boolean).join(" · ")}</small></div>
    <div className="lc-coupon-actions">
      <button type="button" className="lc-coupon-code" aria-label=${`Copiar o código ${coupon.codigo}`} onClick=${copy}>${coupon.codigo}</button>
      ${auth.authenticated ? html`<button type="button" className="lc-btn lc-btn-primary" onClick=${() => onUse(coupon.codigo)}>Usar cupom</button>`
        : html`<${AppLink} href=${buildLoginUrl("/ofertas")} className="lc-btn lc-btn-primary">Entrar para usar<//>`}
    </div></li>`;
}

/** Cupons divulgados pela loja e produtos com desconto no Pix. */
export function OffersPage({ auth, onUseCoupon, notify }) {
  const coupons = useStoreCoupons(auth);
  const [data, setData] = useState(null);
  const [error, setError] = useState(false);
  useEffect(() => {
    let active = true;
    getJson("/api/store/catalog?pix=true").then(result => { if (active) setData(result); }).catch(() => { if (active) setError(true); });
    return () => { active = false; };
  }, []);
  return html`<main className="lc-page lc-offers-page">
    <header className="lc-store-heading"><h1>Ofertas</h1><p>Cupons e produtos com desconto no Pix.</p></header>
    ${coupons?.length ? html`<section aria-labelledby="cupons-titulo"><h2 id="cupons-titulo">Cupons</h2>
      <ul className="lc-coupon-list">${coupons.map(coupon => html`<${Coupon} key=${coupon.codigo} coupon=${coupon} auth=${auth} onUse=${onUseCoupon} notify=${notify} />`)}</ul>
      <p className="lc-checkout-note">O desconto vale para os produtos, não para o frete. ${auth.authenticated ? html`Os cupons do passe ficam em <${AppLink} href="/conta/beneficios">Meu Baú<//>.` : null}</p></section>` : null}
    <section aria-labelledby="pix-titulo"><h2 id="pix-titulo">Desconto no Pix</h2>
      ${error ? html`<p role="alert" className="lc-form-notice error">Não foi possível carregar as ofertas.</p>`
        : !data ? html`<p role="status">Carregando ofertas…</p>`
        : data.produtos.length ? html`<div className="lc-product-grid">${data.produtos.map(product => html`<${ProductCard} key=${product.id} product=${product} />`)}</div>
          <${AppLink} href="/catalogo?pix=true" className="lc-btn lc-btn-ghost">${data.temProxima ? `Ver as ${data.total} ofertas` : "Filtrar as ofertas"}<//>`
        : html`<div className="lc-empty-state"><p>Nenhum produto com desconto no Pix agora.</p><${AppLink} href="/catalogo" className="lc-btn lc-btn-primary">Ver catálogo<//></div>`}
    </section>
  </main>`;
}
