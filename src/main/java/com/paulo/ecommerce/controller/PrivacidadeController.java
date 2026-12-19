package com.paulo.ecommerce.controller;

import com.paulo.ecommerce.service.PrivacidadeService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.web.bind.annotation.*;

/** Baixar os dados e excluir a conta (LGPD). */
@RestController
@RequestMapping("/api/account")
public class PrivacidadeController {
  private final PrivacidadeService privacidade;

  public PrivacidadeController(PrivacidadeService privacidade) {
    this.privacidade = privacidade;
  }

  public record Exclusao(@NotBlank @Size(max = 72) String senha) {}

  @GetMapping("/data")
  public ResponseEntity<Map<String, Object>> baixar(Authentication user) {
    return ResponseEntity.ok().cacheControl(CacheControl.noStore())
        .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"meus-dados-level.json\"")
        .body(privacidade.exportar(user.getName()));
  }

  @GetMapping("/deletion")
  public Map<String, List<String>> pendencias(Authentication user) {
    return Map.of("pendencias", privacidade.pendencias(user.getName()));
  }

  @PostMapping("/deletion")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void excluir(@Valid @RequestBody Exclusao pedido, Authentication user,
      HttpServletRequest request, HttpServletResponse response) {
    privacidade.excluir(user.getName(), pedido.senha());
    new SecurityContextLogoutHandler().logout(request, response, user);
  }
}
