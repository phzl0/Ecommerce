import { useEffect, useRef, useState } from "./vendor/react-bundle.js";
import { Icon } from "./experience.js";
import { PaymentLogos } from "./pagamento.js";
import { JanelaVisualizador } from "./ver-de-perto.js";
import { rememberPlace, rememberedPlace } from "./sacola-blocos.js";
import { AppLink, BRAND, currency, getJson, html, navigate } from "./common.js";
import { SeloLoja, Termometro, vendasTexto } from "./vendedor-selo.js";

const NO_PHOTO = "/images/sem-foto.png";
const fallback = event => { if (!event.currentTarget.src.endsWith(NO_PHOTO)) event.currentTarget.src = NO_PHOTO; };

/** Miniaturas na vertical e foto grande; passar o mouse ou clicar troca a foto. Clicar na foto abre o visualizador
 * (zoom e inclinação); com o visualizador 3D ligado no admin, o botão "Ver em 3D" gira o produto pelos ângulos. */
export function Gallery({ product }) {
  const [index, setIndex] = useState(0);
  const [aberto, setAberto] = useState(null);
  const photos = product.imagens?.length ? product.imagens : [product.imagemUrl || NO_PHOTO];
  const photo = photos[index] || photos[0];
  const tem3d = product.visualizador && Object.keys(product.visualizador).length > 0;
  return html`<div className="lc-pdp-gallery">
    ${photos.length > 1 ? html`<div className="lc-pdp-thumbs">${photos.map((item, i) => html`<button key=${item} type="button"
      aria-label=${`Ver foto ${i + 1}`} aria-pressed=${index === i} onMouseEnter=${() => setIndex(i)} onClick=${() => setIndex(i)}><img src=${item} alt="" loading="lazy" decoding="async" /></button>`)}</div>` : null}
    <div className="lc-pdp-photo-area">
      <button type="button" className="lc-pdp-photo" aria-label="Ampliar foto" onClick=${() => setAberto({ titulo: product.nome, fotos: photos, inicio: index })}>
        <img src=${photo} alt=${product.nome} onError=${fallback} />
      </button>
      ${tem3d ? html`<button type="button" className="lc-pdp-3d" onClick=${() => setAberto({ titulo: product.nome, angulos: product.visualizador })}>
        <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 3 4 7.5v9L12 21l8-4.5v-9L12 3Zm0 0v9m0 0 8-4.5M12 12l-8-4.5" /></svg>
        Ver em 3D</button>` : null}
    </div>
    <${JanelaVisualizador} dados=${aberto} aoFechar=${() => setAberto(null)} />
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
        ${visual ? html`<img src=${item.imagemUrl} alt="" loading="lazy" decoding="async" />` : item.opcao}</button></li>`)}</ul>` : null}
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
      .then(data => {
        setQuote(data); setEditing(false);
        if (params.cep) rememberPlace({ cep: params.cep, uf: data.uf, cidade: data.cidade });
      })
      .catch(e => { setQuote(null); setError(e.message || "Não foi possível calcular o frete."); })
      .finally(() => setBusy(false));
  };
  useEffect(() => {
    setQuote(null); setError("");
    const place = address?.estado ? { uf: address.estado } : rememberedPlace();
    if (physical && place) calculate(place.cep ? { cep: place.cep } : { uf: place.uf });
  }, [product.id, address?.estado]);
  if (!physical) return html`<div className="lc-pdp-shipping"><p>Receba <strong className="ok">na hora</strong></p>
    <p className="lc-pdp-muted">O código fica em Minha conta assim que o pagamento é aprovado.</p></div>`;
  const free = quote && (quote.gratis || Number(quote.valor) === 0);
  const place = quote && (quote.cidade ? `${quote.cidade}/${quote.uf}` : quote.uf);
  return html`<div className="lc-pdp-shipping">
    ${quote ? html`<p>${quote.entrega ? `${quote.entrega.chegada} ` : "Frete "}
        ${free ? html`<strong className="ok">grátis</strong>` : html`por <strong>${currency(quote.valor)}</strong>`}</p>
      <p className="lc-pdp-muted">${place ? `Para ${place}. ` : ""}${quote.entrega?.condicao || ""}</p>` : null}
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
  const meses = product.garantiaMeses;
  const fabrica = meses ? [["shield", `Garantia de fábrica de ${meses} ${meses === 1 ? "mês" : "meses"}.`, "Além dos 90 dias de garantia legal."]] : [];
  const items = product.tipo !== "DIGITAL" ? [
    ...fabrica,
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

/** Vendido por: o vendedor terceiro com reputação, no formato do Mercado Livre; sem ele, a própria LEVEL. */
export function StoreCard({ product }) {
  const v = product?.vendedor;
  if (v) return html`<section className="lc-pdp-card lc-pdp-vendedor" aria-label="Informações do vendedor">
    <div className="lc-pdp-store"><span aria-hidden="true">${v.nome.slice(0, 1).toUpperCase()}</span>
      <div><strong>${v.nome}</strong><${SeloLoja} vendedor=${v} /></div></div>
    <${Termometro} nivel=${v.nivel} rotulo=${v.nivelRotulo} />
    <ul className="lc-pdp-vendedor-dados">
      <li><strong>${vendasTexto(v.vendas)}</strong><small>entregues</small></li>
      <li><strong>${v.nivelRotulo}</strong><small>reputação</small></li>
      <li><strong>${v.anuncios}</strong><small>${v.anuncios === 1 ? "produto" : "produtos"}</small></li>
    </ul>
    <p className="lc-pdp-muted">${product.envioPor === "LEVEL" ? "Armazenado e enviado pela LEVEL (Full)." : "Enviado pelo vendedor, com rastreio no seu pedido."}
      A LEVEL acompanha a compra e garante a devolução.</p>
    <${AppLink} href=${`/loja/${v.slug}`} className="lc-btn lc-btn-soft">Ir para a loja<//>
  </section>`;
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
    <h3>Pix</h3><${PaymentLogos} of=${["pix"]} /><p className="lc-pdp-muted">Aprovação em poucos minutos.</p>
    <h3>Cartão de crédito</h3><${PaymentLogos} of=${["cartao"]} /><p className="lc-pdp-muted">Em até 12x, com juros. O valor das parcelas aparece no Mercado Pago.</p>
    <p className="lc-pdp-provider"><${PaymentLogos} of=${["provedor"]} /><span>Pagamento processado pelo Mercado Pago.</span></p>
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

/** Abre o compartilhamento do aparelho; sem ele, copia o link. */
export function ShareButton({ product, notify }) {
  async function share() {
    const url = `${location.origin}/produto/${product.id}`;
    try {
      if (navigator.share) await navigator.share({ title: product.nome, url });
      else { await navigator.clipboard.writeText(url); notify("Link copiado", product.nome); }
    } catch (error) {
      if (error.name !== "AbortError") notify("Não foi possível compartilhar", "Copie o endereço da página no navegador.", true);
    }
  }
  return html`<button type="button" className="lc-share" aria-label="Compartilhar produto" title="Compartilhar" onClick=${share}><${Icon} name="share" /></button>`;
}

/** No celular, a compra continua à mão enquanto os botões principais ({@code anchor}) estão fora da tela. */
export function BuyBar({ product, anchor, onBuy }) {
  const [visible, setVisible] = useState(false);
  useEffect(() => {
    const observer = new IntersectionObserver(([entry]) => setVisible(!entry.isIntersecting));
    observer.observe(anchor.current);
    return () => observer.disconnect();
  }, []);
  return html`<div className="lc-buy-bar" data-visible=${visible} role="region" aria-label="Compra rápida">
    <p><strong>${currency(product.precoPix || product.preco)}</strong>${product.precoPix ? html`<small>no Pix</small>` : null}</p>
    <button type="button" className="lc-btn lc-btn-primary" onClick=${onBuy}>Comprar agora</button></div>`;
}
