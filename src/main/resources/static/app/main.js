import React, {
  useEffect,
  useMemo,
  useRef,
  useState,
  createRoot,
} from "./vendor/react-bundle.js";

import {
  AppLink, ProductCard, SectionHeader, buildLoginUrl, currency, dataBr, formatCep, getCsrfToken, getJson, html, moveCarousel,
  navigate, parseRoute, postJson, putJson, readStorage, requireLogin, reviewMissionLabel, takeReviewReminder, trackPassAction,
} from "./common.js";
import { Footer, NavBar } from "./layout.js";
import { HomePage, ProductShelf } from "./home.js";
import { CatalogPage } from "./catalog.js";
import { ProductDetailPage } from "./product.js";
import { AuthPage, EventBadges, PassEvents, Icon, NotificationMenu, PasswordStrength, formatCpf } from "./experience.js";

const CART_KEY = "level-commerce-cart";
const BUY_NOW_KEY = "level-commerce-buy-now";
const PASS_GUIDE_INTERVAL = 5 * 60 * 1000;
const passGuideSeenAt = new Map();

function shouldShowPassGuide(accountId) {
  if (accountId == null) return false;
  const now = Date.now();
  const key = `level-commerce-pass-guide-${accountId}`;
  let previous = passGuideSeenAt.get(accountId) || 0;
  try { previous = Math.max(previous, Number(localStorage.getItem(key)) || 0); } catch {}
  if (previous <= now && now - previous < PASS_GUIDE_INTERVAL) return false;
  passGuideSeenAt.set(accountId, now);
  try { localStorage.setItem(key, String(now)); } catch {}
  return true;
}

function pendingReviewMissions(dashboard) {
  if (!dashboard) return [];
  return [...dashboard.missoesDiarias, ...dashboard.missoesSemanais, ...dashboard.missoesMensais]
    .filter(mission => mission.acao === "REVIEW_SUBMITTED" && !mission.concluida);
}

function useRoute() {
  const getRoute = () =>
    `${window.location.pathname}${window.location.search}${window.location.hash}`;
  const [route, setRoute] = useState(getRoute());

  useEffect(() => {
    const onChange = () => setRoute(getRoute());
    window.addEventListener("popstate", onChange);
    return () => window.removeEventListener("popstate", onChange);
  }, []);

  return route;
}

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

function cartItem(product, quantity) {
  return {
    id: product.id,
    nome: product.nome,
    preco: product.preco,
    imagemUrl: product.imagemUrl,
    quantity,
  };
}

function useLocalCart() {
  const [items, setItems] = useState(() => readStorage(CART_KEY, []));

  useEffect(() => {
    localStorage.setItem(CART_KEY, JSON.stringify(items));
  }, [items]);

  const addItem = (product, quantity = 1) => {
    setItems((current) => {
      const existing = current.find((item) => item.id === product.id);
      if (existing) {
        return current.map((item) =>
          item.id === product.id
            ? { ...item, quantity: item.quantity + quantity }
            : item,
        );
      }
      return [...current, cartItem(product, quantity)];
    });
  };

  const updateQuantity = (productId, nextQuantity) => {
    setItems((current) => {
      if (nextQuantity <= 0) {
        return current.filter((item) => item.id !== productId);
      }
      return current.map((item) =>
        item.id === productId ? { ...item, quantity: nextQuantity } : item,
      );
    });
  };

  const removeItem = (productId) => {
    setItems((current) => current.filter((item) => item.id !== productId));
  };

  const restoreItem = (item, index) => {
    setItems(current => current.some(entry => entry.id === item.id)
      ? current : [...current.slice(0, index), item, ...current.slice(index)]);
  };

  const clearCart = () => {
    localStorage.removeItem(CART_KEY);
    setItems([]);
  };

  const totalItems = items.reduce((sum, item) => sum + item.quantity, 0);
  return {
    items,
    totalItems,
    addItem,
    updateQuantity,
    removeItem,
    restoreItem,
    clearCart,
  };
}

function claimPassReward(rewardId, produtoId) {
  return postJson(`/api/pass/rewards/${rewardId}/claim`, { produtoId });
}

function orderStatusLabel(status) {
  const labels = {
    PENDENTE: "Pendente",
    CONFIRMADO: "Confirmado",
    ENVIADO: "Enviado",
    ENTREGUE: "Entregue",
    CANCELADO: "Cancelado",
  };
  return labels[status] || status;
}

function paymentStatusLabel(status) {
  const labels = {
    PENDENTE: "Pagamento pendente",
    APROVADO: "Pagamento aprovado",
    RECUSADO: "Pagamento recusado",
    CANCELADO: "Pagamento cancelado",
    REEMBOLSADO: "Pagamento reembolsado",
    SEM_PAGAMENTO: "Pagamento nao iniciado",
    ISENTO: "Entrega gratuita de recompensa",
    TROCA_ISENTA: "Troca sem cobrança",
  };
  return labels[status] || status;
}

function paymentMethodLabel(method) {
  const labels = {
    PIX: "Pix",
    BOLETO: "Boleto",
    CARTAO_CREDITO: "Cartao de credito",
    CARTAO_DEBITO: "Cartao de debito",
  };
  return labels[method] || "Nao definido";
}

function usePassOverview(auth) {
  const [state, setState] = useState(null);
  const account = auth.authenticated ? auth.id : "visitor";

  useEffect(() => {
    if (!auth.ready) return;
    let active = true;
    const request = auth.authenticated
      ? trackPassAction("CHECKIN").then(() => getJson("/api/pass/current"))
      : getJson("/api/pass/preview");
    request.then(data => {
      if (active) setState({ account, data, error: "" });
    }).catch(() => {
      if (active) setState({ account, data: null, error: "Não foi possível carregar o passe." });
    });
    return () => { active = false; };
  }, [auth.ready, auth.authenticated, account]);

  const data = state?.account === account ? state.data : null;
  return {
    pass: auth.authenticated ? data : null,
    levels: auth.authenticated ? data?.niveis : data,
    error: state?.account === account ? state.error : "",
    updatePass: update => setState(current => ({ ...current, data: update(current.data) })),
  };
}

function AccountPage({ auth }) {
  const options = auth.authenticated ? [
    ["/pedidos", "Meus pedidos", "Acompanhe pagamentos, envios e entregas.", "box"],
    ["/conta/endereco", "Endereço de entrega", "Gerencie o endereço usado nas suas compras.", "pin"],
    ["/perfil", "Dados da conta", "Atualize seu nome e sua senha.", "user"],
    ["/conta/digitais", "Meus produtos digitais", "Abra os códigos e arquivos que você comprou.", "key"],
    ["/passe", "Passe LEVEL", "Acompanhe sua temporada, seus níveis e missões.", "star"],
    ["/conta/beneficios", "Cupons e recompensas", "Veja e use os benefícios que você resgatou.", "gift"],
  ] : [
    ["/login", "Entrar", "Acesse seus pedidos e dados da conta.", "user"],
    ["/cadastro", "Criar conta", "Cadastre-se para acompanhar compras e benefícios.", "check"],
    ["/catalogo", "Explorar catálogo", "Continue navegando pela loja.", "search"],
  ];

  return html`<main className="lc-page lc-account-page">
    <header className="lc-store-heading">
      <h1>Minha conta</h1>
      ${auth.authenticated ? html`<p>${auth.nome} · ${auth.email}</p>` : null}
    </header>
    <nav className="lc-account-menu" aria-label="Opções da conta">
      ${options.map(([href, title, description, icon]) => html`
        <${AppLink} key=${href} href=${href} className="lc-account-tile">
          <${Icon} name=${icon} /><span><strong>${title}</strong><small>${description}</small></span>
        <//>`)}
    </nav>
    ${auth.authenticated ? html`<form action="/auth/logout" method="post" className="lc-account-exit">
      <input type="hidden" name="_csrf" value=${getCsrfToken()} />
      <button type="submit" className="lc-btn lc-btn-ghost">Sair da conta</button>
    </form>` : null}
  </main>`;
}

const addressFields = [
  ["cep", "CEP", 9, "postal-code"], ["endereco", "Rua ou avenida", 120, "address-line1"],
  ["numero", "Número", 20], ["complemento", "Complemento (opcional)", 80, "address-line2"],
  ["bairro", "Bairro", 80], ["cidade", "Cidade", 80, "address-level2"], ["estado", "UF", 2, "address-level1"],
];

function AddressPage({ address, onSaved, notify, backHref = "/conta" }) {
  const [form, setForm] = useState(() => ({ ...address }));
  const [editing, setEditing] = useState(false);
  const [error, setError] = useState("");
  const [saving, setSaving] = useState(false);
  const values = editing ? form : (address || {});

  async function save(event) {
    event.preventDefault();
    setSaving(true);
    setError("");
    try {
      const saved = await putJson("/api/account/address", values);
      onSaved(saved);
      setEditing(false);
      notify("Endereço salvo", `${saved.cidade} · ${formatCep(saved.cep)}`);
    } catch (failure) {
      if (failure.code === "AUTH_REQUIRED") requireLogin("/conta/endereco");
      else setError(failure.message || "Não foi possível salvar o endereço.");
    } finally {
      setSaving(false);
    }
  }

  return html`<main className="lc-page lc-account-page">
    <header className="lc-store-heading">
      <${AppLink} href=${backHref}>${backHref === "/sacola" ? "‹ Minha sacola" : "‹ Minha conta"}<//>
      <h1>Endereço de entrega</h1>
      <p>Salve um endereço padrão para usar nas suas compras.</p>
    </header>
    <form className="lc-checkout-card lc-address-form" onSubmit=${save}>
      <div className="lc-form-grid two">
        ${addressFields.map(([field, label, max, autocomplete]) => html`
          <label key=${field}>${label}<input value=${values[field] || ""} maxLength=${max}
            autoComplete=${autocomplete} required=${field !== "complemento"}
            inputMode=${field === "cep" ? "numeric" : undefined}
            pattern=${field === "cep" ? "[0-9]{5}-?[0-9]{3}" : undefined}
            onChange=${event => {
              setEditing(true);
              setForm({ ...values, [field]: event.target.value });
            }} /></label>`)}
      </div>
      ${error ? html`<p role="alert" className="lc-form-notice error">${error}</p>` : null}
      <button type="submit" className="lc-btn lc-btn-primary" disabled=${saving}>
        ${saving ? "Salvando…" : "Salvar endereço"}
      </button>
    </form>
  </main>`;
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
  const hasItems = items.length > 0;

  useEffect(() => {
    if (!hasItems) return;
    let active = true;
    const timer = window.setTimeout(() => {
      postJson("/api/checkout/quote", JSON.parse(body))
        .then(quote => { if (active) setState({ body, quote }); })
        .catch(error => { if (active) setState({ body, error: error.message || "Não foi possível calcular o total." }); });
    }, 200);
    return () => {
      active = false;
      window.clearTimeout(timer);
    };
  }, [body, hasItems]);

  return state?.body === body ? state : { loading: hasItems };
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

function CartPage({ items, updateQuantity, removeItem, auth, address, coupon, setCoupon }) {
  const [draft, setDraft] = useState(coupon);
  const { quote, loading, error } = useCheckoutQuote(items, coupon, address?.estado);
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
          return html`<article key=${item.id} className="lc-cart-item">
            <img src=${item.imagemUrl || "/images/sem-foto.png"} alt="" loading="lazy" onError=${event => {
              if (!event.currentTarget.src.endsWith("/images/sem-foto.png")) event.currentTarget.src = "/images/sem-foto.png";
            }} />
            <div className="lc-cart-item-info">
              <${AppLink} href=${`/produto/${item.id}`}><strong>${item.nome}</strong><//>
              <span>${currency(price)} por unidade</span>
            </div>
            <div className="lc-cart-item-actions">
              <div className="lc-qty-row">
                <button type="button" aria-label=${`Diminuir quantidade de ${item.nome}`} disabled=${item.quantity <= 1}
                  onClick=${() => updateQuantity(item.id, item.quantity - 1)}>−</button>
                <span aria-label="Quantidade">${item.quantity}</span>
                <button type="button" aria-label=${`Aumentar quantidade de ${item.nome}`} disabled=${item.quantity >= 999}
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
          <button type="button" className="lc-btn lc-btn-primary" disabled=${!quote}
            onClick=${() => {
              if (quote.cupomErro) setCoupon("");
              navigate("/checkout");
            }}>Continuar para pagamento</button>
        </aside>
      </div>`}
  </main>`;
}

function CompleteRegistration({ onDone, intro, askCpf = true }) {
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

function CheckoutPage({ items, auth, clearCart, address, initialCoupon, onAuthRefresh }) {
  const [paymentConfig, setPaymentConfig] = useState(null);
  useEffect(() => {
    if (auth.authenticated)
      getJson("/api/checkout/config")
        .then(setPaymentConfig)
        .catch(() => {});
  }, [auth.authenticated]);
  const [form, setForm] = useState(() => ({ ...initialCheckoutForm(), ...address, cupom: initialCoupon }));
  const [submitting, setSubmitting] = useState(false);
  const [message, setMessage] = useState("");
  const { quote, loading, error: quoteError } = useCheckoutQuote(items, form.cupom, form.estado, form.pagamento);

  const checkoutAttempt = useRef(null);
  const requestInProgress = useRef(false);
  const submitCheckout = async () => {
    if (requestInProgress.current) return;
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
        nome: form.nome,
        telefone: form.telefone,
        cep: form.cep,
        endereco: form.endereco,
        numero: form.numero,
        complemento: form.complemento,
        bairro: form.bairro,
        cidade: form.cidade,
        estado: form.estado,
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
              <p>Informe onde receber e confira as condições da compra.</p>
            </div>
          </div>
          ${auth.authenticated && !auth.cadastroCompleto
            ? html`<${CompleteRegistration} askCpf=${auth.cpfPendente} onDone=${() => onAuthRefresh?.()} />` : null}
          <section className="lc-checkout-card" aria-labelledby="checkout-delivery">
            <h2 id="checkout-delivery"><span className="lc-checkout-step" aria-hidden="true">1</span> Endereço de entrega</h2>
            ${address ? html`<button type="button" className="lc-btn lc-btn-ghost lc-use-address"
              onClick=${() => setForm(current => ({ ...current, ...address }))}>Usar endereço salvo</button>` : null}
            <div className="lc-form-grid two">
              <label
                >Nome completo<input
                  value=${form.nome}
                  onChange=${(e) => setForm({ ...form, nome: e.target.value })}
              /></label>
              <label
                >Telefone<input
                  value=${form.telefone}
                  onChange=${(e) => setForm({ ...form, telefone: e.target.value })}
              /></label>
            </div>
            <div className="lc-form-grid two">
              <label
                >CEP<input
                  value=${form.cep}
                  onChange=${(e) => setForm({ ...form, cep: e.target.value })}
              /></label>
              <label
                >Endereço<input
                  value=${form.endereco}
                  onChange=${(e) => setForm({ ...form, endereco: e.target.value })}
              /></label>
            </div>
            <div className="lc-form-grid three">
              <label
                >Número<input
                  value=${form.numero}
                  onChange=${(e) => setForm({ ...form, numero: e.target.value })}
              /></label>
              <label
                >Complemento<input
                  value=${form.complemento}
                  onChange=${(e) => setForm({ ...form, complemento: e.target.value })}
              /></label>
              <label
                >Bairro<input
                  value=${form.bairro}
                  onChange=${(e) => setForm({ ...form, bairro: e.target.value })}
              /></label>
            </div>
            <div className="lc-form-grid two">
              <label
                >Cidade<input
                  value=${form.cidade}
                  onChange=${(e) => setForm({ ...form, cidade: e.target.value })}
              /></label>
              <label
                >Estado<input
                  value=${form.estado}
                  onChange=${(e) => setForm({ ...form, estado: e.target.value })}
              /></label>
            </div>
          </section>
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
          ${
            auth.authenticated
              ? html`<button
                  className="lc-btn lc-btn-primary"
                  onClick=${submitCheckout}
                  disabled=${submitting || items.length === 0 || !auth.cadastroCompleto}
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

function ProfileProgress() {
  const [dashboard, setDashboard] = useState(null);
  const [error, setError] = useState("");

  useEffect(() => {
    let active = true;
    getJson("/api/pass/current")
      .then(data => { if (active) setDashboard(data); })
      .catch(() => { if (active) setError("Não foi possível carregar seu progresso."); });
    return () => { active = false; };
  }, []);

  if (error) return html`<p role="alert" className="lc-form-notice error">${error}</p>`;
  if (!dashboard) return html`<p role="status">Carregando progresso…</p>`;

  const completed = [
    ...dashboard.missoesDiarias, ...dashboard.missoesSemanais, ...dashboard.missoesMensais,
  ].filter(mission => mission.concluida).length;
  const rewards = dashboard.niveis.filter(reward => reward.disponivelParaResgate && !reward.resgatado).length;
  const history = dashboard.historico.slice(0, 6);
  const maxXp = Math.max(1, ...history.map(entry => entry.xpGanho));

  return html`<div className="lc-profile-progress">
    <div className="lc-profile-progress-heading">
      <div><h2>Seu progresso</h2><p>${dashboard.temporadaNome} · ${dashboard.temporadaPeriodo}</p></div>
      <${AppLink} href="/passe" className="lc-btn lc-btn-primary">Abrir passe<//>
    </div>
    <dl className="lc-profile-metrics">
      <div><dt>XP na temporada</dt><dd>${dashboard.xpTotal}</dd></div>
      <div><dt>Nível atual</dt><dd>${dashboard.nivelAtual}<small> / ${dashboard.totalNiveis}</small></dd></div>
      <div><dt>Missões concluídas</dt><dd>${completed}</dd></div>
      <div><dt>Prêmios disponíveis</dt><dd>${rewards}</dd></div>
    </dl>
    <div className="lc-profile-level-progress">
      <strong>${dashboard.nivelAtual >= dashboard.totalNiveis ? "Último nível alcançado" : `Faltam ${dashboard.xpParaProximoNivel} XP para o próximo nível`}</strong>
      <progress aria-label="Progresso para o próximo nível" max=${dashboard.xpPorNivel}
        value=${Math.min(dashboard.xpNoNivelAtual, dashboard.xpPorNivel)}></progress>
      <${AppLink} href="/passe/missoes">Ver missões →<//>
    </div>
    <section className="lc-profile-history" aria-labelledby="profile-xp-title">
      <h2 id="profile-xp-title">Últimos ganhos de XP</h2>
      ${history.length === 0 ? html`<p>Seu histórico aparece quando você ganha XP.</p>`
        : html`<ul>${history.map((entry, index) => html`<li key=${index}>
            <div><strong>${entry.descricao}</strong><small>${entry.criadoEm}</small></div>
            <div className="lc-profile-xp-track" aria-hidden="true"><span style=${{width: `${entry.xpGanho / maxXp * 100}%`}}></span></div>
            <strong>${entry.xpGanho > 0 ? "+" : ""}${entry.xpGanho} XP</strong>
          </li>`)}</ul>`}
    </section>
    <${EventBadges} getJson=${getJson} />
  </div>`;
}

function ProfilePage({ auth, route, onAuthRefresh, notify }) {
  const [profile, setProfile] = useState(null);
  const [form, setForm] = useState({ nome: "", senha: "" });
  const [message, setMessage] = useState("");
  const [saving, setSaving] = useState(false);
  const active = parseRoute(route).params.get("aba") === "progresso" ? "progresso" : "conta";

  useEffect(() => {
    let active = true;
    getJson("/api/account/profile")
      .then(response => {
        if (!active) return;
        setProfile(response);
        setForm({ nome: response.nome || "", senha: "", senhaAtual: "" });
      })
      .catch(error => {
        if (!active) return;
        if (error.code === "AUTH_REQUIRED") requireLogin();
        else setMessage("Não foi possível carregar o perfil.");
      });
    return () => { active = false; };
  }, []);

  async function submitProfile(event) {
    event.preventDefault();
    setSaving(true);
    setMessage("");
    try {
      const response = await putJson("/api/account/profile", form);
      setProfile(response);
      setForm({ nome: response.nome, senha: "", senhaAtual: "" });
      notify(form.senha ? "Senha alterada. Outras sessões foram encerradas." : "Perfil atualizado");
      onAuthRefresh();
    } catch (error) {
      if (error.code === "AUTH_REQUIRED") requireLogin();
      else setMessage(error.message || "Não foi possível atualizar o perfil.");
    } finally {
      setSaving(false);
    }
  }

  return html`<main className="lc-page lc-profile-page">
    <header className="lc-profile-header">
      <${AppLink} href="/conta">‹ Minha conta<//>
      <div className="lc-profile-identity">
        ${auth.avatarPasse ? html`<img className="lc-profile-avatar"
          src=${`/api/pass/rewards/${auth.avatarPasse}/download?inline=true`} alt="Avatar resgatado" />`
          : html`<span className="lc-profile-avatar" aria-hidden="true"><${Icon} name="user" /></span>`}
        <div><h1>Meu perfil</h1>${profile ? html`<p>${profile.nome} · ${profile.email}</p>` : null}</div>
        ${auth.badgePasse ? html`<img className="lc-profile-badge"
          src=${`/api/pass/rewards/${auth.badgePasse}/download?inline=true`} alt="Conquista equipada" />` : null}
      </div>
    </header>
    <nav className="lc-profile-tabs" aria-label="Seções do perfil">
      <${AppLink} href="/perfil" current=${active === "conta"}>Dados da conta<//>
      <${AppLink} href="/perfil?aba=progresso" current=${active === "progresso"}>Progresso e XP<//><${AppLink} href="/conta/vip">Meu VIP<//><${AppLink} href="/conta/digitais">Meus produtos digitais<//>
    </nav>
    ${message && (!profile || active === "conta") ? html`<p className="lc-form-notice error" role="alert">${message}</p>` : null}
    ${!profile ? !message ? html`<p role="status">Carregando perfil…</p>` : null
      : active === "progresso" ? html`<${ProfileProgress} />`
      : html`<div className="lc-profile-account">
        <form className="lc-profile-form" onSubmit=${submitProfile}>
          <fieldset><legend>Informações pessoais</legend>
            <div className="lc-form-grid two">
              <label>Nome completo<input required minLength="2" maxLength="100" autoComplete="name"
                value=${form.nome} onChange=${event => setForm({...form, nome: event.target.value})} /></label>
              <label>E-mail<input type="email" value=${profile.email} readOnly /></label>
              ${profile.cpfMascarado ? html`<label>CPF<input value=${profile.cpfMascarado} readOnly /></label>` : null}
            </div>
          </fieldset>
          <fieldset><legend>Segurança</legend>
            <label>Nova senha<input type="password" autoComplete="new-password" minLength="8" maxLength="72"
              aria-describedby="profile-password-strength"
              value=${form.senha} onChange=${event => setForm({...form, senha: event.target.value})}
              placeholder="Deixe em branco para manter" /></label>
            ${form.senha ? html`<${PasswordStrength} password=${form.senha} id="profile-password-strength" />` : null}
            ${form.senha ? html`<label>Senha atual<input type="password" autoComplete="current-password" required
              value=${form.senhaAtual || ""} onChange=${event => setForm({...form, senhaAtual: event.target.value})} /></label>` : null}
          </fieldset>
          <button type="submit" className="lc-btn lc-btn-primary" disabled=${saving}>
            ${saving ? "Salvando…" : "Salvar alterações"}
          </button>
        </form>
        ${!profile.cadastroCompleto ? html`<${CompleteRegistration} askCpf=${!profile.cpfMascarado}
          intro=${profile.cpfMascarado ? null : "Sua conta foi criada antes da exigência de CPF. Complete para poder comprar."}
          onDone=${() => { getJson("/api/account/profile").then(setProfile); onAuthRefresh(); notify("Cadastro completo"); }} />` : null}
        <nav className="lc-profile-shortcuts" aria-label="Atalhos da conta">
          <h2>Gerenciar conta</h2>
          <${AppLink} href="/conta/endereco">Endereço de entrega →<//>
          <${AppLink} href="/pedidos">Meus pedidos →<//>
          <${AppLink} href="/conta/beneficios">Cupons e recompensas →<//>
        </nav>
      </div>`}
  </main>`;
}

function OrderProduct({ item }) {
  return html`<li className="lc-order-product">
    <img src=${item.imagemUrl || "/images/sem-foto.png"} alt="" loading="lazy" onError=${event => {
      if (!event.currentTarget.src.endsWith("/images/sem-foto.png")) event.currentTarget.src = "/images/sem-foto.png";
    }} />
    <div>
      <strong>${item.nome}</strong>
      ${item.descricaoCurta ? html`<p>${item.descricaoCurta}</p>` : null}
      <small>Quantidade ${item.quantidade} · ${currency(item.subtotal)}</small>
    </div>
    ${item.produtoDisponivel ? html`<${AppLink} href=${`/produto/${item.produtoId}`} className="lc-btn lc-btn-ghost">Ver produto<//>` : null}
  </li>`;
}

function OrdersPage({ addToCart, notify }) {
  const [orders, setOrders] = useState(null);
  const [error, setError] = useState(false);

  useEffect(() => {
    let active = true;
    getJson("/api/account/orders").then(data => { if (active) setOrders(data); })
      .catch(failure => {
        if (!active) return;
        if (failure.code === "AUTH_REQUIRED") requireLogin("/pedidos");
        else setError(true);
      });
    return () => { active = false; };
  }, []);

  return html`<main className="lc-page lc-orders-page">
    <section className="lc-account-shell">
      <header className="lc-section-header">
        <div><h1>Meus pedidos</h1><p>Acompanhe o pagamento e a entrega das suas compras.</p></div>
        <${AppLink} href="/perfil">Meu perfil<//><${AppLink} href="/conta/vip">Meu VIP<//><${AppLink} href="/conta/digitais">Meus produtos digitais<//>
      </header>
      ${error ? html`<p role="alert">Não foi possível carregar os pedidos.</p>`
        : !orders ? html`<p role="status">Carregando pedidos…</p>`
        : !orders.length ? html`<p className="lc-empty-state">Você ainda não tem pedidos.</p>`
        : html`<div className="lc-orders-list">
          ${orders.map(order => html`<article key=${order.id} className="lc-order-card">
            <header className="lc-order-card-top">
              <div className="lc-order-identity"><h2>Pedido ${order.numero}</h2><span>${order.dataPedido}</span></div>
              <span className=${`lc-status-pill ${order.status.toLowerCase()}`}>${orderStatusLabel(order.status)}</span>
            </header>
            <div className="lc-order-card-grid">
              <div><small>Total</small><strong>${currency(order.total)}</strong></div>
              <div><small>Itens</small><strong>${order.totalItens}</strong></div>
              <div><small>Pagamento</small><strong>${paymentStatusLabel(order.pagamentoStatus)}</strong></div>
            </div>
            ${order.itens?.length ? html`<ul className="lc-order-products">
              ${order.itens.slice(0, 3).map((item, index) => html`<${OrderProduct} key=${index} item=${item} />`)}
            </ul>` : null}
            ${order.itens?.length > 3 ? html`<details className="lc-order-more">
              <summary>Ver todos os itens (${order.itens.length})</summary>
              <ul className="lc-order-products">${order.itens.slice(3).map((item, index) => html`<${OrderProduct} key=${index} item=${item} />`)}</ul>
            </details>` : null}
            <${AppLink} href=${`/pedidos/${order.id}`} className="lc-btn lc-btn-primary">Ver detalhes do pedido<//>
            <${BuyAgain} order=${order} addToCart=${addToCart} notify=${notify} />
          </article>`)}
        </div>`}
    </section>
  </main>`;
}

const operationLabels = { NA_FILA: "Aguardando separação", SEPARANDO: "Em separação", CONFERIDO: "Conferido para envio", ENVIADO: "Enviado", ENTREGUE: "Entregue", PENDENTE: "Aguardando pagamento", CANCELADO: "Cancelado", SEM_ENVIO: "Não exige entrega física", SOLICITADA: "Em análise", AUTORIZADA: "Retorno autorizado", RECEBIDA: "Recebido e conferido", CONCLUIDA: "Atendimento concluído", RECUSADA: "Solicitação recusada" };

function OrderTimeline({ steps }) {
  if (!steps?.length) return null;
  const states = { FEITO: "concluído", ATUAL: "próxima etapa", PENDENTE: "pendente", CANCELADO: "" };
  return html`<ol className="lc-timeline" aria-label="Etapas do pedido">
    ${steps.map(step => html`<li key=${step.titulo} data-state=${step.estado} aria-current=${step.estado === "ATUAL" ? "step" : undefined}>
      <strong>${step.titulo}</strong>
      ${step.em ? html`<time>${new Date(step.em).toLocaleString("pt-BR", { day: "2-digit", month: "2-digit", hour: "2-digit", minute: "2-digit" })}</time>` : null}
      ${states[step.estado] ? html`<span className="lc-sr-only">, ${states[step.estado]}</span>` : null}
    </li>`)}
  </ol>`;
}

/** Repõe na sacola o que ainda está à venda, com preço e estoque atuais. */
function BuyAgain({ order, addToCart, notify }) {
  const [busy, setBusy] = useState(false);
  if (!["ENVIADO", "ENTREGUE", "CONFIRMADO"].includes(order.status) || !(Number(order.total) > 0)) return null;
  async function run() {
    if (busy) return; setBusy(true);
    const found = await Promise.all(order.itens.map(item =>
      getJson(`/api/store/products/${item.produtoId}`).then(product => ({ product, quantity: item.quantidade })).catch(() => null)));
    const added = found.filter(Boolean).filter(({ product, quantity }) =>
      addToCart({ ...product, nome: product.nome + (product.opcao ? ` · ${product.opcao}` : "") }, Math.min(quantity, product.estoque)));
    setBusy(false);
    if (!added.length) return notify("Nenhum item disponível agora", "Os produtos deste pedido estão esgotados ou fora de venda.", true);
    if (added.length < order.itens.length) notify("Alguns itens não estão mais disponíveis", "Confira a sacola antes de continuar.", true);
    navigate("/sacola");
  }
  return html`<button type="button" className="lc-btn lc-btn-ghost" disabled=${busy} onClick=${run}>${busy ? "Adicionando…" : "Comprar novamente"}</button>`;
}

/** "Não recebi meu pedido": aparece quando a previsão de entrega já passou. */
function NotReceived({ data, url, notify, refresh }) {
  const [open, setOpen] = useState(false);
  const [relato, setRelato] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const key = useRef(crypto.randomUUID());
  const aberta = data.reclamacoes?.find(r => r.estado === "ABERTA");
  const ultima = data.reclamacoes?.find(r => r.estado === "RESOLVIDA");
  async function send(event) {
    event.preventDefault(); if (busy) return; setBusy(true); setError("");
    try {
      await postJson(`${url}/not-received`, { relato, chave: key.current });
      key.current = crypto.randomUUID(); setRelato(""); setOpen(false);
      await refresh(); notify("Reclamação aberta. A loja vai responder pelo atendimento do pedido.");
    } catch (e) { setError(e.message || "Não foi possível abrir a reclamação."); }
    finally { setBusy(false); }
  }
  if (aberta) return html`<div className="lc-claim lc-claim-open" role="status">
    <strong>Reclamação aberta: pedido não recebido</strong>
    <p>A loja responde até ${new Date(aberta.responderAte).toLocaleDateString("pt-BR")}. Se o pacote chegar antes, toque em "Recebi o pedido".</p>
    ${aberta.reembolsoAutomaticoEm ? html`<p>Sem resposta até ${new Date(aberta.reembolsoAutomaticoEm).toLocaleDateString("pt-BR")}, o reembolso total é aprovado automaticamente.</p>` : null}
  </div>`;
  return html`<div>
    ${data.entregaAte && !data.podeReclamarNaoRecebido && ["ENVIADO", "NA_FILA", "SEPARANDO", "CONFERIDO"].includes(data.rastreio.etapa)
      ? html`<p className="lc-checkout-note">Previsão de entrega: até ${dataBr(data.entregaAte)}. Se não chegar até lá, você poderá avisar aqui.</p>` : null}
    ${ultima ? html`<p className="lc-checkout-note">Reclamação encerrada: <strong>${ultima.resolucao}</strong>${ultima.resposta ? ` — ${ultima.resposta}` : ""}</p>` : null}
    ${data.podeReclamarNaoRecebido ? html`<div className="lc-claim">
      <p><strong>Seu pedido ainda não chegou?</strong> A previsão era até ${dataBr(data.entregaAte)}.</p>
      ${open ? html`<form className="lc-operation-form" onSubmit=${send}>
        ${error ? html`<p role="alert" className="lc-form-notice error">${error}</p>` : null}
        <label>Conte o que aconteceu<textarea required minLength="10" maxLength="1000" value=${relato}
          placeholder="Ex.: o rastreio parou há 5 dias e nada foi entregue."
          onChange=${e => setRelato(e.target.value)}></textarea></label>
        <p className="lc-checkout-note">A loja tem ${data.prazoRespostaDias} ${data.prazoRespostaDias === 1 ? "dia útil" : "dias úteis"} para responder: reenviar o pedido, reembolsar ou mostrar a comprovação da entrega.</p>
        <button className="lc-btn lc-btn-primary" disabled=${busy}>Enviar reclamação</button>
      </form>` : html`<button type="button" className="lc-btn lc-btn-ghost" onClick=${() => setOpen(true)}>Não recebi meu pedido</button>`}
    </div>` : null}
  </div>`;
}

/** Cancelar compra paga antes do envio: reembolso total em análise, envio bloqueado. */
function CancelPaid({ info, url, notify, refresh, onChanged }) {
  const [open, setOpen] = useState(false);
  const [impact, setImpact] = useState(null);
  const [motivo, setMotivo] = useState("");
  const [ciente, setCiente] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const key = useRef(crypto.randomUUID());
  if (!info) return null;
  if (info.solicitadoEm) return html`<div className="lc-claim lc-claim-open" role="status">
    <strong>Cancelamento solicitado em ${dataBr(info.solicitadoEm.slice(0, 10))}</strong>
    ${info.aprovado
      ? html`<p>O pedido não será enviado. O reembolso de ${currency(info.valor)} foi aprovado e volta para a mesma forma de pagamento.</p>`
      : html`<p>O pedido não será enviado. O reembolso de ${currency(info.valor)} está em análise e volta para a mesma forma de pagamento.${info.confirmarAte ? ` Se a loja não responder até ${dataBr(info.confirmarAte)}, ele é aprovado automaticamente.` : ""}</p>`}
  </div>`;
  if (!info.podeCancelar) return info.bloqueio && info.bloqueio.startsWith("Códigos") ? html`<p className="lc-checkout-note">${info.bloqueio}</p>` : null;
  async function start() {
    setOpen(true); setError(""); setImpact(null);
    try { setImpact(await getJson(`${url}/cancel-impact`)); }
    catch (e) { setError(e.message || "Não foi possível calcular o reembolso."); }
  }
  async function send(event) {
    event.preventDefault(); if (busy || !impact || !ciente) return; setBusy(true); setError("");
    try {
      await postJson(`${url}/cancel`, { motivo, chave: key.current, token: impact.token, ciente });
      setOpen(false); await refresh(); onChanged?.(); notify("Cancelamento solicitado. Você recebe um e-mail quando o reembolso for concluído.");
    } catch (e) { setError(e.message || "Não foi possível cancelar."); key.current = crypto.randomUUID(); start(); }
    finally { setBusy(false); }
  }
  return html`<div className="lc-claim">
    <p><strong>Desistiu?</strong> Enquanto o pedido não é enviado, você pode cancelar e receber ${currency(info.valor)} de volta.</p>
    ${open ? html`<form className="lc-operation-form" onSubmit=${send}>
      ${error ? html`<p role="alert" className="lc-form-notice error">${error}</p>` : null}
      <label>Motivo (opcional)<select value=${motivo} onChange=${e => setMotivo(e.target.value)}>
        <option value="">Prefiro não dizer</option><option>Comprei por engano</option><option>Encontrei mais barato</option>
        <option>Demora na entrega</option><option>Não preciso mais</option></select></label>
      ${impact ? html`<div className="lc-impact-notice" role="status"><p>Reembolso: <strong>${currency(impact.valor)}</strong>, na mesma forma de pagamento.</p><p>${impact.mensagem}</p></div>`
        : !error ? html`<p role="status">Calculando reembolso…</p>` : null}
      <label className="lc-impact-check"><input type="checkbox" required checked=${ciente} onChange=${e => setCiente(e.target.checked)} />Entendi: o pedido não será enviado e o progresso ganho com ele será retirado quando o reembolso for confirmado.</label>
      <div className="lc-inline-actions"><button className="lc-btn lc-btn-primary" disabled=${busy || !impact || !ciente}>Confirmar cancelamento</button>
      <button type="button" className="lc-btn lc-btn-ghost" onClick=${() => setOpen(false)}>Voltar</button></div>
    </form>` : html`<button type="button" className="lc-btn lc-btn-ghost" onClick=${start}>Cancelar compra</button>`}
  </div>`;
}

const starLabel = n => `${n} ${n === 1 ? "estrela" : "estrelas"}`;

/** Um produto do pedido: estrelas + comentário opcional; usa a mesma API da página do produto. */
function OrderReviewItem({ item, notify, refresh }) {
  const [nota, setNota] = useState(item.nota || 0);
  const [comentario, setComentario] = useState(item.comentario || "");
  const [editing, setEditing] = useState(!item.nota);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  async function send(event) {
    event.preventDefault(); if (busy) return;
    if (!nota) { setError("Escolha de 1 a 5 estrelas."); return; }
    setBusy(true); setError("");
    try {
      await postJson(`/api/store/products/${item.produtoId}/reviews`, { nota, comentario: comentario.trim() || null });
      setEditing(false); await refresh(); notify("Avaliação enviada. Obrigado!");
    } catch (e) { setError(e.message || "Não foi possível enviar a avaliação."); }
    finally { setBusy(false); }
  }
  return html`<article className="lc-order-review">
    ${item.imagem ? html`<img src=${item.imagem} alt="" loading="lazy" />` : null}
    <div>
      <strong>${item.nome}</strong>
      ${!editing ? html`<p className="lc-order-review-done"><span aria-label=${starLabel(item.nota)}>${"★".repeat(item.nota)}${"☆".repeat(5 - item.nota)}</span>
          ${item.comentario ? html` · ${item.comentario}` : null}
          <button type="button" className="lc-link-button" onClick=${() => setEditing(true)}>Editar</button></p>`
        : html`<form onSubmit=${send}>
          <div className="lc-stars" role="radiogroup" aria-label=${`Nota para ${item.nome}`}>
            ${[1, 2, 3, 4, 5].map(n => html`<button type="button" key=${n} role="radio" aria-checked=${nota === n}
              aria-label=${starLabel(n)} className=${n <= nota ? "on" : ""} onClick=${() => setNota(n)}>★</button>`)}
          </div>
          <label>Comentário (opcional)<textarea maxLength="500" value=${comentario}
            placeholder="O que achou? Qualidade, tamanho, se chegou como esperado…" onChange=${e => setComentario(e.target.value)}></textarea></label>
          ${error ? html`<p role="alert" className="lc-form-notice error">${error}</p>` : null}
          <button className="lc-btn lc-btn-primary" disabled=${busy}>Enviar avaliação</button>
        </form>`}
    </div>
  </article>`;
}

/** Pedido de avaliação depois da entrega (ou da liberação do digital). */
function OrderReviews({ items, notify, refresh, focus }) {
  const ref = useRef(null);
  useEffect(() => { if (focus && ref.current) { ref.current.scrollIntoView({ block: "start" }); ref.current.focus({ preventScroll: true }); } }, [focus]);
  if (!items?.length) return null;
  const faltam = items.filter(i => !i.nota).length;
  return html`<div className="lc-checkout-card lc-order-reviews" id="avaliar" ref=${ref} tabIndex="-1">
    <h3>${faltam ? "Avalie sua compra" : "Suas avaliações"}</h3>
    ${faltam ? html`<p className="lc-checkout-note">Sua nota aparece na página do produto e ajuda outros clientes a escolher. Avaliar também conta nas missões do passe.</p>` : null}
    ${items.map(i => html`<${OrderReviewItem} key=${i.produtoId} item=${i} notify=${notify} refresh=${refresh} />`)}
  </div>`;
}

function OrderOperation({ order, notify, onChanged, focusReview }) {
  const [data, setData] = useState(null);
  const [error, setError] = useState("");
  const [message, setMessage] = useState("");
  const [busy, setBusy] = useState(false);
  const [request, setRequest] = useState({ itemId: "", quantidade: 1, tipo: "DEVOLUCAO", motivo: "" });
  const messageKey = useRef(crypto.randomUUID());
  const requestKey = useRef(crypto.randomUUID());
  const [impact, setImpact] = useState(null);
  const [impactError, setImpactError] = useState("");
  const [ciente, setCiente] = useState(false);
  const [impactVersion, setImpactVersion] = useState(0);
  const url = `/api/account/orders/${order.id}/operation`;
  async function refresh() { setData(await getJson(url)); }
  useEffect(() => {
    let active=true; setImpact(null); setCiente(false); setImpactError("");
    if(!request.itemId || Number(request.quantidade)<1) return;
    const timer=setTimeout(()=>getJson(`${url}/impact?itemId=${encodeURIComponent(request.itemId)}&quantidade=${encodeURIComponent(request.quantidade)}`)
      .then(value=>{if(active)setImpact(value);}).catch(()=>{if(active)setImpactError("Não foi possível calcular o impacto. Atualize o aviso antes de enviar.");}),200);
    return ()=>{active=false;clearTimeout(timer);};
  },[request.itemId,request.quantidade,request.tipo,impactVersion]);
  useEffect(() => {
    let active = true;
    getJson(url).then(d => { if(active) setData(d); }).catch(() => { if(active) setError("Não foi possível carregar o acompanhamento."); });
    return () => { active = false; };
  }, [order]);
  async function submit(event, kind) {
    event.preventDefault(); if(busy || (kind === "requests" && (!impact || !ciente))) return; setBusy(true); setError("");
    try {
      await postJson(`${url}/${kind}`,kind === "messages" ? { mensagem: message, chave: messageKey.current }
        : {...request, itemId: Number(request.itemId), quantidade: Number(request.quantidade), chave: requestKey.current, token: impact?.token, ciente });
      if(kind === "messages") { setMessage(""); messageKey.current = crypto.randomUUID(); }
      else { setRequest({ itemId: "", quantidade: 1, tipo: "DEVOLUCAO", motivo: "" }); requestKey.current = crypto.randomUUID(); }
      await refresh(); notify(kind === "messages" ? "Mensagem registrada no atendimento." : "Solicitação enviada para análise.");
    } catch(e) { setError(e.message || "Não foi possível enviar. Tente novamente."); if(kind === "requests") setImpactVersion(v=>v+1); }
    finally { setBusy(false); }
  }
  async function confirmReceipt() {
    if (busy) return;
    if (!window.confirm("Confirma que recebeu todos os itens deste pedido?")) return;
    setBusy(true); setError("");
    try { await postJson(`${url}/received`, {}); await refresh(); notify("Recebimento confirmado. Obrigado!"); onChanged?.(); }
    catch (e) { setError(e.message || "Não foi possível confirmar o recebimento."); }
    finally { setBusy(false); }
  }
  const available = data?.itens.filter(i => i.disponivel > 0) || [];
  const selected = available.find(i => String(i.id) === request.itemId);
  return html`<section className="lc-order-operation" aria-label="Acompanhamento e atendimento">
    ${error ? html`<p role="alert" className="lc-form-notice error">${error}</p>` : null}
    ${data ? html`
      <div className="lc-checkout-card"><h3>Acompanhamento da entrega</h3>
        <p><strong>${operationLabels[data.rastreio.etapa] || data.rastreio.etapa}</strong></p>
        <${OrderTimeline} steps=${data.etapas} />
        ${data.rastreio.transportadora ? html`<p>${data.rastreio.transportadora} · <strong>${data.rastreio.codigo}</strong></p>` : null}
        ${data.rastreio.url ? html`<a className="lc-btn lc-btn-ghost" href=${data.rastreio.url} target="_blank" rel="noopener noreferrer">Rastrear entrega ↗</a>` : null}
        ${data.podeConfirmarRecebimento ? html`<div className="lc-receive-confirm">
          <p>Já chegou? Confirme o recebimento para concluir o pedido.</p>
          <button type="button" className="lc-btn lc-btn-primary" disabled=${busy} onClick=${confirmReceipt}>Recebi o pedido</button>
        </div>` : null}
        <${NotReceived} data=${data} url=${url} notify=${notify} refresh=${refresh} />
        <${CancelPaid} info=${data.cancelamento} url=${url} notify=${notify} refresh=${refresh} onChanged=${onChanged} />
        ${data.prazoDevolucaoAte ? html`<p className="lc-checkout-note">Devolução por arrependimento até ${new Date(data.prazoDevolucaoAte).toLocaleDateString("pt-BR")} · troca por defeito até ${new Date(data.prazoTrocaAte).toLocaleDateString("pt-BR")}. O frete de volta é por nossa conta: depois de aprovar o pedido, enviamos as instruções de postagem.</p>` : null}
        ${data.digitais.length ? html`<h4>Conteúdo digital</h4><ul>${data.digitais.map((d,i)=>html`<li key=${i}>${d.titulo} · ${d.estado === "LIBERADO" ? "Disponível" : d.estado === "REVOGADO" ? "Acesso revogado" : "Aguardando pagamento"}</li>`)}</ul><${AppLink} href="/conta/digitais">Acessar produtos digitais<//>` : null}
      </div>
      <${OrderReviews} items=${data.avaliacoes} notify=${notify} refresh=${refresh} focus=${focusReview} />
      <details className="lc-checkout-card"><summary>Troca ou devolução de produto físico</summary>
        <p>A solicitação será analisada pela loja. Aguarde as orientações de retorno antes de enviar o produto.</p>
        ${data.podeSolicitar && available.length ? html`<form className="lc-operation-form" onSubmit=${e => submit(e,"requests")}>
          <label>Produto<select aria-label="Produto" required value=${request.itemId} onChange=${e=>setRequest({...request,itemId:e.target.value,quantidade:1})}><option value="">Selecione</option>${available.map(i=>html`<option key=${i.id} value=${i.id}>${i.nome} · ${i.disponivel} disponível(is)</option>`)}</select></label>
          <label>Quantidade<input type="number" min="1" max=${selected?.disponivel || 1} required value=${request.quantidade} onChange=${e=>setRequest({...request,quantidade:e.target.value})} /></label>
          <label>Tipo de solicitação<select aria-label="Tipo de solicitação" value=${request.tipo} onChange=${e=>setRequest({...request,tipo:e.target.value})}><option value="DEVOLUCAO">Devolução</option><option value="TROCA">Troca</option></select></label>
          <label>Motivo<textarea required minLength="10" maxLength="1000" value=${request.motivo} onChange=${e=>setRequest({...request,motivo:e.target.value})}></textarea></label>
          ${impact ? html`<div className="lc-impact-notice" role="status">
            ${request.tipo === "TROCA" ? html`<p>A troca não gera novos XP, pontos VIP ou pontos de eventos. Se a solução mudar para reembolso, o progresso será recalculado:</p>` : null}
            <p>${impact.mensagem}</p><p>Estimativa para os itens selecionados: ${currency(impact.valor)}, sem frete. O valor final será analisado pela loja; os pontos só serão retirados na confirmação do reembolso.</p>
            ${impact.eventos.length ? html`<ul>${impact.eventos.map(e=>html`<li key=${e.id}>${e.titulo}: ${e.antes} → ${e.depois} pontos</li>`)}</ul>` : null}
          </div>` : request.itemId ? html`<p role="status">${impactError || "Calculando impacto no progresso…"}</p>` : null}
          ${impactError ? html`<button type="button" className="lc-btn lc-btn-ghost" onClick=${()=>setImpactVersion(v=>v+1)}>Atualizar aviso</button>` : null}
          <label className="lc-impact-check"><input type="checkbox" required checked=${ciente} onChange=${e=>setCiente(e.target.checked)} />Li o aviso sobre reembolso, troca e progresso.</label>
          <button className="lc-btn lc-btn-primary" disabled=${busy || !impact || !ciente}>Enviar solicitação</button>
        </form>` : html`<p>Para outras dúvidas ou situações, utilize o atendimento abaixo.</p>`}
        ${data.solicitacoes.map(d=>html`<article key=${d.id} className="lc-service-entry"><strong>Solicitação #${d.id} · ${operationLabels[d.estado]}</strong><p>${d.tipo === "TROCA" ? "Troca" : "Devolução"} · ${d.quantidade} unidade(s)</p><p>${d.motivo}</p>${d.resposta ? html`<p>${d.resposta}</p>` : null}${d.codigoPostagem ? html`<p className="lc-return-code">Código de postagem: <strong>${d.codigoPostagem}</strong><br />Poste até ${dataBr(d.postarAte)}. O frete é por conta da loja.</p>` : null}</article>`)}
      </details>
      ${data.pedidoOrigemId ? html`<div className="lc-checkout-card"><h3>Remessa de troca</h3><p>Sem nova cobrança ou ganhos de XP, VIP e eventos.</p><${AppLink} href=${`/pedidos/${data.pedidoOrigemId}`}>Ver pedido original<//></div>` : null}
      ${data.trocas.length ? html`<div className="lc-checkout-card"><h3>Pedidos de troca</h3>${data.trocas.map(t=>html`<p key=${t.id}><${AppLink} href=${`/pedidos/${t.id}`}>${t.numero} · ${orderStatusLabel(t.status)}<//></p>`)}</div>` : null}
      ${data.reembolsos.length ? html`<div className="lc-checkout-card"><h3>Reembolsos</h3><p>Total confirmado: ${currency(data.valorReembolsado)}</p>${data.reembolsos.map(r=>html`<article className="lc-service-entry" key=${r.id}><strong>Reembolso #${r.id} · ${currency(r.valor)} · ${r.estado === "PENDENTE" ? "Em análise" : r.estado === "CONFIRMADO" ? "Confirmado (simulação local)" : "Cancelado"}</strong><p>${r.impacto}</p>${r.analiseBeneficios ? html`<p>Benefícios resgatados em análise pela equipe.</p>` : null}</article>`)}</div>` : null}
      <div className="lc-checkout-card"><h3>Atendimento do pedido</h3><form className="lc-operation-form" onSubmit=${e=>submit(e,"messages")}>
        <label>Mensagem para a loja<textarea required minLength="2" maxLength="2000" value=${message} onChange=${e=>setMessage(e.target.value)}></textarea></label>
        <button className="lc-btn lc-btn-primary" disabled=${busy}>Enviar mensagem</button></form>
        ${data.mensagens.length ? data.mensagens.map(m=>html`<article key=${m.id} className="lc-service-entry"><strong>${m.autor}</strong><time>${new Date(m.criadoEm).toLocaleString("pt-BR")}</time><p>${m.mensagem}</p></article>`) : html`<p>Nenhuma mensagem neste pedido.</p>`}
      </div>` : !error ? html`<p role="status">Carregando acompanhamento…</p>` : null}
  </section>`;
}

function OrderDetailPage({ orderId, route, notify, addToCart }) {
  const [order, setOrder] = useState(null);
  const { params } = parseRoute(route);
  const [message, setMessage] = useState(
    params.get("paymentsDisabled")
      ? "Pagamentos desativados neste ambiente de demonstração. Nenhuma cobrança foi feita."
      : params.get("paymentError")
        ? "Nao foi possivel abrir o pagamento automaticamente. Tente novamente."
        : params.get("openPayment")
          ? "O pedido esta pronto para retomar o pagamento."
          : "",
  );
  const [busyAction, setBusyAction] = useState("");

  const loadOrder = () => {
    getJson(`/api/account/orders/${orderId}`)
      .then(setOrder)
      .catch((error) => {
        if (error.code === "AUTH_REQUIRED") {
          requireLogin(`/pedidos/${orderId}`);
        }
      });
  };

  useEffect(() => {
    loadOrder();
  }, [orderId]);

  const cancelOrder = async () => {
    setBusyAction("cancel");
    setMessage("");
    try {
      const response = await postJson(
        `/api/account/orders/${orderId}/cancel`,
        {},
      );
      setOrder(response);
      notify("Pedido cancelado com sucesso.");
    } catch (error) {
      if (error.code === "AUTH_REQUIRED") {
        requireLogin(`/pedidos/${orderId}`);
        return;
      }
      setMessage("Nao foi possivel cancelar o pedido.");
    } finally {
      setBusyAction("");
    }
  };

  const retryPayment = async () => {
    setBusyAction("payment");
    setMessage("");
    try {
      const response = await postJson(
        `/api/account/orders/${orderId}/payment`,
        {
          pagamento:
            order.metodoPagamento === "CARTAO_CREDITO"
                ? "cartao"
                : "pix",
        },
      );
      window.location.href = response.redirectUrl;
    } catch (error) {
      if (error.code === "AUTH_REQUIRED") {
        requireLogin(`/pedidos/${orderId}`);
        return;
      }
      setMessage("Nao foi possivel retomar o pagamento.");
    } finally {
      setBusyAction("");
    }
  };

  if (!order) {
    return html`<main className="lc-page"><p>Carregando pedido...</p></main>`;
  }

  return html`
    <main className="lc-page">
      <section className="lc-order-detail-shell">
        <div className="lc-order-detail-main">
          <div className="lc-section-header">
            <div>
              <h2>Pedido ${order.numero}</h2>
              <p>Resumo completo de itens, entrega e pagamento.</p>
            </div>
            <${AppLink} href="/pedidos">Voltar para pedidos<//>
          </div>
          <div className="lc-order-card">
            <div className="lc-order-card-top">
              <div>
                <strong>Status do pedido</strong>
                <span>${order.dataPedido}</span>
              </div>
              <span className=${`lc-status-pill ${order.status.toLowerCase()}`}
                >${orderStatusLabel(order.status)}</span
              >
            </div>
            <div className="lc-order-card-grid">
              <div>
                <small>Subtotal</small
                ><strong>${currency(order.subtotal)}</strong>
              </div>
              <div>
                <small>Frete</small><strong>${currency(order.frete)}</strong>
              </div>
              ${order.desconto > 0 ? html`<div><small>Desconto</small><strong>${currency(order.desconto)}</strong></div>` : null}
              <div>
                <small>Total</small><strong>${currency(order.total)}</strong>
              </div>
            </div>
            ${order.previsaoEntrega && !["ENTREGUE", "CANCELADO"].includes(order.status)
              ? html`<p className="lc-checkout-note lc-delivery-estimate">${order.previsaoEntrega}.</p>` : null}
          </div>

          <div className="lc-checkout-card">
            <h3>Itens do pedido</h3>
            ${order.itens.some(item => item.tipo === "DIGITAL") ? html`<p><${AppLink} href="/conta/digitais">Acessar meus produtos digitais →<//></p>` : null}
            <div className="lc-order-items">
              ${order.itens.map(
                (item) => html`
                  <div key=${item.produtoId} className="lc-order-item-row">
                    <img
                      src=${item.imagemUrl || "/images/sem-foto.png"}
                      alt=${item.nome}
                    />
                    <div>
                      <strong>${item.nome}</strong>
                      <span>${item.quantidade} unidade(s)</span>
                    </div>
                    <strong>${currency(item.subtotal)}</strong>
                  </div>
                `,
              )}
            </div>
          </div>

          <${OrderOperation} order=${order} notify=${notify} onChanged=${loadOrder} focusReview=${params.get("avaliar") === "1"} />
          <div className="lc-checkout-card">
            <h3>${order.itens.some(i=>i.tipo === "FISICO") ? "Endereço de entrega" : "Dados do pedido"}</h3>
            <div className="lc-order-card-grid">
              <div>
                <small>Destinatario</small
                ><strong>${order.nomeDestinatario || "-"}</strong>
              </div>
              <div>
                <small>Telefone</small
                ><strong>${order.telefoneContato || "-"}</strong>
              </div>
              <div>
                <small>CEP</small><strong>${order.cepEntrega || "-"}</strong>
              </div>
            </div>
            <p className="lc-checkout-note">
              ${order.enderecoEntrega || "Endereco indisponivel."}
            </p>
          </div>
        </div>
        <aside className="lc-cart-summary">
          <span>Pagamento</span>
          <strong>${paymentStatusLabel(order.pagamentoStatus)}</strong>
          <div className="lc-summary-line">
            <span>Metodo</span
            ><strong>${paymentMethodLabel(order.metodoPagamento)}</strong>
          </div>
          ${order.pagoEm ? html`<div className="lc-summary-line"><span>Pago em</span><strong>${order.pagoEm}</strong></div>` : null}
          ${message ? html`<p className="lc-checkout-note">${message}</p>` : null}
          ${
            order.status === "PENDENTE"
              ? html`
                  <button
                    className="lc-btn lc-btn-primary"
                    onClick=${retryPayment}
                    disabled=${busyAction === "payment"}
                  >
                    ${busyAction === "payment" ? "Abrindo pagamento..." : "Retomar pagamento"}
                  </button>
                  <button
                    className="lc-btn lc-btn-ghost"
                    onClick=${cancelOrder}
                    disabled=${busyAction === "cancel"}
                  >
                    ${busyAction === "cancel" ? "Cancelando..." : "Cancelar pedido"}
                  </button>
                `
              : null
          }
          <${BuyAgain} order=${order} addToCart=${addToCart} notify=${notify} />
          <button className="lc-btn lc-btn-ghost" onClick=${loadOrder}>
            Atualizar status
          </button>
        </aside>
      </section>
    </main>
  `;
}

function PaymentResultPage({ route }) {
  const { params } = parseRoute(route);
  const status = params.get("status") || "pendente";
  const pedidoId = params.get("pedidoId");

  const map = {
    sucesso: {
      title: "Retorno do pagamento recebido",
      copy: "Confira o status confirmado pelo provedor nos detalhes do pedido. O retorno do navegador não comprova aprovação.",
    },
    falha: {
      title: "Pagamento nao aprovado",
      copy: "Voce pode revisar o pedido e tentar outra forma de pagamento.",
    },
    pendente: {
      title: "Pagamento pendente",
      copy: "Assim que a aprovacao chegar, o pedido sera atualizado automaticamente.",
    },
  };

  const content = map[status] || map.pendente;

  return html`
    <main className="lc-page">
      <section className="lc-payment-result">
        <div className="lc-checkout-card">
          <span className="lc-tag">${status.toUpperCase()}</span>
          <h2>${content.title}</h2>
          <p className="lc-checkout-note">${content.copy}</p>
          <div className="lc-hero-actions">
            ${
              pedidoId
                ? html`<${AppLink}
                    href=${`/pedidos/${pedidoId}`}
                    className="lc-btn lc-btn-primary"
                    >Ver pedido<//
                  >`
                : html`<${AppLink}
                    href="/pedidos"
                    className="lc-btn lc-btn-primary"
                    >Ir para pedidos<//
                  >`
            }
            <${AppLink} href="/catalogo" className="lc-btn lc-btn-ghost"
              >Continuar comprando<//
            >
          </div>
        </div>
      </section>
    </main>
  `;
}

const rewardExamples = [
  "Notebook", "Monitor", "Fone sem fio", "Caixa de som", "Tênis", "Relógio",
  "Garrafa térmica", "Kit para setup", "Mochila", "Acessório para jogos",
];

function RewardHighlights({ products, target }) {
  const highlights = rewardExamples.map((label, index) => ({
    label: products[index]?.nome || label,
    image: products[index]?.imagemUrl || (index % 2 ? "/app/level-free.webp" : "/app/level-premium.webp"),
  }));
  const rows = [highlights.slice(0, 4), highlights.slice(4, 7), highlights.slice(7)];
  return html`<section className="lc-reward-highlights" aria-label="Vitrine ilustrativa de prêmios">
    ${rows.map((row, index) => html`<div key=${index} className="lc-reward-highlights-row">
      <div className="lc-reward-highlights-track" data-direction=${index === 1 ? "left" : "right"}>
        ${[false, true].map(copy => html`<div className="lc-reward-highlight-set" key=${String(copy)}
          aria-hidden=${copy ? "true" : undefined}>
          ${row.map(({ image, label }, itemIndex) => html`<a href=${target} className="lc-reward-highlight"
            key=${itemIndex} tabIndex=${copy ? -1 : undefined} aria-label=${`${label} · Ver passe`}>
            <img src=${image} alt="" decoding="async" onError=${event => {
              if (!event.currentTarget.src.endsWith("/app/level-free.webp")) event.currentTarget.src = "/app/level-free.webp";
            }} />
            <strong>${label}</strong>
          </a>`)}
        </div>`)}
      </div>
    </div>`)}
  </section>`;
}

function PassPage({ auth, route, notify, notifyGain, products }) {
  const overview = usePassOverview(auth);
  const { pass, levels } = overview;
  const showEvents = route.endsWith("#eventos");
  const trailReady = Boolean(levels?.length);
  useEffect(() => {
    if (showEvents) document.getElementById("eventos")?.scrollIntoView();
  }, [showEvents, trailReady]);
  const guided = useRef(false);
  const [showIntro, setShowIntro] = useState(false);

  useEffect(() => {
    if (!auth.ready) return;
    const key = `level-commerce-pass-intro-${auth.id ?? "visitor"}`;
    try {
      if (localStorage.getItem(key)) return;
      localStorage.setItem(key, "seen");
    } catch {}
    setShowIntro(true);
  }, [auth.ready, auth.id]);

  useEffect(() => {
    if (!pass || guided.current) return;
    guided.current = true;
    if (!shouldShowPassGuide(auth.id)) return;
    if (pass.niveis.some(reward => reward.disponivelParaResgate && !reward.resgatado)) {
      notify("Você tem prêmios para resgatar", "Veja os níveis liberados na trilha.");
    } else if (pass.xpParaProximoNivel > 0) {
      const xp = pass.xpParaProximoNivel;
      notify(`${xp === 1 ? "Falta" : "Faltam"} ${xp} XP para o próximo nível`, "Veja as missões disponíveis.");
    } else {
      notify("Você alcançou o último nível", "Confira as recompensas da temporada.");
    }
  }, [pass, notify, auth.id]);
  return html`<main className="lc-level-pass">
    <header className="lc-rewards-banner lc-level-pass-header">
      <div className="lc-page lc-rewards-banner-content">
        <div className="lc-pass-banner-copy">
          <span className="lc-eyebrow">LEVEL REWARDS</span>
          <h1>Passe LEVEL</h1>
          ${pass ? html`<p className="lc-pass-season">${pass.temporadaNome} <span>· ${pass.temporadaPeriodo}</span></p>`
            : html`<p>Suba de nível com suas compras e missões e desbloqueie recompensas na temporada.</p>`}
          ${pass ? html`<div className="lc-level-pass-progress">
            <div>
              <strong>Nível ${pass.nivelAtual} de ${pass.totalNiveis} <span>· ${pass.xpTotal} XP</span></strong>
              <progress aria-label="Progresso para o próximo nível" value=${Math.min(pass.xpNoNivelAtual, pass.xpPorNivel)}
                max=${pass.xpPorNivel}></progress>
              <small>${pass.nivelAtual >= pass.totalNiveis ? "Último nível alcançado" : `${pass.xpParaProximoNivel} XP para o próximo nível`}</small>
            </div>
            <${AppLink} href="/passe/missoes" className="lc-btn lc-btn-primary">Ver missões<//>
          </div>` : auth.ready && !auth.authenticated
            ? html`<${AppLink} href=${buildLoginUrl("/passe")} className="lc-btn lc-btn-primary">Entrar para ver meu passe<//>`
            : null}
        </div>
        <${RewardHighlights} products=${products} target="#trilha-do-passe" />
      </div>
    </header>
    ${showIntro ? html`<div className="lc-page lc-rewards-content">
    ${showIntro ? html`<aside className="lc-pass-intro" aria-label="Como subir de nível">
      <p>Suba de nível com compras, missões e eventos para liberar recompensas.</p>
      <${AppLink} href="/passe/missoes">Ver missões<//>
      <button type="button" className="lc-btn lc-btn-ghost" onClick=${() => setShowIntro(false)}>Entendi</button>
    </aside>` : null}
    </div>` : null}
    <${RewardTrail} auth=${auth} overview=${overview} notifyGain=${notifyGain} standalone />
    <${PassEvents} auth=${auth} getJson=${getJson} postJson=${postJson}
      notify=${(title, text) => notifyGain(title, text, "prize")} />
    ${products.length ? html`<div className="lc-page lc-pass-products">
      <${ProductShelf} title="Produtos da loja" products=${products} />
    </div>` : null}
  </main>`;
}

function RewardTrail({ auth, overview, notifyGain, standalone = false }) {
  const [choices, setChoices] = useState({});
  const [claimedItem, setClaimedItem] = useState(null);
  const { pass, levels } = overview;
  const [busy, setBusy] = useState(null);
  const [error, setError] = useState("");
  const track = useRef(null);
  async function claim(reward) {
    if (busy !== null || !reward.disponivelParaResgate) return;
    setBusy(reward.recompensaId);
    setError("");
    try {
      const result = await claimPassReward(reward.recompensaId, choices[reward.recompensaId]
        || (reward.opcoes?.length === 1 ? reward.opcoes[0].produtoId : null));
      setClaimedItem(result.itemBauId);
      notifyGain("Recompensa recebida", result.titulo, "prize");
      overview.updatePass(current => ({ ...current, niveis: current.niveis.map(item =>
        item.recompensaId === reward.recompensaId
          ? { ...item, resgatado: true, disponivelParaResgate: false }
          : item
      ) }));
    } catch (failure) {
      if (failure.code === "AUTH_REQUIRED") requireLogin();
      else setError(failure.message || "Não foi possível atualizar o passe.");
    } finally {
      setBusy(null);
    }
  }

  async function buyPremium() {
    if (busy !== null) return;
    setBusy("premium");
    setError("");
    try {
      const response = await postJson("/api/pass/premium", {});
      window.location.assign(response.redirectUrl);
    } catch (failure) {
      setError(failure.message || "Não foi possível iniciar a compra do passe.");
      setBusy(null);
    }
  }

  const rewardCell = (reward, premium) => {
    if (!reward || reward.premium !== premium) return html`<div className=${`lc-rail-reward ${premium ? "premium" : "free"} empty`} aria-hidden="true">—</div>`;
    const available = reward.disponivelParaResgate && !reward.resgatado;
    const blockedReason = premium && !pass?.premiumAtivo ? "Requer Premium" : `Requer ${reward.xpNecessario} XP`;
    return html`<div className=${`lc-rail-reward ${premium ? "premium" : "free"} ${available ? "available" : ""}`}>
      <span>${reward.tipoDigital}</span>
      <strong title=${reward.descricao}>${reward.titulo}</strong>
      ${reward.opcoes?.length && !reward.resgatado ? html`<select aria-label=${`Escolher prêmio do nível ${reward.nivel}`}
        value=${choices[reward.recompensaId] || (reward.opcoes.length === 1 ? reward.opcoes[0].produtoId : "")}
        onChange=${e => setChoices(current => ({ ...current, [reward.recompensaId]: Number(e.target.value) }))}>
        ${reward.opcoes.length > 1 ? html`<option value="">Escolha seu prêmio</option>` : null}
        ${reward.opcoes.map(option => html`<option key=${option.produtoId} value=${option.produtoId}
          disabled=${!option.disponivel}>${option.nome}${option.disponivel ? "" : " · indisponível"}</option>`)}
      </select>` : null}
      <button type="button" className=${`lc-reward-state ${available ? "available" : reward.resgatado ? "received" : "locked"}`}
        disabled=${!available || busy !== null} aria-label=${`${available ? "Receber" : reward.resgatado ? "Recebido" : "Bloqueado"} · nível ${reward.nivel} · ${reward.titulo}${!available && !reward.resgatado ? ` · ${blockedReason}` : ""}`}
        onClick=${() => claim(reward)}>
        ${busy === reward.recompensaId ? "Recebendo…" : available ? "Receber" : reward.resgatado ? "Recebido" : "Bloqueado"}
      </button>
      ${!available && !reward.resgatado ? html`<small>${blockedReason}</small>` : null}
    </div>`;
  };

  const premiumAccess = html`<div className=${`lc-premium-access ${pass?.premiumAtivo ? "active" : "locked"}`}>
    <span className="lc-premium-badge"><${Icon} name=${pass?.premiumAtivo ? "shield" : "lock"} /></span>
    <div><strong>${pass?.premiumAtivo ? "Premium ativo" : "Trilha Premium bloqueada"}</strong>
      <small>${pass?.premiumAtivo ? `Acesso até ${new Date(pass.premiumValidoAte).toLocaleDateString("pt-BR")}`
        : pass && !auth.ambienteLocal ? "O Passe Premium chega em breve. Por enquanto, aproveite a trilha gratuita."
        : pass ? `${currency(pass.precoPremium)} nesta temporada · ${pass.temporadaPeriodo} · ativação de teste`
          : "Entre para acompanhar a trilha e resgatar prêmios."}</small></div>
    ${!pass ? html`<${AppLink} href=${buildLoginUrl()} className="lc-btn lc-btn-primary">Entrar<//>`
      : !pass.premiumAtivo && auth.ambienteLocal ? html`<button type="button" className="lc-btn lc-btn-primary"
        disabled=${busy !== null} onClick=${buyPremium}>Liberar Premium</button>` : null}
  </div>`;

  return html`<section id="trilha-do-passe" className=${`lc-level-trail ${standalone ? "lc-page" : ""}`} aria-label=${standalone ? undefined : "Trilha de recompensas"}
    aria-labelledby=${standalone ? "level-trail-title" : undefined}>
      ${standalone ? html`<div className="lc-level-trail-heading">
        <div><h2 id="level-trail-title">Trilha de recompensas</h2>
          <p>Os prêmios de cada trilha liberam conforme você alcança os níveis.</p></div>
      </div>` : null}
      ${claimedItem ? html`<div className="lc-form-notice" role="status">Prêmio guardado no Baú.
        <${AppLink} href=${`/conta/bau/${claimedItem}/entrega`}>Receber agora →<//>
        <${AppLink} href="/conta/beneficios">Ver Baú<//></div>` : null}
      ${standalone && pass ? html`<p>Compra única válida na temporada ${pass.temporadaPeriodo}. O progresso encerra com a temporada.</p>` : null}
      ${error || overview.error ? html`<p className="lc-form-notice error" role="alert">${error || overview.error}</p>` : null}
      ${!levels ? !overview.error ? html`<p role="status">Carregando temporada…</p>` : null : html`
      ${standalone && pass?.premiumAtivo ? premiumAccess : null}
      ${pass && !pass.premiumAtivo && auth.ambienteLocal ? html`<div className="lc-pass-terms">
        <p>Compra do Premium válida nesta temporada. Bônus VIP seguem as regras atuais; reembolso integral revoga o Premium e reverte os bônus vinculados.</p>
        <p className="lc-pass-xp-rule"><strong>Importante:</strong> o XP de cada compra entra na temporada do mês em que o pagamento é aprovado, não no mês do pedido. Um Pix pago depois da virada do mês conta para a temporada seguinte.</p>
      </div>` : null}
      <div className="lc-rail-toolbar">
        ${standalone ? html`<span>Deslize a trilha para explorar os níveis.</span>` : null}
        <div>
          <button type="button" className="lc-btn lc-btn-ghost" aria-label="Níveis anteriores" onClick=${() => moveCarousel(track.current, -1)}>←</button>
          <button type="button" className="lc-btn lc-btn-ghost" aria-label="Próximos níveis" onClick=${() => moveCarousel(track.current, 1)}>→</button>
        </div>
      </div>
      <div className=${`lc-rail ${pass?.premiumAtivo ? "" : "lc-rail-locked"}`}>
        ${!pass?.premiumAtivo ? html`<div className="lc-premium-overlay">${premiumAccess}</div>` : null}
        <div className="lc-rail-labels" aria-hidden="true"><strong className="premium">Premium</strong><span>Nível</span><strong className="free">Gratuito</strong></div>
        <div className="lc-rail-track" ref=${track} tabIndex="0" role="region" aria-label="Níveis e recompensas do passe">
          ${[...new Set(levels.map(r => r.nivel))].map(nivel => html`
            <div className=${`lc-rail-level ${levels.some(r => r.nivel === nivel && r.desbloqueado) ? "unlocked" : ""}`} key=${nivel} aria-label=${`Nível ${nivel}`}>
              ${rewardCell(levels.find(r => r.nivel === nivel && r.premium), true)}
              <span className="lc-rail-node" aria-current=${nivel === pass?.nivelAtual ? "step" : undefined}>${nivel}</span>
              ${rewardCell(levels.find(r => r.nivel === nivel && !r.premium), false)}
            </div>`)}
        </div>
      </div>
      `}
      ${standalone && pass?.historico.length ? html`<details className="lc-pass-xp-history">
        <summary>Últimos ganhos de XP</summary>
        ${pass.historico.map((item, index) => html`<div className="lc-summary-line" key=${index}>
          <span>${item.descricao}</span><strong>+${item.xpGanho} XP</strong>
        </div>`)}
      </details>` : null}
      ${standalone && pass && !pass.premiumAtivo ? html`<p className="lc-pass-footnote"><small>XP de compras conta na temporada do mês em que o pagamento é aprovado.</small></p>` : null}
  </section>`;
}

function BauItems() {
  const [items, setItems] = useState([]);
  const [error, setError] = useState("");
  useEffect(() => {
    getJson("/api/account/bau").then(setItems).catch(() => setError("Não foi possível carregar o Baú."));
  }, []);
  return html`<section className="lc-bau-list" aria-label="Itens guardados no Baú">
    ${error ? html`<p role="alert">${error}</p>` : null}
    ${items.map(item => html`<article key=${item.id} className="lc-bau-item">
      ${item.imagem ? html`<img src=${item.imagem} alt="" loading="lazy" />` : html`<span aria-hidden="true">✦</span>`}
      <div><h2>${item.titulo}</h2><p>${item.fisico ? "Produto e entrega gratuitos" : "Selo da sua coleção VIP"}</p>
      ${item.podeSolicitar ? html`<${AppLink} className="lc-btn lc-btn-primary" href=${`/conta/bau/${item.id}/entrega`}>Solicitar entrega<//>`
        : item.pedidoId ? html`<${AppLink} href=${`/pedidos/${item.pedidoId}`}>Acompanhar pedido · ${item.estado}<//>`
        : html`<span>Na coleção</span>`}
      </div></article>`)}
  </section>`;
}

function RewardDeliveryPage({ id, auth }) {
  const [item, setItem] = useState(null);
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  const [address, setAddress] = useState({});
  useEffect(() => {
    if (!auth.authenticated) return;
    getJson("/api/account/bau").then(items => {
      const found = items.find(i => String(i.id) === id);
      if (!found) throw new Error("Recompensa não encontrada.");
      setItem(found);
    }).catch(e => setError(e.message));
  }, [id, auth.authenticated]);
  async function submit(event) {
    event.preventDefault();
    if (busy) return;
    setBusy(true);
    setError("");
    try {
      const result = await postJson(`/api/account/bau/${id}/entrega`, address);
      window.location.assign(`/pedidos/${result.pedidoId}`);
    } catch (e) {
      setError(e.message || "Não foi possível solicitar a entrega.");
      setBusy(false);
    }
  }
  return html`<main className="lc-page"><div className="lc-section-header"><h1>Receber recompensa</h1>
    <${AppLink} href="/conta/beneficios">Voltar ao Baú<//></div>
    ${error ? html`<p role="alert" className="lc-form-notice error">${error}</p>` : null}
    ${!auth.authenticated ? html`<${AppLink} href=${buildLoginUrl()}>Entrar<//>`
      : item ? html`<section className="lc-checkout-card"><h2>${item.titulo}</h2>
      <p>Produto R$ 0,00 · Frete R$ 0,00 · Total R$ 0,00</p>
      ${!item.podeSolicitar ? html`<${AppLink} href=${`/pedidos/${item.pedidoId}`}>Ver pedido de entrega<//>`
      : html`<form onSubmit=${submit} className="lc-reward-address">
        ${[["nomeDestinatario", "Destinatário", 120], ["telefoneContato", "Telefone", 20],
          ["cep", "CEP", 9], ["logradouro", "Endereço", 160], ["numero", "Número", 20],
          ["complemento", "Complemento", 80], ["bairro", "Bairro", 80],
          ["cidade", "Cidade", 80], ["uf", "Estado (UF)", 2]].map(([name, label, max]) => html`
          <label key=${name}>${label}<input name=${name} required=${name !== "complemento"} maxLength=${max}
            value=${address[name] || ""} onChange=${e => setAddress(a => ({ ...a, [name]: e.target.value }))} /></label>`)}
        <button className="lc-btn lc-btn-primary" disabled=${busy}>${busy ? "Confirmando…" : "Confirmar entrega gratuita"}</button>
      </form>`}</section>` : html`<p role="status">Carregando recompensa…</p>`}
  </main>`;
}

function VipPage({ auth }) {
  const [vip, setVip] = useState(null);
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(null);
  const refresh = () => getJson("/api/account/vip").then(setVip);
  useEffect(() => {
    if (auth.authenticated) refresh().catch(() => setError("Não foi possível carregar seu VIP."));
  }, [auth.authenticated]);
  async function claim(id) {
    if (busy !== null) return;
    setBusy(id);
    setError("");
    try {
      await postJson(`/api/account/vip/${id}/claim`, {});
      await refresh();
    } catch (e) { setError(e.message || "Não foi possível resgatar."); }
    finally { setBusy(null); }
  }
  return html`<main className="lc-page"><div className="lc-section-header"><h1>Meu VIP</h1>
    <${AppLink} href="/conta/beneficios">Meu Baú →<//></div>
    ${error ? html`<p role="alert" className="lc-form-notice error">${error}</p>` : null}
    ${!auth.authenticated ? html`<${AppLink} href=${buildLoginUrl()}>Entrar para ver meu VIP<//>`
      : vip ? html`<section className="lc-vip-overview"><h2>${vip.nivel}</h2><strong>${vip.pontos} pontos VIP</strong>
        <p>Compras, passe, missões e eventos ajudam você a progredir.</p>
        <p>${vip.expirado ? "Seu progresso expirou por inatividade. Participe novamente para recomeçar."
          : vip.validade ? `Mantenha sua atividade até ${new Date(vip.validade).toLocaleDateString("pt-BR")}.`
          : `O progresso expira após ${vip.diasInatividade} dias sem atividade elegível.`}</p>
        </section>
        <section className="lc-vip-levels" aria-label="Níveis VIP">
          ${vip.niveis.map(n => html`<article key=${n.id}><div><h2>${n.nome}</h2>
            <p>${n.pontos} pontos · ${n.premio}</p></div>
            <button className="lc-btn lc-btn-primary" disabled=${!n.disponivel || busy !== null}
              onClick=${() => claim(n.id)}>${n.resgatado ? "Recebido" : n.disponivel ? "Receber" : "Bloqueado"}</button></article>`)}
        </section>
        <h2>Histórico de pontos</h2>
        ${vip.historico.map((h, index) => html`<div key=${index} className="lc-summary-line">
          <span>${h.origem.startsWith("COMPRA") ? "Compra aprovada" : h.origem.startsWith("MISSAO") ? "Missão concluída"
            : h.origem.startsWith("EVENTO") ? "Evento" : "Bônus do passe"}</span><strong>+${h.pontos} pontos</strong></div>`)}
      ` : html`<p role="status">Carregando VIP…</p>`}
  </main>`;
}


function DigitalProductsPage({ auth }) {
  const [items, setItems] = useState(null);
  const [error, setError] = useState("");
  const [codes, setCodes] = useState({});
  const [busy, setBusy] = useState(null);
  useEffect(() => {
    let active = true;
    setItems(null); setCodes({});
    if (auth.authenticated) getJson("/api/account/digitais").then(data => { if(active) setItems(data); })
      .catch(() => { if(active) setError("Não foi possível carregar seus produtos digitais."); });
    return () => { active = false; };
  }, [auth.authenticated]);
  async function reveal(id) {
    if (busy !== null) return;
    setBusy(id); setError("");
    try { const data = await postJson(`/api/account/digitais/${id}/codigo`, {}); setCodes(old => ({...old, [id]:data.codigo})); }
    catch(e) { setError(e.message || "Código indisponível."); }
    finally { setBusy(null); }
  }
  return html`<main className="lc-page"><div className="lc-section-header"><h1>Meus produtos digitais</h1><${AppLink} href="/conta">Minha conta<//></div>
    <p>Seus arquivos e códigos ficam disponíveis após a aprovação do pagamento.</p>
    ${error ? html`<p className="lc-form-notice error" role="alert">${error}</p>` : null}
    ${!auth.authenticated ? html`<${AppLink} href=${buildLoginUrl()}>Entrar para acessar<//>` : items ?
      items.length ? html`<section className="lc-digital-list" aria-label="Compras digitais">${items.map(item => html`<article key=${item.id}>
        <div><h2>${item.titulo}</h2><${AppLink} href=${`/pedidos/${item.pedidoId}`}>Ver pedido #${item.pedidoId}<//>
        <p>${item.estado === "LIBERADO" ? "Disponível" : item.estado === "PENDENTE" ? "Aguardando pagamento" : "Acesso revogado"} · ${item.modo === "ARQUIVO" ? "Download" : "Código / licença"}</p></div>
        ${item.estado === "LIBERADO" ? item.modo === "ARQUIVO" ? html`<a className="lc-btn lc-btn-primary" href=${`/api/account/digitais/${item.id}/arquivo`}>Baixar arquivo</a>` : html`<button className="lc-btn lc-btn-primary" disabled=${busy !== null} onClick=${() => reveal(item.id)}>Ver código</button>` : null}
        ${codes[item.id] ? html`<code className="lc-digital-code">${codes[item.id]}</code>` : null}
      </article>`)}</section>` : html`<p>Você ainda não possui compras digitais. <${AppLink} href="/catalogo">Explorar produtos<//></p>`
      : html`<p role="status">Carregando produtos…</p>`}
  </main>`;
}

function BenefitsPage({ auth, onAuthRefresh, notify }) {
  const [collection, setCollection] = useState(null);
  const [error, setError] = useState("");
  const [applying, setApplying] = useState(null);
  useEffect(() => {
    if (!auth.authenticated) return;
    let active = true;
    getJson("/api/pass/rewards").then(data => { if (active) setCollection(data); })
      .catch(() => { if (active) setError("Não foi possível carregar seus benefícios."); });
    return () => { active = false; };
  }, [auth.authenticated]);

  async function apply(reward) {
    if (applying !== null) return;
    setApplying(reward.id);
    setError("");
    try {
      await postJson(`/api/pass/rewards/${reward.id}/apply`, {});
      onAuthRefresh();
      notify("Benefício aplicado", reward.titulo);
    } catch (failure) {
      setError(failure.message || "Não foi possível aplicar o benefício.");
    } finally {
      setApplying(null);
    }
  }

  return html`<main className="lc-page">
    <div className="lc-section-header">
      <h1>Meu Baú</h1><${AppLink} href="/conta">Voltar à conta<//>
    </div>
    ${error ? html`<p className="lc-form-notice error" role="alert">${error}</p>` : null}
    ${auth.ready && !auth.authenticated ? html`<${AppLink} href=${buildLoginUrl("/conta/beneficios")}
      className="lc-btn lc-btn-primary">Entrar para ver meus benefícios<//>` : null}
    ${auth.authenticated && !collection && !error ? html`<p role="status">Carregando benefícios…</p>` : null}
    ${auth.authenticated ? html`<${BauItems} />` : null}
    ${auth.authenticated && collection ? html`<section className="lc-checkout-card lc-benefit-list">
      ${collection.length === 0 ? html`<p>Você ainda não tem benefícios resgatados.</p><${AppLink} href="/passe">Ver passe →<//>` : null}
      ${collection.filter(reward => reward.tipo !== "Fisico").map(reward => html`<div key=${reward.id} className="lc-summary-line">
        <strong>${reward.titulo} · ${reward.tipo}</strong>
        ${!reward.ativo ? html`<span>Indisponível</span>`
          : reward.tipo === "Cupom" ? html`<span>
            <code>${reward.usado ? "Utilizado / reservado" : reward.codigo}</code>
            · ${currency(reward.valor)} em produtos a partir de ${currency(reward.minimo)} · até ${reward.validade}
          </span>`
          : ["Tema", "Avatar", "Badge"].includes(reward.tipo)
            ? html`<button type="button" className="lc-btn lc-btn-ghost" disabled=${applying !== null}
                onClick=${() => apply(reward)}>${applying === reward.id ? "Aplicando…" : "Aplicar benefício"}</button>`
            : html`<a href=${`/api/pass/rewards/${reward.id}/download`}>Baixar benefício</a>`}
      </div>`)}
    </section>` : null}
  </main>`;
}

function MissionProductShelf({ dashboard, demoProducts }) {
  const reviewMissions = pendingReviewMissions(dashboard);
  const reviews = dashboard?.produtosParaAvaliar || [];
  const demos = demoProducts.filter(product => !reviews.some(review => review.id === product.id))
    .slice(0, 2);
  if (!reviews.length && !demos.length) return null;

  const items = [
    ...reviews.map(product => ({ product, label: reviewMissionLabel(reviewMissions), review: true })),
    ...demos.map(product => ({ product, label: "XP extra · exemplo", review: false })),
  ];
  return html`<section className="lc-mission-products" aria-labelledby="mission-products">
    <h2 id="mission-products">Produtos e missões</h2>
    <div className="lc-mission-product-grid">
      ${items.map(({ product, label, review }) => html`<${ProductCard} key=${product.id}
        product=${product} badge=${label} href=${`/produto/${product.id}${review ? "?avaliar=1" : ""}`} />`)}
    </div>
  </section>`;
}

function PassMissionsPage({ auth, demoProducts }) {
  const [dashboard, setDashboard] = useState(null);
  const [events, setEvents] = useState([]);
  const [selected, setSelected] = useState(0);
  const [error, setError] = useState("");
  const tabs = ["Diárias", "Semanais", "Mensais", "Especiais", "Premium"];

  useEffect(() => {
    if (!auth.ready) return;
    let active = true;
    const request = auth.authenticated
      ? trackPassAction("CHECKIN").then(() => getJson("/api/pass/current"))
      : getJson("/api/pass/missions/preview");
    request
      .then(data => { if (active) setDashboard(data); })
      .catch(failure => {
        if (!active) return;
        if (failure.code === "AUTH_REQUIRED") requireLogin("/passe/missoes");
        else setError("Não foi possível carregar as missões.");
      });
    return () => { active = false; };
  }, [auth.authenticated, auth.ready]);

  useEffect(() => {
    getJson("/api/events")
      .then(data => setEvents(data.filter(event => event.estado !== "Encerrado").slice(0, 4)))
      .catch(() => {});
  }, []);

  const missionGroups = dashboard ? [dashboard.missoesDiarias, dashboard.missoesSemanais, dashboard.missoesMensais] : [];
  const allMissions = missionGroups.flat();
  const missions = selected === 4 ? allMissions.filter(m => m.premium)
    : selected === 3 ? allMissions.filter(m => m.especial && !m.premium)
    : (missionGroups[selected] || []).filter(m => !m.premium && !m.especial);
  return html`<main className="lc-missions-page">
    <header className="lc-rewards-banner lc-missions-banner">
      <div className="lc-page lc-rewards-banner-content">
        <span className="lc-eyebrow">LEVEL REWARDS</span>
        <h1>Missões do passe</h1>
        <p>Escolha uma missão, acompanhe o progresso e ganhe XP.</p>
        <${AppLink} href="/passe" className="lc-btn lc-btn-primary">Ver passe mensal<//>
      </div>
    </header>
    <div className="lc-page lc-rewards-content">
    ${auth.ready && !auth.authenticated ? html`<p><${AppLink} href=${buildLoginUrl("/passe/missoes")}
      className="lc-btn lc-btn-primary">Entrar para ver minhas missões<//></p>` : null}
    ${error ? html`<p className="lc-form-notice error" role="alert">${error}</p>` : null}
    <div className="lc-mission-tabs" role="tablist" aria-label="Tipos de missão">
      ${tabs.map((label, index) => html`<button key=${label} type="button" role="tab"
        id=${`mission-tab-${index}`} aria-controls="mission-panel" aria-selected=${selected === index}
        tabIndex=${selected === index ? 0 : -1}
        onClick=${() => setSelected(index)}
        onKeyDown=${event => {
          const delta = event.key === "ArrowRight" ? 1 : event.key === "ArrowLeft" ? -1 : 0;
          if (!delta) return;
          event.preventDefault();
          const next = (index + delta + tabs.length) % tabs.length;
          setSelected(next);
          event.currentTarget.parentElement.querySelectorAll("button")[next].focus();
        }}>${label}</button>`)}
    </div>
    <section id="mission-panel" className="lc-mission-panel" role="tabpanel" aria-labelledby=${`mission-tab-${selected}`}>
      ${selected === 3 && missions.length === 0 ? html`
        <div className="lc-missions-grid">
          ${events.map(event => html`<article key=${event.id} className="lc-mission-row">
            <div><h2>${event.titulo}</h2><p>${event.descricao}</p></div>
            <div className="lc-mission-meta"><strong>${event.estado}</strong>
              <${AppLink} href="/passe#eventos" className="lc-btn lc-btn-ghost lc-mission-cta">Ver evento<//></div>
          </article>`)}
        </div>
        ${events.length === 0 ? html`<p className="lc-muted">Nenhuma missão especial disponível no momento.</p>` : null}`

        : !dashboard ? !error ? html`<p role="status">Carregando missões…</p>` : null
        : html`<div className="lc-missions-grid">
          ${(missions || []).map(mission => html`<article key=${mission.id} className="lc-mission-row">
            <div><h2>${mission.titulo}${mission.premium ? " · Premium" : ""}</h2><p>${mission.descricao}</p>
              <progress aria-label=${`Progresso de ${mission.titulo}`} value=${mission.progressoAtual}
                max=${mission.metaValor}></progress>
              <small>${mission.especial ? "Termina" : "Renova"} em ${mission.resetaEm}</small>
            </div>
            <div className="lc-mission-meta">
              <strong>+${mission.xpRecompensa} XP</strong>
              <span>${mission.concluida ? "Concluída" : `${mission.progressoAtual}/${mission.metaValor}`}</span>
              ${mission.premium && !dashboard.premiumAtivo ? html`<span>🔒 Requer Premium</span>`
                : !mission.concluida && mission.ctaHref ? html`<${AppLink} href=${mission.ctaHref}
                className="lc-btn lc-btn-ghost lc-mission-cta">${mission.ctaLabel}<//>`
                : !mission.concluida && mission.ctaLabel ? html`<small>${mission.ctaLabel}</small>` : null}
            </div>
          </article>`)}
        </div>`}
    </section>
    <${MissionProductShelf} dashboard=${dashboard} demoProducts=${demoProducts} />
    </div>
  </main>`;
}

function GainToast({ item, dismiss }) {
  useEffect(() => {
    const timer = window.setTimeout(() => dismiss(item.id), 5000);
    return () => window.clearTimeout(timer);
  }, [item.id, dismiss]);
  const [value, ...details] = item.kind === "xp" ? item.text.split(" · ") : ["", item.text];
  return html`<div className="lc-toast lc-gain-toast">
    <span className="lc-gain-mark" aria-hidden="true">
      ${item.kind === "xp" ? "XP" : html`<${Icon} name="check" />`}
    </span>
    <div><strong>${item.title}</strong>
      ${value ? html`<strong className="lc-gain-value">${value}</strong>` : null}
      <span>${details.join(" · ")}</span>
      ${item.kind === "xp" ? html`<${AppLink} href="/passe" className="lc-toast-link">Ver passe<//>` : null}
    </div>
    <button type="button" aria-label="Fechar aviso" onClick=${() => dismiss(item.id)}>×</button>
  </div>`;
}

function HomeTrail({ auth, notifyGain }) {
  return html`<${RewardTrail} auth=${auth} overview=${usePassOverview(auth)} notifyGain=${notifyGain} />`;
}

function App() {
  const route = useRoute();
  const { path } = parseRoute(route);
  const [dark, setDark] = useState(() => document.documentElement.dataset.colorMode === "dark");
  const toggleTheme = () => {
    const mode = dark ? "light" : "dark";
    document.documentElement.dataset.colorMode = mode;
    try { localStorage.setItem("level-commerce-color-mode", mode); } catch {}
    setDark(!dark);
  };
  const cart = useLocalCart();
  const [cartCoupon, setCartCoupon] = useState("");
  const [immediateItem, setImmediateItem] = useState(() => readStorage(BUY_NOW_KEY, null, sessionStorage));
  const immediateCheckout = parseRoute(route).params.get("modo") === "imediato";
  const clearImmediateCheckout = () => {
    sessionStorage.removeItem(BUY_NOW_KEY);
    setImmediateItem(null);
  };
  const [homeData, setHomeData] = useState(null);
  const [auth, setAuth] = useState({ authenticated: false, ready: false });
  const [address, setAddress] = useState(null);
  const [notice, setNotice] = useState(null);
  const [gains, setGains] = useState([]);
  const gainSerial = useRef(0);
  const gainCursor = useRef(new Map());
  const dismissGain = useMemo(() => id => setGains(items => items.filter(item => item.id !== id)), []);
  const [notificationBox, setNotificationBox] = useState(null);
  const toastTimer = useRef(null);
  const authPageTypes = {
    "/login": "login", "/cadastro": "register",
    "/recuperar-senha": "forgot", "/redefinir-senha": "reset",
  };
  const authPageType = authPageTypes[path];

  const refreshAuth = () => {
    getJson("/api/auth/me").then((data) => {
      setAuth({ ...data, ready: true });
      document.body.dataset.tema = data.tema || "padrao";
    }).catch(() => setAuth({ authenticated: false, ready: true }));
  };

  const refreshNotifications = () => {
    if (auth.authenticated)
      getJson("/api/account/notifications").then(setNotificationBox).catch(() => {});
  };

  const notify = (title, text = "", error = false, kind, href, undo) => {
    setNotice({ title, text, error, kind, href, undo });
    window.clearTimeout(toastTimer.current);
    toastTimer.current = window.setTimeout(() => setNotice(null), href || undo ? 8000 : 4500);
    if (kind !== "mission") refreshNotifications();
  };

  const notifyGain = (title, text, kind) => {
    const item = { id: `gain-${++gainSerial.current}`, title, text, kind };
    setGains(items => [...items, item]);
    refreshNotifications();
  };

  useEffect(() => {
    if (!auth.authenticated || !notificationBox?.itens?.length) return;
    const key = `level-commerce-xp-cursor-${auth.id}`;
    const previous = Math.max(gainCursor.current.get(key) || 0, readStorage(key, 0));
    const latest = Math.max(previous, ...notificationBox.itens.map(item => item.id));
    if (latest === previous) return;
    gainCursor.current.set(key, latest);
    try { localStorage.setItem(key, String(latest)); } catch {}
    const updates = notificationBox.itens
      .filter(item => item.id > previous && !item.lida && item.titulo === "XP recebido")
      .reverse()
      .map(item => ({ id: `xp-${item.id}`, title: item.titulo, text: item.mensagem, kind: "xp" }));
    if (updates.length) setGains(items => [...items, ...updates]);
  }, [auth.id, auth.authenticated, notificationBox]);

  useEffect(() => {
    refreshAuth();
    return () => window.clearTimeout(toastTimer.current);
  }, []);
  useEffect(() => {
    if (!authPageType && !homeData) getJson("/api/store/home").then(setHomeData).catch(() => {});
  }, [authPageType, homeData]);
  useEffect(() => {
    if (!auth.authenticated) return;
    refreshNotifications();
    const interval = window.setInterval(refreshNotifications, path.startsWith("/pedidos/") ? 10_000 : 45_000);
    window.addEventListener("level-pass-action", refreshNotifications);
    return () => {
      window.clearInterval(interval);
      window.removeEventListener("level-pass-action", refreshNotifications);
    };
  }, [auth.authenticated, path]);

  useEffect(() => {
    if (!auth.authenticated) return;
    let active = true;
    getJson("/api/account/address").then(data => { if (active) setAddress(data); }).catch(() => {});
    return () => { active = false; };
  }, [auth.authenticated]);

  const addToCartWithTracking = (product, quantity = 1) => {
    const existing = cart.items.find(item => item.id === product.id)?.quantity || 0;
    if (quantity < 1 || existing + quantity > product.estoque) {
      notify("Limite de estoque atingido", product.nome, true);
      return false;
    }
    cart.addItem(product, quantity);
    trackPassAction("ADD_TO_CART", 1, `cart-${product.id}`);
    notify("Adicionado à sacola", product.nome);
    return true;
  };

  const buyNow = (product, quantity = 1) => {
    if (quantity < 1 || quantity > product.estoque) return;
    const item = cartItem(product, quantity);
    sessionStorage.setItem(BUY_NOW_KEY, JSON.stringify(item));
    setImmediateItem(item);
    trackPassAction("ADD_TO_CART", 1, `buy-now-${product.id}`);
    navigate("/checkout?modo=imediato");
  };

  const currentScreen = useMemo(() => {
    if (path === "/conta") return html`<${AccountPage} auth=${auth} />`;
    if (path === "/conta/endereco") {
      if (auth.ready && !auth.authenticated) return html`<main className="lc-page">
        <${AppLink} href=${buildLoginUrl(path)} className="lc-btn lc-btn-primary">Entrar para salvar endereço<//>
      </main>`;
      if (!auth.ready) return null;
      return html`<${AddressPage} address=${address} onSaved=${setAddress} notify=${notify}
        backHref=${parseRoute(route).params.get("voltar") === "sacola" ? "/sacola" : "/conta"} />`;
    }
    if (path === "/conta/digitais") return html`<${DigitalProductsPage} auth=${auth} />`;
    if (path === "/conta/vip") return html`<${VipPage} auth=${auth} />`;
    const rewardDelivery = path.match(/^\/conta\/bau\/(\d+)\/entrega$/);
    if (rewardDelivery) return html`<${RewardDeliveryPage} id=${rewardDelivery[1]} auth=${auth} />`;
    if (path === "/conta/beneficios")
      return html`<${BenefitsPage} auth=${auth} onAuthRefresh=${refreshAuth} notify=${notify} />`;
    if (path === "/passe") {
      const products = [...(homeData?.destaques || []), ...(homeData?.novidades || [])];
      const uniqueProducts = [...new Map(products.map(product => [product.id, product])).values()];
      return html`<${PassPage} auth=${auth} route=${route} notify=${notify} notifyGain=${notifyGain} products=${uniqueProducts} />`;
    }
    if (path === "/passe/missoes") return html`<${PassMissionsPage} auth=${auth} demoProducts=${homeData?.destaques || []} />`;
    if (path === "/sacola") {
      return html`
        <${CartPage}
          items=${cart.items}
          updateQuantity=${cart.updateQuantity}
          auth=${auth}
          address=${auth.authenticated ? address : null}
          coupon=${cartCoupon}
          setCoupon=${setCartCoupon}
          removeItem=${id => {
            const index = cart.items.findIndex(item => item.id === id);
            if (index < 0) return;
            const item = cart.items[index];
            cart.removeItem(id);
            notify("Produto removido da sacola", item.nome, false, "cart", null, () => cart.restoreItem(item, index));
          }}
        />
      `;
    }
    if (path === "/checkout") {
      return html`<${CheckoutPage}
        items=${immediateCheckout ? immediateItem ? [immediateItem] : [] : cart.items}
        auth=${auth}
        onAuthRefresh=${refreshAuth}
        address=${auth.authenticated ? address : null}
        initialCoupon=${immediateCheckout ? "" : cartCoupon}
        clearCart=${immediateCheckout ? clearImmediateCheckout : () => { cart.clearCart(); setCartCoupon(""); }}
      />`;
    }
    if (path === "/perfil") {
      return html`<${ProfilePage} auth=${auth} route=${route} onAuthRefresh=${refreshAuth} notify=${notify} />`;
    }
    if (path === "/pedidos") {
      return html`<${OrdersPage} addToCart=${addToCartWithTracking} notify=${notify} />`;
    }
    if (path.startsWith("/pedidos/")) {
      const orderId = path.split("/")[2];
      return html`<${OrderDetailPage} orderId=${orderId} route=${route} notify=${notify} addToCart=${addToCartWithTracking} />`;
    }
    if (path === "/pagamento/retorno") {
      return html`<${PaymentResultPage} route=${route} />`;
    }
    if (path.startsWith("/catalogo") || path.startsWith("/produtos")) {
      return html`
        <${CatalogPage}
          route=${route}
        />
      `;
    }
    if (path.startsWith("/produto/")) {
      const productId = path.split("/")[2];
      return html`
        <${ProductDetailPage}
          key=${productId}
          productId=${productId}
          reviewRequested=${parseRoute(route).params.get("avaliar") === "1"}
          onAddToCart=${addToCartWithTracking}
          onBuyNow=${buyNow}
          auth=${auth}
          notify=${notify}
          address=${auth.authenticated ? address : null}
        />
      `;
    }
    if (!homeData)
      return html`<main className="lc-page">
        <p role="status">Carregando a loja…</p>
      </main>`;
    return html`
      <${HomePage}
        data=${homeData}
        auth=${auth}
        address=${auth.authenticated ? address : null}
        trail=${html`<${HomeTrail} auth=${auth} notifyGain=${notifyGain} />`}
      />
    `;
  }, [path, route, homeData, auth, cart, cartCoupon, immediateItem, address]);

  const searchAndNavigate = (searchTerm) => {
    const params = new URLSearchParams();
    if (searchTerm) params.set("busca", searchTerm);
    navigate(`/catalogo${params.toString() ? `?${params.toString()}` : ""}`);
  };

  if (authPageType) return html`<${AuthPage} key=${authPageType} type=${authPageType}
    auth=${auth} route=${route} postJson=${postJson} csrf=${getCsrfToken()} />`;

  return html`
    <div className="lc-app-shell">
      <${NavBar}
        totalItems=${cart.totalItems}
        onSearch=${searchAndNavigate}
        categories=${homeData?.categorias || []}
        route=${route}
        dark=${dark}
        toggleTheme=${toggleTheme}
        address=${auth.authenticated ? address : null}
        notificationProps=${{
          box: notificationBox, refresh: refreshNotifications, openLink: navigate,
          readAll: (id) => postJson(`/api/account/notifications/read/${id}`, {})
            .then(refreshNotifications).catch(() => notify("Não foi possível marcar as notificações", "", true)),
        }}
        auth=${auth}
      />
      ${currentScreen}
      <${Footer} auth=${auth} />
      <div className="lc-gain-region" role="status" aria-label="Ganhos de XP e prêmios">
        ${gains.length ? html`<${GainToast} key=${gains[0].id} item=${gains[0]} dismiss=${dismissGain} />` : null}
      </div>
      <div className="lc-toast-region" role="status">
        ${notice ? html`<div className=${`lc-toast ${notice.error ? "error" : ""}`}>
          ${notice.error ? null : html`<${Icon} name="check" />`}
          <div><strong>${notice.title}</strong>${notice.text ? html`<span>${notice.text}</span>` : null}
            ${notice.href ? html`<a href=${notice.href} className="lc-toast-link" onClick=${event => {
              if (event.metaKey || event.ctrlKey || event.shiftKey || event.altKey || event.button !== 0) return;
              event.preventDefault();
              setNotice(null);
              navigate(notice.href);
            }}>Ir para avaliação →</a>` : null}
            ${notice.undo ? html`<button type="button" className="lc-toast-undo" onClick=${() => {
              notice.undo();
              setNotice(null);
            }}>Desfazer</button>` : null}</div>
          <button type="button" aria-label="Fechar aviso" onClick=${() => setNotice(null)}>×</button>
        </div>` : null}
      </div>
    </div>
  `;
}

// Clear personal data left in the browser by earlier versions.
localStorage.removeItem("level-commerce-checkout");
localStorage.removeItem("level-commerce-checkout-request");

createRoot(document.getElementById("root")).render(html`<${App} />`);
