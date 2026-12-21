package com.paulo.ecommerce.controller;

import com.paulo.ecommerce.service.FotoPerfilService;
import java.io.IOException;
import java.util.Map;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

/** Foto de perfil (etapa D4): só a própria conta envia, vê e remove. */
@RestController
@RequestMapping("/api/account/avatar")
public class FotoPerfilController {
  private final FotoPerfilService fotos;

  public FotoPerfilController(FotoPerfilService fotos) {
    this.fotos = fotos;
  }

  @PostMapping
  public Map<String, String> enviar(Authentication conta, @RequestParam MultipartFile foto) throws IOException {
    return Map.of("fotoPerfil", fotos.enviar(conta.getName(), foto));
  }

  /** O endereço leva a versão (?v=), então pode ficar guardado no navegador; privado, nunca em cache compartilhado. */
  @GetMapping
  public ResponseEntity<Resource> abrir(Authentication conta) {
    return AnexoController.imagem(fotos.abrir(conta.getName()), CacheControl.maxAge(java.time.Duration.ofDays(30)).cachePrivate());
  }

  @DeleteMapping
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void remover(Authentication conta) {
    fotos.remover(conta.getName());
  }
}
