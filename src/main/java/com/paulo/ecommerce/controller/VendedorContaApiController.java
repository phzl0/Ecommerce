package com.paulo.ecommerce.controller;

import com.paulo.ecommerce.service.VendedorService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

/** "Vender na LEVEL" na conta do cliente (marketplace, etapa 1): pedir o cadastro e acompanhar a análise. */
@RestController
@RequestMapping("/api/account/seller")
public class VendedorContaApiController {
  private final VendedorService vendedores;

  public VendedorContaApiController(VendedorService vendedores) {
    this.vendedores = vendedores;
  }

  @GetMapping
  public ResponseEntity<VendedorService.Situacao> situacao(@AuthenticationPrincipal UserDetails conta) {
    return vendedores.situacao(conta.getUsername()).map(ResponseEntity::ok).orElse(ResponseEntity.noContent().build());
  }

  @PostMapping
  public VendedorService.Situacao solicitar(@AuthenticationPrincipal UserDetails conta,
      @RequestBody VendedorService.Cadastro dados) {
    return vendedores.solicitar(conta.getUsername(), dados);
  }
}
