import { useEffect, useMemo, useState } from "./vendor/react-bundle.js";
import { AppLink, ProductCard, currency, getJson, html, navigate, parseRoute, usePageTitle } from "./common.js";

const EMPTY = { busca: "", categoriaId: "", marca: "", cor: "", tamanho: "", tipo: "", nota: "", precoMin: "", precoMax: "", freteGratis: false, pix: false };
const VISIBLE_OPTIONS = 8;

export function parseCatalogFilters(route) {
  const { params } = parseRoute(route);
  return {
    ...Object.fromEntries(Object.keys(EMPTY).map(field => [field, params.get(field) || ""])),
    freteGratis: params.get("freteGratis") === "true", pix: params.get("pix") === "true",
    ordenacao: params.get("ordenacao") || "relevancia", pagina: Number(params.get("pagina")) || 0,
  };
}

/** Endereço do catálogo com estes filtros; mudar um filtro sempre volta para a primeira página. */
function catalogUrl(filters, changes = {}) {
  const params = new URLSearchParams();
  Object.entries({ ...filters, pagina: 0, ...changes }).forEach(([field, value]) => {
    if (value && !(field === "ordenacao" && value === "relevancia")) params.set(field, value);
  });
  return `/catalogo${params.size ? `?${params}` : ""}`;
}

const same = (a, b) => String(a).toLowerCase() === String(b).toLowerCase();

/** Um toque aplica; outro toque na opção escolhida tira o filtro. */
function FilterGroup({ title, field, options = [], filters }) {
  const [all, setAll] = useState(false);
  if (!options.length) return null;
  const visible = all ? options : options.filter((option, index) => index < VISIBLE_OPTIONS || same(option.valor, filters[field]));
  return html`<section className="lc-filter-group"><h3>${title}</h3><ul>
    ${visible.map(option => {
      const active = same(option.valor, filters[field]);
      return html`<li key=${option.valor}><${AppLink} href=${catalogUrl(filters, { [field]: active ? "" : option.valor })} className=${active ? "active" : ""}>
        ${active ? html`<span className="lc-sr-only">Remover filtro: </span>` : null}${option.nome} <small>(${option.total})</small><//></li>`;
    })}</ul>
    ${options.length > visible.length ? html`<button type="button" className="lc-link-button" onClick=${() => setAll(true)}>Mostrar mais<span className="lc-sr-only"> em ${title}</span></button>` : null}
  </section>`;
}

function FilterSwitch({ label, field, total, filters }) {
  const active = filters[field];
  if (!total && !active) return null;
  return html`<button type="button" className="lc-filter-switch" role="switch" aria-checked=${active}
    onClick=${() => navigate(catalogUrl(filters, { [field]: !active }))}><span>${label} <small>(${total || 0})</small></span><i aria-hidden="true"></i></button>`;
}

function PriceFilter({ filters }) {
  const [min, setMin] = useState(filters.precoMin);
  const [max, setMax] = useState(filters.precoMax);
  return html`<form className="lc-filter-group" aria-label="Filtrar por preço" onSubmit=${event => {
      event.preventDefault();
      const swap = min && max && Number(min) > Number(max);
      navigate(catalogUrl(filters, { precoMin: swap ? max : min, precoMax: swap ? min : max }));
    }}><h3>Preço</h3>
    <div className="lc-filter-prices">
      <input type="number" min="0" step="0.01" inputMode="decimal" aria-label="Preço mínimo" placeholder="Mínimo" value=${min} onChange=${event => setMin(event.target.value)} />
      <input type="number" min="0" step="0.01" inputMode="decimal" aria-label="Preço máximo" placeholder="Máximo" value=${max} onChange=${event => setMax(event.target.value)} />
      <button type="submit" className="lc-btn lc-btn-ghost" aria-label="Aplicar preço">Ir</button>
    </div>
  </form>`;
}

function CatalogFilters({ route, facets, filters, count }) {
  const [expanded, setExpanded] = useState(false);
  useEffect(() => { setExpanded(false); }, [route]);
  return html`<aside className="lc-catalog-filters" data-expanded=${expanded}>
    <button type="button" className="lc-btn lc-btn-ghost lc-filter-toggle" aria-expanded=${expanded}
      aria-controls="catalog-filters" onClick=${() => setExpanded(!expanded)}>Filtros${count ? ` (${count})` : ""}</button>
    <div id="catalog-filters" className="lc-filter-card" role="group" aria-label="Filtrar catálogo">
      <${FilterSwitch} label="Frete grátis" field="freteGratis" total=${facets.freteGratis} filters=${filters} />
      <${FilterSwitch} label="Desconto no Pix" field="pix" total=${facets.pix} filters=${filters} />
      <${FilterGroup} title="Categorias" field="categoriaId" options=${facets.categorias} filters=${filters} />
      <${FilterGroup} title="Marca" field="marca" options=${facets.marcas} filters=${filters} />
      <${PriceFilter} key=${`${filters.precoMin}-${filters.precoMax}`} filters=${filters} />
      <${FilterGroup} title="Avaliação" field="nota" options=${facets.notas} filters=${filters} />
      <${FilterGroup} title="Cor" field="cor" options=${facets.cores} filters=${filters} />
      <${FilterGroup} title="Tamanho" field="tamanho" options=${facets.tamanhos} filters=${filters} />
      <${FilterGroup} title="Tipo" field="tipo" options=${facets.tipos} filters=${filters} />
    </div>
  </aside>`;
}

/** Filtros ligados, cada um com o seu ×. */
function activeFilters(filters, facets, category) {
  const name = (options, value) => options?.find(option => same(option.valor, value))?.nome || value;
  const { precoMin, precoMax } = filters;
  return [
    filters.categoriaId && ["categoriaId", category?.nome || "Categoria"],
    filters.marca && ["marca", name(facets.marcas, filters.marca)],
    filters.nota && ["nota", `${filters.nota} estrelas ou mais`],
    filters.cor && ["cor", name(facets.cores, filters.cor)],
    filters.tamanho && ["tamanho", `Tamanho ${name(facets.tamanhos, filters.tamanho)}`],
    filters.tipo && ["tipo", filters.tipo === "DIGITAL" ? "Digital" : "Físico"],
    (precoMin || precoMax) && ["preco", precoMin && precoMax ? `${currency(precoMin)} a ${currency(precoMax)}`
      : precoMin ? `A partir de ${currency(precoMin)}` : `Até ${currency(precoMax)}`],
    filters.freteGratis && ["freteGratis", "Frete grátis"],
    filters.pix && ["pix", "Desconto no Pix"],
  ].filter(Boolean);
}

export function CatalogPage({ route }) {
  const [data, setData] = useState({ categorias: [], produtos: [], filtros: {}, total: 0 });
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(false);
  const filters = useMemo(() => parseCatalogFilters(route), [route]);

  useEffect(() => {
    let active = true;
    const params = new URLSearchParams();
    Object.entries(filters).forEach(([field, value]) => { if (value) params.set(field, value); });
    setLoading(true);
    setError(false);
    getJson(`/api/store/catalog?${params.toString()}`)
      .then(result => { if (active) setData(result); })
      .catch(() => { if (active) setError(true); })
      .finally(() => { if (active) setLoading(false); });
    return () => { active = false; };
  }, [filters]);

  const category = data.categorias.find(item => String(item.id) === filters.categoriaId);
  const title = filters.busca || category?.nome || (filters.pix ? "Ofertas no Pix" : "Catálogo");
  usePageTitle(title);
  const chips = activeFilters(filters, data.filtros, category);
  const clearHref = catalogUrl({ ...EMPTY, busca: filters.busca, ordenacao: filters.ordenacao });
  return html`<main className="lc-page lc-catalog-page">
    <nav className="lc-breadcrumb" aria-label="Onde você está">
      <${AppLink} href="/">Início<//><span>›</span>${category ? html`<${AppLink} href="/catalogo">Catálogo<//><span>›</span><span>${category.nome}</span>` : html`<span>Catálogo</span>`}
    </nav>
    <header className="lc-catalog-heading">
      <div><h1>${title}</h1>
        <p role="status">${loading ? "Atualizando produtos…" : !error && `${data.total} ${data.total === 1 ? "produto encontrado" : "produtos encontrados"}`}</p>
        ${!loading && data.buscaAproximada && data.total ? html`<p className="lc-search-approx">Não achamos "${filters.busca}" exatamente. Veja produtos parecidos.</p>` : null}</div>
      <label className="lc-catalog-sort">Ordenar por
        <select value=${filters.ordenacao} onChange=${event => navigate(catalogUrl(filters, { ordenacao: event.target.value }))}>
          <option value="relevancia">Mais relevantes</option>
          <option value="mais-vendidos">Mais vendidos</option>
          <option value="avaliados">Mais bem avaliados</option>
          <option value="preco-asc">Menor preço</option>
          <option value="preco-desc">Maior preço</option>
          <option value="recentes">Mais recentes</option>
          <option value="nome-desc">Nome Z–A</option>
        </select></label>
    </header>
    ${chips.length ? html`<ul className="lc-filter-chips" aria-label="Filtros aplicados">
      ${chips.map(([field, label]) => html`<li key=${field}><${AppLink} href=${catalogUrl(filters, field === "preco" ? { precoMin: "", precoMax: "" } : { [field]: "" })}>
        <span className="lc-sr-only">Remover filtro: </span>${label}<span aria-hidden="true"> ×</span><//></li>`)}
      <li><${AppLink} href=${clearHref} className="clear">Limpar filtros<//></li></ul>` : null}
    <section className="lc-catalog-shell">
      <${CatalogFilters} route=${route} facets=${data.filtros} filters=${filters} count=${chips.length} />
      <div className="lc-catalog-results" aria-busy=${loading}>
        ${error ? html`<p role="alert" className="lc-form-notice error">Não foi possível carregar os produtos.</p>`
          : !loading && !data.produtos.length ? html`<p className="lc-catalog-empty">${filters.pix ? "Nenhum produto com desconto no Pix para estes filtros agora." : "Nenhum produto encontrado. Ajuste ou limpe os filtros para continuar."}</p>`
          : html`<div className="lc-product-grid">${data.produtos.map(product => html`
              <${ProductCard} key=${product.id} product=${product} />`)}
            </div>`}
        ${!loading && !error && (data.pagina > 0 || data.temProxima) ? html`<nav className="lc-catalog-pagination" aria-label="Páginas do catálogo"><button className="lc-btn lc-btn-ghost" disabled=${data.pagina === 0} onClick=${() => navigate(catalogUrl(filters, { pagina: data.pagina - 1 }))}>Anterior</button><span>Página ${data.pagina + 1}</span><button className="lc-btn lc-btn-ghost" disabled=${!data.temProxima} onClick=${() => navigate(catalogUrl(filters, { pagina: data.pagina + 1 }))}>Próxima</button></nav>` : null}
      </div>
    </section>
  </main>`;
}
