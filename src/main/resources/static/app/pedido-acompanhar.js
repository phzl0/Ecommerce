import { confirmar } from "./confirmar.js";
import { useEffect, useRef, useState } from "./vendor/react-bundle.js";
import { AppLink, currency, dataBr, getJson, html, orderStatusLabel, postJson } from "./common.js";
import { PhotoList, PhotoPicker } from "./fotos.js";
import { Returns } from "./devolucao.js";

const refundLabels = { PENDENTE: "Em análise", CONFIRMADO: "Confirmado", CANCELADO: "Não aprovado" };

export function OrderTimeline({ steps }) {
  if (!steps?.length) return null;
  const states = { FEITO: "concluído", ATUAL: "próxima etapa", PENDENTE: "pendente", CANCELADO: "" };
  return html`<ol className="lc-timeline" aria-label="Etapas do pedido">
    ${steps.map(step => html`<li key=${step.titulo} data-state=${step.estado} aria-current=${step.estado === "ATUAL" ? "step" : undefined}>
      <strong>${step.titulo}</strong>
      ${step.em ? html`<time>${new Date(step.em).toLocaleString("pt-BR", { day: "2-digit", month: "2-digit", hour: "2-digit", minute: "2-digit" })}</time>` : null}
      ${states[step.estado] ? html`<span className="lc-sr-only">, ${states[step.estado]}</span>` : null}
    </li>`)}
  </ol>`;
}

/** "Não recebi meu pedido": aparece quando a previsão de entrega já passou. */
function NotReceived({ data, url, notify, refresh }) {
  const [open, setOpen] = useState(false);
  const [relato, setRelato] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const key = useRef(crypto.randomUUID());
  const aberta = data.reclamacoes?.find(r => r.estado === "ABERTA");
  const ultima = data.reclamacoes?.find(r => r.estado === "RESOLVIDA");
  async function send(event) {
    event.preventDefault(); if (busy) return; setBusy(true); setError("");
    try {
      await postJson(`${url}/not-received`, { relato, chave: key.current });
      key.current = crypto.randomUUID(); setRelato(""); setOpen(false);
      await refresh(); notify("Reclamação aberta. A loja vai responder pelo atendimento do pedido.");
    } catch (e) { setError(e.message || "Não foi possível abrir a reclamação."); }
    finally { setBusy(false); }
  }
  if (aberta) return html`<div className="lc-claim lc-claim-open" role="status">
    <strong>Reclamação aberta: pedido não recebido</strong>
    <p>A loja responde até ${new Date(aberta.responderAte).toLocaleDateString("pt-BR")}. Se o pacote chegar antes, toque em "Recebi o pedido".</p>
    ${aberta.reembolsoAutomaticoEm ? html`<p>Sem resposta até ${new Date(aberta.reembolsoAutomaticoEm).toLocaleDateString("pt-BR")}, o reembolso total é aprovado automaticamente.</p>` : null}
  </div>`;
  return html`<div>
    ${data.entregaAte && !data.podeReclamarNaoRecebido && ["ENVIADO", "NA_FILA", "SEPARANDO", "CONFERIDO"].includes(data.rastreio.etapa)
      ? html`<p className="lc-checkout-note">Previsão de entrega: até ${dataBr(data.entregaAte)}. Se não chegar até lá, você poderá avisar aqui.</p>` : null}
    ${ultima ? html`<p className="lc-checkout-note">Reclamação encerrada: <strong>${ultima.resolucao}</strong>${ultima.resposta ? ` — ${ultima.resposta}` : ""}</p>` : null}
    ${data.podeReclamarNaoRecebido ? html`<div className="lc-claim">
      <p><strong>Seu pedido ainda não chegou?</strong> A previsão era até ${dataBr(data.entregaAte)}.</p>
      ${open ? html`<form className="lc-operation-form" onSubmit=${send}>
        ${error ? html`<p role="alert" className="lc-form-notice error">${error}</p>` : null}
        <label>Conte o que aconteceu<textarea required minLength="10" maxLength="1000" value=${relato}
          placeholder="Ex.: o rastreio parou há 5 dias e nada foi entregue."
          onChange=${e => setRelato(e.target.value)}></textarea></label>
        <p className="lc-checkout-note">A loja tem ${data.prazoRespostaDias} ${data.prazoRespostaDias === 1 ? "dia útil" : "dias úteis"} para responder: reenviar o pedido, reembolsar ou mostrar a comprovação da entrega.</p>
        <button className="lc-btn lc-btn-primary" disabled=${busy}>Enviar reclamação</button>
      </form>` : html`<button type="button" className="lc-btn lc-btn-ghost" onClick=${() => setOpen(true)}>Não recebi meu pedido</button>`}
    </div>` : null}
  </div>`;
}

/** Cancelar compra paga antes do envio: reembolso total em análise, envio bloqueado. */
function CancelPaid({ info, url, notify, refresh, onChanged }) {
  const [open, setOpen] = useState(false);
  const [impact, setImpact] = useState(null);
  const [motivo, setMotivo] = useState("");
  const [ciente, setCiente] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const key = useRef(crypto.randomUUID());
  if (!info) return null;
  if (info.solicitadoEm) return html`<div className="lc-claim lc-claim-open" role="status">
    <strong>Cancelamento solicitado em ${dataBr(info.solicitadoEm.slice(0, 10))}</strong>
    ${info.aprovado
      ? html`<p>O pedido não será enviado. O reembolso de ${currency(info.valor)} foi aprovado e volta para a mesma forma de pagamento.</p>`
      : html`<p>O pedido não será enviado. O reembolso de ${currency(info.valor)} está em análise e volta para a mesma forma de pagamento.${info.confirmarAte ? ` Se a loja não responder até ${dataBr(info.confirmarAte)}, ele é aprovado automaticamente.` : ""}</p>`}
  </div>`;
  if (!info.podeCancelar) return info.bloqueio && info.bloqueio.startsWith("Códigos") ? html`<p className="lc-checkout-note">${info.bloqueio}</p>` : null;
  async function start() {
    setOpen(true); setError(""); setImpact(null);
    try { setImpact(await getJson(`${url}/cancel-impact`)); }
    catch (e) { setError(e.message || "Não foi possível calcular o reembolso."); }
  }
  async function send(event) {
    event.preventDefault(); if (busy || !impact || !ciente) return; setBusy(true); setError("");
    try {
      await postJson(`${url}/cancel`, { motivo, chave: key.current, token: impact.token, ciente });
      setOpen(false); await refresh(); onChanged?.(); notify("Cancelamento solicitado. Você recebe um e-mail quando o reembolso for concluído.");
    } catch (e) { setError(e.message || "Não foi possível cancelar."); key.current = crypto.randomUUID(); start(); }
    finally { setBusy(false); }
  }
  return html`<div className="lc-claim">
    <p><strong>Desistiu?</strong> Enquanto o pedido não é enviado, você pode cancelar e receber ${currency(info.valor)} de volta.</p>
    ${open ? html`<form className="lc-operation-form" onSubmit=${send}>
      ${error ? html`<p role="alert" className="lc-form-notice error">${error}</p>` : null}
      <label>Motivo (opcional)<select value=${motivo} onChange=${e => setMotivo(e.target.value)}>
        <option value="">Prefiro não dizer</option><option>Comprei por engano</option><option>Encontrei mais barato</option>
        <option>Demora na entrega</option><option>Não preciso mais</option></select></label>
      ${impact ? html`<div className="lc-impact-notice" role="status"><p>Reembolso: <strong>${currency(impact.valor)}</strong>, na mesma forma de pagamento.</p><p>${impact.mensagem}</p></div>`
        : !error ? html`<p role="status">Calculando reembolso…</p>` : null}
      <label className="lc-impact-check"><input type="checkbox" required checked=${ciente} onChange=${e => setCiente(e.target.checked)} />Entendi: o pedido não será enviado e o progresso ganho com ele será retirado quando o reembolso for confirmado.</label>
      <div className="lc-inline-actions"><button className="lc-btn lc-btn-primary" disabled=${busy || !impact || !ciente}>Confirmar cancelamento</button>
      <button type="button" className="lc-btn lc-btn-ghost" onClick=${() => setOpen(false)}>Voltar</button></div>
    </form>` : html`<button type="button" className="lc-btn lc-btn-ghost" onClick=${start}>Cancelar compra</button>`}
  </div>`;
}

const starLabel = n => `${n} ${n === 1 ? "estrela" : "estrelas"}`;

/** Um produto do pedido: estrelas + comentário opcional; usa a mesma API da página do produto. */
function OrderReviewItem({ item, notify, refresh }) {
  const [nota, setNota] = useState(item.nota || 0);
  const [comentario, setComentario] = useState(item.comentario || "");
  const [fotos, setFotos] = useState(item.fotos || []);
  const [editing, setEditing] = useState(!item.nota);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  async function send(event) {
    event.preventDefault(); if (busy) return;
    if (!nota) { setError("Escolha de 1 a 5 estrelas."); return; }
    setBusy(true); setError("");
    try {
      await postJson(`/api/store/products/${item.produtoId}/reviews`, { nota, comentario: comentario.trim() || null, fotos });
      setEditing(false); await refresh(); notify("Avaliação enviada. Obrigado!");
    } catch (e) { setError(e.message || "Não foi possível enviar a avaliação."); }
    finally { setBusy(false); }
  }
  return html`<article className="lc-order-review">
    ${item.imagem ? html`<img src=${item.imagem} alt="" loading="lazy" />` : null}
    <div>
      <strong>${item.nome}</strong>
      ${!editing ? html`<p className="lc-order-review-done"><span aria-label=${starLabel(item.nota)}>${"★".repeat(item.nota)}${"☆".repeat(5 - item.nota)}</span>
          ${item.comentario ? html` · ${item.comentario}` : null}
          <button type="button" className="lc-link-button" onClick=${() => setEditing(true)}>Editar</button></p><${PhotoList} ids=${item.fotos} />`
        : html`<form onSubmit=${send}>
          <div className="lc-stars" role="radiogroup" aria-label=${`Nota para ${item.nome}`}>
            ${[1, 2, 3, 4, 5].map(n => html`<button type="button" key=${n} role="radio" aria-checked=${nota === n}
              aria-label=${starLabel(n)} className=${n <= nota ? "on" : ""} onClick=${() => setNota(n)}>★</button>`)}
          </div>
          <label>Comentário (opcional)<textarea maxLength="500" value=${comentario}
            placeholder="O que achou? Qualidade, tamanho, se chegou como esperado…" onChange=${e => setComentario(e.target.value)}></textarea></label>
          <${PhotoPicker} ids=${fotos} onChange=${setFotos} label="Fotos (opcional, aparecem na página do produto)" />
          ${error ? html`<p role="alert" className="lc-form-notice error">${error}</p>` : null}
          <button className="lc-btn lc-btn-primary" disabled=${busy}>Enviar avaliação</button>
        </form>`}
    </div>
  </article>`;
}

/** Pedido de avaliação depois da entrega (ou da liberação do digital). */
function OrderReviews({ items, notify, refresh, focus }) {
  const ref = useRef(null);
  useEffect(() => { if (focus && ref.current) { ref.current.scrollIntoView({ block: "start" }); ref.current.focus({ preventScroll: true }); } }, [focus]);
  if (!items?.length) return null;
  const faltam = items.filter(i => !i.nota).length;
  return html`<div className="lc-checkout-card lc-order-reviews" id="avaliar" ref=${ref} tabIndex="-1">
    <h3>${faltam ? "Avalie sua compra" : "Suas avaliações"}</h3>
    ${faltam ? html`<p className="lc-checkout-note">Sua nota aparece na página do produto e ajuda outros clientes a escolher. Avaliar também conta nas missões do passe.</p>` : null}
    ${items.map(i => html`<${OrderReviewItem} key=${i.produtoId} item=${i} notify=${notify} refresh=${refresh} />`)}
  </div>`;
}

/** Tudo que acontece depois da compra. {@code children}: produtos e endereço, entre a entrega e o atendimento. */
export function OrderOperation({ order, notify, onChanged, focusReview, children }) {
  const [data, setData] = useState(null);
  const [error, setError] = useState("");
  const [message, setMessage] = useState("");
  const [photos, setPhotos] = useState([]);
  const [busy, setBusy] = useState(false);
  const messageKey = useRef(crypto.randomUUID());
  const url = `/api/account/orders/${order.id}/operation`;
  async function refresh() { setData(await getJson(url)); }
  useEffect(() => {
    let active = true;
    getJson(url).then(value => { if (active) { setData(value); setError(""); } })
      .catch(() => { if (active) setError("Não foi possível carregar o acompanhamento."); });
    return () => { active = false; };
  }, [order]);

  async function sendMessage(event) {
    event.preventDefault();
    if (busy) return;
    setBusy(true); setError("");
    try {
      await postJson(`${url}/messages`, { mensagem: message, chave: messageKey.current, fotos: photos });
      setMessage(""); setPhotos([]); messageKey.current = crypto.randomUUID();
      await refresh(); notify("Mensagem enviada. Avisamos por e-mail quando a loja responder.");
    } catch (e) { setError(e.message || "Não foi possível enviar. Tente novamente."); }
    finally { setBusy(false); }
  }
  async function confirmReceipt() {
    if (busy) return;
    if (!await confirmar({ title: "Você recebeu o pedido?", text: "Confirme só se todos os itens chegaram. O pedido passa para Entregue, e os prazos de devolução e troca começam a contar.", confirm: "Sim, recebi", cancel: "Ainda não" })) return;
    setBusy(true); setError("");
    try { await postJson(`${url}/received`, {}); await refresh(); notify("Recebimento confirmado. Obrigado!"); onChanged?.(); }
    catch (e) { setError(e.message || "Não foi possível confirmar o recebimento."); }
    finally { setBusy(false); }
  }

  return html`<section className="lc-order-operation" aria-label="Acompanhamento e atendimento">
    ${error ? html`<p role="alert" className="lc-form-notice error">${error}</p>` : null}
    ${data ? html`<div className="lc-checkout-card"><h2>Acompanhamento</h2>
      <${OrderTimeline} steps=${data.etapas} />
      ${data.rastreio.transportadora ? html`<p>${data.rastreio.transportadora} · <strong>${data.rastreio.codigo}</strong></p>` : null}
      ${data.rastreio.url ? html`<a className="lc-btn lc-btn-ghost" href=${data.rastreio.url} target="_blank" rel="noopener noreferrer">Rastrear entrega ↗</a>` : null}
      ${data.pacotes?.length ? html`<ul className="lc-pacotes" aria-label="Pacotes de vendedores parceiros">
        ${data.pacotes.map(pc => html`<li key=${pc.loja}><strong>Pacote de ${pc.loja}</strong>
          <span>${pc.etapa === "A_ENVIAR" ? "Aguardando envio do vendedor" : pc.etapa === "ENVIADO" ? "Enviado" : "Entregue"}</span>
          ${pc.codigo ? html`<span>${pc.transportadora} · <b>${pc.codigo}</b></span>` : null}
          ${pc.url ? html`<a href=${pc.url} target="_blank" rel="noopener noreferrer">Rastrear ↗</a>` : null}</li>`)}
      </ul>` : null}
      ${data.podeConfirmarRecebimento ? html`<div className="lc-receive-confirm">
        <p>Já chegou? Confirme o recebimento para concluir o pedido.</p>
        <button type="button" className="lc-btn lc-btn-primary" disabled=${busy} onClick=${confirmReceipt}>Recebi o pedido</button>
      </div>` : null}
      <${NotReceived} data=${data} url=${url} notify=${notify} refresh=${refresh} />
      <${CancelPaid} info=${data.cancelamento} url=${url} notify=${notify} refresh=${refresh} onChanged=${onChanged} />
      ${data.digitais.length ? html`<h3>Conteúdo digital</h3><ul>${data.digitais.map((item, index) => html`<li key=${index}>${item.titulo} · ${item.estado === "LIBERADO" ? "Disponível" : item.estado === "REVOGADO" ? "Acesso revogado" : "Aguardando pagamento"}</li>`)}</ul>` : null}
    </div>
    <${OrderReviews} items=${data.avaliacoes} notify=${notify} refresh=${refresh} focus=${focusReview} />`
      : !error ? html`<p role="status">Carregando acompanhamento…</p>` : null}
    ${children}
    ${data ? html`
      <${Returns} data=${data} url=${url} notify=${notify} refresh=${refresh} />
      ${data.pedidoOrigemId ? html`<div className="lc-checkout-card"><h2>Pedido de troca</h2><p>Sem nova cobrança e sem novos ganhos de XP, VIP e eventos.</p><${AppLink} href=${`/pedidos/${data.pedidoOrigemId}`}>Ver pedido original<//></div>` : null}
      ${data.trocas.length ? html`<div className="lc-checkout-card"><h2>Pedidos de troca</h2>${data.trocas.map(item => html`<p key=${item.id}><${AppLink} href=${`/pedidos/${item.id}`}>${item.numero} · ${orderStatusLabel(item.status)}<//></p>`)}</div>` : null}
      ${data.reembolsos.length ? html`<div className="lc-checkout-card"><h2>Reembolsos</h2><p>Total confirmado: ${currency(data.valorReembolsado)}</p>
        ${data.reembolsos.map(item => html`<article className="lc-service-entry" key=${item.id}><strong>${currency(item.valor)} · ${refundLabels[item.estado] || item.estado}</strong>
          <p>${item.impacto}</p>${item.analiseBeneficios ? html`<p>Benefícios resgatados em análise pela equipe.</p>` : null}</article>`)}</div>` : null}
      <div className="lc-checkout-card"><h2>Precisa de ajuda com este pedido?</h2><form className="lc-operation-form" onSubmit=${sendMessage}>
        <label>Mensagem para a loja<textarea required minLength="2" maxLength="2000" value=${message} onChange=${e => setMessage(e.target.value)}></textarea></label>
        <${PhotoPicker} ids=${photos} onChange=${setPhotos} />
        <button className="lc-btn lc-btn-primary" disabled=${busy}>Enviar mensagem</button></form>
        ${data.mensagens.map(item => html`<article key=${item.id} className="lc-service-entry"><strong>${item.autor}</strong><time>${new Date(item.criadoEm).toLocaleString("pt-BR")}</time><p>${item.mensagem}</p><${PhotoList} ids=${item.fotos} /></article>`)}
      </div>` : null}
  </section>`;
}
