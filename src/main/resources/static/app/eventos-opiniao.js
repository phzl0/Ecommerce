/** Curtidas e avaliações dos eventos (22/12/2026), no cartão de cada evento da página /eventos. A curtida e a
 *  média são públicas; o comentário só a equipe lê (Admin → Eventos → Opiniões). Estilos em eventos-pagina.css. */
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
      "Obrigado! Sua opinião ajuda a loja a montar os próximos eventos.")) setAberto(false);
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
    </div>
    ${aberto ? html`<form className="lc-opiniao-form" onSubmit=${avaliar}>
      <fieldset>
        <legend>O que você achou de ${evento.titulo}?</legend>
        <div className="lc-opiniao-estrelas" role="radiogroup" aria-label="Nota de 1 a 5">
          ${[1, 2, 3, 4, 5].map(n => html`<button key=${n} type="button" role="radio" aria-checked=${nota === n}
            aria-label=${`${n} ${n === 1 ? "estrela" : "estrelas"}`} data-cheia=${n <= nota ? "sim" : null} onClick=${() => setNota(n)}>
            <${Icon} name="star" /></button>`)}
        </div>
      </fieldset>
      <label>Comentário (opcional, só a loja lê)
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
