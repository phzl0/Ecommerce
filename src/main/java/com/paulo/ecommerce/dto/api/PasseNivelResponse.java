package com.paulo.ecommerce.dto.api;

public record PasseNivelResponse(
    long recompensaId,
    boolean premium,
    int nivel,
    int xpNecessario,
    String titulo,
    String descricao,
    String tipoDigital,
    String codigo,
    boolean desbloqueado,
    boolean resgatado,
    boolean disponivelParaResgate,
    int progressoPercentual,
    java.util.List<Opcao> opcoes,
    /** fisico, digital, cupom ou visual (tema, avatar, emblema). */
    String categoria,
    /** Destaque visual: lendario, epico, raro ou comum. Fixo por tipo, nunca sorteado (regra 7). */
    String destaque,
    /** Foto da primeira opção de produto, quando houver. */
    String imagemUrl,
    /** Fotos por ângulo do visualizador 3D (produto da primeira opção, se visualizável); vazio sem elas. */
    java.util.Map<String, String> angulos,
    /** Mostra a etiqueta de raridade em cima do card (físico sempre; digital, se o admin marcou no produto). */
    boolean etiqueta) {
  /** Opção de um prêmio de escolha: foto e ângulos do visualizador 3D (vazio quando o produto não tem). */
  public record Opcao(Long produtoId, String nome, boolean disponivel, String imagemUrl, java.util.Map<String, String> angulos) {}
}
