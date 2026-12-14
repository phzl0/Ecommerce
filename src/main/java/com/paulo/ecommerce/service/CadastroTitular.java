package com.paulo.ecommerce.service;

import com.paulo.ecommerce.exception.CadastroIncompletoException;
import com.paulo.ecommerce.model.Usuario;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Requisitos para comprar: CPF, declaração de maioridade e aceite da versão vigente dos termos
 * de uso e da política de privacidade ({@code app.legal.versao}).
 */
@Component
public class CadastroTitular {
  private final String versaoTermos;

  public CadastroTitular(@Value("${app.legal.versao}") String versaoTermos) {
    if (versaoTermos == null || versaoTermos.isBlank() || versaoTermos.length() > 40)
      throw new IllegalStateException("Configure app.legal.versao (até 40 caracteres).");
    this.versaoTermos = versaoTermos;
  }

  public String versaoTermos() {
    return versaoTermos;
  }

  public boolean termosEmDia(Usuario usuario) {
    return versaoTermos.equals(usuario.getTermosVersao());
  }

  public boolean completo(Usuario usuario) {
    return usuario.cadastroCompleto() && termosEmDia(usuario);
  }

  public void verificar(Usuario usuario) {
    if (!completo(usuario)) throw new CadastroIncompletoException();
  }
}
