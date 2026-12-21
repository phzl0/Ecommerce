/** Passe na página inicial (etapa B): só o resumo, sem a trilha. Nível e XP, prêmios prontos para receber (com o botão),
 * o próximo prêmio e o tempo da temporada. A trilha inteira fica em /passe (passe.js). */
import { useState } from "./vendor/react-bundle.js";
import { AppLink, SectionHeader, buildLoginUrl, html, requireLogin, pontos } from "./common.js";
import { ARTE, SeloNivel, XpBar } from "./jogo.js";
import { claimPassReward, tempoRestante, usePassOverview } from "./passe-dados.js";

const ORDEM = { lendario: 0, epico: 1, raro: 2, comum: 3 };
const arte = r => r.imagemUrl || ARTE[r.categoria] || ARTE.digital;

function Premio({ r, children }) {
  return html`<li className="lc-passe-inicio-premio" data-destaque=${r.destaque || "comum"}>
    <img src=${arte(r)} alt="" loading="lazy" decoding="async" onError=${e => { e.currentTarget.src = ARTE.digital; }} />
    <span><small>Nível ${r.nivel}${r.premium ? " · Premium" : ""}</small><strong>${r.titulo}</strong></span>
    ${children}
  </li>`;
}

export function PasseInicio({ auth, notifyGain }) {
  const overview = usePassOverview(auth);
  const [ocupado, setOcupado] = useState(null);
  const [erro, setErro] = useState("");
  const pass = overview.pass;

  // Sem conta: convite curto com as três melhores recompensas da temporada.
  if (auth.ready && !auth.authenticated) {
    const melhores = [...(overview.levels || [])].sort((a, b) => (ORDEM[a.destaque] ?? 3) - (ORDEM[b.destaque] ?? 3) || b.nivel - a.nivel).slice(0, 3);
    return html`<section className="lc-section lc-passe-inicio" aria-label="Passe LEVEL">
      <${SectionHeader} title="Passe LEVEL" actionHref="/passe" actionLabel="Conhecer o passe" />
      <div className="lc-passe-inicio-grade convite">
        <div className="lc-passe-inicio-nivel"><${SeloNivel} nivel=${1} />
          <div><strong>Compre, cumpra missões e suba de nível</strong>
            <small>Cada nível libera um prêmio. Entre para começar a ganhar XP.</small>
            <${AppLink} href=${buildLoginUrl("/")} className="lc-passe-inicio-link">Entrar e começar →<//></div></div>
        <div className="lc-passe-inicio-coluna"><h3>Prêmios da temporada</h3>
          <ul>${melhores.map(r => html`<${Premio} key=${r.recompensaId} r=${r} />`)}</ul></div>
      </div>
    </section>`;
  }

  // Carregando: mesmo tamanho, para a página não pular.
  if (!pass) return html`<section className="lc-section lc-passe-inicio" aria-label="Passe LEVEL" aria-busy="true">
    <${SectionHeader} title="Passe LEVEL" actionHref="/passe" actionLabel="Ver passe completo" />
    <div className="lc-passe-inicio-grade lc-passe-inicio-reserva"></div></section>`;

  const prontos = pass.niveis.filter(r => r.disponivelParaResgate && !r.resgatado).sort((a, b) => a.nivel - b.nivel);
  const proximo = pass.niveis.filter(r => !r.desbloqueado && (!r.premium || pass.premiumAtivo)).sort((a, b) => a.nivel - b.nivel)[0];
  const fim = tempoRestante(pass.temporadaFim);

  async function receber(r) {
    setOcupado(r.recompensaId);
    setErro("");
    try {
      const resultado = await claimPassReward(r.recompensaId, r.opcoes?.length === 1 ? r.opcoes[0].produtoId : null);
      notifyGain("Recompensa recebida", resultado.titulo, "prize");
      overview.updatePass(atual => ({ ...atual, niveis: atual.niveis.map(item => item.recompensaId === r.recompensaId
        ? { ...item, resgatado: true, disponivelParaResgate: false } : item) }));
    } catch (falha) {
      if (falha.code === "AUTH_REQUIRED") requireLogin();
      else setErro(falha.message || "Não foi possível receber a recompensa.");
    } finally {
      setOcupado(null);
    }
  }

  return html`<section className="lc-section lc-passe-inicio" aria-label="Passe LEVEL">
    <${SectionHeader} title="Passe LEVEL" actionHref="/passe" actionLabel="Ver passe completo" />
    <div className="lc-passe-inicio-grade">
      <div className="lc-passe-inicio-nivel">
        <${SeloNivel} nivel=${pass.nivelAtual} />
        <div>
          <strong>Nível ${pass.nivelAtual} de ${pass.totalNiveis} <span>· ${pontos(pass.xpTotal)} XP</span></strong>
          <${XpBar} atual=${Math.min(pass.xpNoNivelAtual, pass.xpPorNivel)} total=${pass.xpPorNivel} />
          <small>${pass.nivelAtual >= pass.totalNiveis ? "Último nível alcançado" : `${pontos(pass.xpParaProximoNivel)} XP para o próximo nível`}</small>
          ${fim ? html`<small className=${fim.urgente ? "urgente" : ""}>${pass.temporadaNome} termina em ${fim.texto}</small>` : null}
        </div>
      </div>
      <div className="lc-passe-inicio-coluna">
        <h3>${prontos.length ? `Prontos para receber (${prontos.length})` : "Nenhum prêmio pronto agora"}</h3>
        ${prontos.length ? html`<ul>${prontos.slice(0, 3).map(r => html`<${Premio} key=${r.recompensaId} r=${r}>
            ${r.opcoes?.length > 1 ? html`<${AppLink} href="/passe#trilha-do-passe" className="lc-passe-inicio-acao">Escolher<//>`
              : html`<button type="button" className="lc-passe-inicio-acao" disabled=${ocupado !== null}
                aria-label=${`Receber ${r.titulo}`} onClick=${() => receber(r)}>${ocupado === r.recompensaId ? "Recebendo…" : "Receber"}</button>`}
          <//>`)}</ul>
          ${prontos.length > 3 ? html`<${AppLink} href="/passe#trilha-do-passe" className="lc-passe-inicio-link">Ver os outros ${prontos.length - 3} →<//>` : null}`
          : html`<p>Missões dão XP todo dia; compras rendem mais.</p>
            <${AppLink} href="/passe/missoes" className="lc-passe-inicio-link">Ver missões de hoje →<//>`}
        ${erro ? html`<p className="lc-form-notice error" role="alert">${erro}</p>` : null}
      </div>
      <div className="lc-passe-inicio-coluna">
        <h3>${proximo ? "Próximo prêmio" : "Trilha completa"}</h3>
        ${proximo ? html`<ul><${Premio} r=${proximo}>
            <em>Faltam ${pontos(Math.max(0, proximo.xpNecessario - pass.xpTotal))} XP</em><//></ul>`
          : html`<p>Todos os prêmios da temporada foram liberados.</p>`}
      </div>
    </div>
  </section>`;
}
