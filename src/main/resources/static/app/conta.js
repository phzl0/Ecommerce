import { useEffect, useRef, useState } from "./vendor/react-bundle.js";
import { Icon } from "./experience.js";
import { AppLink, deleteJson, formatCep, getCsrfToken, getJson, html, paymentStatusLabel, postJson, putJson, requireLogin, pontos } from "./common.js";
import { AddressFields, addressErrors, focusFirstError } from "./endereco.js";

const menu = [
  ["/conta", "Minha conta", "home"],
  ["/pedidos", "Meus pedidos", "box"],
  ["/conta/correio", "Correio", "mail"],
  ["/conta/favoritos", "Favoritos", "heart"],
  ["/conta/digitais", "Produtos digitais", "key"],
  ["/conta/cupons", "Cupons", "tag"],
  ["/conta/historico", "Histórico", "clock"],
  ["/conta/opinioes", "Opiniões", "star"],
  ["/conta/perguntas", "Perguntas", "help"],
  ["/conta/reclamacoes", "Reclamações", "refresh"],
  ["/perfil?aba=progresso", "Progresso e XP", "pulse"],
  ["/conta/vip", "Meu VIP", "star"],
  ["/conta/beneficios", "Meu Baú", "gift"],
  ["/perfil", "Meu perfil", "user"],
  ["/perfil?aba=jogador", "Perfil de jogador", "flame"],
  ["/perfil?aba=seguranca", "Segurança", "lock"],
  ["/conta/endereco", "Endereços", "pin"],
  ["/conta/comunicacoes", "Comunicações", "megaphone"],
  ["/conta/vender", "Vender na LEVEL", "box"],
  ["/conta/privacidade", "Privacidade", "shield"],
];

/** Menu fixo ao lado de todas as telas da conta; no celular, uma faixa que desliza. */
export function AccountLayout({ route, children }) {
  const nav = useRef(null);
  const { pathname, searchParams } = new URL(route, location.origin);
  const tab = searchParams.get("aba");
  const here = pathname === "/perfil" && ["progresso", "seguranca", "jogador"].includes(tab) ? `/perfil?aba=${tab}`
    : pathname.startsWith("/pedidos") ? "/pedidos" : pathname.startsWith("/conta/bau") ? "/conta/beneficios" : pathname;
  useEffect(() => {
    const current = nav.current.querySelector('[aria-current="page"]');
    if (current) nav.current.scrollLeft = current.offsetLeft - 16;
  }, [here]);
  return html`<div className="lc-account-layout">
    <div className="lc-account-side">
      <nav ref=${nav} aria-label="Menu da sua conta">
        ${menu.map(([href, label, icon]) => html`<${AppLink} key=${href} href=${href} current=${here === href}><${Icon} name=${icon} /><span>${label}</span><//>`)}
      </nav>
      <form action="/auth/logout" method="post"><input type="hidden" name="_csrf" value=${getCsrfToken()} />
        <button type="submit">Sair da conta</button></form>
    </div>
    <div className="lc-account-content">${children}</div>
  </div>`;
}

function AccountCards({ label, items }) {
  return html`<nav className="lc-account-cards" aria-label=${label}>
    ${items.map(([href, title, description, icon]) => html`<${AppLink} key=${href} href=${href}>
      <${Icon} name=${icon} /><strong>${title}</strong><small>${description}</small><//>`)}
  </nav>`;
}

/** Entrada da conta: quem é, o que falta resolver, o último pedido e os atalhos. */
export function AccountPage({ auth }) {
  const [order, setOrder] = useState(null);
  const [pass, setPass] = useState(null);
  const [vip, setVip] = useState(null);
  const [progressoPronto, setProgressoPronto] = useState(false);
  useEffect(() => {
    if (!auth.authenticated) return;
    let active = true;
    // Cada bloco é independente: se um falhar, a página continua útil.
    getJson("/api/account/orders").then(data => { if (active) setOrder(data.find(item => item.status !== "CANCELADO") || null); }).catch(() => {});
    Promise.allSettled([
      getJson("/api/pass/current").then(data => { if (active) setPass(data); }),
      getJson("/api/account/vip").then(data => { if (active) setVip(data); }),
    ]).then(() => { if (active) setProgressoPronto(true); });
    return () => { active = false; };
  }, [auth.authenticated, auth.id]);

  if (!auth.authenticated) return html`<main className="lc-page lc-account-page">
    <header className="lc-account-head"><h1>Minha conta</h1></header>
    <${AccountCards} label="Opções da conta" items=${[
      ["/login", "Entrar", "Acesse seus pedidos e dados da conta.", "user"],
      ["/cadastro", "Criar conta", "Cadastre-se para acompanhar compras e benefícios.", "check"],
      ["/catalogo", "Explorar catálogo", "Continue navegando pela loja.", "search"],
    ]} />
  </main>`;

  const item = order?.itens?.[0];
  return html`<main className="lc-page lc-account-page">
    <header className="lc-account-identity">
      ${auth.avatarPasse ? html`<img className="lc-account-avatar" src=${`/api/pass/rewards/${auth.avatarPasse}/download?inline=true`} alt="" />`
        : html`<span className="lc-account-avatar" aria-hidden="true">${(auth.nome || "?").trim().charAt(0).toUpperCase()}</span>`}
      <div><h1>${auth.nome}</h1><p>${auth.email}</p></div>
      ${auth.badgePasse ? html`<img className="lc-account-badge" src=${`/api/pass/rewards/${auth.badgePasse}/download?inline=true`} alt="Conquista equipada" />` : null}
    </header>
    <${EmailNotice} auth=${auth} />
    ${!auth.cadastroCompleto ? html`<section className="lc-account-alert" aria-label="Cadastro incompleto"><${Icon} name="cpf" />
      <p>Complete seu cadastro para poder comprar</p><${AppLink} href="/perfil" className="lc-btn lc-btn-primary">Completar<//></section>` : null}
    ${order ? html`<section className="lc-account-order" aria-labelledby="ultimo-pedido">
      <header><h2 id="ultimo-pedido">Último pedido</h2><${AppLink} href="/pedidos">Ver todos<//></header>
      <div><img src=${item?.imagemUrl || "/images/sem-foto.png"} alt="" loading="lazy" decoding="async" />
        <p><strong data-status=${order.status}>${order.situacao.titulo}</strong><span>${item?.nome || `Pedido ${order.numero}`}${order.itens?.length > 1 ? ` e mais ${order.itens.length - 1}` : ""}</span>
          <small>${order.dataPedido.slice(0, 10)} · ${paymentStatusLabel(order.pagamentoStatus)}</small></p>
        <${AppLink} href=${`/pedidos/${order.id}`} className="lc-btn lc-btn-soft">Acompanhar<//></div>
    </section>` : null}
    ${pass || vip || !progressoPronto ? html`<${ProgressoJogo} pass=${pass} vip=${vip} />` : null}
    <${AccountCards} label="Opções da conta" items=${[
      ["/conta/correio", "Correio", "Pedidos, XP e novidades da loja.", "mail"],
      ["/perfil", "Informações do seu perfil", "Nome, e-mail, CPF e foto de perfil.", "user"],
      ["/perfil?aba=jogador", "Perfil de jogador", "Nome de exibição, moldura e o link do seu perfil.", "flame"],
      ["/perfil?aba=seguranca", "Segurança", "Senha, aparelhos conectados e atividade.", "lock"],
      ["/conta/endereco", "Endereços", "Endereços salvos na sua conta.", "pin"],
      ["/conta/favoritos", "Favoritos", "Produtos guardados e avisos de desconto.", "heart"],
      ["/conta/digitais", "Produtos digitais", "Códigos e arquivos que você comprou.", "key"],
      ["/conta/cupons", "Cupons", "Seus cupons do passe e das campanhas.", "tag"],
      ["/conta/historico", "Histórico", "Produtos que você viu neste navegador.", "clock"],
      ["/conta/opinioes", "Opiniões", "Avalie o que comprou e veja suas avaliações.", "star"],
      ["/conta/perguntas", "Perguntas", "Suas perguntas sobre produtos e as respostas.", "help"],
      ["/conta/reclamacoes", "Reclamações", "Não recebidos, trocas e devoluções.", "refresh"],
      ["/conta/comunicacoes", "Comunicações", "Escolha os e-mails que quer receber.", "megaphone"],
      ["/conta/beneficios", "Meu Baú", "Cupons, prêmios e itens que você ganhou.", "gift"],
      ["/passe/missoes", "Missões", "Ganhe XP comprando e participando.", "star"],
      ["/conta/privacidade", "Privacidade", "Baixe seus dados e veja como são usados.", "shield"],
      ["/ajuda", "Central de ajuda", "Entrega, trocas, Pix, passe e conta.", "help"],
    ]} />
    <p className="lc-account-foot">Você pode <${AppLink} href="/conta/privacidade">excluir sua conta<//> quando quiser.</p>
    <form action="/auth/logout" method="post" className="lc-account-leave"><input type="hidden" name="_csrf" value=${getCsrfToken()} />
      <button type="submit" className="lc-btn lc-btn-ghost">Sair da conta</button></form>
  </main>`;
}

/** Painel de jogo da conta: nível do passe, degrau VIP e o Baú, cada um levando à sua página. */
function ProgressoJogo({ pass, vip }) {
  const premios = pass ? pass.niveis.filter(n => n.disponivelParaResgate).length : 0;
  const proximoVip = vip ? vip.niveis.find(n => vip.pontos < n.pontos) : null;
  // Chave fixa por cartão: sem ela o Preact reaproveita o link do Baú para o VIP e o cartão "anda" na tela.
  const vazio = (chave, classe = "") => html`<span key=${chave} className=${`lc-account-jogo-vazio ${classe}`} aria-hidden="true">
    <small>${"\u00a0"}</small><strong>${"\u00a0"}</strong><em>${"\u00a0"}</em></span>`;
  return html`<section className="lc-jogo-painel lc-account-jogo" aria-label="Seu progresso" aria-busy=${!pass && !vip}>
    ${pass ? html`<${AppLink} key="passe" href="/passe" className="lc-account-jogo-passe">
      <span className="lc-selo-nivel" aria-hidden="true">${pass.nivelAtual}</span>
      <span><small>PassLevel</small><strong>Nível ${pass.nivelAtual} de ${pass.totalNiveis}</strong>
        <progress aria-label="Progresso para o próximo nível" max=${pass.xpPorNivel} value=${Math.min(pass.xpNoNivelAtual, pass.xpPorNivel)}></progress>
        <em>${pass.nivelAtual >= pass.totalNiveis ? "Último nível alcançado" : `Faltam ${pontos(pass.xpParaProximoNivel)} XP para o próximo nível`}</em></span><//>` : vazio("passe", "lc-account-jogo-passe")}
    ${vip ? html`<${AppLink} key="vip" href="/conta/vip"><small>VIP</small><strong>${vip.nivel}</strong>
      <em>${proximoVip ? `Faltam ${pontos(proximoVip.pontos - vip.pontos)} pontos para ${proximoVip.nome}` : `${pontos(vip.pontos)} pontos`}</em><//>` : vazio("vip")}
    <${AppLink} key="bau" href="/conta/beneficios" data-alerta=${premios > 0}><small>Meu Baú</small>
      <strong>${premios ? `${premios} ${premios === 1 ? "prêmio" : "prêmios"} para pegar` : "Abrir o Baú"}</strong>
      <em>Cupons, prêmios e itens</em><//>
  </section>`;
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

/** Link da troca de e-mail (etapa D2): conclui a troca e pede para entrar de novo com o e-mail novo. */
export function ConfirmEmailChangePage({ onConfirmed }) {
  const [result, setResult] = useState(null);
  const started = useRef(false);
  useEffect(() => {
    if (started.current) return;
    started.current = true;
    const token = new URLSearchParams(window.location.hash.slice(1)).get("token");
    window.history.replaceState(window.history.state, "", window.location.pathname);
    if (!token) { setResult({ error: "Abra o link completo recebido no e-mail novo." }); return; }
    postJson("/api/auth/email/change/confirm", { token }).then(data => { setResult({ email: data.email }); onConfirmed(); })
      .catch(error => setResult({ error: error.message }));
  }, []);
  return html`<main className="lc-page"><div className="lc-empty-state">
    <h1>${!result ? "Trocando seu e-mail…" : result.error ? "Não foi possível trocar o e-mail" : "E-mail alterado"}</h1>
    ${result ? html`<p role=${result.error ? "alert" : "status"}>${result.error
      || html`Pronto! Agora o e-mail da sua conta é <strong>${result.email}</strong>. Por segurança, saímos da conta em todos os aparelhos: entre de novo com o e-mail novo.`}</p>
      <${AppLink} href=${result.error ? "/perfil" : "/login"} className="lc-btn lc-btn-primary">${result.error ? "Ir para Meu perfil" : "Entrar"}<//>` : null}
  </div></main>`;
}

const emptyAddress = Object.fromEntries(["apelido", "cep", "endereco", "numero", "complemento", "bairro", "cidade", "estado"].map(field => [field, ""]));

export function AddressPage({ addresses, onChange, notify, backHref = "/conta" }) {
  const [form, setForm] = useState(null); // null = só a lista; com id = editando
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  const values = form || (addresses.length ? null : emptyAddress);
  const [errors, setErrors] = useState({});
  const change = patch => {
    setForm(current => ({ ...(current || emptyAddress), ...patch }));
    setErrors(current => Object.fromEntries(Object.entries(current).filter(([field]) => !(field in patch))));
  };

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
    const invalid = addressErrors(values);
    setErrors(invalid);
    if (Object.keys(invalid).length) { focusFirstError(event.currentTarget); return; }
    run(() => values.id ? putJson(`/api/account/addresses/${values.id}`, values) : postJson("/api/account/addresses", values),
      "Endereço salvo", `${values.cidade} · ${formatCep(values.cep.replace(/\D/g, ""))}`);
  };

  return html`<main className="lc-page lc-account-page">
    <header className="lc-store-heading">
      ${backHref === "/sacola" ? html`<${AppLink} href="/sacola">‹ Meu carrinho<//>` : null}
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
          <button type="button" className="lc-btn lc-btn-ghost" onClick=${() => { setErrors({}); setForm({ ...saved, apelido: saved.apelido || "" }); }}>Editar</button>
          ${!saved.principal ? html`<button type="button" className="lc-btn lc-btn-ghost" disabled=${busy}
            onClick=${() => run(() => putJson(`/api/account/addresses/${saved.id}/principal`, {}), "Endereço principal alterado", saved.cidade)}>Usar como principal</button>` : null}
          <button type="button" className="lc-btn lc-btn-ghost" disabled=${busy}
            onClick=${() => run(() => deleteJson(`/api/account/addresses/${saved.id}`), "Endereço removido", saved.endereco)}>Remover</button>
        </div></li>`)}
    </ul>` : null}
    ${values ? html`<form key=${values.id || "new"} className="lc-checkout-card lc-address-form" noValidate onSubmit=${save}>
      <h2>${values.id ? "Editar endereço" : "Novo endereço"}</h2>
      <div className="lc-form-grid two"><label>Apelido (opcional)<input value=${values.apelido || ""} maxLength="40" placeholder="Ex.: Casa, Trabalho"
        onChange=${event => change({ apelido: event.target.value })} /></label></div>
      <${AddressFields} values=${values} onChange=${change} errors=${errors} />
      <div className="lc-inline-actions">
        <button type="submit" className="lc-btn lc-btn-primary" disabled=${busy}>${busy ? "Salvando…" : "Salvar endereço"}</button>
        ${addresses.length ? html`<button type="button" className="lc-btn lc-btn-ghost" onClick=${() => { setErrors({}); setForm(null); }}>Cancelar</button>` : null}
      </div>
    </form>` : addresses.length < 10 ? html`<button type="button" className="lc-btn lc-btn-primary" onClick=${() => setForm(emptyAddress)}>Adicionar outro endereço</button>` : null}
  </main>`;
}
