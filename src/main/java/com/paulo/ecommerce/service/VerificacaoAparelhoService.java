package com.paulo.ecommerce.service;

import com.paulo.ecommerce.model.Usuario;
import com.paulo.ecommerce.repository.UsuarioRepository;
import com.paulo.ecommerce.service.email.EmailEnvio;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.stereotype.Service;

/**
 * Código por e-mail quando o cliente entra por um aparelho novo (etapa D2, sempre ligado; decidido em 21/12/2026).
 * Até o código certo, a sessão fica pendente ({@link #PENDENTE}) e só abre a página {@code /verificar-acesso}
 * ({@code VerificacaoAparelhoFilter}). O código fica só na sessão ({@link CodigoSessao}).
 */
@Service
public class VerificacaoAparelhoService {
  public static final String PENDENTE = "conta2fa.pendente", DESTINO = "conta2fa.destino";
  private static final CodigoSessao CODIGO = new CodigoSessao("conta2fa");

  private final UsuarioRepository usuarios;
  private final EmailService email;
  private final EmailEnvio envio;
  private final RecuperacaoSenhaService recuperacao;
  private final AcessoContaService acessos;
  private final SessionRegistry registro;

  public VerificacaoAparelhoService(UsuarioRepository usuarios, EmailService email, EmailEnvio envio,
      RecuperacaoSenhaService recuperacao, AcessoContaService acessos, SessionRegistry registro) {
    this.registro = registro;
    this.usuarios = usuarios;
    this.email = email;
    this.envio = envio;
    this.recuperacao = recuperacao;
    this.acessos = acessos;
  }

  public static boolean pendente(HttpSession sessao) {
    return sessao != null && sessao.getAttribute(PENDENTE) != null;
  }

  /** Marca a sessão como pendente logo depois da senha certa, guardando para onde voltar. */
  public static void marcar(HttpSession sessao, String emailConta, String destino) {
    sessao.setAttribute(PENDENTE, emailConta);
    if (destino != null) sessao.setAttribute(DESTINO, destino);
  }

  public Usuario quem(HttpSession sessao) {
    return usuarios.findByEmail((String) sessao.getAttribute(PENDENTE))
        .orElseThrow(() -> new IllegalArgumentException("Entre de novo na conta."));
  }

  public CodigoSessao.Envio enviar(HttpSession sessao, boolean outro, String userAgent) {
    var usuario = quem(sessao);
    // Demonstração local sem servidor de e-mail: o código aparece na tela enquanto valer.
    boolean semEmail = !envio.habilitado() && recuperacao.demonstracaoLocal();
    return CODIGO.enviar(sessao, outro, semEmail,
        codigo -> email.enviarCodigoAcesso(usuario, codigo, Dispositivo.rotulo(userAgent), CodigoSessao.MINUTOS));
  }

  /** Confere o código: certo, libera a conta, troca o identificador da sessão e guarda o aparelho. Devolve o destino. */
  public String conferir(HttpServletRequest request, HttpServletResponse response, String codigo) {
    var sessao = request.getSession(false);
    if (!pendente(sessao)) return "/";
    var usuario = quem(sessao);
    try {
      CODIGO.conferir(sessao, codigo);
    } catch (IllegalArgumentException erro) {
      acessos.codigoErrado(usuario, request);
      throw erro;
    }
    Object destino = sessao.getAttribute(DESTINO);
    sessao.removeAttribute(PENDENTE);
    sessao.removeAttribute(DESTINO);
    String antigo = sessao.getId();
    request.changeSessionId();
    // O Tomcat avisa a troca ao SessionRegistry (HttpSessionEventPublisher); sem esse aviso, atualiza aqui.
    var info = registro.getSessionInformation(antigo);
    if (info != null) {
      registro.removeSessionInformation(antigo);
      registro.registerNewSession(request.getSession().getId(), info.getPrincipal());
    }
    acessos.aparelhoConfirmado(usuario, request, response);
    return destino instanceof String d && destinoSeguro(d) ? d : "/";
  }

  public static boolean destinoSeguro(String d) {
    return d != null && d.startsWith("/") && !d.startsWith("//") && !d.contains("\\") && d.length() <= 500
        && !d.startsWith("/verificar-acesso");
  }
}
