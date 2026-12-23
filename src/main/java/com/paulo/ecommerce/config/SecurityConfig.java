package com.paulo.ecommerce.config;

import com.paulo.ecommerce.service.UsuarioDetailsService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.SimpleUrlAuthenticationFailureHandler;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;
import org.springframework.security.web.header.writers.StaticHeadersWriter;
import org.springframework.security.web.util.matcher.AntPathRequestMatcher;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

  @org.springframework.beans.factory.annotation.Autowired private RateLimitConfig rateLimit;
  private final UsuarioDetailsService usuarioDetailsService;

  /**
   * Política de conteúdo: scripts, conexões e fontes só da própria loja; nada de plugins, de trocar a
   * base dos links nem de ser aberta dentro de outro site. Imagens externas continuam liberadas (fotos
   * de exemplo); estilos inline também, porque as páginas do admin usam. Formulários só enviam para a
   * loja ou para o Mercado Pago.
   */
  static final String CSP = "default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; "
      + "img-src 'self' data: blob: https:; font-src 'self' data:; connect-src 'self'; media-src 'self'; "
      + "object-src 'none'; base-uri 'self'; frame-ancestors 'self'; "
      + "form-action 'self' https://*.mercadopago.com.br https://*.mercadopago.com";

  /** Todas as contas que compram na loja: clientes e equipe. */
  private static final String[] CONTAS = {"CLIENTE", "ADMIN", "OPERACAO", "ATENDIMENTO", "CATALOGO"};

  public SecurityConfig(UsuarioDetailsService usuarioDetailsService) {
    this.usuarioDetailsService = usuarioDetailsService;
  }

  @Bean
  public SecurityFilterChain filterChain(HttpSecurity http,
      org.springframework.security.core.session.SessionRegistry sessions, AcessoEquipe acesso,
      org.springframework.beans.factory.ObjectProvider<com.paulo.ecommerce.service.AcessoContaService> acessosConta) throws Exception {

    CsrfTokenRequestAttributeHandler requestHandler = new CsrfTokenRequestAttributeHandler();
    requestHandler.setCsrfRequestAttributeName(null);

    http.addFilterBefore(
        new org.springframework.web.filter.OncePerRequestFilter() {
          @Override
          protected void doFilterInternal(
              jakarta.servlet.http.HttpServletRequest request,
              jakarta.servlet.http.HttpServletResponse response,
              jakarta.servlet.FilterChain chain)
              throws java.io.IOException, jakarta.servlet.ServletException {
            if ("POST".equals(request.getMethod())
                && (request.getContextPath() + "/auth/login").equals(request.getRequestURI())
                && (rateLimit.isBlockeado(request.getRemoteAddr())
                    || rateLimit.contaBloqueada(request.getParameter("email")))) {
              // Volta para o login com aviso, sem dizer se o bloqueio é do IP ou da conta.
              response.setStatus(303);
              response.setHeader("Location", "/login?tentativas=true");
              return;
            }
            chain.doFilter(request, response);
          }
        },
        org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter.class);
    http
        // ── CSRF ──────────────────────────────────────
        .csrf(
            csrf ->
                csrf.ignoringRequestMatchers("/pagamento/webhook")
                    .csrfTokenRepository(csrfCookie())
                    .csrfTokenRequestHandler(requestHandler))
        // ── Headers de segurança ──────────────────────
        .headers(
            headers ->
                headers
                    .contentTypeOptions(ct -> {})
                    .frameOptions(fo -> fo.sameOrigin())
                    .referrerPolicy(
                        rp ->
                            rp.policy(
                                ReferrerPolicyHeaderWriter.ReferrerPolicy
                                    .STRICT_ORIGIN_WHEN_CROSS_ORIGIN))
                    .contentSecurityPolicy(csp -> csp.policyDirectives(CSP))
                    // Recursos do navegador que a loja não usa ficam desligados para qualquer script.
                    .addHeaderWriter(new StaticHeadersWriter("Permissions-Policy",
                        "camera=(), microphone=(), geolocation=(), payment=(), usb=(), serial=(), bluetooth=(), browsing-topics=()"))
                    // Outra aba aberta a partir da loja não ganha acesso a esta janela (e vice-versa).
                    .addHeaderWriter(new StaticHeadersWriter("Cross-Origin-Opener-Policy", "same-origin"))
                    .addHeaderWriter(new StaticHeadersWriter("Cross-Origin-Resource-Policy", "same-site")))
        // ── Autorização de rotas ──────────────────────
        .authorizeHttpRequests(
            auth ->
                auth.requestMatchers(
                        "/",
                        "/produtos",
                        "/produtos/**",
                        "/categorias/**",
                        "/catalogo", "/ofertas", "/comparar",
                        "/produto/**",
                        "/sacola",
                        "/conta",
                        "/conta/beneficios", "/conta/vip", "/conta/digitais", "/conta/bau/{id}/entrega",
                        "/conta/endereco", "/conta/favoritos", "/conta/correio", "/conta/privacidade", "/conta/opinioes", "/conta/perguntas", "/conta/comunicacoes", "/conta/cupons", "/conta/historico", "/conta/reclamacoes", "/conta/vender", "/ajuda", "/confirmar-email", "/confirmar-troca-email",
                        "/checkout",
                        "/login",
                        "/cadastro",
                        "/recuperar-senha",
                        "/redefinir-senha",
                        "/eventos",
                        "/pagamento/retorno",
                        "/passe",
                        "/passe/missoes",
                        "/passe/historico",
                        "/passe/premium",
                        "/jogador/*",
                        "/loja/*",
                        "/termos",
                        "/privacidade",
                        "/regulamento",
                        "/robots.txt",
                        "/sitemap.xml")
                    .permitAll()
                    .requestMatchers(
                        "/auth/**",
                        "/css/**",
                        "/js/**",
                        "/images/**",
                        "/media/products/**",
                        "/app/**",
                        "/index.html")
                    .permitAll()
                    .requestMatchers(HttpMethod.POST, "/api/store/products/*/reviews", "/api/store/products/*/questions")
                    .hasAnyRole(CONTAS)
                    .requestMatchers("/api/cep/**", "/api/store/**", "/api/auth/me", "/api/auth/register",
                        "/api/auth/password/forgot", "/api/auth/password/reset", "/api/auth/email/confirm", "/api/auth/email/change/confirm", "/api/events")
                    .permitAll()
                    .requestMatchers(HttpMethod.GET, "/api/events/opinions", "/api/events/products", "/api/events/*/comments")
                    .permitAll()
                    .requestMatchers(HttpMethod.GET, "/api/events/*/community")
                    .permitAll()
                    .requestMatchers(HttpMethod.POST, "/api/checkout/quote").permitAll()
                    .requestMatchers("/api/checkout/**")
                    .hasAnyRole(CONTAS)
                    .requestMatchers("/api/account/**")
                    .hasAnyRole(CONTAS)
                    .requestMatchers(HttpMethod.GET, "/api/pass/preview", "/api/pass/missions/preview").permitAll()
                    .requestMatchers("/api/pass/**")
                    .hasAnyRole(CONTAS)
                    .requestMatchers("/pagamento/webhook")
                    .permitAll()
                    .requestMatchers(
                        "/pagamento/sucesso", "/pagamento/falha", "/pagamento/pendente")
                    .permitAll()
                    .requestMatchers("/pagamento/**")
                    .hasAnyRole(CONTAS)
                    .requestMatchers("/avaliacoes/**")
                    .hasAnyRole(CONTAS)
                    .requestMatchers("/admin/**")
                    .access((quem, ctx) -> new org.springframework.security.authorization.AuthorizationDecision(
                        acesso.pode(quem.get(), ctx.getRequest().getMethod(),
                            ctx.getRequest().getRequestURI().substring(ctx.getRequest().getContextPath().length()))))
                    .requestMatchers("/carrinho/**", "/pedidos/**", "/perfil/**")
                    .hasAnyRole(CONTAS)
                    // Painel do vendedor do marketplace: conta de cliente; o controlador confere a loja aprovada.
                    .requestMatchers("/vendedor", "/vendedor/**")
                    .hasRole("CLIENTE")
                    .anyRequest()
                    .authenticated())
        // ── Login ─────────────────────────────────────
        .formLogin(
            form ->
                form.loginPage("/login")
                    .loginProcessingUrl("/auth/login")
                    .usernameParameter("email")
                    .passwordParameter("senha")
                    .successHandler(
                        (request, response, authentication) -> {
                          // Atividade da conta (D1) e código por e-mail em aparelho novo de cliente (D2).
                          boolean cliente = authentication.getAuthorities().stream()
                              .anyMatch(a -> "ROLE_CLIENTE".equals(a.getAuthority()));
                          boolean pedirCodigo;
                          try {
                            pedirCodigo = acessosConta.getObject().registrarLogin(authentication.getName(), request, response);
                          } catch (RuntimeException falha) {
                            pedirCodigo = cliente; // na dúvida, o cliente confirma pelo e-mail
                          }
                          String returnUrl = request.getParameter("returnUrl");
                          if (pedirCodigo) {
                            com.paulo.ecommerce.service.VerificacaoAparelhoService.marcar(request.getSession(),
                                authentication.getName(), safeReturn(returnUrl) ? returnUrl : null);
                            response.sendRedirect("/verificar-acesso");
                            return;
                          }
                          if (safeReturn(returnUrl)) {
                            response.sendRedirect(returnUrl);
                            return;
                          }
                          response.sendRedirect("/");
                        })
                    .failureHandler(
                        (request, response, exception) -> {
                          String returnUrl = request.getParameter("returnUrl");
                          String redirect =
                              exception instanceof org.springframework.security.authentication.LockedException
                                  ? "/login?bloqueada=true"
                                  : "/login?erro=true";
                          if (safeReturn(returnUrl)) {
                            redirect +=
                                "&returnUrl="
                                    + java.net.URLEncoder.encode(
                                        returnUrl, java.nio.charset.StandardCharsets.UTF_8);
                          }
                          new SimpleUrlAuthenticationFailureHandler(redirect)
                              .onAuthenticationFailure(request, response, exception);
                        })
                    .permitAll())
        // ── Logout ────────────────────────────────────
        .logout(
            logout ->
                logout
                    .logoutRequestMatcher(
                        new org.springframework.security.web.util.matcher.AntPathRequestMatcher(
                            "/auth/logout", "POST"))
                    .logoutSuccessUrl("/login?logout=true")
                    .invalidateHttpSession(true)
                    .deleteCookies("JSESSIONID", "XSRF-TOKEN")
                    .permitAll())
        // ── Sessão ────────────────────────────────────
        .sessionManagement(session -> session.maximumSessions(2).maxSessionsPreventsLogin(false)
            .sessionRegistry(sessions)
            // Sessão encerrada em outro aparelho (ou pela troca de senha): o Spring já saiu da conta. Leitura (GET)
            // repete o mesmo endereço sem a conta; ação responde 401 para a loja pedir login (nada de texto em inglês).
            .expiredSessionStrategy(evento -> {
              var req = evento.getRequest();
              var resp = evento.getResponse();
              if ("GET".equals(req.getMethod())) {
                String destino = req.getRequestURI() + (req.getQueryString() == null ? "" : "?" + req.getQueryString());
                resp.sendRedirect(destino);
                return;
              }
              resp.setStatus(HttpStatus.UNAUTHORIZED.value());
              resp.setContentType("application/json;charset=UTF-8");
              resp.getWriter().write("{\"message\":\"Sua sessão foi encerrada. Entre de novo.\"}");
            }))
        .exceptionHandling(
            ex ->
                ex.defaultAuthenticationEntryPointFor(
                    new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED),
                    new AntPathRequestMatcher("/api/**"))
                    .defaultAuthenticationEntryPointFor(
                        new org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint(
                            "/login?returnUrl=%2Fadmin"),
                        new AntPathRequestMatcher("/admin/**"))
                    // Páginas da conta abertas sem login (ex.: link do e-mail): entrar e voltar ao mesmo endereço.
                    .defaultAuthenticationEntryPointFor(
                        (request, response, erro) -> response.sendRedirect("/login?returnUrl="
                            + java.net.URLEncoder.encode(request.getRequestURI(), java.nio.charset.StandardCharsets.UTF_8)),
                        new org.springframework.security.web.util.matcher.OrRequestMatcher(
                            new AntPathRequestMatcher("/pedidos/**"), new AntPathRequestMatcher("/perfil/**"))))
        .userDetailsService(usuarioDetailsService);

    return http.build();
  }

  /** Token CSRF em cookie legível pelo JavaScript da loja, mas só para o próprio site. */
  private static CookieCsrfTokenRepository csrfCookie() {
    var repositorio = CookieCsrfTokenRepository.withHttpOnlyFalse();
    repositorio.setCookieCustomizer(cookie -> cookie.sameSite("Lax"));
    return repositorio;
  }

  private static boolean safeReturn(String path) {
    return path != null
        && path.startsWith("/")
        && !path.startsWith("//")
        && !path.contains("\\")
        && path.chars().noneMatch(c -> Character.isISOControl(c) || Character.isWhitespace(c));
  }

  @Bean
  public org.springframework.security.core.session.SessionRegistry sessionRegistry() {
    return new org.springframework.security.core.session.SessionRegistryImpl();
  }

  @Bean
  public org.springframework.security.web.session.HttpSessionEventPublisher httpSessionEventPublisher() {
    return new org.springframework.security.web.session.HttpSessionEventPublisher();
  }

  @Bean
  public PasswordEncoder passwordEncoder() {
    return new BCryptPasswordEncoder(12);
  }

  @Bean
  public AuthenticationManager authenticationManager(AuthenticationConfiguration config)
      throws Exception {
    return config.getAuthenticationManager();
  }
}
