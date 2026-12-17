import { useEffect, useRef, useState } from "./vendor/react-bundle.js";
import { AppLink, buildLoginUrl, currency, formatCep, getJson, html, postJson, requireLogin } from "./common.js";
import { AddressFields, Field, addressErrors, focusFirstError, sameAddress } from "./endereco.js";
import { CompleteRegistration, PurchaseTotals, initialCheckoutForm, useCheckoutQuote } from "./compra.js";
import { PaymentOptions } from "./pagamento.js";

const STEPS = ["entrega", "pagamento", "revisao"];

/** Uma etapa: aberta, concluída (só o resumo, com "Alterar") ou ainda por vir. */
function Step({ id, current, title, summary, onEdit, cardRef, children }) {
  const position = STEPS.indexOf(id), active = STEPS.indexOf(current);
  const state = position === active ? "atual" : position < active ? "feita" : "pendente";
  return html`<section className="lc-checkout-card lc-step" data-state=${state} aria-labelledby=${`checkout-${id}`} ref=${cardRef}>
    <header>
      <h2 id=${`checkout-${id}`} tabIndex="-1" aria-current=${state === "atual" ? "step" : undefined}>
        <span className="lc-checkout-step" aria-hidden="true">${state === "feita" ? "✓" : position + 1}</span> ${title}</h2>
      ${state === "feita" && onEdit ? html`<button type="button" className="lc-link-button" aria-label=${`Alterar ${title.toLowerCase()}`} onClick=${onEdit}>Alterar</button>` : null}
    </header>
    ${state === "atual" ? children : state === "feita" ? html`<div className="lc-step-summary">${summary}</div>` : null}
  </section>`;
}

export function CheckoutPage({ items, auth, clearCart, address, addresses, initialCoupon, onAuthRefresh, immediate }) {
  const [paymentConfig, setPaymentConfig] = useState(null);
  useEffect(() => {
    if (auth.authenticated) getJson("/api/checkout/config").then(setPaymentConfig).catch(() => {});
  }, [auth.authenticated]);
  const [form, setForm] = useState(() => ({ ...initialCheckoutForm(), nome: auth.nome || "", ...address, cupom: initialCoupon }));
  const [errors, setErrors] = useState({});
  const [saveAddress, setSaveAddress] = useState(true);
  const [chosenStep, setChosenStep] = useState("entrega");
  const [submitting, setSubmitting] = useState(false);
  const [message, setMessage] = useState("");
  const deliveryCard = useRef(null);
  const page = useRef(null);
  const update = patch => {
    setMessage("");
    setForm(current => ({ ...current, ...patch }));
    setErrors(current => Object.fromEntries(Object.entries(current).filter(([field]) => !(field in patch))));
  };
  // Abrindo o checkout direto, a conta e o endereço chegam depois da tela.
  useEffect(() => {
    setForm(current => ({ ...(address && !current.cep && !current.endereco ? { ...current, ...address } : current), nome: current.nome || auth.nome || "" }));
  }, [address?.id, auth.nome]);

  const { quote, loading, error: quoteError, stock, digital } = useCheckoutQuote(items, form.cupom, form.estado, form.pagamento);
  const short = items.filter(item => stock && item.quantity > (stock[item.id] ?? 0));
  const newAddress = addresses.length < 10 && !addresses.some(saved => sameAddress(saved, form));
  const step = digital && chosenStep === "entrega" ? "pagamento" : chosenStep;
  const checkoutAttempt = useRef(null);
  const requestInProgress = useRef(false);

  function goTo(next) {
    setMessage("");
    setChosenStep(next);
    window.requestAnimationFrame(() => {
      const heading = page.current?.querySelector(`#checkout-${next}`);
      heading?.focus({ preventScroll: true });
      heading?.closest(".lc-step")?.scrollIntoView({ block: "start", behavior: matchMedia("(prefers-reduced-motion: reduce)").matches ? "instant" : "smooth" });
    });
  }
  function confirmDelivery() {
    const invalid = addressErrors(form, true);
    setErrors(invalid);
    if (Object.keys(invalid).length) {
      setMessage("Confira os campos destacados.");
      focusFirstError(deliveryCard.current);
    } else goTo("pagamento");
  }

  async function submitCheckout() {
    if (requestInProgress.current) return;
    requestInProgress.current = true;
    setSubmitting(true);
    setMessage("");
    try {
      const fingerprint = JSON.stringify({ form, items: items.map(item => ({ id: item.id, quantity: item.quantity })) });
      if (checkoutAttempt.current?.fingerprint !== fingerprint) checkoutAttempt.current = { fingerprint, id: window.crypto.randomUUID() };
      const response = await postJson("/api/checkout/orders", {
        idempotencyKey: checkoutAttempt.current.id,
        ...(digital ? {} : { nome: form.nome, telefone: form.telefone, cep: form.cep, endereco: form.endereco, numero: form.numero,
          complemento: form.complemento, bairro: form.bairro, cidade: form.cidade, estado: form.estado, salvarEndereco: newAddress && saveAddress }),
        pagamento: form.pagamento,
        cupom: form.cupom || "",
        itens: items.map(item => ({ produtoId: item.id, quantidade: item.quantity })),
      });
      clearCart();
      window.location.href = response.redirectUrl;
    } catch (error) {
      if (error.code === "AUTH_REQUIRED") return requireLogin();
      if (error.code === "CADASTRO_INCOMPLETO") return onAuthRefresh?.();
      if (error.campos && !digital) {
        setChosenStep("entrega");
        setErrors(error.campos);
        focusFirstError(deliveryCard.current);
      }
      setMessage(error.status === 400 ? error.message : "Não foi possível iniciar o pagamento agora.");
    } finally {
      requestInProgress.current = false;
      setSubmitting(false);
    }
  }

  const demo = paymentConfig && !paymentConfig.enabled;
  const alert = message ? html`<p className="lc-cart-limit" role="alert">${message}</p>` : null;
  const deliverySummary = digital ? html`<p>Sem endereço: o acesso fica em <strong>Minha conta › Produtos digitais</strong> assim que o pagamento for aprovado.</p>`
    : html`<p><strong>${form.endereco}, ${form.numero}${form.complemento ? ` · ${form.complemento}` : ""}</strong><br />${form.bairro} · ${form.cidade} / ${form.estado} · ${formatCep(form.cep)}<br />Recebe: ${form.nome} · ${form.telefone}</p>`;

  return html`<main className="lc-page lc-checkout-page" ref=${page}>
    <section className="lc-checkout-shell">
      <div className="lc-checkout-main">
        <h1>Finalizar compra</h1>
        ${auth.ready && !auth.authenticated ? html`<section className="lc-checkout-card lc-checkout-login">
            <h2>Entre para continuar</h2>
            <p>Seu carrinho fica guardado. Com a conta você acompanha a entrega e fala com a loja.</p>
            <${AppLink} href=${buildLoginUrl()} className="lc-btn lc-btn-primary">Entrar para pagar<//>
          </section>`
        : auth.ready && !auth.cadastroCompleto ? html`<${CompleteRegistration} askCpf=${auth.cpfPendente} onDone=${() => onAuthRefresh?.()} />`
        : digital === undefined && items.length && !quoteError ? html`<section className="lc-checkout-card"><p role="status">Carregando a entrega…</p></section>`
        : html`
          <${Step} id="entrega" current=${step} title=${digital ? "Entrega digital" : "Endereço de entrega"} summary=${deliverySummary}
            onEdit=${digital ? null : () => goTo("entrega")} cardRef=${deliveryCard}>
            ${addresses.length ? html`<div className="lc-address-choices" role="group" aria-label="Endereços salvos">
              ${addresses.map(saved => html`<button key=${saved.id} type="button" className="lc-address-choice" aria-pressed=${sameAddress(form, saved)} onClick=${() => update(saved)}>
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
            ${newAddress ? html`<label className="lc-check"><input type="checkbox" checked=${saveAddress}
              onChange=${event => setSaveAddress(event.target.checked)} />Salvar este endereço na minha conta</label>` : null}
            ${alert}
            <button type="button" className="lc-btn lc-btn-primary" onClick=${confirmDelivery}>Continuar para o pagamento</button>
          <//>
          <${Step} id="pagamento" current=${step} title="Pagamento" onEdit=${() => goTo("pagamento")}
            summary=${html`<p><strong>${form.pagamento === "pix" ? "Pix" : "Cartão de crédito, em até 12x com juros"}</strong>${form.cupom?.trim() ? html`<br />Cupom ${form.cupom.trim().toUpperCase()}` : null}</p>`}>
            <${PaymentOptions} value=${form.pagamento} onChange=${pagamento => update({ pagamento })}
              options=${[{ forma: "pix", economia: Number(quote?.economiaPix || 0) }, { forma: "cartao" }]} />
            <label className="lc-checkout-coupon">Cupom de desconto<input value=${form.cupom || ""} maxLength="60" placeholder="LC-..."
              onChange=${event => update({ cupom: event.target.value })} /></label>
            ${form.cupom?.trim() && quote ? html`<p className=${quote.cupomErro ? "lc-cart-limit" : "lc-checkout-note"} role=${quote.cupomErro ? "alert" : "status"}>
              ${quote.cupomErro || "Cupom aplicado."}</p>` : null}
            <button type="button" className="lc-btn lc-btn-primary" onClick=${() => goTo("revisao")}>Revisar compra</button>
          <//>
          <${Step} id="revisao" current=${step} title="Revisão">
            ${quote?.entrega ? html`<p className="lc-delivery-estimate"><strong>${quote.entrega.chegada}</strong>. ${quote.entrega.condicao}</p>` : null}
            <p className="lc-review-total"><span>Você paga</span><strong>${quote ? currency(quote.total) : "…"}</strong></p>
            ${quote?.cupomErro && !message ? html`<p className="lc-cart-limit" role="alert">${quote.cupomErro}</p>` : null}
            ${demo ? html`<p role="status" className="lc-checkout-note">Modo demonstração: nenhuma cobrança será feita.</p>`
              : html`<p className="lc-checkout-note">O pagamento abre no ambiente seguro do Mercado Pago.</p>`}
            ${alert}
            <button type="button" className="lc-btn lc-btn-primary" onClick=${submitCheckout}
              disabled=${submitting || !items.length || !quote || short.length > 0}>
              ${submitting ? "Enviando…" : demo ? "Criar pedido de demonstração" : "Ir para pagamento"}</button>
            <p className="lc-checkout-note">XP, pontos VIP e eventos entram depois que o pagamento é aprovado e são recalculados se houver reembolso.</p>
          <//>`}
      </div>
      <aside className="lc-cart-summary" aria-label="Resumo da compra">
        <h2>Resumo da compra</h2>
        ${items.map(item => html`<div key=${item.id} className="lc-checkout-item">
          <img src=${item.imagemUrl || "/images/sem-foto.png"} alt="" loading="lazy" decoding="async" onError=${event => {
            if (!event.currentTarget.src.endsWith("/images/sem-foto.png")) event.currentTarget.src = "/images/sem-foto.png";
          }} />
          <div><span>${item.nome}</span><small>Quantidade ${item.quantity}</small></div>
          <strong>${currency((quote?.precos[item.id] ?? item.preco) * item.quantity)}</strong>
        </div>`)}
        <${PurchaseTotals} quote=${quote} loading=${loading} error=${quoteError} />
        ${short.length ? html`<p className="lc-cart-limit" role="alert">${short.map(item => stock[item.id]
          ? `${item.nome}: só temos ${stock[item.id]} em estoque.` : `${item.nome} está indisponível.`).join(" ")}
          ${" "}<${AppLink} href=${immediate ? `/produto/${short[0].id}` : "/sacola"}>${immediate ? "Voltar ao produto" : "Ajustar no carrinho"}<//></p>` : null}
      </aside>
    </section>
  </main>`;
}
