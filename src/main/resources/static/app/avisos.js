import { useEffect, useState } from "./vendor/react-bundle.js";
import { Icon } from "./experience.js";
import { deleteJson, getJson, html, putJson, requireLogin } from "./common.js";

/** Liga e desliga um aviso do cliente; serve para o produto esgotado e para favoritos em desconto. */
function useAlert(url, auth) {
  const [on, setOn] = useState(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  useEffect(() => {
    let active = true;
    setOn(null);
    if (auth.authenticated) getJson(url).then(data => { if (active) setOn(data.ativo); }).catch(() => {});
    return () => { active = false; };
  }, [url, auth.authenticated]);
  async function toggle() {
    if (!auth.authenticated) { requireLogin(); return; }
    setBusy(true);
    setError("");
    try { await (on ? deleteJson(url) : putJson(url, {})); setOn(!on); }
    catch (failure) { if (failure.code === "AUTH_REQUIRED") requireLogin(); else setError(failure.message); }
    finally { setBusy(false); }
  }
  return { on, busy, error, toggle };
}

export function StockAlert({ productId, auth }) {
  const { on, busy, error, toggle } = useAlert(`/api/account/stock-alerts/${productId}`, auth);
  return html`<div className="lc-stock-alert">
    <p role="status">${on ? "Combinado! Avisamos por e-mail e no sino quando este produto voltar." : "Quer comprar quando voltar? Avisamos você uma única vez."}</p>
    <button type="button" className=${`lc-btn ${on ? "lc-btn-ghost" : "lc-btn-primary"}`} disabled=${busy} onClick=${toggle}>
      <${Icon} name="mail" /> ${on ? "Cancelar aviso" : "Avise-me quando chegar"}</button>
    ${error ? html`<p role="alert" className="lc-form-notice error">${error}</p>` : null}</div>`;
}

export function DiscountAlert({ auth }) {
  const { on, busy, error, toggle } = useAlert("/api/account/discount-alerts", auth);
  if (on === null) return null;
  return html`<div className="lc-discount-alert"><label><input type="checkbox" checked=${on} disabled=${busy} onChange=${toggle} />
    <span><strong>Avisar quando um favorito tiver desconto no Pix</strong><small>Por e-mail e no sino. Você pode desligar quando quiser.</small></span></label>
    ${error ? html`<p role="alert" className="lc-form-notice error">${error}</p>` : null}</div>`;
}
