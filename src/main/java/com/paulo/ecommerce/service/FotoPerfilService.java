package com.paulo.ecommerce.service;

import com.paulo.ecommerce.repository.UsuarioRepository;
import com.paulo.ecommerce.model.Usuario;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

/**
 * Foto de perfil (etapa D4). Recortada em quadrado de 256 px e regravada em JPG (sem metadados, como a localização).
 * Fica em storage/perfis e só o dono a vê (cabeçalho, menu e conta); nunca entra no perfil público nem nas avaliações.
 */
@Service
public class FotoPerfilService {
  static final String PASTA = "perfis";
  static final int LADO = 256;
  private static final Logger log = LoggerFactory.getLogger(FotoPerfilService.class);

  private final UsuarioRepository usuarios;
  private final ProductImageStorage imagens;

  public FotoPerfilService(UsuarioRepository usuarios, ProductImageStorage imagens) {
    this.usuarios = usuarios;
    this.imagens = imagens;
  }

  /** Muda a cada envio: serve de versão no endereço, para o navegador não mostrar a foto antiga. */
  public static String versao(Usuario usuario) {
    String f = usuario.getFotoPerfil();
    return f == null ? null : f.substring(0, Math.min(8, f.length()));
  }

  @Transactional
  public String enviar(String conta, MultipartFile foto) throws IOException {
    var usuario = usuarios.findLockedByEmail(conta).orElseThrow();
    String antigo = usuario.getFotoPerfil();
    usuario.setFotoPerfil(imagens.gravarQuadrado(foto, PASTA, LADO));
    apagarDepois(antigo);
    return versao(usuario);
  }

  @Transactional
  public void remover(String conta) {
    var usuario = usuarios.findLockedByEmail(conta).orElseThrow();
    apagarDepois(usuario.getFotoPerfil());
    usuario.setFotoPerfil(null);
  }

  @Transactional(readOnly = true)
  public Path abrir(String conta) {
    String f = usuarios.findByEmail(conta).orElseThrow().getFotoPerfil();
    if (f == null) throw new com.paulo.ecommerce.exception.RecursoNaoEncontradoException("Foto", 0L);
    return imagens.caminho(PASTA, f);
  }

  /** Exclusão de conta: apaga o arquivo junto. */
  public void apagarDoUsuario(Usuario usuario) {
    apagarDepois(usuario.getFotoPerfil());
  }

  /** O arquivo antigo só sai depois do commit: se a troca for desfeita, a foto anterior continua lá. */
  private void apagarDepois(String arquivo) {
    if (arquivo == null) return;
    Runnable apagar = () -> {
      try { Files.deleteIfExists(imagens.caminho(PASTA, arquivo)); }
      catch (IOException e) { log.warn("Não foi possível apagar a foto de perfil antiga: {}", e.getMessage()); }
    };
    if (TransactionSynchronizationManager.isSynchronizationActive())
      TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
        @Override public void afterCommit() { apagar.run(); }
      });
    else apagar.run();
  }
}
