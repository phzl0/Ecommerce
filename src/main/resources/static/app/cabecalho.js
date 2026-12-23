/** Peças do cabeçalho no padrão Mercado Livre (etapa C): menu do perfil com a faixa PassLevel e menus que fecham sozinhos. */
import { useEffect, useRef } from "./vendor/react-bundle.js";
import { Icon } from "./experience.js";
import { useResumoPasse } from "./jogo.js";
import { AppLink, getCsrfToken, html } from "./common.js";

/** Menu em <details> que fecha ao clicar fora, com Esc (devolvendo o foco) e ao trocar de página. */
export function useMenuQueFecha(route) {
  const ref = useRef(null);
  const fechar = () => { if (ref.current) ref.current.open = false; };
  useEffect(fechar, [route]);
  useEffect(() => {
    const fora = event => { if (!ref.current?.contains(event.target)) fechar(); };
    document.addEventListener("pointerdown", fora);
    return () => document.removeEventListener("pointerdown", fora);
  }, []);
  const onKeyDown = event => {
    if (event.key !== "Escape" || !ref.current?.open) return;
    fechar();
    ref.current.querySelector("summary").focus();
  };
  const onClick = event => { if (event.target.closest("a")) fechar(); };
  return { ref, fechar, onKeyDown, onClick };
}

export const primeiroNome = nome => (nome || "").trim().split(/\s+/)[0] || "Cliente";
const inicial = nome => (nome || "?").trim().charAt(0).toUpperCase();

/** Foto de perfil (etapa D4) ou a inicial do nome. A foto só o dono vê; o endereço muda a cada envio. */
export function Avatar({ auth, className }) {
  return html`<span className=${className} aria-hidden="true">${auth.fotoPerfil
    ? html`<img src=${`/api/account/avatar?v=${auth.fotoPerfil}`} alt="" decoding="async" />` : inicial(auth.nome)}</span>`;
}

/** Faixa do PassLevel (no menu do perfil e no menu do celular): nível e prêmios prontos, leva ao passe. */
export function FaixaPassLevel({ auth }) {
  const resumo = useResumoPasse(auth);
  const premios = resumo?.recompensasDisponiveis || 0;
  return html`<${AppLink} href="/passe" className="lc-faixa-passlevel">
    <span className="lc-passlevel-marca" aria-hidden="true">Pass<b>Level</b></span>
    <span>${!resumo ? "Veja seu nível e seus prêmios"
      : premios ? `Nível ${resumo.nivel} · ${premios} ${premios === 1 ? "prêmio" : "prêmios"}`
      : `Nível ${resumo.nivel} de ${resumo.totalNiveis}`}</span>
    <${Icon} name="right" />
  <//>`;
}

/** Menu do perfil: 304 px, avatar e nome no topo, faixa PassLevel e os atalhos da conta em grupos. */
export function MenuPerfil({ auth, route, admin }) {
  const menu = useMenuQueFecha(route);
  const grupos = [
    [["/pedidos", "Compras"], ["/conta/favoritos", "Favoritos"], ["/conta/digitais", "Produtos digitais"], ["/conta/correio", "Correio"]],
    [["/passe", "Passe mensal"], ["/passe/missoes", "Missões"], ["/conta/beneficios", "Meu Baú"], ["/conta/vip", "Meu VIP"]],
    [["/conta", "Minha conta"], ["/conta/endereco", "Endereços"], ["/conta/vender", "Vender na LEVEL"], ["/ajuda", "Ajuda"]],
  ];
  return html`<details className="lc-nav-popover lc-account-popover lc-menu-perfil" ref=${menu.ref} onKeyDown=${menu.onKeyDown}>
    <summary aria-label="Minha conta"><${Avatar} auth=${auth} className="lc-avatar-mini" />
      <span className="lc-menu-nome">${primeiroNome(auth.nome)}</span><${Icon} name="down" /></summary>
    <nav className="lc-popover-panel lc-perfil-painel" aria-label="Menu da conta" onClick=${menu.onClick}>
      <header>
        <${Avatar} auth=${auth} className="lc-avatar-perfil" />
        <span><strong>${auth.nome}</strong><small>${auth.email}</small><${AppLink} href="/perfil">Meu perfil<//></span>
      </header>
      <${FaixaPassLevel} auth=${auth} />
      ${grupos.map((itens, i) => html`<div key=${i} className="lc-perfil-grupo">
        ${itens.map(([href, label]) => html`<${AppLink} key=${href} href=${href}>${label}<//>`)}</div>`)}
      ${admin ? html`<div className="lc-perfil-grupo"><a href="/admin">Administração</a></div>` : null}
      <form action="/auth/logout" method="post" className="lc-perfil-grupo">
        <input type="hidden" name="_csrf" value=${getCsrfToken()} />
        <button type="submit">Sair</button>
      </form>
    </nav>
  </details>`;
}
