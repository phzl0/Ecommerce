/** Curtidas e avaliações dos eventos (22/12/2026), no cartão de cada evento da página /eventos. Curtidas, média e
 *  comentários são públicos; os comentários vêm dos mais relevantes (mais curtidos) e cada cliente curte os dos
 *  outros, sem responder: cada um só escreve o seu. Estilos em eventos-pagina.css. */
import { useEffect, useState } from "./vendor/react-bundle.js";
import { getJson, html, postJson } from "./common.js";
import { Icon } from "./experience.js";

const media = valor => valor.toFixed(1).replace(".", ",");

/** Resumos de todos os eventos listados numa busca só, por id do evento. */
export function useOpinioes(auth) {
  const [porEvento, setPorEvento] = useState({});
  const carregar = () => getJson("/api/events/opinions")
    .then(lista => setPorEvento(Object.fromEntries(lista.map(item => [item.eventoId, item])))).catch(() => {});
  useEffect(() => { carregar(); }, [auth?.authenticated]);
  return { porEvento, carregar };
}

export function OpiniaoEvento({ evento, resumo, auth, aoMudar }) {
  const [aberto, setAberto] = useState(false);
  const [verComentarios, setVerComentarios] = useState(false);
  const [versao, setVersao] = useState(0);
  const [nota, setNota] = useState(resumo?.minhaNota || 0);
  const [comentario, setComentario] = useState(resumo?.meuComentario || "");
  const [ocupado, setOcupado] = useState(false);
  const [aviso, setAviso] = useState("");
  const [erro, setErro] = useState("");
  const curti = Boolean(resumo?.curti);
  const curtidas = resumo?.curtidas || 0;
  const comecou = evento.estado !== "Agendado";
  const equipe = auth.authenticated && auth.role && auth.role !== "CLIENTE";
  const enviar = async (url, corpo, mensagem) => {
    setOcupado(true); setErro(""); setAviso("");
    try {
      await postJson(url, corpo);
      await aoMudar();
      if (mensagem) setAviso(mensagem);
      return true;
    } catch (falha) {
      setErro(falha.message);
      return false;
    } finally {
      setOcupado(false);
    }
  };
  const curtir = () => enviar(`/api/account/events/${evento.id}/like`, { curtir: !curti });
  const avaliar = async event => {
    event.preventDefault();
    if (await enviar(`/api/account/events/${evento.id}/review`, { nota, comentario },
      "Obrigado! Sua opinião ajuda a loja a montar os próximos eventos.")) { setAberto(false); setVersao(v => v + 1); }
  };

  return html`<div className="lc-opiniao">
    <div className="lc-opiniao-linha">
      ${auth.authenticated && !equipe ? html`<button type="button" className="lc-opiniao-curtir" aria-pressed=${curti} disabled=${ocupado}
          aria-label=${`${curti ? "Descurtir" : "Curtir"} ${evento.titulo} (${curtidas} ${curtidas === 1 ? "curtida" : "curtidas"})`} onClick=${curtir}>
          <${Icon} name="thumb" /><span>${curtidas}</span></button>`
        : html`<span className="lc-opiniao-curtir" aria-label=${`${curtidas} ${curtidas === 1 ? "curtida" : "curtidas"}`}><${Icon} name="thumb" /><span>${curtidas}</span></span>`}
      <span className="lc-opiniao-media" aria-label=${resumo?.avaliacoes ? `Nota ${media(resumo.media)} de 5, ${resumo.avaliacoes} ${resumo.avaliacoes === 1 ? "avaliação" : "avaliações"}` : "Sem avaliações"}>
        <${Icon} name="star" />${resumo?.avaliacoes ? html`<strong>${media(resumo.media)}</strong><small>(${resumo.avaliacoes})</small>` : html`<small>Sem avaliações</small>`}</span>
      ${auth.authenticated && !equipe && comecou ? html`<button type="button" className="lc-opiniao-abrir" aria-expanded=${aberto}
          onClick=${() => { if (!aberto) { setNota(resumo?.minhaNota || 0); setComentario(resumo?.meuComentario || ""); } setAberto(!aberto); }}>${resumo?.minhaNota ? `Sua nota: ${resumo.minhaNota}` : "Avaliar evento"}</button>` : null}
      ${!auth.authenticated ? html`<a className="lc-opiniao-abrir" href="/login?returnUrl=%2Feventos">Entre para curtir e avaliar</a>` : null}
      <button type="button" className="lc-opiniao-ver" aria-expanded=${verComentarios} onClick=${() => setVerComentarios(!verComentarios)}>
        <${Icon} name="chat" />Comentários (${resumo?.comentarios || 0})</button>
    </div>
    ${verComentarios ? html`<${ListaComentarios} evento=${evento} auth=${auth} equipe=${equipe} versao=${versao} />` : null}
    ${aberto ? html`<form className="lc-opiniao-form" onSubmit=${avaliar}>
      <fieldset>
        <legend>O que você achou de ${evento.titulo}?</legend>
        <div className="lc-opiniao-estrelas" role="radiogroup" aria-label="Nota de 1 a 5">
          ${[1, 2, 3, 4, 5].map(n => html`<button key=${n} type="button" role="radio" aria-checked=${nota === n}
            aria-label=${`${n} ${n === 1 ? "estrela" : "estrelas"}`} data-cheia=${n <= nota ? "sim" : null} onClick=${() => setNota(n)}>
            <${Icon} name="star" /></button>`)}
        </div>
      </fieldset>
      <label>Comentário (opcional, aparece para todos)
        <textarea maxLength="500" rows="3" value=${comentario} onInput=${event => setComentario(event.currentTarget.value)}
          placeholder="Conte o que gostou ou o que mudaria"></textarea></label>
      <div className="lc-opiniao-acoes">
        <button type="submit" className="lc-btn lc-btn-primary" disabled=${!nota || ocupado}>${ocupado ? "Enviando…" : "Enviar avaliação"}</button>
        <button type="button" className="lc-btn lc-btn-ghost" onClick=${() => setAberto(false)}>Cancelar</button>
      </div>
    </form>` : null}
    ${aviso ? html`<p className="lc-opiniao-aviso" role="status">${aviso}</p>` : null}
    ${erro ? html`<p className="lc-form-notice error" role="alert">${erro}</p>` : null}
  </div>`;
}

const quando = valor => {
  const d = new Date(valor);
  return `${String(d.getDate()).padStart(2, "0")}/${String(d.getMonth() + 1).padStart(2, "0")}`;
};

/** Comentários públicos de um evento: mais relevantes (mais curtidos) ou mais recentes. Sem respostas. */
function ListaComentarios({ evento, auth, equipe, versao }) {
  const [ordem, setOrdem] = useState("relevantes");
  const [lista, setLista] = useState(null);
  const [erro, setErro] = useState("");
  const carregar = () => getJson(`/api/events/${evento.id}/comments?ordem=${ordem}`).then(setLista)
    .catch(() => setErro("Não foi possível carregar os comentários."));
  useEffect(() => { carregar(); }, [evento.id, ordem, versao, auth.authenticated]);
  const curtir = async comentario => {
    setErro("");
    try {
      await postJson(`/api/account/events/comments/${comentario.id}/like`, { curtir: !comentario.curti });
      await carregar();
    } catch (falha) {
      setErro(falha.message);
    }
  };
  return html`<section className="lc-comentarios" aria-label=${`Comentários sobre ${evento.titulo}`}>
    <div className="lc-comentarios-ordem" role="group" aria-label="Ordenar comentários">
      ${[["relevantes", "Mais relevantes"], ["recentes", "Mais recentes"]].map(([valor, rotulo]) => html`<button key=${valor}
        type="button" aria-pressed=${ordem === valor} onClick=${() => setOrdem(valor)}>${rotulo}</button>`)}
    </div>
    ${lista === null ? html`<p className="lc-comentarios-vazio">Carregando…</p>`
      : !lista.length ? html`<p className="lc-comentarios-vazio">Ainda não há comentários. Avalie o evento e seja o primeiro.</p>`
      : html`<ul>${lista.map(c => html`<li key=${c.id} data-meu=${c.meu ? "sim" : null}>
          <span className="lc-comentarios-avatar" aria-hidden="true">${c.autor.slice(0, 1).toUpperCase()}</span>
          <div>
            <header><strong>${c.autor}${c.meu ? " (você)" : ""}</strong>
              ${c.nota ? html`<span className="lc-comentarios-nota" aria-label=${`Nota ${c.nota} de 5`}>${"★".repeat(c.nota)}${"☆".repeat(5 - c.nota)}</span>` : null}
              <small>${quando(c.quando)}</small></header>
            <p>${c.texto}</p>
            ${auth.authenticated && !equipe && !c.meu ? html`<button type="button" className="lc-comentarios-curtir" aria-pressed=${c.curti}
                aria-label=${`${c.curti ? "Descurtir" : "Curtir"} o comentário de ${c.autor} (${c.curtidas})`} onClick=${() => curtir(c)}>
                <${Icon} name="thumb" /><span>${c.curtidas}</span></button>`
              : html`<span className="lc-comentarios-curtir" aria-label=${`${c.curtidas} ${c.curtidas === 1 ? "curtida" : "curtidas"}`}>
                <${Icon} name="thumb" /><span>${c.curtidas}</span></span>`}
          </div></li>`)}</ul>`}
    ${erro ? html`<p className="lc-form-notice error" role="alert">${erro}</p>` : null}
  </section>`;
}
