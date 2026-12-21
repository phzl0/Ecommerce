/**
 * Tutorial do passe (redesenho, etapa 7): convite na primeira entrada no passe e tour guiado pelas páginas reais
 * (passe → missões → XP → trilha → Baú → VIP). Em cada passo, um balão aponta a parte da página, que ganha contorno
 * verde; só ela e o balão aceitam clique. Quando o passo seguinte fica em outra página, o balão aponta o link que
 * leva até lá (ou oferece "Ir"). Sair a qualquer momento volta a página ao normal. Concluir ou sair dá o mesmo bônus
 * fixo (o servidor credita uma vez). Carregado só enquanto a conta não encerrou o tutorial.
 */
import { useEffect, useRef, useState } from "./vendor/react-bundle.js";
import { html, navigate, postJson, pontos } from "./common.js";
import { Icon } from "./experience.js";
import { calmo } from "./jogo.js";

/** Mesmo nome lido por main.js e passe.js (sem baixar este módulo). */
export const CHAVE_TOUR = "level-commerce-tour";

/**
 * Onde cada passo acontece. {@code alvo}: a parte destacada (o primeiro seletor visível vence).
 * {@code entrada}: o link que leva à página do passo, destacado quando o cliente ainda está em outra.
 */
const ROTEIRO = {
  passe: { rota: "/passe", alvo: [".lc-level-pass-progress"], entrada: ['a.lc-hud[href="/passe"]', '.lc-nav-bottom a[href="/passe"]'] },
  missao: { rota: "/passe/missoes", alvo: [".lc-missions-grid .lc-mission-card", ".lc-mission-panel"],
    entrada: ['a.lc-level-pass-progress[href="/passe/missoes"]', '.lc-nav-bottom a[href="/passe/missoes"]'] },
  xp: { rota: "/passe/missoes", alvo: [".lc-hud", ".lc-mission-panel"] },
  recompensa: { rota: "/passe", alvo: ["#trilha-do-passe .lc-rail", "#trilha-do-passe"], entrada: ['a.lc-hud[href="/passe"]'] },
  bau: { rota: "/conta/beneficios", alvo: [".lc-bau-grade", ".lc-bau"], entrada: ['main a[href="/conta/beneficios"]'] },
  vip: { rota: "/conta/vip", alvo: [".lc-vip-escada", ".lc-vip-topo"], entrada: ['.lc-account-side a[href="/conta/vip"]', 'main a[href="/conta/vip"]'] },
};
const PAGINAS = { "/passe": "o Passe", "/passe/missoes": "as Missões", "/conta/beneficios": "o Baú", "/conta/vip": "o VIP" };
const ICONES = { passe: "star", missao: "check", xp: "pulse", recompensa: "gift", bau: "box", vip: "shield" };

function lerTour() {
  try { return JSON.parse(sessionStorage.getItem(CHAVE_TOUR) || "null"); } catch { return null; }
}
function avisar(detail) { window.dispatchEvent(new CustomEvent("lc-tour", { detail })); }

function acharAlvo(seletores) {
  for (const seletor of seletores || []) {
    for (const elemento of document.querySelectorAll(seletor)) if (elemento.getClientRects().length) return elemento;
  }
  return null;
}

/** Traz o alvo para o meio da tela (alvos altos ficam com o começo à vista). */
function trazer(alvo) {
  // Dentro de uma faixa que rola de lado (menu da conta no celular), centraliza o alvo nela primeiro.
  let faixa = alvo.parentElement;
  while (faixa && faixa !== document.body && !(faixa.scrollWidth > faixa.clientWidth + 1 && /auto|scroll/.test(getComputedStyle(faixa).overflowX)))
    faixa = faixa.parentElement;
  if (faixa && faixa !== document.body)
    faixa.scrollLeft += alvo.getBoundingClientRect().left - faixa.getBoundingClientRect().left - (faixa.clientWidth - alvo.offsetWidth) / 2;
  const caixa = alvo.getBoundingClientRect();
  const topo = caixa.height > innerHeight * 0.55 ? 96 : (innerHeight - caixa.height) / 2 - 60;
  window.scrollTo({ top: Math.max(0, scrollY + caixa.top - Math.max(72, topo)), behavior: calmo() ? "instant" : "smooth" });
}

/** Balão abaixo do alvo, ou acima; sem espaço, no pé da tela. A seta aponta o meio do alvo. */
function posicao(caixa, largura, altura) {
  const margem = 12;
  if (!caixa) return { lado: "nenhum", left: (innerWidth - largura) / 2, top: innerHeight - altura - 16 };
  const left = Math.min(Math.max(margem, caixa.left + caixa.width / 2 - largura / 2), innerWidth - largura - margem);
  const seta = Math.min(Math.max(20, caixa.left + caixa.width / 2 - left), largura - 20);
  if (caixa.bottom + 16 + altura < innerHeight - margem) return { lado: "baixo", left, top: caixa.bottom + 16, seta };
  if (caixa.top - 16 - altura > margem) return { lado: "cima", left, top: caixa.top - 16 - altura, seta };
  return { lado: "nenhum", left, top: innerHeight - altura - 16 };
}

/** Convite no passe. "Começar" guarda o tour na sessão do navegador e o app abre o TourGuiado. */
export function TutorialPasse({ tutorial, conta, aoTerminar }) {
  const { passos, bonusXp } = tutorial;
  const [enviando, setEnviando] = useState(false);
  const [erro, setErro] = useState("");
  async function pular() {
    if (enviando) return;
    setEnviando(true);
    setErro("");
    try { aoTerminar(await postJson("/api/pass/tutorial", { concluido: false, passo: 0 })); }
    catch { setErro("Não foi possível salvar agora. Tente de novo."); setEnviando(false); }
  }
  function comecar() {
    sessionStorage.setItem(CHAVE_TOUR, JSON.stringify({ conta, passo: 0, passos, bonusXp }));
    avisar({ estado: "inicio" });
  }
  const bonus = `+${pontos(bonusXp)} XP`;
  return html`<section className="lc-tutorial lc-tutorial-convite" role="dialog" aria-labelledby="lc-tutorial-titulo"
    aria-describedby="lc-tutorial-texto">
    <div className="lc-tutorial-topo"><span className="lc-tutorial-bonus">${bonus}</span><span>Tour guiado · 1 minuto</span></div>
    <div className="lc-tutorial-corpo">
      <span className="lc-tutorial-icone" aria-hidden="true"><${Icon} name="star" /></span>
      <div><h2 id="lc-tutorial-titulo">Primeira vez no Passe?</h2>
        <p id="lc-tutorial-texto">Em ${passos.length} passos, mostramos onde tocar para ganhar XP e pegar prêmios. No final, ${bonus} entram na sua conta.</p></div>
    </div>
    ${erro ? html`<p className="lc-tutorial-erro" role="alert">${erro}</p>` : null}
    <div className="lc-tutorial-acoes">
      <button type="button" className="lc-btn lc-btn-ghost" disabled=${enviando} onClick=${pular}>Pular</button>
      <button type="button" className="lc-btn lc-btn-primary" disabled=${enviando} onClick=${comecar}>Começar tour</button>
    </div>
    <small className="lc-tutorial-nota">Se pular, você ganha os ${bonus} do mesmo jeito.</small>
  </section>`;
}

/** O tour em si, montado pelo app (main.js) em qualquer página enquanto houver um tour salvo na sessão. */
export function TourGuiado({ tour, path, notifyGain }) {
  const { passos, bonusXp } = tour;
  const [passo, setPasso] = useState(() => Math.min(Math.max(0, tour.passo || 0), passos.length - 1));
  const [alvo, setAlvo] = useState(null);
  const [caixa, setCaixa] = useState(null);
  const [busca, setBusca] = useState(0);
  const [tamanho, setTamanho] = useState({ w: 340, h: 200 });
  const [chamada, setChamada] = useState(0);
  const [enviando, setEnviando] = useState(false);
  const [erro, setErro] = useState("");
  const balao = useRef(null);
  const titulo = useRef(null);
  const atual = passos[passo];
  const roteiro = ROTEIRO[atual.chave] || { rota: "/passe" };
  const ponte = path !== roteiro.rota;
  const ultimo = passo === passos.length - 1;
  const proxima = ultimo ? null : (ROTEIRO[passos[passo + 1].chave] || {}).rota;
  const bonus = `+${pontos(bonusXp)} XP`;

  useEffect(() => { sessionStorage.setItem(CHAVE_TOUR, JSON.stringify({ ...lerTour(), passo })); }, [passo]);

  // Procura o alvo (a página pode ainda estar buscando os dados) e o traz para a tela.
  useEffect(() => {
    setAlvo(null);
    setCaixa(null);
    let vivo = true, tentativas = 0, espera = 0;
    const procurar = () => {
      if (!vivo) return;
      // Primeiro só o alvo principal (os outros existem enquanto a página carrega); depois de ~3 s, qualquer um.
      const seletores = ponte ? roteiro.entrada : roteiro.alvo;
      const achado = acharAlvo(tentativas < 20 ? seletores?.slice(0, 1) : seletores);
      if (achado) { setAlvo(achado); trazer(achado); }
      else if (++tentativas < 40) espera = setTimeout(procurar, 150);
    };
    espera = setTimeout(procurar, 40);
    titulo.current?.focus({ preventScroll: true });
    return () => { vivo = false; clearTimeout(espera); };
  }, [passo, path, busca]);

  // Acompanha o alvo na rolagem e quando a página muda de tamanho; se ele for trocado, procura de novo.
  useEffect(() => {
    if (!alvo) return undefined;
    let quadro = 0;
    const medir = () => {
      cancelAnimationFrame(quadro);
      quadro = requestAnimationFrame(() => {
        if (!alvo.isConnected) { setBusca(n => n + 1); return; }
        setCaixa(alvo.getBoundingClientRect());
      });
    };
    medir();
    addEventListener("scroll", medir, { passive: true });
    addEventListener("resize", medir);
    const observador = new ResizeObserver(medir);
    observador.observe(alvo);
    const relogio = setInterval(medir, 500);
    return () => {
      cancelAnimationFrame(quadro);
      removeEventListener("scroll", medir);
      removeEventListener("resize", medir);
      observador.disconnect();
      clearInterval(relogio);
    };
  }, [alvo]);

  useEffect(() => {
    const b = balao.current;
    if (b && (b.offsetWidth !== tamanho.w || b.offsetHeight !== tamanho.h)) setTamanho({ w: b.offsetWidth, h: b.offsetHeight });
  });

  function avancar() {
    if (ultimo) encerrar(true);
    else setPasso(passo + 1);
  }
  function voltar() {
    const anterior = ROTEIRO[passos[passo - 1].chave] || {};
    setPasso(passo - 1);
    if (anterior.rota && anterior.rota !== path) navigate(anterior.rota);
  }

  async function encerrar(concluido) {
    if (enviando) return;
    setEnviando(true);
    setErro("");
    try {
      // Passo alcançado: 0 é o convite, 1 o primeiro passo (painel do admin).
      const resultado = await postJson("/api/pass/tutorial", { concluido, passo: passo + 1 });
      sessionStorage.removeItem(CHAVE_TOUR);
      if (resultado?.creditado && resultado.xp) {
        const subiu = resultado.nivelAtual > resultado.nivelAnterior;
        notifyGain("Bônus do tutorial", [`+${pontos(resultado.xp)} XP`, subiu ? `Nível ${resultado.nivelAtual} alcançado` : null,
          resultado.recompensaLiberada ? "Recompensa disponível" : null].filter(Boolean).join(" · "), "xp");
      }
      avisar({ estado: "fim" });
    } catch {
      setErro("Não foi possível salvar agora. Tente de novo.");
      setEnviando(false);
    }
  }

  // Só o alvo e o balão aceitam clique. No alvo, o link para a página do passo seguinte navega e avança;
  // botões funcionam (ex.: Receber na trilha); o resto do alvo vale como "Próximo".
  useEffect(() => {
    const guarda = event => {
      if (balao.current?.contains(event.target)) return;
      // O visualizador aberto pelo botão de um prêmio fica fora do alvo, mas precisa responder.
      if (event.target.closest?.(".lc-vis")) return;
      // O alvo vale mesmo antes de a busca terminar (clique logo depois de trocar de passo).
      const seletores = (ponte ? roteiro.entrada : roteiro.alvo) || [];
      const area = alvo?.contains(event.target) ? alvo : seletores.length ? event.target.closest(seletores.join(", ")) : null;
      if (area) {
        const link = event.target.closest("a[href]");
        if (link) {
          const destino = new URL(link.href, location.href).pathname;
          if (ponte ? destino === roteiro.rota : destino === proxima) { if (!ponte) setPasso(passo + 1); return; }
        } else if (event.target.closest("button, input, select, textarea, label, summary")) return;
        event.preventDefault();
        event.stopPropagation();
        if (!ponte) avancar();
        return;
      }
      event.preventDefault();
      event.stopPropagation();
      setChamada(n => n + 1);
    };
    const tecla = event => { if (event.key === "Escape" && !document.querySelector(".lc-vis[open]")) encerrar(false); };
    document.addEventListener("click", guarda, true);
    addEventListener("keydown", tecla);
    return () => { document.removeEventListener("click", guarda, true); removeEventListener("keydown", tecla); };
  }, [alvo, passo, ponte, enviando]);

  const lugar = posicao(caixa, tamanho.w, tamanho.h);
  const pagina = PAGINAS[roteiro.rota] || "a próxima página";
  const dica = ponte
    ? alvo ? `Toque no destaque para abrir ${pagina}.` : `Vamos abrir ${pagina}.`
    : alvo ? "Toque na área destacada ou em Próximo." : "";

  return html`<div className="lc-tour" data-passo=${atual.chave}>
    ${caixa ? html`<div className="lc-tour-buraco" aria-hidden="true" style=${{
      top: `${caixa.top - 6}px`, left: `${caixa.left - 6}px`, width: `${caixa.width + 12}px`, height: `${caixa.height + 12}px` }}></div>`
      : html`<div className="lc-tour-veu" aria-hidden="true"></div>`}
    <section ref=${balao} className="lc-tour-balao lc-claro" role="dialog" aria-labelledby="lc-tour-titulo" aria-describedby="lc-tour-texto"
      data-lado=${lugar.lado} data-chamada=${chamada % 2 ? "a" : chamada ? "b" : null}
      style=${{ top: `${lugar.top}px`, left: `${lugar.left}px`, "--lc-tour-seta": `${lugar.seta || 0}px` }}>
      <div className="lc-tutorial-topo"><span className="lc-tutorial-bonus">${bonus}</span>
        <span>Passo ${passo + 1} de ${passos.length}</span>
        <button type="button" className="lc-tour-sair" disabled=${enviando} onClick=${() => encerrar(false)}>Sair do tour</button></div>
      <ol className="lc-tutorial-passos" aria-hidden="true">
        ${passos.map((item, indice) => html`<li key=${item.chave} data-estado=${indice < passo ? "feito" : indice === passo ? "atual" : ""}></li>`)}
      </ol>
      <div className="lc-tutorial-corpo" key=${`${atual.chave}-${ponte}`}>
        <span className="lc-tutorial-icone" aria-hidden="true"><${Icon} name=${ICONES[atual.chave] || "star"} /></span>
        <div><h2 id="lc-tour-titulo" tabIndex="-1" ref=${titulo}>${ponte ? `Próximo: ${atual.titulo}` : atual.titulo}</h2>
          <p id="lc-tour-texto">${ponte ? dica : atual.texto}</p>
          ${!ponte && dica ? html`<small className="lc-tour-dica">${dica}</small>` : null}</div>
      </div>
      ${erro ? html`<p className="lc-tutorial-erro" role="alert">${erro}</p>` : null}
      <div className="lc-tutorial-acoes">
        ${passo > 0 ? html`<button type="button" className="lc-btn lc-btn-ghost" disabled=${enviando} onClick=${voltar}>Voltar</button>` : html`<span></span>`}
        ${ponte ? html`<button type="button" className="lc-btn lc-btn-primary" onClick=${() => navigate(roteiro.rota)}>Ir para ${pagina}</button>`
          : html`<button type="button" className="lc-btn lc-btn-primary" disabled=${enviando} onClick=${avancar}>
            ${ultimo ? (enviando ? "Salvando…" : `Concluir e ganhar ${bonus}`) : "Próximo"}</button>`}
      </div>
    </section>
  </div>`;
}
