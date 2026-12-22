/** Página /eventos (22/12/2026): banner em carrossel igual ao da página inicial, calendário do mês com o fluxo
 *  dos quatro eventos fixos e os especiais e, ao lado, o card vertical com os 4 eventos do mês e a situação de cada
 *  um; só os eventos ao vivo ganham cartão (os próximos e os encerrados ficam no card vertical e na janela de
 *  detalhes de cada tipo, eventos-detalhes.js, carregada ao abrir). Depois, os tipos de evento e "como funciona".
 *  Carregado sob demanda (main.js). Estilos em eventos-pagina.css. */
import { useEffect, useState } from "./vendor/react-bundle.js";
import { AppLink, ProductCard, currency, getJson, html, pontos } from "./common.js";
import { Icon } from "./experience.js";
import { XpBar, tempoAte } from "./jogo.js";
import { BannerCarousel } from "./carrossel.js";
import { SeloEvento, dia, estadoDoSelo, resgatar, useEventos } from "./eventos.js";
import { FluxoDoMes, TIPOS, TiposDeEvento, bannerDe, situacaoDe, tipoDe } from "./eventos-tipos.js";
import { OpiniaoEvento, useOpinioes } from "./eventos-opiniao.js";
import { PainelComunidade } from "./eventos-comunidade.js";

const RESGATE_MS = 7 * 864e5;
const hora = valor => { const d = new Date(valor); return `${dia(d)} às ${String(d.getHours()).padStart(2, "0")}h${String(d.getMinutes()).padStart(2, "0")}`; };

/** Primeiro banner fixo (o carrossel não muda de altura nem de título enquanto os eventos carregam). */
const BANNER_ABERTURA = { titulo: "Eventos LEVEL", subtitulo: "Um evento novo toda semana, mais especiais e datas do ano. Sem sorteio: cumpriu, ganhou.",
  destaque: "EVENTOS DA LOJA", imagemUrl: "/app/demo/banner-eventos.svg", tema: "eventos", ctaHref: "#eventos-fluxo", ctaLabel: "Ver o calendário" };

function bannerDoEvento(evento) {
  const tipo = tipoDe(evento);
  return { titulo: evento.titulo, subtitulo: evento.descricao, imagemUrl: bannerDe(evento), tema: `ev-${tipo.tema}`,
    destaque: `AO VIVO · ${tipo.rotulo}`, ctaHref: `#evento-${evento.id}`, ctaLabel: "Participar" };
}

const chaveDoTipo = evento => (TIPOS[evento.tipo] ? evento.tipo : "ESPECIAL");

export function EventsPage({ auth, notifyGain }) {
  const dados = useEventos(auth);
  const opinioes = useOpinioes(auth);
  const [vitrines, setVitrines] = useState({});
  useEffect(() => {
    getJson("/api/events/products").then(lista => setVitrines(Object.fromEntries(lista.map(v => [v.eventoId, v.produtos])))).catch(() => {});
  }, []);
  const [ocupado, setOcupado] = useState(null);
  const [detalhe, setDetalhe] = useState(null);
  const abrir = tipo => import("./eventos-detalhes.js").then(m => setDetalhe({ Janela: m.DetalhesEvento, tipo }))
    .catch(() => dados.setErro("Não foi possível abrir os detalhes do evento."));
  const avisar = (titulo, texto) => notifyGain(titulo, texto, "prize");
  const aoResgatar = evento => resgatar(evento, { carregar: dados.carregar, setErro: dados.setErro, setOcupado, avisar });
  const lista = dados.eventos || [];
  const aoVivo = lista.filter(e => e.estado === "Em andamento").sort((a, b) => new Date(a.fim) - new Date(b.fim));
  const banners = [BANNER_ABERTURA, ...aoVivo.slice(0, 5).map(bannerDoEvento)];
  const cartao = evento => html`<${CartaoEvento} key=${evento.id} evento=${evento} auth=${auth} produtos=${vitrines[evento.id]}
      ocupado=${ocupado} onResgatar=${() => aoResgatar(evento)} opiniao=${opinioes.porEvento[evento.id]} aoOpinar=${opinioes.carregar}
      aoDetalhar=${() => abrir(chaveDoTipo(evento))} />
    ${vitrines[evento.id]?.length
      ? html`<${VitrineEvento} key=${`vitrine-${evento.id}`} evento=${evento} produtos=${vitrines[evento.id]} />` : null}`;
  const carregando = dados.eventos === null && !dados.erro;

  return html`<main className="lc-events-main">
    <${BannerCarousel} banners=${banners} rotulo="Eventos em destaque" />
    <section id="eventos" className="lc-page lc-events-page" aria-label="Eventos da loja">
      ${dados.erro ? html`<p className="lc-form-notice error" role="alert">${dados.erro}</p>` : null}
      ${carregando ? html`<div className="lc-evento-reserva" role="status">Carregando eventos…</div>`
        : html`
          <div className="lc-eventos-topo">
            <${FluxoDoMes} eventos=${lista} aoAbrir=${evento => abrir(chaveDoTipo(evento))} />
            <${EventosDoMes} eventos=${lista} aoAbrir=${abrir} />
          </div>
          <${Bloco} titulo="Acontecendo agora" icone="flame" id="eventos-agora">
            ${aoVivo.length ? aoVivo.map(cartao) : html`<p className="lc-evento-nenhum">Nenhum evento ao vivo agora. Veja no calendário quando começa o próximo.</p>`}
          <//>`}
      <${TiposDeEvento} />
      <${ComoFunciona} />
    </section>
    ${detalhe ? html`<${detalhe.Janela} tipo=${detalhe.tipo} eventos=${lista} auth=${auth} opinioes=${opinioes.porEvento}
      aoOpinar=${opinioes.carregar} ocupado=${ocupado} onResgatar=${aoResgatar} aoFechar=${() => setDetalhe(null)} />` : null}
  </main>`;
}

/** Card vertical ao lado do calendário: os 4 eventos fixos do mês, cada um com a situação (ao vivo, encerrado ou
 *  quando começa) e o botão que abre a janela de detalhes do tipo. */
function EventosDoMes({ eventos, aoAbrir }) {
  const hoje = new Date();
  const doMes = e => { const d = new Date(e.inicio); return d.getFullYear() === hoje.getFullYear() && d.getMonth() === hoje.getMonth(); };
  const fixos = Object.entries(TIPOS).filter(([, tipo]) => tipo.fixo);
  const edicaoDe = chave => {
    const doTipo = eventos.filter(e => e.tipo === chave);
    return doTipo.find(e => e.estado === "Em andamento")
      || doTipo.filter(doMes).sort((a, b) => new Date(b.inicio) - new Date(a.inicio)).find(e => e.estado === "Encerrado")
      || doTipo.filter(e => e.estado === "Agendado").sort((a, b) => new Date(a.inicio) - new Date(b.inicio))[0]
      || null;
  };
  return html`<aside className="lc-eventos-mes" aria-labelledby="eventos-mes">
    <h2 id="eventos-mes" className="lc-evento-titulo"><${Icon} name="flame" />Os 4 eventos do mês</h2>
    <ul>${fixos.map(([chave, tipo]) => {
      const edicao = edicaoDe(chave);
      const situacao = edicao ? situacaoDe(edicao) : "sem";
      return html`<li key=${chave} data-tema=${tipo.tema} data-situacao=${situacao}>
        <span className="lc-eventos-mes-icone" aria-hidden="true"><${Icon} name=${tipo.icone} /></span>
        <span className="lc-eventos-mes-texto"><strong>${tipo.rotulo}</strong>
          <small>${situacao === "ao-vivo" ? html`<i aria-hidden="true"></i>Ocorrendo agora · até ${dia(edicao.fim)}`
            : situacao === "encerrado" ? `Encerrado em ${dia(edicao.fim)}`
            : situacao === "agendado" ? `Começa ${dia(edicao.inicio)}` : "Sem data neste mês"}</small></span>
        <button type="button" className="lc-eventos-mes-ver" aria-label=${`Ver detalhes: ${tipo.rotulo}`} onClick=${() => aoAbrir(chave)}>
          Detalhes<${Icon} name="right" /></button>
      </li>`;
    })}</ul>
  </aside>`;
}

/** Faixa branca com os produtos em destaque do evento e o multiplicador em cada um. Só vitrine: o XP do evento
 *  vale para qualquer compra do período. */
function VitrineEvento({ evento, produtos }) {
  const tipo = tipoDe(evento);
  const selo = evento.multiplicador > 1 ? `${evento.multiplicador}x XP` : null;
  return html`<section className="lc-evento-vitrine lc-claro" data-tema=${tipo.tema} aria-label=${`Produtos em destaque: ${evento.titulo}`}>
    <header>
      <span className="lc-evento-vitrine-selo">${selo || tipo.rotulo}</span>
      <div><h3>${evento.estado === "Agendado" ? "Prepare-se para " : "Em destaque no "}${evento.titulo}</h3>
        <p>${selo ? `Compras no período rendem ${selo} do evento. Vale para qualquer produto da loja.` : "Cada compra no período soma para a meta da missão."}</p></div>
    </header>
    <div className="lc-evento-vitrine-lista">${produtos.map(produto => html`<${ProductCard} key=${produto.id} product=${produto} badge=${selo} />`)}</div>
  </section>`;
}

function Bloco({ titulo, icone, id, children }) {
  return html`<section className="lc-evento-bloco" aria-labelledby=${id}>
    <h2 id=${id} className="lc-evento-titulo"><${Icon} name=${icone} />${titulo}</h2>
    <div className="lc-evento-cartoes">${children}</div>
  </section>`;
}

/** Relógio em caixas (dias, horas, min, s), atualizado a cada segundo só enquanto falta tempo. */
function Relogio({ ate, rotulo }) {
  const [agora, setAgora] = useState(Date.now);
  const falta = Math.max(0, new Date(ate) - agora);
  useEffect(() => {
    if (falta <= 0) return undefined;
    const relogio = window.setInterval(() => setAgora(Date.now()), 1000);
    return () => window.clearInterval(relogio);
  }, [ate, falta > 0]);
  const partes = [[Math.floor(falta / 864e5), "dias"], [Math.floor(falta / 36e5) % 24, "h"],
    [Math.floor(falta / 6e4) % 60, "min"], [Math.floor(falta / 1e3) % 60, "s"]];
  const texto = tempoAte(ate, agora)?.texto || "encerrado";
  return html`<div className="lc-relogio" data-urgente=${falta < 864e5 ? "sim" : null}>
    <span className="lc-relogio-rotulo">${rotulo} <span className="lc-sr-only">${texto}</span></span>
    <span className="lc-relogio-caixas" aria-hidden="true">${partes.map(([valor, unidade]) => html`<span key=${unidade}>
      <strong>${String(valor).padStart(2, "0")}</strong><small>${unidade}</small></span>`)}</span>
  </div>`;
}

function Regras({ evento }) {
  return html`<dl className="lc-evento-regras">
    <div><dt>Período</dt><dd>${hora(evento.inicio)} – ${hora(evento.fim)}</dd></div>
    <div><dt>Para participar</dt><dd>${Number(evento.minimoCompra) > 0
      ? `Compras a partir de ${currency(evento.minimoCompra)} em produtos` : "Basta comprar 1 produto no período"}</dd></div>
    <div><dt>Selo</dt><dd>${pontos(evento.metaXp)} XP do evento</dd></div>
  </dl>`;
}

/** Cartão do evento na cor do tipo: situação, tempo, regras, selo com o progresso do cliente e a ação. */
function CartaoEvento({ evento, auth, produtos, ocupado, onResgatar, opiniao, aoOpinar, aoDetalhar }) {
  const tipo = tipoDe(evento);
  const situacao = situacaoDe(evento);
  const estado = auth.authenticated ? estadoDoSelo(evento) : situacao === "agendado" ? "agendado" : "andamento";
  const xp = Math.min(evento.xp, evento.metaXp);
  const destino = evento.tipo === "OFERTAS" ? "/ofertas" : "/catalogo";
  return html`<article id=${`evento-${evento.id}`} className="lc-ecard" data-tema=${tipo.tema} data-situacao=${situacao}
      aria-labelledby=${`evento-titulo-${evento.id}`}>
    <header className="lc-ecard-topo">
      <span className="lc-ecard-tipo"><${Icon} name=${tipo.icone} />${tipo.rotulo}</span>
      <span className="lc-ecard-situacao">${situacao === "ao-vivo" ? html`<i aria-hidden="true"></i>Ao vivo`
        : situacao === "agendado" ? `Começa ${dia(evento.inicio)}` : "Encerrado"}</span>
    </header>
    <div className="lc-ecard-corpo">
      <div className="lc-ecard-titulo">
        <h3 id=${`evento-titulo-${evento.id}`}>${evento.titulo}</h3>
        ${evento.multiplicador > 1 ? html`<strong className="lc-evento-mult">${evento.multiplicador}×<small>XP</small></strong>` : null}
      </div>
      <p>${evento.descricao}</p>
      ${situacao === "encerrado" ? html`<p className="lc-ecard-tempo"><${Icon} name="clock" />
          ${evento.podeResgatar ? html`Resgate até <strong>${dia(new Date(evento.fim).getTime() + RESGATE_MS)}</strong>` : "Evento encerrado"}</p>`
        : html`<${Relogio} ate=${situacao === "ao-vivo" ? evento.fim : evento.inicio} rotulo=${situacao === "ao-vivo" ? "Termina em" : "Começa em"} />`}
      <${Regras} evento=${evento} />
      ${evento.tipo === "COMUNIDADE" ? html`<${PainelComunidade} evento=${evento} auth=${auth} />` : null}
      <div className="lc-ecard-selo">
        <${SeloEvento} evento=${evento} estado=${estado} />
        <div><small>Selo do evento</small><strong>${evento.selo}</strong>
          ${auth.authenticated && situacao !== "agendado" ? html`<span>${pontos(xp)} de ${pontos(evento.metaXp)} XP</span>
            <${XpBar} atual=${xp} total=${evento.metaXp} rotulo=${`Progresso para o selo ${evento.selo}`} />` : null}</div>
      </div>
      <${Lendarios} produtos=${produtos} />
    </div>
    <footer className="lc-ecard-acoes">
      ${auth.authenticated && evento.podeResgatar ? html`<button className="lc-btn lc-btn-primary" type="button"
          disabled=${ocupado !== null} onClick=${onResgatar}>${ocupado === evento.id ? "Resgatando…" : "Resgatar selo"}</button>`
        : auth.authenticated && evento.resgatado ? html`<strong className="lc-evento-fim">Selo na sua coleção</strong>`
        : situacao === "ao-vivo" ? html`<${AppLink} href=${destino} className="lc-btn lc-btn-primary">Comprar e ganhar XP<//>`
        : !auth.authenticated && situacao !== "encerrado" ? html`<a className="lc-btn lc-btn-ghost" href="/login?returnUrl=%2Feventos">Entre para participar</a>` : null}
      <button type="button" className="lc-btn lc-btn-ghost" onClick=${aoDetalhar}>Ver detalhes</button>
    </footer>
    <${OpiniaoEvento} evento=${evento} resumo=${opiniao} auth=${auth} aoMudar=${aoOpinar} />
  </article>`;
}

/** Embaixo do selo: de 2 a 4 produtos do evento em miniatura, os de maior valor, com moldura lendária e brilho. */
function Lendarios({ produtos }) {
  const lista = [...(produtos || [])].sort((a, b) => Number(b.preco) - Number(a.preco)).slice(0, 4);
  if (lista.length < 2) return null;
  return html`<div className="lc-ecard-lendarios">
    <small>Lendários do evento</small>
    <ul>${lista.map((p, i) => html`<li key=${p.id} style=${{ "--i": i }}>
      <${AppLink} href=${`/produto/${p.id}`} title=${p.nome}>
        <img src=${p.imagemUrl} alt="" loading="lazy" decoding="async" /><span className="lc-sr-only">${p.nome}</span>
        <span className="lc-ecard-lendarios-brilho" aria-hidden="true"></span>
      <//></li>`)}</ul>
  </div>`;
}

const PASSOS = [
  ["calendar", "Um evento por semana", "Corrida XP, Missão da Comunidade, Semana de Ofertas e Combo Level se revezam no mês. Especiais e sazonais entram por cima, em datas do ano."],
  ["cart", "Compre 1 produto e participe", "Basta uma compra com pagamento aprovado dentro do período. Não precisa se inscrever nem gastar um valor mínimo (a não ser que o evento diga outro)."],
  ["bolt", "Ganhe XP do evento", "Cada real rende XP do evento, multiplicado pelo número do card (2x, 3x). Vale para qualquer produto da loja; os produtos em destaque são só sugestões."],
  ["star", "Sem limite por cliente", "Quanto mais você compra no período, mais XP de evento acumula. O XP do passe da temporada continua contando como sempre."],
  ["users", "Missão da Comunidade", "A loja inteira soma compras para bater a meta. Em 25%, 50%, 75% e 100% há uma linha de chegada, e cada uma dá um prêmio igual a todos que compraram no período."],
  ["user", "Grupo de até 6", "Opcional: até a largada, crie um grupo, entre com o código de um amigo ou num grupo aberto. Batida a meta do grupo, cada membro que comprou ganha um prêmio extra. O pódio mostra quem rende mais XP, só como reconhecimento."],
  ["gift", "Selos, XP, cupons e produtos", "Além do selo, os eventos podem dar XP do passe, cupom pessoal e produtos físicos ou digitais. Produtos vão para o seu Baú: o digital chega na hora em Meus digitais e o físico é entregue de graça."],
  ["clock", "Prazo para resgatar", "O selo e os prêmios ficam prontos até sete dias depois do fim do evento. Depois disso, o que não foi resgatado se perde."],
  ["thumb", "Dê a sua opinião", "Curta e avalie os eventos. A loja usa as notas e os comentários para montar os próximos."],
];

const PERGUNTAS = [
  ["Preciso me inscrever?", "Não. Comprou um produto durante o evento com o pagamento aprovado, já está participando. Na Missão da Comunidade, entrar num grupo é opcional."],
  ["E se eu cancelar ou devolver a compra?", "O XP do evento é recalculado: a compra cancelada ou reembolsada deixa de contar."],
  ["Existe sorteio ou chance de ganhar?", "Não. Toda recompensa é garantida para quem cumpre a regra: fez a meta, ganha o prêmio."],
  ["Dois eventos ao mesmo tempo contam juntos?", "Sim. Uma compra no período conta para todos os eventos que estiverem acontecendo."],
  ["Quem aparece no pódio do grupo?", "Só os membros do grupo, com o XP do evento de cada um. A foto de perfil aparece apenas para quem está no mesmo grupo."],
  ["Onde recebo os produtos dos prêmios?", "No Baú (Minha conta → Baú): clique em Receber. O físico pede o endereço para a entrega; o digital fica em Meus digitais."],
];

function ComoFunciona() {
  return html`<section className="lc-evento-bloco lc-evento-como" aria-labelledby="eventos-como">
    <h2 id="eventos-como" className="lc-evento-titulo"><${Icon} name="help" />Como funciona</h2>
    <ol>${PASSOS.map(([icone, titulo, texto], i) => html`<li key=${titulo}><span aria-hidden="true"><${Icon} name=${icone} /></span>
      <strong><em>${i + 1}</em>${titulo}</strong><small>${texto}</small></li>`)}</ol>
    <div className="lc-evento-perguntas">
      <h3>Perguntas rápidas</h3>
      ${PERGUNTAS.map(([pergunta, resposta]) => html`<details key=${pergunta}><summary>${pergunta}</summary><p>${resposta}</p></details>`)}
    </div>
    <p>Sem sorteio: quem cumpre a regra ganha. <a href="/regulamento">Ler o regulamento</a></p>
  </section>`;
}
