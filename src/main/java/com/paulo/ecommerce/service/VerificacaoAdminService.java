package com.paulo.ecommerce.service;

import com.paulo.ecommerce.model.Usuario;
import com.paulo.ecommerce.service.email.EmailEnvio;
import jakarta.servlet.http.HttpSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Verificação em duas etapas do admin: depois da senha, um código de 6 dígitos vai para o e-mail da
 * pessoa. O código fica só na sessão de quem entrou ({@link CodigoSessao}: hash com sal, 10 minutos, 5
 * tentativas, um novo depois de 1 minuto, até 5 por sessão). Sair da conta apaga tudo.
 */
@Service
public class VerificacaoAdminService {
  private static final Logger log = LoggerFactory.getLogger(VerificacaoAdminService.class);
  static final int MINUTOS = CodigoSessao.MINUTOS;
  private static final String OK = "admin2fa.ok";
  public static final String DESTINO = "admin2fa.destino";
  private static final CodigoSessao CODIGO = new CodigoSessao("admin2fa");

  /** Resultado de um pedido de código; {@code codigoLocal} só aparece na demonstração local sem e-mail. */
  public record Envio(boolean enviado, String aviso, String codigoLocal) {}

  private final EmailEquipe emails;
  private final EmailEnvio envio;
  private final RecuperacaoSenhaService recuperacao;
  private final boolean ativa;

  public VerificacaoAdminService(EmailEquipe emails, EmailEnvio envio, RecuperacaoSenhaService recuperacao,
      @Value("${app.admin.verificacao-duas-etapas:true}") boolean ativa) {
    this.emails = emails;
    this.envio = envio;
    this.recuperacao = recuperacao;
    this.ativa = ativa;
  }

  public boolean ativa() {
    return ativa;
  }

  public boolean verificada(HttpSession sessao, String usuario) {
    return !ativa || (sessao != null && usuario != null && usuario.equalsIgnoreCase((String) sessao.getAttribute(OK)));
  }

  /** Manda um código se não houver um valendo; com {@code outro}, manda um novo (respeitando o intervalo). */
  public Envio enviar(HttpSession sessao, Usuario usuario, boolean outro) {
    // Demonstração local sem servidor de e-mail: o código aparece na tela enquanto valer.
    boolean semEmail = !envio.habilitado() && recuperacao.demonstracaoLocal();
    var r = CODIGO.enviar(sessao, outro, semEmail, codigo -> {
      emails.enviarCodigo(usuario, codigo, MINUTOS);
      log.info("Código de acesso ao painel enviado para o usuário {}", usuario.getId());
    });
    return new Envio(r.enviado(), r.aviso(), r.codigoLocal());
  }

  /** Confere o código; certo, a sessão fica verificada para esta pessoa. Errado, explica o que fazer. */
  public void conferir(HttpSession sessao, String usuario, String codigo) {
    try {
      CODIGO.conferir(sessao, codigo);
    } catch (IllegalArgumentException erro) {
      log.warn("Código de acesso ao painel incorreto ou vencido");
      throw erro;
    }
    sessao.setAttribute(OK, usuario);
  }
}
