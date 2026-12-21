package com.paulo.ecommerce.service;

import com.paulo.ecommerce.config.RateLimitConfig;
import com.paulo.ecommerce.model.EmailTroca;
import com.paulo.ecommerce.model.Usuario;
import com.paulo.ecommerce.repository.EmailTrocaRepository;
import com.paulo.ecommerce.repository.UsuarioRepository;
import jakarta.servlet.http.HttpServletRequest;
import java.time.LocalDateTime;
import org.springframework.security.core.session.SessionInformation;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Troca de e-mail da conta (etapa D2). Pede a senha atual; o e-mail só muda quando o cliente abre o link enviado ao
 * endereço novo (30 minutos, uso único; o token fica como SHA-256). O endereço antigo é avisado no pedido e na troca.
 * Trocado: o novo já conta como confirmado, as sessões abertas são encerradas e a autoria nos registros acompanha.
 */
@Service
public class EmailTrocaService {
  static final int MINUTOS = 30, PEDIDOS_POR_DIA = 3;

  private final EmailTrocaRepository trocas;
  private final UsuarioRepository usuarios;
  private final PasswordEncoder senhas;
  private final RateLimitConfig limite;
  private final EmailService email;
  private final SessionRegistry registro;
  private final PrivacidadeService privacidade;
  private final AcessoContaService acessos;

  public EmailTrocaService(EmailTrocaRepository trocas, UsuarioRepository usuarios, PasswordEncoder senhas, RateLimitConfig limite,
      EmailService email, SessionRegistry registro, PrivacidadeService privacidade, AcessoContaService acessos) {
    this.trocas = trocas;
    this.usuarios = usuarios;
    this.senhas = senhas;
    this.limite = limite;
    this.email = email;
    this.registro = registro;
    this.privacidade = privacidade;
    this.acessos = acessos;
  }

  @Transactional
  public void pedir(String emailAtual, String novoEmail, String senhaAtual) {
    var usuario = usuarios.findByEmail(emailAtual).orElseThrow(() -> new IllegalArgumentException("Conta não encontrada."));
    if (usuario.getRole() != Usuario.Role.CLIENTE)
      throw new IllegalArgumentException("O e-mail da equipe é trocado pelo dono da loja em Equipe.");
    String chave = "troca-email:" + usuario.getId();
    if (limite.isBlockeado(chave)) throw new IllegalArgumentException("Muitas tentativas com a senha incorreta. Aguarde 15 minutos.");
    if (senhaAtual == null || !senhas.matches(senhaAtual, usuario.getSenha())) {
      limite.registrarTentativaFalha(chave);
      throw new IllegalArgumentException("Senha atual incorreta.");
    }
    limite.resetar(chave);
    String novo = novoEmail == null ? "" : novoEmail.trim().toLowerCase();
    if (!EmailService.emailValido(novo) || novo.length() > 160) throw new IllegalArgumentException("Informe um e-mail válido.");
    if (novo.equalsIgnoreCase(usuario.getEmail())) throw new IllegalArgumentException("Este já é o e-mail da sua conta.");
    if (!usuarios.findByEmailIgnoreCase(novo).isEmpty()) throw new IllegalArgumentException("Este e-mail já está em uso em outra conta.");
    if (trocas.countByUsuarioIdAndCriadoEmAfter(usuario.getId(), LocalDateTime.now().minusDays(1)) >= PEDIDOS_POR_DIA)
      throw new IllegalArgumentException("Você já pediu a troca muitas vezes hoje. Tente de novo amanhã.");
    // Só o último pedido vale.
    trocas.findByUsuarioIdAndUsadoEmIsNull(usuario.getId()).forEach(t -> t.usadoEm = LocalDateTime.now());
    String token = LinkToken.novo();
    var troca = new EmailTroca();
    troca.usuarioId = usuario.getId();
    troca.novoEmail = novo;
    troca.tokenHash = LinkToken.hash(token);
    troca.expiraEm = LocalDateTime.now().plusMinutes(MINUTOS);
    trocas.save(troca);
    email.enviarConfirmacaoTrocaEmail(usuario, novo, token, MINUTOS);
    email.enviarAvisoTrocaEmail(usuario, usuario.getEmail(), novo, false);
  }

  /** Abre o link: troca o e-mail. Devolve o e-mail novo (para a tela dizer com qual entrar). */
  @Transactional
  public String confirmar(String token, HttpServletRequest request) {
    if (!LinkToken.valido(token)) throw invalido();
    var troca = trocas.findByTokenHash(LinkToken.hash(token)).orElseThrow(EmailTrocaService::invalido);
    if (troca.usadoEm != null || LocalDateTime.now().isAfter(troca.expiraEm)) throw invalido();
    var usuario = usuarios.findById(troca.usuarioId).orElseThrow(EmailTrocaService::invalido);
    if (!usuarios.findByEmailIgnoreCase(troca.novoEmail).isEmpty())
      throw new IllegalArgumentException("Este e-mail passou a ser usado em outra conta. Peça a troca para outro endereço.");
    String antigo = usuario.getEmail();
    troca.usadoEm = LocalDateTime.now();
    usuario.setEmail(troca.novoEmail);
    usuario.setEmailConfirmadoEm(LocalDateTime.now());
    usuarios.saveAndFlush(usuario);
    privacidade.autoriaParaNovoEmail(antigo, troca.novoEmail);
    acessos.emailAlterado(usuario, request);
    encerrarSessoes(antigo);
    email.enviarAvisoTrocaEmail(usuario, antigo, troca.novoEmail, true);
    return troca.novoEmail;
  }

  private void encerrarSessoes(String email) {
    registro.getAllPrincipals().stream()
        .filter(p -> p instanceof UserDetails d && d.getUsername().equalsIgnoreCase(email))
        .flatMap(p -> registro.getAllSessions(p, false).stream())
        .forEach(SessionInformation::expireNow);
  }

  private static IllegalArgumentException invalido() {
    return new IllegalArgumentException("Este link de troca de e-mail é inválido ou expirou. Peça a troca de novo em Meu perfil.");
  }
}
