package com.paulo.ecommerce.service;

import com.paulo.ecommerce.dto.api.PasseNivelResponse;
import com.paulo.ecommerce.model.PasseRecompensaNivel;
import com.paulo.ecommerce.model.RecompensaOpcao;
import com.paulo.ecommerce.repository.RecompensaOpcaoRepository;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * Monta os níveis da trilha do passe (extraído do PasseService, sem mudar o resultado). As opções de
 * produto de todos os níveis vêm numa consulta só, em vez de uma por nível.
 */
@Component
class TrilhaPasse {
  private final RecompensaOpcaoRepository opcoes;

  TrilhaPasse(RecompensaOpcaoRepository opcoes) {
    this.opcoes = opcoes;
  }

  List<PasseNivelResponse> niveis(List<PasseRecompensaNivel> recompensas, int xpPorNivel, int xpTotal,
      boolean premiumAtivo, Set<Long> resgatadas) {
    if (recompensas.isEmpty()) return List.of();
    Map<Long, List<RecompensaOpcao>> porRecompensa = opcoes
        .findByRecompensaIdInOrderByIdAsc(recompensas.stream().map(PasseRecompensaNivel::getId).toList()).stream()
        .collect(Collectors.groupingBy(o -> o.recompensa.getId()));
    return recompensas.stream()
        .map(r -> nivel(r, xpPorNivel, xpTotal, premiumAtivo, resgatadas, porRecompensa.getOrDefault(r.getId(), List.of())))
        .toList();
  }

  private static PasseNivelResponse nivel(PasseRecompensaNivel recompensa, int xpPorNivel, int xpTotal,
      boolean premiumAtivo, Set<Long> resgatadas, List<RecompensaOpcao> escolhas) {
    int xpNecessario = recompensa.getNivel() * xpPorNivel;
    int xpBaseNivel = xpNecessario - xpPorNivel;
    int percentual = Math.max(0, Math.min(100, (int) Math.round((xpTotal - xpBaseNivel) * 100.0 / xpPorNivel)));
    boolean desbloqueado = xpTotal >= xpNecessario;
    boolean resgatado = resgatadas.contains(recompensa.getId());
    boolean premium = recompensa.isPremium();
    return new PasseNivelResponse(recompensa.getId(), premium, recompensa.getNivel(), xpNecessario,
        recompensa.getTitulo(), recompensa.getDescricao(), recompensa.getTipoDigital(),
        resgatado ? recompensa.getCodigo() : null, desbloqueado, resgatado,
        desbloqueado && !resgatado && (!premium || premiumAtivo), percentual,
        escolhas.stream()
            .map(o -> new PasseNivelResponse.Opcao(o.produto.getId(), o.produto.nomeCompra(), o.produto.getEstoque() > 0))
            .toList());
  }
}
