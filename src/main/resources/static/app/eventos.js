/** Peças dos eventos: selo, situação, resgate e coleção de selos (perfil e página /eventos, em eventos-pagina.js). */
import { useEffect, useState } from "./vendor/react-bundle.js";
import { AppLink, getJson, html, postJson, pontos } from "./common.js";
import { Icon } from "./experience.js";
import { XpBar } from "./jogo.js";

// dd/mm à mão: o formatador de datas custava ~40 ms para nascer num celular fraco.
export const dia = valor => { const d = new Date(valor); return `${String(d.getDate()).padStart(2, "0")}/${String(d.getMonth() + 1).padStart(2, "0")}`; };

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

export function useEventos(auth) {
  const [eventos, setEventos] = useState(null);
  const [erro, setErro] = useState("");
  const carregar = () => getJson("/api/events").then(setEventos).catch(() => setErro("Não foi possível carregar os eventos."));
  useEffect(() => { carregar(); }, [auth?.authenticated]);
  return { eventos, erro, setErro, carregar };
}

export async function resgatar(evento, { carregar, setErro, setOcupado, avisar }) {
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

const TEXTO = {
  pronto: () => "Pronto para resgatar",
  andamento: e => `${pontos(Math.min(e.xp, e.metaXp))}/${pontos(e.metaXp)} XP · até ${dia(e.fim)}`,
  conquistado: e => `Conquistado em ${dia(e.resgatadoEm)}`,
  agendado: e => `Começa em ${dia(e.inicio)}`,
  ajustado: () => "Removido após ajuste de XP",
  perdido: () => "Evento encerrado",
};

/** Coleção de selos na aba Progresso do perfil (busca os eventos sozinha). */
export function ColecaoSelos() {
  return html`<${GradeSelos} ...${useEventos({ authenticated: true })} />`;
}

/** Grade dos selos com os eventos já carregados (a página /eventos reaproveita a busca dela). */
export function GradeSelos({ eventos, erro, setErro, carregar }) {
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
