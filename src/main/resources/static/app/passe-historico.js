/** Histórico completo de XP (/passe/historico): filtro por período (até 90 dias), agrupado por dia, com o total
 * de cada dia. A página do passe mostra só os ganhos de hoje (até 5) e leva para cá. */
import { useEffect, useState } from "./vendor/react-bundle.js";
import { AppLink, buildLoginUrl, getJson, html, pontos } from "./common.js";

const iso = data => `${data.getFullYear()}-${String(data.getMonth() + 1).padStart(2, "0")}-${String(data.getDate()).padStart(2, "0")}`;
const diasAtras = n => { const d = new Date(); d.setDate(d.getDate() - n); return iso(d); };
const PRESETS = [["Hoje", 0], ["7 dias", 6], ["30 dias", 29], ["90 dias", 89]];

function nomeDoDia(dia) {
  if (dia === diasAtras(0)) return "Hoje";
  if (dia === diasAtras(1)) return "Ontem";
  const [a, m, d] = dia.split("-");
  return `${d}/${m}/${a}`;
}

export function PassHistoryPage({ auth }) {
  const [periodo, setPeriodo] = useState({ de: diasAtras(29), ate: diasAtras(0) });
  const [estado, setEstado] = useState({ carregando: true, itens: [], erro: "" });

  useEffect(() => {
    if (!auth.authenticated) return undefined;
    let ativo = true;
    setEstado(atual => ({ ...atual, carregando: true, erro: "" }));
    getJson(`/api/pass/history?de=${periodo.de}&ate=${periodo.ate}`)
      .then(itens => { if (ativo) setEstado({ carregando: false, itens, erro: "" }); })
      .catch(falha => { if (ativo) setEstado({ carregando: false, itens: [], erro: falha.message || "Não foi possível carregar o histórico." }); });
    return () => { ativo = false; };
  }, [auth.authenticated, periodo.de, periodo.ate]);

  if (auth.ready && !auth.authenticated) return html`<main className="lc-page lc-xp-historico">
    <h1>Histórico de XP</h1><p>Entre para ver seus ganhos de XP.</p>
    <${AppLink} href=${buildLoginUrl("/passe/historico")} className="lc-btn lc-btn-primary">Entrar<//></main>`;

  const dias = [];
  for (const item of estado.itens) {
    const grupo = dias.find(g => g.dia === item.dia);
    if (grupo) grupo.itens.push(item); else dias.push({ dia: item.dia, itens: [item] });
  }
  const total = estado.itens.reduce((soma, item) => soma + item.xpGanho, 0);
  const preset = PRESETS.find(([, n]) => periodo.de === diasAtras(n) && periodo.ate === diasAtras(0))?.[0];

  return html`<main className="lc-page lc-xp-historico">
    <${AppLink} href="/passe" className="lc-xp-historico-voltar">‹ Voltar ao PassLevel<//>
    <h1>Histórico de XP</h1>
    <form className="lc-xp-filtro" aria-label="Filtrar por período" onSubmit=${e => e.preventDefault()}>
      <div className="lc-xp-presets" role="group" aria-label="Períodos prontos">
        ${PRESETS.map(([rotulo, n]) => html`<button type="button" key=${rotulo} aria-pressed=${preset === rotulo ? "true" : "false"}
          onClick=${() => setPeriodo({ de: diasAtras(n), ate: diasAtras(0) })}>${rotulo}</button>`)}
      </div>
      <label>De <input type="date" value=${periodo.de} max=${periodo.ate}
        onChange=${e => e.target.value && setPeriodo(p => ({ ...p, de: e.target.value }))} /></label>
      <label>Até <input type="date" value=${periodo.ate} min=${periodo.de} max=${diasAtras(0)}
        onChange=${e => e.target.value && setPeriodo(p => ({ ...p, ate: e.target.value }))} /></label>
    </form>
    ${estado.erro ? html`<p className="lc-form-notice error" role="alert">${estado.erro}</p>` : null}
    <p className="lc-xp-total" role="status">${estado.carregando ? "Carregando…"
      : html`<strong>${total > 0 ? "+" : ""}${pontos(total)} XP</strong> em ${estado.itens.length} ${estado.itens.length === 1 ? "ganho" : "ganhos"}`}</p>
    ${!estado.carregando && !dias.length && !estado.erro ? html`<p className="lc-xp-vazio">Nenhum ganho de XP nesse período.
      <${AppLink} href="/passe/missoes">Ver missões de hoje →<//></p>` : null}
    ${dias.map(grupo => html`<section className="lc-xp-dia" key=${grupo.dia} aria-label=${nomeDoDia(grupo.dia)}>
      <h2>${nomeDoDia(grupo.dia)} <span>${pontos(grupo.itens.reduce((s, i) => s + i.xpGanho, 0))} XP</span></h2>
      <ul>${grupo.itens.map((item, i) => html`<li key=${i}>
        <span><strong>${item.descricao}</strong><small>${item.criadoEm.slice(6)}</small></span>
        <b data-negativo=${item.xpGanho < 0 ? "true" : "false"}>${item.xpGanho > 0 ? "+" : ""}${pontos(item.xpGanho)} XP</b>
      </li>`)}</ul>
    </section>`)}
  </main>`;
}
