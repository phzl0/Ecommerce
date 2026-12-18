package com.paulo.ecommerce.service;

import com.paulo.ecommerce.model.PasseAcaoTipo;
import com.paulo.ecommerce.repository.PasseEventoRepository;
import java.time.LocalDate;
import org.springframework.stereotype.Component;

/**
 * Dias seguidos de check-in. Conta a partir de hoje; se a pessoa ainda não entrou hoje, conta a partir de
 * ontem (a sequência só quebra quando um dia inteiro passa sem check-in).
 */
@Component
public class SequenciaDias {
  static final int LIMITE = 60;
  private final PasseEventoRepository eventos;

  public SequenciaDias(PasseEventoRepository eventos) {
    this.eventos = eventos;
  }

  public int dias(Long usuarioId) {
    LocalDate hoje = LocalDate.now();
    var dias = eventos.dias(usuarioId, PasseAcaoTipo.CHECKIN, hoje.minusDays(LIMITE));
    if (dias.isEmpty()) return 0;
    LocalDate esperado = dias.get(0).equals(hoje) ? hoje : hoje.minusDays(1);
    int total = 0;
    for (LocalDate dia : dias) {
      if (!dia.equals(esperado)) break;
      total++;
      esperado = esperado.minusDays(1);
    }
    return total;
  }
}
