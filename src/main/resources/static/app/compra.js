import { useEffect, useRef, useState } from "./vendor/react-bundle.js";
import { AppLink, buildLoginUrl, currency, formatCep, getJson, html, navigate, postJson, putJson, requireLogin } from "./common.js";
import { AddressFields, Field, addressErrors, focusFirstError, sameAddress } from "./endereco.js";
import { formatCpf } from "./experience.js";

function initialCheckoutForm() {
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

function useCheckoutQuote(items, coupon, uf, pagamento) {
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

function PurchaseTotals({ quote, loading, error }) {
  if (!quote) return html`<p className="lc-checkout-note" role=${error ? "alert" : "status"}>
    ${error || (loading ? "Calculando os valores da compra…" : "Nenhum produto nesta compra.")}
  </p>`;
  return html`
    <div className="lc-summary-line"><span>Subtotal</span><strong>${currency(Number(quote.subtotal) + Number(quote.descontoPix))}</strong></div>
    ${Number(quote.descontoPix) > 0 ? html`<div className="lc-summary-line lc-summary-discount"><span>Desconto no Pix</span><strong>− ${currency(quote.descontoPix)}</strong></div>` : null}
    <div className="lc-summary-line"><span>Frete</span><strong>${quote.precisaUf ? "Informe o endereço" : Number(quote.frete) === 0 ? "Grátis" : currency(quote.frete)}</strong></div>
    ${quote.prazoMin ? html`<p className="lc-checkout-note lc-delivery-estimate">Chega em ${quote.prazoMin}${quote.prazoMax !== quote.prazoMin ? ` a ${quote.prazoMax}` : ""} dias úteis após a aprovação do pagamento.</p>` : null}
    ${Number(quote.desconto) > 0 ? html`<div className="lc-summary-line lc-summary-discount">
      <span>Desconto</span><strong>− ${currency(quote.desconto)}</strong>
    </div>` : null}
    <div className="lc-summary-line lc-summary-total"><span>Total</span><strong>${currency(quote.total)}</strong></div>
    ${Number(quote.economiaPix) > Number(quote.descontoPix) ? html`<p className="lc-price-pix" role="note">Pague com Pix e economize ${currency(quote.economiaPix)} nos produtos.</p>` : null}${quote.xpExtra > 0 ? html`<p className="lc-checkout-note">Esta compra concede +${quote.xpExtra} XP extra após o pagamento aprovado. Se houver reembolso, o progresso correspondente será revertido.</p>` : null}`;
}

export function CartPage({ items, updateQuantity, removeItem, auth, address, coupon, setCoupon }) {
  const [draft, setDraft] = useState(coupon);
  const { quote, loading, error, stock } = useCheckoutQuote(items, coupon, address?.estado);
  const [adjusted, setAdjusted] = useState({});
  const soldOut = items.some(item => stock?.[item.id] === 0);
  // O estoque pode ter baixado desde que o produto entrou na sacola.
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
      <h1>Minha sacola</h1>
      <p>Revise os itens, a entrega e o total antes de seguir para o pagamento.</p>
    </div></header>
    ${!items.length ? html`<div className="lc-empty-state">
      <p>Sua sacola ainda está vazia.</p>
      <${AppLink} href="/catalogo" className="lc-btn lc-btn-primary">Ver catálogo<//>
    </div>` : html`
      <div className="lc-cart-layout"><div className="lc-cart-main">
      <section className="lc-cart-list" aria-label="Produtos da sacola">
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
              <button type="button" className="lc-link-button" onClick=${() => removeItem(item.id)}>Remover</button>
              <strong className="lc-cart-item-total">${currency(price * item.quantity)}</strong>
            </div>
          </article>`;
        })}
      </section>
        <div className="lc-cart-options">
          <section className="lc-checkout-card" aria-labelledby="cart-address">
            <h2 id="cart-address">Endereço de entrega</h2>
            ${address ? html`<address>
              <strong>${address.endereco}, ${address.numero}${address.complemento ? ` · ${address.complemento}` : ""}</strong>
              <span>${address.bairro} · ${address.cidade} / ${address.estado} · ${formatCep(address.cep)}</span>
            </address>` : html`<p className="lc-checkout-note">Escolha onde quer receber a compra.</p>`}
            <${AppLink} href=${auth.authenticated ? addressHref : buildLoginUrl(addressHref)}
              className="lc-btn lc-btn-ghost">${address ? "Alterar endereço" : "Adicionar endereço"}<//>
          </section>
          <section className="lc-checkout-card" aria-labelledby="cart-coupon">
            <h2 id="cart-coupon">Cupom</h2>
            ${auth.authenticated ? html`<form className="lc-cart-coupon-form" onSubmit=${event => {
              event.preventDefault();
              const code = draft.trim().toUpperCase();
              setDraft(code);
              setCoupon(code);
            }}>
              <label>Cupom de desconto<input value=${draft} maxLength="60" placeholder="LC-..."
                onChange=${event => setDraft(event.target.value)} /></label>
              <button type="submit" className="lc-btn lc-btn-ghost" disabled=${!draft.trim()}>Aplicar cupom</button>
            </form>` : html`<${AppLink} href=${buildLoginUrl("/sacola")}>Entrar para aplicar cupom<//>`}
            ${coupon ? html`<div className="lc-cart-coupon-status">
              ${quote?.cupomErro ? html`<span role="alert">${quote.cupomErro}</span>` : quote
                ? html`<span role="status">Cupom aplicado: ${coupon}</span>` : null}
              <button type="button" className="lc-link-button" onClick=${() => { setCoupon(""); setDraft(""); }}>Limpar cupom</button>
            </div>` : null}
          </section>
        </div></div>
        <aside className="lc-cart-summary" aria-label="Resumo da compra">
          <h2>Resumo da compra</h2>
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

export function CheckoutPage({ items, auth, clearCart, address, addresses, initialCoupon, onAuthRefresh, immediate }) {
  const [paymentConfig, setPaymentConfig] = useState(null);
  useEffect(() => {
    if (auth.authenticated)
      getJson("/api/checkout/config")
        .then(setPaymentConfig)
        .catch(() => {});
  }, [auth.authenticated]);
  const [form, setForm] = useState(() => ({ ...initialCheckoutForm(), nome: auth.nome || "", ...address, cupom: initialCoupon }));
  const [errors, setErrors] = useState({});
  const [saveAddress, setSaveAddress] = useState(true);
  const deliveryCard = useRef(null);
  const update = patch => {
    setForm(current => ({ ...current, ...patch }));
    setErrors(current => Object.fromEntries(Object.entries(current).filter(([field]) => !(field in patch))));
  };
  // Abrindo o checkout direto, a conta e o endereço chegam depois da tela.
  useEffect(() => {
    setForm(current => ({ ...(address && !current.cep && !current.endereco ? { ...current, ...address } : current), nome: current.nome || auth.nome || "" }));
  }, [address?.id, auth.nome]);
  const [submitting, setSubmitting] = useState(false);
  const [message, setMessage] = useState("");
  const { quote, loading, error: quoteError, stock, digital } = useCheckoutQuote(items, form.cupom, form.estado, form.pagamento);
  const short = items.filter(item => stock && item.quantity > (stock[item.id] ?? 0));
  const newAddress = addresses.length < 10 && !addresses.some(saved => sameAddress(saved, form));

  const checkoutAttempt = useRef(null);
  const requestInProgress = useRef(false);
  const submitCheckout = async () => {
    if (requestInProgress.current) return;
    const invalid = digital ? {} : addressErrors(form, true);
    setErrors(invalid);
    if (Object.keys(invalid).length) {
      setMessage("Confira os campos destacados.");
      focusFirstError(deliveryCard.current);
      return;
    }
    requestInProgress.current = true;
    setSubmitting(true);
    setMessage("");
    try {
      const fingerprint = JSON.stringify({
        form,
        items: items.map((i) => ({ id: i.id, quantity: i.quantity })),
      });
      if (checkoutAttempt.current?.fingerprint !== fingerprint) {
        checkoutAttempt.current = { fingerprint, id: window.crypto.randomUUID() };
      }
      const response = await postJson("/api/checkout/orders", {
        idempotencyKey: checkoutAttempt.current.id,
        ...(digital ? {} : { nome: form.nome, telefone: form.telefone, cep: form.cep, endereco: form.endereco, numero: form.numero,
          complemento: form.complemento, bairro: form.bairro, cidade: form.cidade, estado: form.estado, salvarEndereco: newAddress && saveAddress }),
        pagamento: form.pagamento,
        cupom: form.cupom || "",
        itens: items.map((item) => ({
          produtoId: item.id,
          quantidade: item.quantity,
        })),
      });
      clearCart();
      window.location.href = response.redirectUrl;
    } catch (error) {
      if (error.code === "AUTH_REQUIRED") {
        requireLogin();
        return;
      }
      if (error.code === "CADASTRO_INCOMPLETO") {
        onAuthRefresh?.();
        return;
      }
      if (error.campos && !digital) {
        setErrors(error.campos);
        focusFirstError(deliveryCard.current);
      }
      setMessage(
        error.status === 400 ? error.message : "Não foi possível iniciar o pagamento agora.",
      );
    } finally {
      requestInProgress.current = false;
      setSubmitting(false);
    }
  };

  return html`
    <main className="lc-page lc-checkout-page">
      <section className="lc-checkout-shell">
        <div className="lc-checkout-main">
          <div className="lc-section-header">
            <div>
              <h1>Finalizar compra</h1>
              <p>${digital ? "Confira os itens e escolha como pagar." : "Informe onde receber e confira as condições da compra."}</p>
            </div>
          </div>
          ${auth.authenticated && !auth.cadastroCompleto
            ? html`<${CompleteRegistration} askCpf=${auth.cpfPendente} onDone=${() => onAuthRefresh?.()} />` : null}
          ${digital ? html`<section className="lc-checkout-card" aria-labelledby="checkout-delivery">
            <h2 id="checkout-delivery"><span className="lc-checkout-step" aria-hidden="true">1</span> Entrega digital</h2>
            <p>Não precisa de endereço. O acesso fica em <strong>Minha conta › Produtos digitais</strong> assim que o pagamento for aprovado.</p>
          </section>` : digital === undefined && items.length && !quoteError ? html`<section className="lc-checkout-card"><p role="status">Carregando a entrega…</p></section>`
          : html`<section className="lc-checkout-card" aria-labelledby="checkout-delivery" ref=${deliveryCard}>
            <h2 id="checkout-delivery"><span className="lc-checkout-step" aria-hidden="true">1</span> Endereço de entrega</h2>
            ${addresses.length ? html`<div className="lc-address-choices" role="group" aria-label="Endereços salvos">
              ${addresses.map(saved => html`<button key=${saved.id} type="button" className="lc-address-choice"
                aria-pressed=${sameAddress(form, saved)}
                onClick=${() => update(saved)}>
                <strong>${saved.apelido || `${saved.endereco}, ${saved.numero}`}</strong>
                <span>${saved.apelido ? `${saved.endereco}, ${saved.numero} · ` : ""}${saved.cidade} / ${saved.estado}</span></button>`)}
            </div>` : null}
            <div className="lc-form-grid two">
              <${Field} name="nome" label="Nome completo" maxLength="120" autoComplete="name" error=${errors.nome}
                value=${form.nome} onChange=${event => update({ nome: event.target.value })} />
              <${Field} name="telefone" label="Telefone" type="tel" maxLength="20" autoComplete="tel-national" placeholder="(11) 99999-9999" error=${errors.telefone}
                value=${form.telefone} onChange=${event => update({ telefone: event.target.value })} />
            </div>
            <${AddressFields} values=${form} onChange=${update} errors=${errors} />
            ${auth.authenticated && newAddress ? html`<label className="lc-check"><input type="checkbox" checked=${saveAddress}
              onChange=${event => setSaveAddress(event.target.checked)} />Salvar este endereço na minha conta</label>` : null}
          </section>`}
          <section className="lc-checkout-card" aria-labelledby="checkout-payment">
            <h2 id="checkout-payment"><span className="lc-checkout-step" aria-hidden="true">2</span> Pagamento</h2>
            <label
              >Cupom da sua coleção<input
                value=${form.cupom || ""}
                maxlength="60"
                onChange=${(e) => setForm({ ...form, cupom: e.target.value })}
                placeholder="LC-..."
            /></label>
            <p className="lc-checkout-note">
              ${quote?.cupomErro || (Number(quote?.desconto) > 0
                ? "Cupom aplicado." : "O desconto aparece no resumo depois da validação.")}
            </p>
            <h3>Forma de pagamento</h3>
            <p className="lc-checkout-note">Ganhos de XP, VIP e eventos dependem do pagamento aprovado e das regras de cada campanha. Reembolsos podem reverter esses ganhos e recalcular seu progresso.</p>
            ${paymentConfig && !paymentConfig.enabled ? html`<p role="status" className="lc-checkout-note">Modo demonstração: nenhuma cobrança será feita. O pedido será salvo como pendente para testar a jornada.</p>` : null}
            <div className="lc-payment-options">
              ${[
                ["pix", "Pix"],
                ["cartao", "Cartão de crédito"],
              ].map(
                ([value, label]) => html`
                  <button
                    key=${value}
                    className=${`lc-payment-option ${form.pagamento === value ? "ativo" : ""}`}
                    onClick=${() => setForm({ ...form, pagamento: value })}
                    aria-pressed=${form.pagamento === value}
                    type="button"
                  >
                    ${label}
                  </button>
                `,
              )}
            </div>
            <p className="lc-checkout-note">
              ${
                auth.authenticated
                  ? "Confira o total antes de continuar. O pedido ficará disponível na sua conta."
                  : "Entre na sua conta para concluir a compra e iniciar o pagamento."
              }
            </p>
          </section>
        </div>
        <aside className="lc-cart-summary" aria-label="Resumo da compra">
          <h2>Resumo da compra</h2>
          ${items.map(
            (item) => html`
              <div key=${item.id} className="lc-checkout-item">
                <img src=${item.imagemUrl || "/images/sem-foto.png"} alt=""
                  onError=${event => {
                    if (!event.currentTarget.src.endsWith("/images/sem-foto.png")) event.currentTarget.src = "/images/sem-foto.png";
                  }} />
                <div><span>${item.nome}</span><small>Quantidade ${item.quantity}</small></div>
                <strong>${currency((quote?.precos[item.id] ?? item.preco) * item.quantity)}</strong>
              </div>
            `,
          )}
          ${quoteError && message ? null : html`<${PurchaseTotals} quote=${quote} loading=${loading} error=${quoteError} />`}
          ${message ? html`<p className="lc-checkout-note" role="alert">${message}</p>` : null}
          ${short.length ? html`<p className="lc-cart-limit" role="alert">${short.map(item => stock[item.id]
            ? `${item.nome}: só temos ${stock[item.id]} em estoque.` : `${item.nome} está indisponível.`).join(" ")}
            ${" "}<${AppLink} href=${immediate ? `/produto/${short[0].id}` : "/sacola"}>${immediate ? "Voltar ao produto" : "Ajustar na sacola"}<//></p>` : null}
          ${
            auth.authenticated
              ? html`<button
                  className="lc-btn lc-btn-primary"
                  onClick=${submitCheckout}
                  disabled=${submitting || items.length === 0 || short.length > 0 || !auth.cadastroCompleto}
                >
                  ${submitting ? "Enviando..." : paymentConfig && !paymentConfig.enabled ? "Criar pedido de demonstração" : "Ir para pagamento"}
                </button>`
              : html`<${AppLink}
                  href=${buildLoginUrl()}
                  className="lc-btn lc-btn-primary"
                  >Entrar para pagar<//
                >`
          }
        </aside>
      </section>
    </main>
  `;
}
