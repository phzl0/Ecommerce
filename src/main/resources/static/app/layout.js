import { useEffect, useRef, useState } from "./vendor/react-bundle.js";
import { SearchBox } from "./busca.js";
import { Brand, Icon, NotificationMenu } from "./experience.js";
import { AppLink, BRAND, buildLoginUrl, formatCep, getCsrfToken, html, parseRoute } from "./common.js";

export function NavBar({ totalItems, onSearch, auth, categories, notificationProps, route, dark, toggleTheme, address }) {
  const { path } = parseRoute(route);
  const account = useRef(null);
  const drawer = useRef(null);
  const closeAccount = () => { if (account.current) account.current.open = false; };
  const closeDrawer = () => { if (drawer.current?.open) drawer.current.close(); };
  useEffect(() => { closeAccount(); closeDrawer(); }, [route]);
  useEffect(() => {
    const mobile = matchMedia("(max-width: 800px)");
    const onResize = () => { if (!mobile.matches) closeDrawer(); };
    const onOutside = event => { if (!account.current?.contains(event.target)) closeAccount(); };
    mobile.addEventListener("change", onResize);
    document.addEventListener("pointerdown", onOutside);
    return () => {
      mobile.removeEventListener("change", onResize);
      document.removeEventListener("pointerdown", onOutside);
    };
  }, []);
  const addressLink = html`<${AppLink} href=${auth.authenticated ? "/conta/endereco" : buildLoginUrl("/conta/endereco")} className="lc-nav-address">
    <${Icon} name="pin" />
    <span><small>Entregar em</small><strong>${address ? `${address.cidade} · ${formatCep(address.cep)}` : "Adicionar endereço"}</strong></span>
  <//>`;
  const links = [["/", "Início"], ["/catalogo", "Catálogo"], ["/catalogo?pix=true", "Ofertas"], ["/passe", "Passe mensal"], ["/passe/missoes", "Missões"]];
  const adminLink = auth.role === "ADMIN" || (!auth.authenticated && auth.ambienteLocal)
    ? html`<a className="lc-admin-link" href=${auth.authenticated ? "/admin" : buildLoginUrl("/admin")}>Administração</a>` : null;

  return html`
    <header className="lc-nav-shell">
      <div className="lc-nav-top">
        <div className="lc-nav-brand-area">
          <${Brand} />
        </div>
        <${SearchBox} onSearch=${onSearch} route=${route} />
        <nav className="lc-nav-tools" aria-label="Sua conta e compras">
          <button className="lc-theme-toggle" type="button" aria-label="Modo escuro"
            aria-pressed=${dark} title=${dark ? "Ativar tema claro" : "Ativar tema escuro"} onClick=${toggleTheme}>
            <${Icon} name=${dark ? "sun" : "moon"} />
          </button>
          <details className="lc-nav-popover lc-account-popover" ref=${account} onKeyDown=${event => {
            if (event.key !== "Escape" || !account.current.open) return;
            closeAccount();
            account.current.querySelector("summary").focus();
          }}>
            <summary aria-label="Minha conta"><${Icon} name="user" /><span>${auth.authenticated ? "Minha conta" : "Entrar"}</span></summary>
            <nav className="lc-popover-panel" aria-label="Menu da conta" onClick=${event => {
              if (event.target.closest("a")) closeAccount();
            }}>
              ${auth.authenticated ? html`
                <${AppLink} href="/perfil">Meu perfil<//><${AppLink} href="/conta/vip">Meu VIP<//><${AppLink} href="/conta/digitais">Meus produtos digitais<//>
                <${AppLink} href="/pedidos">Meus pedidos<//>
                <${AppLink} href="/conta/favoritos">Meus favoritos<//>
                <${AppLink} href="/conta/beneficios">Meu Baú<//>
                <${AppLink} href="/conta">Gerenciar conta<//>
                <form action="/auth/logout" method="post">
                  <input type="hidden" name="_csrf" value=${getCsrfToken()} />
                  <button type="submit">Sair</button>
                </form>` : html`<${AppLink} href="/login">Entrar<//><${AppLink} href="/cadastro">Criar conta<//>`}
            </nav>
          </details>
          ${auth.authenticated ? html`<${AppLink} href="/pedidos" className="lc-nav-tool lc-nav-orders"><span>Compras</span><//>` : null}
          <${AppLink} href="/conta/favoritos" className="lc-nav-tool lc-nav-favorites"><${Icon} name="heart" /><span>Favoritos</span><//>
          ${auth.authenticated ? html`<${NotificationMenu} ...${notificationProps} />` : null}
          <button type="button" className="lc-menu-toggle" aria-label="Abrir menu da loja" aria-haspopup="dialog"
            onClick=${() => { if (!drawer.current.open) drawer.current.showModal(); }}><${Icon} name="menu" /></button>
          <${AppLink} href="/sacola" className="lc-nav-tool lc-nav-bag">
            <${Icon} name="bag" /><span>Sacola</span><strong>${totalItems}</strong>
          <//>
        </nav>
      </div>
      <nav className="lc-nav-bottom" aria-label="Navegação da loja">
        ${addressLink}
        <${AppLink} href="/" current=${path === "/"}>Início<//>
        <details className="lc-nav-popover lc-categories-menu">
          <summary><${Icon} name="menu" /> Categorias</summary>
          <div className="lc-popover-panel">
            <a href="/catalogo">Ver todos os produtos</a>
            ${categories.map(category => html`<a key=${category.id} href=${`/catalogo?categoriaId=${category.id}`}>${category.nome}</a>`)}
          </div>
        </details>
        ${links.slice(1).map(([href, label]) => html`<${AppLink} key=${href} href=${href} current=${path === href}>${label}<//>`)}
        <${AppLink} href="/ajuda" current=${path === "/ajuda"}>Ajuda<//>
        ${adminLink}
      </nav>
      ${path === "/" ? null : html`<nav className="lc-mobile-address" aria-label="Navegação da loja">${addressLink}</nav>`}
      <${MobileMenu} drawer=${drawer} close=${closeDrawer} auth=${auth} path=${path} categories=${categories}
        dark=${dark} toggleTheme=${toggleTheme} adminLink=${adminLink} />
    </header>
  `;
}

/** Menu do celular: tela cheia, com a conta no topo e tudo o que no computador fica no cabeçalho. */
function MobileMenu({ drawer, close, auth, path, categories, dark, toggleTheme, adminLink }) {
  const item = ([href, label, icon]) => html`<${AppLink} key=${href} href=${href} current=${path === href}><${Icon} name=${icon} /><span>${label}</span><//>`;
  return html`<dialog className="lc-mobile-drawer" ref=${drawer} aria-label="Menu da loja">
    <header>
      <span className="lc-drawer-avatar" aria-hidden="true">${auth.authenticated ? (auth.nome || "?").trim().charAt(0).toUpperCase() : html`<${Icon} name="user" />`}</span>
      <div onClick=${event => { if (event.target.closest("a")) close(); }}>
        <strong>${auth.authenticated ? `Olá, ${(auth.nome || "").trim().split(" ")[0]}` : "Boas-vindas"}</strong>
        ${auth.authenticated ? html`<${AppLink} href="/conta">Minha conta ›<//>`
          : html`<span><a href="/login">Entrar</a> ou <a href="/cadastro">criar conta</a></span>`}
      </div>
      <button type="button" autoFocus aria-label="Fechar menu" onClick=${close}>×</button>
    </header>
    <nav aria-label="Menu lateral" onClick=${event => { if (event.target.closest("a")) close(); }}>
      ${[["/", "Início", "home"], ["/catalogo", "Catálogo", "search"], ["/catalogo?pix=true", "Ofertas", "tag"]].map(item)}
      ${categories.length ? html`<details><summary><${Icon} name="menu" /><span>Categorias</span></summary>
        ${categories.map(category => html`<${AppLink} key=${category.id} href=${`/catalogo?categoriaId=${category.id}`}>${category.nome}<//>`)}
      </details>` : null}
      ${[["/passe", "Passe mensal", "star"], ["/passe/missoes", "Missões", "pulse"]].map(item)}
      ${auth.authenticated ? html`<hr />${[["/pedidos", "Meus pedidos", "box"], ["/conta/favoritos", "Favoritos", "heart"],
        ["/conta/digitais", "Produtos digitais", "key"], ["/conta/vip", "Meu VIP", "shield"], ["/conta/beneficios", "Meu Baú", "gift"],
        ["/perfil", "Meu perfil", "user"]].map(item)}` : null}
      <hr />
      ${item(["/ajuda", "Ajuda", "help"])}
      <button type="button" aria-label="Modo escuro" aria-pressed=${dark} onClick=${toggleTheme}>
        <${Icon} name=${dark ? "sun" : "moon"} /><span>Modo escuro</span><small>${dark ? "Ligado" : "Desligado"}</small></button>
      ${adminLink}
      ${auth.authenticated ? html`<form action="/auth/logout" method="post"><input type="hidden" name="_csrf" value=${getCsrfToken()} />
        <button type="submit">Sair</button></form>` : null}
    </nav>
  </dialog>`;
}

export function Footer({ auth }) {
  return html`<footer className="lc-footer">
    <section className="lc-footer-promises" aria-label="Por que comprar aqui">
      ${[["card", "Pague com Pix ou cartão", "Em até 12x no cartão, com juros, pelo Mercado Pago."],
        ["refresh", "Devolução grátis em 7 dias", "Desistiu depois de receber? A loja paga o frete de volta."],
        ["shield", "Compra acompanhada", "Veja cada etapa do pedido e fale com a loja por ele."]].map(([icon, title, text]) => html`
        <div key=${icon}><${Icon} name=${icon} /><strong>${title}</strong><p>${text}</p></div>`)}
    </section>
    <div className="lc-footer-inner">
      <div className="lc-footer-columns">
        <section aria-labelledby="footer-about">
          <h2 id="footer-about">Institucional</h2>
          <p><strong>${BRAND}</strong></p>
          <p>Loja com missões, XP e recompensas.</p>
          <a href="/termos">Termos de uso</a>
          <a href="/privacidade">Política de privacidade</a>
        </section>
        <nav aria-labelledby="footer-support">
          <h2 id="footer-support">Suporte</h2>
          <${AppLink} href="/ajuda">Central de ajuda<//>
          <${AppLink} href="/pedidos">Acompanhar pedido<//>
          <${AppLink} href="/conta">Minha conta<//>
          <${AppLink} href="/conta/beneficios">Meu Baú<//>
          ${auth?.emailAtendimento ? html`<a href=${`mailto:${auth.emailAtendimento}`}>Fale conosco: ${auth.emailAtendimento}</a>` : null}
        </nav>
        <section aria-labelledby="footer-contact">
          <h2 id="footer-contact">Contato</h2>
          <p>suporte@levelcommerce.example</p>
          <p>(00) 0000-0000</p>
          <small>Canais fictícios para demonstração.</small>
        </section>
        <section aria-labelledby="footer-company">
          <h2 id="footer-company">Dados da empresa</h2>
          <address>LEVEL COMMERCE LTDA<br />Rua Exemplo, 100 · Centro<br />São Paulo / SP · CEP 00000-000</address>
          <p>CNPJ 00.000.000/0000-00</p>
          <small>Endereço e cadastro fictícios.</small>
        </section>
      </div>
      <div className="lc-footer-bottom">
        <span>${BRAND}</span>
        <span>Ambiente demonstrativo</span>
      </div>
    </div>
  </footer>`;
}
