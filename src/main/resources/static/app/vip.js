/** Meu VIP como escada de níveis, com a compra em destaque como o que mais rende. Carregado só quando aberto. */
import { useEffect, useState } from "./vendor/react-bundle.js";
import { AppLink, buildLoginUrl, dataBr, getJson, html, postJson } from "./common.js";
import { XpBar } from "./jogo.js";

/** Cor do degrau pela posição: o topo é lendário, depois épico, raro e o resto comum (fixo, nunca sorteado). */
function destaqueDoDegrau(indice, total) {
  const doTopo = total - 1 - indice;
  return ["lendario", "epico", "raro"][doTopo] || "comum";
}

function origemDoPonto(origem) {
  if (origem.startsWith("COMPRA")) return ["Compra aprovada", "compra"];
  if (origem.startsWith("MISSAO")) return ["Missão concluída", "missao"];
  if (origem.startsWith("EVENTO")) return ["Evento", "evento"];
  if (origem.startsWith("AJUSTE")) return ["Ajuste da loja", "ajuste"];
  return ["Bônus do passe", "passe"];
}

function Ganhos({ ganhos }) {
  if (!ganhos) return null;
  const exemplo = 200;
  return html`<section className="lc-vip-ganhos" aria-labelledby="vip-ganhos">
    <h2 id="vip-ganhos">Como ganhar pontos VIP</h2>
    <ul>
      <li className="destaque"><span className="lc-vip-ganho-rotulo">Mais rápido</span><strong>Comprar</strong>
        <b>${ganhos.porReal} ${ganhos.porReal === 1 ? "ponto" : "pontos"} por R$ 1</b>
        <span>Uma compra de R$ ${exemplo} rende ${exemplo * ganhos.porReal} pontos, além do XP do passe.</span>
        <${AppLink} href="/catalogo" className="lc-btn lc-btn-primary">Ver produtos<//></li>
      <li><strong>Missões</strong><b>+${ganhos.missao} por missão</b><span>Missões diárias, semanais e especiais.</span>
        <${AppLink} href="/passe/missoes">Ver missões →<//></li>
      <li><strong>Eventos</strong><b>+${ganhos.evento} por evento</b><span>Participe dos eventos da semana.</span>
        <${AppLink} href="/passe#eventos">Ver eventos →<//></li>
    </ul>
  </section>`;
}

function Degrau({ nivel, indice, total, pontos, atual, ocupado, receber }) {
  const alcancado = pontos >= nivel.pontos;
  const estado = indice === atual ? "atual" : alcancado ? "alcancado" : "bloqueado";
  return html`<li className="lc-vip-degrau" data-estado=${estado} data-destaque=${destaqueDoDegrau(indice, total)}
    aria-current=${estado === "atual" ? "step" : undefined}>
    <span className="lc-vip-no" aria-hidden="true">${indice + 1}</span>
    <div className="lc-vip-degrau-nome">
      ${estado === "atual" ? html`<span className="lc-vip-voce">Você está aqui</span>` : null}
      <h3>${nivel.nome}</h3><small>${nivel.pontos.toLocaleString("pt-BR")} pontos</small>
    </div>
    <div className="lc-vip-premio">
      ${nivel.imagem ? html`<img src=${nivel.imagem} alt="" loading="lazy" decoding="async" />` : null}
      <span><strong>${nivel.premio}</strong><small>${nivel.fisico ? "Produto com entrega grátis" : "Selo para a sua coleção"}</small></span>
    </div>
    ${nivel.resgatado ? html`<span className="lc-vip-estado">No Baú ✓</span>`
      : nivel.disponivel ? html`<button type="button" className="lc-btn lc-btn-primary" disabled=${ocupado !== null}
        aria-label=${`Receber ${nivel.premio}`} onClick=${() => receber(nivel)}>${ocupado === nivel.id ? "Guardando…" : "Receber"}</button>`
      : html`<span className="lc-vip-estado">Faltam ${(nivel.pontos - pontos).toLocaleString("pt-BR")}</span>`}
  </li>`;
}

export function VipPage({ auth, notify = () => {} }) {
  const [vip, setVip] = useState(null);
  const [error, setError] = useState("");
  const [ocupado, setOcupado] = useState(null);
  const refresh = () => getJson("/api/account/vip").then(setVip);
  useEffect(() => {
    if (auth.authenticated) refresh().catch(() => setError("Não foi possível carregar seu VIP."));
  }, [auth.authenticated]);
  async function receber(nivel) {
    if (ocupado !== null) return;
    setOcupado(nivel.id);
    setError("");
    try {
      await postJson(`/api/account/vip/${nivel.id}/claim`, {});
      notify("Prêmio guardado no Baú", nivel.premio);
      await refresh();
    } catch (e) { setError(e.message || "Não foi possível receber o prêmio."); }
    finally { setOcupado(null); }
  }

  const niveis = vip ? vip.niveis : [];
  const atual = vip ? niveis.reduce((idx, n, i) => (vip.pontos >= n.pontos ? i : idx), -1) : -1;
  const proximo = niveis[atual + 1];
  const base = atual >= 0 ? niveis[atual].pontos : 0;
  const total = niveis.length;

  return html`<main className="lc-page lc-vip-page">
    <section className="lc-jogo-painel lc-vip-topo" data-destaque=${atual >= 0 ? destaqueDoDegrau(atual, total) : "comum"}>
      <span className="lc-vip-emblema" aria-hidden="true">${vip ? vip.nivel.charAt(0) : "V"}</span>
      <div className="lc-vip-resumo">
        <small className="lc-bau-rotulo">Seu nível VIP</small>
        <h1>Meu VIP</h1>
        ${!auth.authenticated ? html`<${AppLink} className="lc-btn lc-btn-primary" href=${buildLoginUrl()}>Entrar para ver meu VIP<//>`
          : vip ? html`
          <strong className="lc-vip-nome">${vip.nivel}</strong>
          <p className="lc-vip-pontos"><b>${vip.pontos.toLocaleString("pt-BR")}</b> pontos VIP</p>
          ${proximo ? html`<${XpBar} grande atual=${vip.pontos - base} total=${proximo.pontos - base} rotulo=${`Progresso para ${proximo.nome}`} />
            <p className="lc-vip-falta">Faltam <b>${(proximo.pontos - vip.pontos).toLocaleString("pt-BR")} pontos</b> para ${proximo.nome}</p>`
            : total ? html`<p className="lc-vip-falta">Você chegou ao topo da escada VIP.</p>` : null}
          <small className="lc-vip-validade">${vip.expirado ? "Seu progresso expirou por inatividade. Uma compra ou missão recomeça a escada."
            : vip.validade ? `Seus pontos valem enquanto houver atividade até ${dataBr(vip.validade)}.`
            : `Os pontos expiram depois de ${vip.diasInatividade} dias sem atividade.`}</small>`
          : html`<p role="status" className="lc-vip-carregando">Carregando VIP…</p>`}
      </div>
    </section>
    ${error ? html`<p role="alert" className="lc-form-notice error">${error}</p>` : null}
    ${vip ? html`
      <${Ganhos} ganhos=${vip.ganhos} />
      <section className="lc-jogo-painel lc-vip-escada" aria-labelledby="vip-escada">
        <h2 id="vip-escada">Escada VIP</h2>
        <p>Cada degrau tem um prêmio. Ao chegar nele, receba e ele vai para o seu Baú.</p>
        <ol aria-label="Níveis VIP">
          ${niveis.map((n, i) => html`<${Degrau} key=${n.id} nivel=${n} indice=${i} total=${total} pontos=${vip.pontos}
            atual=${atual} ocupado=${ocupado} receber=${receber} />`).reverse()}
          <li className="lc-vip-degrau lc-vip-inicio" data-estado=${atual < 0 ? "atual" : "alcancado"} aria-current=${atual < 0 ? "step" : undefined}>
            <span className="lc-vip-no" aria-hidden="true">0</span>
            <div className="lc-vip-degrau-nome">${atual < 0 ? html`<span className="lc-vip-voce">Você está aqui</span>` : null}
              <h3>Explorador</h3><small>Início</small></div>
          </li>
        </ol>
      </section>
      <section className="lc-vip-historico" aria-labelledby="vip-historico">
        <h2 id="vip-historico">Histórico de pontos</h2>
        ${vip.historico.length ? html`<ul>${vip.historico.map((h, index) => {
          const [rotulo, tipo] = origemDoPonto(h.origem);
          return html`<li key=${index} data-tipo=${tipo}><span>${rotulo}</span>
            <small>${dataBr(String(h.data).slice(0, 10))}</small><strong>${h.pontos > 0 ? "+" : ""}${h.pontos}</strong></li>`;
        })}</ul>` : html`<p>Seus pontos aparecem aqui depois da primeira compra ou missão.</p>`}
      </section>
    ` : null}
  </main>`;
}
