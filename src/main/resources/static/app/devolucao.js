import { useEffect, useRef, useState } from "./vendor/react-bundle.js";
import { currency, dataBr, getJson, html, postJson, pontos } from "./common.js";
import { PhotoList, PhotoPicker } from "./fotos.js";

/** {@code arrependimento}: só dentro dos 7 dias; os demais problemas aceitam troca até 90 dias. */
const REASONS = [
  { label: "Me arrependi da compra", arrependimento: true, solutions: ["DEVOLUCAO"] },
  { label: "O tamanho ou modelo não serviu", arrependimento: true, solutions: ["TROCA", "DEVOLUCAO"] },
  { label: "Veio com defeito ou parou de funcionar", solutions: ["TROCA", "DEVOLUCAO"] },
  { label: "Chegou danificado", solutions: ["TROCA", "DEVOLUCAO"] },
  { label: "Recebi um produto diferente", solutions: ["TROCA", "DEVOLUCAO"] },
  { label: "Faltou uma parte ou acessório", solutions: ["TROCA", "DEVOLUCAO"] },
];
const SOLUTIONS = {
  TROCA: ["Quero outro produto", "Enviamos a troca depois de receber e conferir."],
  DEVOLUCAO: ["Quero meu dinheiro de volta", "O valor volta para a mesma forma de pagamento."],
};
const NEXT = {
  SOLICITADA: "A loja está analisando. Aguarde a resposta antes de enviar o produto.",
  AUTORIZADA: "Embale o produto e siga as instruções de postagem. O frete é por nossa conta.",
  RECEBIDA: "Recebemos e conferimos o produto. Agora cuidamos da solução.",
  CONCLUIDA: "Tudo certo por aqui.",
};
const STATES = { SOLICITADA: "Em análise", AUTORIZADA: "Aprovada", RECEBIDA: "Produto recebido", CONCLUIDA: "Concluída", RECUSADA: "Não aprovada" };
const ORDER = ["SOLICITADA", "AUTORIZADA", "RECEBIDA", "CONCLUIDA"];

/** Opção única, com o jeito de navegar por teclado dos campos de rádio. */
function Choice({ name, checked, onChange, disabled, title, note }) {
  return html`<label className="lc-choice" data-checked=${checked} data-disabled=${disabled}>
    <input type="radio" name=${name} checked=${checked} disabled=${disabled} onChange=${onChange} />
    <span><strong>${title}</strong>${note ? html`<small>${note}</small>` : null}</span></label>`;
}

function ReturnForm({ data, items, url, notify, refresh, close }) {
  const single = items.length === 1 && items[0].disponivel === 1;
  const steps = single ? ["motivo", "solucao", "revisar"] : ["produto", "motivo", "solucao", "revisar"];
  const [index, setIndex] = useState(0);
  const [itemId, setItemId] = useState(items.length === 1 ? items[0].id : null);
  const [quantity, setQuantity] = useState(1);
  const [reason, setReason] = useState(null);
  const [solution, setSolution] = useState("");
  const [detail, setDetail] = useState("");
  const [photos, setPhotos] = useState([]);
  const [impact, setImpact] = useState(null);
  const [agreed, setAgreed] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const key = useRef(crypto.randomUUID());
  const title = useRef(null);
  const step = steps[index];
  const item = items.find(value => value.id === itemId);
  const open = limit => !limit || new Date() < new Date(limit);
  const canReturn = open(data.prazoDevolucaoAte);
  const solutions = reason ? reason.solutions.filter(type => type === "TROCA" || canReturn) : [];
  const detailOk = reason?.arrependimento || detail.trim().length >= 10;
  const ready = { produto: Boolean(item), motivo: Boolean(reason), solucao: Boolean(solution) && detailOk, revisar: Boolean(impact) && agreed }[step];

  useEffect(() => { title.current?.focus(); }, [index]);
  async function loadImpact() {
    setImpact(null); setAgreed(false);
    try { setImpact(await getJson(`${url}/impact?itemId=${itemId}&quantidade=${quantity}`)); }
    catch { setError("Não foi possível calcular os valores. Volte uma etapa e tente de novo."); }
  }
  function pickReason(value) {
    setReason(value);
    const allowed = value.solutions.filter(type => type === "TROCA" || canReturn);
    setSolution(allowed.length === 1 ? allowed[0] : "");
  }
  async function next(event) {
    event.preventDefault();
    if (busy || !ready) return;
    setError("");
    if (step !== "revisar") {
      if (steps[index + 1] === "revisar") loadImpact();
      setIndex(index + 1);
      return;
    }
    setBusy(true);
    try {
      const text = detail.trim();
      await postJson(`${url}/requests`, { itemId, quantidade: quantity, tipo: solution, motivo: text ? `${reason.label}: ${text}` : reason.label,
        chave: key.current, token: impact.token, ciente: agreed, fotos: photos });
      await refresh();
      notify("Pedido enviado. Avisamos por e-mail quando a loja responder.");
      close();
    } catch (failure) {
      setError(failure.message || "Não foi possível enviar. Tente novamente.");
      loadImpact();
      setBusy(false);
    }
  }

  return html`<form className="lc-return-form" onSubmit=${next}>
    <p className="lc-return-step">Etapa ${index + 1} de ${steps.length}</p>
    <h3 ref=${title} tabIndex="-1">${{ produto: "Qual produto?", motivo: "O que aconteceu?", solucao: "Como podemos resolver?", revisar: "Confira e envie" }[step]}</h3>
    ${step === "produto" ? html`<div className="lc-choices" role="radiogroup" aria-label="Produto">
        ${items.map(value => html`<${Choice} key=${value.id} name="item" checked=${value.id === itemId} title=${value.nome}
          onChange=${() => { setItemId(value.id); setQuantity(1); }} />`)}</div>
        ${item?.disponivel > 1 ? html`<label className="lc-return-field">Quantas unidades?<select value=${quantity} onChange=${e => setQuantity(Number(e.target.value))}>
          ${Array.from({ length: item.disponivel }, (_, n) => html`<option key=${n} value=${n + 1}>${n + 1}</option>`)}</select></label>` : null}`
    : step === "motivo" ? html`<div className="lc-choices" role="radiogroup" aria-label="Motivo">
        ${REASONS.map(value => {
          const late = value.arrependimento && !canReturn;
          return html`<${Choice} key=${value.label} name="motivo" checked=${reason === value} disabled=${late} title=${value.label}
            note=${late ? `O prazo terminou em ${dataBr(data.prazoDevolucaoAte)}.` : null} onChange=${() => pickReason(value)} />`;
        })}</div>`
    : step === "solucao" ? html`<div className="lc-choices" role="radiogroup" aria-label="Solução">
        ${solutions.map(type => html`<${Choice} key=${type} name="solucao" checked=${solution === type} title=${SOLUTIONS[type][0]} note=${SOLUTIONS[type][1]}
          onChange=${() => setSolution(type)} />`)}</div>
        <label className="lc-return-field">${reason.arrependimento ? "Quer contar mais? (opcional)" : "Conte o que aconteceu"}
          <textarea minLength=${reason.arrependimento ? undefined : 10} maxLength="900" required=${!reason.arrependimento} value=${detail}
            placeholder="Quanto mais detalhes, mais rápida a análise." onChange=${e => setDetail(e.target.value)}></textarea></label>
        <${PhotoPicker} ids=${photos} onChange=${setPhotos} label="Fotos do produto (opcional, ajudam na análise)" />`
    : html`<dl className="lc-return-review">
        <div><dt>Produto</dt><dd>${quantity}x ${item.nome}</dd></div>
        <div><dt>Motivo</dt><dd>${reason.label}${detail.trim() ? html`<br />${detail.trim()}` : null}</dd></div>
        <div><dt>Solução</dt><dd>${SOLUTIONS[solution][0]}</dd></div>
        ${solution === "DEVOLUCAO" && impact ? html`<div><dt>Valor estimado</dt><dd>${currency(impact.valor)}, sem o frete da entrega. A loja confirma o valor final.</dd></div>` : null}
        <div><dt>Frete de volta</dt><dd>Por nossa conta</dd></div></dl>
        ${impact ? html`<div className="lc-impact-notice">
          ${solution === "TROCA" ? html`<p>A troca não gera novos XP, pontos VIP ou pontos de eventos. Se a solução mudar para reembolso, o progresso será recalculado:</p>` : null}
          <p>${impact.mensagem}</p>
          ${impact.eventos.length ? html`<ul>${impact.eventos.map(e => html`<li key=${e.id}>${e.titulo}: ${pontos(e.antes)} → ${pontos(e.depois)} pontos</li>`)}</ul>` : null}
        </div>` : !error ? html`<p role="status">Calculando valores…</p>` : null}
        <label className="lc-check"><input type="checkbox" checked=${agreed} disabled=${!impact} onChange=${e => setAgreed(e.target.checked)} />
          <span>Entendi como ficam o reembolso, a troca e o meu progresso.</span></label>`}
    ${error ? html`<p role="alert" className="lc-form-notice error">${error}</p>` : null}
    <div className="lc-inline-actions">
      <button className="lc-btn lc-btn-primary" disabled=${!ready || busy}>${step === "revisar" ? busy ? "Enviando…" : "Enviar pedido" : "Continuar"}</button>
      <button type="button" className="lc-btn lc-btn-ghost" onClick=${() => { setError(""); index ? setIndex(index - 1) : close(); }}>${index ? "Voltar" : "Cancelar"}</button>
    </div>
  </form>`;
}

function ReturnEntry({ request, items }) {
  const reached = ORDER.indexOf(request.estado);
  return html`<article className="lc-service-entry">
    <strong>${request.tipo === "TROCA" ? "Troca" : "Devolução"} nº ${request.id} · ${STATES[request.estado] || request.estado}</strong>
    ${reached >= 0 ? html`<ol className="lc-return-progress" aria-label="Andamento">${ORDER.map((state, n) => html`<li key=${state} data-done=${n <= reached}
      aria-current=${n === reached ? "step" : undefined}>${STATES[state]}</li>`)}</ol>` : null}
    ${NEXT[request.estado] ? html`<p>${NEXT[request.estado]}</p>` : null}
    ${request.codigoPostagem ? html`<p className="lc-return-code">Código de postagem: <strong>${request.codigoPostagem}</strong><br />Poste até ${dataBr(request.postarAte)}. O frete é por conta da loja.</p>` : null}
    ${request.resposta ? html`<p><strong>Resposta da loja:</strong> ${request.resposta}</p>` : null}
    <p className="lc-checkout-note">${request.quantidade}x ${items.find(item => item.id === request.itemId)?.nome || "produto"} · ${request.motivo}</p>
    <${PhotoList} ids=${request.fotos} />
  </article>`;
}

/** Devolução e troca: andamento das que existem e o passo a passo para abrir uma nova. */
export function Returns({ data, url, notify, refresh }) {
  const [open, setOpen] = useState(false);
  const items = data.itens.filter(item => item.disponivel > 0);
  const allowed = data.podeSolicitar && items.length > 0;
  if (!allowed && !data.solicitacoes.length) return null;
  return html`<section className="lc-checkout-card" aria-labelledby="devolucao">
    <h2 id="devolucao">Devolução e troca</h2>
    ${data.solicitacoes.map(request => html`<${ReturnEntry} key=${request.id} request=${request} items=${data.itens} />`)}
    ${!allowed ? null : open ? html`<${ReturnForm} data=${data} items=${items} url=${url} notify=${notify} refresh=${refresh} close=${() => setOpen(false)} />`
      : html`<p>${data.prazoDevolucaoAte ? `Você pode devolver até ${dataBr(data.prazoDevolucaoAte)} ou pedir troca por defeito até ${dataBr(data.prazoTrocaAte)}.`
          : "Não gostou ou veio com problema? Você tem 7 dias depois da entrega para devolver e 90 para trocar por defeito."} O frete de volta é por nossa conta.</p>
        <button type="button" className="lc-btn lc-btn-ghost" onClick=${() => setOpen(true)}>Devolver ou trocar</button>`}
  </section>`;
}
