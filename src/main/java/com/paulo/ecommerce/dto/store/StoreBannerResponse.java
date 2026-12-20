package com.paulo.ecommerce.dto.store;

/** Banner da página inicial; {@code tema} escolhe as cores (promoção, lançamento, parceria, eventos ou setup). */
public record StoreBannerResponse(
        String titulo,
        String subtitulo,
        String destaque,
        String ctaLabel,
        String ctaHref,
        String imagemUrl,
        String tema
) {
}
