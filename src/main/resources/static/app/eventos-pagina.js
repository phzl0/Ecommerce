/** Página /eventos (22/12/2026): banner em carrossel igual ao da página inicial, calendário do mês com o fluxo
 *  dos quatro eventos fixos e os especiais, eventos acontecendo agora, os que vêm, os encerrados com resgate,
 *  os tipos de evento e "como funciona". Carregado sob demanda (main.js). Estilos em eventos-pagina.css. */
import { useEffect, useState } from "./vendor/react-bundle.js";
import { AppLink, currency, html, pontos } from "./common.js";
import { Icon } from "./experience.js";
import { XpBar, tempoAte } from "./jogo.js";
import { BannerCarousel } from "./carrossel.js";
import { SeloEvento, dia, estadoDoSelo, resgatar, useEventos } from "./eventos.js";
import { FluxoDoMes, TiposDeEvento, bannerDe, situacaoDe, tipoDe } from "./eventos-tipos.js";
import { OpiniaoEvento, useOpinioes } from "./eventos-opiniao.js";
import { PainelComunidade } from "./eventos-comunidade.js";

const RESGATE_MS = 7 * 864e5;
const hora = valor => { const d = new Date(valor); return `${dia(d)} às ${String(d.getHours()).padStart(2, "0")}h${String(d.getMinutes()).padStart(2, "0")}`; };

/** Primeiro banner fixo (o carrossel não muda de altura nem de título enquanto os eventos carregam). */
const BANNER_ABERTURA = { titulo: "Eventos LEVEL", subtitulo: "Um evento novo toda semana, mais especiais e datas do ano. Sem sorteio: cumpriu, ganhou.",
  destaque: "EVENTOS DA LOJA", imagemUrl: "/app/demo/banner-eventos.svg", tema: "eventos", ctaHref: "#eventos-fluxo", ctaLabel: "Ver o calendário" };

function bannerDoEvento(evento) {
  const tipo = tipoDe(evento);
  const aoVivo = situacaoDe(evento) === "ao-vivo";
  return { titulo: evento.titulo, subtitulo: evento.descricao, imagemUrl: bannerDe(evento), tema: `ev-${tipo.tema}`,
    destaque: aoVivo ? `AO VIVO · ${tipo.rotulo}` : `EM BREVE · ${dia(evento.inicio)} · ${tipo.rotulo}`,
    ctaHref: `#evento-${evento.id}`, ctaLabel: aoVivo ? "Participar" : "Ver detalhes" };
}

export function EventsPage({ auth, notifyGain }) {
  const dados = useEventos(auth);
  const opinioes = useOpinioes(auth);
  const [ocupado, setOcupado] = useState(null);
  const avisar = (titulo, texto) => notifyGain(titulo, texto, "prize");
  const aoResgatar = evento => resgatar(evento, { carregar: dados.carregar, setErro: dados.setErro, setOcupado, avisar });
  const lista = dados.eventos || [];
  const agora = Date.now();
  const aoVivo = lista.filter(e => e.estado === "Em andamento").sort((a, b) => new Date(a.fim) - new Date(b.fim));
  const proximos = lista.filter(e => e.estado === "Agendado").sort((a, b) => new Date(a.inicio) - new Date(b.inicio));
  const encerrados = lista.filter(e => e.estado === "Encerrado" && new Date(e.fim).getTime() + RESGATE_MS > agora)
    .sort((a, b) => new Date(b.fim) - new Date(a.fim)).slice(0, 4);
  const banners = [BANNER_ABERTURA, ...[...aoVivo, ...proximos].slice(0, 5).map(bannerDoEvento)];
  const cartao = evento => html`<${CartaoEvento} key=${evento.id} evento=${evento} auth=${auth}
    ocupado=${ocupado} onResgatar=${() => aoResgatar(evento)} opiniao=${opinioes.porEvento[evento.id]} aoOpinar=${opinioes.carregar} />`;
  const carregando = dados.eventos === null && !dados.erro;

  return html`<main className="lc-events-main">
    <${BannerCarousel} banners=${banners} rotulo="Eventos em destaque" />
    <section id="eventos" className="lc-page lc-events-page" aria-label="Eventos da loja">
      ${dados.erro ? html`<p className="lc-form-notice error" role="alert">${dados.erro}</p>` : null}
      ${carregando ? html`<div className="lc-evento-reserva" role="status">Carregando eventos…</div>`
        : html`
          <${FluxoDoMes} eventos=${lista} />
          <${Bloco} titulo="Acontecendo agora" icone="flame" id="eventos-agora">
            ${aoVivo.length ? aoVivo.map(cartao) : html`<p className="lc-evento-nenhum">Nenhum evento ao vivo agora.
              ${proximos[0] ? html` O próximo, <strong>${proximos[0].titulo}</strong>, começa em <strong>${tempoAte(proximos[0].inicio)?.texto}</strong>.` : null}</p>`}
          <//>
          ${proximos.length ? html`<${Bloco} titulo="Em breve" icone="clock" id="eventos-breve">${proximos.slice(0, 6).map(cartao)}<//>` : null}
          ${encerrados.length ? html`<${Bloco} titulo="Encerrados recentemente" icone="check" id="eventos-encerrados">${encerrados.map(cartao)}<//>` : null}`}
      <${TiposDeEvento} />
      <${ComoFunciona} />
    </section>
  </main>`;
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
    <div><dt>Compra mínima</dt><dd>${currency(evento.minimoCompra)} em produtos</dd></div>
    <div><dt>Limite por cliente</dt><dd>${pontos(evento.limiteXp)} XP</dd></div>
  </dl>`;
}

/** Cartão do evento na cor do tipo: situação, tempo, regras, selo com o progresso do cliente e a ação. */
function CartaoEvento({ evento, auth, ocupado, onResgatar, opiniao, aoOpinar }) {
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
    </div>
    <footer className="lc-ecard-acoes">
      ${auth.authenticated && evento.podeResgatar ? html`<button className="lc-btn lc-btn-primary" type="button"
          disabled=${ocupado !== null} onClick=${onResgatar}>${ocupado === evento.id ? "Resgatando…" : "Resgatar selo"}</button>`
        : auth.authenticated && evento.resgatado ? html`<strong className="lc-evento-fim">Selo na sua coleção</strong>`
        : situacao === "ao-vivo" ? html`<${AppLink} href=${destino} className="lc-btn lc-btn-primary">Comprar e ganhar XP<//>`
        : !auth.authenticated && situacao !== "encerrado" ? html`<a className="lc-btn lc-btn-ghost" href="/login?returnUrl=%2Feventos">Entre para participar</a>` : null}
    </footer>
    <${OpiniaoEvento} evento=${evento} resumo=${opiniao} auth=${auth} aoMudar=${aoOpinar} />
  </article>`;
}

function ComoFunciona() {
  return html`<section className="lc-evento-bloco lc-evento-como" aria-labelledby="eventos-como">
    <h2 id="eventos-como" className="lc-evento-titulo"><${Icon} name="help" />Como funciona</h2>
    <ol>
      <li><span aria-hidden="true"><${Icon} name="calendar" /></span><strong>Um evento por semana</strong>
        <small>Corrida XP, Comunidade, Ofertas e Combo se revezam no mês; especiais e sazonais entram por cima.</small></li>
      <li><span aria-hidden="true"><${Icon} name="cart" /></span><strong>Compre durante o evento</strong>
        <small>Vale a compra com pagamento aprovado dentro do período, acima do mínimo.</small></li>
      <li><span aria-hidden="true"><${Icon} name="star" /></span><strong>Ganhe XP multiplicado</strong>
        <small>O XP do evento conta para a meta do selo, até o limite por cliente.</small></li>
      <li><span aria-hidden="true"><${Icon} name="gift" /></span><strong>Resgate o selo</strong>
        <small>Bateu a meta, o selo fica pronto. Resgate até sete dias depois do fim.</small></li>
    </ol>
    <p>Sem sorteio: quem cumpre a meta ganha o selo. <a href="/regulamento">Ler o regulamento</a></p>
  </section>`;
}
