import { useEffect, useState } from "./vendor/react-bundle.js";
import { AppLink, dataBr, deleteJson, getJson, html, putJson, requireLogin, starsOf } from "./common.js";
import { confirmar } from "./confirmar.js";

// Etapa D3: Opiniões, Perguntas e Comunicações da conta, no padrão de lista do Mercado Livre.

function useConta(url, rota) {
  const [estado, setEstado] = useState({ dados: null, erro: "" });
  const carregar = () => getJson(url).then(dados => setEstado({ dados, erro: "" })).catch(falha => {
    if (falha.code === "AUTH_REQUIRED") requireLogin(rota);
    else setEstado({ dados: null, erro: falha.message || "Não foi possível carregar." });
  });
  useEffect(() => { carregar(); }, [url]);
  return [estado, carregar];
}

const Foto = ({ src }) => html`<span className="lc-opiniao-foto">${src
  ? html`<img src=${src} alt="" width="64" height="64" loading="lazy" decoding="async" />` : null}</span>`;

const Carregando = ({ erro }) => html`<p className=${erro ? "lc-form-notice error" : "lc-seguranca-nota"} role=${erro ? "alert" : "status"}>${erro || "Carregando…"}</p>`;

export function OpinioesPage({ notify }) {
  const [{ dados, erro }, recarregar] = useConta("/api/account/reviews", "/conta/opinioes");
  const [aba, setAba] = useState("pendentes");
  async function excluir(item) {
    const ok = await confirmar({ title: "Excluir avaliação?", text: `A sua opinião sobre ${item.nome} sai da página do produto, com as fotos. O XP que você já ganhou continua, mas avaliar de novo não dá XP.`, confirm: "Excluir" });
    if (!ok) return;
    try { await deleteJson(`/api/account/reviews/${item.id}`); notify?.("Avaliação excluída."); recarregar(); }
    catch (falha) { notify?.(falha.message || "Não foi possível excluir.", "", true); }
  }
  const pendentes = dados?.pendentes || [], feitas = dados?.feitas || [];
  return html`<main className="lc-page lc-account-page lc-opinioes">
    <header className="lc-store-heading"><h1>Opiniões</h1><p>Conte o que achou do que comprou e ajude outros clientes.</p></header>
    <div className="lc-opinioes-abas" role="tablist">
      ${[["pendentes", `Pendentes (${pendentes.length})`], ["feitas", `Feitas (${feitas.length})`]].map(([chave, nome]) =>
        html`<button key=${chave} type="button" role="tab" aria-selected=${aba === chave} onClick=${() => setAba(chave)}>${nome}</button>`)}
    </div>
    <section className="lc-account-panel lc-opinioes-painel" role="tabpanel">
      ${!dados ? html`<${Carregando} erro=${erro} />` : aba === "pendentes" ? (pendentes.length
        ? html`<ul className="lc-opinioes-lista">${pendentes.map(item => html`<li key=${item.produtoId}>
            <${Foto} src=${item.imagem} />
            <span><strong>${item.nome}</strong><small>Pedido ${item.pedido} · ${dataBr(item.desde)}</small></span>
            <${AppLink} href=${`/produto/${item.produtoId}?avaliar=1`} className="lc-btn lc-btn-primary">Avaliar<//></li>`)}</ul>`
        : html`<p className="lc-seguranca-nota">Nada para avaliar agora. Os produtos aparecem aqui depois da entrega.</p>`)
      : feitas.length
        ? html`<ul className="lc-opinioes-lista">${feitas.map(item => html`<li key=${item.id}>
            <${Foto} src=${item.imagem} />
            <span><strong>${item.nome}</strong>
              <em className="lc-opiniao-nota" aria-label=${`${item.nota} de 5 estrelas`}>${starsOf(item.nota)}</em>
              ${item.comentario ? html`<q>${item.comentario}</q>` : null}
              <small>${dataBr(item.criadaEm)}${item.fotos.length ? ` · ${item.fotos.length} foto${item.fotos.length > 1 ? "s" : ""}` : ""}${item.uteis ? ` · ${item.uteis} ${item.uteis > 1 ? "pessoas acharam" : "pessoa achou"} útil` : ""}</small></span>
            <span className="lc-opinioes-acoes">
              <${AppLink} href=${`/produto/${item.produtoId}?avaliar=1`} className="lc-btn lc-btn-soft">Editar<//>
              <button type="button" className="lc-link-button" onClick=${() => excluir(item)}>Excluir</button></span></li>`)}</ul>`
        : html`<p className="lc-seguranca-nota">Você ainda não avaliou nenhum produto.</p>`}
    </section>
  </main>`;
}

const SITUACAO = { PENDENTE: "Aguardando resposta", RESPONDIDA: "Respondida", OCULTA: "Não publicada" };

export function PerguntasPage({ notify }) {
  const [{ dados, erro }, recarregar] = useConta("/api/account/questions", "/conta/perguntas");
  async function excluir(item) {
    const ok = await confirmar({ title: "Excluir pergunta?", text: "A loja não vai mais responder esta pergunta.", confirm: "Excluir" });
    if (!ok) return;
    try { await deleteJson(`/api/account/questions/${item.id}`); notify?.("Pergunta excluída."); recarregar(); }
    catch (falha) { notify?.(falha.message || "Não foi possível excluir.", "", true); }
  }
  return html`<main className="lc-page lc-account-page lc-opinioes">
    <header className="lc-store-heading"><h1>Perguntas</h1><p>As perguntas que você fez sobre produtos e as respostas da loja.</p></header>
    <section className="lc-account-panel lc-opinioes-painel">
      ${!dados ? html`<${Carregando} erro=${erro} />` : dados.length
        ? html`<ul className="lc-opinioes-lista">${dados.map(item => html`<li key=${item.id} data-estado=${item.estado}>
            <${Foto} src=${item.imagem} />
            <span><${AppLink} href=${`/produto/${item.produtoId}`} className="lc-opinioes-produto">${item.produto}<//>
              <strong>${item.pergunta}</strong>
              ${item.resposta ? html`<q>${item.resposta}</q>` : null}
              <small>${dataBr(item.criadaEm)} · <b>${SITUACAO[item.estado] || item.estado}</b></small></span>
            ${item.estado === "PENDENTE" ? html`<button type="button" className="lc-link-button" onClick=${() => excluir(item)}>Excluir</button>` : html`<span></span>`}
          </li>`)}</ul>`
        : html`<p className="lc-seguranca-nota">Você ainda não fez perguntas. Elas ficam na página de cada produto, em “Perguntas e respostas”.</p>`}
    </section>
  </main>`;
}

export function ComunicacoesPage({ notify }) {
  const [{ dados, erro }] = useConta("/api/account/communications", "/conta/comunicacoes");
  const [opcoes, setOpcoes] = useState(null);
  const [ocupado, setOcupado] = useState("");
  const lista = opcoes || dados;
  async function trocar(item) {
    setOcupado(item.chave);
    try {
      setOpcoes(await putJson("/api/account/communications", { chave: item.chave, ligado: !item.ligado }));
      notify?.(item.ligado ? "Você não vai mais receber este e-mail." : "E-mail ligado.");
    } catch (falha) { notify?.(falha.message || "Não foi possível salvar.", "", true); }
    setOcupado("");
  }
  return html`<main className="lc-page lc-account-page lc-opinioes">
    <header className="lc-store-heading"><h1>Comunicações</h1><p>Escolha os e-mails que quer receber. Tudo continua chegando no seu <${AppLink} href="/conta/correio">Correio<//>.</p></header>
    <section className="lc-account-panel lc-opinioes-painel" aria-label="E-mails">
      ${!lista ? html`<${Carregando} erro=${erro} />` : html`<ul className="lc-opinioes-lista lc-comunicacoes">${lista.map(item => html`<li key=${item.chave}>
          <span><strong>${item.nome}</strong><small>${item.descricao}</small></span>
          ${item.fixo ? html`<em>Sempre ligado</em>`
            : html`<label className="lc-chave"><input type="checkbox" role="switch" checked=${item.ligado} disabled=${ocupado === item.chave}
                onChange=${() => trocar(item)} aria-label=${item.nome} /><i aria-hidden="true"></i></label>`}</li>`)}</ul>`}
      <p className="lc-seguranca-nota">Os e-mails de segurança, pedidos e atendimento não podem ser desligados: eles avisam sobre a sua conta e o seu dinheiro.</p>
    </section>
  </main>`;
}
