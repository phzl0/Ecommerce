import { useEffect, useRef, useState } from "./vendor/react-bundle.js";
import { Icon } from "./experience.js";
import { RecentlyViewed } from "./vistos.js";
import { AppLink, ProductCard, SectionHeader, currency, formatCep, html, moveCarousel } from "./common.js";

/** Banners lado a lado: deslizam com o dedo, trocam sozinhos e param enquanto alguém usa. */
function BannerCarousel({ banners }) {
  const [activeIndex, setActiveIndex] = useState(0);
  const [paused, setPaused] = useState(false);
  const track = useRef(null);
  const show = index => {
    const slide = track.current?.children[index];
    if (slide) track.current.scrollTo({
      left: slide.offsetLeft - track.current.children[0].offsetLeft,
      behavior: matchMedia("(prefers-reduced-motion: reduce)").matches ? "auto" : "smooth",
    });
  };

  useEffect(() => {
    if (banners.length < 2 || paused || matchMedia("(prefers-reduced-motion: reduce)").matches) return;
    const timer = window.setTimeout(() => show((activeIndex + 1) % banners.length), 5500);
    return () => window.clearTimeout(timer);
  }, [banners.length, paused, activeIndex]);

  if (!banners.length) return null;
  return html`
    <section className="lc-hero" aria-label="Campanhas em destaque"
      onFocus=${() => setPaused(true)} onPointerDown=${() => setPaused(true)}
      onBlur=${event => { if (!event.currentTarget.contains(event.relatedTarget)) setPaused(false); }}>
      <div className="lc-hero-track" ref=${track} onScroll=${event => {
        const { scrollLeft, children } = event.currentTarget;
        const step = children.length > 1 ? children[1].offsetLeft - children[0].offsetLeft : 1;
        setActiveIndex(Math.min(children.length - 1, Math.round(scrollLeft / step)));
      }}>
        ${banners.map((banner, index) => html`<${AppLink} key=${banner.titulo} href=${banner.ctaHref} className="lc-hero-full" data-tema=${banner.tema}
          aria-label=${`${banner.titulo}: ${banner.ctaLabel}`}>
          <img src=${banner.imagemUrl} alt="" fetchPriority=${index ? "low" : "high"} loading=${index ? "lazy" : "eager"} decoding="async"
            onError=${event => { event.currentTarget.hidden = true; }} />
          <div className="lc-hero-inner">
            <span className="lc-eyebrow">${banner.destaque}</span>
            <${index ? "h2" : "h1"} className="lc-hero-title">${banner.titulo}<//>
            <p>${banner.subtitulo}</p>
          </div>
        <//>`)}
      </div>
      <span className="lc-banner-degrade" aria-hidden="true"></span>
      ${banners.length > 1 ? html`<div className="lc-hero-dots">
        ${banners.map((item, index) => html`
          <button key=${item.titulo} type="button"
            aria-label=${`Mostrar destaque ${index + 1}: ${item.titulo}`}
            aria-pressed=${index === activeIndex}
            onClick=${() => show(index)}></button>
        `)}
      </div>` : null}
    </section>`;
}

/** Só no celular: aviso de uma linha e atalhos redondos, logo abaixo do banner. */
function QuickAccess() {
  return html`<${AppLink} href="/ajuda" className="lc-home-strip"><${Icon} name="refresh" /><span><strong>Devolução grátis</strong> em até 7 dias depois de receber</span><//>
    <nav className="lc-quick" aria-label="Acesso rápido">
      ${[["/ofertas", "Ofertas", "tag"], ["/passe", "Passe", "star"], ["/passe/missoes", "Missões", "pulse"], ["/eventos", "Eventos", "clock"],
        ["/conta/beneficios", "Meu Baú", "gift"], ["/conta/favoritos", "Favoritos", "heart"], ["/conta/digitais", "Digitais", "key"],
        ["/ajuda", "Ajuda", "help"]].map(([href, label, icon]) => html`<${AppLink} key=${href} href=${href}>
        <span><${Icon} name=${icon} /></span>${label}<//>`)}
    </nav>`;
}

/** Atalhos logo abaixo do banner: conta, entrega, pagamento, devolução e passe. */
function Shortcuts({ auth, address }) {
  const cards = [
    auth.authenticated
      ? ["box", "Suas compras", "Acompanhe pedidos, entregas e devoluções.", "/pedidos", "Ver pedidos"]
      : ["user", "Entre na sua conta", "Acompanhe seus pedidos e ganhe XP nas compras.", "/login", "Entrar"],
    ["pin", "Local de entrega", address ? `${address.cidade} · ${formatCep(address.cep)}` : "Informe onde quer receber para ver frete e prazo.",
      "/conta/endereco", address ? "Alterar local" : "Informar local"],
    ["card", "Meios de pagamento", "Pix ou cartão em até 12x, com juros.", "/catalogo", "Ver produtos"],
    ["refresh", "Devolução grátis", "Até 7 dias depois de receber, por arrependimento.", "/termos", "Ver as regras"],
    ["star", "Passe LEVEL", "Compre, cumpra missões e suba de nível.", "/passe", "Conhecer o passe"],
  ];
  return html`<section className="lc-shortcuts" aria-label="Atalhos da loja">
    ${cards.map(([icon, title, text, href, action]) => html`<${href === "/termos" ? "a" : AppLink} key=${title} href=${href} className="lc-shortcut">
      <strong>${title}</strong><${Icon} name=${icon} /><p>${text}</p><span className="lc-shortcut-action">${action}</span>
    <//>`)}
  </section>`;
}

/** Prateleira horizontal com setas; no celular, rola com o dedo. */
export function ProductShelf({ title, products, actionHref = "/catalogo", actionLabel = "Ver catálogo" }) {
  const track = useRef(null);
  if (!products?.length) return null;
  return html`<section className="lc-section lc-home-shelf">
    <${SectionHeader} title=${title} actionHref=${actionHref} actionLabel=${actionLabel} />
    <div className="lc-shelf-window">
      <div className="lc-home-products" ref=${track}>
        ${products.slice(0, 12).map(product => html`<${ProductCard} key=${product.id} product=${product} />`)}
      </div>
      ${products.length > 5 ? html`
        <button type="button" className="lc-shelf-arrow prev" aria-label=${`Voltar em ${title}`} onClick=${() => moveCarousel(track.current, -1)}><${Icon} name="left" /></button>
        <button type="button" className="lc-shelf-arrow next" aria-label=${`Avançar em ${title}`} onClick=${() => moveCarousel(track.current, 1)}><${Icon} name="right" /></button>` : null}
    </div>
  </section>`;
}

const categoryIcons = [
  [/[aá]udio|fone/i, "headphones"], [/casa/i, "home"], [/moda|roupa|camis/i, "shirt"], [/digita|c[oó]digo|jogo/i, "key"],
  [/tecno|inform|perif/i, "laptop"], [/mobil/i, "truck"], [/bem-estar|sa[uú]de|fit/i, "pulse"],
];

function CategoryStrip({ categories }) {
  return html`<nav className="lc-categories" aria-label="Categorias de produtos">
    ${categories.map(category => html`<${AppLink} key=${category.id}
      href=${`/catalogo?categoriaId=${category.id}`} className="lc-category-pill">
      <${Icon} name=${categoryIcons.find(([pattern]) => pattern.test(category.nome))?.[1] || "tag"} /><strong>${category.nome}</strong>
    <//>`)}
  </nav>`;
}

export function HomePage({ data, auth, address, trail }) {
  const featured = [...data.destaques, ...data.novidades].find(product => product.estoque > 0);
  const audio = data.categorias.find(category => /[aá]udio/i.test(category.nome));
  const entertainmentHref = audio ? `/catalogo?categoriaId=${audio.id}` : "/catalogo";
  return html`
    <main className="lc-home">
      <${BannerCarousel} banners=${data.banners} />
      <div className="lc-page lc-home-content">
        <${QuickAccess} />
        <${Shortcuts} auth=${auth} address=${address} />
        ${auth.ready && !auth.authenticated ? html`<div className="lc-home-signup"><strong>Crie uma conta para ganhar XP nas suas compras</strong>
          <a href="/cadastro" className="lc-btn lc-btn-primary">Criar conta</a>
          <p>Já tem uma conta? <a href="/login">Entrar</a></p></div>` : null}
        <${ProductShelf} title="Destaques da loja" products=${data.destaques} />
        <${RecentlyViewed} />
        <section className="lc-section lc-home-categories">
          <${SectionHeader} title="Compre por categoria" actionLabel="Ver todas" />
          <${CategoryStrip} categories=${data.categorias} />
        </section>
        <section className="lc-home-campaigns" aria-label="Campanhas da LEVEL">
          <${AppLink} href=${featured ? `/produto/${featured.id}` : "/catalogo"} className="lc-home-campaign product">
            <div><span>DESTAQUE DA LOJA</span>
              <strong>${featured?.nome || "Seu próximo upgrade"}</strong>
              <small>${featured ? `${currency(featured.preco)} · Ver produto` : "Explorar catálogo"}</small>
            </div>
            ${featured?.imagemUrl ? html`<img src=${featured.imagemUrl} alt="" loading="lazy"
              onError=${event => { event.currentTarget.hidden = true; }} />` : null}
          <//>
          <a href="#campanha-parceria" className="lc-home-campaign entertainment">
            <div><span>PARCERIA FICTÍCIA</span><strong>Noite de cinema CineVerso</strong>
              <small>Conheça a campanha de exemplo</small></div>
            <span className="lc-campaign-play" aria-hidden="true">▶</span>
          </a>
        </section>
        <${ProductShelf} title="Novidades" products=${data.novidades} />
        ${trail}
        <${AppLink} id="campanha-parceria" href=${entertainmentHref} className="lc-hero-full lc-parceria-banner" aria-labelledby="parceria-heading">
          <div className="lc-hero-inner">
            <span className="lc-eyebrow">PARCERIA FICTÍCIA · EXEMPLO</span>
            <h2 id="parceria-heading">CineVerso</h2>
            <p>Prepare o som e escolha o filme. Explore produtos para a sua próxima sessão em casa. Marca inventada, só para demonstração.</p>
          </div>
          <div className="lc-parceria-arte" aria-hidden="true"><span>▶</span></div>
          <span className="lc-banner-degrade" aria-hidden="true"></span>
        <//>
      </div>
    </main>
  `;
}
