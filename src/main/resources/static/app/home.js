import { useEffect, useRef, useState } from "./vendor/react-bundle.js";
import { Icon } from "./experience.js";
import { RecentlyViewed } from "./vistos.js";
import { AppLink, ProductCard, SectionHeader, currency, formatCep, html, moveCarousel } from "./common.js";

function BannerCarousel({ banners }) {
  const [activeIndex, setActiveIndex] = useState(0);
  const [focused, setFocused] = useState(false);

  useEffect(() => {
    if (banners.length < 2 || focused || matchMedia("(prefers-reduced-motion: reduce)").matches) return;
    const interval = window.setInterval(() => setActiveIndex(index => (index + 1) % banners.length), 5500);
    return () => window.clearInterval(interval);
  }, [banners.length, focused]);

  const banner = banners[activeIndex];
  if (!banner) return null;

  return html`
    <section className="lc-hero-full" aria-label="Campanhas em destaque"
      onFocus=${() => setFocused(true)}
      onBlur=${event => { if (!event.currentTarget.contains(event.relatedTarget)) setFocused(false); }}>
      <img key=${banner.imagemUrl} src=${banner.imagemUrl} alt="" fetchPriority="high"
        onError=${event => { event.currentTarget.hidden = true; }} />
      <div className="lc-hero-inner">
        <span className="lc-eyebrow">${banner.destaque}</span>
        <h1>${banner.titulo}</h1>
        <p>${banner.subtitulo}</p>
        <${AppLink} href=${banner.ctaHref} className="lc-btn lc-btn-primary">${banner.ctaLabel}<//>
        <div className="lc-hero-dots">
          ${banners.map((item, index) => html`
            <button key=${item.titulo} type="button"
              aria-label=${`Mostrar destaque ${index + 1}: ${item.titulo}`}
              aria-pressed=${index === activeIndex}
              onClick=${() => setActiveIndex(index)}></button>
          `)}
        </div>
      </div>
    </section>`;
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
        <${Shortcuts} auth=${auth} address=${address} />
        <${ProductShelf} title="Destaques da loja" products=${data.destaques} />
        <${RecentlyViewed} />
        <section className="lc-section lc-home-categories">
          <${SectionHeader} title="Compre por categoria" actionLabel="Todas as categorias" />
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
          <a href="#campanha-netflix" className="lc-home-campaign entertainment">
            <div><span>ENTRETENIMENTO</span><strong>Noite de cinema</strong>
              <small>Conheça a campanha demonstrativa</small></div>
            <span className="lc-campaign-play" aria-hidden="true">▶</span>
          </a>
        </section>
        <${ProductShelf} title="Novidades" products=${data.novidades} />
        ${trail}
        <section id="campanha-netflix" className="lc-hero-full lc-netflix-banner" aria-labelledby="netflix-heading">
          <div className="lc-hero-inner">
            <span className="lc-eyebrow">CAMPANHA FICTÍCIA</span>
            <h2 id="netflix-heading">Netflix</h2>
            <p>Prepare o som e escolha o filme. Explore produtos para a sua próxima sessão em casa.</p>
            <${AppLink} href=${entertainmentHref} className="lc-btn lc-netflix-action">Ver produtos para a sessão<//>
          </div>
          <div className="lc-netflix-art" aria-hidden="true"><span>▶</span></div>
        </section>
      </div>
    </main>
  `;
}
