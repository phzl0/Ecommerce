package com.paulo.ecommerce.exception;

/** A conta ainda não tem CPF e declaração de maioridade, exigidos para comprar. */
public class CadastroIncompletoException extends RuntimeException {
  public static final String CODIGO = "CADASTRO_INCOMPLETO";

  public CadastroIncompletoException() {
    super("Complete seu cadastro (CPF, maioridade e aceite dos termos) para comprar.");
  }
}
