package com.paulo.ecommerce.dto.api;

public record AuthStatusResponse(
    boolean authenticated,
    Long id,
    String nome,
    String email,
    String tema,
    Long avatarPasse,
    Long badgePasse,
    String role,
    boolean ambienteLocal,
    boolean cadastroCompleto,
    boolean cpfPendente,
    boolean termosPendentes,
    String emailAtendimento,
    boolean emailConfirmado,
    boolean recuperacaoSenha,
    /** Versão da foto de perfil (muda a cada envio) ou null sem foto. */
    String fotoPerfil,
    /** Venda do Passe Premium aberta (pagamento real ligado ou simulação local). */
    boolean compraPremium) {}
