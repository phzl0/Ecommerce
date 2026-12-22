/** Histórico completo de XP (/passe/historico): filtro por período (até 90 dias), agrupado por dia, com o total
 * de cada dia. A página do passe mostra só os ganhos de hoje (até 5) e leva para cá. Os atalhos pedem "últimos N
 * dias" e o servidor resolve as datas no fuso da loja (o navegador pode estar em outro fuso). */
import { useEffect, useState } from "./vendor/react-bundle.js";
import { AppLink, buildLoginUrl, getJson, html, pontos } from "./common.js";

const PRESETS = [["Hoje", 1], ["7 dias", 7], ["30 dias", 30], ["90 dias", 90]];

function menosUmDia(iso) {
  const [a, m, d] = iso.split("-").map(Number);
  const data = new Date(Date.UTC(a, m - 1, d - 1));
  return data.toISOString().slice(0, 10);
}

function nomeDoDia(dia, hoje) {
  if (hoje && dia === hoje) return "Hoje";
  if (hoje && dia === menosUmDia(hoje)) return "Ontem";
  const [a, m, d] = dia.split("-");
  return `${d}/${m}/${a}`;
}

export function PassHistoryPage({ auth }) {
  // { dias } para os atalhos; { de, ate } para as datas escolhidas.
  const [filtro, setFiltro] = useState({ dias: 30 });
  const [estado, setEstado] = useState({ carregando: true, resposta: null, erro: "" });

  useEffect(() => {
    if (!auth.authenticated) return undefined;
    let ativo = true;
    setEstado(atual => ({ ...atual, carregando: true, erro: "" }));
    const consulta = filtro.dias ? `dias=${filtro.dias}` : `de=${filtro.de}&ate=${filtro.ate}`;
    getJson(`/api/pass/history?${consulta}`)
      .then(resposta => { if (ativo) setEstado({ carregando: false, resposta, erro: "" }); })
      .catch(falha => { if (ativo) setEstado(atual => ({ ...atual, carregando: false, erro: falha.message || "Não foi possível carregar o histórico." })); });
    return () => { ativo = false; };
  }, [auth.authenticated, filtro.dias, filtro.de, filtro.ate]);

  if (auth.ready && !auth.authenticated) return html`<main className="lc-page lc-xp-historico">
    <h1>Histórico de XP</h1><p>Entre para ver seus ganhos de XP.</p>
    <${AppLink} href=${buildLoginUrl("/passe/historico")} className="lc-btn lc-btn-primary">Entrar<//></main>`;

  const resposta = estado.resposta;
  const itens = resposta?.itens || [];
  const de = filtro.de || resposta?.de || "";
  const ate = filtro.ate || resposta?.ate || "";
  const dias = [];
  for (const item of itens) {
    const grupo = dias.find(g => g.dia === item.dia);
    if (grupo) grupo.itens.push(item); else dias.push({ dia: item.dia, itens: [item] });
  }
  const total = itens.reduce((soma, item) => soma + item.xpGanho, 0);

  return html`<main className="lc-page lc-xp-historico">
    <${AppLink} href="/passe" className="lc-xp-historico-voltar">‹ Voltar ao PassLevel<//>
    <h1>Histórico de XP</h1>
    <form className="lc-xp-filtro" aria-label="Filtrar por período" onSubmit=${e => e.preventDefault()}>
      <div className="lc-xp-presets" role="group" aria-label="Períodos prontos">
        ${PRESETS.map(([rotulo, n]) => html`<button type="button" key=${rotulo} aria-pressed=${filtro.dias === n ? "true" : "false"}
          onClick=${() => setFiltro({ dias: n })}>${rotulo}</button>`)}
      </div>
      <label>De <input type="date" value=${de} max=${ate || undefined}
        onChange=${e => e.target.value && setFiltro({ de: e.target.value, ate: ate || e.target.value })} /></label>
      <label>Até <input type="date" value=${ate} min=${de || undefined} max=${resposta?.hoje || undefined}
        onChange=${e => e.target.value && setFiltro({ de: de || e.target.value, ate: e.target.value })} /></label>
    </form>
    ${estado.erro ? html`<p className="lc-form-notice error" role="alert">${estado.erro}</p>` : null}
    <p className="lc-xp-total" role="status">${estado.carregando ? "Carregando…"
      : html`<strong>${total > 0 ? "+" : ""}${pontos(total)} XP</strong> em ${itens.length} ${itens.length === 1 ? "ganho" : "ganhos"}`}</p>
    ${!estado.carregando && !dias.length && !estado.erro ? html`<p className="lc-xp-vazio">Nenhum ganho de XP nesse período.
      <${AppLink} href="/passe/missoes">Ver missões de hoje →<//></p>` : null}
    ${dias.map(grupo => html`<section className="lc-xp-dia" key=${grupo.dia} aria-label=${nomeDoDia(grupo.dia, resposta?.hoje)}>
      <h2>${nomeDoDia(grupo.dia, resposta?.hoje)} <span>${pontos(grupo.itens.reduce((s, i) => s + i.xpGanho, 0))} XP</span></h2>
      <ul>${grupo.itens.map((item, i) => html`<li key=${i}>
        <span><strong>${item.descricao}</strong><small>${item.criadoEm.slice(6)}</small></span>
        <b data-negativo=${item.xpGanho < 0 ? "true" : "false"}>${item.xpGanho > 0 ? "+" : ""}${pontos(item.xpGanho)} XP</b>
      </li>`)}</ul>
    </section>`)}
  </main>`;
}
