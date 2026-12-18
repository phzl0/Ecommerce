package com.paulo.ecommerce.service;

import com.paulo.ecommerce.model.ConfirmacaoEmail;
import com.paulo.ecommerce.model.Usuario;
import com.paulo.ecommerce.repository.ConfirmacaoEmailRepository;
import com.paulo.ecommerce.repository.UsuarioRepository;
import java.time.LocalDateTime;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Confirma que o e-mail do cadastro é do cliente. Não bloqueia a compra: a loja só avisa enquanto
 * falta confirmar. O link vale 48 horas e um novo pedido invalida o anterior.
 */
@Service
public class ConfirmacaoEmailService {
  static final int HORAS = 48;
  private final ConfirmacaoEmailRepository confirmacoes;
  private final UsuarioRepository usuarios;
  private final EmailService email;
  /** Conta a ação nas missões do passe depois de gravada (MissoesContaService). */
  @org.springframework.beans.factory.annotation.Autowired(required = false)
  private org.springframework.context.ApplicationEventPublisher eventosPasse;

  public ConfirmacaoEmailService(ConfirmacaoEmailRepository confirmacoes, UsuarioRepository usuarios, EmailService email) {
    this.confirmacoes = confirmacoes;
    this.usuarios = usuarios;
    this.email = email;
  }

  @Transactional
  public void enviar(Usuario usuario) {
    var agora = LocalDateTime.now();
    var registro = confirmacoes.findById(usuario.getId()).orElseGet(ConfirmacaoEmail::new);
    String token = LinkToken.novo();
    registro.usuarioId = usuario.getId();
    registro.hash = LinkToken.hash(token);
    registro.enviadoEm = agora;
    registro.expiraEm = agora.plusHours(HORAS);
    confirmacoes.save(registro);
    email.enviarConfirmacaoEmail(usuario, token); // enviado após o commit
  }

  /** Novo link pedido pelo cliente: no máximo um por minuto. */
  @Transactional
  public void reenviar(String endereco) {
    var usuario = usuarios.findLockedByEmail(endereco).orElseThrow();
    if (usuario.getEmailConfirmadoEm() != null) throw new IllegalArgumentException("Seu e-mail já está confirmado.");
    var ultimo = confirmacoes.findById(usuario.getId()).orElse(null);
    if (ultimo != null && ultimo.enviadoEm.isAfter(LocalDateTime.now().minusMinutes(1)))
      throw new IllegalArgumentException("Acabamos de enviar um link. Aguarde um minuto para pedir outro.");
    enviar(usuario);
  }

  /** Abrir o mesmo link de novo depois de confirmar não dá erro. */
  @Transactional
  public void confirmar(String token) {
    if (!LinkToken.valido(token)) throw linkInvalido();
    var registro = confirmacoes.findByHash(LinkToken.hash(token)).orElseThrow(ConfirmacaoEmailService::linkInvalido);
    var usuario = usuarios.findLockedById(registro.usuarioId).orElseThrow(ConfirmacaoEmailService::linkInvalido);
    if (usuario.getEmailConfirmadoEm() != null) return;
    if (!registro.expiraEm.isAfter(LocalDateTime.now())) throw linkInvalido();
    usuario.setEmailConfirmadoEm(LocalDateTime.now());
    if (eventosPasse != null) eventosPasse.publishEvent(AcaoPasseEvento.conta(usuario.getEmail()));
  }

  private static IllegalArgumentException linkInvalido() {
    return new IllegalArgumentException("Este link expirou ou não é válido. Peça outro em Minha conta.");
  }
}
