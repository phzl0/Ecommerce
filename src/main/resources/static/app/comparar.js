import { useEffect, useState } from "./vendor/react-bundle.js";
import { AppLink, currency, getJson, html, readStorage, starsOf, usePageTitle } from "./common.js";

/**
 * Comparar produtos: até 4, guardados só no navegador. O botão fica na página do produto, a barra
 * aparece enquanto houver produtos escolhidos e a página /comparar mostra tudo lado a lado.
 */
const KEY = "level-commerce-comparar";
export const COMPARE_LIMIT = 4;
const NO_PHOTO = "/images/sem-foto.png";

let ids = readStorage(KEY, []).filter(Number.isInteger).slice(0, COMPARE_LIMIT);
const listeners = new Set();
const publish = next => {
  ids = next;
  localStorage.setItem(KEY, JSON.stringify(next));
  listeners.forEach(listener => listener(next));
};
addEventListener("storage", event => { if (event.key === KEY) publish(readStorage(KEY, [])); });

function useCompare() {
  const [value, setValue] = useState(ids);
  useEffect(() => { listeners.add(setValue); setValue(ids); return () => { listeners.delete(setValue); }; }, []);
  return value;
}

export function CompareButton({ productId, notify }) {
  const list = useCompare();
  const active = list.includes(productId);
  const toggle = () => {
    if (active) { publish(list.filter(id => id !== productId)); return; }
    if (list.length >= COMPARE_LIMIT) {
      notify("Comparação cheia", `Compare até ${COMPARE_LIMIT} produtos. Remova um para incluir este.`, true);
      return;
    }
    publish([...list, productId]);
  };
  return html`<button type="button" className="lc-compare-toggle" aria-pressed=${active} onClick=${toggle}>
    <span aria-hidden="true">${active ? "✓" : "+"}</span>${active ? "Comparando" : "Comparar"}</button>`;
}

export function CompareBar({ path }) {
  const list = useCompare();
  if (!list.length || /^\/(comparar|checkout|sacola|pagamento)/.test(path)) return null;
  return html`<aside className="lc-compare-bar" aria-label="Comparar produtos">
    <span><strong>${list.length}</strong> de ${COMPARE_LIMIT} produtos para comparar</span>
    <button type="button" className="lc-link-button" onClick=${() => publish([])}>Limpar</button>
    <${AppLink} href="/comparar" className="lc-btn lc-btn-primary">${list.length > 1 ? "Comparar agora" : "Ver comparação"}<//>
  </aside>`;
}

const garantia = p => p.tipo === "DIGITAL" ? "Não se aplica"
  : p.garantiaMeses ? `${p.garantiaMeses} ${p.garantiaMeses === 1 ? "mês" : "meses"} de fábrica + 90 dias legal` : "90 dias (garantia legal)";
const medida = v => v == null ? null : Number(v).toLocaleString("pt-BR", { maximumFractionDigits: 3 });
const dimensoes = p => p.comprimentoCm && p.larguraCm && p.alturaCm
  ? `${medida(p.comprimentoCm)} × ${medida(p.larguraCm)} × ${medida(p.alturaCm)} cm` : null;

/** Linhas fixas e, depois, cada característica da ficha técnica que aparece em algum produto. */
function rows(products) {
  const fixed = [
    ["Preço", p => currency(p.preco)],
    ["No Pix", p => p.precoPix ? currency(p.precoPix) : null],
    ["Avaliação", p => p.totalAvaliacoes ? `${starsOf(p.mediaAvaliacoes)} ${Number(p.mediaAvaliacoes).toLocaleString("pt-BR", { maximumFractionDigits: 1 })} (${p.totalAvaliacoes})` : "Sem avaliações"],
    ["Marca", p => p.marca],
    ["Disponibilidade", p => p.estoque > 0 ? "Em estoque" : "Indisponível"],
    ["Tipo", p => p.tipo === "DIGITAL" ? "Produto digital" : "Produto físico"],
    ["Garantia", garantia],
    ["Peso", p => p.pesoKg ? `${medida(p.pesoKg)} kg` : null],
    ["Dimensões", dimensoes],
  ];
  const names = [];
  products.forEach(p => (p.fichaTecnica || []).forEach(c => { if (!names.includes(c.nome)) names.push(c.nome); }));
  return [...fixed, ...names.map(name => [name, p => (p.fichaTecnica || []).find(c => c.nome === name)?.valor])];
}

export function ComparePage({ onAddToCart }) {
  const list = useCompare();
  const [products, setProducts] = useState(null);
  const [onlyDiff, setOnlyDiff] = useState(false);
  usePageTitle("Comparar produtos");

  useEffect(() => {
    let active = true;
    Promise.all(list.map(id => getJson(`/api/store/products/${id}`).catch(() => null))).then(found => {
      if (!active) return;
      const ok = found.filter(Boolean);
      if (ok.length !== list.length) publish(ok.map(p => p.id));
      setProducts(ok);
    });
    return () => { active = false; };
  }, [list.join(",")]);

  if (products === null) return html`<main className="lc-page"><p role="status">Carregando comparação…</p></main>`;
  const table = rows(products).map(([label, value]) => {
    const values = products.map(p => value(p) ?? "—");
    return { label, values, differs: new Set(values).size > 1 };
  }).filter(row => row.values.some(v => v !== "—") && (!onlyDiff || row.differs));

  return html`<main className="lc-page lc-compare-page">
    <header className="lc-compare-head"><h1>Comparar produtos</h1>
      ${products.length > 1 ? html`<label className="lc-compare-only"><input type="checkbox" checked=${onlyDiff}
        onChange=${event => setOnlyDiff(event.target.checked)} /> Mostrar só as diferenças</label>` : null}</header>
    ${!products.length ? html`<section className="lc-compare-empty"><p>Nenhum produto para comparar.</p>
        <p>Na página de um produto, toque em <strong>Comparar</strong>. Dá para comparar até ${COMPARE_LIMIT} produtos.</p>
        <${AppLink} href="/catalogo" className="lc-btn lc-btn-primary">Ver produtos<//></section>`
      : html`<div className="lc-compare-scroll" tabIndex="0" aria-label="Tabela de comparação; role para os lados no celular">
        <table className="lc-compare-table">
          <caption className="lc-sr-only">Comparação de ${products.length} produtos</caption>
          <thead><tr><td></td>${products.map(p => html`<th key=${p.id} scope="col">
            <button type="button" className="lc-compare-remove" aria-label=${`Tirar da comparação: ${p.nome}`}
              onClick=${() => publish(list.filter(id => id !== p.id))}>×</button>
            <img src=${p.imagemUrl || NO_PHOTO} alt="" loading="lazy" />
            <${AppLink} href=${`/produto/${p.id}`}>${p.nome}${p.opcao ? ` · ${p.opcao}` : ""}<//>
            <button type="button" className="lc-btn lc-btn-soft" disabled=${!(p.estoque > 0)}
              onClick=${() => onAddToCart({ ...p, nome: p.nome + (p.opcao ? ` · ${p.opcao}` : "") }, 1)}>Adicionar ao carrinho</button>
          </th>`)}</tr></thead>
          <tbody>${table.map(row => html`<tr key=${row.label} className=${row.differs && products.length > 1 ? "lc-compare-differs" : ""}>
            <th scope="row">${row.label}</th>${row.values.map((v, i) => html`<td key=${products[i].id}>${v}</td>`)}</tr>`)}</tbody>
        </table></div>`}
    ${products.length && products.length < COMPARE_LIMIT ? html`<p className="lc-compare-more">Quer incluir outro?
      <${AppLink} href="/catalogo">Escolha mais um produto<//> e toque em Comparar.</p>` : null}
  </main>`;
}
