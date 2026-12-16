import React, { useEffect, useState, htm } from "./vendor/react-bundle.js";

const html = htm.bind(React.createElement);
const dates = new Intl.DateTimeFormat("pt-BR", { dateStyle: "short", timeStyle: "short" });
const reais = new Intl.NumberFormat("pt-BR", { style: "currency", currency: "BRL" });

/** Máscara de CPF durante a digitação: 000.000.000-00 */
/**
 * Mesma regra do servidor (UsuarioService.validarSenha): 8+ caracteres, até 72 bytes, letras,
 * números e um caractere especial. A força só orienta; quem decide é o servidor.
 */
export function passwordStrength(password = "") {
  const chars = [...password];
  const checks = [
    { ok: chars.length >= 8, label: "8 caracteres ou mais" },
    { ok: /\p{L}/u.test(password), label: "Letras" },
    { ok: /\p{N}/u.test(password), label: "Números" },
    { ok: /[^\p{L}\p{N}\s]/u.test(password), label: "Um caractere especial (! @ # $ %…)" },
  ];
  const tooLong = new TextEncoder().encode(password).length > 72;
  const valid = checks.every(c => c.ok) && !tooLong;
  const mixedCase = /\p{Lu}/u.test(password) && /\p{Ll}/u.test(password);
  const specials = (password.match(/[^\p{L}\p{N}\s]/gu) || []).length;
  const strong = valid && (chars.length >= 16 || (chars.length >= 12 && (mixedCase || specials >= 2)));
  const level = !password ? 0 : !valid ? 1 : strong ? 3 : 2;
  return { checks, tooLong, valid, level, label: ["", "Fraca", "Média", "Forte"][level] };
}

export function PasswordStrength({ password, id }) {
  const s = passwordStrength(password);
  return html`<div className="lc-password-strength" id=${id} aria-live="polite">
    <div className=${`lc-strength-bar level-${s.level}`} aria-hidden="true"><span></span><span></span><span></span></div>
    ${password ? html`<p className="lc-strength-label">Força da senha: <strong>${s.label}</strong></p>` : null}
    <ul className="lc-strength-checks">
      ${s.checks.map(c => html`<li key=${c.label} className=${c.ok ? "ok" : ""}>${c.ok ? "✓" : "•"} ${c.label}</li>`)}
      ${s.tooLong ? html`<li>A senha ficou longa demais. Reduza o tamanho.</li>` : null}
    </ul>
  </div>`;
}

export function formatCpf(value) {
  const digits = value.replace(/\D/g, "").slice(0, 11);
  return digits
    .replace(/^(\d{3})(\d)/, "$1.$2")
    .replace(/^(\d{3})\.(\d{3})(\d)/, "$1.$2.$3")
    .replace(/\.(\d{3})(\d{1,2})$/, ".$1-$2");
}

export function Icon({ name }) {
  const paths = {
    pin: "M20 10c0 6-8 11-8 11S4 16 4 10a8 8 0 1 1 16 0Zm-5 0a3 3 0 1 0-6 0 3 3 0 0 0 6 0Z",
    lock: "M6 10h12v11H6zm2 0V7a4 4 0 1 1 8 0v3",
    moon: "M20.8 14.7A9 9 0 0 1 9.3 3.2 9 9 0 1 0 20.8 14.7Z",
    sun: "M12 2v2m0 16v2M2 12h2m16 0h2M4.9 4.9l1.4 1.4m11.4 11.4 1.4 1.4m0-14.2-1.4 1.4M6.3 17.7l-1.4 1.4M16 12a4 4 0 1 1-8 0 4 4 0 0 1 8 0Z",
    search: "M21 21l-4.4-4.4M19 11a8 8 0 1 1-16 0 8 8 0 0 1 16 0Z",
    user: "M20 21v-2a4 4 0 0 0-4-4H8a4 4 0 0 0-4 4v2m12-14a4 4 0 1 1-8 0 4 4 0 0 1 8 0Z",
    bag: "M4 8h16l1 13H3L4 8Zm4 1V6a4 4 0 0 1 8 0v3",
    bell: "M18 8a6 6 0 0 0-12 0c0 7-3 7-3 9h18c0-2-3-2-3-9m-8 12a2 2 0 0 0 4 0",
    menu: "M4 6h16M4 12h16M4 18h16",
    check: "m5 12 4 4L19 6",
    mail: "M2 5h20v14H2zM2 6l10 8 10-8",
    help: "M12 2a10 10 0 1 0 0 20 10 10 0 0 0 0-20M9 9a3 3 0 1 1 4.5 2.6c-1 .6-1.5 1.1-1.5 2.4M12 17.5v.1",
    truck: "M1 4h14v12H1zM15 9h4l4 4v3h-8M8 18.5a2.5 2.5 0 1 1-5 0 2.5 2.5 0 0 1 5 0Zm13 0a2.5 2.5 0 1 1-5 0 2.5 2.5 0 0 1 5 0Z",
    card: "M2 5h20v14H2zM2 10h20M6 15h4",
    refresh: "M3 12a9 9 0 0 1 15-6.7L21 8M21 3v5h-5M21 12a9 9 0 0 1-15 6.7L3 16M3 21v-5h5",
    star: "m12 3 2.8 5.7 6.2.9-4.5 4.4 1.1 6.2L12 17.3l-5.6 2.9 1.1-6.2L3 9.6l6.2-.9Z",
    heart: "M20.8 5.6a5.4 5.4 0 0 0-7.7 0L12 6.7l-1.1-1.1a5.4 5.4 0 0 0-7.7 7.7L12 22l8.8-8.7a5.4 5.4 0 0 0 0-7.7Z",
    home: "m3 11 9-8 9 8v10h-6v-7H9v7H3Z",
    laptop: "M4 5h16v11H4zM1 20h22",
    headphones: "M3 18v-6a9 9 0 0 1 18 0v6M3 14h4v7H3zM17 14h4v7h-4z",
    shirt: "M8 3 2 6l2 5 3-1v11h10V10l3 1 2-5-6-3a4 4 0 0 1-8 0Z",
    key: "M14 10 22 2M18 6l3 3M15.5 14.5a5.5 5.5 0 1 1-11 0 5.5 5.5 0 0 1 11 0Z",
    tag: "M3 3h9l9 9-9 9-9-9ZM7.5 7.5h.01",
    box: "m12 2 9 5v10l-9 5-9-5V7ZM3 7l9 5 9-5M12 12v10",
    gift: "M3 8h18v4H3zM5 12v9h14v-9M12 8v13M12 8S10 2 7.5 3.5 9 8 12 8Zm0 0s2-6 4.5-4.5S15 8 12 8Z",
    pulse: "M2 12h5l3-8 4 16 3-8h5",
    share: "M18 8a3 3 0 1 0-3-3 3 3 0 0 0 3 3ZM6 15a3 3 0 1 0-3-3 3 3 0 0 0 3 3Zm12 7a3 3 0 1 0-3-3 3 3 0 0 0 3 3ZM8.6 13.5l6.8 4M15.4 6.5l-6.8 4",
    left: "m15 5-7 7 7 7",
    right: "m9 5 7 7-7 7",
    shield: "M12 22s7-3 7-10V5l-7-3-7 3v7c0 7 7 10 7 10Z",
  };
  return html`<svg width="20" height="20" viewBox="0 0 24 24" fill="none"
    stroke="currentColor" strokeWidth="1.7" strokeLinecap="round" strokeLinejoin="round"
    aria-hidden="true"><path d=${paths[name]} /></svg>`;
}

export function Brand() {
  return html`<a href="/" className="lc-brand" aria-label="LEVEL COMMERCE, início"><span className="lc-brand-badge" aria-hidden="true">L<span>.</span></span>
    <strong>LEVEL<span> COMMERCE</span></strong></a>`;
}

const authTitles = {
  login: "Entrar",
  register: "Criar conta",
  forgot: "Recuperar senha",
  reset: "Redefinir senha",
};

function safeDestination(value) {
  return value && value.startsWith("/") && !value.startsWith("//") && !/[\\\s]/.test(value)
    ? value : "/conta";
}

/** Entra com a conta recém-criada pelo mesmo login de sempre. Se não der, a pessoa entra à mão. */
async function signIn({ email, senha }, csrf) {
  try {
    await fetch("/auth/login", { method: "POST", credentials: "same-origin", redirect: "manual", body: new URLSearchParams({ email, senha, _csrf: csrf }) });
    const me = await fetch("/api/auth/me", { credentials: "same-origin" });
    return me.ok && (await me.json()).authenticated;
  } catch { return false; }
}

export function AuthPage({ type, auth, route, postJson, csrf }) {
  const query = new URLSearchParams(route.split("?")[1]);
  const destination = safeDestination(query.get("returnUrl"));
  const context = `?returnUrl=${encodeURIComponent(destination)}`;
  const [form, setForm] = useState({ nome: "", email: "", senha: "", confirmar: "" });
  const [visible, setVisible] = useState(false);
  const [busy, setBusy] = useState(false);
  const [feedback, setFeedback] = useState(null);
  const [token] = useState(() => new URLSearchParams(window.location.hash.slice(1)).get("token"));
  useEffect(() => {
    if (type === "reset" && window.location.hash) {
      window.history.replaceState(window.history.state, "", window.location.pathname + window.location.search);
    }
  }, [type]);
  const createsPassword = type === "register" || type === "reset";
  const update = (field) => (event) => {
    setForm({ ...form, [field]: event.target.value });
    setFeedback(null);
  };
  const validLength = passwordStrength(form.senha).valid;
  const notice = feedback || (query.has("bloqueada") ? { error: true, text: "Esta conta está bloqueada. Fale com o atendimento." }
    : query.has("tentativas") ? { error: true, text: "Muitas tentativas de entrar. Aguarde 15 minutos e tente de novo." }
    : query.has("erro") ? { error: true, text: "E-mail ou senha incorretos." }
    : query.has("reset") ? { text: "Senha atualizada. Entre com sua nova senha." }
    : query.has("sucesso") ? { text: "Conta criada. Entre para continuar." }
    : query.has("excluida") ? { text: "Sua conta foi excluída. Obrigado por ter comprado com a gente." }
    : query.has("logout") ? { text: "Você saiu da sua conta." } : null);

  async function submit(event) {
    event.preventDefault();
    if (createsPassword && (!validLength || form.senha !== form.confirmar)) {
      setFeedback({ error: true, text: !validLength
        ? "A senha precisa atender aos requisitos abaixo."
        : "A confirmação deve ser igual à senha." });
      return;
    }
    setBusy(true);
    try {
      if (type === "register") {
        await postJson("/api/auth/register", { nome: form.nome, email: form.email, senha: form.senha,
          cpf: form.cpf || "", maioridade: !!form.maioridade, aceiteTermos: !!form.aceiteTermos });
        if (await signIn(form, csrf)) window.location.assign(destination);
        else window.location.assign(`/login${context}&sucesso=true`);
      } else if (type === "forgot") {
        await postJson("/api/auth/password/forgot", { email: form.email });
        setFeedback({ text: "Se o e-mail estiver cadastrado, você receberá um link para redefinir a senha." });
      } else {
        await postJson("/api/auth/password/reset", { token, senha: form.senha });
        window.location.assign("/login?reset=true");
      }
    } catch (error) {
      setFeedback({ error: true, text: error.message || "Não foi possível concluir. Tente novamente." });
    } finally {
      setBusy(false);
    }
  }

  const unavailable = (type === "forgot" || type === "reset") && auth.ready && !auth.recuperacaoSenha;
  return html`
    <main className="lc-auth-page">
      <${Brand} />
      <section className="lc-auth-card" aria-labelledby="auth-title">
        <h1 id="auth-title">${authTitles[type]}</h1>
        ${notice ? html`<p className=${`lc-form-notice ${notice.error ? "error" : "success"}`}
          role=${notice.error ? "alert" : "status"}>${notice.text}</p>` : null}
        ${auth.authenticated && (type === "login" || type === "register")
          ? html`<p>Você já está conectado.</p><a className="lc-btn lc-btn-primary" href=${destination}>Continuar</a>`
          : unavailable ? html`<p>A recuperação de senha está fora do ar agora.${auth.emailAtendimento ? ` Escreva para ${auth.emailAtendimento}.` : " Tente de novo mais tarde."}</p>`
          : type === "reset" && !token
            ? html`<p role="alert">Abra o link completo recebido por e-mail.</p><a href="/recuperar-senha">Solicitar outro link</a>`
          : html`<form action=${type === "login" ? "/auth/login" : undefined} method="post"
              onSubmit=${type === "login" ? undefined : submit}>
              ${type === "login" ? html`
                <input type="hidden" name="_csrf" value=${csrf} />
                <input type="hidden" name="returnUrl" value=${destination} />` : null}
              ${type === "register" ? html`<label>Nome completo
                <input name="nome" autoComplete="name" required minLength="2" maxLength="100"
                  value=${form.nome} onChange=${update("nome")} />
              </label>` : null}
              ${type === "register" ? html`<label>CPF do titular
                <input name="cpf" inputMode="numeric" autoComplete="off" required maxLength="14"
                  placeholder="000.000.000-00" value=${form.cpf || ""}
                  onChange=${(event) => { setForm({ ...form, cpf: formatCpf(event.target.value) }); setFeedback(null); }} />
              </label>` : null}
              ${type !== "reset" ? html`<label>E-mail
                <input name="email" type="email" autoComplete=${type === "login" ? "username" : "email"}
                  maxLength="254" required value=${form.email} onChange=${update("email")} />
              </label>` : null}
              ${type !== "forgot" ? html`<label>${type === "reset" ? "Nova senha" : "Senha"}
                <span className="lc-password-field">
                  <input name="senha" aria-label=${type === "reset" ? "Nova senha" : "Senha"} type=${visible ? "text" : "password"} required
                    minLength=${createsPassword ? 8 : undefined}
                    maxLength=${createsPassword ? 72 : undefined}
                    autoComplete=${createsPassword ? "new-password" : "current-password"}
                    aria-describedby=${createsPassword ? "password-hint" : undefined}
                    value=${form.senha} onChange=${update("senha")} />
                  <button type="button" aria-pressed=${visible} onClick=${() => setVisible(!visible)}>
                    ${visible ? "Ocultar" : "Mostrar"}
                  </button>
                </span>
              </label>` : null}
              ${createsPassword ? html`
                <${PasswordStrength} password=${form.senha} id="password-hint" />
                <label>Confirme a senha
                  <input type=${visible ? "text" : "password"} aria-label="Confirme a senha" required autoComplete="new-password"
                    value=${form.confirmar} onChange=${update("confirmar")} />
                </label>` : null}
              ${type === "register" ? html`<label className="lc-check">
                <input type="checkbox" name="maioridade" required checked=${!!form.maioridade}
                  onChange=${(event) => { setForm({ ...form, maioridade: event.target.checked }); setFeedback(null); }} />
                Declaro que tenho 18 anos ou mais e sou responsável pelas compras feitas nesta conta.
              </label>` : null}
              ${type === "register" ? html`<label className="lc-check">
                <input type="checkbox" name="aceiteTermos" required checked=${!!form.aceiteTermos}
                  onChange=${(event) => { setForm({ ...form, aceiteTermos: event.target.checked }); setFeedback(null); }} />
                <span>Li e aceito os <a href="/termos" target="_blank" rel="noopener">Termos de uso</a> e a
                  <a href="/privacidade" target="_blank" rel="noopener">Política de privacidade</a>.</span>
              </label>` : null}
              ${type === "login" && auth.recuperacaoSenha ? html`<a className="lc-auth-help" href="/recuperar-senha">Esqueci minha senha</a>` : null}
              <button type="submit" className="lc-btn lc-btn-primary" disabled=${busy || !auth.ready || !csrf}>
                ${busy ? "Aguarde…" : type === "forgot" ? "Enviar link" : authTitles[type]}
              </button>
            </form>`}
        <div className="lc-auth-switch">
          ${type === "login"
            ? html`<span>Primeira vez na LEVEL?</span><a href=${"/cadastro" + context}>Criar conta</a>`
            : html`<a href=${"/login" + context}>${type === "register" ? "Já tenho conta" : "Voltar para o login"}</a>`}
        </div>
      </section>
      <a href="/" className="lc-auth-return">Voltar para a loja</a>
    </main>`;
}

export function NotificationMenu({ box, readAll, refresh, openLink }) {
  const last = box?.itens[0]?.id;
  return html`<details className="lc-nav-popover lc-notification-menu"
    onToggle=${(event) => { if (event.currentTarget.open) refresh(); }}>
    <summary aria-label=${`Notificações${box?.naoLidas ? `, ${box.naoLidas} não lidas` : ""}`}>
      <${Icon} name="bell" />${box?.naoLidas ? html`<span className="lc-count">${box.naoLidas > 99 ? "99+" : box.naoLidas}</span>` : null}
    </summary>
    <div className="lc-popover-panel">
      <div className="lc-notification-heading"><strong>Notificações</strong>
        ${box?.naoLidas && last ? html`<button type="button" onClick=${() => readAll(last)}>Marcar como lidas</button>` : null}
      </div>
      ${box ? box.itens.length ? html`<ul>
        ${box.itens.map((item) => html`<li key=${item.id} className=${item.lida ? "" : "unread"}>
          <a href=${item.destino} onClick=${(event) => {
            if (event.metaKey || event.ctrlKey || event.shiftKey || event.altKey) return;
            event.preventDefault();
            event.currentTarget.closest("details").open = false;
            openLink(item.destino);
          }}><strong>${item.titulo}</strong><span>${item.mensagem}</span>
            <time dateTime=${item.criadoEm}>${dates.format(new Date(item.criadoEm))}</time></a>
        </li>`)}
      </ul>` : html`<p>Você ainda não tem notificações.</p>` : html`<p>Buscando notificações…</p>`}
    </div>
  </details>`;
}

export function PassEvents({ auth, getJson, postJson, notify }) {
  const [events, setEvents] = useState(null);
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(null);
  const load = () => getJson("/api/events").then(setEvents).catch(() => setError("Não foi possível carregar os eventos."));
  useEffect(() => { load(); }, [auth.authenticated]);
  async function claim(event) {
    setBusy(event.id);
    setError("");
    try {
      await postJson(`/api/account/events/${event.id}/claim`, {});
      await load();
      notify("Selo resgatado", event.selo);
    } catch (error) {
      setError(error.message);
    } finally {
      setBusy(null);
    }
  }
  return html`<section id="eventos" className="lc-page lc-events-page" aria-labelledby="pass-events-title">
    <section className="lc-events-hero">
      <span className="lc-eyebrow">LEVEL REWARDS</span>
      <h2 id="pass-events-title">Eventos da loja</h2>
      <p>Veja as campanhas da semana, acompanhe seu progresso e desbloqueie selos para a sua coleção.</p>
    </section>
    ${error ? html`<p className="lc-form-notice error" role="alert">${error}</p>` : null}
    ${events === null ? html`<p role="status">Carregando eventos…</p>`
      : events.length === 0 ? html`<div className="lc-event-card"><h3>Nenhum evento publicado</h3>
        <p>As próximas campanhas da loja aparecem aqui.</p><a href="#trilha-do-passe">Explorar a trilha →</a></div>`
      : html`<div className="lc-events-grid">${events.map((event) => html`
        <article className="lc-event-card" key=${event.id}>
          <div className="lc-event-top"><span className="lc-event-state">${event.estado}</span>
            <strong>${event.multiplicador}× XP</strong></div>
          <h3>${event.titulo}</h3><p>${event.descricao}</p>
          <dl><div><dt>Período</dt><dd>${dates.format(new Date(event.inicio))} – ${dates.format(new Date(event.fim))}</dd></div>
            <div><dt>Compra mínima</dt><dd>${reais.format(event.minimoCompra)} em produtos</dd></div>
            <div><dt>Limite por cliente</dt><dd>${event.limiteXp} XP</dd></div></dl>
          <div className="lc-event-reward"><span>Selo digital</span><strong>${event.selo}</strong></div>
          ${auth.authenticated ? html`
            <label className="lc-event-progress">${event.xp} de ${event.metaXp} XP para o selo
              <progress value=${Math.min(event.xp, event.metaXp)} max=${event.metaXp}></progress>
            </label>
            ${event.resgatado
              ? html`<strong>${event.xp >= event.metaXp ? "Selo na sua coleção" : "Selo indisponível após ajuste de XP"}</strong>`
              : html`<button className="lc-btn lc-btn-primary" type="button"
                  disabled=${!event.podeResgatar || busy !== null} onClick=${() => claim(event)}>
                ${busy === event.id ? "Resgatando…" : "Resgatar selo"}
              </button>`}`
            : html`<a href="/login?returnUrl=%2Fpasse%23eventos">Entre para acompanhar seu XP →</a>`}
          <small>XP da campanha separado do passe. Resgates até sete dias após o fim.</small>
        </article>`)}</div>`}
  </section>`;
}

export function EventBadges({ getJson }) {
  const [badges, setBadges] = useState([]);
  useEffect(() => { getJson("/api/account/events/badges").then(setBadges).catch(() => {}); }, []);
  if (!badges.length) return null;
  return html`<section className="lc-checkout-card lc-event-badges"><h3>Selos de eventos</h3>
    <ul>${badges.map((badge, index) => html`<li key=${index}><${Icon} name="shield" />${badge}</li>`)}</ul>
  </section>`;
}
