package com.paulo.ecommerce.dto.store;

import java.math.BigDecimal;
import java.util.List;

public record StoreProductDetailResponse(
        Long id,
        String nome,
        String sku,
        String marca,
        String descricaoCurta,
        String descricao,
        String imagemUrl,
        BigDecimal preco,
        Integer estoque,
        boolean destaque,
        Double mediaAvaliacoes,
        long totalAvaliacoes,
        StoreCategoryResponse categoria,
        List<StoreProductCardResponse> relacionados,
        List<StoreReviewResponse> avaliacoes,
        String tipo, Long familiaId, String opcao, List<Variacao> variacoes, List<String> imagens,
        BigDecimal pesoKg, BigDecimal comprimentoCm, BigDecimal larguraCm, BigDecimal alturaCm,
        int xpExtra, java.time.LocalDateTime xpExtraFim,
        BigDecimal precoPix, java.time.LocalDateTime promocaoFim,
        List<Caracteristica> fichaTecnica, List<Long> notasPorEstrela, Integer garantiaMeses,
        CompreJunto compreJunto,
        /** Fotos por ângulo (frente, esquerda, direita, cima, baixo) do visualizador 3D; vazio se desligado. */
        java.util.Map<String, String> visualizador,
        /** Marketplace: vendedor terceiro (null = vendido pela LEVEL) e quem envia (LEVEL ou VENDEDOR). */
        com.paulo.ecommerce.service.ReputacaoVendedorService.VendedorPublico vendedor,
        String envioPor
) {
 /** Sugestões do compre junto com o preço que valem quando levadas com este produto; null se não houver. */
 public record CompreJunto(int desconto, List<ItemCombo> itens) {}
 public record ItemCombo(Long id, String nome, String opcao, String imagemUrl, BigDecimal preco, BigDecimal precoCombo,
         int estoque, String tipo) {}
 public record Caracteristica(String nome, String valor) {}
 public record Variacao(Long id,String sku,String opcao,BigDecimal preco,int estoque,String imagemUrl) {}
}
