package com.paulo.ecommerce.service;

import com.paulo.ecommerce.model.GamificacaoAjuste;
import com.paulo.ecommerce.repository.GamificacaoAjusteRepository;
import com.paulo.ecommerce.repository.UsuarioRepository;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Ajuste manual de XP ou pontos VIP pelo dono da loja (etapa 7). Sempre com motivo e autor, com a conta
 * travada (risco 17). XP vale na temporada do mês e pode ser negativo, sem levar o total abaixo de zero;
 * VIP vira um movimento próprio e nunca deixa o saldo negativo.
 */
@Service
public class AjusteGamificacaoService {
  static final int LIMITE = 10_000_000;

  private final GamificacaoAjusteRepository ajustes;
  private final UsuarioRepository usuarios;
  private final PasseService passe;
  private final FidelidadeService fidelidade;

  public AjusteGamificacaoService(GamificacaoAjusteRepository ajustes, UsuarioRepository usuarios,
      PasseService passe, FidelidadeService fidelidade) {
    this.ajustes = ajustes;
    this.usuarios = usuarios;
    this.passe = passe;
    this.fidelidade = fidelidade;
  }

  @Transactional
  public GamificacaoAjuste ajustar(Long usuarioId, GamificacaoAjuste.Tipo tipo, int quantidade, String motivo, String admin) {
    if (tipo == null) throw new IllegalArgumentException("Escolha XP ou pontos VIP.");
    if (quantidade == 0 || Math.abs(quantidade) > LIMITE)
      throw new IllegalArgumentException("Informe uma quantidade diferente de zero, de até " + LIMITE + ".");
    String texto = motivo == null ? "" : motivo.strip();
    if (texto.length() < 5 || texto.length() > 300) throw new IllegalArgumentException("Explique o motivo do ajuste (5 a 300 caracteres).");
    var usuario = usuarios.findLockedById(usuarioId).orElseThrow(() -> new IllegalArgumentException("Cliente não encontrado."));
    if (usuario.getRole() != null && usuario.getRole() != com.paulo.ecommerce.model.Usuario.Role.CLIENTE)
      throw new IllegalArgumentException("Ajustes valem só para contas de cliente.");
    var ajuste = new GamificacaoAjuste();
    ajuste.usuarioId = usuarioId;
    ajuste.tipo = tipo;
    ajuste.motivo = texto;
    ajuste.adminEmail = admin;
    if (tipo == GamificacaoAjuste.Tipo.XP) {
      var temporada = passe.temporadaDisponivel();
      if (temporada == null) throw new IllegalStateException("Não há temporada disponível neste mês para ajustar XP.");
      ajuste.temporadaId = temporada.getId();
      // Só o que cabe entre zero e o teto da temporada, para o ajuste não pesar em ganhos futuros.
      int atual = passe.xpAtual(usuario, temporada);
      int teto = temporada.getTotalNiveis() * temporada.getXpPorNivel();
      int aplicado = Math.max(-atual, Math.min(teto - atual, quantidade));
      if (aplicado == 0) throw new IllegalStateException(quantidade < 0
          ? "O cliente não tem XP nesta temporada para retirar." : "O cliente já está no XP máximo da temporada.");
      ajuste.quantidade = aplicado;
      ajustes.saveAndFlush(ajuste);
      passe.recalcularXp(usuario, temporada);
    } else {
      ajuste.quantidade = quantidade;
      ajustes.saveAndFlush(ajuste);
      long aplicado = fidelidade.ajustar(usuarioId, "AJUSTE-" + ajuste.id, quantidade);
      if (aplicado == 0) throw new IllegalStateException("O cliente não tem pontos VIP para retirar.");
      ajuste.quantidade = (int) aplicado;
    }
    return ajuste;
  }

  public List<GamificacaoAjuste> recentes(Long usuarioId) {
    return ajustes.findTop20ByUsuarioIdOrderByCriadoEmDesc(usuarioId);
  }
}
