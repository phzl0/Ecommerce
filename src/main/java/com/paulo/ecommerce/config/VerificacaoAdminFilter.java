package com.paulo.ecommerce.config;

import com.paulo.ecommerce.service.VerificacaoAdminService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Depois da segurança: quem é da equipe só abre o admin depois de confirmar o código do e-mail nesta
 * sessão. O resto da loja não muda. A página pedida fica guardada para voltar a ela.
 */
@Component
public class VerificacaoAdminFilter extends OncePerRequestFilter {
  private final VerificacaoAdminService verificacao;

  public VerificacaoAdminFilter(VerificacaoAdminService verificacao) {
    this.verificacao = verificacao;
  }

  @Override
  protected boolean shouldNotFilter(HttpServletRequest request) {
    String caminho = request.getRequestURI().substring(request.getContextPath().length());
    return !verificacao.ativa() || !(caminho.equals("/admin") || caminho.startsWith("/admin/"))
        || caminho.equals("/admin/verificacao") || caminho.startsWith("/admin/verificacao/");
  }

  @Override
  protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    var auth = SecurityContextHolder.getContext().getAuthentication();
    if (AcessoEquipe.funcao(auth) == null || verificacao.verificada(request.getSession(false), auth.getName())) {
      chain.doFilter(request, response);
      return;
    }
    if ("GET".equals(request.getMethod())) {
      String destino = request.getRequestURI().substring(request.getContextPath().length())
          + (request.getQueryString() == null ? "" : "?" + request.getQueryString());
      if (destino.length() <= 500) request.getSession().setAttribute(VerificacaoAdminService.DESTINO, destino);
    }
    response.sendRedirect(request.getContextPath() + "/admin/verificacao");
  }
}
