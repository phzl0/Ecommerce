/**
 * Motor visual da gamificação: peças reutilizadas por passe, missões, Baú, VIP e cabeçalho.
 * Regras de leveza (CLAUDE.md, "Loja leve"): animação só de transform e opacity, nada em laço infinito
 * fora do que está na tela, e quem pede menos movimento no aparelho recebe tudo parado.
 */
import { useEffect, useRef, useState } from "./vendor/react-bundle.js";
import { AppLink, getJson, html, navigate, pontos } from "./common.js";
import { Icon } from "./experience.js";

export const calmo = () => window.matchMedia("(prefers-reduced-motion: reduce)").matches;

/** Avisa a barra do cabeçalho (e quem mais quiser) que o XP mudou. */
export const avisarXp = () => window.dispatchEvent(new Event("level-xp"));

/** Resumo leve do passe (nível, XP e prêmios para pegar). Atualiza quando o XP muda. */
export function useResumoPasse(auth) {
  const [estado, setEstado] = useState(resumoAtual);
  useEffect(() => {
    if (!auth.authenticated) return;
    ouvintesResumo.add(setEstado);
    setEstado(resumoAtual);
    const carregar = () => buscarResumo(auth.id);
    if (resumoAtual.conta !== auth.id) carregar();
    window.addEventListener("level-xp", carregar);
    window.addEventListener("level-pass-action", carregar);
    return () => {
      ouvintesResumo.delete(setEstado);
      window.removeEventListener("level-xp", carregar);
      window.removeEventListener("level-pass-action", carregar);
    };
  }, [auth.authenticated, auth.id]);
  return auth.authenticated && estado.conta === auth.id && estado.dados?.ativo ? estado.dados : null;
}

// Um resumo só para a página toda (selo do cabeçalho, faixa do menu do perfil): um pedido por vez.
let resumoAtual = { conta: null, dados: null };
let pedindoResumo = false;
let pedirDeNovo = false;
const ouvintesResumo = new Set();
function buscarResumo(conta) {
  // Já pedindo: pede mais uma vez no fim (o XP pode ter mudado depois que o pedido saiu).
  if (pedindoResumo) { pedirDeNovo = true; return; }
  pedindoResumo = true;
  getJson("/api/pass/resumo").then(dados => {
    resumoAtual = { conta, dados };
    ouvintesResumo.forEach(ouvir => ouvir(resumoAtual));
  }).catch(() => {}).finally(() => {
    pedindoResumo = false;
    if (pedirDeNovo) { pedirDeNovo = false; buscarResumo(conta); }
  });
}

/** Barra de XP: enche com animação quando o valor muda e passa um brilho por cima. */
export function XpBar({ atual, total, rotulo = "Progresso para o próximo nível", grande = false }) {
  const parte = total > 0 ? Math.max(0, Math.min(1, atual / total)) : 0;
  const [mostrada, setMostrada] = useState(calmo() ? parte : 0);
  useEffect(() => {
    // Um quadro depois, para a transição do CSS partir do valor anterior.
    const quadro = requestAnimationFrame(() => setMostrada(parte));
    return () => cancelAnimationFrame(quadro);
  }, [parte]);
  return html`<div className=${`lc-xpbar${grande ? " lc-xpbar-grande" : ""}`} role="progressbar" aria-label=${rotulo}
    aria-valuemin="0" aria-valuemax=${total} aria-valuenow=${Math.min(atual, total)}>
    <span className="lc-xpbar-fill" style=${{ transform: `scaleX(${mostrada})` }}></span>
  </div>`;
}

/** Tempo até uma data ("2 dias e 4 h", "3 h e 12 min", "8 min"); null se já passou. */
export function tempoAte(data, agora = Date.now()) {
  const ms = new Date(data) - agora;
  if (!(ms > 0)) return null;
  const dias = Math.floor(ms / 864e5);
  const horas = Math.floor((ms % 864e5) / 36e5);
  const minutos = Math.max(1, Math.floor((ms % 36e5) / 6e4));
  const texto = dias ? `${dias} ${dias === 1 ? "dia" : "dias"} e ${horas} h`
    : horas ? `${horas} h e ${minutos} min` : `${minutos} min`;
  return { texto, urgente: ms < 864e5 };
}

/** Evento que o servidor pôs na página (meta lc-evento), lido uma vez: a faixa sai junto com o cabeçalho. */
function eventoDaPagina() {
  try {
    const meta = document.querySelector('meta[name="lc-evento"]');
    return meta ? JSON.parse(meta.content) : null;
  } catch {
    return null;
  }
}

const ROTAS_DA_FAIXA = /^\/($|catalogo|produtos?(\/|$)|ofertas|comparar|passe(\/|$))/;
const FECHADA = "lc-faixa-evento-fechada";

/** Faixa do evento da semana nas páginas de compra e do passe, com contagem regressiva (atualiza a cada 30 s). */
export function FaixaEvento({ path }) {
  const [evento] = useState(eventoDaPagina);
  const [fechada, setFechada] = useState(() => {
    try { return evento != null && sessionStorage.getItem(FECHADA) === String(evento.id); } catch { return false; }
  });
  const [agora, setAgora] = useState(Date.now);
  const visivel = evento != null && !fechada && ROTAS_DA_FAIXA.test(path) && new Date(evento.fim) > agora;
  useEffect(() => {
    if (!visivel) return undefined;
    const relogio = window.setInterval(() => setAgora(Date.now()), 30_000);
    return () => window.clearInterval(relogio);
  }, [visivel]);
  if (!visivel) return null;
  const aoVivo = new Date(evento.inicio) <= agora;
  const tempo = tempoAte(aoVivo ? evento.fim : evento.inicio, agora);
  const fechar = () => {
    try { sessionStorage.setItem(FECHADA, String(evento.id)); } catch { /* sem armazenamento: fecha só agora */ }
    setFechada(true);
  };
  return html`<aside className="lc-faixa-evento" data-urgente=${aoVivo && tempo?.urgente ? "sim" : null} aria-label="Evento da loja">
    <div className="lc-faixa-conteudo">
      <span className="lc-faixa-mult" aria-hidden="true">${evento.multiplicador}×<small>XP</small></span>
      <span className="lc-faixa-texto"><small>${aoVivo ? "Evento ao vivo" : "Evento em breve"}</small>
        <strong>${evento.titulo}</strong></span>
      ${tempo ? html`<span className="lc-faixa-tempo"><${Icon} name="clock" />${aoVivo ? "Termina em " : "Começa em "}<strong>${tempo.texto}</strong></span>` : null}
      <${AppLink} href="/eventos" className="lc-faixa-cta">${aoVivo ? "Participar" : "Ver evento"}<//>
      <button type="button" className="lc-faixa-fechar" aria-label="Fechar aviso do evento" onClick=${fechar}>×</button>
    </div>
  </aside>`;
}

/** Hexágono com o número do nível. */
export function SeloNivel({ nivel, grande = false }) {
  return html`<span className=${`lc-selo-nivel${grande ? " lc-selo-nivel-grande" : ""}`} aria-hidden="true">${nivel}</span>`;
}

/** Selo "PassLevel" do cabeçalho, no lugar do meli+ do Mercado Livre: nível, XP e prêmios prontos; leva ao passe.
 * Sem conta, convida. O brilho que atravessa o selo é só transform (parado com movimento reduzido). */
export function HudNivel({ auth }) {
  const resumo = useResumoPasse(auth);
  if (!auth.ready) return null;
  const marca = html`<span className="lc-passlevel-marca" aria-hidden="true">Pass<b>Level</b></span>`;
  if (!auth.authenticated) return html`<${AppLink} href="/passe" className="lc-hud lc-hud-convite" aria-label="PassLevel: suba de nível e ganhe prêmios">
    ${marca}<span className="lc-hud-texto" aria-hidden="true">Suba de nível e ganhe prêmios</span><//>`;
  if (!resumo) return html`<span className="lc-hud lc-hud-reserva" aria-hidden="true">${marca}</span>`;
  const premios = resumo.recompensasDisponiveis;
  const ultimo = resumo.nivel >= resumo.totalNiveis;
  return html`<${AppLink} href="/passe" className=${`lc-hud${premios ? " com-premios" : ""}`}
    aria-label=${`PassLevel: nível ${resumo.nivel} de ${resumo.totalNiveis}${premios ? `, ${premios} ${premios === 1 ? "prêmio" : "prêmios"} para pegar` : ""}`}>
    ${marca}
    <${SeloNivel} nivel=${resumo.nivel} />
    <span className="lc-hud-info" aria-hidden="true">
      <small>${ultimo ? "Nível máximo" : `${pontos(resumo.xpNoNivel)}/${pontos(resumo.xpPorNivel)} XP`}</small>
      <${XpBar} atual=${resumo.xpNoNivel} total=${resumo.xpPorNivel} />
    </span>
    ${premios ? html`<strong className="lc-hud-premios" aria-hidden="true">${premios}</strong>` : null}
  <//>`;
}

/**
 * "+N XP" sai de onde o ganho apareceu e voa até a barra do cabeçalho, que então se atualiza.
 * Sem a barra na tela (ou com menos movimento), só atualiza.
 */
export function voarXp(origem, texto) {
  const destino = document.querySelector(".lc-hud .lc-selo-nivel");
  if (!origem || !destino || calmo()) { avisarXp(); return; }
  const de = origem.getBoundingClientRect();
  const para = destino.getBoundingClientRect();
  const ficha = document.createElement("span");
  ficha.className = "lc-xp-voando";
  ficha.textContent = texto;
  ficha.setAttribute("aria-hidden", "true");
  ficha.style.left = `${de.left + de.width / 2}px`;
  ficha.style.top = `${de.top + de.height / 2}px`;
  document.body.append(ficha);
  const dx = para.left + para.width / 2 - (de.left + de.width / 2);
  const dy = para.top + para.height / 2 - (de.top + de.height / 2);
  const voo = ficha.animate([
    { transform: "translate(-50%, -50%) scale(1)", opacity: 1 },
    { transform: `translate(calc(-50% + ${dx * 0.45}px), calc(-50% + ${dy * 0.45 - 40}px)) scale(1.25)`, opacity: 1, offset: 0.4 },
    { transform: `translate(calc(-50% + ${dx}px), calc(-50% + ${dy}px)) scale(.4)`, opacity: 0.2 },
  ], { duration: 900, easing: "cubic-bezier(.5, 0, .3, 1)" });
  voo.onfinish = () => {
    ficha.remove();
    destino.closest(".lc-hud")?.animate([{ transform: "scale(1)" }, { transform: "scale(1.12)" }, { transform: "scale(1)" }], { duration: 360 });
    avisarXp();
  };
}

export const CATEGORIAS = { fisico: "Físico", digital: "Digital", cupom: "Cupom", visual: "Visual" };
export const DESTAQUES = { lendario: "Lendário", epico: "Épico", raro: "Raro", comum: "Comum" };

/** Etiqueta brilhante da raridade em cima do card: sempre nos prêmios físicos; nos digitais, se o admin marcou. */
export function EtiquetaRaridade({ destaque }) {
  const d = DESTAQUES[destaque] ? destaque : "comum";
  return html`<span className="lc-raridade" data-raridade=${d}><span>${DESTAQUES[d]}</span></span>`;
}
/** Arte de exemplo do prêmio sem imagem própria, por categoria (SVG em /app/demo). */
export const ARTE = { fisico: "/app/demo/premio-fisico.svg", digital: "/app/demo/premio-digital.svg", cupom: "/app/demo/premio-cupom.svg", visual: "/app/demo/premio-visual.svg" };

/**
 * Cartão de recompensa. O destaque (lendário, épico, raro, comum) é fixo pelo tipo da recompensa:
 * mostra o valor, nunca uma chance (regra 7).
 */
export function RewardCard({ recompensa, href, onClick, acao }) {
  const r = recompensa;
  const estado = r.resgatado ? "resgatado" : r.disponivelParaResgate ? "disponivel" : r.desbloqueado ? "liberado" : "bloqueado";
  const destaque = r.destaque || "comum";
  const conteudo = html`
    <span className="lc-reward-card-topo">
      <span className="lc-reward-card-nivel">Nível ${r.nivel}</span>
      ${r.premium ? html`<span className="lc-reward-card-premium">Premium</span>` : null}
    </span>
    <span className="lc-reward-card-arte">
      ${r.etiqueta ? html`<${EtiquetaRaridade} destaque=${destaque} />` : null}
      <img src=${r.imagemUrl || ARTE[r.categoria] || ARTE.digital} alt="" loading="lazy" decoding="async"
        onError=${event => { event.currentTarget.src = ARTE.digital; }} />
    </span>
    <span className="lc-reward-card-texto">
      <small>${CATEGORIAS[r.categoria] || "Recompensa"}</small>
      <strong>${r.titulo}</strong>
    </span>
    <span className="lc-reward-card-estado">${estado === "resgatado" ? "Resgatado ✓" : estado === "disponivel" ? (acao || "Pegar agora")
      : estado === "liberado" ? "Liberado" : "Bloqueado"}</span>`;
  const props = { className: "lc-reward-card", "data-destaque": destaque, "data-estado": estado };
  if (href) return html`<${AppLink} href=${href} ...${props}>${conteudo}<//>`;
  return html`<button type="button" ...${props} onClick=${onClick}>${conteudo}</button>`;
}

/** Lugar de um cartão enquanto os dados chegam (mesma altura, sem pulo na tela). */
export function RewardCardVazio() {
  return html`<span className="lc-reward-card lc-reward-card-vazio" aria-hidden="true">
    <span className="lc-reward-card-topo"><span className="lc-reward-card-nivel">${"\u00a0"}</span></span>
    <span className="lc-reward-card-arte"></span>
    <span className="lc-reward-card-texto"><small>${"\u00a0"}</small><strong>${"\u00a0"}</strong></span>
    <span className="lc-reward-card-estado">${"\u00a0"}</span>
  </span>`;
}

/** Tela cheia ao subir de nível: raios, número grande e atalho para pegar o prêmio. */
export function LevelUp({ nivel, premio, ganho, fechar }) {
  const botao = useRef(null);
  useEffect(() => {
    botao.current?.focus();
    const tecla = event => { if (event.key === "Escape") fechar(); };
    window.addEventListener("keydown", tecla);
    const tempo = window.setTimeout(fechar, 8000);
    avisarXp();
    return () => { window.removeEventListener("keydown", tecla); window.clearTimeout(tempo); };
  }, []);
  return html`<div className="lc-levelup" role="dialog" aria-modal="true" aria-labelledby="lc-levelup-titulo" onClick=${event => {
    if (event.target === event.currentTarget) fechar();
  }}>
    <div className="lc-levelup-raios" aria-hidden="true"></div>
    <div className="lc-levelup-caixa">
      <${SeloNivel} nivel=${nivel} grande />
      <p className="lc-levelup-rotulo">Subiu de nível!</p>
      <h2 id="lc-levelup-titulo">Nível ${nivel}</h2>
      ${ganho ? html`<strong className="lc-levelup-ganho">${ganho}</strong>` : null}
      <p>${premio ? "Uma recompensa nova foi liberada no seu passe." : "Continue com missões e compras para liberar mais recompensas."}</p>
      <div className="lc-levelup-acoes">
        <button type="button" className="lc-btn lc-btn-primary" ref=${botao} onClick=${() => { fechar(); navigate("/passe#trilha-do-passe"); }}>
          ${premio ? "Pegar recompensa" : "Ver meu passe"}</button>
        <button type="button" className="lc-btn lc-btn-ghost" onClick=${fechar}>Continuar</button>
      </div>
    </div>
  </div>`;
}
