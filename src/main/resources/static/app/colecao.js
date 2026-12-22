/** Produtos digitais comprados (códigos e arquivos). Carregado só quando aberto. Baú em bau.js, VIP em vip.js. */
import { useEffect, useState } from "./vendor/react-bundle.js";
import { AppLink, buildLoginUrl, getJson, html, postJson } from "./common.js";

export function DigitalProductsPage({ auth }) {
  const [items, setItems] = useState(null);
  const [error, setError] = useState("");
  const [codes, setCodes] = useState({});
  const [busy, setBusy] = useState(null);
  useEffect(() => {
    let active = true;
    setItems(null); setCodes({});
    if (auth.authenticated) getJson("/api/account/digitais").then(data => { if(active) setItems(data); })
      .catch(() => { if(active) setError("Não foi possível carregar seus produtos digitais."); });
    return () => { active = false; };
  }, [auth.authenticated]);
  async function reveal(id) {
    if (busy !== null) return;
    setBusy(id); setError("");
    try { const data = await postJson(`/api/account/digitais/${id}/codigo`, {}); setCodes(old => ({...old, [id]:data.codigo})); }
    catch(e) { setError(e.message || "Código indisponível."); }
    finally { setBusy(null); }
  }
  return html`<main className="lc-page"><div className="lc-section-header"><h1>Meus produtos digitais</h1><${AppLink} href="/conta">Minha conta<//></div>
    <p>Seus arquivos e códigos ficam disponíveis após a aprovação do pagamento.</p>
    ${error ? html`<p className="lc-form-notice error" role="alert">${error}</p>` : null}
    ${!auth.authenticated ? html`<${AppLink} href=${buildLoginUrl()}>Entrar para acessar<//>` : items ?
      items.length ? html`<section className="lc-digital-list" aria-label="Compras digitais">${items.map(item => html`<article key=${item.id}>
        <div><h2>${item.titulo}</h2><${AppLink} href=${`/pedidos/${item.pedidoId}`}>Ver pedido #${item.pedidoId}<//>
        <p>${item.estado === "LIBERADO" ? "Disponível" : item.estado === "PENDENTE" ? "Aguardando pagamento" : "Acesso revogado"} · ${item.modo === "ARQUIVO" ? "Download" : "Código / licença"}</p></div>
        ${item.estado === "LIBERADO" ? item.modo === "ARQUIVO" ? html`<a className="lc-btn lc-btn-primary" href=${`/api/account/digitais/${item.id}/arquivo`}>Baixar arquivo</a>` : html`<button className="lc-btn lc-btn-primary" disabled=${busy !== null} onClick=${() => reveal(item.id)}>Ver código</button>` : null}
        ${codes[item.id] ? html`<code className="lc-digital-code">${codes[item.id]}</code>` : null}
      </article>`)}</section>` : html`<p>Você ainda não possui compras digitais. <${AppLink} href="/catalogo">Explorar produtos<//></p>`
      : html`<p role="status">Carregando produtos…</p>`}
  </main>`;
}
