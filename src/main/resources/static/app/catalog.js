import { useEffect, useMemo, useState } from "./vendor/react-bundle.js";
import { AppLink, ProductCard, getJson, html, navigate, parseRoute } from "./common.js";

export function parseCatalogFilters(route) {
  const { params } = parseRoute(route);
  return {
    busca: params.get("busca") || "",
    cor: params.get("cor") || "", tamanho: params.get("tamanho") || "", tipo: params.get("tipo") || "", pagina: Number(params.get("pagina")) || 0,
    categoriaId: params.get("categoriaId") || "", marca: params.get("marca") || "",
    freteGratis: params.get("freteGratis") === "true", pix: params.get("pix") === "true",
    precoMin: params.get("precoMin") || "",
    precoMax: params.get("precoMax") || "",
    ordenacao: params.get("ordenacao") || "relevancia",
  };
}

export function CatalogFilters({ categories, brands, initialFilters, onApply }) {
  const [filters, setFilters] = useState(initialFilters);
  const [expanded, setExpanded] = useState(false);
  const change = (field, value) => setFilters(current => ({ ...current, [field]: value }));
  const activeCount = [initialFilters.busca, initialFilters.categoriaId, initialFilters.precoMin,
    initialFilters.precoMax, initialFilters.cor, initialFilters.tamanho, initialFilters.tipo, initialFilters.marca, initialFilters.freteGratis, initialFilters.pix].filter(Boolean).length;

  return html`<aside className="lc-catalog-filters" data-expanded=${expanded}>
    <button type="button" className="lc-btn lc-btn-ghost lc-filter-toggle" aria-expanded=${expanded}
      aria-controls="catalog-filters" onClick=${() => setExpanded(!expanded)}>
      Filtros${activeCount ? ` (${activeCount})` : ""}
    </button>
    <form id="catalog-filters" className="lc-filter-card" aria-label="Filtrar catálogo" onSubmit=${event => {
      event.preventDefault();
      onApply({ ...filters, pagina: 0 });
      setExpanded(false);
    }}>
      <h2>Filtros</h2>
      <label>Busca
        <input value=${filters.busca} onChange=${event => change("busca", event.target.value)}
          placeholder="Nome do produto" />
      </label>
      <label>Categoria
        <select value=${filters.categoriaId} onChange=${event => change("categoriaId", event.target.value)}>
          <option value="">Todas</option>
          ${categories.map(category => html`<option key=${category.id} value=${category.id}>${category.nome}</option>`)}
        </select>
      </label>
      <label>Marca
        <select value=${filters.marca} onChange=${event => change("marca", event.target.value)}>
          <option value="">Todas</option>
          ${[...new Set([...brands, filters.marca])].filter(Boolean).map(brand => html`<option key=${brand} value=${brand}>${brand}</option>`)}
        </select>
      </label>
      <label className="lc-filter-check"><input type="checkbox" checked=${filters.freteGratis} onChange=${event => change("freteGratis", event.target.checked)} />Frete grátis</label>
      <label className="lc-filter-check"><input type="checkbox" checked=${filters.pix} onChange=${event => change("pix", event.target.checked)} />Desconto no Pix</label>
      <div className="lc-filter-prices">
        <label>Preço mínimo
          <input type="number" min="0" step="0.01" value=${filters.precoMin}
            onChange=${event => change("precoMin", event.target.value)} />
        </label>
        <label>Preço máximo
          <input type="number" min="0" step="0.01" value=${filters.precoMax}
            onChange=${event => change("precoMax", event.target.value)} />
        </label>
      </div>
      <label>Cor<input value=${filters.cor} onChange=${e => change("cor", e.target.value)} placeholder="Ex.: Preto" /></label>
      <label>Tamanho<input value=${filters.tamanho} onChange=${e => change("tamanho", e.target.value)} placeholder="Ex.: M" /></label>
      <label>Tipo<select value=${filters.tipo} onChange=${e => change("tipo", e.target.value)}><option value="">Todos</option><option value="FISICO">Físico</option><option value="DIGITAL">Digital</option></select></label>
      <div className="lc-filter-actions">
        <button type="submit" className="lc-btn lc-btn-primary">Aplicar filtros</button>
        <button type="button" className="lc-btn lc-btn-ghost" onClick=${() => {
          const empty = { ...parseCatalogFilters("/catalogo"), ordenacao: initialFilters.ordenacao };
          setFilters(empty);
          onApply(empty);
          setExpanded(false);
        }}>Limpar</button>
      </div>
    </form>
  </aside>`;
}

export function CatalogPage({ route }) {
  const [data, setData] = useState({ categorias: [], produtos: [], marcas: [], total: 0 });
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

  const updateFilters = (nextFilters) => {
    const params = new URLSearchParams();
    Object.entries(nextFilters).forEach(([field, value]) => {
      if (value && !(field === "ordenacao" && value === "relevancia")) params.set(field, value);
    });
    navigate(`/catalogo${params.size ? `?${params}` : ""}`);
  };

  const category = data.categorias.find(item => String(item.id) === filters.categoriaId);
  return html`<main className="lc-page lc-catalog-page">
    <nav className="lc-breadcrumb" aria-label="Onde você está">
      <${AppLink} href="/">Início<//><span>›</span>${category ? html`<${AppLink} href="/catalogo">Catálogo<//><span>›</span><span>${category.nome}</span>` : html`<span>Catálogo</span>`}
    </nav>
    <header className="lc-catalog-heading">
      <div><h1>${filters.busca || category?.nome || (filters.pix ? "Ofertas no Pix" : "Catálogo")}</h1>
        <p role="status">${loading ? "Atualizando produtos…" : !error && `${data.total} ${data.total === 1 ? "produto encontrado" : "produtos encontrados"}`}</p>
        ${!loading && data.buscaAproximada && data.total ? html`<p className="lc-search-approx">Não achamos "${filters.busca}" exatamente. Veja produtos parecidos.</p>` : null}</div>
      <label className="lc-catalog-sort">Ordenar por
        <select value=${filters.ordenacao} onChange=${event => updateFilters({ ...filters, ordenacao: event.target.value, pagina: 0 })}>
          <option value="relevancia">Mais relevantes</option>
          <option value="preco-asc">Menor preço</option>
          <option value="preco-desc">Maior preço</option>
          <option value="recentes">Mais recentes</option>
          <option value="nome-desc">Nome Z–A</option>
        </select></label>
    </header>
    <section className="lc-catalog-shell">
      <${CatalogFilters} key=${route} categories=${data.categorias} brands=${data.marcas} initialFilters=${filters} onApply=${updateFilters} />
      <div className="lc-catalog-results" aria-busy=${loading}>
        ${error ? html`<p role="alert" className="lc-form-notice error">Não foi possível carregar os produtos.</p>`
          : !loading && !data.produtos.length ? html`<p className="lc-catalog-empty">${filters.pix ? "Nenhum produto com desconto no Pix para estes filtros agora." : "Nenhum produto encontrado. Ajuste ou limpe os filtros para continuar."}</p>`
          : html`<div className="lc-product-grid">${data.produtos.map(product => html`
              <${ProductCard} key=${product.id} product=${product} />`)}
            </div>`}
        ${!loading && !error && (data.pagina > 0 || data.temProxima) ? html`<nav className="lc-catalog-pagination" aria-label="Páginas do catálogo"><button className="lc-btn lc-btn-ghost" disabled=${data.pagina === 0} onClick=${() => updateFilters({...filters, pagina: data.pagina - 1})}>Anterior</button><span>Página ${data.pagina + 1}</span><button className="lc-btn lc-btn-ghost" disabled=${!data.temProxima} onClick=${() => updateFilters({...filters, pagina: data.pagina + 1})}>Próxima</button></nav>` : null}
      </div>
    </section>
  </main>`;
}
