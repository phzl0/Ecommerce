package com.paulo.ecommerce.service;

import com.paulo.ecommerce.exception.RecursoNaoEncontradoException;
import com.paulo.ecommerce.model.AnexoCliente;
import com.paulo.ecommerce.model.AnexoCliente.Contexto;
import com.paulo.ecommerce.repository.AnexoClienteRepository;
import com.paulo.ecommerce.repository.UsuarioRepository;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

/**
 * Fotos do cliente: a foto é enviada primeiro e ligada depois à mensagem, devolução ou avaliação.
 * Atendimento e devolução só são vistos pelo dono e pelo admin. As que nunca foram usadas somem em 24h.
 */
@Service
public class AnexoService {
  public static final int MAXIMO = 4;
  private static final int MAXIMO_SEM_USO = 12;
  private static final String PASTA = "anexos";
  private static final Logger log = LoggerFactory.getLogger(AnexoService.class);
  private final AnexoClienteRepository anexos;
  private final UsuarioRepository usuarios;
  private final ProductImageStorage imagens;

  public AnexoService(AnexoClienteRepository anexos, UsuarioRepository usuarios, ProductImageStorage imagens) {
    this.anexos = anexos;
    this.usuarios = usuarios;
    this.imagens = imagens;
  }

  @Transactional
  public Long enviar(String email, MultipartFile arquivo) throws IOException {
    var usuario = usuarios.findLockedByEmail(email).orElseThrow();
    if (anexos.countByUsuarioIdAndContextoIsNull(usuario.getId()) >= MAXIMO_SEM_USO)
      throw new IllegalArgumentException("Você enviou muitas fotos sem usar. Envie a mensagem ou tente de novo amanhã.");
    var anexo = new AnexoCliente();
    anexo.usuarioId = usuario.getId();
    anexo.arquivo = imagens.gravar(arquivo, PASTA);
    anexo.criadoEm = LocalDateTime.now();
    return anexos.save(anexo).id;
  }

  /** Liga as fotos a um registro. Repetir o mesmo envio não muda nada. */
  @Transactional
  public void vincular(Long usuarioId, List<Long> ids, Contexto contexto, Long referencia) {
    if (ids == null || ids.isEmpty()) return;
    var unicos = new HashSet<>(ids);
    if (unicos.size() > MAXIMO) throw new IllegalArgumentException("Envie até " + MAXIMO + " fotos.");
    var encontrados = anexos.findAllById(unicos);
    if (encontrados.size() != unicos.size()) throw fotoInvalida();
    for (var a : encontrados) {
      if (!a.usuarioId.equals(usuarioId)) throw fotoInvalida();
      if (a.contexto == contexto && referencia.equals(a.referenciaId)) continue;
      if (a.contexto != null) throw fotoInvalida();
      a.contexto = contexto;
      a.referenciaId = referencia;
    }
  }

  /** Deixa o registro exatamente com estas fotos: liga as novas e apaga as que saíram. */
  @Transactional
  public void substituir(Long usuarioId, List<Long> ids, Contexto contexto, Long referencia) {
    vincular(usuarioId, ids, contexto, referencia);
    apagar(anexos.findByContextoAndReferenciaIdInOrderById(contexto, List.of(referencia)).stream()
        .filter(a -> !ids.contains(a.id)).toList());
  }

  @Transactional(readOnly = true)
  public Path abrirDeAvaliacao(Long id) {
    return anexos.findById(id).filter(a -> a.contexto == Contexto.AVALIACAO)
        .map(a -> imagens.caminho(PASTA, a.arquivo)).orElseThrow(() -> new RecursoNaoEncontradoException("Foto", id));
  }

  /** Admin: tira da loja uma foto imprópria de avaliação. */
  @Transactional
  public void removerDeAvaliacao(Long id) {
    apagar(anexos.findById(id).filter(a -> a.contexto == Contexto.AVALIACAO).stream().toList());
  }

  /** Ids das fotos por registro. */
  @Transactional(readOnly = true)
  public Map<Long, List<Long>> de(Contexto contexto, Collection<Long> referencias) {
    if (referencias.isEmpty()) return Map.of();
    return anexos.findByContextoAndReferenciaIdInOrderById(contexto, referencias).stream()
        .collect(Collectors.groupingBy(a -> a.referenciaId, Collectors.mapping(a -> a.id, Collectors.toList())));
  }

  @Transactional(readOnly = true)
  public Path abrir(Long id, String email, boolean admin) {
    var anexo = anexos.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Foto", id));
    if (!admin && !usuarios.findByEmail(email).orElseThrow().getId().equals(anexo.usuarioId))
      throw new RecursoNaoEncontradoException("Foto", id);
    return imagens.caminho(PASTA, anexo.arquivo);
  }

  @Transactional
  public void apagarDoUsuario(Long usuarioId) {
    apagar(anexos.findByUsuarioId(usuarioId));
  }

  @Scheduled(fixedDelay = 6 * 60 * 60_000, initialDelay = 600_000)
  @Transactional
  public void limparSemUso() {
    apagar(anexos.findTop200ByContextoIsNullAndCriadoEmBefore(LocalDateTime.now().minusDays(1)));
  }

  private void apagar(List<AnexoCliente> lista) {
    if (lista.isEmpty()) return;
    var arquivos = lista.stream().map(a -> imagens.caminho(PASTA, a.arquivo)).toList();
    anexos.deleteAllInBatch(lista);
    // O arquivo só some depois do commit: se algo falhar, o registro continua com a foto.
    TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
      @Override
      public void afterCommit() {
        for (var arquivo : arquivos) {
          try {
            Files.deleteIfExists(arquivo);
          } catch (IOException e) {
            log.warn("Foto não removida do disco: {}", e.getMessage());
          }
        }
      }
    });
  }

  private static IllegalArgumentException fotoInvalida() {
    return new IllegalArgumentException("Uma das fotos não está mais disponível. Envie de novo.");
  }
}
