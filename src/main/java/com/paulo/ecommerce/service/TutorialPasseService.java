package com.paulo.ecommerce.service;

import com.paulo.ecommerce.exception.RecursoNaoEncontradoException;
import com.paulo.ecommerce.repository.UsuarioRepository;
import java.time.LocalDateTime;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Encerra o tutorial do passe uma única vez por conta e credita o bônus fixo, tenha a pessoa
 * concluído ou pulado. A conta fica travada durante o crédito (risco 17 do CLAUDE.md), então dois
 * cliques ao mesmo tempo dão o bônus uma vez só.
 */
@Service
public class TutorialPasseService {

  public record Resultado(boolean creditado, int xp, int nivelAnterior, int nivelAtual, boolean recompensaLiberada) {}

  private final UsuarioRepository usuarios;
  private final PasseService passe;
  private final TutorialPasse tutorial;

  public TutorialPasseService(UsuarioRepository usuarios, PasseService passe, TutorialPasse tutorial) {
    this.usuarios = usuarios;
    this.passe = passe;
    this.tutorial = tutorial;
  }

  @Transactional
  public Resultado encerrar(String email, boolean concluido, int passo) {
    var usuario = usuarios.findLockedByEmail(email)
        .orElseThrow(() -> new RecursoNaoEncontradoException("Usuario", 0L));
    if (usuario.getTutorialPasseEm() != null) return new Resultado(false, 0, 0, 0, false);
    int total = tutorial.totalPassos();
    int alcancado = concluido ? total : Math.max(0, Math.min(total, passo));
    usuario.encerrarTutorialPasse(concluido ? "CONCLUIDO" : "PULADO", alcancado, LocalDateTime.now());
    usuarios.save(usuario);
    var ganho = passe.creditarBonus(usuario, tutorial.bonusXp(), "TUTORIAL-PASSE", "Bônus do tutorial do passe");
    return new Resultado(true, ganho.xp(), ganho.nivelAnterior(), ganho.nivelAtual(), ganho.recompensaLiberada());
  }
}
