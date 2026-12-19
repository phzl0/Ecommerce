package com.paulo.ecommerce.controller;

import com.paulo.ecommerce.dto.store.StoreProductCardResponse;
import com.paulo.ecommerce.service.FavoritoService;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/account/favorites")
public class FavoritoController {
  private final FavoritoService favoritos;

  public FavoritoController(FavoritoService favoritos) {
    this.favoritos = favoritos;
  }

  @GetMapping
  public List<StoreProductCardResponse> listar(@AuthenticationPrincipal UserDetails user) {
    return favoritos.listar(user.getUsername());
  }

  @GetMapping("/ids")
  public List<Long> ids(@AuthenticationPrincipal UserDetails user) {
    return favoritos.ids(user.getUsername());
  }

  @PutMapping("/{produtoId}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void adicionar(@AuthenticationPrincipal UserDetails user, @PathVariable Long produtoId) {
    favoritos.adicionar(user.getUsername(), produtoId);
  }

  @DeleteMapping("/{produtoId}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void remover(@AuthenticationPrincipal UserDetails user, @PathVariable Long produtoId) {
    favoritos.remover(user.getUsername(), produtoId);
  }
}
