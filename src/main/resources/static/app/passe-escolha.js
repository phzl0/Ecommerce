/**
 * Janela de escolha do prêmio (trilha do passe): as opções com foto e o botão 3D/zoom de cada uma.
 * "Selecionar" pede confirmação ("depois não dá para trocar") antes de resgatar. Prêmio ainda bloqueado:
 * só mostra as opções. Fica fora do cartão (portal), em fundo claro, como o visualizador.
 */
import React, { useEffect, useRef, useState } from "./vendor/react-bundle.js";
import { html } from "./common.js";
import { ARTE } from "./jogo.js";
import { BotaoVerDePerto } from "./ver-de-perto.js";

const limpo = nome => (nome || "").replace(/ · demonstração$/i, "");

export function EscolhaPremio({ reward, podeResgatar, motivo, ocupado, erro, aoConfirmar, aoFechar }) {
  const dialogo = useRef(null);
  const [escolhida, setEscolhida] = useState(null);
  useEffect(() => {
    const d = dialogo.current;
    if (d && !d.open) d.showModal();
    return () => { if (d?.open) d.close(); };
  }, []);
  const opcoes = reward.opcoes || [];
  const opcao = opcoes.find(o => o.produtoId === escolhida);
  const foto = o => o.imagemUrl || ARTE.fisico;
  const fechar = () => dialogo.current?.close();

  return React.createPortal(html`<dialog className="lc-dialog lc-claro lc-escolha" ref=${dialogo}
    aria-labelledby="lc-escolha-titulo" onClose=${aoFechar}
    onClick=${event => { if (event.target === dialogo.current) fechar(); }}>
    <header className="lc-escolha-topo">
      <div><small>Nível ${reward.nivel} · ${reward.premium ? "Premium" : "Grátis"}</small>
        <h2 id="lc-escolha-titulo">${opcao ? "Confirmar escolha" : reward.titulo}</h2></div>
      <button type="button" className="lc-escolha-fechar" aria-label="Fechar" onClick=${fechar}>×</button>
    </header>
    ${opcao ? html`<div className="lc-escolha-confirma">
        <img src=${foto(opcao)} alt="" decoding="async" />
        <p>Você escolheu <strong>${limpo(opcao.nome)}</strong>.</p>
        <p className="lc-escolha-aviso" role="note">Depois de confirmar, não é possível trocar o prêmio. Ele vai para o seu Baú.</p>
        ${erro ? html`<p className="lc-form-notice error" role="alert">${erro}</p>` : null}
        <div className="lc-dialog-actions">
          <button type="button" className="lc-dialog-no" disabled=${ocupado} onClick=${() => setEscolhida(null)}>Voltar</button>
          <button type="button" className="lc-dialog-yes" disabled=${ocupado} onClick=${() => aoConfirmar(opcao.produtoId)}>
            ${ocupado ? "Resgatando…" : "Confirmar e resgatar"}</button>
        </div>
      </div>`
    : html`<p className="lc-escolha-dica">${podeResgatar ? "Escolha 1 prêmio. Toque em 3D ou Zoom para ver de perto."
        : motivo || "Veja as opções deste prêmio."}</p>
      <ul className="lc-escolha-lista">
        ${opcoes.map(o => html`<li key=${o.produtoId} data-disponivel=${o.disponivel ? "sim" : "nao"}>
          <span className="lc-escolha-foto"><img src=${foto(o)} alt="" loading="lazy" decoding="async" />
            <${BotaoVerDePerto} titulo=${limpo(o.nome)} angulos=${o.angulos} arte=${foto(o)} /></span>
          <strong>${limpo(o.nome)}</strong>
          ${podeResgatar ? html`<button type="button" className="lc-btn lc-btn-primary" disabled=${!o.disponivel || ocupado}
            aria-label=${`Selecionar ${limpo(o.nome)}`} onClick=${() => setEscolhida(o.produtoId)}>
            ${o.disponivel ? "Selecionar" : "Indisponível"}</button>` : null}
        </li>`)}
      </ul>`}
  </dialog>`, document.body);
}
