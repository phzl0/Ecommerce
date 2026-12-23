import { useEffect, useState } from "./vendor/react-bundle.js";
import { getJson, html, ProductCard } from "./common.js";
import { SeloLoja, Termometro, vendasTexto } from "./vendedor-selo.js";

// Marketplace, etapa 6: página pública da loja de um vendedor terceiro (/loja/{slug}).

export function SellerStorePage({ route }) {
  const slug = decodeURIComponent(new URL(route, location.origin).pathname.split("/")[2] || "");
  const [loja, setLoja] = useState(null);
  const [erro, setErro] = useState("");
  useEffect(() => {
    setLoja(null); setErro("");
    getJson(`/api/store/sellers/${encodeURIComponent(slug)}`).then(setLoja).catch(() => setErro("Esta loja não existe ou não está disponível."));
  }, [slug]);
  if (erro) return html`<main className="lc-page lc-loja-vendedor"><h1>Loja não encontrada</h1><p>${erro}</p></main>`;
  if (!loja) return html`<main className="lc-page lc-loja-vendedor" aria-busy="true"><p role="status">Carregando a loja…</p></main>`;
  const v = loja.vendedor;
  return html`<main className="lc-page lc-loja-vendedor">
    <header className="lc-loja-topo">
      <span className="lc-loja-avatar" aria-hidden="true">${v.nome.slice(0, 1).toUpperCase()}</span>
      <div><h1>${v.nome}</h1><p className="lc-loja-selos"><${SeloLoja} vendedor=${v} /></p>
        ${v.descricao ? html`<p className="lc-loja-descricao">${v.descricao}</p>` : null}</div>
    </header>
    <section className="lc-loja-reputacao" aria-label="Reputação do vendedor">
      <${Termometro} nivel=${v.nivel} rotulo=${v.nivelRotulo} />
      <dl>
        <div><dt>${vendasTexto(v.vendas)}</dt><dd>entregues</dd></div>
        <div><dt>${v.nivelRotulo}</dt><dd>reputação</dd></div>
        <div><dt>Desde ${v.desde}</dt><dd>vendendo na LEVEL</dd></div>
      </dl>
      <p className="lc-pdp-muted">Toda compra nesta loja também rende XP, missões e VIP no PassLevel.</p>
    </section>
    <section aria-labelledby="loja-produtos">
      <h2 id="loja-produtos">Produtos (${loja.produtos.length})</h2>
      ${loja.produtos.length ? html`<div className="lc-loja-grade">${loja.produtos.map(p => html`<${ProductCard} key=${p.id} product=${p} />`)}</div>`
        : html`<p>Esta loja ainda não tem produtos ativos.</p>`}
    </section>
  </main>`;
}
