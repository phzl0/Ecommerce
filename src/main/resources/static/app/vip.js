/** Meu VIP (redesenho, etapa 5): VIP 0 a 15 numa escada horizontal, selos Ouro, Diamante, Esmeralda e Rubi,
 *  e a tabela de benefícios de 0 a 15. A compra segue em destaque como o que mais rende. Carregado só quando aberto. */
import { useEffect, useRef, useState } from "./vendor/react-bundle.js";
import { AppLink, buildLoginUrl, dataBr, getJson, html, postJson } from "./common.js";
import { XpBar } from "./jogo.js";
import { MoedaVip, SELOS, SeloGema, faixaDe } from "./vip-arte.js";

const NUMEROS = Array.from({ length: 16 }, (_, i) => i);
const pts = valor => valor.toLocaleString("pt-BR");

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
        <${AppLink} href="/eventos">Ver eventos →<//></li>
    </ul>
  </section>`;
}

/** Um degrau da escada horizontal: moeda, nome, pontos, selo e o prêmio (com o botão quando liberado). */
function Degrau({ numero, nivel, vip, pontos, niveis, ocupado, receber }) {
  const estado = numero === vip ? "atual" : numero < vip ? "alcancado" : "bloqueado";
  return html`<li className="lc-vip-degrau" data-estado=${estado} aria-current=${estado === "atual" ? "step" : undefined}>
    ${estado === "atual" ? html`<span className="lc-vip-voce">Você está aqui</span>` : null}
    <${MoedaVip} numero=${numero} faixa=${faixaDe(numero, niveis)} estado=${estado} />
    <h3><span className="lc-sr-only">VIP ${numero}: </span>${numero === 0 ? "Início" : nivel?.nome || "—"}</h3>
    <small className="lc-vip-degrau-pontos">${numero === 0 ? "0 pontos" : nivel ? `${pts(nivel.pontos)} pontos` : "Não cadastrado"}</small>
    ${nivel?.selo ? html`<span className="lc-vip-degrau-selo"><${SeloGema} tipo=${nivel.selo} tamanho=${22} parado apagado=${estado === "bloqueado"} />
      Selo ${SELOS[nivel.selo]}</span>` : null}
    ${nivel ? html`<div className="lc-vip-premio">
      ${nivel.imagem ? html`<img src=${nivel.imagem} alt="" loading="lazy" decoding="async" />` : null}
      <span><strong>${nivel.premio}</strong><small>${nivel.fisico ? "Entrega grátis" : "Selo no Baú"}</small></span>
    </div>
    ${nivel.resgatado ? html`<span className="lc-vip-estado">No Baú ✓</span>`
      : nivel.disponivel ? html`<button type="button" className="lc-btn lc-btn-primary" disabled=${ocupado !== null}
        aria-label=${`Receber ${nivel.premio}`} onClick=${() => receber(nivel)}>${ocupado === nivel.id ? "Guardando…" : "Receber"}</button>`
      : html`<span className="lc-vip-estado">Faltam ${pts(nivel.pontos - pontos)}</span>`}` : null}
  </li>`;
}

function Escada({ vip, niveis, ocupado, receber }) {
  const trilha = useRef(null);
  // Leva o degrau atual para o meio da faixa, sem mexer na rolagem da página.
  useEffect(() => {
    const lista = trilha.current;
    const atual = lista?.querySelector('[aria-current="step"]');
    if (lista && atual) lista.scrollLeft = atual.offsetLeft - (lista.clientWidth - atual.offsetWidth) / 2;
  }, [vip.vip]);
  const porNumero = Object.fromEntries(niveis.map(n => [n.numero, n]));
  return html`<section className="lc-jogo-painel lc-vip-escada" aria-labelledby="vip-escada">
    <header><h2 id="vip-escada">Escada VIP</h2>
      <p>Do VIP 0 ao 15. Cada degrau tem um prêmio: ao chegar nele, receba e ele vai para o seu Baú.</p></header>
    <ol ref=${trilha} aria-label="Níveis VIP de 0 a 15">
      ${NUMEROS.map(numero => html`<${Degrau} key=${numero} numero=${numero} nivel=${porNumero[numero]} vip=${vip.vip}
        pontos=${vip.pontos} niveis=${niveis} ocupado=${ocupado} receber=${receber} />`)}
    </ol>
  </section>`;
}

/** Os selos grandes, girando em 3D; apagados até o VIP de cada um. */
function Selos({ vip, niveis }) {
  const comSelo = niveis.filter(n => n.selo);
  if (!comSelo.length) return null;
  return html`<section className="lc-vip-selos" aria-labelledby="vip-selos">
    <h2 id="vip-selos">Selos VIP</h2>
    <ul>${comSelo.map(n => {
      const conquistado = vip.vip >= n.numero;
      return html`<li key=${n.id} data-conquistado=${conquistado ? "sim" : null}>
        <${SeloGema} tipo=${n.selo} tamanho=${76} apagado=${!conquistado} />
        <strong>Selo ${SELOS[n.selo]}</strong>
        <small>${conquistado ? "Conquistado · aparece no seu perfil" : `No VIP ${n.numero} · faltam ${pts(n.pontos - vip.pontos)} pontos`}</small>
      </li>`;
    })}</ul>
  </section>`;
}

/** Tabela de 0 a 15 com ✓ e ✗: benefícios do admin mais os selos dos níveis. */
function TabelaBeneficios({ vip, niveis, beneficios }) {
  const linhas = [
    ...beneficios,
    ...niveis.filter(n => n.selo).map(n => ({ nome: `Selo ${SELOS[n.selo]} no perfil`, vipMinimo: n.numero, exemplo: false })),
  ].sort((a, b) => a.vipMinimo - b.vipMinimo);
  const caixa = useRef(null);
  // No celular a tabela rola: mostra a coluna do VIP atual logo depois da coluna dos nomes.
  useEffect(() => {
    const atual = caixa.current?.querySelector('thead th[data-atual]');
    const nomes = caixa.current?.querySelector("thead th");
    if (atual && nomes) caixa.current.scrollLeft = Math.max(0, atual.offsetLeft - nomes.offsetWidth - 2 * atual.offsetWidth);
  }, [vip.vip, linhas.length]);
  if (!linhas.length) return null;
  const temExemplo = linhas.some(l => l.exemplo);
  return html`<section className="lc-vip-beneficios" aria-labelledby="vip-beneficios">
    <h2 id="vip-beneficios">Benefícios de cada nível</h2>
    <div ref=${caixa} className="lc-vip-tabela" tabIndex="0" role="region" aria-label="Tabela de benefícios do VIP 0 ao 15">
      <table>
        <thead><tr><th scope="col">Benefício</th>
          ${NUMEROS.map(n => html`<th key=${n} scope="col" data-atual=${n === vip.vip ? "sim" : null}><small>VIP</small>${n}</th>`)}</tr></thead>
        <tbody>${linhas.map((linha, i) => html`<tr key=${i}>
          <th scope="row">${linha.nome}${linha.exemplo ? html`<sup title="Exemplo de demonstração">*</sup>` : null}
            ${linha.descricao ? html`<small>${linha.descricao}</small>` : null}</th>
          ${NUMEROS.map(n => {
            const tem = n >= linha.vipMinimo;
            return html`<td key=${n} data-tem=${tem ? "sim" : "nao"} data-atual=${n === vip.vip ? "sim" : null}>
              <span aria-hidden="true">${tem ? "✓" : "✗"}</span><span className="lc-sr-only">${tem ? "sim" : "não"}</span></td>`;
          })}
        </tr>`)}</tbody>
      </table>
    </div>
    ${temExemplo ? html`<p className="lc-vip-nota">* Exemplo de demonstração: os benefícios oficiais serão definidos antes do lançamento.</p>` : null}
  </section>`;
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

  const niveis = vip ? vip.niveis.filter(n => n.numero != null).sort((a, b) => a.numero - b.numero) : [];
  const atual = vip ? niveis.find(n => n.numero === vip.vip) : null;
  const proximo = vip ? niveis.find(n => n.numero > vip.vip) : null;
  const base = atual ? atual.pontos : 0;
  const faixa = vip ? faixaDe(vip.vip, niveis) : null;

  return html`<main className="lc-page lc-vip-page">
    <section className="lc-jogo-painel lc-vip-topo" data-faixa=${faixa || "base"}>
      <${MoedaVip} numero=${vip ? vip.vip : 0} faixa=${faixa} estado="atual" grande />
      <div className="lc-vip-resumo">
        <small className="lc-bau-rotulo">Seu nível VIP</small>
        <h1>Meu VIP</h1>
        ${!auth.authenticated ? html`<${AppLink} className="lc-btn lc-btn-primary" href=${buildLoginUrl()}>Entrar para ver meu VIP<//>`
          : vip ? html`
          <strong className="lc-vip-nome">VIP ${vip.vip}${atual ? html` <small>${atual.nome}</small>` : null}</strong>
          <p className="lc-vip-pontos"><b>${pts(vip.pontos)}</b> pontos VIP</p>
          ${proximo ? html`<${XpBar} grande atual=${vip.pontos - base} total=${proximo.pontos - base} rotulo=${`Progresso para o VIP ${proximo.numero}`} />
            <p className="lc-vip-falta">Faltam <b>${pts(proximo.pontos - vip.pontos)} pontos</b> para o VIP ${proximo.numero}</p>`
            : niveis.length ? html`<p className="lc-vip-falta">Você chegou ao topo da escada VIP.</p>` : null}
          <small className="lc-vip-validade">${vip.expirado ? "Seu progresso expirou por inatividade. Uma compra ou missão recomeça a escada."
            : vip.validade ? `Seus pontos valem enquanto houver atividade até ${dataBr(vip.validade)}.`
            : `Os pontos expiram depois de ${vip.diasInatividade} dias sem atividade.`}</small>`
          : html`<p role="status" className="lc-vip-carregando">Carregando VIP…</p>`}
      </div>
      ${faixa ? html`<span className="lc-vip-topo-selo"><${SeloGema} tipo=${faixa} tamanho=${88} /><small>Selo ${SELOS[faixa]}</small></span>` : null}
    </section>
    ${error ? html`<p role="alert" className="lc-form-notice error">${error}</p>` : null}
    ${vip ? html`
      <${Escada} vip=${vip} niveis=${niveis} ocupado=${ocupado} receber=${receber} />
      <${Selos} vip=${vip} niveis=${niveis} />
      <${TabelaBeneficios} vip=${vip} niveis=${niveis} beneficios=${vip.beneficios || []} />
      <${Ganhos} ganhos=${vip.ganhos} />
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
