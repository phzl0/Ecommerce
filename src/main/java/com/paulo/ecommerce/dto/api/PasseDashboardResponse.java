package com.paulo.ecommerce.dto.api;

import java.util.List;

public record PasseDashboardResponse(
    boolean premiumAtivo,
    java.math.BigDecimal precoPremium,
    java.time.LocalDateTime premiumValidoAte,
    String temporadaNome,
    String temporadaPeriodo,
    int xpTotal,
    int nivelAtual,
    int totalNiveis,
    int xpPorNivel,
    int xpNoNivelAtual,
    int xpParaProximoNivel,
    List<PasseNivelResponse> niveis,
    List<PasseMissaoResponse> missoesDiarias,
    List<PasseMissaoResponse> missoesSemanais,
    List<PasseMissaoResponse> missoesMensais,
    List<PasseHistoricoXpResponse> historico,
    List<ProdutoAvaliavel> produtosParaAvaliar,
    /** Último dia da temporada (contagem regressiva no passe). */
    java.time.LocalDate temporadaFim,
    /** Dias seguidos de check-in (conta a partir de ontem se ainda não houve check-in hoje). */
    int sequenciaDias,
    /** Tutorial da primeira entrada no passe; null depois de concluído ou pulado. */
    com.paulo.ecommerce.service.TutorialPasse.Tutorial tutorial,
    /** Pontos VIP que o passe rende (comparação Gratuito × Premium): por missão e pela compra do Premium. */
    VipDoPasse vip) {

  public record VipDoPasse(int porMissao, int bonusPremium, int bonusPrimeiroPremium) {}

  public record ProdutoAvaliavel(Long id, String nome, String imagemUrl, java.math.BigDecimal preco, int estoque, String descricaoCurta) {}
}
