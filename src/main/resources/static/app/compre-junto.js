import { useState } from "./vendor/react-bundle.js";
import { Icon } from "./experience.js";
import { AppLink, currency, html } from "./common.js";

const NO_PHOTO = "/images/sem-foto.png";

/**
 * Compre junto: este produto e as sugestões do admin, com o preço que vale quando levados juntos.
 * O valor final é sempre recalculado no servidor (carrinho e pedido); aqui é só a vitrine.
 */
export function BuyTogether({ product, chosen, onAdd, notify }) {
  const combo = product.compreJunto;
  const [picked, setPicked] = useState(() => new Set(combo?.itens.map(item => item.id) || []));
  if (!combo || !(product.estoque > 0)) return null;
  const extras = combo.itens.filter(item => picked.has(item.id));
  const total = Number(product.preco) + extras.reduce((sum, item) => sum + Number(item.precoCombo), 0);
  const saving = extras.reduce((sum, item) => sum + Number(item.preco) - Number(item.precoCombo), 0);
  const toggle = id => { const next = new Set(picked); if (next.has(id)) next.delete(id); else next.add(id); setPicked(next); };
  const addAll = () => {
    const added = [chosen, ...extras.map(item => ({ ...item, nome: item.nome + (item.opcao ? ` · ${item.opcao}` : "") }))]
      .filter(item => onAdd(item, 1, true)).length;
    if (added) notify(added > 1 ? `${added} produtos adicionados ao carrinho` : "Adicionado ao carrinho",
      saving > 0 && extras.length ? `O desconto do compre junto aparece no carrinho.` : chosen.nome, false, "cart", "/sacola");
  };
  const name = item => item.nome + (item.opcao ? ` · ${item.opcao}` : "");
  return html`<section className="lc-buy-together" aria-labelledby="compre-junto-titulo">
    <h2 id="compre-junto-titulo">Compre junto</h2>
    <div className="lc-buy-together-body">
      <ol className="lc-buy-together-items">
        <li><img src=${product.imagemUrl || NO_PHOTO} alt="" loading="lazy" /><div><span>Este produto</span>
          <strong>${chosen.nome}</strong><b>${currency(product.preco)}</b></div></li>
        ${combo.itens.map(item => html`<li key=${item.id} className=${picked.has(item.id) ? "" : "lc-off"}>
          <span className="lc-buy-together-plus" aria-hidden="true">+</span>
          <label><input type="checkbox" checked=${picked.has(item.id)} onChange=${() => toggle(item.id)}
            aria-label=${`Levar junto: ${name(item)}`} />
            <img src=${item.imagemUrl || NO_PHOTO} alt="" loading="lazy" /></label>
          <div><${AppLink} href=${`/produto/${item.id}`}>${name(item)}<//>
            <s>${currency(item.preco)}</s><b>${currency(item.precoCombo)}</b>
            <small>${combo.desconto}% OFF levando junto</small></div></li>`)}
      </ol>
      <div className="lc-buy-together-total">
        <p>${extras.length ? `Preço dos ${extras.length + 1} juntos` : "Preço"}<strong>${currency(total)}</strong></p>
        ${saving > 0 ? html`<p className="lc-buy-together-saving">Você economiza ${currency(saving)}</p>` : null}
        <button type="button" className="lc-btn lc-btn-primary" onClick=${addAll}><${Icon} name="cart" />
          ${extras.length ? `Adicionar os ${extras.length + 1} ao carrinho` : "Adicionar ao carrinho"}</button>
        <small>No Pix vale o menor preço de cada produto; os descontos não se somam.</small>
      </div>
    </div>
  </section>`;
}
