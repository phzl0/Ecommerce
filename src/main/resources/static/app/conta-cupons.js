import { useEffect, useRef, useState } from "./vendor/react-bundle.js";
import { AppLink, currency, dataBr, deleteJson, getJson, html, postForm, ProductCard, requireLogin } from "./common.js";
import { confirmar } from "./confirmar.js";
import { couponRules, couponValue } from "./ofertas.js";
import { historicoPausado, lerHistorico, limparHistorico, pausarHistorico, removerDoHistorico } from "./vistos.js";

// Etapa D4: Cupons, Histórico de navegação e foto de perfil, no padrão do Mercado Livre.

/** Cupons pessoais do Baú (passe) e os de campanha mostrados na loja, num lugar só. */
export function CuponsPage({ onUseCoupon, notify }) {
  const [dados, setDados] = useState(null);
  const [aba, setAba] = useState("ativos");
  useEffect(() => {
    Promise.all([getJson("/api/pass/rewards").catch(falha => { if (falha.code === "AUTH_REQUIRED") requireLogin("/conta/cupons"); return []; }),
      getJson("/api/store/coupons").catch(() => [])]).then(([premios, campanha]) => {
      const hoje = new Date();
      const pessoais = premios.filter(r => r.tipo === "Cupom").map(r => {
        const vencido = r.validade && new Date(r.validade + "T23:59:59") < hoje;
        const situacao = r.usado ? "Usado" : vencido ? "Vencido" : !r.ativo ? "Indisponível" : null;
        return { chave: `p${r.id}`, valor: `${currency(r.valor)} OFF`, titulo: r.titulo, codigo: r.codigo,
          regras: [`Compras a partir de ${currency(r.minimo)}`, "uso único"], ate: r.validade, origem: `Passe · ${r.temporada}`, situacao };
      });
      const loja = campanha.map(c => ({ chave: `c${c.codigo}`, valor: couponValue(c), titulo: c.descricao, codigo: c.codigo,
        regras: couponRules(c), ate: c.fimEm, origem: "Campanha da loja", situacao: null }));
      setDados([...pessoais, ...loja]);
    });
  }, []);
  const ativos = (dados || []).filter(c => !c.situacao), outros = (dados || []).filter(c => c.situacao);
  const lista = aba === "ativos" ? ativos : outros;
  const copiar = codigo => navigator.clipboard?.writeText(codigo).then(() => notify?.("Código copiado.")).catch(() => {});
  return html`<main className="lc-page lc-account-page lc-opinioes">
    <header className="lc-store-heading"><h1>Cupons</h1><p>Use o código no carrinho. Um cupom por compra.</p></header>
    <div className="lc-opinioes-abas" role="tablist">
      ${[["ativos", `Ativos (${ativos.length})`], ["outros", `Usados e vencidos (${outros.length})`]].map(([chave, nome]) =>
        html`<button key=${chave} type="button" role="tab" aria-selected=${aba === chave} onClick=${() => setAba(chave)}>${nome}</button>`)}
    </div>
    ${!dados ? html`<p className="lc-seguranca-nota" role="status">Carregando…</p>` : lista.length
      ? html`<ul className="lc-cupons">${lista.map(c => html`<li key=${c.chave} data-inativo=${Boolean(c.situacao)}>
          <strong className="lc-cupom-valor">${c.valor}</strong>
          <span className="lc-cupom-texto"><b>${c.titulo}</b><small>${c.regras.filter(Boolean).join(" · ")}</small>
            <small>${c.origem}${c.ate ? ` · até ${dataBr(String(c.ate).slice(0, 10))}` : ""}</small></span>
          ${c.situacao ? html`<em className="lc-cupom-situacao">${c.situacao}</em>` : html`<span className="lc-cupom-acoes">
            <button type="button" className="lc-cupom-codigo" onClick=${() => copiar(c.codigo)} aria-label=${`Copiar o código ${c.codigo}`}>${c.codigo}</button>
            <button type="button" className="lc-btn lc-btn-primary" onClick=${() => onUseCoupon?.(c.codigo)}>Usar</button></span>`}
        </li>`)}</ul>`
      : html`<section className="lc-account-panel lc-opinioes-painel"><p className="lc-seguranca-nota">${aba === "ativos"
        ? html`Nenhum cupom ativo agora. Ganhe cupons no <${AppLink} href="/passe">passe<//> e veja as <${AppLink} href="/ofertas">ofertas<//>.`
        : "Nenhum cupom usado ou vencido."}</p></section>`}
  </main>`;
}

const diaDe = em => em ? new Date(em).toLocaleDateString("pt-BR", { weekday: "long", day: "numeric", month: "long" }) : "Antes";

/** Histórico de navegação: fica só neste navegador (nada vai para o servidor) e pode ser pausado ou apagado. */
export function HistoricoPage({ notify }) {
  const [itens, setItens] = useState(lerHistorico);
  const [produtos, setProdutos] = useState(null);
  const [pausado, setPausado] = useState(historicoPausado);
  useEffect(() => {
    const ids = itens.map(item => item.id);
    if (!ids.length) { setProdutos({}); return; }
    getJson(`/api/store/products?ids=${ids.join()}`).then(lista => setProdutos(Object.fromEntries(lista.map(p => [p.id, p]))))
      .catch(() => setProdutos({}));
  }, []);
  const remover = id => { removerDoHistorico(id); setItens(lerHistorico()); };
  async function limpar() {
    if (!await confirmar({ title: "Apagar todo o histórico?", text: "Os produtos que você viu saem desta lista e de “Vistos recentemente”.", confirm: "Apagar" })) return;
    limparHistorico(); setItens([]); notify?.("Histórico apagado.");
  }
  const trocarPausa = () => { pausarHistorico(!pausado); setPausado(!pausado); notify?.(pausado ? "Histórico ligado." : "Histórico pausado."); };
  const visiveis = produtos ? itens.filter(item => produtos[item.id]) : [];
  const grupos = [];
  for (const item of visiveis) {
    const dia = diaDe(item.em);
    if (grupos.at(-1)?.dia !== dia) grupos.push({ dia, itens: [] });
    grupos.at(-1).itens.push(item);
  }
  return html`<main className="lc-page lc-account-page lc-opinioes lc-historico">
    <header className="lc-store-heading lc-historico-topo"><span><h1>Histórico</h1><p>Produtos que você viu neste navegador. Nada disso vai para a loja.</p></span>
      <span className="lc-opinioes-acoes">
        <label className="lc-chave-rotulo"><span>${pausado ? "Pausado" : "Guardando"}</span><span className="lc-chave"><input type="checkbox" role="switch"
          checked=${!pausado} onChange=${trocarPausa} aria-label="Guardar histórico" /><i aria-hidden="true"></i></span></label>
        ${itens.length ? html`<button type="button" className="lc-link-button" onClick=${limpar}>Apagar tudo</button>` : null}</span></header>
    ${!produtos ? html`<p className="lc-seguranca-nota" role="status">Carregando…</p>` : grupos.length ? grupos.map(g => html`<section key=${g.dia} className="lc-historico-dia">
        <h2>${g.dia}</h2>
        <div className="lc-historico-grade">${g.itens.map(item => html`<div key=${item.id} className="lc-historico-item">
          <${ProductCard} product=${produtos[item.id]} />
          <button type="button" className="lc-link-button" onClick=${() => remover(item.id)} aria-label=${`Tirar ${produtos[item.id].nome} do histórico`}>Excluir</button></div>`)}</div>
      </section>`)
      : html`<section className="lc-account-panel lc-opinioes-painel"><p className="lc-seguranca-nota">${pausado
        ? "O histórico está pausado: os produtos que você abrir não são guardados."
        : html`Nada por aqui ainda. Os produtos que você abrir aparecem aqui. <${AppLink} href="/catalogo">Ver o catálogo<//>`}</p></section>`}
  </main>`;
}

/** Meu perfil → Foto de perfil. Recortada em quadrado no servidor; só você vê. */
export function FotoPerfil({ auth, onChange, notify }) {
  const entrada = useRef(null);
  const [ocupado, setOcupado] = useState(false);
  const [erro, setErro] = useState("");
  async function enviar(event) {
    const arquivo = event.target.files?.[0];
    event.target.value = "";
    if (!arquivo) return;
    setOcupado(true); setErro("");
    try {
      const form = new FormData(); form.append("foto", arquivo);
      await postForm("/api/account/avatar", form);
      await onChange?.(); notify?.("Foto de perfil atualizada.");
    } catch (falha) { setErro(falha.message || "Não foi possível enviar a foto."); }
    setOcupado(false);
  }
  async function remover() {
    if (!await confirmar({ title: "Remover a foto de perfil?", text: "Volta a aparecer a inicial do seu nome.", confirm: "Remover" })) return;
    setOcupado(true);
    try { await deleteJson("/api/account/avatar"); await onChange?.(); notify?.("Foto removida."); }
    catch (falha) { setErro(falha.message || "Não foi possível remover."); }
    setOcupado(false);
  }
  return html`<section className="lc-account-panel lc-seguranca lc-foto-perfil" aria-labelledby="foto-perfil">
    <header><h2 id="foto-perfil">Foto de perfil</h2></header>
    <div className="lc-foto-perfil-linha">
      <span className="lc-foto-perfil-atual" aria-hidden="true">${auth.fotoPerfil
        ? html`<img src=${`/api/account/avatar?v=${auth.fotoPerfil}`} alt="" width="72" height="72" />` : (auth.nome || "?").trim().charAt(0).toUpperCase()}</span>
      <span><small className="lc-seguranca-nota">JPG ou PNG de até 5 MB. Recortamos no centro, em quadrado. Só você vê a foto, no cabeçalho e na conta.</small>
        <span className="lc-opinioes-acoes">
          <button type="button" className="lc-btn lc-btn-soft" disabled=${ocupado} onClick=${() => entrada.current.click()}>${ocupado ? "Enviando…" : auth.fotoPerfil ? "Trocar foto" : "Enviar foto"}</button>
          ${auth.fotoPerfil ? html`<button type="button" className="lc-link-button" disabled=${ocupado} onClick=${remover}>Remover</button>` : null}</span></span>
      <input ref=${entrada} type="file" accept="image/jpeg,image/png" hidden onChange=${enviar} aria-label="Escolher foto de perfil" />
    </div>
    ${erro ? html`<p className="lc-form-notice error" role="alert">${erro}</p>` : null}
  </section>`;
}
