/** Página /eventos: banner com arte animada, evento ao vivo em destaque com relógio, próximos, encerrados que ainda
 *  podem ser resgatados, selos e "como funciona". Carregado sob demanda (main.js). Estilos no fim de eventos.css. */
import { useEffect, useState } from "./vendor/react-bundle.js";
import { AppLink, currency, html, pontos } from "./common.js";
import { Icon } from "./experience.js";
import { XpBar, tempoAte } from "./jogo.js";
import { GradeSelos, SeloEvento, destaqueDoEvento, dia, estadoDoSelo, resgatar, useEventos } from "./eventos.js";

const RESGATE_MS = 7 * 864e5;
const hora = valor => { const d = new Date(valor); return `${dia(d)} às ${String(d.getHours()).padStart(2, "0")}h${String(d.getMinutes()).padStart(2, "0")}`; };

export function EventsPage({ auth, notifyGain }) {
  const dados = useEventos(auth);
  const [ocupado, setOcupado] = useState(null);
  const avisar = (titulo, texto) => notifyGain(titulo, texto, "prize");
  const aoResgatar = evento => resgatar(evento, { carregar: dados.carregar, setErro: dados.setErro, setOcupado, avisar });
  const lista = dados.eventos || [];
  const agora = Date.now();
  const aoVivo = lista.filter(e => e.estado === "Em andamento").sort((a, b) => new Date(a.fim) - new Date(b.fim));
  const proximos = lista.filter(e => e.estado === "Agendado").sort((a, b) => new Date(a.inicio) - new Date(b.inicio));
  const encerrados = lista.filter(e => e.estado === "Encerrado" && new Date(e.fim).getTime() + RESGATE_MS > agora)
    .sort((a, b) => new Date(b.fim) - new Date(a.fim)).slice(0, 4);
  const [destaque, ...outrosAoVivo] = aoVivo;
  const cartao = (evento, extra = {}) => html`<${CartaoMini} key=${evento.id} evento=${evento} auth=${auth}
    ocupado=${ocupado} onResgatar=${() => aoResgatar(evento)} ...${extra} />`;

  return html`<main className="lc-events-main">
    <header className="lc-rewards-banner lc-events-banner">
      <div className="lc-page lc-rewards-banner-content com-arte">
        <div>
          <span className="lc-eyebrow">LEVEL REWARDS</span>
          <h1>Eventos da loja</h1>
          <p>Durante o evento suas compras rendem XP extra. Bata a meta e o selo entra na sua coleção.</p>
        </div>
        <${BannerEventoArte} mult=${destaque?.multiplicador || 2} />
      </div>
      <span className="lc-banner-degrade" aria-hidden="true"></span>
    </header>
    <section id="eventos" className="lc-page lc-events-page" aria-label="Eventos da loja">
      ${dados.erro ? html`<p className="lc-form-notice error" role="alert">${dados.erro}</p>` : null}
      ${dados.eventos === null && !dados.erro ? html`<div className="lc-evento-reserva" role="status">Carregando eventos…</div>
          <div className=${`lc-evento-reserva-selos${auth.authenticated || (!auth.ready && document.querySelector('meta[name="lc-sessao"]')) ? " com-conta" : ""}`} aria-hidden="true"></div>`
        : html`
          ${destaque ? html`<${EventoDestaque} evento=${destaque} auth=${auth} ocupado=${ocupado} onResgatar=${() => aoResgatar(destaque)} />`
            : html`<${SemEventoAoVivo} proximo=${proximos[0]} />`}
          ${outrosAoVivo.length ? html`<${Bloco} titulo="Também ao vivo" icone="pulse">${outrosAoVivo.map(e => cartao(e))}<//>` : null}
          ${proximos.length ? html`<${Bloco} titulo="Próximos eventos" icone="clock">${proximos.map(e => cartao(e))}<//>` : null}
          ${encerrados.length ? html`<${Bloco} titulo="Encerrados recentemente" icone="check">${encerrados.map(e => cartao(e))}<//>` : null}
          ${auth.authenticated ? html`<${GradeSelos} ...${dados} />`
            : html`<section className="lc-evento-bloco" aria-labelledby="eventos-selos">
                <h2 id="eventos-selos" className="lc-evento-titulo"><${Icon} name="shield" />Seus selos</h2>
                <div className="lc-evento-entrar"><p>Entre para acompanhar seu XP nos eventos e guardar os selos que conquistar.</p>
                  <a className="lc-btn lc-btn-primary" href="/login?returnUrl=%2Feventos">Entrar</a></div>
              </section>`}`}
      <${ComoFunciona} />
    </section>
  </main>`;
}

function Bloco({ titulo, icone, children }) {
  const id = `eventos-${titulo.toLowerCase().replace(/\s+/g, "-")}`;
  return html`<section className="lc-evento-bloco" aria-labelledby=${id}>
    <h2 id=${id} className="lc-evento-titulo"><${Icon} name=${icone} />${titulo}</h2>
    <div className="lc-evento-lista">${children}</div>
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

/** Selo e progresso do cliente no evento, com o botão de resgate. */
function ProgressoSelo({ evento, auth, ocupado, onResgatar }) {
  const estado = auth.authenticated ? estadoDoSelo(evento) : evento.estado === "Agendado" ? "agendado" : "andamento";
  const xp = Math.min(evento.xp, evento.metaXp);
  return html`<div className="lc-evento-selo">
    <${SeloEvento} evento=${evento} estado=${estado} grande />
    <span className="lc-evento-selo-nome"><small>Selo do evento</small><strong>${evento.selo}</strong></span>
    ${!auth.authenticated ? html`<a href="/login?returnUrl=%2Feventos">Entre para acompanhar seu XP →</a>`
      : html`<div className="lc-evento-meta">
          <span>${pontos(xp)} de ${pontos(evento.metaXp)} XP para o selo</span>
          <${XpBar} atual=${xp} total=${evento.metaXp} rotulo="Progresso para o selo do evento" />
        </div>
        ${estado === "agendado" ? html`<p className="lc-evento-fim">O selo abre quando o evento começar.</p>`
          : evento.resgatado ? html`<strong className="lc-evento-fim">${estado === "conquistado" ? "Selo na sua coleção" : "Selo indisponível após ajuste de XP"}</strong>`
          : html`<button className="lc-btn lc-btn-primary" type="button" disabled=${!evento.podeResgatar || ocupado !== null} onClick=${onResgatar}>
              ${ocupado === evento.id ? "Resgatando…" : "Resgatar selo"}</button>`}`}
  </div>`;
}

function Regras({ evento }) {
  return html`<dl className="lc-evento-regras">
    <div><dt>Período</dt><dd>${hora(evento.inicio)} – ${hora(evento.fim)}</dd></div>
    <div><dt>Compra mínima</dt><dd>${currency(evento.minimoCompra)} em produtos</dd></div>
    <div><dt>Limite por cliente</dt><dd>${pontos(evento.limiteXp)} XP</dd></div>
  </dl>`;
}

function EventoDestaque({ evento, auth, ocupado, onResgatar }) {
  return html`<article className="lc-evento-destaque" data-destaque=${destaqueDoEvento(evento)} aria-labelledby=${`evento-${evento.id}`}>
    <div className="lc-evento-destaque-info">
      <span className="lc-evento-aovivo"><i aria-hidden="true"></i>Ao vivo agora</span>
      <strong className="lc-evento-mult">${evento.multiplicador}×<small>XP</small></strong>
      <h2 id=${`evento-${evento.id}`}>${evento.titulo}</h2>
      <p>${evento.descricao}</p>
      <${Relogio} ate=${evento.fim} rotulo="Termina em" />
      <${Regras} evento=${evento} />
      <div className="lc-evento-acoes">
        <${AppLink} href="/catalogo" className="lc-btn lc-btn-primary">Comprar e ganhar XP<//>
      </div>
    </div>
    <${ProgressoSelo} evento=${evento} auth=${auth} ocupado=${ocupado} onResgatar=${onResgatar} />
    <small className="lc-evento-nota">XP do evento separado do passe. Resgates até sete dias após o fim.</small>
  </article>`;
}

function SemEventoAoVivo({ proximo }) {
  return html`<div className="lc-evento-vazio">
    <span className="lc-evento-vazio-icone" aria-hidden="true"><${Icon} name="clock" /></span>
    <div>
      <h2>Nenhum evento ao vivo agora</h2>
      <p>${proximo ? `O próximo é "${proximo.titulo}", com ${proximo.multiplicador}× XP.` : "As próximas campanhas da loja aparecem aqui e na faixa do topo."}</p>
    </div>
    ${proximo ? html`<${Relogio} ate=${proximo.inicio} rotulo="Começa em" />` : html`<${AppLink} href="/passe/missoes" className="lc-btn lc-btn-ghost">Ver missões<//>`}
  </div>`;
}

/** Cartão compacto: próximos, outros ao vivo e encerrados (com resgate enquanto o prazo deixa). */
function CartaoMini({ evento, auth, ocupado, onResgatar }) {
  const situacao = evento.estado === "Encerrado" ? "encerrado" : evento.estado === "Em andamento" ? "ao-vivo" : "agendado";
  const estado = auth.authenticated ? estadoDoSelo(evento) : situacao === "agendado" ? "agendado" : "andamento";
  const tempo = situacao === "encerrado" ? null : tempoAte(situacao === "ao-vivo" ? evento.fim : evento.inicio);
  return html`<article className="lc-evento-mini" data-destaque=${destaqueDoEvento(evento)} data-situacao=${situacao}>
    <div className="lc-evento-mini-topo">
      <strong className="lc-evento-mult">${evento.multiplicador}×<small>XP</small></strong>
      <${SeloEvento} evento=${evento} estado=${estado} />
    </div>
    <h3>${evento.titulo}</h3>
    <p className="lc-evento-mini-tempo"><${Icon} name="clock" />
      ${tempo ? html`${situacao === "ao-vivo" ? "Termina em" : "Começa em"} <strong>${tempo.texto}</strong>`
        : html`Resgate até <strong>${dia(new Date(evento.fim).getTime() + RESGATE_MS)}</strong>`}</p>
    <p className="lc-evento-mini-selo">Selo: <strong>${evento.selo}</strong> · meta ${pontos(evento.metaXp)} XP</p>
    <small>${hora(evento.inicio)} – ${hora(evento.fim)} · mínimo ${currency(evento.minimoCompra)}</small>
    ${auth.authenticated && evento.podeResgatar ? html`<button className="lc-btn lc-btn-primary" type="button"
        disabled=${ocupado !== null} onClick=${onResgatar}>${ocupado === evento.id ? "Resgatando…" : "Resgatar selo"}</button>`
      : auth.authenticated && evento.resgatado ? html`<strong className="lc-evento-fim">Selo na sua coleção</strong>` : null}
  </article>`;
}

function ComoFunciona() {
  return html`<section className="lc-evento-bloco lc-evento-como" aria-labelledby="eventos-como">
    <h2 id="eventos-como" className="lc-evento-titulo"><${Icon} name="help" />Como funciona</h2>
    <ol>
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

/** Arte de exemplo do banner: anel com raios girando, raio de energia no centro, multiplicador e brasas subindo. */
function BannerEventoArte({ mult }) {
  return html`<div className="lc-evento-arte lc-banner-arte" aria-hidden="true">
    <svg viewBox="0 0 320 240" focusable="false">
      <circle className="lc-earte-anel" cx="160" cy="120" r="96" />
      <circle className="lc-earte-anel-dentro" cx="160" cy="120" r="72" />
      <g className="lc-earte-raios">
        ${[0, 30, 60, 90, 120, 150, 180, 210, 240, 270, 300, 330].map(angulo => html`<rect key=${angulo} x="158" y="12" width="4"
          height=${angulo % 60 ? 12 : 20} rx="2" transform=${`rotate(${angulo} 160 120)`} />`)}
      </g>
      <g className="lc-earte-ponteiro"><rect x="158" y="56" width="4" height="64" rx="2" /></g>
      <g className="lc-earte-centro">
        <path className="lc-earte-raio" d="M172 52 L122 128 H154 L142 190 L200 104 H166 Z" />
      </g>
      <g className="lc-earte-brasas">
        ${[[60, 0], [98, 1.1], [222, .5], [262, 1.7], [130, 2.3], [196, 2.9]].map(([x, atraso]) => html`<circle key=${x}
          className="lc-earte-brasa" cx=${x} cy="214" r=${x % 3 ? 4 : 3} style=${{ "--atraso": `${atraso}s` }} />`)}
      </g>
      <text className="lc-earte-mult" x="236" y="62">${mult}×</text>
      <text className="lc-earte-xp" x="236" y="84">+XP</text>
    </svg>
  </div>`;
}
