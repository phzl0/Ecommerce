/** Carrossel de banners da página inicial e da página de eventos (mesmo visual, `.lc-hero-full`). */
import { useEffect, useRef, useState } from "./vendor/react-bundle.js";
import { AppLink, html } from "./common.js";

/** Banners lado a lado: deslizam com o dedo, trocam sozinhos e param enquanto alguém usa. */
export function BannerCarousel({ banners, rotulo = "Campanhas em destaque" }) {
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
    <section className="lc-hero" aria-label=${rotulo}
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

