import { useEffect, useState } from "./vendor/react-bundle.js";
import { PhotoList } from "./fotos.js";
import { AppLink, deleteJson, getJson, html, putJson, requireLogin, starsOf } from "./common.js";
import { Moldura } from "./molduras.js";

const PAGE = 5;
const stars = starsOf;
const reviewPhoto = id => `/api/store/review-photos/${id}`;

function Helpful({ review, auth }) {
  const [vote, setVote] = useState({ uteis: review.uteis, votada: review.votada });
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  useEffect(() => { setVote({ uteis: review.uteis, votada: review.votada }); }, [review]);
  const people = `${vote.uteis} ${vote.uteis === 1 ? "pessoa achou" : "pessoas acharam"} útil`;
  if (review.propria) return html`<small>Sua avaliação${vote.uteis ? ` · ${people}` : ""}</small>`;
  async function toggle() {
    if (!auth.authenticated) { requireLogin(); return; }
    setBusy(true); setError("");
    try { setVote(await (vote.votada ? deleteJson : putJson)(`/api/account/review-votes/${review.id}`, {})); }
    catch (failure) {
      if (failure.code === "AUTH_REQUIRED") requireLogin();
      else setError(failure.message);
    } finally { setBusy(false); }
  }
  return html`<div className="lc-review-helpful"><button type="button" aria-pressed=${vote.votada} disabled=${busy} onClick=${toggle}>
      Foi útil${vote.uteis ? html` <span aria-hidden="true">(${vote.uteis})</span><span className="lc-sr-only">, ${people}</span>` : null}</button>
    ${error ? html`<small role="alert">${error}</small>` : null}</div>`;
}

/** Nota e barras à esquerda; fotos, ordem, filtro e opiniões à direita. */
export function Opinions({ product, auth, children }) {
  const [score, setScore] = useState("");
  const [order, setOrder] = useState("uteis");
  const [limit, setLimit] = useState(PAGE);
  const [page, setPage] = useState(null);
  const [error, setError] = useState(false);
  const total = product.totalAvaliacoes;
  useEffect(() => {
    if (!total) return;
    let active = true;
    setError(false);
    getJson(`/api/store/products/${product.id}/reviews?${new URLSearchParams({ ordem: order, limite: limit, ...(score ? { nota: score } : {}) })}`)
      .then(data => { if (active) setPage(data); }).catch(() => { if (active) setError(true); });
    return () => { active = false; };
  }, [product, total, order, score, limit, auth.id]);
  const photos = (product.avaliacoes || []).flatMap(review => (review.fotos || []).map(id => ({ id, nota: review.nota, autor: review.autor })));
  return html`<section id="avaliacoes-do-produto" className="lc-pdp-block lc-pdp-opinions" aria-labelledby="opinioes-titulo">
    <h2 id="opinioes-titulo">Opiniões do produto</h2>
    <div className="lc-pdp-score">
      ${total ? html`<div className="lc-pdp-average"><strong>${Number(product.mediaAvaliacoes || 0).toLocaleString("pt-BR", { minimumFractionDigits: 1, maximumFractionDigits: 1 })}</strong>
          <div><span className="lc-pdp-stars" aria-hidden="true">${stars(product.mediaAvaliacoes || 0)}</span><small>${total} ${total === 1 ? "avaliação" : "avaliações"}</small></div></div>
        <ul aria-label="Avaliações por nota">${product.notasPorEstrela.map((count, i) => html`<li key=${i}>
          <meter min="0" max=${total} value=${count} aria-hidden="true"></meter><span>${5 - i} ★</span>
          <span className="lc-sr-only">${count} ${count === 1 ? "avaliação" : "avaliações"}</span></li>`)}</ul>`
        : html`<div className="lc-pdp-average"><div><span className="lc-pdp-stars" aria-hidden="true">${stars(0)}</span></div></div><p className="lc-pdp-muted">Este produto ainda não tem avaliações.</p>`}
      <p className="lc-pdp-muted">Só quem comprou na loja pode avaliar.</p>
    </div>
    <div className="lc-pdp-reviews">
      ${photos.length ? html`<h3>Opiniões com fotos</h3><ul className="lc-pdp-review-photos">${photos.slice(0, 10).map((photo, i) => html`<li key=${photo.id}>
        <a href=${reviewPhoto(photo.id)} target="_blank" rel="noopener" aria-label=${`Foto ${i + 1}, de ${photo.autor}, nota ${photo.nota}`}><img src=${reviewPhoto(photo.id)} alt="" loading="lazy" /><span aria-hidden="true">${photo.nota} ★</span></a></li>`)}</ul>` : null}
      ${total ? html`
        <div className="lc-pdp-filter"><label><span className="lc-sr-only">Ordenar opiniões</span><select value=${order} onChange=${event => { setOrder(event.target.value); setLimit(PAGE); }}>
            <option value="uteis">Mais úteis</option><option value="recentes">Mais recentes</option><option value="maior-nota">Maior nota</option><option value="menor-nota">Menor nota</option></select></label>
          <label><span className="lc-sr-only">Filtrar por nota</span><select value=${score} onChange=${event => { setScore(event.target.value); setLimit(PAGE); }}>
            <option value="">Todas as notas</option>${[5, 4, 3, 2, 1].map(n => html`<option key=${n} value=${n}>${n} ${n === 1 ? "estrela" : "estrelas"}</option>`)}</select></label></div>
        <h3>Opiniões</h3>
        ${error ? html`<p role="alert" className="lc-pdp-muted">Não foi possível carregar as opiniões.</p>` : !page ? html`<p role="status" className="lc-pdp-muted">Carregando opiniões…</p>` : null}
        ${page?.itens.map(review => html`<article key=${review.id}>
          <header><span className="lc-pdp-stars" role="img" aria-label=${`Nota ${review.nota} de 5`}>${stars(review.nota)}</span>
            ${review.perfil ? html`<div className="lc-review-autor"><${Moldura} chave=${review.moldura} letra=${review.autor} tamanho=${40} nivel=${review.nivel} />
              <span><strong>${review.autor}</strong><br /><small>${review.criadoEm}</small></span>
              <${AppLink} href=${`/jogador/${review.perfil}`} aria-label=${`Ver perfil de ${review.autor}`}>Ver perfil ›<//></div>`
            : html`<small>${review.autor} · ${review.criadoEm}</small>`}</header>
          <${PhotoList} ids=${review.fotos} url=${reviewPhoto} label=${`Foto de ${review.autor}`} />
          <p>${review.comentario || "Avaliou sem comentário."}</p>
          <${Helpful} review=${review} auth=${auth} /></article>`)}
        ${page && !page.total ? html`<p className="lc-pdp-muted">Nenhuma opinião com essa nota.</p>` : null}
        ${page && page.total > page.itens.length && page.itens.length < 200 ? html`<button type="button" className="lc-pdp-link" onClick=${() => setLimit(limit + 10)}>Mostrar mais opiniões</button>` : null}` : null}
      ${children}
    </div>
  </section>`;
}
