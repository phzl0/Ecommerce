package com.paulo.ecommerce.service;

import com.paulo.ecommerce.model.PasseAcaoTipo;
import com.paulo.ecommerce.model.PasseEvento;
import com.paulo.ecommerce.repository.EnderecoEntregaRepository;
import com.paulo.ecommerce.repository.PasseEventoRepository;
import com.paulo.ecommerce.repository.UsuarioRepository;
import java.time.LocalDate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Missões ligadas à conta: favoritar, completar o perfil e confirmar o e-mail. Roda depois que a ação
 * original foi gravada e numa transação própria: um problema no passe (temporada fechada, por exemplo)
 * nunca desfaz o favorito, o cadastro ou a confirmação do e-mail.
 */
@Service
public class MissoesContaService {
  private static final Logger log = LoggerFactory.getLogger(MissoesContaService.class);
  static final String REFERENCIA_CONTA = "conta";
  private final PasseService passe;
  private final PasseEventoRepository eventos;
  private final UsuarioRepository usuarios;
  private final EnderecoEntregaRepository enderecos;
  private final CadastroTitular titular;
  private final TransactionTemplate novaTransacao;

  public MissoesContaService(PasseService passe, PasseEventoRepository eventos, UsuarioRepository usuarios,
      EnderecoEntregaRepository enderecos, CadastroTitular titular, PlatformTransactionManager transacoes) {
    this.novaTransacao = new TransactionTemplate(transacoes);
    this.novaTransacao.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    this.passe = passe;
    this.eventos = eventos;
    this.usuarios = usuarios;
    this.enderecos = enderecos;
    this.titular = titular;
  }

  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
  public void aoAgir(AcaoPasseEvento evento) {
    try {
      novaTransacao.executeWithoutResult(status -> {
        if (evento.acao() == null) verificarConta(evento.email());
        else passe.registrarAcao(evento.email(), evento.acao(), 1, evento.referencia());
      });
    } catch (RuntimeException falha) {
      log.debug("Ação do passe não registrada: {}", falha.getMessage());
    }
  }

  /**
   * Credita, uma única vez por conta, as missões de perfil completo e e-mail confirmado. Também roda ao abrir
   * o passe, para quem já tinha feito isso antes de a missão existir.
   */
  public void verificarConta(String email) {
    var usuario = usuarios.findByEmail(email).orElse(null);
    if (usuario == null) return;
    if (usuario.getEmailConfirmadoEm() != null) unicaVez(email, usuario.getId(), PasseAcaoTipo.EMAIL_CONFIRMED);
    if (titular.completo(usuario) && enderecos.countByUsuarioId(usuario.getId()) > 0)
      unicaVez(email, usuario.getId(), PasseAcaoTipo.PROFILE_COMPLETED);
  }

  private void unicaVez(String email, Long usuarioId, PasseAcaoTipo acao) {
    if (eventos.existsByUsuarioIdAndAcao(usuarioId, acao) || !passe.temMissaoAtiva(acao)) return;
    // A conta é travada dentro de registrarAcao; o recibo da missão impede contar duas vezes.
    if (passe.registrarAcao(email, acao, 1, REFERENCIA_CONTA) == 0) return;
    if (eventos.existsByUsuarioIdAndAcao(usuarioId, acao)) return;
    var registro = new PasseEvento();
    registro.usuarioId = usuarioId;
    registro.dia = LocalDate.now();
    registro.acao = acao;
    registro.referencia = REFERENCIA_CONTA;
    eventos.save(registro);
  }
}
