/** Eventos da loja (página /eventos) e coleção de selos do perfil. Carregado sob demanda (main.js) e por perfil.js. */
import { useEffect, useState } from "./vendor/react-bundle.js";
import { AppLink, currency, formatador, getJson, html, postJson } from "./common.js";
import { Icon } from "./experience.js";
import { XpBar, tempoAte } from "./jogo.js";

// dd/mm à mão: o formatador de datas custava ~40 ms para nascer num celular fraco.
const dia = valor => { const d = new Date(valor); return `${String(d.getDate()).padStart(2, "0")}/${String(d.getMonth() + 1).padStart(2, "0")}`; };
const diaHora = valor => formatador("data", { dateStyle: "short", timeStyle: "short" }).format(new Date(valor));

/** Cor do selo pelo multiplicador do evento (fixa, nunca sorteada). */
export const destaqueDoEvento = evento =>
  evento.multiplicador >= 4 ? "lendario" : evento.multiplicador === 3 ? "epico" : evento.multiplicador === 2 ? "raro" : "comum";

/** Situação do selo para quem entrou. */
export function estadoDoSelo(evento) {
  if (evento.resgatado) return evento.xp >= evento.metaXp ? "conquistado" : "ajustado";
  if (evento.podeResgatar) return "pronto";
  if (evento.estado === "Agendado") return "agendado";
  if (evento.estado === "Em andamento") return "andamento";
  return "perdido";
}

const ORDEM = { pronto: 0, andamento: 1, conquistado: 2, agendado: 3, ajustado: 4, perdido: 5 };
const iniciais = nome => nome.split(/\s+/).filter(p => p && !/^(selo|de|da|do|das|dos|e)$/i.test(p)).slice(0, 2).map(p => p[0]).join("").toUpperCase() || "★";

/** Emblema hexagonal do selo; apagado enquanto não é conquistado. */
export function SeloEvento({ evento, estado, grande = false }) {
  return html`<span className=${`lc-selo-evento${grande ? " grande" : ""}`} data-destaque=${destaqueDoEvento(evento)}
    data-estado=${estado} aria-hidden="true">
    <span>${estado === "agendado" ? html`<${Icon} name="clock" />` : iniciais(evento.selo)}</span>
  </span>`;
}

function useEventos(auth) {
  const [eventos, setEventos] = useState(null);
  const [erro, setErro] = useState("");
  const carregar = () => getJson("/api/events").then(setEventos).catch(() => setErro("Não foi possível carregar os eventos."));
  useEffect(() => { carregar(); }, [auth?.authenticated]);
  return { eventos, erro, setErro, carregar };
}

async function resgatar(evento, { carregar, setErro, setOcupado, avisar }) {
  setOcupado(evento.id);
  setErro("");
  try {
    await postJson(`/api/account/events/${evento.id}/claim`, {});
    await carregar();
    avisar?.("Selo conquistado", evento.selo);
  } catch (falha) {
    setErro(falha.message);
  } finally {
    setOcupado(null);
  }
}

/** Página própria dos eventos: banner padrão e a lista (o passe só mostra a faixa do topo quando há evento). */
export function EventsPage({ auth, notifyGain }) {
  return html`<main className="lc-events-main">
    <header className="lc-rewards-banner lc-events-banner">
      <div className="lc-page lc-rewards-banner-content">
        <span className="lc-eyebrow">LEVEL REWARDS</span>
        <h1>Eventos da loja</h1>
        <p>Durante o evento suas compras rendem XP extra. Bata a meta e o selo entra na sua coleção.</p>
        <${AppLink} href="/passe" className="lc-btn lc-btn-primary">Ver passe mensal<//>
      </div>
    </header>
    <${PassEvents} auth=${auth} notify=${(titulo, texto) => notifyGain(titulo, texto, "prize")} />
  </main>`;
}

/** Cartões com contagem regressiva, progresso e o selo. */
function PassEvents({ auth, notify }) {
  const { eventos, erro, setErro, carregar } = useEventos(auth);
  const [ocupado, setOcupado] = useState(null);
  const visiveis = eventos && [...eventos].sort((a, b) =>
    (a.estado === "Encerrado") - (b.estado === "Encerrado") || new Date(a.fim) - new Date(b.fim));
  return html`<section id="eventos" className="lc-page lc-events-page" aria-label="Eventos da loja">
    ${erro ? html`<p className="lc-form-notice error" role="alert">${erro}</p>` : null}
    ${visiveis === null ? html`<p role="status">Carregando eventos…</p>`
      : visiveis.length === 0 ? html`<div className="lc-event-card"><h3>Nenhum evento publicado</h3>
        <p>As próximas campanhas da loja aparecem aqui e na faixa do topo.</p><${AppLink} href="/passe">Explorar a trilha →<//></div>`
      : html`<div className="lc-events-grid">${visiveis.map(evento => html`<${CartaoEvento} key=${evento.id}
          evento=${evento} auth=${auth} ocupado=${ocupado}
          onResgatar=${() => resgatar(evento, { carregar, setErro, setOcupado, avisar: notify })} />`)}</div>`}
  </section>`;
}

function CartaoEvento({ evento, auth, ocupado, onResgatar }) {
  const estado = auth.authenticated ? estadoDoSelo(evento) : evento.estado === "Agendado" ? "agendado" : "andamento";
  const aoVivo = evento.estado === "Em andamento";
  const tempo = evento.estado === "Encerrado" ? null : tempoAte(aoVivo ? evento.fim : evento.inicio);
  return html`<article className="lc-event-card" data-destaque=${destaqueDoEvento(evento)} data-situacao=${evento.estado === "Encerrado" ? "encerrado" : aoVivo ? "ao-vivo" : "agendado"}>
    <div className="lc-event-top">
      <span className="lc-event-state">${aoVivo ? "Ao vivo" : evento.estado}</span>
      <strong className="lc-event-mult">${evento.multiplicador}× XP</strong>
    </div>
    <h3>${evento.titulo}</h3>
    <p>${evento.descricao}</p>
    ${tempo ? html`<p className=${`lc-event-tempo${tempo.urgente ? " urgente" : ""}`}><${Icon} name="clock" />
      ${aoVivo ? "Termina em" : "Começa em"} <strong>${tempo.texto}</strong></p>` : null}
    <div className="lc-event-reward">
      <${SeloEvento} evento=${evento} estado=${estado} />
      <span><small>Selo do evento</small><strong>${evento.selo}</strong></span>
    </div>
    ${auth.authenticated ? html`
      <div className="lc-event-progress">
        <span>${Math.min(evento.xp, evento.metaXp)} de ${evento.metaXp} XP para o selo</span>
        <${XpBar} atual=${Math.min(evento.xp, evento.metaXp)} total=${evento.metaXp} rotulo="Progresso para o selo do evento" />
      </div>
      ${estado === "agendado" ? html`<p className="lc-event-fim">O selo abre quando o evento começar.</p>`
        : evento.resgatado
        ? html`<strong className="lc-event-fim">${estado === "conquistado" ? "Selo na sua coleção" : "Selo indisponível após ajuste de XP"}</strong>`
        : html`<button className="lc-btn lc-btn-primary" type="button"
            disabled=${!evento.podeResgatar || ocupado !== null} onClick=${onResgatar}>
            ${ocupado === evento.id ? "Resgatando…" : "Resgatar selo"}
          </button>`}`
      : html`<a href="/login?returnUrl=%2Feventos">Entre para acompanhar seu XP →</a>`}
    <dl>
      <div><dt>Período</dt><dd>${diaHora(evento.inicio)} – ${diaHora(evento.fim)}</dd></div>
      <div><dt>Compra mínima</dt><dd>${currency(evento.minimoCompra)} em produtos</dd></div>
      <div><dt>Limite por cliente</dt><dd>${evento.limiteXp} XP</dd></div>
    </dl>
    <small>XP do evento separado do passe. Resgates até sete dias após o fim.</small>
  </article>`;
}

const TEXTO = {
  pronto: () => "Pronto para resgatar",
  andamento: e => `${Math.min(e.xp, e.metaXp)}/${e.metaXp} XP · até ${dia(e.fim)}`,
  conquistado: e => `Conquistado em ${dia(e.resgatadoEm)}`,
  agendado: e => `Começa em ${dia(e.inicio)}`,
  ajustado: () => "Removido após ajuste de XP",
  perdido: () => "Evento encerrado",
};

/** Coleção de selos na aba Progresso do perfil. */
export function ColecaoSelos() {
  const { eventos, erro, setErro, carregar } = useEventos({ authenticated: true });
  const [ocupado, setOcupado] = useState(null);
  const [aviso, setAviso] = useState("");
  if (eventos === null && !erro) return html`<section className="lc-jogo-painel lc-selos lc-selos-reserva" aria-hidden="true"></section>`;
  const lista = (eventos || []).map(evento => ({ evento, estado: estadoDoSelo(evento) }))
    .sort((a, b) => ORDEM[a.estado] - ORDEM[b.estado]);
  const conquistados = lista.filter(item => item.estado === "conquistado").length;
  const total = lista.filter(item => item.estado !== "agendado").length;
  // Espaços vazios só para a grade não parecer abandonada: completa até 4, sempre em número par (2 colunas no celular).
  const vazios = lista.length >= 4 ? lista.length % 2 : 4 - lista.length;
  return html`<section className="lc-jogo-painel lc-selos" aria-labelledby="selos-titulo">
    <header>
      <div><span className="lc-bau-rotulo">Coleção</span><h2 id="selos-titulo">Selos de eventos</h2></div>
      <p><strong>${conquistados}</strong> de ${total} ${total === 1 ? "selo" : "selos"}</p>
    </header>
    ${total ? html`<${XpBar} atual=${conquistados} total=${total} rotulo="Selos conquistados" />` : null}
    ${erro ? html`<p className="lc-form-notice error" role="alert">${erro}</p>` : null}
    ${aviso ? html`<p className="lc-form-notice" role="status">${aviso}</p>` : null}
    <ul className="lc-selos-grade">
      ${lista.map(({ evento, estado }) => html`<li key=${evento.id} data-estado=${estado}>
        <${SeloEvento} evento=${evento} estado=${estado} grande />
        <strong>${evento.selo}</strong>
        <small>${TEXTO[estado](evento)}</small>
        ${estado === "pronto" ? html`<button type="button" className="lc-btn lc-btn-primary" disabled=${ocupado !== null}
            onClick=${() => resgatar(evento, { carregar, setErro, setOcupado, avisar: (titulo, selo) => setAviso(`${titulo}: ${selo}`) })}>
            ${ocupado === evento.id ? "Resgatando…" : "Resgatar"}</button>`
          : estado === "andamento" ? html`<${AppLink} href="/eventos">Ver evento →<//>` : null}
      </li>`)}
      ${Array.from({ length: vazios }, (_, i) => html`<li key=${`vazio-${i}`} data-estado="vazio" aria-hidden="true">
        <span className="lc-selo-evento grande" data-estado="vazio"><span>?</span></span><small>Próximo evento</small>
      </li>`)}
    </ul>
    ${lista.length === 0 ? html`<p className="lc-selos-dica">Participe dos eventos da loja para ganhar selos. Quando houver um, ele aparece na faixa do topo.</p>` : null}
  </section>`;
}
