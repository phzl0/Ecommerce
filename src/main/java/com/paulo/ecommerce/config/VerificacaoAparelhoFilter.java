package com.paulo.ecommerce.config;

import com.paulo.ecommerce.service.VerificacaoAparelhoService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Sessão de cliente pendente do código de aparelho novo: só abre a página do código, sair e arquivos estáticos.
 * Página pedida vai para {@code /verificar-acesso}; API e envios recebem 401. Tudo o mais fica fechado por padrão.
 */
@Component
public class VerificacaoAparelhoFilter extends OncePerRequestFilter {
  @Override
  protected boolean shouldNotFilter(HttpServletRequest request) {
    if (!VerificacaoAparelhoService.pendente(request.getSession(false))) return true;
    String caminho = request.getRequestURI().substring(request.getContextPath().length());
    return caminho.equals("/verificar-acesso") || caminho.startsWith("/verificar-acesso/") || caminho.equals("/auth/logout")
        || caminho.startsWith("/app/") || caminho.startsWith("/css/") || caminho.startsWith("/js/")
        || caminho.startsWith("/img/") || caminho.startsWith("/favicon") || caminho.equals("/error");
  }

  @Override
  protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    String caminho = request.getRequestURI().substring(request.getContextPath().length());
    if ("GET".equals(request.getMethod()) && !caminho.startsWith("/api/")) {
      response.sendRedirect(request.getContextPath() + "/verificar-acesso");
      return;
    }
    response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
    response.setContentType("application/json;charset=UTF-8");
    response.getWriter().write("{\"message\":\"Confirme o código enviado ao seu e-mail para entrar.\"}");
  }
}
