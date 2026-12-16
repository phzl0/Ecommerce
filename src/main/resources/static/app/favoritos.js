import { useEffect, useState } from "./vendor/react-bundle.js";
import { Icon } from "./experience.js";
import { DiscountAlert } from "./avisos.js";
import { AppLink, ProductCard, buildLoginUrl, deleteJson, getJson, html, putJson, requireLogin } from "./common.js";

// Estado único dos favoritos: o coração do card, o da página do produto e a lista ficam iguais.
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

export function FavoriteButton({ id, name, label }) {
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
    } catch (error) {
      mark(active);
      if (error.code === "AUTH_REQUIRED") requireLogin();
      else window.dispatchEvent(new CustomEvent("level-notice", { detail: { title: "Não foi possível atualizar os favoritos", text: error.message, error: true } }));
    } finally { setBusy(false); }
  }
  return html`<button type="button" className=${`lc-favorite ${label ? "with-label" : ""}`} aria-pressed=${active} disabled=${busy}
    aria-label=${`${active ? "Remover dos favoritos" : "Adicionar aos favoritos"}: ${name}`} onClick=${toggle}>
    <${Icon} name="heart" />${label ? html`<span>${active ? "Salvo nos favoritos" : "Salvar nos favoritos"}</span>` : null}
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
    <nav className="lc-breadcrumb" aria-label="Onde você está"><${AppLink} href="/conta">Minha conta<//><span>›</span><span>Favoritos</span></nav>
    <header className="lc-store-heading"><h1>Favoritos</h1>
      ${products ? html`<p role="status">${visible.length === 1 ? "1 produto guardado" : `${visible.length} produtos guardados`}</p>` : null}</header>
    <${DiscountAlert} auth=${auth} />
    ${error ? html`<p role="alert" className="lc-form-notice error">Não foi possível carregar seus favoritos.</p>`
      : !products ? html`<p role="status">Carregando favoritos…</p>`
      : visible.length ? html`<div className="lc-product-grid">${visible.map(product => html`<${ProductCard} key=${product.id} product=${product} />`)}</div>`
      : html`<div className="lc-empty-state"><p>Toque no coração de um produto para guardá-lo aqui e ver depois.</p>
        <${AppLink} href="/catalogo" className="lc-btn lc-btn-primary">Ver catálogo<//></div>`}
  </main>`;
}
