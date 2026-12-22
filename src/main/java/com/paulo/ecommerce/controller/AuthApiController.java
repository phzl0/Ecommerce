package com.paulo.ecommerce.controller;

import com.paulo.ecommerce.dto.api.AuthStatusResponse;
import com.paulo.ecommerce.exception.EmailJaCadastradoException;
import com.paulo.ecommerce.model.Usuario;
import com.paulo.ecommerce.service.RecuperacaoSenhaService;
import com.paulo.ecommerce.service.UsuarioService;
import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.Duration;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthApiController {
  private final UsuarioService usuarios;
  @org.springframework.beans.factory.annotation.Autowired private com.paulo.ecommerce.service.CadastroTitular titular;
  private final RecuperacaoSenhaService recuperacao;
  private final Cache<String, Integer> tentativas = CacheBuilder.newBuilder()
      .maximumSize(10_000).expireAfterWrite(Duration.ofMinutes(15)).build();

  /** Contas novas por IP em 1 hora: barra criação em massa e a consulta de CPFs cadastrados. */
  static final int CADASTROS_POR_HORA = 30;
  private final Cache<String, Integer> cadastros = CacheBuilder.newBuilder()
      .maximumSize(10_000).expireAfterWrite(Duration.ofHours(1)).build();

  public AuthApiController(UsuarioService usuarios, RecuperacaoSenhaService recuperacao) {
    this.usuarios = usuarios;
    this.recuperacao = recuperacao;
  }

  @GetMapping("/me")
  public AuthStatusResponse me(@AuthenticationPrincipal UserDetails userDetails) {
    if (userDetails == null) {
      return new AuthStatusResponse(false, null, null, null, null, null, null, null, recuperacao.demonstracaoLocal(), false, false, false,
          emailAtendimento(), false, recuperacao.habilitada(), null, vendaPremium.aberta());
    }

    var usuario = usuarios.buscarPorEmail(userDetails.getUsername());
    return new AuthStatusResponse(true, usuario.getId(), usuario.getNome(), usuario.getEmail(), usuario.getTemaPasse(),
        usuario.getAvatarPasse(), usuario.getBadgePasse(), usuario.getRole().name(), recuperacao.demonstracaoLocal(),
        titular.completo(usuario), usuario.getCpf() == null, !titular.termosEmDia(usuario), emailAtendimento(),
        usuario.getEmailConfirmadoEm() != null, recuperacao.habilitada(),
        com.paulo.ecommerce.service.FotoPerfilService.versao(usuario), vendaPremium.aberta());
  }

  @org.springframework.beans.factory.annotation.Autowired private com.paulo.ecommerce.service.VendaPremium vendaPremium;

  @org.springframework.beans.factory.annotation.Value("${app.empresa.email:}")
  private String emailEmpresa;

  /** E-mail de atendimento configurado, ou null enquanto ainda for o marcador "[A PREENCHER...]". */
  private String emailAtendimento() {
    return emailEmpresa != null && emailEmpresa.matches("[^\\s@\\[]+@[^\\s@]+\\.[^\\s@]+") ? emailEmpresa : null;
  }

  public record Cadastro(@NotBlank @Size(max = 100) String nome,
      @NotBlank @Email @Size(max = 254) String email,
      @NotBlank @Size(min = 8, max = 72) String senha,
      @NotBlank @Size(max = 14) String cpf,
      boolean maioridade,
      boolean aceiteTermos) {}

  @PostMapping("/register")
  @ResponseStatus(HttpStatus.CREATED)
  public void cadastrar(@Valid @RequestBody Cadastro request, HttpServletRequest http) {
    if (cadastros.asMap().merge(http.getRemoteAddr(), 1, Integer::sum) > CADASTROS_POR_HORA)
      throw new IllegalArgumentException("Muitos cadastros feitos desta conexão. Tente de novo mais tarde.");
    var usuario = new Usuario();
    usuario.setNome(request.nome());
    usuario.setEmail(request.email());
    usuario.setSenha(request.senha());
    try {
      usuarios.cadastrar(usuario, request.cpf(), request.maioridade(), request.aceiteTermos());
    } catch (EmailJaCadastradoException error) {
      throw new IllegalArgumentException("Este e-mail já está cadastrado.");
    } catch (DataIntegrityViolationException error) {
      throw new IllegalArgumentException("Este e-mail ou CPF já está cadastrado.");
    }
  }

  public record PedidoRecuperacao(@NotBlank @Email @Size(max = 254) String email) {}
  public record Redefinicao(@NotBlank @Size(max = 64) String token,
      @NotBlank @Size(min = 8, max = 72) String senha) {}

  @PostMapping("/password/forgot")
  @ResponseStatus(HttpStatus.ACCEPTED)
  public void solicitar(@Valid @RequestBody PedidoRecuperacao request, HttpServletRequest http) {
    if (permitir("solicitar:" + http.getRemoteAddr())) recuperacao.solicitar(request.email());
  }

  @PostMapping("/password/reset")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void redefinir(@Valid @RequestBody Redefinicao request, HttpServletRequest http) {
    if (!permitir("redefinir:" + http.getRemoteAddr()))
      throw new IllegalArgumentException("Muitas tentativas. Aguarde antes de tentar novamente.");
    recuperacao.redefinir(request.token(), request.senha());
  }

  public record Confirmacao(@NotBlank @Size(max = 64) String token) {}

  @org.springframework.beans.factory.annotation.Autowired private com.paulo.ecommerce.service.ConfirmacaoEmailService confirmacao;

  @PostMapping("/email/confirm")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void confirmarEmail(@Valid @RequestBody Confirmacao request) {
    confirmacao.confirmar(request.token());
  }

  @org.springframework.beans.factory.annotation.Autowired private com.paulo.ecommerce.service.EmailTrocaService trocaEmail;

  /** Link da troca de e-mail (etapa D2), aberto em qualquer navegador: o token é o segredo. */
  @PostMapping("/email/change/confirm")
  public java.util.Map<String, String> confirmarTrocaEmail(@Valid @RequestBody Confirmacao request, HttpServletRequest http) {
    if (!permitir("troca-email:" + http.getRemoteAddr()))
      throw new IllegalArgumentException("Muitas tentativas. Aguarde alguns minutos.");
    return java.util.Map.of("email", trocaEmail.confirmar(request.token(), http));
  }

  private boolean permitir(String chave) {
    return tentativas.asMap().compute(chave, (k, n) -> n == null ? 1 : Math.min(n + 1, 6)) <= 5;
  }
}
