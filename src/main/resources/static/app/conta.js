import { useEffect, useRef, useState } from "./vendor/react-bundle.js";
import { Icon } from "./experience.js";
import { AppLink, deleteJson, formatCep, getCsrfToken, html, postJson, putJson, requireLogin } from "./common.js";

export function AccountPage({ auth }) {
  const options = auth.authenticated ? [
    ["/pedidos", "Meus pedidos", "Acompanhe pagamentos, envios e entregas.", "box"],
    ["/conta/favoritos", "Favoritos", "Produtos que você guardou para ver depois.", "heart"],
    ["/conta/privacidade", "Privacidade e dados", "Baixe seus dados ou exclua a conta.", "shield"],
    ["/ajuda", "Central de ajuda", "Entrega, trocas, Pix, passe e conta.", "help"],
    ["/conta/endereco", "Endereços de entrega", "Guarde casa, trabalho e outros lugares.", "pin"],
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
    <${EmailNotice} auth=${auth} />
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

/** Aviso enquanto o e-mail do cadastro não foi confirmado. Não bloqueia a compra. */
export function EmailNotice({ auth }) {
  const [message, setMessage] = useState(null);
  const [busy, setBusy] = useState(false);
  if (!auth.authenticated || auth.emailConfirmado) return null;
  async function resend() {
    setBusy(true);
    try {
      await postJson("/api/account/email/resend", {});
      setMessage({ text: `Enviamos um novo link para ${auth.email}.` });
    } catch (error) { setMessage({ error: true, text: error.message }); }
    finally { setBusy(false); }
  }
  return html`<section className="lc-email-notice" aria-label="Confirmação de e-mail">
    <${Icon} name="mail" />
    <div><strong>Confirme seu e-mail</strong>
      <p>Abra o link que enviamos para ${auth.email}. É por ele que avisamos sobre seus pedidos.</p>
      ${message ? html`<p role=${message.error ? "alert" : "status"}><strong>${message.text}</strong></p>` : null}</div>
    <button type="button" className="lc-btn lc-btn-ghost" disabled=${busy} onClick=${resend}>Enviar outro link</button>
  </section>`;
}

export function ConfirmEmailPage({ auth, onConfirmed }) {
  const [result, setResult] = useState(null);
  const started = useRef(false);
  useEffect(() => {
    if (started.current) return;
    started.current = true;
    const token = new URLSearchParams(window.location.hash.slice(1)).get("token");
    window.history.replaceState(window.history.state, "", window.location.pathname);
    if (!token) { setResult({ error: "Abra o link completo recebido por e-mail." }); return; }
    postJson("/api/auth/email/confirm", { token }).then(() => { setResult({}); onConfirmed(); })
      .catch(error => setResult({ error: error.message }));
  }, []);
  return html`<main className="lc-page"><div className="lc-empty-state">
    <h1>${!result ? "Confirmando seu e-mail…" : result.error ? "Não foi possível confirmar" : "E-mail confirmado"}</h1>
    ${result ? html`<p role=${result.error ? "alert" : "status"}>${result.error || "Pronto! Os avisos dos seus pedidos vão chegar neste e-mail."}</p>
      <${AppLink} href=${auth.authenticated ? "/conta" : "/login"} className="lc-btn lc-btn-primary">${auth.authenticated ? "Ir para minha conta" : "Entrar"}<//>` : null}
  </div></main>`;
}

const addressFields = [
  ["apelido", "Apelido (opcional)", 40],
  ["cep", "CEP", 9, "postal-code"], ["endereco", "Rua ou avenida", 120, "address-line1"],
  ["numero", "Número", 20], ["complemento", "Complemento (opcional)", 80, "address-line2"],
  ["bairro", "Bairro", 80], ["cidade", "Cidade", 80, "address-level2"], ["estado", "UF", 2, "address-level1"],
];

const emptyAddress = Object.fromEntries(addressFields.map(([field]) => [field, ""]));

export function AddressPage({ addresses, onChange, notify, backHref = "/conta" }) {
  const [form, setForm] = useState(null); // null = só a lista; com id = editando
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  const values = form || (addresses.length ? null : emptyAddress);

  async function run(request, title, text) {
    setBusy(true);
    setError("");
    try {
      onChange(await request());
      setForm(null);
      notify(title, text);
    } catch (failure) {
      if (failure.code === "AUTH_REQUIRED") requireLogin("/conta/endereco");
      else setError(failure.message || "Não foi possível salvar o endereço.");
    } finally { setBusy(false); }
  }

  const save = event => {
    event.preventDefault();
    run(() => values.id ? putJson(`/api/account/addresses/${values.id}`, values) : postJson("/api/account/addresses", values),
      "Endereço salvo", `${values.cidade} · ${formatCep(values.cep.replace(/\D/g, ""))}`);
  };

  return html`<main className="lc-page lc-account-page">
    <header className="lc-store-heading">
      <${AppLink} href=${backHref}>${backHref === "/sacola" ? "‹ Minha sacola" : "‹ Minha conta"}<//>
      <h1>${addresses.length ? "Endereços de entrega" : "Endereço de entrega"}</h1>
      <p>O endereço principal já vem preenchido na compra. Você pode trocar na hora de pagar.</p>
    </header>
    ${error ? html`<p role="alert" className="lc-form-notice error">${error}</p>` : null}
    ${addresses.length ? html`<ul className="lc-address-list" aria-label="Endereços salvos">
      ${addresses.map(saved => html`<li key=${saved.id}>
        <div><strong>${saved.apelido || `${saved.endereco}, ${saved.numero}`}</strong>${saved.principal ? html` <span className="lc-status-pill confirmado">Principal</span>` : null}
          <p>${saved.endereco}, ${saved.numero}${saved.complemento ? ` · ${saved.complemento}` : ""} · ${saved.bairro}<br />
            ${saved.cidade} / ${saved.estado} · ${formatCep(saved.cep)}</p></div>
        <div className="lc-inline-actions">
          <button type="button" className="lc-btn lc-btn-ghost" onClick=${() => setForm({ ...saved, apelido: saved.apelido || "" })}>Editar</button>
          ${!saved.principal ? html`<button type="button" className="lc-btn lc-btn-ghost" disabled=${busy}
            onClick=${() => run(() => putJson(`/api/account/addresses/${saved.id}/principal`, {}), "Endereço principal alterado", saved.cidade)}>Usar como principal</button>` : null}
          <button type="button" className="lc-btn lc-btn-ghost" disabled=${busy}
            onClick=${() => run(() => deleteJson(`/api/account/addresses/${saved.id}`), "Endereço removido", saved.endereco)}>Remover</button>
        </div></li>`)}
    </ul>` : null}
    ${values ? html`<form key=${values.id || "new"} className="lc-checkout-card lc-address-form" onSubmit=${save}>
      <h2>${values.id ? "Editar endereço" : "Novo endereço"}</h2>
      <div className="lc-form-grid two">
        ${addressFields.map(([field, label, max, autocomplete]) => html`
          <label key=${field}>${label}<input value=${values[field] || ""} maxLength=${max}
            autoComplete=${autocomplete} required=${!["apelido", "complemento"].includes(field)}
            placeholder=${field === "apelido" ? "Ex.: Casa, Trabalho" : undefined}
            inputMode=${field === "cep" ? "numeric" : undefined}
            pattern=${field === "cep" ? "[0-9]{5}-?[0-9]{3}" : undefined}
            onChange=${event => setForm({ ...values, [field]: event.target.value })} /></label>`)}
      </div>
      <div className="lc-inline-actions">
        <button type="submit" className="lc-btn lc-btn-primary" disabled=${busy}>${busy ? "Salvando…" : "Salvar endereço"}</button>
        ${addresses.length ? html`<button type="button" className="lc-btn lc-btn-ghost" onClick=${() => setForm(null)}>Cancelar</button>` : null}
      </div>
    </form>` : addresses.length < 10 ? html`<button type="button" className="lc-btn lc-btn-primary" onClick=${() => setForm(emptyAddress)}>Adicionar outro endereço</button>` : null}
  </main>`;
}
