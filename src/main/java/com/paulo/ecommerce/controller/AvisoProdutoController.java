package com.paulo.ecommerce.controller;

import com.paulo.ecommerce.service.AvisoProdutoService;
import java.security.Principal;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/account")
public class AvisoProdutoController {
  private final AvisoProdutoService avisos;

  public AvisoProdutoController(AvisoProdutoService avisos) {
    this.avisos = avisos;
  }

  @GetMapping("/stock-alerts/{produtoId}")
  public Map<String, Boolean> estoque(Principal user, @PathVariable Long produtoId) {
    return Map.of("ativo", avisos.pedido(user.getName(), produtoId));
  }

  @PutMapping("/stock-alerts/{produtoId}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void pedir(Principal user, @PathVariable Long produtoId) {
    avisos.pedir(user.getName(), produtoId);
  }

  @DeleteMapping("/stock-alerts/{produtoId}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void cancelar(Principal user, @PathVariable Long produtoId) {
    avisos.cancelar(user.getName(), produtoId);
  }

  @GetMapping("/discount-alerts")
  public Map<String, Boolean> desconto(Principal user) {
    return Map.of("ativo", avisos.querDesconto(user.getName()));
  }

  @PutMapping("/discount-alerts")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void ligarDesconto(Principal user) {
    avisos.definirDesconto(user.getName(), true);
  }

  @DeleteMapping("/discount-alerts")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void desligarDesconto(Principal user) {
    avisos.definirDesconto(user.getName(), false);
  }
}
