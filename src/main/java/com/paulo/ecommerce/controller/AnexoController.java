package com.paulo.ecommerce.controller;

import com.paulo.ecommerce.service.AnexoService;
import java.io.IOException;
import java.util.Map;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/account/photos")
public class AnexoController {
  private final AnexoService anexos;

  public AnexoController(AnexoService anexos) {
    this.anexos = anexos;
  }

  @PostMapping
  public Map<String, Long> enviar(Authentication user, @RequestParam MultipartFile foto) throws IOException {
    return Map.of("id", anexos.enviar(user.getName(), foto));
  }

  @GetMapping("/{id}")
  public ResponseEntity<Resource> abrir(Authentication user, @PathVariable Long id) {
    // Fotos de devolução e atendimento: o dono, a operação e o atendimento veem as de qualquer cliente.
    var funcao = com.paulo.ecommerce.config.AcessoEquipe.funcao(user);
    boolean admin = funcao == com.paulo.ecommerce.model.Usuario.Role.ADMIN || funcao == com.paulo.ecommerce.model.Usuario.Role.OPERACAO
        || funcao == com.paulo.ecommerce.model.Usuario.Role.ATENDIMENTO;
    return imagem(anexos.abrir(id, user.getName(), admin), CacheControl.noStore());
  }

  static ResponseEntity<Resource> imagem(java.nio.file.Path arquivo, CacheControl cache) {
    var recurso = new FileSystemResource(arquivo);
    if (!recurso.exists()) return ResponseEntity.notFound().build();
    return ResponseEntity.ok().cacheControl(cache)
        .contentType(arquivo.toString().endsWith(".png") ? MediaType.IMAGE_PNG : MediaType.IMAGE_JPEG).body(recurso);
  }
}
