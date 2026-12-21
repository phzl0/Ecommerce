/** Correio (redesenho, etapa 6): pastas com não lidas, lista com seleção múltipla e leitura ao lado.
 *  No sino, "Tirar do sino" só esconde a mensagem dali; excluir de vez é só aqui, com confirmação. */
import { useEffect, useRef, useState } from "./vendor/react-bundle.js";
import { Icon } from "./experience.js";
import { AppLink, buildLoginUrl, currency, formatador, getJson, html, navigate, parseRoute, paymentStatusLabel, postJson, pontos } from "./common.js";
import { confirmar } from "./confirmar.js";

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

/** Uma linha de mensagem, igual no sino e no Correio. {@code antes} e {@code depois} são a caixa de seleção e o botão do sino. */
function MailRow({ item, current, onOpen, antes = null, depois = null, marcada = false }) {
  return html`<li className=${`${item.lida ? "" : "unread"}${marcada ? " marcada" : ""}`}>
    ${antes}
    <a href=${mailUrl(item.id)} aria-current=${current ? "true" : undefined} onClick=${event => {
      if (event.metaKey || event.ctrlKey || event.shiftKey || event.altKey || event.button !== 0) return;
      event.preventDefault();
      onOpen(item, event.currentTarget);
    }}>
      <span className="lc-mail-icon" data-tipo=${item.tipo}><${Icon} name=${TYPES[item.tipo][1]} /></span>
      <span className="lc-mail-copy"><strong>${item.titulo}</strong><span>${item.mensagem}</span></span>
      <time dateTime=${item.criadoEm}>${when(item.criadoEm)}</time>
      ${item.lida ? null : html`<span className="lc-sr-only">Não lida</span>`}
    </a>
    ${depois}</li>`;
}

/** Sino do cabeçalho: as últimas mensagens e a porta de entrada do Correio. Tirar daqui não apaga do Correio. */
export function NotificationMenu({ box, readAll, refresh }) {
  const [aviso, setAviso] = useState("");
  const last = box?.itens[0]?.id;
  const visiveis = box ? box.itens.slice(0, 6) : [];
  async function tirar(ids) {
    try {
      await postJson("/api/account/notifications/hide", { ids });
      setAviso(ids.length === 1 ? "Tirada do sino. Continua no Correio." : "Sino limpo. As mensagens continuam no Correio.");
      refresh();
    } catch { setAviso("Não foi possível tirar do sino. Tente de novo."); }
  }
  return html`<details className="lc-nav-popover lc-notification-menu"
    onToggle=${event => { if (event.currentTarget.open) { setAviso(""); refresh(); } }}>
    <summary aria-label=${`Notificações${box?.naoLidas ? `, ${box.naoLidas} não lidas` : ""}`}>
      <${Icon} name="bell" />${box?.naoLidas ? html`<span className="lc-count">${box.naoLidas > 99 ? "99+" : box.naoLidas}</span>` : null}
    </summary>
    <div className="lc-popover-panel">
      <div className="lc-notification-heading"><strong>Notificações</strong>
        <span>
          ${box?.naoLidas && last ? html`<button type="button" onClick=${() => readAll(last)}>Marcar como lidas</button>` : null}
          ${visiveis.length ? html`<button type="button" onClick=${() => tirar(box.itens.map(item => item.id))}>Limpar sino</button>` : null}
        </span>
      </div>
      ${aviso ? html`<p role="status" className="lc-notification-aviso">${aviso}</p>` : null}
      ${box ? visiveis.length ? html`<ul className="lc-mail-list">
        ${visiveis.map(item => html`<${MailRow} key=${item.id} item=${item} onOpen=${(opened, link) => {
          link.closest("details").open = false;
          navigate(mailUrl(opened.id));
        }} depois=${html`<button type="button" className="lc-mail-hide" aria-label=${`Tirar do sino: ${item.titulo}`}
          title="Tirar do sino (continua no Correio)" onClick=${() => tirar([item.id])}><${Icon} name="close" /></button>`} />`)}
      </ul>` : html`<p>Nada no sino. Suas mensagens ficam no Correio.</p>` : html`<p>Buscando notificações…</p>`}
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
      <small>${pass.nivelAtual >= pass.totalNiveis ? "Último nível alcançado" : `Faltam ${pontos(pass.xpParaProximoNivel)} XP para o próximo nível`}</small></label>` : null}
  </section>`;
}

const ACTIONS = [[/^\/pedidos\/\d+/, "Ver pedido"], [/^\/conta\/digitais/, "Ver produtos digitais"], [/^\/eventos/, "Ver eventos"], [/^\/passe/, "Ver passe"],
  [/^\/produto\//, "Ver produto"], [/^\/conta\/favoritos/, "Ver favoritos"], [/^\/admin/, "Abrir no admin"], [/^\/ofertas/, "Ver ofertas"]];

function Message({ item, heading, naoLer, excluir }) {
  const order = item.tipo === "PEDIDO" && item.destino.match(/^\/pedidos\/(\d+)/);
  const xp = item.tipo === "PASSE" && /^\+[\d.]+ XP · /.test(item.mensagem);
  const label = ACTIONS.find(([pattern]) => pattern.test(item.destino))?.[1] || "Ver mais";
  return html`<article className="lc-mail-message">
    <header><span className="lc-mail-icon" data-tipo=${item.tipo}><${Icon} name=${TYPES[item.tipo][1]} /></span>
      <div><h2 ref=${heading} tabIndex="-1">${item.titulo}</h2>
        <p>${TYPES[item.tipo][0]} · <time dateTime=${item.criadoEm}>${full.format(new Date(item.criadoEm))}</time></p></div>
      <div className="lc-mail-acoes-msg">
        <button type="button" className="lc-mail-acao" aria-label="Marcar esta mensagem como não lida" title="Marcar como não lida"
          onClick=${() => naoLer(item)}><${Icon} name="envelope" /><span>Não lida</span></button>
        <button type="button" className="lc-mail-acao perigo" aria-label="Excluir esta mensagem de vez" title="Excluir de vez"
          onClick=${() => excluir([item.id])}><${Icon} name="trash" /><span>Excluir</span></button>
      </div></header>
    ${xp ? html`<${XpDetails} text=${item.mensagem} />` : order && /^Pedido \S+$/.test(item.mensagem) ? null : html`<p className="lc-mail-text">${item.detalhe || item.mensagem}</p>`}
    ${order ? html`<${OrderDetails} key=${order[1]} id=${order[1]} />` : null}
    ${item.destino === "/conta/correio" ? null : item.destino.startsWith("/admin")
      ? html`<a href=${item.destino} className="lc-btn lc-btn-primary">${label}</a>`
      : html`<${AppLink} href=${item.destino} className="lc-btn lc-btn-primary">${label}<//>`}
  </article>`;
}

const PASTAS = [["", "Todas", "mail"], ["NAO_LIDAS", "Não lidas", "envelope"], ...Object.entries(TYPES).map(([key, [label, icon]]) => [key, label, icon])];

/** Caixa de "selecionar todas" que fica no meio-termo quando só algumas estão marcadas. */
function SelecionarTodas({ total, marcadas, alternar }) {
  const caixa = useRef(null);
  useEffect(() => { if (caixa.current) caixa.current.indeterminate = marcadas > 0 && marcadas < total; }, [marcadas, total]);
  return html`<label className="lc-mail-check"><input ref=${caixa} type="checkbox" disabled=${!total}
    checked=${total > 0 && marcadas === total} onChange=${alternar} aria-label="Selecionar todas as mensagens mostradas" />
    <span aria-live="polite">${marcadas ? `${marcadas} ${marcadas === 1 ? "selecionada" : "selecionadas"}` : "Selecionar"}</span></label>`;
}

/** Correio: pastas à esquerda, a lista no meio e a mensagem escolhida, completa, à direita. No celular, uma de cada vez. */
export function MailPage({ auth, route, readAll, refresh }) {
  const openId = Number(parseRoute(route).params.get("mensagem")) || null;
  const [pasta, setPasta] = useState("");
  const [mail, setMail] = useState(null);
  const [message, setMessage] = useState(null);
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  const [marcadas, setMarcadas] = useState(() => new Set());
  const heading = useRef(null);
  const load = before => getJson(`/api/account/notifications/inbox?${new URLSearchParams({
    ...(TYPES[pasta] ? { tipo: pasta } : {}), ...(pasta === "NAO_LIDAS" ? { naoLidas: "true" } : {}), ...(before ? { antes: before } : {}) })}`);
  // Depois de uma ação, só os números das pastas são buscados de novo; a lista mostrada fica como está.
  const recontar = () => load().then(fresh => setMail(current => current && { ...current, naoLidas: fresh.naoLidas,
    naoLidasPorTipo: fresh.naoLidasPorTipo, ultimoId: fresh.ultimoId })).catch(() => {});

  useEffect(() => {
    if (!auth.authenticated) return;
    let active = true;
    setMarcadas(new Set());
    load().then(data => { if (active) { setMail(data); setError(""); } })
      .catch(() => { if (active) setError("Não foi possível carregar seu correio."); });
    return () => { active = false; };
  }, [auth.authenticated, auth.id, pasta]);

  useEffect(() => {
    if (!auth.authenticated || !openId) { setMessage(null); return; }
    let active = true;
    postJson(`/api/account/notifications/${openId}/open`, {}).then(item => {
      if (!active) return;
      setMessage(item);
      setError("");
      setMail(current => current && { ...current, itens: current.itens.map(entry => entry.id === item.id ? item : entry) });
      refresh();
      recontar();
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
    await readAll(mail.ultimoId);
    setMail(current => current && { ...current, itens: current.itens.map(item => ({ ...item, lida: true })) });
    recontar();
  }
  async function marcar(ids, lida) {
    setError("");
    try {
      await postJson("/api/account/notifications/mark", { ids, lida });
      const escolhidas = new Set(ids);
      setMail(current => current && { ...current, itens: current.itens.map(item => escolhidas.has(item.id) ? { ...item, lida } : item) });
      setMarcadas(new Set());
      refresh();
      recontar();
      return true;
    } catch (failure) { setError(failure.message || "Não foi possível atualizar as mensagens."); return false; }
  }
  async function excluir(ids) {
    const uma = ids.length === 1;
    const ok = await confirmar({
      title: uma ? "Excluir esta mensagem de vez?" : `Excluir ${ids.length} mensagens de vez?`,
      text: `${uma ? "Ela sai" : "Elas saem"} do Correio e do sino e não ${uma ? "pode" : "podem"} ser recuperada${uma ? "" : "s"}.`,
      confirm: "Excluir de vez",
    });
    if (!ok) return;
    setError("");
    try {
      await postJson("/api/account/notifications/delete", { ids });
      const removidas = new Set(ids);
      setMail(current => current && { ...current, itens: current.itens.filter(item => !removidas.has(item.id)) });
      setMarcadas(new Set());
      if (openId && removidas.has(openId)) navigate("/conta/correio");
      refresh();
      recontar();
    } catch (failure) { setError(failure.message || "Não foi possível excluir as mensagens."); }
  }
  async function naoLer(item) {
    if (await marcar([item.id], false)) navigate("/conta/correio");
  }
  function alternar(id) {
    setMarcadas(current => {
      const next = new Set(current);
      if (next.has(id)) next.delete(id); else next.add(id);
      return next;
    });
  }
  const itens = mail?.itens || [];
  const selecionadas = itens.filter(item => marcadas.has(item.id));
  const ids = selecionadas.map(item => item.id);
  const contagem = key => !mail ? 0 : key === "" || key === "NAO_LIDAS" ? mail.naoLidas : mail.naoLidasPorTipo?.[key] || 0;

  return html`<main className="lc-page lc-mail-page" data-aberta=${Boolean(openId)}>
    <header className="lc-account-head"><div><h1>Correio</h1>
        <p role="status">${mail ? mail.naoLidas ? `${mail.naoLidas} ${mail.naoLidas === 1 ? "mensagem não lida" : "mensagens não lidas"}` : "Tudo lido" : ""}</p></div>
      ${mail?.naoLidas && mail.ultimoId ? html`<button type="button" className="lc-btn lc-btn-ghost" onClick=${readEverything}>Marcar todas como lidas</button>` : null}</header>
    ${error ? html`<p role="alert" className="lc-form-notice error">${error}</p>` : null}
    <div className="lc-mail">
      <nav className="lc-mail-filters" aria-label="Filtrar mensagens">
        ${PASTAS.map(([key, label, icon]) => {
          const n = contagem(key);
          return html`<button key=${key} type="button" aria-pressed=${pasta === key} onClick=${() => { if (openId) navigate("/conta/correio"); setPasta(key); }}>
            <${Icon} name=${icon} /><span>${label}</span>${n ? html`<b aria-hidden="true">${n > 99 ? "99+" : n}</b><span className="lc-sr-only">, ${n} não lidas</span>` : null}</button>`;
        })}
      </nav>
      <section className="lc-mail-inbox" aria-label="Mensagens">
        <div className="lc-mail-toolbar" role="toolbar" aria-label="Ações nas mensagens selecionadas">
          <${SelecionarTodas} total=${itens.length} marcadas=${selecionadas.length}
            alternar=${() => setMarcadas(selecionadas.length === itens.length ? new Set() : new Set(itens.map(item => item.id)))} />
          ${ids.length ? html`<span className="lc-mail-toolbar-acoes">
            <button type="button" className="lc-mail-acao" aria-label="Marcar como lida" title="Marcar como lida"
              onClick=${() => marcar(ids, true)}><${Icon} name="check" /><span>Lida</span></button>
            <button type="button" className="lc-mail-acao" aria-label="Marcar como não lida" title="Marcar como não lida"
              onClick=${() => marcar(ids, false)}><${Icon} name="envelope" /><span>Não lida</span></button>
            <button type="button" className="lc-mail-acao perigo" aria-label="Excluir de vez" title="Excluir de vez"
              onClick=${() => excluir(ids)}><${Icon} name="trash" /><span>Excluir</span></button>
          </span>` : null}
        </div>
        ${!mail ? error ? null : html`<p role="status">Carregando mensagens…</p>`
          : itens.length ? html`<ul className="lc-mail-list">${itens.map(item => html`<${MailRow} key=${item.id} item=${item}
              current=${item.id === openId} marcada=${marcadas.has(item.id)} onOpen=${opened => navigate(mailUrl(opened.id))}
              antes=${html`<label className="lc-mail-select"><input type="checkbox" checked=${marcadas.has(item.id)}
                onChange=${() => alternar(item.id)} aria-label=${`Selecionar: ${item.titulo}`} /></label>`} />`)}</ul>
            ${mail.temMais ? html`<button type="button" className="lc-btn lc-btn-soft" disabled=${busy} onClick=${more}>Mostrar mais</button>` : null}`
          : html`<p>${pasta === "NAO_LIDAS" ? "Nenhuma mensagem não lida." : pasta ? "Nenhuma mensagem deste tipo." : "Seu correio está vazio. Avisos de pedidos, XP e novidades da loja aparecem aqui."}</p>`}
      </section>
      <section className="lc-mail-reader" aria-label="Mensagem aberta">
        ${openId ? html`<${AppLink} href="/conta/correio" className="lc-mail-back">‹ Voltar ao correio<//>` : null}
        ${message && message.id === openId ? html`<${Message} key=${message.id} item=${message} heading=${heading} naoLer=${naoLer} excluir=${excluir} />`
          : html`<p className="lc-mail-empty"><${Icon} name="mail" />${openId && !error ? "Abrindo mensagem…" : "Escolha uma mensagem para ver os detalhes."}</p>`}
      </section>
    </div>
  </main>`;
}
