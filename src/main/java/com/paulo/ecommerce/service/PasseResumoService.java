package com.paulo.ecommerce.service;

import com.paulo.ecommerce.model.PasseProgressoUsuario;
import com.paulo.ecommerce.repository.PasseProgressoUsuarioRepository;
import com.paulo.ecommerce.repository.PasseRecompensaNivelRepository;
import com.paulo.ecommerce.repository.PasseRecompensaResgateRepository;
import com.paulo.ecommerce.repository.PasseTemporadaRepository;
import com.paulo.ecommerce.repository.UsuarioRepository;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Resumo do passe para a barra de nível do cabeçalho: só leitura, sem travar a conta e sem registrar
 * check-in (diferente de {@code /api/pass/current}). Aparece em todas as páginas, então precisa ser leve.
 */
@Service
public class PasseResumoService {
  public record Resumo(boolean ativo, int nivel, int totalNiveis, int xpNoNivel, int xpPorNivel, int xpTotal,
      int recompensasDisponiveis, LocalDate fimTemporada) {
    static Resumo inativo() { return new Resumo(false, 0, 0, 0, 0, 0, 0, null); }
  }

  private final UsuarioRepository usuarios;
  private final PasseTemporadaRepository temporadas;
  private final PasseProgressoUsuarioRepository progressos;
  private final PasseRecompensaNivelRepository recompensas;
  private final PasseRecompensaResgateRepository resgates;
  private final PasseService passe;

  public PasseResumoService(UsuarioRepository usuarios, PasseTemporadaRepository temporadas,
      PasseProgressoUsuarioRepository progressos, PasseRecompensaNivelRepository recompensas,
      PasseRecompensaResgateRepository resgates, PasseService passe) {
    this.usuarios = usuarios;
    this.temporadas = temporadas;
    this.progressos = progressos;
    this.recompensas = recompensas;
    this.resgates = resgates;
    this.passe = passe;
  }

  @Transactional(readOnly = true)
  public Resumo resumo(String email) {
    var usuario = usuarios.findByEmail(email).orElse(null);
    var mes = YearMonth.now();
    var temporada = temporadas.findByAnoAndMes(mes.getYear(), mes.getMonthValue()).orElse(null);
    if (usuario == null || temporada == null || !temporada.disponivel()) return Resumo.inativo();
    var curva = temporada.curva();
    int total = temporada.getTotalNiveis();
    int xp = progressos.findByUsuarioIdAndTemporadaId(usuario.getId(), temporada.getId())
        .map(PasseProgressoUsuario::getXpTotal).orElse(0);
    // Curva de XP (V58): xpPorNivel = XP do nível em andamento.
    int nivel = curva.nivelAtual(xp);
    int noNivel = curva.noPasso(xp);
    int xpPorNivel = curva.passoAtual(xp);
    var resgatadas = resgates.findByUsuarioIdAndTemporadaId(usuario.getId(), temporada.getId()).stream()
        .map(r -> r.getRecompensa().getId()).collect(Collectors.toSet());
    var lista = recompensas.findByTemporadaIdOrderByNivelAsc(temporada.getId());
    boolean premium = lista.stream().anyMatch(r -> r.isPremium()) && passe.premiumAtivo(usuario, temporada);
    int disponiveis = (int) lista.stream()
        .filter(r -> xp >= curva.necessario(r.getNivel()) && !resgatadas.contains(r.getId()) && (!r.isPremium() || premium))
        .count();
    return new Resumo(true, nivel, total, noNivel, xpPorNivel, xp, disponiveis, temporada.getFimEm());
  }
}
