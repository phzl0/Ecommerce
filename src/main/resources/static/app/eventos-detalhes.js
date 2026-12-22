/** Janela de detalhes de um tipo de evento (22/12/2026), aberta pelo card vertical ao lado do calendário, pelo
 *  calendário e pelos cartões ao vivo da página /eventos. Carregada só ao abrir. Mostra a edição atual (ao vivo,
 *  a próxima ou a última), os ganhos, as edições passadas com os prêmios (selo e, na Missão da Comunidade, as
 *  linhas de chegada), como funciona e as avaliações. Sem regra nova: Corrida XP, Ofertas e Combo seguem a regra
 *  comum (XP do evento multiplicado nas compras). Estilos no fim de eventos-pagina.css. */
import React, { useEffect, useRef, useState } from "./vendor/react-bundle.js";
import { AppLink, currency, getJson, html, pontos } from "./common.js";
import { Icon } from "./experience.js";
import { XpBar, tempoAte } from "./jogo.js";
import { SeloEvento, dia, estadoDoSelo } from "./eventos.js";
import { TIPOS, situacaoDe } from "./eventos-tipos.js";
import { OpiniaoEvento } from "./eventos-opiniao.js";
import { nomeLinha, premioLinha } from "./eventos-podio.js";

/** XP do evento por real, antes do multiplicador (EventoSemanalService.pontos). */
const XP_EVENTO_POR_REAL = 10;
const RESGATE_MS = 7 * 864e5;
const media = valor => Number(valor || 0).toFixed(1).replace(".", ",");

function passosDe(tipo, edicao) {
  const mult = edicao?.multiplicador || 1;
  const meta = edicao ? `${pontos(edicao.metaXp)} XP do evento` : "a meta de XP do evento";
  const compra = edicao && Number(edicao.minimoCompra) > 0
    ? `Uma compra a partir de ${currency(edicao.minimoCompra)}, com pagamento aprovado, dentro do período.`
    : "Uma compra com pagamento aprovado dentro do período. Não precisa se inscrever.";
  if (tipo === "COMUNIDADE") return [
    ["users", "Meta da loja inteira", "Todas as compras aprovadas da loja no período somam para uma meta única."],
    ["cart", "Participa quem compra", compra],
    ["gift", "Linhas de chegada", "Em 25%, 50%, 75% e 100% da meta, cada linha dá o mesmo prêmio a todos que compraram no período."],
    ["user", "Grupo de até 6 (opcional)", "Até a largada, crie um grupo ou entre num. Batida a meta do grupo, cada membro que comprou ganha um prêmio extra."],
    ["clock", "Prêmios entregues sozinhos", "Os prêmios chegam até sete dias depois do fim; produtos vão para o seu Baú."],
  ];
  const passos = [
    ["cart", "Compre no período", compra],
    ["bolt", "XP do evento multiplicado", `Cada real rende ${pontos(XP_EVENTO_POR_REAL * mult)} XP do evento (${XP_EVENTO_POR_REAL} XP × ${mult}). Vale para qualquer produto da loja.`],
    ["star", "Conquiste o selo", `Ao chegar a ${meta}, o selo fica pronto para resgatar.`],
    ["clock", "Resgate em até 7 dias", "O selo pode ser resgatado até sete dias depois do fim do evento."],
  ];
  if (tipo === "OFERTAS") passos.splice(1, 0, ["tag", "Ofertas da semana", "As ofertas em destaque ficam na página de ofertas e também rendem o XP do evento."]);
  if (tipo === "COMBO") passos.splice(1, 0, ["gift", "Monte o seu kit", "Cada compra do período soma XP do evento: junte os itens que quiser."]);
  return passos;
}

/** Prêmios da Missão da Comunidade de uma edição (as linhas de chegada). */
function useLinhas(evento) {
  const [linhas, setLinhas] = useState(null);
  useEffect(() => {
    if (!evento || evento.tipo !== "COMUNIDADE") return undefined;
    let vivo = true;
    getJson(`/api/events/${evento.id}/community`).then(d => { if (vivo) setLinhas(d.linhas || []); }).catch(() => { if (vivo) setLinhas([]); });
    return () => { vivo = false; };
  }, [evento?.id]);
  return linhas;
}

function PremiosComunidade({ evento }) {
  const linhas = useLinhas(evento);
  if (!linhas?.length) return null;
  return html`<ul className="lc-evd-linhas">${linhas.map(l => html`<li key=${l.marco}>
    ${l.produtoImagem ? html`<img src=${l.produtoImagem} alt="" loading="lazy" decoding="async" />` : html`<span aria-hidden="true"><${Icon} name="gift" /></span>`}
    <small>${nomeLinha(l.marco)}</small><strong>${premioLinha(l)}</strong></li>`)}</ul>`;
}

function Edicao({ evento, auth, ocupado, onResgatar }) {
  const situacao = situacaoDe(evento);
  const estado = auth.authenticated ? estadoDoSelo(evento) : situacao === "agendado" ? "agendado" : "andamento";
  const xp = Math.min(evento.xp, evento.metaXp);
  const tempo = situacao === "ao-vivo" ? `Termina em ${tempoAte(evento.fim)?.texto}`
    : situacao === "agendado" ? `Começa em ${tempoAte(evento.inicio)?.texto}`
    : evento.podeResgatar ? `Resgate até ${dia(new Date(evento.fim).getTime() + RESGATE_MS)}` : `Encerrado em ${dia(evento.fim)}`;
  return html`<section className="lc-evd-edicao" data-situacao=${situacao} aria-labelledby="lc-evd-edicao">
    <header><small id="lc-evd-edicao">${situacao === "ao-vivo" ? "Edição ao vivo" : situacao === "agendado" ? "Próxima edição" : "Última edição"}</small>
      <span className="lc-ecard-situacao">${situacao === "ao-vivo" ? html`<i aria-hidden="true"></i>Ao vivo` : situacao === "agendado" ? "Em breve" : "Encerrado"}</span></header>
    <h3>${evento.titulo}</h3>
    <p>${evento.descricao}</p>
    <p className="lc-evd-tempo"><${Icon} name="clock" />${dia(evento.inicio)} – ${dia(evento.fim)} · <strong>${tempo}</strong></p>
    <div className="lc-ecard-selo">
      <${SeloEvento} evento=${evento} estado=${estado} />
      <div><small>Selo do evento</small><strong>${evento.selo}</strong>
        ${auth.authenticated && situacao !== "agendado" ? html`<span>${pontos(xp)} de ${pontos(evento.metaXp)} XP</span>
          <${XpBar} atual=${xp} total=${evento.metaXp} rotulo=${`Progresso para o selo ${evento.selo}`} />` : null}</div>
    </div>
    ${auth.authenticated && evento.podeResgatar ? html`<button className="lc-btn lc-btn-primary" type="button" disabled=${ocupado !== null}
        onClick=${() => onResgatar(evento)}>${ocupado === evento.id ? "Resgatando…" : "Resgatar selo"}</button>`
      : auth.authenticated && evento.resgatado ? html`<strong className="lc-evento-fim">Selo na sua coleção</strong>`
      : situacao === "ao-vivo" ? html`<${AppLink} href=${evento.tipo === "OFERTAS" ? "/ofertas" : "/catalogo"} className="lc-btn lc-btn-primary">Comprar e ganhar XP<//>` : null}
  </section>`;
}

function Ganhos({ edicao }) {
  if (!edicao) return null;
  const itens = [
    ["bolt", `${pontos(XP_EVENTO_POR_REAL * edicao.multiplicador)} XP`, "do evento por real gasto"],
    ["star", `${pontos(edicao.metaXp)} XP`, `para o selo ${edicao.selo}`],
    ["cart", Number(edicao.minimoCompra) > 0 ? currency(edicao.minimoCompra) : "1 compra", "para participar"],
    ["pulse", "Sem limite", "de XP do evento por cliente"],
  ];
  return html`<section className="lc-evd-bloco" aria-labelledby="lc-evd-ganhos">
    <h3 id="lc-evd-ganhos"><${Icon} name="gift" />Ganhos</h3>
    <ul className="lc-evd-ganhos">${itens.map(([icone, valor, texto]) => html`<li key=${texto}><${Icon} name=${icone} /><strong>${valor}</strong><small>${texto}</small></li>`)}</ul>
    ${edicao.tipo === "COMUNIDADE" ? html`<${PremiosComunidade} evento=${edicao} />` : null}
  </section>`;
}

function Passadas({ eventos, auth, opinioes }) {
  return html`<section className="lc-evd-bloco" aria-labelledby="lc-evd-passadas">
    <h3 id="lc-evd-passadas"><${Icon} name="refresh" />Edições passadas e prêmios</h3>
    ${eventos.length ? html`<ul className="lc-evd-passadas">${eventos.map(e => {
      const resumo = opinioes[e.id];
      return html`<li key=${e.id}>
        <${SeloEvento} evento=${e} estado=${auth.authenticated ? estadoDoSelo(e) : "conquistado"} />
        <div><strong>${e.titulo}</strong>
          <small>${dia(e.inicio)} – ${dia(e.fim)} · ${e.multiplicador}× XP · selo ${e.selo}</small>
          ${resumo?.avaliacoes ? html`<small className="lc-evd-nota"><${Icon} name="star" />${media(resumo.media)} (${resumo.avaliacoes}) · ${resumo.curtidas} curtidas</small>` : null}
          ${e.tipo === "COMUNIDADE" ? html`<${PremiosComunidade} evento=${e} />` : null}</div>
        ${auth.authenticated ? html`<em data-ok=${e.resgatado ? "sim" : null}>${e.resgatado ? "Selo conquistado" : e.podeResgatar ? "Pronto para resgatar" : "Sem selo"}</em>` : null}
      </li>`;
    })}</ul>` : html`<p className="lc-evd-vazio">Esta é a primeira edição. As próximas aparecem aqui, com os prêmios de cada uma.</p>`}
  </section>`;
}

export function DetalhesEvento({ tipo, eventos, auth, opinioes, aoOpinar, ocupado, onResgatar, aoFechar }) {
  const dialogo = useRef(null);
  useEffect(() => {
    const d = dialogo.current;
    if (d && !d.open) d.showModal();
    return () => { if (d?.open) d.close(); };
  }, []);
  const fechar = () => dialogo.current?.close();
  const info = TIPOS[tipo] || TIPOS.ESPECIAL;
  const doTipo = eventos.filter(e => (TIPOS[e.tipo] ? e.tipo : "ESPECIAL") === tipo);
  const porInicio = (a, b) => new Date(a.inicio) - new Date(b.inicio);
  const aoVivo = doTipo.filter(e => e.estado === "Em andamento").sort(porInicio)[0];
  const proximo = doTipo.filter(e => e.estado === "Agendado").sort(porInicio)[0];
  const encerrados = doTipo.filter(e => e.estado === "Encerrado").sort((a, b) => porInicio(b, a));
  const edicao = aoVivo || encerrados.find(e => e.podeResgatar) || proximo || encerrados[0];
  const passadas = encerrados.filter(e => e !== edicao).slice(0, 6);
  const avaliada = edicao && edicao.estado !== "Agendado" ? edicao : encerrados[0];

  return React.createPortal(html`<dialog className="lc-dialog lc-ev-detalhes" ref=${dialogo} aria-labelledby="lc-evd-titulo"
    onClose=${aoFechar} onClick=${event => { if (event.target === dialogo.current) fechar(); }}>
    <div className="lc-jogo-painel lc-evd" data-tema=${info.tema}>
      <header className="lc-evd-topo">
        <span className="lc-evd-icone" aria-hidden="true"><${Icon} name=${info.icone} /></span>
        <div><span className="lc-eyebrow">${info.fixo ? "Evento do mês" : "Evento"}</span><h2 id="lc-evd-titulo">${info.rotulo}</h2><p>${info.resumo}</p></div>
        <button type="button" className="lc-escolha-fechar" aria-label="Fechar" onClick=${fechar}>×</button>
      </header>
      ${edicao ? html`<${Edicao} evento=${edicao} auth=${auth} ocupado=${ocupado} onResgatar=${onResgatar} />`
        : html`<p className="lc-evd-vazio">Nenhuma edição marcada por enquanto. Fique de olho no calendário.</p>`}
      <${Ganhos} edicao=${edicao} />
      <${Passadas} eventos=${passadas} auth=${auth} opinioes=${opinioes} />
      <section className="lc-evd-bloco" aria-labelledby="lc-evd-como">
        <h3 id="lc-evd-como"><${Icon} name="help" />Como funciona</h3>
        <ol className="lc-evd-passos">${passosDe(tipo, edicao).map(([icone, titulo, texto], i) => html`<li key=${titulo}>
          <span aria-hidden="true"><${Icon} name=${icone} /></span><strong><em>${i + 1}</em>${titulo}</strong><small>${texto}</small></li>`)}</ol>
        <p className="lc-evd-vazio">Sem sorteio: quem cumpre a regra ganha. <a href="/regulamento">Ler o regulamento</a></p>
      </section>
      <section className="lc-evd-bloco lc-evd-opinioes" aria-labelledby="lc-evd-opinioes">
        <h3 id="lc-evd-opinioes"><${Icon} name="thumb" />Avaliações</h3>
        ${avaliada ? html`<small>${avaliada.titulo}</small>
          <${OpiniaoEvento} evento=${avaliada} resumo=${opinioes[avaliada.id]} auth=${auth} aoMudar=${aoOpinar} />`
          : html`<p className="lc-evd-vazio">As avaliações abrem quando a primeira edição começar.</p>`}
      </section>
    </div>
  </dialog>`, document.body);
}
