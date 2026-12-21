import { useEffect, useState } from "./vendor/react-bundle.js";
import { getJson, html, readStorage } from "./common.js";
import { ProductShelf } from "./home.js";

// Fica só neste navegador; sair da conta apaga (ver sacola.js). Etapa D4: guarda também quando foi visto,
// para a página "Histórico" (/conta/historico), e pode ser pausado. Aceita a lista antiga, só com números.
export const VIEWED_KEY = "level-commerce-viewed";
export const PAUSA_KEY = "level-commerce-viewed-pausa";
const LIMITE = 60;

export function lerHistorico() {
  const itens = readStorage(VIEWED_KEY, []);
  if (!Array.isArray(itens)) return [];
  return itens.map(item => Number.isInteger(item) ? { id: item, em: null } : item)
    .filter(item => item && Number.isInteger(item.id) && (item.em === null || typeof item.em === "string"));
}
const viewed = () => lerHistorico().map(item => item.id);
const gravar = itens => { try { localStorage.setItem(VIEWED_KEY, JSON.stringify(itens.slice(0, LIMITE))); } catch {} };

export const historicoPausado = () => readStorage(PAUSA_KEY, false) === true;
export function pausarHistorico(pausar) {
  try { pausar ? localStorage.setItem(PAUSA_KEY, "true") : localStorage.removeItem(PAUSA_KEY); } catch {}
}
export const removerDoHistorico = id => gravar(lerHistorico().filter(item => item.id !== id));
export const limparHistorico = () => gravar([]);

export function rememberViewed(id) {
  if (historicoPausado()) return;
  gravar([{ id, em: new Date().toISOString() }, ...lerHistorico().filter(item => item.id !== id)]);
}

export function RecentlyViewed({ except }) {
  const [products, setProducts] = useState([]);
  useEffect(() => {
    let active = true;
    const ids = viewed().filter(id => id !== except).slice(0, 12);
    setProducts([]);
    if (ids.length) getJson(`/api/store/products?ids=${ids.join()}`).then(data => { if (active) setProducts(data); }).catch(() => {});
    return () => { active = false; };
  }, [except]);
  return html`<${ProductShelf} title="Vistos recentemente" products=${products} />`;
}
