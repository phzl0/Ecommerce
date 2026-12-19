import { useEffect, useRef, useState } from "./vendor/react-bundle.js";
import { Icon } from "./experience.js";
import { currency, getJson, html, navigate, parseRoute } from "./common.js";

/** Campo de busca do topo, com sugestões enquanto digita (setas e Enter também funcionam). */
export function SearchBox({ onSearch, route }) {
  const [text, setText] = useState(() => parseRoute(location.pathname + location.search).params.get("busca") || "");
  const [options, setOptions] = useState([]);
  const [open, setOpen] = useState(false);
  const [active, setActive] = useState(-1);
  const box = useRef(null);
  const typed = useRef(false);

  useEffect(() => { setOpen(false); typed.current = false; }, [route]);
  useEffect(() => {
    if (!typed.current || text.trim().length < 2) { setOptions([]); return; }
    let current = true;
    const timer = setTimeout(() => {
      getJson(`/api/store/suggest?q=${encodeURIComponent(text.trim())}`).then(data => {
        if (!current || !typed.current) return;
        setOptions([
          ...data.categorias.map(category => ({ key: `c${category.id}`, href: `/catalogo?categoriaId=${category.id}`, label: category.nome, note: "Categoria" })),
          ...data.produtos.map(product => ({ key: `p${product.id}`, href: `/produto/${product.id}`, label: product.nome, note: currency(product.preco), image: product.imagemUrl || "/images/sem-foto.png" })),
        ]);
        setActive(-1);
        setOpen(true);
      }).catch(() => { if (current) setOptions([]); });
    }, 200);
    return () => { current = false; clearTimeout(timer); };
  }, [text]);
  useEffect(() => {
    const onOutside = event => { if (!box.current?.contains(event.target)) setOpen(false); };
    document.addEventListener("pointerdown", onOutside);
    return () => document.removeEventListener("pointerdown", onOutside);
  }, []);

  const visible = open && options.length > 0;
  const choose = option => { typed.current = false; setOpen(false); navigate(option.href); };
  function onKeyDown(event) {
    if (event.key === "Escape") { if (visible) event.preventDefault(); setOpen(false); return; } // sem isto o Esc também apagaria o texto
    if (!visible || !["ArrowDown", "ArrowUp"].includes(event.key)) return;
    event.preventDefault();
    const step = event.key === "ArrowDown" ? 1 : -1;
    setActive(index => (index + step + options.length + 1 + 1) % (options.length + 1) - 1);
  }
  return html`<form className="lc-search" role="search" ref=${box}
      onBlur=${event => { if (!event.currentTarget.contains(event.relatedTarget)) setOpen(false); }}
      onSubmit=${event => {
        event.preventDefault();
        if (visible && options[active]) { choose(options[active]); return; }
        typed.current = false;
        setOpen(false);
        onSearch(text.trim());
      }}>
    <input type="search" role="combobox" aria-label="Buscar produtos" autoComplete="off" maxLength="100" value=${text}
      aria-expanded=${visible} aria-controls="search-options" aria-autocomplete="list"
      aria-activedescendant=${visible && active >= 0 ? `search-option-${active}` : undefined}
      onChange=${event => { typed.current = true; setText(event.target.value); }} onKeyDown=${onKeyDown}
      onFocus=${() => setOpen(true)} placeholder="Buscar produtos, marcas e muito mais…" />
    <button type="submit" aria-label="Buscar"><${Icon} name="search" /></button>
    <ul id="search-options" className="lc-search-options" role="listbox" aria-label="Sugestões" hidden=${!visible}>
      ${options.map((option, index) => html`<li key=${option.key} id=${`search-option-${index}`} role="option" aria-selected=${index === active}
        onPointerDown=${event => event.preventDefault()} onClick=${() => choose(option)}>
        ${option.image ? html`<img src=${option.image} alt="" loading="lazy" decoding="async" />` : html`<${Icon} name="tag" />`}<span>${option.label}</span><small>${option.note}</small></li>`)}
    </ul>
  </form>`;
}
