/** Tipos de evento (22/12/2026) e o calendário do mês da página /eventos. Os quatro fixos se revezam, um por
 *  semana; especiais e sazonais entram por cima. As regras de Corrida XP, Ofertas e Combo ainda serão decididas:
 *  por enquanto todos rendem XP multiplicado em compras. Estilos em eventos-pagina.css. */
import { useEffect, useRef } from "./vendor/react-bundle.js";
import { html } from "./common.js";
import { Icon } from "./experience.js";

export const TIPOS = {
  CORRIDA_XP: { tema: "corrida", icone: "bolt", rotulo: "Corrida XP", fixo: true,
    resumo: "A semana para acelerar no passe: suas compras rendem XP extra." },
  COMUNIDADE: { tema: "comunidade", icone: "users", rotulo: "Missão da Comunidade", fixo: true,
    resumo: "A loja inteira soma compras para bater a meta, sozinho ou em grupo. Bateu, todo mundo que participou ganha." },
  OFERTAS: { tema: "ofertas", icone: "tag", rotulo: "Semana de Ofertas", fixo: true,
    resumo: "Ofertas da semana em destaque e XP extra nas compras." },
  COMBO: { tema: "combo", icone: "gift", rotulo: "Combo Level", fixo: true,
    resumo: "Monte o seu kit: compras do evento rendem bônus de XP." },
  ESPECIAL: { tema: "especial", icone: "star", rotulo: "Evento especial", fixo: false,
    resumo: "Campanhas surpresa, parcerias e lançamentos." },
  SAZONAL: { tema: "sazonal", icone: "calendar", rotulo: "Evento sazonal", fixo: false,
    resumo: "Datas do ano: fim de ano, volta às aulas, Dia do Gamer e outras." },
};
export const tipoDe = evento => TIPOS[evento?.tipo] || TIPOS.ESPECIAL;
export const situacaoDe = evento => evento.estado === "Encerrado" ? "encerrado" : evento.estado === "Em andamento" ? "ao-vivo" : "agendado";
export const bannerDe = evento => `/app/demo/banner-evento-${tipoDe(evento).tema}.svg`;

const MESES = ["janeiro", "fevereiro", "março", "abril", "maio", "junho", "julho", "agosto", "setembro", "outubro", "novembro", "dezembro"];
const DIA_MS = 864e5;

/** Calendário do mês: uma linha com o fluxo semanal e outra com especiais e sazonais, e o dia de hoje marcado.
 *  Cada barra abre a janela de detalhes do tipo (aoAbrir). */
export function FluxoDoMes({ eventos, aoAbrir }) {
  const hoje = new Date();
  const rolagem = useRef(null);
  // No celular o calendário rola para os lados: abre no dia de hoje.
  useEffect(() => {
    const caixa = rolagem.current, marca = caixa?.querySelector(".lc-fluxo-hoje");
    if (caixa && marca && caixa.scrollWidth > caixa.clientWidth) caixa.scrollLeft = marca.offsetLeft - caixa.clientWidth / 3;
  }, []);
  const ano = hoje.getFullYear(), mes = hoje.getMonth();
  const inicioMes = new Date(ano, mes, 1).getTime();
  const fimMes = new Date(ano, mes + 1, 1).getTime();
  const dias = Math.round((fimMes - inicioMes) / DIA_MS);
  const doMes = eventos.filter(e => new Date(e.inicio) < fimMes && new Date(e.fim) > inicioMes)
    .sort((a, b) => new Date(a.inicio) - new Date(b.inicio));
  const coluna = evento => {
    const de = Math.max(1, Math.floor((new Date(evento.inicio) - inicioMes) / DIA_MS) + 1);
    const ate = Math.min(dias + 1, Math.ceil((new Date(evento.fim) - inicioMes) / DIA_MS) + 1);
    return `${de} / ${Math.max(de + 1, ate)}`;
  };
  const barra = evento => {
    const tipo = tipoDe(evento);
    const situacao = situacaoDe(evento);
    return html`<button type="button" key=${evento.id} className="lc-fluxo-barra" data-tema=${tipo.tema}
      data-situacao=${situacao} style=${{ gridColumn: coluna(evento) }} onClick=${() => aoAbrir?.(evento)}
      aria-label=${`${evento.titulo}: ${situacao === "ao-vivo" ? "ao vivo" : situacao === "encerrado" ? "encerrado" : "em breve"}. Ver detalhes`}>
      <${Icon} name=${tipo.icone} /><span><strong>${evento.titulo}</strong>
        <small>${situacao === "ao-vivo" ? "Ao vivo" : situacao === "encerrado" ? "Encerrado" : "Em breve"}</small></span>
    </button>`;
  };
  const fixos = doMes.filter(e => tipoDe(e).fixo);
  const extras = doMes.filter(e => !tipoDe(e).fixo);
  return html`<section className="lc-evento-bloco lc-fluxo" aria-labelledby="eventos-fluxo">
    <h2 id="eventos-fluxo" className="lc-evento-titulo"><${Icon} name="calendar" />Eventos de ${MESES[mes]}</h2>
    <div className="lc-fluxo-rolagem" ref=${rolagem} tabIndex="0" aria-label="Calendário dos eventos do mês">
      <div className="lc-fluxo-grade" style=${{ "--dias": dias }}>
        <span className="lc-fluxo-hoje" style=${{ gridColumn: `${hoje.getDate()} / span 1` }} aria-hidden="true"><b>Hoje</b></span>
        ${Array.from({ length: dias }, (_, i) => html`<span key=${i} className="lc-fluxo-dia" style=${{ gridColumn: i + 1 }}
          data-hoje=${i + 1 === hoje.getDate() ? "sim" : null} aria-hidden="true">${i + 1}</span>`)}
        <span className="lc-fluxo-rotulo" style=${{ gridRow: 2 }} aria-hidden="true">Fluxo da semana</span>
        <div className="lc-fluxo-linha" style=${{ gridRow: 3 }}>${fixos.length ? fixos.map(barra) : html`<p className="lc-fluxo-vazio">Sem eventos fixos neste mês.</p>`}</div>
        <span className="lc-fluxo-rotulo" style=${{ gridRow: 4 }} aria-hidden="true">Especiais e sazonais</span>
        <div className="lc-fluxo-linha" style=${{ gridRow: 5 }}>${extras.length ? extras.map(barra) : html`<p className="lc-fluxo-vazio">Fique de olho: especiais aparecem aqui.</p>`}</div>
      </div>
    </div>
  </section>`;
}

/** Os tipos de evento da loja: os quatro do fluxo e os que entram por cima. */
export function TiposDeEvento() {
  return html`<section className="lc-evento-bloco" aria-labelledby="eventos-tipos">
    <h2 id="eventos-tipos" className="lc-evento-titulo"><${Icon} name="pulse" />Os eventos da LEVEL</h2>
    <ul className="lc-tipos">
      ${Object.entries(TIPOS).map(([chave, tipo]) => html`<li key=${chave} data-tema=${tipo.tema}>
        <span className="lc-tipos-icone" aria-hidden="true"><${Icon} name=${tipo.icone} /></span>
        <strong>${tipo.rotulo}</strong>
        <small>${tipo.fixo ? "Todo mês" : "Quando houver"}</small>
        <p>${tipo.resumo}</p>
      </li>`)}
    </ul>
  </section>`;
}
