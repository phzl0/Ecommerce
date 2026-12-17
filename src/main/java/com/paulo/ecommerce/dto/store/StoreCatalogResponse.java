package com.paulo.ecommerce.dto.store;

import java.util.List;

/** {@code buscaAproximada}: nada bateu exatamente com a busca e mostramos produtos parecidos. */
public record StoreCatalogResponse(
        List<StoreCategoryResponse> categorias,
        List<StoreProductCardResponse> produtos,
        long total, int pagina, boolean temProxima,
        com.paulo.ecommerce.service.FacetasService.Facetas filtros, boolean buscaAproximada
) {
}
