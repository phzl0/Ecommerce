/** Meu Baú como inventário de jogo e a entrega de prêmio físico. Carregado só quando aberto. */
import { useEffect, useState } from "./vendor/react-bundle.js";
import {
  AppLink, buildLoginUrl, currency, dataBr, getJson, html, orderStatusLabel, postJson,
} from "./common.js";
import { ARTE, EtiquetaRaridade } from "./jogo.js";
import { BotaoVerDePerto } from "./ver-de-perto.js";

const VISUAIS = ["Tema", "Avatar", "Badge"];
const FILTROS = [
  ["todos", "Tudo"], ["fisico", "Para receber"], ["cupom", "Cupons"], ["visual", "Visuais"], ["digital", "Digitais"],
];
/** Ações que dependem do cliente: aparecem primeiro e contam no "pedem ação". */
const PENDENTES = ["escolher", "receber", "entregar", "cupom"];
const MINIMO_ESPACOS = 8;
const TIPOS = { Cupom: "Cupom", Tema: "Tema", Avatar: "Avatar", Badge: "Emblema", Wallpaper: "Papel de parede", Fisico: "Produto físico" };

function origemDoBau(origem) {
  if (origem.startsWith("VIP-")) return "Escada VIP";
  if (origem.startsWith("PASSE-")) return "Passe";
  if (origem.startsWith("EVENTO-")) return "Evento";
  if (origem.startsWith("COMUNIDADE-")) return "Missão da Comunidade";
  return "Recompensa";
}

/** Junta os itens do Baú (físicos e selos VIP) e os benefícios do passe numa lista só. */
function montarInventario(bau, colecao) {
  const fisicos = bau.map(i => ({
    chave: `bau-${i.id}`, titulo: i.titulo, imagem: i.imagem, angulos: i.angulos, item: i,
    categoria: i.fisico ? "fisico" : i.digital ? "digital" : "visual",
    tipo: i.fisico ? "Produto físico" : i.digital ? "Produto digital" : "Selo",
    destaque: i.fisico ? "lendario" : i.digital ? "epico" : i.origem.startsWith("VIP-") ? "epico" : "comum", etiqueta: i.fisico,
    origem: origemDoBau(i.origem),
    acao: i.estado === "ESCOLHER" ? "escolher" : i.estado === "RECEBER" ? "receber" : i.podeSolicitar ? "entregar"
      : i.digital && i.pedidoId ? "digital" : i.pedidoId ? "acompanhar" : "colecao",
  }));
  const beneficios = colecao.filter(r => r.tipo !== "Fisico").map(r => ({
    chave: `passe-${r.id}`, titulo: r.titulo, imagem: null, item: r,
    categoria: r.categoria || "digital", destaque: r.destaque || "comum", etiqueta: !!r.etiqueta, tipo: TIPOS[r.tipo] || "Conteúdo digital",
    origem: r.automatico ? "Fim da temporada" : r.nivel ? `Passe · nível ${r.nivel}` : "Passe",
    acao: !r.ativo ? "inativo" : r.tipo === "Cupom" ? (r.usado ? "usado" : "cupom")
      : VISUAIS.includes(r.tipo) ? "equipar" : "baixar",
  }));
  return [...fisicos, ...beneficios]
    .sort((a, b) => PENDENTES.includes(b.acao) - PENDENTES.includes(a.acao));
}

function detalhe(i) {
  const r = i.item;
  switch (i.acao) {
    case "escolher": return "Escolha qual produto quer receber.";
    case "receber": return r.digital ? "Clique em Receber: o conteúdo chega na hora em Meus digitais."
      : "Clique em Receber para guardar o produto; depois, é só pedir a entrega.";
    case "digital": return "Entregue em Meus digitais.";
    case "entregar": return "Produto e frete grátis. Só falta o endereço.";
    case "acompanhar": return `Entrega: ${orderStatusLabel(r.estado)}`;
    case "colecao": return "Guardado na sua coleção.";
    case "cupom": return `${currency(r.valor)} em compras a partir de ${currency(r.minimo)}${r.validade ? ` · até ${dataBr(r.validade)}` : ""}`;
    case "usado": return "Cupom já usado numa compra.";
    case "inativo": return "Este benefício expirou.";
    case "equipar": return "Item visual para o seu perfil.";
    default: return "Conteúdo digital para baixar.";
  }
}

function EscolherPremio({ item, aoEscolher }) {
  const opcoes = item.escolhas.filter(o => o.disponivel);
  const [escolha, setEscolha] = useState(opcoes[0]?.produtoId || "");
  const [ocupado, setOcupado] = useState(false);
  if (!opcoes.length) return html`<span className="lc-slot-nota">Opções esgotadas. Fale com o atendimento.</span>`;
  return html`<form className="lc-slot-escolha" onSubmit=${async event => {
    event.preventDefault();
    if (ocupado) return;
    setOcupado(true);
    await aoEscolher(item.id, escolha);
    setOcupado(false);
  }}>
    <select aria-label=${`Escolher prêmio: ${item.titulo}`} value=${escolha} onChange=${e => setEscolha(e.target.value)}>
      ${opcoes.map(o => html`<option key=${o.produtoId} value=${o.produtoId}>${o.nome}</option>`)}
    </select>
    <button className="lc-btn lc-btn-primary" disabled=${ocupado}>${ocupado ? "Guardando…" : "Escolher"}</button>
  </form>`;
}

function Espaco({ i, ocupado, equipar, copiar, escolher }) {
  const r = i.item;
  const acao = {
    escolher: () => html`<${EscolherPremio} item=${r} aoEscolher=${escolher} />`,
    receber: () => r.escolhas[0]?.disponivel
      ? html`<button type="button" className="lc-btn lc-btn-primary" disabled=${ocupado !== null}
          onClick=${() => escolher(r.id, r.escolhas[0].produtoId)}>Receber</button>`
      : html`<span className="lc-slot-nota">Sem estoque agora. Tente mais tarde.</span>`,
    digital: () => html`<${AppLink} className="lc-btn lc-btn-soft" href="/conta/digitais">Abrir em Meus digitais<//>`,
    entregar: () => html`<${AppLink} className="lc-btn lc-btn-primary" href=${`/conta/bau/${r.id}/entrega`}>Solicitar entrega<//>`,
    acompanhar: () => html`<${AppLink} className="lc-btn lc-btn-soft" href=${`/pedidos/${r.pedidoId}`}>Acompanhar entrega<//>`,
    cupom: () => html`<span className="lc-slot-cupom"><code>${r.codigo}</code>
      <button type="button" className="lc-btn lc-btn-primary" onClick=${() => copiar(r.codigo)}>Copiar</button></span>`,
    equipar: () => html`<button type="button" className="lc-btn lc-btn-soft" disabled=${ocupado !== null}
      onClick=${() => equipar(r)}>${ocupado === r.id ? "Equipando…" : "Equipar"}</button>`,
    baixar: () => html`<a className="lc-btn lc-btn-soft" href=${`/api/pass/rewards/${r.id}/download`}>Baixar</a>`,
  }[i.acao];
  return html`<article className="lc-slot" data-destaque=${i.destaque} data-acao=${i.acao}>
    <header className="lc-slot-topo"><small>${i.origem}</small></header>
    <span className="lc-slot-arte">${i.etiqueta ? html`<${EtiquetaRaridade} destaque=${i.destaque} />` : null}<img src=${i.imagem || ARTE[i.categoria] || ARTE.digital} alt="" loading="lazy" decoding="async"
      onError=${event => { event.currentTarget.src = ARTE.digital; }} />
      <${BotaoVerDePerto} titulo=${i.titulo} angulos=${i.angulos} arte=${i.imagem || ARTE[i.categoria] || ARTE.digital} /></span>
    <span className="lc-slot-tipo">${i.tipo}</span>
    <h2>${i.titulo}</h2>
    <p>${detalhe(i)}</p>
    <div className="lc-slot-acao">${acao ? acao() : html`<span className="lc-slot-nota">${i.acao === "colecao" ? "Na coleção ✓" : i.acao === "usado" ? "Usado ✓" : "Indisponível"}</span>`}</div>
  </article>`;
}

const EspacoVazio = () => html`<span className="lc-slot lc-slot-vazio" aria-hidden="true"><span></span></span>`;

/** Como encher o Baú: comprar é o que mais rende XP e pontos VIP. */
function EncherBau() {
  return html`<section className="lc-bau-encher" aria-labelledby="bau-encher">
    <h2 id="bau-encher">Como ganhar mais prêmios</h2>
    <div>
      <${AppLink} href="/catalogo" className="lc-bau-dica destaque"><strong>Comprar</strong>
        <span>Cada compra rende o maior XP do passe e pontos VIP.</span><b>Ver produtos →</b><//>
      <${AppLink} href="/passe/missoes" className="lc-bau-dica"><strong>Missões</strong>
        <span>XP todo dia por favoritar, visitar e avaliar.</span><b>Ver missões →</b><//>
      <${AppLink} href="/conta/vip" className="lc-bau-dica"><strong>Escada VIP</strong>
        <span>Cada degrau da escada tem um prêmio.</span><b>Ver meu VIP →</b><//>
    </div>
  </section>`;
}

export function BenefitsPage({ auth, onAuthRefresh, notify }) {
  const [itens, setItens] = useState(null);
  const [error, setError] = useState("");
  const [filtro, setFiltro] = useState("todos");
  const [ocupado, setOcupado] = useState(null);
  const carregar = () => Promise.all([getJson("/api/account/bau"), getJson("/api/pass/rewards")])
    .then(([bau, colecao]) => setItens(montarInventario(bau, colecao)));
  useEffect(() => {
    if (!auth.authenticated) return;
    carregar().catch(() => setError("Não foi possível abrir o Baú."));
  }, [auth.authenticated]);

  async function equipar(reward) {
    if (ocupado !== null) return;
    setOcupado(reward.id);
    setError("");
    try {
      await postJson(`/api/pass/rewards/${reward.id}/apply`, {});
      onAuthRefresh();
      notify("Item equipado", reward.titulo);
    } catch (failure) {
      setError(failure.message || "Não foi possível equipar o item.");
    } finally {
      setOcupado(null);
    }
  }
  function copiar(codigo) {
    navigator.clipboard.writeText(codigo).then(() => notify("Código copiado", codigo))
      .catch(() => notify("Não foi possível copiar", `O código é ${codigo}.`, true));
  }
  async function escolher(id, produtoId) {
    setError("");
    try {
      await postJson(`/api/account/bau/${id}/escolha`, { produtoId: Number(produtoId) });
      notify("Prêmio escolhido", "Agora é só pedir a entrega grátis.");
      await carregar();
    } catch (failure) {
      setError(failure.message || "Não foi possível escolher o prêmio.");
    }
  }

  const visiveis = itens ? itens.filter(i => filtro === "todos" || i.categoria === filtro) : [];
  const contar = categoria => itens ? itens.filter(i => categoria === "todos" || i.categoria === categoria).length : 0;
  const pendentes = itens ? itens.filter(i => PENDENTES.includes(i.acao)).length : 0;
  const cupons = itens ? itens.filter(i => i.acao === "cupom").length : 0;
  const vazios = Math.max(0, MINIMO_ESPACOS - visiveis.length);

  return html`<main className="lc-page lc-bau-page">
    <section className="lc-jogo-painel lc-bau">
      <header className="lc-bau-topo">
        <div><small className="lc-bau-rotulo">Inventário</small><h1>Meu Baú</h1>
          <p>Prêmios do passe, da escada VIP e dos eventos ficam guardados aqui. O que você não pegar até o fim da temporada vem para cá sozinho.</p></div>
        ${auth.authenticated ? html`<dl className="lc-bau-numeros">
          <div><dt>Itens</dt><dd>${itens ? itens.length : "–"}</dd></div>
          <div data-alerta=${pendentes > 0}><dt>Pedem ação</dt><dd>${itens ? pendentes : "–"}</dd></div>
          <div><dt>Cupons ativos</dt><dd>${itens ? cupons : "–"}</dd></div>
        </dl>` : null}
      </header>
      ${error ? html`<p className="lc-form-notice error" role="alert">${error}</p>` : null}
      ${auth.ready && !auth.authenticated ? html`<${AppLink} href=${buildLoginUrl("/conta/beneficios")}
        className="lc-btn lc-btn-primary">Entrar para abrir o Baú<//>` : null}
      ${auth.authenticated ? html`
        <div className="lc-bau-filtros" role="group" aria-label="Filtrar itens do Baú">
          ${FILTROS.map(([chave, nome]) => html`<button key=${chave} type="button" aria-pressed=${filtro === chave}
            onClick=${() => setFiltro(chave)}>${nome}<span>${contar(chave)}</span></button>`)}
        </div>
        <section className="lc-bau-grade" aria-label="Itens guardados no Baú" aria-busy=${!itens}>
          ${visiveis.map(i => html`<${Espaco} key=${i.chave} i=${i} ocupado=${ocupado} equipar=${equipar}
            copiar=${copiar} escolher=${escolher} />`)}
          ${Array.from({ length: vazios }, (_, n) => html`<${EspacoVazio} key=${`vazio-${n}`} />`)}
        </section>
        ${itens && !visiveis.length ? html`<p className="lc-bau-vazio" role="status">${itens.length
          ? "Nenhum item neste filtro." : "Seu Baú ainda está vazio. Suba de nível no passe para ganhar o primeiro prêmio."}</p>` : null}
      ` : null}
    </section>
    ${auth.authenticated ? html`<${EncherBau} />` : null}
  </main>`;
}

export function RewardDeliveryPage({ id, auth }) {
  const [item, setItem] = useState(null);
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  const [address, setAddress] = useState({});
  useEffect(() => {
    if (!auth.authenticated) return;
    getJson("/api/account/bau").then(items => {
      const found = items.find(i => String(i.id) === id);
      if (!found) throw new Error("Recompensa não encontrada.");
      setItem(found);
    }).catch(e => setError(e.message));
  }, [id, auth.authenticated]);
  async function submit(event) {
    event.preventDefault();
    if (busy) return;
    setBusy(true);
    setError("");
    try {
      const result = await postJson(`/api/account/bau/${id}/entrega`, address);
      window.location.assign(`/pedidos/${result.pedidoId}`);
    } catch (e) {
      setError(e.message || "Não foi possível solicitar a entrega.");
      setBusy(false);
    }
  }
  return html`<main className="lc-page"><div className="lc-section-header"><h1>Receber recompensa</h1>
    <${AppLink} href="/conta/beneficios">Voltar ao Baú<//></div>
    ${error ? html`<p role="alert" className="lc-form-notice error">${error}</p>` : null}
    ${!auth.authenticated ? html`<${AppLink} href=${buildLoginUrl()}>Entrar<//>`
      : item ? html`<section className="lc-checkout-card"><h2>${item.titulo}</h2>
      <p>Produto R$ 0,00 · Frete R$ 0,00 · Total R$ 0,00</p>
      ${item.estado === "ESCOLHER" ? html`<p>Escolha o prêmio no Baú antes de pedir a entrega.</p>
        <${AppLink} className="lc-btn lc-btn-primary" href="/conta/beneficios">Escolher no Baú<//>`
      : !item.podeSolicitar ? html`<${AppLink} href=${`/pedidos/${item.pedidoId}`}>Ver pedido de entrega<//>`
      : html`<form onSubmit=${submit} className="lc-reward-address">
        ${[["nomeDestinatario", "Destinatário", 120], ["telefoneContato", "Telefone", 20],
          ["cep", "CEP", 9], ["logradouro", "Endereço", 160], ["numero", "Número", 20],
          ["complemento", "Complemento", 80], ["bairro", "Bairro", 80],
          ["cidade", "Cidade", 80], ["uf", "Estado (UF)", 2]].map(([name, label, max]) => html`
          <label key=${name}>${label}<input name=${name} required=${name !== "complemento"} maxLength=${max}
            value=${address[name] || ""} onChange=${e => setAddress(a => ({ ...a, [name]: e.target.value }))} /></label>`)}
        <button className="lc-btn lc-btn-primary" disabled=${busy}>${busy ? "Confirmando…" : "Confirmar entrega gratuita"}</button>
      </form>`}</section>` : html`<p role="status">Carregando recompensa…</p>`}
  </main>`;
}
