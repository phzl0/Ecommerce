package com.paulo.ecommerce.service;

import com.paulo.ecommerce.repository.EventoSemanalRepository;
import java.time.LocalDateTime;
import org.springframework.stereotype.Service;

/**
 * Evento da faixa do topo da loja: o que está em andamento ou, sem ele, o próximo que começa em até 48 h.
 * Só dados públicos. Fica guardado por um minuto, porque é lido em toda página da vitrine.
 */
@Service
public class EventoFaixaService {
  public record Faixa(Long id, String titulo, String selo, int multiplicador, LocalDateTime inicio, LocalDateTime fim) {}

  private static final long VALIDADE_MS = 60_000;
  private final EventoSemanalRepository eventos;
  private volatile Faixa guardada;
  private volatile long lidaEm = Long.MIN_VALUE;

  public EventoFaixaService(EventoSemanalRepository eventos) {
    this.eventos = eventos;
  }

  public Faixa atual() {
    long agora = System.currentTimeMillis();
    if (lidaEm != Long.MIN_VALUE && agora - lidaEm < VALIDADE_MS) return guardada;
    LocalDateTime hoje = LocalDateTime.now();
    guardada = eventos.findFirstByFimGreaterThanAndInicioLessThanOrderByInicioAsc(hoje, hoje.plusHours(48))
        .map(e -> new Faixa(e.id, e.titulo, e.selo, e.multiplicador, e.inicio, e.fim)).orElse(null);
    lidaEm = agora;
    return guardada;
  }

  /** Esquece o guardado (evento publicado agora aparece já na próxima página). */
  public void limpar() {
    lidaEm = Long.MIN_VALUE;
  }
}
