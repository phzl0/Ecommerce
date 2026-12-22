/** Painel da Missão da Comunidade (22/12/2026; etapa 4) dentro do cartão do evento: a pista da meta da loja com as
 *  4 linhas de chegada e o prêmio de cada uma, quem participa (basta comprar 1 produto no período, sem botão), os
 *  prêmios já recebidos e um card pequeno de grupo, que abre a janela com o pódio (eventos-podio.js).
 *  Estilos em eventos-pagina.css. */
import { useEffect, useState } from "./vendor/react-bundle.js";
import { AppLink, getJson, html, pontos, postJson } from "./common.js";
import { Icon } from "./experience.js";
import { JanelaGrupo, nomeLinha, premioLinha } from "./eventos-podio.js";

function Linha({ linha, batida }) {
  const texto = premioLinha(linha);
  return html`<li className="lc-com-linha" data-batida=${batida ? "sim" : null} style=${{ "--pos": `${linha.marco}%` }}>
    <span className="lc-com-bandeira" aria-hidden="true"><${Icon} name=${batida ? "check" : "flame"} /></span>
    <span className="lc-com-premio">
      <span className="lc-com-premio-arte">${linha.produtoImagem ? html`<img src=${linha.produtoImagem} alt="" loading="lazy" decoding="async" />`
        : html`<${Icon} name=${linha.cupomPercentual ? "tag" : "bolt"} />`}</span>
      <strong>${linha.marco}%</strong><small>${texto}</small>
    </span>
    <span className="lc-sr-only">${`${nomeLinha(linha.marco)}: ${texto}${batida ? " (alcançada)" : ""}`}</span>
  </li>`;
}

export function PainelComunidade({ evento, auth }) {
  const [dados, setDados] = useState(null);
  const [janela, setJanela] = useState(null);
  const [ocupado, setOcupado] = useState(false);
  const [erro, setErro] = useState("");
  const carregar = () => getJson(`/api/events/${evento.id}/community`).then(setDados).catch(() => setErro("Não foi possível carregar a missão."));
  useEffect(() => { carregar(); }, [evento.id, auth.authenticated]);
  if (!dados) return html`<div className="lc-comunidade reserva" aria-hidden="true"></div>`;
  const equipe = auth.authenticated && auth.role && auth.role !== "CLIENTE";
  const grupo = dados.grupo;
  const linhasLoja = dados.linhas.filter(l => l.marco > 0);
  const entrarAberto = async () => {
    setOcupado(true); setErro("");
    try {
      await postJson(`/api/account/events/${evento.id}/community/groups/join`, { codigo: "" });
      await carregar();
      setJanela("grupo");
    } catch (falha) {
      setErro(falha.message);
    } finally {
      setOcupado(false);
    }
  };

  return html`<section className="lc-comunidade" aria-label=${`Missão da Comunidade: ${evento.titulo}`}>
    <header className="lc-comunidade-numeros">
      <strong>${pontos(dados.compras)}</strong><span>de ${pontos(dados.meta)} compras da loja</span>
      <em>${dados.porcentagem}%</em>
      <small><${Icon} name="users" />${`${pontos(dados.participantes)} ${dados.participantes === 1 ? "participante" : "participantes"} · ${pontos(dados.totalGrupos)} ${dados.totalGrupos === 1 ? "grupo" : "grupos"}`}</small>
    </header>
    <div className="lc-com-pista">
      <div className="lc-comunidade-barra" role="progressbar" aria-valuemin="0" aria-valuemax="100" aria-valuenow=${dados.porcentagem}
        aria-label="Meta da comunidade"><span style=${{ transform: `scaleX(${dados.porcentagem / 100})` }}></span></div>
      <ol className="lc-com-linhas" aria-label="Linhas de chegada">
        ${linhasLoja.map(l => html`<${Linha} key=${l.marco} linha=${l} batida=${dados.marcosBatidos.includes(l.marco)} />`)}
      </ol>
    </div>

    <div className="lc-com-rodape">
      <p className="lc-com-participar" data-dentro=${dados.participando ? "sim" : null}>
        <${Icon} name=${dados.participando ? "check" : "cart"} />
        ${!auth.authenticated ? html`<span><strong>Para participar, basta comprar 1 produto</strong> no período. <a href="/login?returnUrl=%2Feventos">Entre na sua conta</a>.</span>`
          : equipe ? html`<span>A equipe da loja acompanha, mas não participa.</span>`
          : dados.participando ? html`<span><strong>Você está participando</strong> com ${dados.minhasCompras} ${dados.minhasCompras === 1 ? "compra" : "compras"} no período.
              ${dados.xpRecebido ? html` Já recebeu <strong>+${pontos(dados.xpRecebido)} XP</strong>.` : null}</span>`
          : dados.podeParticipar ? html`<span><strong>Para participar, basta comprar 1 produto</strong> no período. Você entra sozinho, sem botão.${" "}
              <${AppLink} href="/catalogo">Ver produtos<//></span>`
          : html`<span>A missão terminou.</span>`}
      </p>

      ${auth.authenticated && !equipe ? grupo ? html`<button type="button" className="lc-com-grupo" onClick=${() => setJanela("grupo")}>
          <span className="lc-com-grupo-rostos" aria-hidden="true">${grupo.membros.slice(0, 6).map((m, i) => html`<b key=${i} data-voce=${m.voce ? "sim" : null}>${m.nome.slice(0, 1).toUpperCase()}</b>`)}</span>
          <span><strong>${grupo.nome}</strong><small>${grupo.membros.length} de ${grupo.membros.length + grupo.vagas} · ${grupo.compras} de ${grupo.meta} compras</small></span>
          <span className="lc-com-grupo-ver">Ver pódio <${Icon} name="right" /></span>
        </button>`
        : dados.gruposAbertos ? html`<div className="lc-com-grupo opcoes">
            <span><strong>Jogue em grupo</strong><small>Até ${dados.tamanhoGrupo} jogadores, prêmio extra para cada um.</small></span>
            <div>
              <button type="button" className="lc-btn lc-btn-primary" onClick=${() => setJanela("criar")}>Criar grupo</button>
              <button type="button" className="lc-btn lc-btn-ghost" onClick=${() => setJanela("codigo")}>Tenho um código</button>
              <button type="button" className="lc-btn lc-btn-ghost" disabled=${ocupado} onClick=${entrarAberto}>Entrar num grupo aberto</button>
            </div>
          </div>`
        : html`<p className="lc-com-grupo fechado">Os grupos fecharam na largada; quem compra soma para a meta da loja.</p>` : null}
    </div>
    ${erro ? html`<p className="lc-form-notice error" role="alert">${erro}</p>` : null}
    ${janela ? html`<${JanelaGrupo} evento=${evento} dados=${dados} modo=${janela} aoMudar=${carregar}
      aoFechar=${() => setJanela(null)} />` : null}
  </section>`;
}
