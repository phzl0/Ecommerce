import { useEffect, useRef, useState } from "./vendor/react-bundle.js";
import { getJson, postJson, putJson, readStorage } from "./common.js";

const CART_KEY = "level-commerce-cart";
/** {id, dirty}: de qual conta é a sacola deste navegador e se falta enviar alguma mudança. */
const OWNER_KEY = "level-commerce-cart-owner";

export function cartItem(product, quantity) {
  return { id: product.id, nome: product.nome, preco: product.preco, imagemUrl: product.imagemUrl, quantity };
}

const payload = items => items.map(({ id, quantity, salvo }) => ({ id, quantity, salvo: Boolean(salvo) }));

/**
 * Sacola do visitante fica no navegador. Ao entrar, ela se junta à da conta, que passa a valer em
 * todos os aparelhos; cada mudança é enviada na hora e, se falhar, é reenviada na próxima abertura.
 */
export function useCart(auth) {
  const [items, setItems] = useState(() => readStorage(CART_KEY, []));
  const current = useRef(items);
  const version = useRef(0);
  const account = useRef(null);
  const busy = useRef(false);
  const again = useRef(false);

  const store = next => {
    current.current = next;
    localStorage.setItem(CART_KEY, JSON.stringify(next));
    setItems(next);
  };
  const setOwner = (id, dirty) => localStorage.setItem(OWNER_KEY, JSON.stringify({ id, dirty }));

  const sync = async () => {
    if (busy.current) { again.current = true; return; }
    busy.current = true;
    try {
      do {
        again.current = false;
        const id = account.current, seen = version.current, owner = readStorage(OWNER_KEY, null);
        if (id === null) break;
        if (owner?.id === id && owner.dirty) {
          await putJson("/api/account/cart", payload(current.current), { keepalive: true });
          if (version.current === seen && account.current === id) setOwner(id, false);
          else again.current = true;
          continue;
        }
        const list = owner?.id === id ? await getJson("/api/account/cart")
          : await postJson("/api/account/cart/merge", owner ? [] : payload(current.current));
        if (account.current !== id) break;
        if (version.current === seen) { store(list); setOwner(id, false); }
        else again.current = true;
      } while (again.current);
    } catch {
      // Sem conexão: a sacola continua neste navegador e sincroniza na próxima vez.
    } finally { busy.current = false; }
  };

  const change = update => {
    store(update(current.current));
    version.current += 1;
    if (account.current === null) return;
    if (readStorage(OWNER_KEY, null)?.id === account.current) setOwner(account.current, true);
    sync();
  };

  useEffect(() => {
    if (!auth.ready || auth.failed) return;
    account.current = auth.authenticated ? auth.id : null;
    if (auth.authenticated) { sync(); return; }
    // Saiu da conta: a sacola fica guardada nela, não no navegador.
    if (readStorage(OWNER_KEY, null)) { localStorage.removeItem(OWNER_KEY); localStorage.removeItem("level-commerce-viewed"); store([]); }
  }, [auth.ready, auth.failed, auth.authenticated, auth.id]);

  useEffect(() => {
    const onVisible = () => { if (document.visibilityState === "visible" && account.current !== null) sync(); };
    document.addEventListener("visibilitychange", onVisible);
    return () => document.removeEventListener("visibilitychange", onVisible);
  }, []);

  const active = items.filter(item => !item.salvo);
  const mark = (id, salvo) => change(list => list.map(item => item.id === id ? { ...item, salvo } : item));
  return {
    items: active,
    saved: items.filter(item => item.salvo),
    totalItems: active.reduce((sum, item) => sum + item.quantity, 0),
    addItem: (product, quantity = 1) => change(list => list.some(item => item.id === product.id)
      ? list.map(item => item.id === product.id ? { ...item, salvo: false, quantity: item.salvo ? quantity : item.quantity + quantity } : item)
      : [...list, cartItem(product, quantity)]),
    updateQuantity: (id, quantity) => change(list => quantity <= 0 ? list.filter(item => item.id !== id)
      : list.map(item => item.id === id ? { ...item, quantity } : item)),
    saveForLater: id => mark(id, true),
    moveToCart: id => mark(id, false),
    /** Tira da lista e devolve como desfazer. */
    removeItem: id => {
      const index = current.current.findIndex(item => item.id === id), item = current.current[index];
      change(list => list.filter(entry => entry.id !== id));
      return () => change(list => !item || list.some(entry => entry.id === id) ? list : [...list.slice(0, index), item, ...list.slice(index)]);
    },
    clearCart: () => change(list => list.filter(item => item.salvo)),
  };
}
