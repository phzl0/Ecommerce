/** Painel da Missão da Comunidade (22/12/2026) dentro do cartão do evento: termômetro da meta da loja com os
 *  marcos, participar e grupos (criar, entrar por código ou no primeiro grupo aberto com vaga, até a largada).
 *  Estilos em eventos-pagina.css. */
import { useEffect, useState } from "./vendor/react-bundle.js";
import { getJson, html, pontos, postJson } from "./common.js";
import { Icon } from "./experience.js";

const MARCOS = [25, 50, 75, 100];

export function PainelComunidade({ evento, auth }) {
  const [dados, setDados] = useState(null);
  const [ocupado, setOcupado] = useState("");
  const [erro, setErro] = useState("");
  const [aviso, setAviso] = useState("");
  const [nome, setNome] = useState("");
  const [aberto, setAberto] = useState(true);
  const [codigo, setCodigo] = useState("");
  const carregar = () => getJson(`/api/events/${evento.id}/community`).then(setDados).catch(() => setErro("Não foi possível carregar a missão."));
  useEffect(() => { carregar(); }, [evento.id, auth.authenticated]);
  const agir = async (chave, url, corpo, mensagem) => {
    setOcupado(chave); setErro(""); setAviso("");
    try {
      await postJson(url, corpo);
      await carregar();
      if (mensagem) setAviso(mensagem);
    } catch (falha) {
      setErro(falha.message);
    } finally {
      setOcupado("");
    }
  };
  const base = `/api/account/events/${evento.id}/community`;
  if (!dados) return html`<div className="lc-comunidade reserva" aria-hidden="true"></div>`;
  const equipe = auth.authenticated && auth.role && auth.role !== "CLIENTE";
  const grupo = dados.grupo;

  return html`<section className="lc-comunidade" aria-label=${`Missão da Comunidade: ${evento.titulo}`}>
    <div className="lc-comunidade-meta">
      <div className="lc-comunidade-numeros">
        <strong>${pontos(dados.compras)}</strong><span>de ${pontos(dados.meta)} compras da loja</span>
        <em>${dados.porcentagem}%</em>
      </div>
      <div className="lc-comunidade-barra" role="progressbar" aria-valuemin="0" aria-valuemax="100" aria-valuenow=${dados.porcentagem}
        aria-label="Meta da comunidade">
        <span style=${{ transform: `scaleX(${dados.porcentagem / 100})` }}></span>
        ${MARCOS.map(m => html`<i key=${m} style=${{ left: `${m}%` }} data-batido=${dados.marcosBatidos.includes(m) ? "sim" : null}
          title=${`${m}%: +${pontos(dados.xpMarco)} XP para quem participa`}></i>`)}
      </div>
      <ul className="lc-comunidade-marcos">
        ${MARCOS.map(m => html`<li key=${m} data-batido=${dados.marcosBatidos.includes(m) ? "sim" : null}>
          <${Icon} name=${dados.marcosBatidos.includes(m) ? "check" : "gift"} /><strong>${m}%</strong><small>+${pontos(dados.xpMarco)} XP</small></li>`)}
      </ul>
      <p className="lc-comunidade-info"><${Icon} name="users" /><span>${`${pontos(dados.participantes)} ${dados.participantes === 1 ? "participante" : "participantes"} · ${pontos(dados.totalGrupos)} ${dados.totalGrupos === 1 ? "grupo" : "grupos"}`}</span>
        ${dados.xpRecebido ? html`<span>· você já recebeu <strong>+${pontos(dados.xpRecebido)} XP</strong></span>` : null}</p>
    </div>

    ${!auth.authenticated ? null
      : equipe ? html`<p className="lc-comunidade-dica">A equipe da loja acompanha, mas não participa.</p>`
      : !dados.participando ? html`<div className="lc-comunidade-entrar">
          ${dados.podeParticipar ? html`<button type="button" className="lc-btn lc-btn-primary" disabled=${ocupado !== ""}
            onClick=${() => agir("participar", `${base}/join`, {}, "Você está na missão! Cada compra aprovada no período soma para a meta.")}>
            ${ocupado === "participar" ? "Entrando…" : "Participar da missão"}</button>` : html`<p className="lc-comunidade-dica">A missão terminou.</p>`}
        </div>`
      : html`<p className="lc-comunidade-dentro"><${Icon} name="check" /><span>Você está participando${grupo ? html` no grupo <strong>${grupo.nome}</strong>.` : " sozinho."}</span></p>`}

    ${auth.authenticated && !equipe && (dados.participando || dados.gruposAbertos) ? grupo ? html`<div className="lc-comunidade-grupo">
        <header><strong>${grupo.nome}</strong><span>${grupo.membros.length} de ${grupo.membros.length + grupo.vagas} jogadores</span></header>
        <ul>${grupo.membros.map((m, i) => html`<li key=${i} data-voce=${m.voce ? "sim" : null}><${Icon} name="user" />${m.nome}${m.voce ? " (você)" : ""}</li>`)}</ul>
        <p>Meta do grupo: <strong>${pontos(grupo.compras)} de ${pontos(grupo.meta)}</strong> compras dos membros
          ${grupo.metaBatida ? html` · <strong className="lc-comunidade-ok">batida! +${pontos(dados.xpGrupo)} XP</strong>` : html` · vale +${pontos(dados.xpGrupo)} XP para cada um`}</p>
        ${dados.gruposAbertos ? html`<p className="lc-comunidade-codigo">Código para convidar: <code>${grupo.codigo}</code>
            <button type="button" className="lc-btn lc-btn-ghost" onClick=${() => navigator.clipboard?.writeText(grupo.codigo).then(() => setAviso("Código copiado."))}>Copiar</button></p>
          <button type="button" className="lc-comunidade-sair" disabled=${ocupado !== ""}
            onClick=${() => agir("sair", `${base}/groups/leave`, {}, "Você saiu do grupo e continua na missão.")}>Sair do grupo</button>` : null}
      </div>`
      : dados.gruposAbertos ? html`<div className="lc-comunidade-opcoes">
          <p className="lc-comunidade-dica">${dados.participando ? "" : "Ou entre já com um grupo. "}Até a largada você pode formar um grupo de até ${dados.tamanhoGrupo} jogadores:
            batida a meta de ${pontos(dados.metaGrupo)} compras entre vocês, cada um ganha +${pontos(dados.xpGrupo)} XP.</p>
          <form onSubmit=${event => { event.preventDefault(); agir("criar", `${base}/groups`, { nome, aberto }, "Grupo criado. Mande o código para os amigos."); }}>
            <label>Nome do grupo<input value=${nome} maxLength="40" required minLength="3" onInput=${e => setNome(e.currentTarget.value)} /></label>
            <label className="lc-comunidade-check"><input type="checkbox" checked=${aberto} onChange=${e => setAberto(e.currentTarget.checked)} />
              Aceitar jogadores sem código</label>
            <button type="submit" className="lc-btn lc-btn-primary" disabled=${ocupado !== ""}>${ocupado === "criar" ? "Criando…" : "Criar grupo"}</button>
          </form>
          <form onSubmit=${event => { event.preventDefault(); agir("codigo", `${base}/groups/join`, { codigo }, "Você entrou no grupo."); }}>
            <label>Código de um amigo<input value=${codigo} maxLength="12" required onInput=${e => setCodigo(e.currentTarget.value.toUpperCase())} /></label>
            <button type="submit" className="lc-btn lc-btn-ghost" disabled=${ocupado !== ""}>Entrar com código</button>
          </form>
          <button type="button" className="lc-btn lc-btn-ghost" disabled=${ocupado !== ""}
            onClick=${() => agir("auto", `${base}/groups/join`, { codigo: "" }, "Você entrou num grupo aberto.")}>Entrar num grupo aberto</button>
          <small>Sem código, você entra no grupo aberto mais antigo que ainda tem vaga.</small>
        </div>`
      : html`<p className="lc-comunidade-dica">Os grupos fecharam na largada; você soma para a meta da loja.</p>` : null}

    ${aviso ? html`<p className="lc-opiniao-aviso" role="status">${aviso}</p>` : null}
    ${erro ? html`<p className="lc-form-notice error" role="alert">${erro}</p>` : null}
  </section>`;
}
