import { useEffect, useRef, useState } from "./vendor/react-bundle.js";
import { AppLink, buildLoginUrl, currency, formatCep, html, navigate, postJson, putJson, requireLogin } from "./common.js";
import { formatCpf } from "./experience.js";
import { CartCoupons, CartShipping, FreeShippingGoal, SavedItems, rememberedPlace } from "./sacola-blocos.js";

export function initialCheckoutForm() {
  return {
    nome: "",
    telefone: "",
    cep: "",
    endereco: "",
    numero: "",
    complemento: "",
    bairro: "",
    cidade: "",
    estado: "",
    pagamento: "pix",
    cupom: "",
  };
}

export function useCheckoutQuote(items, coupon, uf, pagamento) {
  const estado = /^[A-Za-z]{2}$/.test((uf || "").trim()) ? uf.trim().toUpperCase() : undefined;
  const body = JSON.stringify({
    itens: items.map(item => ({ produtoId: item.id, quantidade: item.quantity })),
    cupom: coupon.trim(),
    uf: estado,
    pagamento,
  });
  const [state, setState] = useState(null);
  const known = useRef({}); // último limite de estoque e tipo de entrega, enquanto o total é recalculado
  const hasItems = items.length > 0;

  useEffect(() => {
    if (!hasItems) return;
    let active = true;
    const timer = window.setTimeout(() => {
      postJson("/api/checkout/quote", JSON.parse(body))
        .then(quote => { known.current = { stock: quote.estoques, digital: quote.soDigital }; if (active) setState({ body, quote }); })
        .catch(error => { if (active) setState({ body, error: error.message || "Não foi possível calcular o total." }); });
    }, 200);
    return () => {
      active = false;
      window.clearTimeout(timer);
    };
  }, [body, hasItems]);

  return { ...known.current, ...(state?.body === body ? state : { loading: hasItems }) };
}

export function PurchaseTotals({ quote, loading, error }) {
  if (!quote) return html`<p className="lc-checkout-note" role=${error ? "alert" : "status"}>
    ${error || (loading ? "Calculando os valores da compra…" : "Nenhum produto nesta compra.")}
  </p>`;
  return html`
    <div className="lc-summary-line"><span>Subtotal</span><strong>${currency(Number(quote.subtotal) + Number(quote.descontoPix) + Number(quote.descontoCombo || 0))}</strong></div>
    ${Number(quote.descontoCombo) > 0 ? html`<div className="lc-summary-line lc-summary-discount"><span>Desconto compre junto</span><strong>− ${currency(quote.descontoCombo)}</strong></div>` : null}
    ${Number(quote.descontoPix) > 0 ? html`<div className="lc-summary-line lc-summary-discount"><span>Desconto no Pix</span><strong>− ${currency(quote.descontoPix)}</strong></div>` : null}
    <div className="lc-summary-line"><span>Frete</span><strong>${quote.precisaUf ? "A calcular" : Number(quote.frete) === 0 ? "Grátis" : currency(quote.frete)}</strong></div>
    ${quote.entrega ? html`<p className="lc-checkout-note lc-delivery-estimate"><strong>${quote.entrega.chegada}</strong>. ${quote.entrega.condicao}</p>` : null}
    ${Number(quote.desconto) > 0 ? html`<div className="lc-summary-line lc-summary-discount">
      <span>Desconto</span><strong>− ${currency(quote.desconto)}</strong>
    </div>` : null}
    <div className="lc-summary-line lc-summary-total"><span>Total</span><strong>${currency(quote.total)}</strong></div>
    ${Number(quote.economiaPix) > Number(quote.descontoPix) ? html`<p className="lc-price-pix" role="note">Pague com Pix e economize ${currency(quote.economiaPix)} nos produtos.</p>` : null}${quote.xpExtra > 0 ? html`<p className="lc-checkout-note">Esta compra concede +${quote.xpExtra} XP extra após o pagamento aprovado. Se houver reembolso, o progresso correspondente será revertido.</p>` : null}`;
}

export function CartPage({ items, saved, updateQuantity, removeItem, saveForLater, moveToCart, auth, address, coupon, setCoupon }) {
  const [draft, setDraft] = useState(coupon);
  const [place, setPlace] = useState(rememberedPlace);
  const applyCoupon = code => { setDraft(code); setCoupon(code); };
  const { quote, loading, error, stock } = useCheckoutQuote(items, coupon, address?.estado || place?.uf);
  const [adjusted, setAdjusted] = useState({});
  const soldOut = items.some(item => stock?.[item.id] === 0);
  // O estoque pode ter baixado desde que o produto entrou no carrinho.
  useEffect(() => {
    for (const item of items) {
      const limit = stock?.[item.id];
      if (!limit || item.quantity <= limit) continue;
      setAdjusted(current => ({ ...current, [item.id]: limit }));
      updateQuantity(item.id, limit);
    }
  }, [stock, items]);
  const addressHref = "/conta/endereco?voltar=sacola";

  return html`<main className="lc-page lc-cart-page">
    <header className="lc-section-header"><div>
      <h1>Meu carrinho</h1>
      <p>Revise os itens, a entrega e o total antes de seguir para o pagamento.</p>
    </div></header>
    ${!items.length ? html`<div className="lc-empty-state">
      <p>Seu carrinho ainda está vazio.</p>
      <${AppLink} href="/catalogo" className="lc-btn lc-btn-primary">Ver catálogo<//>
    </div><${SavedItems} items=${saved} onMove=${moveToCart} onRemove=${removeItem} />` : html`
      <div className="lc-cart-layout"><div className="lc-cart-main">
      <section className="lc-cart-list" aria-label="Produtos do carrinho">
        ${items.map(item => {
          const price = quote?.precos[item.id] ?? item.preco;
          const limit = stock?.[item.id] ?? 999;
          return html`<article key=${item.id} className="lc-cart-item" data-soldout=${limit === 0}>
            <img src=${item.imagemUrl || "/images/sem-foto.png"} alt="" loading="lazy" onError=${event => {
              if (!event.currentTarget.src.endsWith("/images/sem-foto.png")) event.currentTarget.src = "/images/sem-foto.png";
            }} />
            <div className="lc-cart-item-info">
              <${AppLink} href=${`/produto/${item.id}`}><strong>${item.nome}</strong><//>
              <span>${currency(price)} por unidade</span>
              ${limit === 0 ? html`<p className="lc-cart-limit" role="alert">Indisponível no momento. Remova para continuar.</p>`
                : adjusted[item.id] === limit && item.quantity === limit ? html`<p className="lc-cart-limit" role="status">Ajustamos para ${limit}: é o que temos em estoque.</p>`
                : item.quantity >= limit ? html`<p className="lc-cart-limit">${limit === 1 ? "Última unidade em estoque." : `Você já escolheu as ${limit} unidades em estoque.`}</p>` : null}
            </div>
            <div className="lc-cart-item-actions">
              <div className="lc-qty-row">
                <button type="button" aria-label=${`Diminuir quantidade de ${item.nome}`} disabled=${item.quantity <= 1}
                  onClick=${() => updateQuantity(item.id, item.quantity - 1)}>−</button>
                <span aria-label="Quantidade">${item.quantity}</span>
                <button type="button" aria-label=${`Aumentar quantidade de ${item.nome}`} disabled=${item.quantity >= Math.min(limit, 999)}
                  onClick=${() => updateQuantity(item.id, item.quantity + 1)}>+</button>
              </div>
              <span className="lc-cart-item-links"><button type="button" className="lc-link-button" onClick=${() => saveForLater(item.id)}>Salvar para depois</button>
                <button type="button" className="lc-link-button" onClick=${() => removeItem(item.id)}>Remover</button></span>
              <strong className="lc-cart-item-total">${currency(price * item.quantity)}</strong>
            </div>
          </article>`;
        })}
      </section>
        <${SavedItems} items=${saved} onMove=${moveToCart} onRemove=${removeItem} />
        <div className="lc-cart-options">
          <section className="lc-checkout-card" aria-labelledby="cart-address">
            <h2 id="cart-address">Endereço de entrega</h2>
            ${address ? html`<address>
              <strong>${address.endereco}, ${address.numero}${address.complemento ? ` · ${address.complemento}` : ""}</strong>
              <span>${address.bairro} · ${address.cidade} / ${address.estado} · ${formatCep(address.cep)}</span>
            </address>` : html`<${CartShipping} place=${place} onPlace=${setPlace} />`}
            <${AppLink} href=${auth.authenticated ? addressHref : buildLoginUrl(addressHref)}
              className="lc-btn lc-btn-ghost">${address ? "Alterar endereço" : "Adicionar endereço"}<//>
          </section>
          <section className="lc-checkout-card" aria-labelledby="cart-coupon">
            <h2 id="cart-coupon">Cupom</h2>
            ${auth.authenticated ? html`<form className="lc-cart-coupon-form" onSubmit=${event => {
              event.preventDefault();
              applyCoupon(draft.trim().toUpperCase());
            }}>
              <label>Cupom de desconto<input value=${draft} maxLength="60" placeholder="LC-..."
                onChange=${event => setDraft(event.target.value)} /></label>
              <button type="submit" className="lc-btn lc-btn-ghost" disabled=${!draft.trim()}>Aplicar cupom</button>
            </form>` : html`<${AppLink} href=${buildLoginUrl("/sacola")}>Entrar para aplicar cupom<//>`}
            ${coupon ? html`<div className="lc-cart-coupon-status">
              ${quote?.cupomErro ? html`<span role="alert">${quote.cupomErro}</span>` : quote
                ? html`<span role="status">Cupom aplicado: ${coupon}</span>` : null}
              <button type="button" className="lc-link-button" onClick=${() => { applyCoupon(""); }}>Limpar cupom</button>
            </div>` : auth.authenticated ? html`<${CartCoupons} auth=${auth} onApply=${applyCoupon} />` : null}
          </section>
        </div></div>
        <aside className="lc-cart-summary" aria-label="Resumo da compra">
          <h2>Resumo da compra</h2>
          <${FreeShippingGoal} quote=${quote} />
          <${PurchaseTotals} quote=${quote} loading=${loading} error=${error} />
          ${soldOut ? html`<p className="lc-checkout-note">O total não inclui os produtos indisponíveis.</p>` : null}
          <button type="button" className="lc-btn lc-btn-primary" disabled=${!quote || soldOut}
            onClick=${() => {
              if (quote.cupomErro) setCoupon("");
              navigate("/checkout");
            }}>Continuar para pagamento</button>
        </aside>
      </div>`}
  </main>`;
}

export function CompleteRegistration({ onDone, intro, askCpf = true }) {
  const [cpf, setCpf] = useState("");
  const [adult, setAdult] = useState(false);
  const [terms, setTerms] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  async function submit(event) {
    event.preventDefault();
    setBusy(true);
    setError("");
    try {
      await putJson("/api/account/cadastro", { cpf, maioridade: adult, aceiteTermos: terms });
      onDone();
    } catch (failure) {
      if (failure.code === "AUTH_REQUIRED") requireLogin();
      else setError(failure.message || "Não foi possível completar o cadastro.");
    } finally {
      setBusy(false);
    }
  }
  return html`<form className="lc-checkout-card lc-complete-registration" onSubmit=${submit}
    aria-labelledby="complete-registration-title">
    <h2 id="complete-registration-title">Complete seu cadastro</h2>
    <p>${intro || (askCpf ? "Para comprar, a conta precisa estar no nome de um adulto responsável, com CPF."
      : "Nossos termos de uso ou a política de privacidade mudaram. Confira e aceite para continuar comprando.")}</p>
    ${error ? html`<p className="lc-form-notice error" role="alert">${error}</p>` : null}
    ${askCpf ? html`<label>CPF do titular<input inputMode="numeric" autoComplete="off" required maxLength="14"
      placeholder="000.000.000-00" value=${cpf} onChange=${event => setCpf(formatCpf(event.target.value))} /></label>` : null}
    <label className="lc-check"><input type="checkbox" required checked=${adult}
      onChange=${event => setAdult(event.target.checked)} />
      Declaro que tenho 18 anos ou mais e sou responsável pelas compras feitas nesta conta.</label>
    <label className="lc-check"><input type="checkbox" required checked=${terms}
      onChange=${event => setTerms(event.target.checked)} />
      <span>Li e aceito os <a href="/termos" target="_blank" rel="noopener">Termos de uso</a> e a${" "}
      <a href="/privacidade" target="_blank" rel="noopener">Política de privacidade</a>.</span></label>
    <button type="submit" className="lc-btn lc-btn-primary" disabled=${busy}>${busy ? "Salvando…" : "Salvar e continuar"}</button>
  </form>`;
}
