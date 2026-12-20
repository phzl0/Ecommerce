package com.paulo.ecommerce.service;

import com.paulo.ecommerce.model.Notificacao;
import com.paulo.ecommerce.repository.NotificacaoRepository;
import java.time.LocalDateTime;
import java.util.*;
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
  /** Sino: as últimas mensagens que o cliente não tirou dele. */
  public record Caixa(long naoLidas, List<Item> itens) {}

  @Transactional(readOnly = true)
  public Caixa caixa(Long usuarioId) {
    return new Caixa(repository.countByUsuarioIdAndLidaFalseAndOcultaSinoFalse(usuarioId),
        repository.findTop30ByUsuarioIdAndOcultaSinoFalseOrderByIdDesc(usuarioId).stream()
            .map(Item::de).toList());
  }

  private static final int POR_PAGINA = 20;
  /** Máximo de mensagens numa ação em grupo (a lista carrega de 20 em 20). */
  public static final int MAX_SELECAO = 200;

  /** Correio: a página pedida, as não lidas de toda a caixa e de cada tipo, e o id mais novo (para "marcar todas"). */
  public record Correio(List<Item> itens, boolean temMais, long naoLidas, Map<Notificacao.Tipo, Long> naoLidasPorTipo, Long ultimoId) {}

  /** Correio: todas as mensagens, da mais nova para a mais antiga, inclusive as tiradas do sino. */
  @Transactional(readOnly = true)
  public Correio correio(Long usuarioId, Notificacao.Tipo tipo, Long antes, boolean soNaoLidas) {
    var tipos = tipo == null ? List.of(Notificacao.Tipo.values()) : List.of(tipo);
    var itens = repository.pagina(usuarioId, tipos, antes == null ? Long.MAX_VALUE : antes, soNaoLidas, PageRequest.of(0, POR_PAGINA + 1));
    var porTipo = new EnumMap<Notificacao.Tipo, Long>(Notificacao.Tipo.class);
    for (var linha : repository.naoLidasPorTipo(usuarioId)) porTipo.put((Notificacao.Tipo) linha[0], (Long) linha[1]);
    return new Correio(itens.stream().limit(POR_PAGINA).map(Item::de).toList(), itens.size() > POR_PAGINA,
        porTipo.values().stream().mapToLong(Long::longValue).sum(), porTipo,
        repository.findTopByUsuarioIdOrderByIdDesc(usuarioId).map(n -> n.id).orElse(null));
  }

  private static Set<Long> selecao(Collection<Long> ids) {
    if (ids == null || ids.isEmpty()) throw new IllegalArgumentException("Escolha ao menos uma mensagem.");
    var unicos = new LinkedHashSet<Long>();
    for (var id : ids) if (id != null) unicos.add(id);
    if (unicos.isEmpty()) throw new IllegalArgumentException("Escolha ao menos uma mensagem.");
    if (unicos.size() > MAX_SELECAO) throw new IllegalArgumentException("Escolha até " + MAX_SELECAO + " mensagens por vez.");
    return unicos;
  }

  /** Marca como lidas ou não lidas as mensagens escolhidas da própria conta. */
  @Transactional
  public int marcar(Long usuarioId, Collection<Long> ids, boolean lida) {
    return repository.marcar(usuarioId, selecao(ids), lida);
  }

  /** "Excluir" no sino: some do sino (e do número dele) e continua no Correio como estava, lida ou não. */
  @Transactional
  public int ocultarDoSino(Long usuarioId, Collection<Long> ids) {
    return repository.ocultarDoSino(usuarioId, selecao(ids));
  }

  /** Excluir de vez: só pela página do Correio, depois da confirmação na tela. */
  @Transactional
  public int excluir(Long usuarioId, Collection<Long> ids) {
    return repository.excluir(usuarioId, selecao(ids));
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
