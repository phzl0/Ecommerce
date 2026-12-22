package com.paulo.ecommerce.service.email;

/** Os e-mails automáticos da loja, na ordem em que aparecem no admin. A chave é o nome do template. */
public enum EmailTipo {
  BOAS_VINDAS("boas-vindas", "Boas-vindas", "Ao criar a conta.", false, true,
      "Sua conta foi criada. A partir de agora, tudo fica em um só lugar:"),
  CONFIRMACAO_EMAIL("confirme-email", "Confirmação de e-mail", "Ao criar a conta ou quando o cliente pede outro link.", true, true,
      "Confirme que este e-mail é seu para receber os avisos dos seus pedidos."),
  RECUPERACAO_SENHA("recuperacao-senha", "Recuperação de senha", "Quando o cliente pede para redefinir a senha.", true, true,
      "Recebemos um pedido para redefinir a senha da sua conta. Use o botão abaixo para criar uma nova senha."),
  SENHA_ALTERADA("senha-alterada", "Senha alterada", "Depois que a senha é trocada (aviso de segurança).", true, true,
      "A senha da sua conta foi alterada. Por segurança, as outras sessões abertas foram encerradas."),
  CODIGO_ACESSO("conta-codigo", "Código de acesso (aparelho novo)", "Quando o cliente entra por um aparelho novo e precisa confirmar com o código.", true, false,
      "Use este código para terminar de entrar na sua conta."),
  TROCA_EMAIL_CONFIRMAR("email-troca-confirmar", "Troca de e-mail: confirmação", "Vai para o endereço novo com o link que conclui a troca.", true, true,
      "Confirme que este é o novo e-mail da sua conta."),
  TROCA_EMAIL_AVISO("email-troca-aviso", "Troca de e-mail: aviso", "Vai para o endereço antigo quando a troca é pedida e quando é concluída.", true, true,
      "Pediram a troca do e-mail da sua conta."),
  NOVO_ACESSO("novo-acesso", "Novo acesso à conta", "Quando a conta entra por um aparelho ou navegador novo (aviso de segurança).", true, true,
      "Sua conta foi acessada por um aparelho que ainda não tínhamos visto."),
  PEDIDO_RECEBIDO("pedido-recebido", "Pedido recebido", "Pedido criado, aguardando pagamento.", false, true,
      "Recebemos seu pedido. Falta só o pagamento: os itens ficam reservados por 24 horas."),
  PEDIDO_CONFIRMADO("pedido-confirmado", "Pagamento aprovado", "Quando o pagamento é aprovado.", false, true,
      "Pagamento aprovado! Agora vamos separar e conferir seus itens."),
  PEDIDO_ENVIADO("pedido-enviado", "Pedido enviado", "Ao registrar o envio com rastreio.", false, true,
      "Seu pedido saiu para entrega."),
  PEDIDO_ENTREGUE("pedido-entregue", "Pedido entregue", "Na entrega; traz os prazos de devolução e o pedido de avaliação.", false, true,
      "Seu pedido foi entregue. Esperamos que goste!"),
  LEMBRETE_AVALIACAO("avaliacao-lembrete", "Lembrete de avaliação",
      "Alguns dias após a entrega, se o cliente ainda não avaliou (prazo em \"Prazos\").", false, true,
      "Faz alguns dias que seu pedido chegou. Já deu para testar?"),
  AVALIACAO_DIGITAL("avaliacao-digital", "Avaliação de produto digital",
      "Alguns dias após liberar o código de um pedido só digital (prazo em \"Prazos\").", false, true,
      "Seus produtos digitais já estão com você há alguns dias. O que achou?"),
  PEDIDO_CANCELADO("pedido-cancelado", "Pedido cancelado", "Quando o pedido é cancelado.", false, true,
      "O pedido foi cancelado e a reserva dos itens foi liberada."),
  CANCELAMENTO_SOLICITADO("pedido-cancelamento-solicitado", "Cancelamento solicitado",
      "Cliente cancelou uma compra paga antes do envio.", false, true,
      "Recebemos o seu pedido de cancelamento. O pedido não será enviado."),
  RESPOSTA_ATENDIMENTO("atendimento-resposta", "Resposta do atendimento",
      "Quando a loja responde no atendimento do pedido ou resolve uma reclamação.", false, true,
      "Respondemos sua mensagem sobre o pedido."),
  DEVOLUCAO_ATUALIZADA("devolucao-atualizada", "Troca ou devolução",
      "Pedido recebido, aprovado (com o código de postagem), recusado, produto recebido e conclusão.", false, true,
      "Sua troca ou devolução teve uma novidade."),
  REEMBOLSO_ATUALIZADO("reembolso-atualizado", "Reembolso",
      "Reembolso em análise, aprovado, parcial confirmado ou recusado.", false, true,
      "O reembolso do seu pedido teve uma novidade."),
  PERGUNTA_RESPONDIDA("pergunta-respondida", "Pergunta respondida", "Quando a loja responde uma pergunta sobre produto.", false, true,
      "A loja respondeu sua pergunta sobre {produto}."),
  AVISO_ESTOQUE("aviso-estoque", "Voltou ao estoque", "Quando volta um produto que o cliente pediu para ser avisado.", false, true,
      "O produto que você estava esperando voltou ao estoque."),
  FAVORITO_DESCONTO("favorito-desconto", "Favorito com desconto", "Só para quem pediu: um favorito entrou em desconto no Pix.", false, true,
      "Um produto que você guardou nos favoritos está mais barato no Pix."),
  ALERTA_LOJA("alerta-loja", "Alertas para a loja", "Vai para o e-mail de alertas (ex.: códigos digitais acabando).", false, false,
      "Texto gerado pelo alerta.");

  private final String chave;
  private final String nome;
  private final String quando;
  private final boolean obrigatorio;
  private final boolean editavel;
  private final String textoPadrao;

  EmailTipo(String chave, String nome, String quando, boolean obrigatorio, boolean editavel, String textoPadrao) {
    this.chave = chave; this.nome = nome; this.quando = quando;
    this.obrigatorio = obrigatorio; this.editavel = editavel; this.textoPadrao = textoPadrao;
  }

  public String getChave() { return chave; }
  public String getNome() { return nome; }
  public String getQuando() { return quando; }
  /** Segurança da conta: não pode ser desligado. */
  public boolean isObrigatorio() { return obrigatorio; }
  /** Assunto e texto podem ser trocados. */
  public boolean isEditavel() { return editavel; }
  public String getTextoPadrao() { return textoPadrao; }

  public static EmailTipo daChave(String chave) {
    for (var t : values()) if (t.chave.equals(chave)) return t;
    return null;
  }
}
