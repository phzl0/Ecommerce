package com.paulo.ecommerce.service;

import com.paulo.ecommerce.model.PasseAcaoTipo;

/**
 * Algo que a pessoa fez fora do passe e que pode contar para uma missão. Com {@code acao} nulo, só pede
 * para conferir os ganhos únicos da conta (perfil completo, e-mail confirmado).
 */
public record AcaoPasseEvento(String email, PasseAcaoTipo acao, String referencia) {
  public static AcaoPasseEvento conta(String email) {
    return new AcaoPasseEvento(email, null, null);
  }
}
