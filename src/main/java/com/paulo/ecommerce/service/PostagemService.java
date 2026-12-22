package com.paulo.ecommerce.service;

import com.paulo.ecommerce.model.Pedido;
import com.paulo.ecommerce.repository.PedidoRepository;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Prazo de postagem (Mercado Livre cobra do vendedor): pedido físico liberado deve sair em até
 * "dias para postar" dias úteis (configurado em /admin/frete) após a aprovação do pagamento.
 */
@Service
@Transactional(readOnly = true)
public class PostagemService {
  public enum Situacao { ATRASADO, VENCE_HOJE, NO_PRAZO }

  public record Prazo(LocalDate postarAte, Situacao situacao, long diasAtraso) {}

  public record Resumo(int atrasados, int venceHoje, int total) {}

  /** Mais que isso na fila já é problema de outra ordem; o alerta olha os mais antigos. */
  private static final int LIMITE = 500;

  private final PedidoRepository pedidos;
  private final FreteService frete;

  public PostagemService(PedidoRepository pedidos, FreteService frete) {
    this.pedidos = pedidos;
    this.frete = frete;
  }

  /** Início da contagem: aprovação do pagamento; prêmios e trocas (sem pagamento) contam do pedido. */
  static LocalDate liberadoEm(Pedido p) {
    var pg = p.getPagamento();
    LocalDateTime base = pg != null && pg.getPagoEm() != null ? pg.getPagoEm() : p.getDataPedido();
    return FreteService.inicioContagem(base, p.getHoraCorte());
  }

  public static Prazo prazo(LocalDate liberadoEm, int diasPostagem, LocalDate hoje) {
    LocalDate ate = FreteService.somarDiasUteis(liberadoEm, diasPostagem);
    Situacao s = hoje.isAfter(ate) ? Situacao.ATRASADO : hoje.isEqual(ate) ? Situacao.VENCE_HOJE : Situacao.NO_PRAZO;
    return new Prazo(ate, s, s == Situacao.ATRASADO ? java.time.temporal.ChronoUnit.DAYS.between(ate, hoje) : 0);
  }

  /** Prazo de cada pedido aguardando envio, por id. */
  public Map<Long, Prazo> prazos() {
    return prazos(pedidos.aguardandoEnvio(PageRequest.of(0, LIMITE)));
  }

  public Map<Long, Prazo> prazos(List<Pedido> lista) {
    int dias = frete.config().getDiasPostagem();
    LocalDate hoje = LocalDate.now();
    return lista.stream().collect(Collectors.toMap(Pedido::getId, p -> prazo(liberadoEm(p), dias, hoje)));
  }

  public Resumo resumo() {
    var todos = prazos().values();
    return new Resumo(
        (int) todos.stream().filter(p -> p.situacao() == Situacao.ATRASADO).count(),
        (int) todos.stream().filter(p -> p.situacao() == Situacao.VENCE_HOJE).count(),
        todos.size());
  }

  /** Atrasados primeiro (do mais atrasado), depois os que vencem hoje. */
  public List<Pedido> urgentes() {
    var lista = pedidos.aguardandoEnvio(PageRequest.of(0, LIMITE));
    var prazos = prazos(lista);
    return lista.stream()
        .filter(p -> prazos.get(p.getId()).situacao() != Situacao.NO_PRAZO)
        .sorted(java.util.Comparator.comparing(p -> prazos.get(p.getId()).postarAte()))
        .toList();
  }

}
