/** Baú, entrega de recompensa física, VIP, produtos digitais e benefícios da conta. Carregado só quando aberto. */
import { useEffect, useState } from "./vendor/react-bundle.js";
import {
  AppLink, buildLoginUrl, currency, getJson, html, postJson,
} from "./common.js";

function BauItems() {
  const [items, setItems] = useState([]);
  const [error, setError] = useState("");
  useEffect(() => {
    getJson("/api/account/bau").then(setItems).catch(() => setError("Não foi possível carregar o Baú."));
  }, []);
  return html`<section className="lc-bau-list" aria-label="Itens guardados no Baú">
    ${error ? html`<p role="alert">${error}</p>` : null}
    ${items.map(item => html`<article key=${item.id} className="lc-bau-item">
      ${item.imagem ? html`<img src=${item.imagem} alt="" loading="lazy" />` : html`<span aria-hidden="true">✦</span>`}
      <div><h2>${item.titulo}</h2><p>${item.fisico ? "Produto e entrega gratuitos" : "Selo da sua coleção VIP"}</p>
      ${item.podeSolicitar ? html`<${AppLink} className="lc-btn lc-btn-primary" href=${`/conta/bau/${item.id}/entrega`}>Solicitar entrega<//>`
        : item.pedidoId ? html`<${AppLink} href=${`/pedidos/${item.pedidoId}`}>Acompanhar pedido · ${item.estado}<//>`
        : html`<span>Na coleção</span>`}
      </div></article>`)}
  </section>`;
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
      ${!item.podeSolicitar ? html`<${AppLink} href=${`/pedidos/${item.pedidoId}`}>Ver pedido de entrega<//>`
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

export function VipPage({ auth }) {
  const [vip, setVip] = useState(null);
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(null);
  const refresh = () => getJson("/api/account/vip").then(setVip);
  useEffect(() => {
    if (auth.authenticated) refresh().catch(() => setError("Não foi possível carregar seu VIP."));
  }, [auth.authenticated]);
  async function claim(id) {
    if (busy !== null) return;
    setBusy(id);
    setError("");
    try {
      await postJson(`/api/account/vip/${id}/claim`, {});
      await refresh();
    } catch (e) { setError(e.message || "Não foi possível resgatar."); }
    finally { setBusy(null); }
  }
  return html`<main className="lc-page"><div className="lc-section-header"><h1>Meu VIP</h1>
    <${AppLink} href="/conta/beneficios">Meu Baú →<//></div>
    ${error ? html`<p role="alert" className="lc-form-notice error">${error}</p>` : null}
    ${!auth.authenticated ? html`<${AppLink} href=${buildLoginUrl()}>Entrar para ver meu VIP<//>`
      : vip ? html`<section className="lc-vip-overview"><h2>${vip.nivel}</h2><strong>${vip.pontos} pontos VIP</strong>
        <p>Compras, passe, missões e eventos ajudam você a progredir.</p>
        <p>${vip.expirado ? "Seu progresso expirou por inatividade. Participe novamente para recomeçar."
          : vip.validade ? `Mantenha sua atividade até ${new Date(vip.validade).toLocaleDateString("pt-BR")}.`
          : `O progresso expira após ${vip.diasInatividade} dias sem atividade elegível.`}</p>
        </section>
        <section className="lc-vip-levels" aria-label="Níveis VIP">
          ${vip.niveis.map(n => html`<article key=${n.id}><div><h2>${n.nome}</h2>
            <p>${n.pontos} pontos · ${n.premio}</p></div>
            <button className="lc-btn lc-btn-primary" disabled=${!n.disponivel || busy !== null}
              onClick=${() => claim(n.id)}>${n.resgatado ? "Recebido" : n.disponivel ? "Receber" : "Bloqueado"}</button></article>`)}
        </section>
        <h2>Histórico de pontos</h2>
        ${vip.historico.map((h, index) => html`<div key=${index} className="lc-summary-line">
          <span>${h.origem.startsWith("COMPRA") ? "Compra aprovada" : h.origem.startsWith("MISSAO") ? "Missão concluída"
            : h.origem.startsWith("EVENTO") ? "Evento" : "Bônus do passe"}</span><strong>+${h.pontos} pontos</strong></div>`)}
      ` : html`<p role="status">Carregando VIP…</p>`}
  </main>`;
}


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

export function BenefitsPage({ auth, onAuthRefresh, notify }) {
  const [collection, setCollection] = useState(null);
  const [error, setError] = useState("");
  const [applying, setApplying] = useState(null);
  useEffect(() => {
    if (!auth.authenticated) return;
    let active = true;
    getJson("/api/pass/rewards").then(data => { if (active) setCollection(data); })
      .catch(() => { if (active) setError("Não foi possível carregar seus benefícios."); });
    return () => { active = false; };
  }, [auth.authenticated]);

  async function apply(reward) {
    if (applying !== null) return;
    setApplying(reward.id);
    setError("");
    try {
      await postJson(`/api/pass/rewards/${reward.id}/apply`, {});
      onAuthRefresh();
      notify("Benefício aplicado", reward.titulo);
    } catch (failure) {
      setError(failure.message || "Não foi possível aplicar o benefício.");
    } finally {
      setApplying(null);
    }
  }

  return html`<main className="lc-page">
    <div className="lc-section-header">
      <h1>Meu Baú</h1><${AppLink} href="/conta">Voltar à conta<//>
    </div>
    ${error ? html`<p className="lc-form-notice error" role="alert">${error}</p>` : null}
    ${auth.ready && !auth.authenticated ? html`<${AppLink} href=${buildLoginUrl("/conta/beneficios")}
      className="lc-btn lc-btn-primary">Entrar para ver meus benefícios<//>` : null}
    ${auth.authenticated && !collection && !error ? html`<p role="status">Carregando benefícios…</p>` : null}
    ${auth.authenticated ? html`<${BauItems} />` : null}
    ${auth.authenticated && collection ? html`<section className="lc-checkout-card lc-benefit-list">
      ${collection.length === 0 ? html`<p>Você ainda não tem benefícios resgatados.</p><${AppLink} href="/passe">Ver passe →<//>` : null}
      ${collection.filter(reward => reward.tipo !== "Fisico").map(reward => html`<div key=${reward.id} className="lc-summary-line">
        <strong>${reward.titulo} · ${reward.tipo}</strong>
        ${!reward.ativo ? html`<span>Indisponível</span>`
          : reward.tipo === "Cupom" ? html`<span>
            <code>${reward.usado ? "Utilizado / reservado" : reward.codigo}</code>
            · ${currency(reward.valor)} em produtos a partir de ${currency(reward.minimo)} · até ${reward.validade}
          </span>`
          : ["Tema", "Avatar", "Badge"].includes(reward.tipo)
            ? html`<button type="button" className="lc-btn lc-btn-ghost" disabled=${applying !== null}
                onClick=${() => apply(reward)}>${applying === reward.id ? "Aplicando…" : "Aplicar benefício"}</button>`
            : html`<a href=${`/api/pass/rewards/${reward.id}/download`}>Baixar benefício</a>`}
      </div>`)}
    </section>` : null}
  </main>`;
}
