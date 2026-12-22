/** Dados do passe usados pela página do passe e pelo bloco da página inicial (sem a trilha, para o início ficar leve). */
import { useEffect, useState } from "./vendor/react-bundle.js";
import { getJson, postJson, trackPassAction } from "./common.js";

/** Inicia a compra do Passe Premium e leva ao pagamento. */
/** XP por real gasto, o mesmo número do servidor (PasseService.xpDaCompra). */
export const XP_POR_REAL = 5000;

export async function comprarPremium() {
  const resposta = await postJson("/api/pass/premium", {});
  window.location.assign(resposta.redirectUrl);
}

/**
 * Lendário do Premium para o card de compra: sem Premium, o primeiro prêmio físico da trilha Premium
 * (garantido ao comprar se o nível dele já foi alcançado); com Premium, o físico do último nível.
 */
export function lendarioPremium(niveis, pass) {
  const fisicos = (niveis || []).filter(r => r.premium && r.categoria === "fisico").sort((a, b) => a.nivel - b.nivel);
  if (!fisicos.length) return null;
  if (pass?.premiumAtivo) {
    const ultimo = fisicos[fisicos.length - 1];
    return { premio: ultimo, ativo: true };
  }
  const premio = fisicos[0];
  return { premio, ativo: false, garantido: premio.nivel <= Math.max(1, pass?.nivelAtual || 1) };
}

export function claimPassReward(rewardId, produtoId) {
  return postJson(`/api/pass/rewards/${rewardId}/claim`, { produtoId });
}

export function usePassOverview(auth) {
  const [state, setState] = useState(null);
  const account = auth.authenticated ? auth.id : "visitor";

  useEffect(() => {
    if (!auth.ready) return;
    let active = true;
    const request = auth.authenticated
      ? trackPassAction("CHECKIN").then(() => getJson("/api/pass/current"))
      : getJson("/api/pass/preview");
    request.then(data => {
      if (active) setState({ account, data, error: "" });
    }).catch(() => {
      if (active) setState({ account, data: null, error: "Não foi possível carregar o passe." });
    });
    return () => { active = false; };
  }, [auth.ready, auth.authenticated, account]);

  const data = state?.account === account ? state.data : null;
  return {
    pass: auth.authenticated ? data : null,
    levels: auth.authenticated ? data?.niveis : data,
    error: state?.account === account ? state.error : "",
    updatePass: update => setState(current => ({ ...current, data: update(current.data) })),
    // Depois de um ganho fora da trilha (bônus do tutorial): lê o passe de novo, sem check-in.
    reload: () => getJson("/api/pass/current").then(fresh => setState(current => ({ ...current, data: fresh }))),
  };
}

/** "13 dias e 4 h" até o fim do último dia da temporada; null se já acabou. Sem relógio correndo (leveza). */
export function tempoRestante(fim) {
  if (!fim) return null;
  const ms = new Date(`${fim}T23:59:59`) - Date.now();
  if (ms <= 0) return null;
  const dias = Math.floor(ms / 864e5);
  const horas = Math.floor((ms % 864e5) / 36e5);
  return { texto: dias ? `${dias} ${dias === 1 ? "dia" : "dias"} e ${horas} h` : `${horas} h`, urgente: dias < 3 };
}

