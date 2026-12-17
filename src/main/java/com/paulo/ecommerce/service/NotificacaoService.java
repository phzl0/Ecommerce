package com.paulo.ecommerce.service;

import com.paulo.ecommerce.model.Notificacao;
import com.paulo.ecommerce.repository.NotificacaoRepository;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NotificacaoService {
  private final NotificacaoRepository repository;

  public NotificacaoService(NotificacaoRepository repository) {
    this.repository = repository;
  }

  public void registrar(Long usuarioId, String titulo, String mensagem, String destino) {
    var item = new Notificacao();
    item.usuarioId = usuarioId;
    item.titulo = titulo;
    item.mensagem = mensagem;
    item.destino = destino;
    item.tipo = Notificacao.Tipo.doDestino(destino);
    item.criadoEm = LocalDateTime.now();
    repository.save(item);
  }

  public record Item(Long id, String titulo, String mensagem, String destino, LocalDateTime criadoEm, boolean lida,
      Notificacao.Tipo tipo, String detalhe) {
    static Item de(Notificacao n) {
      return new Item(n.id, n.titulo, n.mensagem, n.destino, n.criadoEm, n.lida, n.tipo, n.detalhe);
    }
  }
  public record Caixa(long naoLidas, List<Item> itens) {}

  @Transactional(readOnly = true)
  public Caixa caixa(Long usuarioId) {
    return new Caixa(repository.countByUsuarioIdAndLidaFalse(usuarioId),
        repository.findTop30ByUsuarioIdOrderByIdDesc(usuarioId).stream()
            .map(Item::de).toList());
  }

  private static final int POR_PAGINA = 20;

  public record Correio(List<Item> itens, boolean temMais) {}

  /** Correio: todas as mensagens, da mais nova para a mais antiga. {@code antes} = id da última já mostrada. */
  @Transactional(readOnly = true)
  public Correio correio(Long usuarioId, Notificacao.Tipo tipo, Long antes) {
    var tipos = tipo == null ? List.of(Notificacao.Tipo.values()) : List.of(tipo);
    var itens = repository.pagina(usuarioId, tipos, antes == null ? Long.MAX_VALUE : antes, PageRequest.of(0, POR_PAGINA + 1));
    return new Correio(itens.stream().limit(POR_PAGINA).map(Item::de).toList(), itens.size() > POR_PAGINA);
  }

  /** Abre uma mensagem do próprio cliente e a marca como lida. */
  @Transactional
  public Item abrir(Long usuarioId, Long id) {
    var n = repository.findByIdAndUsuarioId(id, usuarioId)
        .orElseThrow(() -> new IllegalArgumentException("Mensagem não encontrada."));
    n.lida = true;
    return Item.de(n);
  }

  @Transactional
  public void marcarLidas(Long usuarioId, Long ate) {
    repository.marcarLidas(usuarioId, ate);
  }
}
