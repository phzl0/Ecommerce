import { useEffect, useRef, useState } from "./vendor/react-bundle.js";
import { Icon } from "./experience.js";
import { StockAlert } from "./avisos.js";
import { FavoriteButton } from "./favoritos.js";
import { PhotoList, PhotoPicker } from "./fotos.js";
import { RecentlyViewed, rememberViewed } from "./vistos.js";
import {
  AppLink, BRAND, Price, ProductCard, SectionHeader, buildLoginUrl, currency, dataBr, formatCep, getJson, html,
  navigate, postJson, requireLogin, reviewMissionLabel, takeReviewReminder, trackPassAction,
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
    <h2 id="perguntas-titulo">Perguntas e respostas</h2>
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

/** Frete por CEP e políticas da compra, à vista antes de comprar. */
export function ProductTrust({ product, address }) {
  const fisico = product.tipo !== "DIGITAL";
  const [cep, setCep] = useState("");
  const [quote, setQuote] = useState(null);
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  const calcular = params => {
    setBusy(true); setError("");
    return getJson(`/api/store/products/${product.id}/shipping?${new URLSearchParams(params)}`)
      .then(setQuote).catch(e => { setQuote(null); setError(e.message || "Não foi possível calcular o frete."); })
      .finally(() => setBusy(false));
  };
  useEffect(() => {
    setQuote(null); setError("");
    if (fisico && address?.estado) calcular({ uf: address.estado });
  }, [product.id, address?.estado]);
  const prazo = q => q.prazoMin ? `chega em ${q.prazoMin}${q.prazoMax !== q.prazoMin ? ` a ${q.prazoMax}` : ""} dias úteis após o pagamento` : "";
  return html`<section className="lc-product-trust" aria-label="Entrega e garantias">
    ${fisico ? html`<div className="lc-trust-shipping">
      ${quote ? html`<p><strong>${quote.gratis || Number(quote.valor) === 0 ? "Frete grátis" : `Frete ${currency(quote.valor)}`}</strong>
        ${quote.cidade || quote.uf ? ` para ${quote.cidade ? `${quote.cidade}/` : ""}${quote.uf}` : ""} · ${prazo(quote)}</p>
        ${quote.prazoMin ? html`<p className="lc-checkout-note">Pagamento aprovado até ${quote.horaCorte}h em dia útil conta no mesmo dia.</p>` : null}` : null}
      <form className="lc-trust-cep" onSubmit=${e => { e.preventDefault(); calcular({ cep: cep.replace(/\D/g, "") }); }}>
        <label>Calcular frete e prazo<input inputMode="numeric" autoComplete="postal-code" placeholder="00000-000" maxLength="9"
          value=${cep} onChange=${e => setCep(e.target.value)} /></label>
        <button className="lc-btn lc-btn-ghost" disabled=${busy || cep.replace(/\D/g, "").length !== 8}>${busy ? "Calculando…" : "Calcular"}</button>
      </form>
      ${error ? html`<p role="alert" className="lc-form-notice error">${error}</p>` : null}
    </div>` : null}
    <ul className="lc-trust-list">
      ${fisico ? html`
        <li><strong>Cancelamento grátis</strong> enquanto o pedido não é enviado, com reembolso total.</li>
        <li><strong>Devolução grátis em até 7 dias</strong> após receber, por arrependimento: a loja paga o frete de volta.</li>
        <li><strong>Troca por defeito em até 90 dias</strong> após receber.</li>
        <li><strong>Não recebeu?</strong> Passou a previsão, você avisa no pedido e a loja reenvia ou reembolsa.</li>`
      : html`
        <li><strong>Entrega na hora:</strong> o código fica em Minha conta assim que o pagamento é aprovado.</li>
        <li><strong>Código inválido ou com defeito?</strong> Trocamos ou devolvemos o valor.</li>
        <li>Pode cancelar com reembolso antes da liberação do código.</li>`}
      <li><strong>Pagamento seguro</strong> pelo Mercado Pago, com Pix ou cartão.</li>
    </ul>
    <a className="lc-trust-terms" href="/termos" target="_blank" rel="noopener">Ver regras completas</a>
  </section>`;
}

export function ProductDetailPage({ productId, onAddToCart, onBuyNow, auth, notify, reviewRequested, address }) {
  const [product, setProduct] = useState(null);
  const [galleryIndex, setGalleryIndex] = useState(0);
  const [quantity, setQuantity] = useState(1);
  const [reviewForm, setReviewForm] = useState({ nota: "5", comentario: "" });
  const [reviewPhotos, setReviewPhotos] = useState([]);
  const [reviewMessage, setReviewMessage] = useState("");
  const [reviewMissions, setReviewMissions] = useState([]);
  const [submittingReview, setSubmittingReview] = useState(false);
  const reviewSection = useRef(null);
  const zoom = useRef(null);
  const reviewSubmitted = useRef(false);
  const productInteraction = useRef(false);

  useEffect(() => {
    let active = true;
    productInteraction.current = false;
    setProduct(null); setGalleryIndex(0); setQuantity(1); reviewSubmitted.current = false; setReviewMissions([]); setReviewMessage("");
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
            const first=tasks[0];notify("Missão disponível", `${first.titulo} · ${first.progressoAtual}/${first.metaValor} · +${first.xpRecompensa} XP`,false,"mission",first.ctaHref || "/passe/missoes");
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
  const variantPicker = product.variacoes?.length > 1 ? html`<label className="lc-variant-picker">Escolha uma opção<select value=${product.id} onChange=${e => { setProduct(null); navigate(`/produto/${e.target.value}`); }}>${product.variacoes.map(v => html`<option key=${v.id} value=${v.id}>${v.opcao} — ${currency(v.preco)}${v.estoque <= 0 ? " · Sem estoque" : ""}</option>`)}</select></label>` : product.opcao ? html`<p>${product.opcao}</p>` : null;

  return html`
    <main className="lc-page lc-product-page">
      <nav className="lc-breadcrumb" aria-label="Onde você está">
        <${AppLink} href="/">Início<//><span>›</span><${AppLink} href="/catalogo">Catálogo<//>
        ${product.categoria ? html`<span>›</span><${AppLink} href=${`/catalogo?categoriaId=${product.categoria.id}`}>${product.categoria.nome}<//>` : null}
      </nav>
      <section className="lc-detail-shell">
        <div className="lc-detail-visual">
          <button type="button" className="lc-zoom-open" aria-label="Ampliar foto" onClick=${() => zoom.current.showModal()}>
            <img
              src=${product.imagens?.[galleryIndex] || product.imagemUrl || "/images/sem-foto.png"}
              alt=${product.nome}
              onError=${event => {
                if (!event.currentTarget.src.endsWith("/images/sem-foto.png")) event.currentTarget.src = "/images/sem-foto.png";
              }}
            />
          </button>
          <dialog className="lc-zoom" ref=${zoom} aria-label=${`Foto ampliada de ${product.nome}`}
            onClick=${event => { if (event.target === zoom.current) zoom.current.close(); }}>
            <button type="button" className="lc-btn lc-btn-ghost" autoFocus onClick=${() => zoom.current.close()}>Fechar ×</button>
            <img src=${product.imagens?.[galleryIndex] || product.imagemUrl || "/images/sem-foto.png"} alt=${product.nome} />
          </dialog>
          ${product.imagens?.length > 1 ? html`<div className="lc-product-thumbnails">${product.imagens.map((foto, index) => html`<button key=${foto} type="button" aria-label=${`Ver foto ${index + 1}`} aria-pressed=${galleryIndex === index} onClick=${() => setGalleryIndex(index)}><img src=${foto} alt="" /></button>`)}</div>` : null}
        </div>
        <div className="lc-detail-copy">
          <div className="lc-detail-meta">
            <span>${product.marca || BRAND}</span>
            ${product.sku ? html`<span>SKU ${product.sku}</span>` : null}
            ${product.destaque ? html`<span className="lc-detail-featured">Destaque</span>` : null}
          </div>
          <h1>${product.nome}</h1><p>${product.tipo === "DIGITAL" ? "Produto digital" : "Produto físico"}</p>
          <div className="lc-review-summary">
            ${product.totalAvaliacoes
              ? html`<strong>★ ${Number(product.mediaAvaliacoes || 0).toLocaleString("pt-BR", { minimumFractionDigits: 1 })}</strong>`
              : null}
            <a href="#avaliacoes-do-produto">${product.totalAvaliacoes
              ? `${product.totalAvaliacoes} ${product.totalAvaliacoes === 1 ? "avaliação" : "avaliações"}`
              : "Ainda sem avaliações"}</a>
          </div>
          <div className="lc-detail-offer"><${Price} product=${product} className="lc-detail-price" />
            <p className="lc-checkout-note">Em até 12x no cartão, com juros. O valor das parcelas aparece no Mercado Pago.</p>
            ${product.promocaoFim ? html`<p className="lc-checkout-note">Desconto no Pix válido até ${new Date(product.promocaoFim).toLocaleString("pt-BR", { day: "2-digit", month: "2-digit", hour: "2-digit", minute: "2-digit" })}.</p>` : null}</div>
          ${product.descricaoCurta ? html`<p className="lc-detail-short">${product.descricaoCurta}</p>` : null}
          ${variantPicker}
          ${product.fichaTecnica?.length ? html`<div className="lc-detail-highlights"><h2>O que você precisa saber</h2>
            <ul>${product.fichaTecnica.slice(0, 5).map((c, i) => html`<li key=${i}><strong>${c.nome}:</strong> ${c.valor}</li>`)}</ul>
            <a href="#ficha-titulo">Ver todas as características</a></div>` : null}
        </div>
        <aside className="lc-buy-box" aria-label="Comprar">
          <p className="lc-detail-delivery"><${Icon} name="pin" /> <span>Entregar em <${AppLink} href=${auth.authenticated ? "/conta/endereco" : buildLoginUrl("/conta/endereco")}>
              ${address ? `${address.cidade} · ${formatCep(address.cep)}` : "Adicionar endereço"}
            <//></span>
          </p>
          <p className="lc-detail-stock" data-available=${product.estoque > 0}>
            ${product.estoque > 0 ? "Em estoque" : "Produto indisponível"}
          </p>
          ${product.estoque > 0 ? null : html`<${StockAlert} productId=${product.id} auth=${auth} />`}
          ${product.estoque > 1 ? html`<label className="lc-buy-quantity">Quantidade
            <select value=${quantity} onChange=${e => setQuantity(Number(e.target.value))}>
              ${Array.from({ length: Math.min(product.estoque, 10) }, (_, i) => html`<option key=${i} value=${i + 1}>${i + 1} ${i ? "unidades" : "unidade"}</option>`)}
            </select></label>` : null}
          <div className="lc-detail-actions">
            <button className="lc-btn lc-btn-primary" disabled=${product.estoque <= 0}
              onClick=${() => { productInteraction.current = true; onBuyNow(chosen, quantity); }}>Comprar agora</button>
            <button className="lc-btn lc-btn-soft" disabled=${product.estoque <= 0}
              onClick=${() => { productInteraction.current = true; onAddToCart(chosen, quantity); }}>Adicionar à sacola</button>
          </div>
          <${FavoriteButton} id=${product.familiaId || product.id} name=${product.nome} label=${true} />
          ${product.xpExtra > 0 ? html`<p className="lc-form-notice">Ganhe +${product.xpExtra} XP extra por unidade após o pagamento aprovado. Reembolsos revertem o progresso correspondente.</p>` : null}
          <${ProductTrust} product=${product} address=${address} />
        </aside>
      </section>

      <section className="lc-section lc-product-description">
        <h2>Descrição do produto</h2>
        <p>${product.descricao || "Descrição detalhada em breve."}</p>
      </section>
      ${product.fichaTecnica?.length ? html`<section className="lc-section lc-product-description" aria-labelledby="ficha-titulo">
        <h2 id="ficha-titulo">Características</h2>
        <table className="lc-spec-table"><tbody>${product.fichaTecnica.map((c, i) => html`<tr key=${i}><th scope="row">${c.nome}</th><td>${c.valor}</td></tr>`)}</tbody></table>
      </section>` : null}

      <section id="avaliacoes-do-produto" className="lc-section lc-review-grid">
        <div className="lc-checkout-card">
          <h3>Avaliações de clientes</h3>
          ${product.totalAvaliacoes ? html`<ul className="lc-star-summary" aria-label="Avaliações por nota">
            ${product.notasPorEstrela.map((total, i) => html`<li key=${i}><span>${5 - i} ★</span>
              <meter min="0" max=${product.totalAvaliacoes} value=${total} aria-hidden="true"></meter>
              <span>${total}<span className="lc-sr-only"> ${total === 1 ? "avaliação" : "avaliações"}</span></span></li>`)}
          </ul>` : null}
          <div className="lc-pass-history">
            ${
              product.avaliacoes?.length
                ? product.avaliacoes.map(
                    (review, index) => html`
                      <div key=${index} className="lc-review-card">
                        <div className="lc-review-card-top">
                          <strong>${review.autor}</strong>
                          <span
                            >${"★".repeat(review.nota)}${"☆".repeat(5 - review.nota)}</span
                          >
                        </div>
                        <p>
                          ${review.comentario || "Cliente avaliou sem comentário adicional."}
                        </p>
                        <${PhotoList} ids=${review.fotos} url=${id => `/api/store/review-photos/${id}`} label=${`Foto de ${review.autor}`} />
                        <small>${review.criadoEm}</small>
                      </div>
                    `,
                  )
                : html`<p className="lc-checkout-note">
                    Ainda não há avaliações para este produto.
                  </p>`
            }
          </div>
        </div>
        <div className="lc-checkout-card lc-review-form" ref=${reviewSection} tabIndex="-1">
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
      </section>
      <${ProductQuestions} productId=${productId} auth=${auth} />
      <section className="lc-section">
        <${SectionHeader}
          title="Produtos relacionados"

        />
        <div className="lc-product-grid compact">
          ${product.relacionados.map(
            (related) => html`
              <${ProductCard}
                key=${related.id}
                product=${related}
              />
            `,
          )}
        </div>
      </section>
      <${RecentlyViewed} except=${product.familiaId || product.id} />

    </main>
  `;
}
