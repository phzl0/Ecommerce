import { useEffect, useState } from "./vendor/react-bundle.js";
import { Icon } from "./experience.js";
import { DiscountAlert } from "./avisos.js";
import { AppLink, Price, ProductCard, buildLoginUrl, deleteJson, getJson, html, putJson, requireLogin } from "./common.js";
import { useMenuQueFecha } from "./cabecalho.js";

// Estado único dos favoritos: o coração da página do produto e a lista ficam iguais.
let state = { account: null, ids: new Set() };
const listeners = new Set();
const publish = next => { state = next; listeners.forEach(listener => listener(next)); };

export function loadFavorites(auth) {
  if (!auth.ready) return;
  if (!auth.authenticated) { publish({ account: null, ids: new Set() }); return; }
  getJson("/api/account/favorites/ids")
    .then(ids => publish({ account: auth.id, ids: new Set(ids) }))
    .catch(() => publish({ account: auth.id, ids: new Set() }));
}

function useFavorites() {
  const [value, setValue] = useState(state);
  useEffect(() => {
    listeners.add(setValue);
    setValue(state);
    return () => { listeners.delete(setValue); };
  }, []);
  return value;
}

export function FavoriteButton({ id, name, text }) {
  const { account, ids } = useFavorites();
  const [busy, setBusy] = useState(false);
  const active = ids.has(id);
  const mark = on => {
    const next = new Set(state.ids);
    if (on) next.add(id); else next.delete(id);
    publish({ ...state, ids: next });
  };
  async function toggle() {
    if (account === null) { requireLogin(); return; }
    setBusy(true);
    mark(!active);
    try {
      await (active ? deleteJson : putJson)(`/api/account/favorites/${id}`, {});
      // Favoritar pode cumprir uma missão: atualiza a barra de XP e os avisos.
      if (!active) window.dispatchEvent(new Event("level-pass-action"));
    } catch (error) {
      mark(active);
      if (error.code === "AUTH_REQUIRED") requireLogin();
      else window.dispatchEvent(new CustomEvent("level-notice", { detail: { title: "Não foi possível atualizar os favoritos", text: error.message, error: true } }));
    } finally { setBusy(false); }
  }
  return html`<button type="button" className=${`lc-favorite ${text ? "with-label" : ""}`} aria-pressed=${active} disabled=${busy}
    aria-label=${`${active ? "Remover dos favoritos" : "Adicionar aos favoritos"}: ${name}`} onClick=${toggle}>
    ${text || html`<${Icon} name="heart" />`}
  </button>`;
}

export function FavoritesPage({ auth }) {
  const { ids } = useFavorites();
  const [products, setProducts] = useState(null);
  const [error, setError] = useState(false);
  useEffect(() => {
    if (!auth.authenticated) return;
    let active = true;
    getJson("/api/account/favorites").then(data => { if (active) setProducts(data); })
      .catch(() => { if (active) setError(true); });
    return () => { active = false; };
  }, [auth.authenticated, auth.id]);
  if (auth.ready && !auth.authenticated) return html`<main className="lc-page"><h1>Favoritos</h1><div className="lc-empty-state">
    <p>Entre na sua conta para guardar produtos e ver depois em qualquer aparelho.</p>
    <${AppLink} href=${buildLoginUrl("/conta/favoritos")} className="lc-btn lc-btn-primary">Entrar<//></div></main>`;
  const visible = (products || []).filter(product => ids.has(product.id));
  return html`<main className="lc-page lc-favorites-page">
    <header className="lc-store-heading"><h1>Favoritos</h1>
      ${products ? html`<p role="status">${visible.length === 1 ? "1 produto guardado" : `${visible.length} produtos guardados`}</p>` : null}</header>
    <${DiscountAlert} auth=${auth} />
    ${error ? html`<p role="alert" className="lc-form-notice error">Não foi possível carregar seus favoritos.</p>`
      : !products ? html`<p role="status">Carregando favoritos…</p>`
      : visible.length ? html`<div className="lc-product-grid">${visible.map(product => html`<div key=${product.id} className="lc-favorite-item"><${ProductCard} product=${product} />
        <${FavoriteButton} id=${product.id} name=${product.nome} text="Remover" /></div>`)}</div>`
      : html`<div className="lc-empty-state"><p>Abra um produto e toque no coração para guardá-lo aqui e ver depois.</p>
        <${AppLink} href="/catalogo" className="lc-btn lc-btn-primary">Ver catálogo<//></div>`}
  </main>`;
}

/** Menu "Favoritos" do cabeçalho (padrão Mercado Livre): lista rolável com foto, nome, preço e "Excluir"; busca só ao abrir. */
export function FavoritesMenu({ route }) {
  const { ids } = useFavorites();
  const menu = useMenuQueFecha(route);
  const [products, setProducts] = useState(null);
  const [error, setError] = useState(false);
  const abrir = event => {
    if (!event.currentTarget.open) return;
    setError(false);
    getJson("/api/account/favorites").then(setProducts).catch(() => setError(true));
  };
  async function excluir(id) {
    const next = new Set(state.ids);
    next.delete(id);
    publish({ ...state, ids: next });
    try { await deleteJson(`/api/account/favorites/${id}`, {}); } catch {
      publish({ ...state, ids: new Set([...state.ids, id]) });
      window.dispatchEvent(new CustomEvent("level-notice", { detail: { title: "Não foi possível excluir o favorito", error: true } }));
    }
  }
  const visible = (products || []).filter(product => ids.has(product.id));
  return html`<details className="lc-nav-popover lc-menu-favoritos" ref=${menu.ref} onKeyDown=${menu.onKeyDown} onToggle=${abrir}>
    <summary>Favoritos<${Icon} name="down" /></summary>
    <div className="lc-popover-panel lc-favoritos-painel" onClick=${menu.onClick}>
      <h2>Favoritos</h2>
      <div className="lc-favoritos-lista">
        ${error ? html`<p role="alert">Não foi possível carregar seus favoritos.</p>`
          : !products ? html`<p role="status">Carregando…</p>`
          : !visible.length ? html`<p>Você ainda não tem favoritos. Toque no coração de um produto para guardá-lo aqui.</p>`
          : html`<ul>${visible.map(product => html`<li key=${product.id}>
              <${AppLink} href=${`/produto/${product.id}`} className="lc-favoritos-foto"><img src=${product.imagemUrl} alt="" loading="lazy" decoding="async" /><//>
              <div>
                <${AppLink} href=${`/produto/${product.id}`}>${product.nome}<//>
                <${Price} product=${product} className="lc-favoritos-preco" />
                ${product.freteGratis ? html`<small className="lc-favoritos-frete">Frete grátis</small>` : null}
                <button type="button" onClick=${() => excluir(product.id)} aria-label=${`Excluir dos favoritos: ${product.nome}`}>Excluir</button>
              </div></li>`)}</ul>`}
      </div>
      <${AppLink} href="/conta/favoritos" className="lc-favoritos-todos">Ver todos os favoritos<//>
    </div>
  </details>`;
}
