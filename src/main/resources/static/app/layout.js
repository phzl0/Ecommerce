import { useEffect, useRef, useState } from "./vendor/react-bundle.js";
import { HudNivel, eventoDaPagina } from "./jogo.js";
import { SearchBox } from "./busca.js";
import { Brand, Icon } from "./experience.js";
import { NotificationMenu } from "./correio.js";
import { PaymentLogos } from "./pagamento.js";
import { FavoritesMenu } from "./favoritos.js";
import { FaixaPassLevel, MenuPerfil, primeiroNome, Avatar } from "./cabecalho.js";
import { AppLink, BRAND, buildLoginUrl, formatCep, getCsrfToken, html, parseRoute } from "./common.js";

export function NavBar({ totalItems, onSearch, auth, categories, notificationProps, route, address }) {
  const { path } = parseRoute(route);
  const drawer = useRef(null);
  const closeDrawer = () => { if (drawer.current?.open) drawer.current.close(); };
  useEffect(() => { closeDrawer(); }, [route]);
  useEffect(() => {
    const mobile = matchMedia("(max-width: 800px)");
    const onResize = () => { if (!mobile.matches) closeDrawer(); };
    mobile.addEventListener("change", onResize);
    return () => mobile.removeEventListener("change", onResize);
  }, []);
  const addressLink = html`<${AppLink} href=${auth.authenticated ? "/conta/endereco" : buildLoginUrl("/conta/endereco")} className="lc-nav-address">
    <${Icon} name="pin" />
    <span><small>Enviar para</small><strong>${address ? `${address.cidade} · ${formatCep(address.cep)}` : "Adicionar endereço"}</strong></span>
  <//>`;
  const links = [["/", "Início"], ["/catalogo", "Catálogo"], ["/ofertas", "Ofertas"], ["/passe", "Passe mensal"], ["/passe/missoes", "Missões"], ["/eventos", "Eventos"]];
  const staff = ["ADMIN", "OPERACAO", "ATENDIMENTO", "CATALOGO"].includes(auth.role);
  // Para a equipe, "Administração" fica no menu do perfil (como o "Vender" do Mercado Livre); sem conta, só na demonstração local.
  const adminLink = staff || (!auth.authenticated && auth.ambienteLocal)
    ? html`<a className="lc-admin-link" href=${auth.authenticated ? "/admin" : buildLoginUrl("/admin")}>Administração</a>` : null;

  return html`
    <header className="lc-nav-shell">
      <span className="lc-nav-hex" aria-hidden="true"><i></i></span>
      <div className="lc-nav-top">
        <div className="lc-nav-brand-area">
          <${Brand} />
        </div>
        <${SearchBox} onSearch=${onSearch} route=${route} />
        <nav className="lc-nav-tools" aria-label="Sua conta e compras">
          <${HudNivel} auth=${auth} />
          ${auth.authenticated ? html`
            <${MenuPerfil} auth=${auth} route=${route} admin=${staff} />
            <${AppLink} href="/pedidos" className="lc-nav-tool lc-nav-orders"><span>Compras</span><//>
            <${FavoritesMenu} route=${route} />
            <${NotificationMenu} ...${notificationProps} />` : html`
            <${AppLink} href="/cadastro" className="lc-nav-tool lc-nav-texto">Crie a sua conta<//>
            <${AppLink} href="/login" className="lc-nav-tool lc-nav-texto">Entre<//>
            <${AppLink} href=${buildLoginUrl("/pedidos")} className="lc-nav-tool lc-nav-texto">Compras<//>`}
          <button type="button" className="lc-menu-toggle" aria-label="Abrir menu da loja" aria-haspopup="dialog"
            onClick=${() => { if (!drawer.current.open) drawer.current.showModal(); }}><${Icon} name="menu" /></button>
          <${AppLink} href="/sacola" className="lc-nav-tool lc-nav-bag">
            <${Icon} name="cart" /><span>Carrinho</span><strong>${totalItems}</strong>
          <//>
        </nav>
      </div>
      <nav className="lc-nav-bottom" aria-label="Navegação da loja">
        ${addressLink}
        <${AppLink} href="/" current=${path === "/"}>Início<//>
        <details className="lc-nav-popover lc-categories-menu">
          <summary>Categorias <${Icon} name="down" /></summary>
          <div className="lc-popover-panel">
            <a href="/catalogo">Ver todos os produtos</a>
            ${categories.map(category => html`<a key=${category.id} href=${`/catalogo?categoriaId=${category.id}`}>${category.nome}</a>`)}
          </div>
        </details>
        ${links.slice(1).map(([href, label]) => href === "/eventos" ? html`<${LinkEventos} key=${href} current=${path === href} />`
          : html`<${AppLink} key=${href} href=${href} current=${path === href}>${label}<//>`)}
        <${AppLink} href="/ajuda" current=${path === "/ajuda"}>Ajuda<//>
        ${auth.authenticated ? null : adminLink}
      </nav>
      ${path === "/" ? null : html`<nav className="lc-mobile-address" aria-label="Navegação da loja">${addressLink}</nav>`}
      <${MobileMenu} drawer=${drawer} close=${closeDrawer} auth=${auth} path=${path} categories=${categories}
        adminLink=${adminLink} />
    </header>
  `;
}

/** Menu do celular: tela cheia, com a conta no topo e tudo o que no computador fica no cabeçalho. */
function MobileMenu({ drawer, close, auth, path, categories, adminLink }) {
  const item = ([href, label, icon]) => html`<${AppLink} key=${href} href=${href} current=${path === href}><${Icon} name=${icon} /><span>${label}</span><//>`;
  return html`<dialog className="lc-mobile-drawer" ref=${drawer} aria-label="Menu da loja">
    <header>
      ${auth.authenticated ? html`<${Avatar} auth=${auth} className="lc-drawer-avatar" />`
        : html`<span className="lc-drawer-avatar" aria-hidden="true"><${Icon} name="user" /></span>`}
      <div onClick=${event => { if (event.target.closest("a")) close(); }}>
        <strong>${auth.authenticated ? `Olá, ${primeiroNome(auth.nome)}` : "Boas-vindas"}</strong>
        ${auth.authenticated ? html`<${AppLink} href="/conta">Minha conta ›<//>`
          : html`<span><a href="/login">Entrar</a> ou <a href="/cadastro">criar conta</a></span>`}
      </div>
      <button type="button" autoFocus aria-label="Fechar menu" onClick=${close}>×</button>
    </header>
    ${auth.authenticated ? html`<div className="lc-drawer-passlevel" onClick=${event => { if (event.target.closest("a")) close(); }}><${FaixaPassLevel} auth=${auth} /></div>` : null}
    <nav aria-label="Menu lateral" onClick=${event => { if (event.target.closest("a")) close(); }}>
      ${[["/", "Início", "home"], ["/catalogo", "Catálogo", "search"], ["/ofertas", "Ofertas", "tag"]].map(item)}
      ${categories.length ? html`<details><summary><${Icon} name="menu" /><span>Categorias</span></summary>
        ${categories.map(category => html`<${AppLink} key=${category.id} href=${`/catalogo?categoriaId=${category.id}`}>${category.nome}<//>`)}
      </details>` : null}
      ${[["/passe", "Passe mensal", "star"], ["/passe/missoes", "Missões", "pulse"], ["/eventos", "Eventos", "flame"]].map(item)}
      ${auth.authenticated ? html`<hr />${[["/pedidos", "Meus pedidos", "box"], ["/conta/favoritos", "Favoritos", "heart"],
        ["/conta/digitais", "Produtos digitais", "key"], ["/conta/vip", "Meu VIP", "shield"], ["/conta/beneficios", "Meu Baú", "gift"],
        ["/perfil", "Meu perfil", "user"]].map(item)}` : null}
      <hr />
      ${item(["/ajuda", "Ajuda", "help"])}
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
        <div key=${icon}><${Icon} name=${icon} /><strong>${title}</strong><p>${text}</p>${icon === "card" ? html`<${PaymentLogos} />` : null}</div>`)}
    </section>
    <div className="lc-footer-inner">
      <div className="lc-footer-columns">
        <section aria-labelledby="footer-about">
          <h2 id="footer-about">Institucional</h2>
          <p><strong>${BRAND}</strong></p>
          <p>Loja com missões, XP e recompensas.</p>
          <a href="/termos">Termos de uso</a>
          <a href="/privacidade">Política de privacidade</a>
          <a href="/regulamento">Regulamento do programa</a>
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

/** "Eventos" em destaque no menu: chama na cor dos eventos e um ponto pulsando quando há evento ao vivo
 *  (o evento vem na própria página, meta lc-evento). */
function LinkEventos({ current }) {
  const [evento] = useState(eventoDaPagina);
  const agora = Date.now();
  const aoVivo = evento != null && new Date(evento.inicio) <= agora && new Date(evento.fim) > agora;
  return html`<${AppLink} href="/eventos" current=${current} className="lc-nav-eventos">
    <${Icon} name="flame" />Eventos${aoVivo ? html`<span className="lc-nav-eventos-ponto" aria-hidden="true"></span><span className="lc-sr-only"> (evento ao vivo)</span>` : null}
  <//>`;
}
