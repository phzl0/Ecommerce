package com.paulo.ecommerce.exception;

import com.paulo.ecommerce.model.Usuario;

/** A conta ainda não tem CPF e declaração de maioridade, exigidos para comprar. */
public class CadastroIncompletoException extends RuntimeException {
  public static final String CODIGO = "CADASTRO_INCOMPLETO";

  public CadastroIncompletoException() {
    super("Complete seu cadastro com CPF e a declaração de maioridade para comprar.");
  }

  public static void verificar(Usuario usuario) {
    if (!usuario.cadastroCompleto()) throw new CadastroIncompletoException();
  }
}
