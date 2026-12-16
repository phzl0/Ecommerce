import { useEffect, useState } from "./vendor/react-bundle.js";
import { AppLink, getJson, html, postJson, requireLogin } from "./common.js";

export function PrivacyPage({ auth }) {
  const [pending, setPending] = useState(null);
  const [password, setPassword] = useState("");
  const [sure, setSure] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const admin = auth.role === "ADMIN";
  useEffect(() => {
    if (!auth.ready) return;
    if (!auth.authenticated) { requireLogin("/conta/privacidade"); return; }
    getJson("/api/account/deletion").then(data => setPending(data.pendencias)).catch(failure => setError(failure.message));
  }, [auth.ready, auth.authenticated]);

  async function remove(event) {
    event.preventDefault();
    setBusy(true);
    setError("");
    try {
      await postJson("/api/account/deletion", { senha: password });
      window.location.assign("/login?excluida=true");
    } catch (failure) { setError(failure.message); setBusy(false); }
  }

  if (!auth.authenticated) return html`<main className="lc-page"><p role="status">Carregando…</p></main>`;
  return html`<main className="lc-page lc-account-page lc-privacy-page">
    <header className="lc-store-heading"><${AppLink} href="/conta">‹ Minha conta<//><h1>Privacidade e dados</h1>
      <p>Veja como usamos seus dados na <a href="/privacidade">Política de privacidade</a>.</p></header>
    <section className="lc-checkout-card"><h2>Baixar meus dados</h2>
      <p>Um arquivo com seu cadastro, endereços, pedidos, atendimento, avaliações, favoritos e histórico de XP.</p>
      <a className="lc-btn lc-btn-soft" href="/api/account/data" download>Baixar arquivo</a></section>
    <section className="lc-checkout-card"><h2>Excluir minha conta</h2>
      <p>Apagamos nome, e-mail, CPF, senha, endereços, favoritos, sacola, fotos e notificações. Suas avaliações ficam na loja sem o seu nome.</p>
      <p>Você perde o XP, as recompensas, os cupons e o acesso aos produtos digitais comprados. <strong>Não dá para desfazer.</strong></p>
      <p>Os dados dos pedidos, como itens, valores e endereço de entrega, ficam guardados pelo prazo que a lei exige.</p>
      ${error ? html`<p role="alert" className="lc-form-notice error">${error}</p>` : null}
      ${admin ? html`<p>Contas administrativas não são excluídas por aqui.</p>`
        : pending?.length ? html`<div className="lc-form-notice"><strong>Antes de excluir, resolva:</strong>
          <ul>${pending.map(text => html`<li key=${text}>${text}</li>`)}</ul><${AppLink} href="/pedidos">Ver meus pedidos<//></div>`
        : pending ? html`<form className="lc-operation-form" onSubmit=${remove}>
          <label>Sua senha<input type="password" autoComplete="current-password" required maxLength="72" value=${password} onChange=${event => setPassword(event.target.value)} /></label>
          <label className="lc-impact-check"><input type="checkbox" required checked=${sure} onChange=${event => setSure(event.target.checked)} />Entendi que a exclusão é definitiva.</label>
          <button className="lc-btn lc-btn-danger" disabled=${busy || !sure || !password}>${busy ? "Excluindo…" : "Excluir minha conta"}</button>
        </form>` : null}
    </section>
  </main>`;
}
