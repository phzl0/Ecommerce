import { useEffect, useRef, useState } from "./vendor/react-bundle.js";
import { LevelUp, voarXp } from "./jogo.js";
import { Icon } from "./experience.js";
import { AppLink, html, navigate, pontos } from "./common.js";

const SPARKS = Array.from({ length: 14 }, (_, i) => i);
const calm = () => matchMedia("(prefers-reduced-motion: reduce)").matches;

/** Conta de 0 até o ganho. O leitor de tela recebe só o valor final. */
function CountUp({ text }) {
  const target = Number((text.match(/\d[\d.]*/)?.[0] || "0").replace(/\./g, ""));
  const [value, setValue] = useState(() => calm() ? target : 0);
  useEffect(() => {
    if (calm()) return;
    const start = performance.now();
    let frame = requestAnimationFrame(function step(now) {
      const progress = Math.min(1, (now - start) / 800);
      setValue(Math.round(target * (1 - (1 - progress) ** 3)));
      if (progress < 1) frame = requestAnimationFrame(step);
    });
    return () => cancelAnimationFrame(frame);
  }, [target]);
  return html`<strong className="lc-gain-value"><span aria-hidden="true">+${pontos(value)} XP</span><span className="lc-sr-only">${text}</span></strong>`;
}

/** Ganho de XP ou prêmio: aparece no topo com brilho; subir de nível ganha destaque maior. */
export function GainToast({ item, dismiss }) {
  const [value, ...details] = item.kind === "xp" ? item.text.split(" · ") : ["", item.text];
  const level = details.find(part => /^Nível \d+ alcançado$/.test(part));
  const mark = useRef(null);
  useEffect(() => {
    if (level) return;
    const timer = window.setTimeout(() => dismiss(item.id), 5000);
    // O XP sai do aviso e voa até a barra de nível do cabeçalho.
    const flight = value ? window.setTimeout(() => voarXp(mark.current, value), 700) : null;
    return () => { window.clearTimeout(timer); window.clearTimeout(flight); };
  }, [item.id, dismiss]);
  // Subir de nível merece a tela inteira.
  if (level) return html`<${LevelUp} nivel=${Number(level.match(/\d+/)[0])}
    premio=${details.includes("Recompensa disponível")} ganho=${value} fechar=${() => dismiss(item.id)} />`;
  return html`<div className="lc-toast lc-gain-toast">
    <span className="lc-gain-sparks" aria-hidden="true">${SPARKS.map(i => html`<i key=${i}></i>`)}</span>
    <span className="lc-gain-mark" aria-hidden="true" ref=${mark}>${level ? level.match(/\d+/)[0] : item.kind === "xp" ? "XP" : html`<${Icon} name="gift" />`}</span>
    <div><strong>${level ? "Você subiu de nível!" : item.title}</strong>
      ${value ? html`<${CountUp} text=${value} />` : null}
      <span>${details.join(" · ")}</span>
      ${item.kind === "xp" ? html`<${AppLink} href="/passe" className="lc-toast-link">Ver passe<//>` : null}
    </div>
    <button type="button" aria-label="Fechar aviso" onClick=${() => dismiss(item.id)}>×</button>
  </div>`;
}

/** Aviso curto no canto da tela: ícone, texto, uma ação e a barra do tempo que falta. */
export function NoticeToast({ notice, close }) {
  const icon = notice.error ? "help" : notice.kind === "cart" || /carrinho/i.test(notice.title) ? "cart" : notice.kind === "mission" ? "star" : "check";
  return html`<div className=${`lc-toast lc-notice ${notice.error ? "error" : ""}`}>
    <span className="lc-notice-icon"><${Icon} name=${icon} /></span>
    <div><strong>${notice.title}</strong>${notice.text ? html`<span>${notice.text}</span>` : null}
      ${notice.href ? html`<a href=${notice.href} className="lc-toast-link" onClick=${event => {
        if (event.metaKey || event.ctrlKey || event.shiftKey || event.altKey || event.button !== 0) return;
        event.preventDefault();
        close();
        navigate(notice.href);
      }}>${/[?&]avaliar=1/.test(notice.href) ? "Ir para avaliação →" : notice.kind === "mission" ? "Ver missão →" : "Abrir →"}</a>` : null}
      ${notice.undo ? html`<button type="button" className="lc-toast-undo" onClick=${() => { notice.undo(); close(); }}>Desfazer</button>` : null}</div>
    <button type="button" aria-label="Fechar aviso" onClick=${close}>×</button>
    <i className="lc-notice-time" style=${{ animationDuration: `${notice.time}ms` }} aria-hidden="true"></i>
  </div>`;
}
