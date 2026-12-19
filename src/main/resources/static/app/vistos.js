import { useEffect, useState } from "./vendor/react-bundle.js";
import { getJson, html, readStorage } from "./common.js";
import { ProductShelf } from "./home.js";

// Fica só neste navegador; sair da conta apaga (ver sacola.js).
export const VIEWED_KEY = "level-commerce-viewed";
const viewed = () => { const ids = readStorage(VIEWED_KEY, []); return Array.isArray(ids) ? ids.filter(Number.isInteger) : []; };

export function rememberViewed(id) {
  try { localStorage.setItem(VIEWED_KEY, JSON.stringify([id, ...viewed().filter(item => item !== id)].slice(0, 12))); } catch {}
}

export function RecentlyViewed({ except }) {
  const [products, setProducts] = useState([]);
  useEffect(() => {
    let active = true;
    const ids = viewed().filter(id => id !== except);
    setProducts([]);
    if (ids.length) getJson(`/api/store/products?ids=${ids.join()}`).then(data => { if (active) setProducts(data); }).catch(() => {});
    return () => { active = false; };
  }, [except]);
  return html`<${ProductShelf} title="Vistos recentemente" products=${products} />`;
}
