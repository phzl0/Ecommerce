import { vendasTexto } from "./vendedor-selo.js";
import { BuyTogether } from "./compre-junto.js";
import { CompareButton } from "./comparar.js";
import { useEffect, useRef, useState } from "./vendor/react-bundle.js";
import { StockAlert } from "./avisos.js";
import { Icon } from "./experience.js";
import { FavoriteButton } from "./favoritos.js";
import { PhotoPicker } from "./fotos.js";
import { ProductShelf } from "./home.js";
import {
  BuyBar, Description, Gallery, Guarantees, Highlights, Offer, PaymentCard, ShareButton, Shipping, Specs, StoreCard, Variants,
} from "./produto-blocos.js";
import { Opinions } from "./opinioes.js";
import { RecentlyViewed, rememberViewed } from "./vistos.js";
import {
  AppLink,
  BRAND,
  buildLoginUrl,
  dataBr,
  getJson,
  html,
  postJson,
  requireLogin,
  reviewMissionLabel,
  starsOf,
  takeReviewReminder,
  trackPassAction,
  usePageTitle,
  pontos,
} from "./common.js";

/** Perguntas e respostas: respondidas são públicas e sem nome; as suas pendentes só você vê. */
export function ProductQuestions({ productId, auth }) {
  const [data, setData] = useState(null);
  const [text, setText] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [filter, setFilter] = useState("");
  const key = useRef(crypto.randomUUID());
  useEffect(() => {
    let active = true; setData(null);
    getJson(`/api/store/products/${productId}/questions`).then(d => { if (active) setData(d); }).catch(() => { if (active) setData({ respondidas: [], minhasPendentes: [] }); });
    return () => { active = false; };
  }, [productId, auth.authenticated]);
  async function send(event) {
    event.preventDefault(); if (busy) return; setBusy(true); setError("");
    try {
      setData(await postJson(`/api/store/products/${productId}/questions`, { pergunta: text.trim(), chave: key.current }));
      key.current = crypto.randomUUID(); setText("");
    } catch (e) {
      if (e.code === "AUTH_REQUIRED") { requireLogin(`/produto/${productId}`); return; }
      setError(e.message || "Não foi possível enviar a pergunta.");
    } finally { setBusy(false); }
  }
  const termo = filter.trim().toLowerCase();
  const respondidas = (data?.respondidas || []).filter(q => !termo || (q.pergunta + " " + q.resposta).toLowerCase().includes(termo));
  return html`<section className="lc-section lc-product-questions" aria-labelledby="perguntas-titulo">
    <h2 id="perguntas-titulo">Perguntas</h2>
    ${auth.authenticated ? html`<form className="lc-question-form" onSubmit=${send}>
        <label>Pergunte à loja<textarea required minLength="10" maxLength="500" value=${text} onChange=${e => setText(e.target.value)}
          placeholder="Ex.: é compatível com PS5? Qual o tamanho do cabo?"></textarea></label>
        <p className="lc-checkout-note">A resposta aparece aqui para todos, sem o seu nome, e você é avisado por e-mail. Não escreva dados pessoais.</p>
        ${error ? html`<p role="alert" className="lc-form-notice error">${error}</p>` : null}
        <button className="lc-btn lc-btn-primary" disabled=${busy || text.trim().length < 10}>Perguntar</button>
      </form>`
      : html`<p className="lc-checkout-note">Tem alguma dúvida? <${AppLink} href=${buildLoginUrl(`/produto/${productId}`)}>Entre na sua conta<//> para perguntar à loja.</p>`}
    ${data?.minhasPendentes?.length ? html`<div className="lc-question-mine"><h3>Suas perguntas aguardando resposta</h3>
      ${data.minhasPendentes.map(q => html`<p key=${q.id}>${q.pergunta}</p>`)}</div>` : null}
    ${data === null ? html`<p role="status">Carregando perguntas…</p>`
      : data.respondidas.length ? html`
        ${data.respondidas.length > 4 ? html`<label className="lc-question-filter">Buscar nas perguntas<input type="search" value=${filter} onChange=${e => setFilter(e.target.value)} placeholder="Ex.: garantia, tamanho" /></label>` : null}
        <ul className="lc-question-list">${respondidas.map(q => html`<li key=${q.id}>
          <p className="lc-question-q">${q.pergunta}</p>
          <p className="lc-question-a">↳ ${q.resposta} <time>${dataBr(q.respondidaEm.slice(0, 10))}</time></p>
        </li>`)}</ul>
        ${!respondidas.length ? html`<p className="lc-checkout-note">Nenhuma pergunta encontrada para “${filter}”.</p>` : null}`
      : html`<p className="lc-checkout-note">Ainda não há perguntas sobre este produto.</p>`}
  </section>`;
}

export function ProductDetailPage({ productId, onAddToCart, onBuyNow, auth, notify, reviewRequested, address }) {
  const [product, setProduct] = useState(null);
  const [quantity, setQuantity] = useState(1);
  const [reviewForm, setReviewForm] = useState({ nota: "5", comentario: "" });
  const [reviewPhotos, setReviewPhotos] = useState([]);
  const [reviewMessage, setReviewMessage] = useState("");
  const [reviewMissions, setReviewMissions] = useState([]);
  const [submittingReview, setSubmittingReview] = useState(false);
  const reviewSection = useRef(null);
  const reviewSubmitted = useRef(false);
  const productInteraction = useRef(false);
  const buyActions = useRef(null);
  usePageTitle(product ? product.nome : "Produto");

  useEffect(() => {
    let active = true;
    productInteraction.current = false;
    setProduct(null); setQuantity(1); reviewSubmitted.current = false; setReviewMissions([]); setReviewMessage("");
    getJson(`/api/store/products/${productId}`).then(data => { if (active) { setProduct(data); rememberViewed(data.familiaId || data.id); } })
      .catch(() => { if (active) setProduct(false); });
    return () => { active = false; };
  }, [productId]);

  useEffect(() => {
    if (!auth.authenticated || !product) return;
    trackPassAction("VIEW_PRODUCT", 1, `product-${productId}`);
  }, [auth.authenticated, product?.id, productId]);

  useEffect(() => {
    if (!auth.authenticated || !product) return;
    let active = true;
    getJson(`/api/pass/missions/review/${productId}`).then(missions => {
      if (!active || reviewSubmitted.current) return;
      setReviewMissions(missions);
      if (!reviewRequested && missions.length === 0) {
        getJson(`/api/pass/missions/product/${productId}`).then(tasks => {
          if(active && !productInteraction.current && tasks.length && takeReviewReminder(auth.id,tasks)) {
            const first=tasks[0];notify("Missão disponível", `${first.titulo} · ${first.progressoAtual}/${first.metaValor} · +${pontos(first.xpRecompensa)} XP`,false,"mission",first.ctaHref || "/passe/missoes");
          }
        }).catch(()=>{});
      }
      if (!reviewRequested && takeReviewReminder(auth.id, missions)) {
        notify("Missão de avaliação", reviewMissionLabel(missions),
          false, "mission", `/produto/${productId}?avaliar=1`);
      }
    }).catch(() => {});
    return () => { active = false; };
  }, [auth.authenticated, auth.id, product?.id, productId, reviewRequested]);

  useEffect(() => {
    if (reviewRequested && reviewSection.current) {
      reviewSection.current.focus({ preventScroll: true });
      reviewSection.current.scrollIntoView({ block: "start" });
    }
  }, [reviewRequested, product?.id]);

  const submitReview = async (event) => {
    event.preventDefault();
    setReviewMessage("");
    setSubmittingReview(true);
    try {
      const response = await postJson(
        `/api/store/products/${productId}/reviews`,
        {
          nota: Number(reviewForm.nota),
          comentario: reviewForm.comentario,
          fotos: reviewPhotos.length ? reviewPhotos : null,
        },
      );
      reviewSubmitted.current = true;
      setProduct(response);
      setReviewMissions([]);
      setReviewForm({ nota: "5", comentario: "" });
      setReviewPhotos([]);
      notify("Avaliação enviada");
    } catch (error) {
      if (error.code === "AUTH_REQUIRED") {
        requireLogin(`/produto/${productId}`);
        return;
      }
      setReviewMessage(error.message || "Não foi possível enviar a avaliação.");
    } finally {
      setSubmittingReview(false);
    }
  };

  if (!product)
    return html`<main className="lc-page"><p role=${product === false ? "alert" : "status"}>
      ${product === false ? "Não foi possível carregar o produto." : "Carregando produto…"}
    </p></main>`;

  const chosen = { ...product, nome: product.nome + (product.opcao ? ` · ${product.opcao}` : "") };
  const available = product.estoque > 0;
  const buy = () => { productInteraction.current = true; onBuyNow(chosen, quantity); };
  const kind = product.tipo === "DIGITAL" ? "Produto digital" : null;

  return html`
    <main className="lc-page lc-product-page">
      <nav className="lc-breadcrumb" aria-label="Onde você está">
        <${AppLink} href="/">Início<//><span>›</span><${AppLink} href="/catalogo">Catálogo<//>
        ${product.categoria ? html`<span>›</span><${AppLink} href=${`/catalogo?categoriaId=${product.categoria.id}`}>${product.categoria.nome}<//>` : null}
      </nav>
      <div className="lc-pdp">
        <div className="lc-pdp-top">
          <header className="lc-pdp-head">
            <p className="lc-pdp-subtitle">${[kind, product.marca || BRAND, product.sku && `SKU ${product.sku}`].filter(Boolean).join("  |  ")}</p>
            <${FavoriteButton} id=${product.familiaId || product.id} name=${product.nome} />
            <${ShareButton} product=${product} notify=${notify} />
            <${CompareButton} productId=${product.id} notify=${notify} />
            ${product.destaque ? html`<p className="lc-pdp-badge">Destaque da loja</p>` : null}
            <h1>${product.nome}</h1>
            <a className="lc-pdp-rating" href="#avaliacoes-do-produto">${product.totalAvaliacoes
              ? html`${Number(product.mediaAvaliacoes || 0).toLocaleString("pt-BR", { minimumFractionDigits: 1, maximumFractionDigits: 1 })}
                <span className="lc-pdp-stars" aria-hidden="true">${starsOf(product.mediaAvaliacoes)}</span>
                <span>(${product.totalAvaliacoes}<span className="lc-sr-only"> ${product.totalAvaliacoes === 1 ? "avaliação" : "avaliações"}</span>)</span>`
              : html`<span className="lc-pdp-stars" aria-hidden="true">${starsOf(0)}</span><span>Ainda sem avaliações</span>`}</a>
          </header>
          <${Gallery} key=${product.id} product=${product} />
          <div className="lc-pdp-info">
            ${available && product.estoque <= 5 ? html`<p className="lc-pdp-last">${product.estoque === 1 ? "Última unidade" : `Últimas ${product.estoque} unidades`}</p>` : null}
            <${Offer} product=${product} />
            <${Variants} product=${product} onChoose=${() => setProduct(null)} />
            <${Highlights} product=${product} />
          </div>
        </div>
        <aside className="lc-pdp-side" aria-label="Comprar"><div>
          <div className="lc-pdp-buy">
            <${Shipping} product=${product} address=${address} />
            <p className="lc-pdp-stock">${available ? "Estoque disponível" : "Produto indisponível"}</p>
            ${available ? html`<p className="lc-pdp-quantity">${product.estoque > 1 ? html`<label>Quantidade:
                <select value=${quantity} onChange=${e => setQuantity(Number(e.target.value))}>
                  ${Array.from({ length: Math.min(product.estoque, 10) }, (_, i) => html`<option key=${i} value=${i + 1}>${i + 1} ${i ? "unidades" : "unidade"}</option>`)}
                </select></label> <span>(${product.estoque > 10 ? "+10" : product.estoque} disponíveis)</span>`
              : html`Quantidade: <strong>1 unidade</strong>`}</p>`
              : html`<${StockAlert} productId=${product.id} auth=${auth} />`}
            <div className="lc-detail-actions" ref=${buyActions}>
              <button className="lc-btn lc-btn-primary" disabled=${!available}
                onClick=${buy}>Comprar agora</button>
              <button className="lc-btn lc-btn-soft" disabled=${!available}
                onClick=${() => { productInteraction.current = true; onAddToCart(chosen, quantity); }}><${Icon} name="cart" />Adicionar ao carrinho</button>
            </div>
            ${product.vendedor ? html`<p className="lc-pdp-seller">Vendido por <${AppLink} href=${`/loja/${product.vendedor.slug}`}><strong>${product.vendedor.nome}</strong><//>
                ${product.envioPor === "LEVEL" ? html` · <span className="lc-pdp-full">Enviado pelo FULL da LEVEL</span>` : null}
                <small>${vendasTexto(product.vendedor.vendas)}</small></p>`
              : html`<p className="lc-pdp-seller">Vendido e entregue por <strong>${BRAND}</strong></p>`}
            ${product.xpExtra > 0 ? html`<p className="lc-form-notice">Ganhe +${pontos(product.xpExtra)} XP extra por unidade após o pagamento aprovado. Reembolsos revertem o progresso correspondente.</p>` : null}
            <${Guarantees} product=${product} />
          </div>
          <${StoreCard} product=${product} />
          <${PaymentCard} />
        </div></aside>
        <div className="lc-pdp-sections">
          <${BuyTogether} key=${product.id} product=${product} chosen=${chosen} onAdd=${onAddToCart} notify=${notify} />
          <${Specs} items=${product.fichaTecnica} />
          <${Description} text=${product.descricao} />
          <${ProductQuestions} productId=${productId} auth=${auth} />
          <${Opinions} product=${product} auth=${auth}>
        <div className="lc-review-form" ref=${reviewSection} tabIndex="-1">
          <h3>Avaliar produto</h3>
          ${reviewMissions.length ? html`<p className="lc-mission-product-tag">${reviewMissionLabel(reviewMissions)}</p>` : null}
          ${
            auth.authenticated
              ? html`
                  <form onSubmit=${submitReview}>
                    <div className="lc-form-grid two">
                      <label>
                        Nota
                        <select
                          value=${reviewForm.nota}
                          onChange=${(e) => setReviewForm({ ...reviewForm, nota: e.target.value })}
                        >
                          <option value="5">5 estrelas</option>
                          <option value="4">4 estrelas</option>
                          <option value="3">3 estrelas</option>
                          <option value="2">2 estrelas</option>
                          <option value="1">1 estrela</option>
                        </select>
                      </label>
                      <label>
                        Comentário
                        <input
                          value=${reviewForm.comentario}
                          onChange=${(e) => setReviewForm({ ...reviewForm, comentario: e.target.value })}
                          placeholder="O que achou do produto?"
                        />
                      </label>
                    </div>
                    <${PhotoPicker} ids=${reviewPhotos} onChange=${setReviewPhotos} label="Fotos (opcional, aparecem na página do produto)" />
                    ${reviewMessage ? html`<p className="lc-checkout-note" role="alert">${reviewMessage}</p>` : null}
                    <button type="submit" className="lc-btn lc-btn-primary" disabled=${submittingReview}>
                      Enviar avaliação
                    </button>
                  </form>
                `
              : html`
                  <p className="lc-checkout-note">
                    Entre na sua conta para avaliar este produto e ganhar
                    progresso no passe.
                  </p>
                  <${AppLink}
                    href=${buildLoginUrl(`/produto/${productId}`)}
                    className="lc-btn lc-btn-primary"
                    >Entrar para avaliar<//
                  >
                `
          }
        </div>
          <//>
        </div>
      </div>
      <${ProductShelf} title="Produtos relacionados" products=${product.relacionados} />
      <${RecentlyViewed} except=${product.familiaId || product.id} />
      ${available ? html`<${BuyBar} key=${product.id} product=${product} anchor=${buyActions} onBuy=${buy} />` : null}
    </main>
  `;
}
