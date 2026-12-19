import { useEffect, useRef, useState } from "./vendor/react-bundle.js";
import { Icon } from "./experience.js";
import { AppLink, buildLoginUrl, currency, formatador, getJson, html, navigate, parseRoute, paymentStatusLabel, postJson } from "./common.js";

const TYPES = { PEDIDO: ["Pedidos", "box"], PASSE: ["XP e prêmios", "star"], ANUNCIO: ["Anúncios", "megaphone"], CONTA: ["Avisos", "bell"] };
const full = { format: valor => formatador("data", { dateStyle: "long", timeStyle: "short" }).format(valor) };
const day = { format: valor => formatador("data", { day: "2-digit", month: "short" }).format(valor) };
const hour = { format: valor => formatador("data", { timeStyle: "short" }).format(valor) };
const mailUrl = id => `/conta/correio${id ? `?mensagem=${id}` : ""}`;

/** "agora", "há 5 min", a hora de hoje ou a data. */
function when(value) {
  const date = new Date(value);
  const minutes = Math.floor((Date.now() - date) / 60_000);
  if (minutes < 1) return "agora";
  if (minutes < 60) return `há ${minutes} min`;
  return date.toDateString() === new Date().toDateString() ? hour.format(date) : day.format(date);
}

/** Uma linha de mensagem, igual no sino e no Correio. */
function MailRow({ item, current, onOpen }) {
  return html`<li className=${item.lida ? "" : "unread"}>
    <a href=${mailUrl(item.id)} aria-current=${current ? "true" : undefined} onClick=${event => {
      if (event.metaKey || event.ctrlKey || event.shiftKey || event.altKey || event.button !== 0) return;
      event.preventDefault();
      onOpen(item, event.currentTarget);
    }}>
      <span className="lc-mail-icon" data-tipo=${item.tipo}><${Icon} name=${TYPES[item.tipo][1]} /></span>
      <span className="lc-mail-copy"><strong>${item.titulo}</strong><span>${item.mensagem}</span></span>
      <time dateTime=${item.criadoEm}>${when(item.criadoEm)}</time>
      ${item.lida ? null : html`<span className="lc-sr-only">Não lida</span>`}
    </a></li>`;
}

/** Sino do cabeçalho: as últimas mensagens e a porta de entrada do Correio. */
export function NotificationMenu({ box, readAll, refresh }) {
  const last = box?.itens[0]?.id;
  return html`<details className="lc-nav-popover lc-notification-menu"
    onToggle=${event => { if (event.currentTarget.open) refresh(); }}>
    <summary aria-label=${`Notificações${box?.naoLidas ? `, ${box.naoLidas} não lidas` : ""}`}>
      <${Icon} name="bell" />${box?.naoLidas ? html`<span className="lc-count">${box.naoLidas > 99 ? "99+" : box.naoLidas}</span>` : null}
    </summary>
    <div className="lc-popover-panel">
      <div className="lc-notification-heading"><strong>Notificações</strong>
        ${box?.naoLidas && last ? html`<button type="button" onClick=${() => readAll(last)}>Marcar como lidas</button>` : null}
      </div>
      ${box ? box.itens.length ? html`<ul className="lc-mail-list">
        ${box.itens.slice(0, 6).map(item => html`<${MailRow} key=${item.id} item=${item} onOpen=${(opened, link) => {
          link.closest("details").open = false;
          navigate(mailUrl(opened.id));
        }} />`)}
      </ul>` : html`<p>Você ainda não tem notificações.</p>` : html`<p>Buscando notificações…</p>`}
      <a className="lc-mail-all" href="/conta/correio" onClick=${event => {
        if (event.metaKey || event.ctrlKey || event.shiftKey || event.altKey || event.button !== 0) return;
        event.preventDefault();
        event.currentTarget.closest("details").open = false;
        navigate("/conta/correio");
      }}>Ver tudo no Correio</a>
    </div>
  </details>`;
}

/** O pedido como está agora, dentro da mensagem. */
function OrderDetails({ id }) {
  const [order, setOrder] = useState(null);
  useEffect(() => {
    let active = true;
    getJson(`/api/account/orders/${id}`).then(data => { if (active) setOrder(data); }).catch(() => {});
    return () => { active = false; };
  }, [id]);
  if (!order) return null;
  return html`<section className="lc-mail-box" aria-label="Pedido desta mensagem">
    <h3>Pedido ${order.numero}</h3>
    <ul className="lc-mail-items">${order.itens.map((item, i) => html`<li key=${i}><img src=${item.imagemUrl || "/images/sem-foto.png"} alt="" loading="lazy" decoding="async" />
      <span>${item.nome}<small>${item.quantidade} ${item.quantidade === 1 ? "unidade" : "unidades"}</small></span><strong>${currency(item.subtotal)}</strong></li>`)}</ul>
    <dl><div><dt>Situação agora</dt><dd>${order.situacao.titulo}</dd></div>
      <div><dt>Pagamento</dt><dd>${paymentStatusLabel(order.pagamentoStatus)}</dd></div>
      <div><dt>Total</dt><dd>${currency(order.total)}</dd></div></dl>
  </section>`;
}

/** O ganho separado em partes e o progresso atual do passe. */
function XpDetails({ text }) {
  const [pass, setPass] = useState(null);
  useEffect(() => {
    let active = true;
    getJson("/api/pass/current").then(data => { if (active) setPass(data); }).catch(() => {});
    return () => { active = false; };
  }, []);
  const [gain, reason, ...extra] = text.split(" · ");
  return html`<section className="lc-mail-box" aria-label="Detalhes do ganho de XP">
    <p className="lc-mail-xp">${gain}</p>
    <dl><div><dt>Motivo</dt><dd>${reason}</dd></div>
      ${extra.map(part => html`<div key=${part}><dt>Também</dt><dd>${part}</dd></div>`)}</dl>
    ${pass ? html`<label>Seu passe agora: nível ${pass.nivelAtual} de ${pass.totalNiveis}
      <progress max=${pass.xpPorNivel} value=${Math.min(pass.xpNoNivelAtual, pass.xpPorNivel)}></progress>
      <small>${pass.nivelAtual >= pass.totalNiveis ? "Último nível alcançado" : `Faltam ${pass.xpParaProximoNivel} XP para o próximo nível`}</small></label>` : null}
  </section>`;
}

const ACTIONS = [[/^\/pedidos\/\d+/, "Ver pedido"], [/^\/conta\/digitais/, "Ver produtos digitais"], [/^\/(passe|eventos)/, "Ver passe"],
  [/^\/produto\//, "Ver produto"], [/^\/conta\/favoritos/, "Ver favoritos"], [/^\/admin/, "Abrir no admin"], [/^\/ofertas/, "Ver ofertas"]];

function Message({ item, heading }) {
  const order = item.tipo === "PEDIDO" && item.destino.match(/^\/pedidos\/(\d+)/);
  const xp = item.tipo === "PASSE" && /^\+\d+ XP · /.test(item.mensagem);
  const label = ACTIONS.find(([pattern]) => pattern.test(item.destino))?.[1] || "Ver mais";
  return html`<article className="lc-mail-message">
    <header><span className="lc-mail-icon" data-tipo=${item.tipo}><${Icon} name=${TYPES[item.tipo][1]} /></span>
      <div><h2 ref=${heading} tabIndex="-1">${item.titulo}</h2>
        <p>${TYPES[item.tipo][0]} · <time dateTime=${item.criadoEm}>${full.format(new Date(item.criadoEm))}</time></p></div></header>
    ${xp ? html`<${XpDetails} text=${item.mensagem} />` : order && /^Pedido \S+$/.test(item.mensagem) ? null : html`<p className="lc-mail-text">${item.detalhe || item.mensagem}</p>`}
    ${order ? html`<${OrderDetails} key=${order[1]} id=${order[1]} />` : null}
    ${item.destino === "/conta/correio" ? null : item.destino.startsWith("/admin")
      ? html`<a href=${item.destino} className="lc-btn lc-btn-primary">${label}</a>`
      : html`<${AppLink} href=${item.destino} className="lc-btn lc-btn-primary">${label}<//>`}
  </article>`;
}

/** Correio: todas as mensagens à esquerda e a escolhida, completa, à direita. No celular, uma de cada vez. */
export function MailPage({ auth, route, box, readAll, refresh }) {
  const openId = Number(parseRoute(route).params.get("mensagem")) || null;
  const [type, setType] = useState("");
  const [mail, setMail] = useState(null);
  const [message, setMessage] = useState(null);
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  const heading = useRef(null);
  const newest = box?.itens[0]?.id;
  const load = before => getJson(`/api/account/notifications/inbox?${new URLSearchParams({ ...(type ? { tipo: type } : {}), ...(before ? { antes: before } : {}) })}`);

  useEffect(() => {
    if (!auth.authenticated) return;
    let active = true;
    load().then(data => { if (active) { setMail(data); setError(""); } })
      .catch(() => { if (active) setError("Não foi possível carregar seu correio."); });
    return () => { active = false; };
  }, [auth.authenticated, auth.id, type, newest]);

  useEffect(() => {
    if (!auth.authenticated || !openId) { setMessage(null); return; }
    let active = true;
    postJson(`/api/account/notifications/${openId}/open`, {}).then(item => {
      if (!active) return;
      setMessage(item);
      setError("");
      setMail(current => current && { ...current, itens: current.itens.map(entry => entry.id === item.id ? item : entry) });
      refresh();
      requestAnimationFrame(() => heading.current?.focus({ preventScroll: true }));
    }).catch(failure => { if (active) { setMessage(null); setError(failure.message); } });
    return () => { active = false; };
  }, [auth.authenticated, auth.id, openId]);

  if (auth.ready && !auth.authenticated) return html`<main className="lc-page"><h1>Correio</h1><div className="lc-empty-state">
    <p>Entre na sua conta para ver suas mensagens.</p>
    <${AppLink} href=${buildLoginUrl("/conta/correio")} className="lc-btn lc-btn-primary">Entrar<//></div></main>`;

  async function more() {
    setBusy(true);
    try {
      const next = await load(mail.itens.at(-1).id);
      setMail(current => ({ ...next, itens: [...current.itens, ...next.itens] }));
    } catch { setError("Não foi possível carregar mais mensagens."); }
    finally { setBusy(false); }
  }
  async function readEverything() {
    await readAll(newest);
    setMail(current => current && { ...current, itens: current.itens.map(item => ({ ...item, lida: true })) });
  }

  return html`<main className="lc-page lc-mail-page" data-aberta=${Boolean(openId)}>
    <header className="lc-account-head"><div><h1>Correio</h1>
        <p role="status">${box ? box.naoLidas ? `${box.naoLidas} ${box.naoLidas === 1 ? "mensagem não lida" : "mensagens não lidas"}` : "Tudo lido" : ""}</p></div>
      ${box?.naoLidas && newest ? html`<button type="button" className="lc-btn lc-btn-ghost" onClick=${readEverything}>Marcar todas como lidas</button>` : null}</header>
    <div className="lc-mail-filters" role="group" aria-label="Filtrar mensagens">
      ${[["", "Todas"], ...Object.entries(TYPES).map(([key, [label]]) => [key, label])].map(([key, label]) => html`<button key=${key} type="button"
        aria-pressed=${type === key} onClick=${() => setType(key)}>${label}</button>`)}
    </div>
    ${error ? html`<p role="alert" className="lc-form-notice error">${error}</p>` : null}
    <div className="lc-mail">
      <section className="lc-mail-inbox" aria-label="Mensagens">
        ${!mail ? error ? null : html`<p role="status">Carregando mensagens…</p>`
          : mail.itens.length ? html`<ul className="lc-mail-list">${mail.itens.map(item => html`<${MailRow} key=${item.id} item=${item}
              current=${item.id === openId} onOpen=${opened => navigate(mailUrl(opened.id))} />`)}</ul>
            ${mail.temMais ? html`<button type="button" className="lc-btn lc-btn-soft" disabled=${busy} onClick=${more}>Mostrar mais</button>` : null}`
          : html`<p>${type ? "Nenhuma mensagem deste tipo." : "Seu correio está vazio. Avisos de pedidos, XP e novidades da loja aparecem aqui."}</p>`}
      </section>
      <section className="lc-mail-reader" aria-label="Mensagem aberta">
        ${openId ? html`<${AppLink} href="/conta/correio" className="lc-mail-back">‹ Voltar ao correio<//>` : null}
        ${message && message.id === openId ? html`<${Message} key=${message.id} item=${message} heading=${heading} />`
          : html`<p className="lc-mail-empty"><${Icon} name="mail" />${openId && !error ? "Abrindo mensagem…" : "Escolha uma mensagem para ver os detalhes."}</p>`}
      </section>
    </div>
  </main>`;
}
