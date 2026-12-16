import { useEffect, useRef, useState } from "./vendor/react-bundle.js";
import { Icon } from "./experience.js";
import { PhotoList } from "./fotos.js";
import { AppLink, BRAND, currency, getJson, html, navigate } from "./common.js";

const NO_PHOTO = "/images/sem-foto.png";
const fallback = event => { if (!event.currentTarget.src.endsWith(NO_PHOTO)) event.currentTarget.src = NO_PHOTO; };
const stars = value => "★".repeat(Math.round(value)) + "☆".repeat(5 - Math.round(value));
const reviewPhoto = id => `/api/store/review-photos/${id}`;

/** Miniaturas na vertical e foto grande; passar o mouse ou clicar troca a foto. */
export function Gallery({ product }) {
  const [index, setIndex] = useState(0);
  const zoom = useRef(null);
  const photos = product.imagens?.length ? product.imagens : [product.imagemUrl || NO_PHOTO];
  const photo = photos[index] || photos[0];
  return html`<div className="lc-pdp-gallery">
    ${photos.length > 1 ? html`<div className="lc-pdp-thumbs">${photos.map((item, i) => html`<button key=${item} type="button"
      aria-label=${`Ver foto ${i + 1}`} aria-pressed=${index === i} onMouseEnter=${() => setIndex(i)} onClick=${() => setIndex(i)}><img src=${item} alt="" /></button>`)}</div>` : null}
    <button type="button" className="lc-pdp-photo" aria-label="Ampliar foto" onClick=${() => zoom.current.showModal()}>
      <img src=${photo} alt=${product.nome} onError=${fallback} />
    </button>
    <dialog className="lc-zoom" ref=${zoom} aria-label=${`Foto ampliada de ${product.nome}`}
      onClick=${event => { if (event.target === zoom.current) zoom.current.close(); }}>
      <button type="button" className="lc-btn lc-btn-ghost" autoFocus onClick=${() => zoom.current.close()}>Fechar ×</button>
      <img src=${photo} alt=${product.nome} />
    </dialog>
  </div>`;
}

/** Reais grandes e centavos pequenos; o leitor de tela recebe o valor inteiro. */
function Money({ value }) {
  const [whole, cents] = currency(value).split(",");
  return html`${whole}<span className="lc-sr-only">,</span><sup>${cents}</sup>`;
}

export function Offer({ product }) {
  const pix = product.precoPix;
  const off = pix ? Math.floor((1 - pix / product.preco) * 100 + 1e-6) : 0;
  return html`<div className="lc-pdp-offer">
    <p className="lc-detail-price"><${Money} value=${pix || product.preco} />
      ${pix ? html` <span className="lc-pdp-off">${off > 0 ? `${off}% OFF no Pix` : "no Pix"}</span>` : null}</p>
    ${pix ? html`<p>ou <strong>${currency(product.preco)}</strong> no cartão, em até 12x com juros</p>` : html`<p>No Pix ou em até 12x no cartão, com juros</p>`}
    ${product.promocaoFim ? html`<p className="lc-pdp-muted">Desconto no Pix válido até ${new Date(product.promocaoFim).toLocaleString("pt-BR", { day: "2-digit", month: "2-digit", hour: "2-digit", minute: "2-digit" })}.</p>` : null}
    <a href="#meios-de-pagamento">Ver os meios de pagamento</a>
  </div>`;
}

/** Com fotos diferentes, cada opção é uma miniatura; sem elas, um botão com o nome. */
export function Variants({ product, onChoose }) {
  if (!product.opcao && !(product.variacoes?.length > 1)) return null;
  const photos = new Set(product.variacoes.map(item => item.imagemUrl).filter(Boolean));
  const visual = photos.size === product.variacoes.length;
  return html`<div className="lc-pdp-variants">
    <p>Opção: <strong>${product.opcao || "Padrão"}</strong></p>
    ${product.variacoes.length > 1 ? html`<ul aria-label="Escolha uma opção">${product.variacoes.map(item => html`<li key=${item.id}>
      <button type="button" className=${visual ? "photo" : ""} aria-pressed=${item.id === product.id} data-soldout=${item.estoque <= 0}
        aria-label=${`${item.opcao}, ${currency(item.preco)}${item.estoque <= 0 ? ", sem estoque" : ""}`} title=${`${item.opcao} · ${currency(item.preco)}${item.estoque <= 0 ? " · Sem estoque" : ""}`}
        onClick=${() => { if (item.id !== product.id) { onChoose(); navigate(`/produto/${item.id}`); } }}>
        ${visual ? html`<img src=${item.imagemUrl} alt="" />` : item.opcao}</button></li>`)}</ul>` : null}
  </div>`;
}

export function Highlights({ product }) {
  const items = product.fichaTecnica?.slice(0, product.descricaoCurta ? 4 : 5) || [];
  if (!items.length && !product.descricaoCurta) return null;
  return html`<div className="lc-pdp-highlights"><h2>O que você precisa saber sobre este produto</h2>
    <ul>${product.descricaoCurta ? html`<li>${product.descricaoCurta}</li>` : null}
      ${items.map((item, i) => html`<li key=${i}>${item.nome}: ${item.valor}</li>`)}</ul>
    ${items.length ? html`<a href="#ficha-titulo">Ver características</a>` : null}</div>`;
}

/** Primeiro bloco da caixa de compra: prazo e valor do frete. */
export function Shipping({ product, address }) {
  const physical = product.tipo !== "DIGITAL";
  const [cep, setCep] = useState("");
  const [quote, setQuote] = useState(null);
  const [editing, setEditing] = useState(false);
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  const calculate = params => {
    setBusy(true); setError("");
    return getJson(`/api/store/products/${product.id}/shipping?${new URLSearchParams(params)}`)
      .then(data => { setQuote(data); setEditing(false); })
      .catch(e => { setQuote(null); setError(e.message || "Não foi possível calcular o frete."); })
      .finally(() => setBusy(false));
  };
  useEffect(() => {
    setQuote(null); setError("");
    if (physical && address?.estado) calculate({ uf: address.estado });
  }, [product.id, address?.estado]);
  if (!physical) return html`<div className="lc-pdp-shipping"><p>Receba <strong className="ok">na hora</strong></p>
    <p className="lc-pdp-muted">O código fica em Minha conta assim que o pagamento é aprovado.</p></div>`;
  const free = quote && (quote.gratis || Number(quote.valor) === 0);
  const place = quote && (quote.cidade ? `${quote.cidade}/${quote.uf}` : quote.uf);
  return html`<div className="lc-pdp-shipping">
    ${quote ? html`<p>${quote.prazoMin ? `Chega em ${quote.prazoMin}${quote.prazoMax !== quote.prazoMin ? ` a ${quote.prazoMax}` : ""} dias úteis ` : "Frete "}
        ${free ? html`<strong className="ok">grátis</strong>` : html`por <strong>${currency(quote.valor)}</strong>`}</p>
      <p className="lc-pdp-muted">${place ? `Para ${place}. ` : ""}${quote.prazoMin ? `Prazo após o pagamento; aprovado até ${quote.horaCorte}h em dia útil, conta no mesmo dia.` : ""}</p>` : null}
    ${quote && !editing ? html`<button type="button" className="lc-pdp-link" onClick=${() => setEditing(true)}>Calcular para outro CEP</button>`
      : html`<form className="lc-pdp-cep" onSubmit=${e => { e.preventDefault(); calculate({ cep: cep.replace(/\D/g, "") }); }}>
        <label>Calcular frete e prazo<input inputMode="numeric" autoComplete="postal-code" placeholder="00000-000" maxLength="9"
          value=${cep} onChange=${e => setCep(e.target.value)} /></label>
        <button className="lc-btn lc-btn-soft" disabled=${busy || cep.replace(/\D/g, "").length !== 8}>${busy ? "Calculando…" : "Calcular"}</button>
      </form>`}
    ${error ? html`<p role="alert" className="lc-form-notice error">${error}</p>` : null}
  </div>`;
}

export function Guarantees({ product }) {
  const items = product.tipo !== "DIGITAL" ? [
    ["refresh", "Devolução grátis.", "Você tem 7 dias a partir do recebimento para se arrepender."],
    ["shield", "Troca por defeito.", "Até 90 dias depois de receber."],
    ["box", "Não recebeu?", "Passou a previsão, avise no pedido: a loja reenvia ou reembolsa."],
    ["check", "Cancelamento grátis", "enquanto o pedido não é enviado."],
  ] : [
    ["shield", "Código com defeito?", "Trocamos ou devolvemos o valor."],
    ["check", "Cancelamento com reembolso", "antes da liberação do código."],
  ];
  return html`<ul className="lc-pdp-guarantees" aria-label="Garantias da compra">
    ${items.map(([icon, title, text]) => html`<li key=${title}><${Icon} name=${icon} /><p><a href="/termos" target="_blank" rel="noopener">${title}</a> ${text}</p></li>`)}
  </ul>`;
}

export function StoreCard() {
  return html`<section className="lc-pdp-card" aria-label="Loja">
    <div className="lc-pdp-store"><span aria-hidden="true">L</span><strong>${BRAND}</strong></div>
    <p className="ok">Venda e entrega pela própria loja</p>
    <p className="lc-pdp-muted">Precisa de ajuda antes ou depois da compra?</p>
    <${AppLink} href="/ajuda" className="lc-btn lc-btn-soft">Ir para a central de ajuda<//>
  </section>`;
}

export function PaymentCard() {
  return html`<section className="lc-pdp-card" id="meios-de-pagamento" aria-labelledby="pagamento-titulo">
    <h2 id="pagamento-titulo">Meios de pagamento</h2>
    <h3>Pix</h3><p className="lc-pdp-muted">Aprovação em poucos minutos.</p>
    <h3>Cartão de crédito</h3><p className="lc-pdp-muted">Em até 12x, com juros. O valor das parcelas aparece no Mercado Pago.</p>
    <p className="lc-pdp-muted">Pagamento processado pelo Mercado Pago.</p>
  </section>`;
}

export function Specs({ items }) {
  if (!items?.length) return null;
  const half = items.length > 5 ? Math.ceil(items.length / 2) : items.length;
  const columns = [items.slice(0, half), items.slice(half)].filter(column => column.length);
  return html`<section className="lc-pdp-block" aria-labelledby="ficha-titulo"><h2 id="ficha-titulo">Características do produto</h2>
    <div className="lc-pdp-specs">${columns.map((column, c) => html`<table key=${c}><tbody>${column.map((item, i) => html`<tr key=${i}><th scope="row">${item.nome}</th><td>${item.valor}</td></tr>`)}</tbody></table>`)}</div>
  </section>`;
}

/** Texto longo começa recolhido, como uma prévia. */
export function Description({ text }) {
  const body = useRef(null);
  const [long, setLong] = useState(false);
  const [open, setOpen] = useState(false);
  useEffect(() => { setOpen(false); setLong(body.current.scrollHeight > 420); }, [text]);
  return html`<section className="lc-pdp-block" aria-labelledby="descricao-titulo"><h2 id="descricao-titulo">Descrição</h2>
    <p ref=${body} id="descricao-texto" className="lc-pdp-description" data-collapsed=${long && !open}>${text || "Descrição detalhada em breve."}</p>
    ${long ? html`<button type="button" className="lc-pdp-link" aria-expanded=${open} aria-controls="descricao-texto" onClick=${() => setOpen(!open)}>${open ? "Ver menos" : "Ver descrição completa"}</button>` : null}
  </section>`;
}

/** Nota e barras à esquerda; fotos, filtro e opiniões à direita. */
export function Opinions({ product, children }) {
  const [score, setScore] = useState("");
  const [all, setAll] = useState(false);
  const total = product.totalAvaliacoes;
  const reviews = product.avaliacoes || [];
  const photos = reviews.flatMap(review => (review.fotos || []).map(id => ({ id, nota: review.nota, autor: review.autor })));
  const filtered = reviews.filter(review => !score || review.nota === Number(score));
  const visible = all ? filtered : filtered.slice(0, 5);
  return html`<section id="avaliacoes-do-produto" className="lc-pdp-block lc-pdp-opinions" aria-labelledby="opinioes-titulo">
    <h2 id="opinioes-titulo">Opiniões do produto</h2>
    <div className="lc-pdp-score">
      ${total ? html`<div className="lc-pdp-average"><strong>${Number(product.mediaAvaliacoes || 0).toLocaleString("pt-BR", { minimumFractionDigits: 1, maximumFractionDigits: 1 })}</strong>
          <div><span className="lc-pdp-stars" aria-hidden="true">${stars(product.mediaAvaliacoes || 0)}</span><small>${total} ${total === 1 ? "avaliação" : "avaliações"}</small></div></div>
        <ul aria-label="Avaliações por nota">${product.notasPorEstrela.map((count, i) => html`<li key=${i}>
          <meter min="0" max=${total} value=${count} aria-hidden="true"></meter><span>${5 - i} ★</span>
          <span className="lc-sr-only">${count} ${count === 1 ? "avaliação" : "avaliações"}</span></li>`)}</ul>`
        : html`<p className="lc-pdp-muted">Este produto ainda não tem avaliações.</p>`}
      <p className="lc-pdp-muted">Só quem comprou na loja pode avaliar.</p>
    </div>
    <div className="lc-pdp-reviews">
      ${photos.length ? html`<h3>Opiniões com fotos</h3><ul className="lc-pdp-review-photos">${photos.slice(0, 10).map((photo, i) => html`<li key=${photo.id}>
        <a href=${reviewPhoto(photo.id)} target="_blank" rel="noopener" aria-label=${`Foto ${i + 1}, de ${photo.autor}, nota ${photo.nota}`}><img src=${reviewPhoto(photo.id)} alt="" loading="lazy" /><span aria-hidden="true">${photo.nota} ★</span></a></li>`)}</ul>` : null}
      ${reviews.length ? html`
        <label className="lc-pdp-filter"><span className="lc-sr-only">Filtrar por nota</span><select value=${score} onChange=${event => { setScore(event.target.value); setAll(false); }}>
          <option value="">Todas as notas</option>${[5, 4, 3, 2, 1].map(n => html`<option key=${n} value=${n}>${n} ${n === 1 ? "estrela" : "estrelas"}</option>`)}</select></label>
        <h3>Opiniões</h3>
        ${visible.map((review, i) => html`<article key=${i}>
          <header><span className="lc-pdp-stars" role="img" aria-label=${`Nota ${review.nota} de 5`}>${stars(review.nota)}</span><small>${review.autor} · ${review.criadoEm}</small></header>
          <${PhotoList} ids=${review.fotos} url=${reviewPhoto} label=${`Foto de ${review.autor}`} />
          <p>${review.comentario || "Avaliou sem comentário."}</p></article>`)}
        ${!filtered.length ? html`<p className="lc-pdp-muted">Nenhuma opinião com essa nota entre as mais recentes.</p>` : null}
        ${filtered.length > visible.length ? html`<button type="button" className="lc-pdp-link" onClick=${() => setAll(true)}>${total > reviews.length ? `Mostrar as ${reviews.length} opiniões mais recentes` : "Mostrar todas as opiniões"}</button>` : null}` : null}
      ${children}
    </div>
  </section>`;
}
