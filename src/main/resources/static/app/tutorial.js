/**
 * Tutorial da primeira entrada no passe (etapa 6): passe → missão fácil → XP → recompensa → Baú → VIP.
 * Carregado só enquanto a conta não o encerrou. Concluir ou pular dá o mesmo bônus fixo (o servidor credita uma vez).
 * Sem tela escura por cima: um cartão no canto e um contorno pulsando na parte da página de cada passo.
 */
import { useEffect, useRef, useState } from "./vendor/react-bundle.js";
import { html, postJson } from "./common.js";
import { Icon } from "./experience.js";
import { calmo } from "./jogo.js";

/** Onde fica cada parte na página do passe; o primeiro seletor visível vence. */
const ALVOS = {
  passe: [".lc-level-pass-progress"],
  missao: ['.lc-level-pass-progress a[href="/passe/missoes"]'],
  xp: [".lc-hud", ".lc-level-pass-progress .lc-xpbar"],
  recompensa: ["#trilha-do-passe .lc-rail", "#trilha-do-passe"],
};
const ICONES = { passe: "star", missao: "check", xp: "pulse", recompensa: "gift", bau: "box", vip: "shield" };

function acharAlvo(chave) {
  for (const seletor of ALVOS[chave] || []) {
    const elemento = document.querySelector(seletor);
    if (elemento?.getClientRects().length) return elemento;
  }
  return null;
}

/** Contorna a parte da página e a traz para a área livre acima do cartão. Devolve a limpeza. */
function destacar(chave, cartao) {
  const alvo = acharAlvo(chave);
  if (!alvo) return () => {};
  const estatico = getComputedStyle(alvo).position === "static";
  alvo.classList.add("lc-tutorial-alvo");
  if (estatico) alvo.classList.add("lc-tutorial-alvo-rel");
  const caixa = alvo.getBoundingClientRect();
  const livre = innerHeight - (cartao?.offsetHeight || 0) - 16;
  const topoDesejado = Math.max(72, (livre - caixa.height) / 2);
  window.scrollTo({ top: Math.max(0, scrollY + caixa.top - topoDesejado), behavior: calmo() ? "instant" : "smooth" });
  return () => alvo.classList.remove("lc-tutorial-alvo", "lc-tutorial-alvo-rel");
}

export function TutorialPasse({ tutorial, aoTerminar }) {
  const { passos, bonusXp } = tutorial;
  const [passo, setPasso] = useState(-1); // -1: convite
  const [enviando, setEnviando] = useState(false);
  const [erro, setErro] = useState("");
  const cartao = useRef(null);
  const titulo = useRef(null);
  const atual = passo >= 0 ? passos[passo] : null;
  const ultimo = passo === passos.length - 1;

  useEffect(() => {
    if (!atual) return undefined;
    titulo.current?.focus({ preventScroll: true });
    return atual.alvo ? destacar(atual.alvo, cartao.current) : undefined;
  }, [passo]);

  async function encerrar(concluido) {
    if (enviando) return;
    setEnviando(true);
    setErro("");
    try {
      // Passo alcançado: 0 é o convite, 1 o primeiro passo (painel do admin).
      const resultado = await postJson("/api/pass/tutorial", { concluido, passo: passo + 1 });
      aoTerminar(resultado);
    } catch {
      setErro("Não foi possível salvar agora. Tente de novo.");
      setEnviando(false);
    }
  }

  useEffect(() => {
    if (passo < 0) return undefined;
    const tecla = event => { if (event.key === "Escape") encerrar(false); };
    window.addEventListener("keydown", tecla);
    return () => window.removeEventListener("keydown", tecla);
  }, [passo, enviando]);

  const bonus = `+${bonusXp} XP`;
  if (!atual) return html`<section className="lc-tutorial lc-tutorial-convite" role="dialog" aria-labelledby="lc-tutorial-titulo"
    aria-describedby="lc-tutorial-texto" ref=${cartao}>
    <div className="lc-tutorial-topo"><span className="lc-tutorial-bonus">${bonus}</span><span>Tour do passe · 1 minuto</span></div>
    <div className="lc-tutorial-corpo">
      <span className="lc-tutorial-icone" aria-hidden="true"><${Icon} name="star" /></span>
      <div><h2 id="lc-tutorial-titulo">Primeira vez no Passe?</h2>
        <p id="lc-tutorial-texto">Veja em ${passos.length} passos como ganhar XP e pegar prêmios. No final, ${bonus} entram na sua conta.</p></div>
    </div>
    ${erro ? html`<p className="lc-tutorial-erro" role="alert">${erro}</p>` : null}
    <div className="lc-tutorial-acoes">
      <button type="button" className="lc-btn lc-btn-ghost" disabled=${enviando} onClick=${() => encerrar(false)}>Pular</button>
      <button type="button" className="lc-btn lc-btn-primary" disabled=${enviando} onClick=${() => setPasso(0)}>Começar tour</button>
    </div>
    <small className="lc-tutorial-nota">Se pular, você ganha os ${bonus} do mesmo jeito.</small>
  </section>`;

  return html`<section className="lc-tutorial" role="dialog" aria-labelledby="lc-tutorial-titulo" aria-describedby="lc-tutorial-texto" ref=${cartao}>
    <div className="lc-tutorial-topo"><span className="lc-tutorial-bonus">${bonus}</span>
      <span>Passo ${passo + 1} de ${passos.length}</span></div>
    <ol className="lc-tutorial-passos" aria-hidden="true">
      ${passos.map((item, indice) => html`<li key=${item.chave} data-estado=${indice < passo ? "feito" : indice === passo ? "atual" : ""}></li>`)}
    </ol>
    <div className="lc-tutorial-corpo" key=${atual.chave}>
      <span className="lc-tutorial-icone" aria-hidden="true"><${Icon} name=${ICONES[atual.chave] || "star"} /></span>
      <div><h2 id="lc-tutorial-titulo" tabIndex="-1" ref=${titulo}>${atual.titulo}</h2>
        <p id="lc-tutorial-texto">${atual.texto}</p></div>
    </div>
    ${erro ? html`<p className="lc-tutorial-erro" role="alert">${erro}</p>` : null}
    <div className="lc-tutorial-acoes">
      <button type="button" className="lc-tutorial-pular" disabled=${enviando} onClick=${() => encerrar(false)}>Pular tutorial</button>
      <span>
        ${passo > 0 ? html`<button type="button" className="lc-btn lc-btn-ghost" disabled=${enviando}
          onClick=${() => setPasso(passo - 1)}>Voltar</button>` : null}
        <button type="button" className="lc-btn lc-btn-primary" disabled=${enviando}
          onClick=${() => ultimo ? encerrar(true) : setPasso(passo + 1)}>
          ${ultimo ? (enviando ? "Salvando…" : `Concluir e ganhar ${bonus}`) : "Próximo"}</button>
      </span>
    </div>
  </section>`;
}
