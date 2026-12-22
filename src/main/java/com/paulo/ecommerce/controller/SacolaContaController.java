package com.paulo.ecommerce.controller;

import com.paulo.ecommerce.service.SacolaService;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/account/cart")
public class SacolaContaController {
  private final SacolaService sacola;

  public SacolaContaController(SacolaService sacola) {
    this.sacola = sacola;
  }

  @GetMapping
  public List<SacolaService.Item> listar(@AuthenticationPrincipal UserDetails user) {
    return sacola.listar(user.getUsername());
  }

  @PostMapping("/merge")
  public List<SacolaService.Item> juntar(@AuthenticationPrincipal UserDetails user, @RequestBody List<SacolaService.Entrada> itens) {
    return sacola.juntar(user.getUsername(), itens);
  }

  @PutMapping
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void substituir(@AuthenticationPrincipal UserDetails user, @RequestBody List<SacolaService.Entrada> itens) {
    sacola.substituir(user.getUsername(), itens);
  }
}
