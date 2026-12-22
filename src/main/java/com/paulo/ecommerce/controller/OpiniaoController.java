package com.paulo.ecommerce.controller;

import com.paulo.ecommerce.service.OpiniaoService;
import java.security.Principal;
import org.springframework.web.bind.annotation.*;

@RestController
public class OpiniaoController {
  private final OpiniaoService opinioes;

  public OpiniaoController(OpiniaoService opinioes) {
    this.opinioes = opinioes;
  }

  @GetMapping("/api/store/products/{id}/reviews")
  public OpiniaoService.Pagina listar(@PathVariable Long id, @RequestParam(defaultValue = "uteis") String ordem,
      @RequestParam(required = false) Integer nota, @RequestParam(defaultValue = "5") int limite, Principal usuario) {
    return opinioes.listar(id, ordem, nota, limite, usuario == null ? null : usuario.getName());
  }

  @PutMapping("/api/account/review-votes/{id}")
  public OpiniaoService.Voto marcar(@PathVariable Long id, Principal usuario) {
    return opinioes.votar(id, usuario.getName(), true);
  }

  @DeleteMapping("/api/account/review-votes/{id}")
  public OpiniaoService.Voto desmarcar(@PathVariable Long id, Principal usuario) {
    return opinioes.votar(id, usuario.getName(), false);
  }
}
