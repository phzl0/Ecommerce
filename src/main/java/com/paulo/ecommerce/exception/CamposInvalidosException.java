package com.paulo.ecommerce.exception;

import java.util.Map;

/** Erros por campo do formulário: a vitrine mostra cada mensagem ao lado do campo. */
public class CamposInvalidosException extends RuntimeException {
  private final Map<String, String> campos;

  public CamposInvalidosException(Map<String, String> campos) {
    super("Confira os campos destacados.");
    this.campos = campos;
  }

  public Map<String, String> getCampos() {
    return campos;
  }
}
