/**
 * Janela do grupo na Missão da Comunidade (etapa 4 de 22/12/2026): criar grupo, entrar com código ou num grupo
 * aberto e, já no grupo, o pódio de até 6 jogadores por quem mais rendeu XP do evento, com as recompensas a
 * receber. O pódio é só reconhecimento: a posição não dá prêmio. A foto de cada um só aparece aqui, para o próprio
 * grupo. Fica fora do cartão (portal), em fundo claro. Estilos em eventos-pagina.css.
 */
import React, { useEffect, useRef, useState } from "./vendor/react-bundle.js";
import { AppLink, getJson, html, pontos, postJson } from "./common.js";
import { Icon } from "./experience.js";

export const nomeLinha = marco => marco === 0 ? "Meta do grupo" : `${marco}% da meta`;

/** O que uma linha dá, em texto curto: "+10.000 XP + cupom de 10%". */
export function premioLinha(l) {
  const partes = [];
  if (l.xp) partes.push(`+${pontos(l.xp)} XP`);
  if (l.cupomPercentual) partes.push(`cupom de ${l.cupomPercentual}%`);
  if (l.produtoNome) partes.push(l.produtoNome.replace(/ · demonstração$/i, ""));
  return partes.join(" + ");
}

function Avatar({ jogador, tamanho }) {
  const [falhou, setFalhou] = useState(false);
  return html`<span className="lc-podio-avatar" data-tamanho=${tamanho} aria-hidden="true">
    ${jogador.foto && !falhou ? html`<img src=${jogador.foto} alt="" width="64" height="64" decoding="async"
      onError=${() => setFalhou(true)} />` : html`<b>${jogador.inicial}</b>`}
  </span>`;
}

/** Frases que explicam onde o jogador está e o que falta. */
function mensagens(podio, eu, dados) {
  const lista = [];
  const faltam = Math.max(0, podio.meta - podio.compras);
  if (!podio.largou) lista.push(`Grupo formado! Até a largada, convide amigos com o código ${podio.codigo}.`);
  if (podio.metaBatida) lista.push("Meta do grupo batida! Cada membro que comprou recebe o prêmio do grupo.");
  else if (!podio.acabou) lista.push(`Faltam ${pontos(faltam)} ${faltam === 1 ? "compra" : "compras"} do grupo para a meta: ${premioLinha(dados.linhas.find(l => l.marco === 0) || {})} para cada um.`);
  if (eu && !eu.compras) lista.push("Você ainda não comprou: compre 1 produto no período para participar e somar para o grupo.");
  else if (eu && eu.posicao === 1 && podio.jogadores.length > 1) lista.push("Você é quem mais rende XP no grupo. Continue assim!");
  else if (eu) lista.push(`Você está em ${eu.posicao}º no grupo, com ${pontos(eu.xp)} XP do evento.`);
  return lista;
}

function Podio({ podio, dados }) {
  const vagas = Array.from({ length: podio.vagas }, (_, i) => ({ vaga: true, posicao: podio.jogadores.length + i + 1 }));
  const todos = [...podio.jogadores, ...vagas].slice(0, 6);
  const degraus = [todos[1], todos[0], todos[2]].filter(Boolean); // 2º, 1º, 3º
  const resto = todos.slice(3);
  const eu = podio.jogadores.find(j => j.voce);
  const lugar = j => j.vaga
    ? html`<span className="lc-podio-avatar vaga" aria-hidden="true"><${Icon} name="user" /></span><strong>Vaga livre</strong>`
    : html`<${Avatar} jogador=${j} /><strong>${j.nome}${j.voce ? " (você)" : ""}</strong>
        <small>+${pontos(j.xp)} XP · ${j.compras} ${j.compras === 1 ? "compra" : "compras"}</small>`;
  return html`<div className="lc-podio">
    <ol className="lc-podio-degraus" aria-label="Pódio do grupo">
      ${degraus.map(j => html`<li key=${j.posicao} data-posicao=${j.posicao} data-voce=${j.voce ? "sim" : null}
        data-vaga=${j.vaga ? "sim" : null} style=${{ "--atraso": `${(3 - Math.min(j.posicao, 3)) * 90}ms` }}>
        ${lugar(j)}<span className="lc-podio-degrau"><b>${j.posicao}º</b></span></li>`)}
    </ol>
    ${resto.length ? html`<ol className="lc-podio-resto" start="4">
      ${resto.map(j => html`<li key=${j.posicao} data-voce=${j.voce ? "sim" : null} data-vaga=${j.vaga ? "sim" : null}>
        <b>${j.posicao}º</b>${lugar(j)}</li>`)}</ol>` : null}
    <ul className="lc-podio-mensagens">${mensagens(podio, eu, dados).map((m, i) => html`<li key=${i}><${Icon} name="bolt" />${m}</li>`)}</ul>
    <p className="lc-podio-nota">O pódio é só reconhecimento: todos que compram recebem os mesmos prêmios.</p>
  </div>`;
}

function Recompensas({ dados }) {
  const recebido = marco => dados.meusPremios.find(p => p.marco === marco);
  return html`<section className="lc-podio-premios" aria-labelledby="lc-podio-premios">
    <h3 id="lc-podio-premios">Recompensas</h3>
    <ul>${dados.linhas.map(l => {
      const meu = recebido(l.marco);
      return html`<li key=${l.marco} data-estado=${meu ? "recebido" : "falta"}>
        <span className="lc-podio-premio-arte">${l.produtoImagem ? html`<img src=${l.produtoImagem} alt="" loading="lazy" decoding="async" />`
          : html`<${Icon} name=${l.cupomPercentual ? "tag" : "bolt"} />`}</span>
        <div><strong>${nomeLinha(l.marco)}</strong><small>${premioLinha(l)}</small>
          ${meu?.cupom ? html`<small>Cupom: <code>${meu.cupom}</code></small>` : null}</div>
        ${meu ? meu.bauItemId ? html`<${AppLink} className="lc-btn lc-btn-primary" href="/conta/bau">Receber no Baú<//>`
          : html`<span className="lc-podio-ok"><${Icon} name="check" />Recebido</span>` : html`<span className="lc-podio-falta">A conquistar</span>`}
      </li>`;
    })}</ul>
  </section>`;
}

/** {modo}: "grupo" (pódio), "criar" ou "codigo". */
export function JanelaGrupo({ evento, dados, modo, aoMudar, aoFechar }) {
  const dialogo = useRef(null);
  const [podio, setPodio] = useState(null);
  const [nome, setNome] = useState("");
  const [aberto, setAberto] = useState(true);
  const [codigo, setCodigo] = useState("");
  const [ocupado, setOcupado] = useState(false);
  const [erro, setErro] = useState("");
  const base = `/api/account/events/${evento.id}/community`;
  useEffect(() => {
    const d = dialogo.current;
    if (d && !d.open) d.showModal();
    return () => { if (d?.open) d.close(); };
  }, []);
  useEffect(() => {
    if (dados.grupo) getJson(`${base}/podium`).then(setPodio).catch(falha => setErro(falha.message));
  }, [dados.grupo?.id, dados.grupo?.membros.length]);
  const fechar = () => dialogo.current?.close();
  const enviar = async (url, corpo) => {
    setOcupado(true); setErro("");
    try {
      await postJson(url, corpo);
      await aoMudar();
    } catch (falha) {
      setErro(falha.message);
    } finally {
      setOcupado(false);
    }
  };
  const grupo = dados.grupo;
  return React.createPortal(html`<dialog className="lc-dialog lc-claro lc-janela-grupo" ref=${dialogo}
    aria-labelledby="lc-grupo-titulo" onClose=${aoFechar}
    onClick=${event => { if (event.target === dialogo.current) fechar(); }}>
    <header className="lc-janela-grupo-topo">
      <div><small>${evento.titulo}</small>
        <h2 id="lc-grupo-titulo">${grupo ? grupo.nome : modo === "codigo" ? "Entrar com código" : "Criar grupo"}</h2></div>
      <button type="button" className="lc-escolha-fechar" aria-label="Fechar" onClick=${fechar}>×</button>
    </header>
    ${grupo ? html`
      ${podio ? html`<${Podio} podio=${podio} dados=${dados} />` : html`<div className="lc-podio reserva" aria-hidden="true"></div>`}
      <div className="lc-janela-grupo-meta">
        <span>Meta do grupo: <strong>${pontos(grupo.compras)} de ${pontos(grupo.meta)}</strong> compras</span>
        <span className="lc-comunidade-barra mini" role="progressbar" aria-valuemin="0" aria-valuemax=${grupo.meta}
          aria-valuenow=${Math.min(grupo.compras, grupo.meta)} aria-label="Meta do grupo">
          <span style=${{ transform: `scaleX(${Math.min(1, grupo.compras / Math.max(1, grupo.meta))})` }}></span></span>
      </div>
      ${dados.gruposAbertos ? html`<p className="lc-comunidade-codigo">Código para convidar: <code>${grupo.codigo}</code>
          <button type="button" className="lc-btn lc-btn-ghost" onClick=${() => navigator.clipboard?.writeText(grupo.codigo)}>Copiar</button>
          <button type="button" className="lc-comunidade-sair" disabled=${ocupado}
            onClick=${() => enviar(`${base}/groups/leave`, {})}>Sair do grupo</button></p>` : null}
      <${Recompensas} dados=${dados} />`
    : modo === "codigo" ? html`<form className="lc-janela-grupo-form" onSubmit=${e => { e.preventDefault(); enviar(`${base}/groups/join`, { codigo }); }}>
        <p>Peça o código ao amigo que criou o grupo. Grupos têm até ${dados.tamanhoGrupo} jogadores.</p>
        <label>Código do grupo<input value=${codigo} maxLength="12" required onInput=${e => setCodigo(e.currentTarget.value.toUpperCase())} /></label>
        <button type="submit" className="lc-btn lc-btn-primary" disabled=${ocupado}>${ocupado ? "Entrando…" : "Entrar no grupo"}</button>
      </form>`
    : html`<form className="lc-janela-grupo-form" onSubmit=${e => { e.preventDefault(); enviar(`${base}/groups`, { nome, aberto }); }}>
        <p>Até ${dados.tamanhoGrupo} jogadores. Batida a meta de ${pontos(dados.metaGrupo)} compras entre vocês, cada um que comprou
          ganha ${premioLinha(dados.linhas.find(l => l.marco === 0) || {})}.</p>
        <label>Nome do grupo<input value=${nome} maxLength="40" required minLength="3" onInput=${e => setNome(e.currentTarget.value)} /></label>
        <label className="lc-comunidade-check"><input type="checkbox" checked=${aberto} onChange=${e => setAberto(e.currentTarget.checked)} />
          Aceitar jogadores sem código</label>
        <button type="submit" className="lc-btn lc-btn-primary" disabled=${ocupado}>${ocupado ? "Criando…" : "Criar grupo"}</button>
      </form>`}
    ${erro ? html`<p className="lc-form-notice error" role="alert">${erro}</p>` : null}
  </dialog>`, document.body);
}
