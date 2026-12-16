package com.paulo.ecommerce.service;

import com.paulo.ecommerce.model.CupomCampanha;
import com.paulo.ecommerce.model.CupomCampanhaUso;
import com.paulo.ecommerce.model.Pedido;
import com.paulo.ecommerce.model.Usuario;
import com.paulo.ecommerce.repository.CupomCampanhaRepository;
import com.paulo.ecommerce.repository.CupomCampanhaUsoRepository;
import com.paulo.ecommerce.repository.PedidoRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cupons de campanha (fora do passe): mesmo código para vários clientes, com janela, pedido mínimo
 * e limites. O desconto incide só sobre os produtos, nunca sobre o frete.
 */
@Service
public class CupomCampanhaService {
  private static final Locale PT_BR = Locale.forLanguageTag("pt-BR");

  public record Formulario(
      String codigo, String descricao, CupomCampanha.Tipo tipo, BigDecimal valor,
      BigDecimal pedidoMinimo, BigDecimal descontoMaximo, LocalDateTime inicioEm,
      LocalDateTime fimEm, Integer limiteTotal, Integer limitePorCliente,
      boolean apenasPrimeiraCompra, boolean publico) {}

  /** O que a loja mostra de um cupom divulgado. */
  public record Divulgado(String codigo, String descricao, CupomCampanha.Tipo tipo, BigDecimal valor,
      BigDecimal pedidoMinimo, BigDecimal descontoMaximo, LocalDateTime fimEm, boolean apenasPrimeiraCompra) {}

  public record Linha(CupomCampanha cupom, long usos, BigDecimal descontoConcedido, boolean vigente) {}

  private final CupomCampanhaRepository cupons;
  private final CupomCampanhaUsoRepository usos;
  private final PedidoRepository pedidos;
  @org.springframework.beans.factory.annotation.Autowired private com.paulo.ecommerce.repository.UsuarioRepository usuarios;

  public CupomCampanhaService(
      CupomCampanhaRepository cupons, CupomCampanhaUsoRepository usos, PedidoRepository pedidos) {
    this.cupons = cupons;
    this.usos = usos;
    this.pedidos = pedidos;
  }

  public static String normalizar(String codigo) {
    return codigo == null ? "" : codigo.strip().toUpperCase(Locale.ROOT);
  }

  /** O código pertence a uma campanha? (Senão, é tratado como cupom pessoal do passe.) */
  public boolean ehCampanha(String codigo) {
    String c = normalizar(codigo);
    return !c.isEmpty() && cupons.existsByCodigo(c);
  }

  /** Cupons divulgados e ainda com usos; com {@code email}, só os que esse cliente ainda pode usar. */
  @Transactional(readOnly = true)
  public List<Divulgado> divulgados(String email) {
    Long cliente = email == null ? null : usuarios.findByEmail(email).orElseThrow().getId();
    boolean jaComprou = cliente != null && pedidos.comprasAnteriores(cliente, -1L) > 0;
    return cupons.divulgados(LocalDateTime.now()).stream()
        .filter(c -> c.limiteTotal == null || usos.usosValidos(c.id) < c.limiteTotal)
        .filter(c -> cliente == null || usos.usosValidosDoCliente(c.id, cliente) < c.limitePorCliente)
        .filter(c -> !(c.apenasPrimeiraCompra && jaComprou))
        .map(c -> new Divulgado(c.codigo, c.descricao, c.tipo, c.valor, c.pedidoMinimo, c.descontoMaximo, c.fimEm, c.apenasPrimeiraCompra))
        .toList();
  }

  /**
   * Desconto que o cupom daria agora, sem reservar uso (cotação do checkout). A recusa é uma resposta
   * esperada: quem chamou mostra o motivo, então ela não pode anular a transação da cotação.
   */
  @Transactional(readOnly = true, noRollbackFor = IllegalArgumentException.class)
  public BigDecimal consultar(Usuario usuario, String codigo, BigDecimal subtotal) {
    var cupom =
        cupons.findByCodigo(normalizar(codigo))
            .orElseThrow(() -> new IllegalArgumentException("Cupom não encontrado."));
    validar(cupom, usuario, subtotal, null);
    return desconto(cupom, subtotal);
  }

  /** Registra o uso no pedido recém-criado e devolve o desconto. Trava o cupom para os limites. */
  @Transactional
  public BigDecimal aplicar(Usuario usuario, String codigo, Pedido pedido) {
    var cupom =
        cupons.findLockedByCodigo(normalizar(codigo))
            .orElseThrow(() -> new IllegalArgumentException("Cupom não encontrado."));
    validar(cupom, usuario, pedido.getSubtotal(), pedido.getId());
    BigDecimal valor = desconto(cupom, pedido.getSubtotal());
    var uso = new CupomCampanhaUso();
    uso.cupomId = cupom.id;
    uso.usuarioId = usuario.getId();
    uso.pedidoId = pedido.getId();
    uso.desconto = valor;
    uso.criadoEm = LocalDateTime.now();
    usos.save(uso);
    return valor;
  }

  private void validar(CupomCampanha c, Usuario usuario, BigDecimal subtotal, Long pedidoAtual) {
    LocalDateTime agora = LocalDateTime.now();
    if (!c.ativo || agora.isBefore(c.inicioEm) || !agora.isBefore(c.fimEm))
      throw new IllegalArgumentException("Cupom indisponível ou expirado.");
    if (subtotal.compareTo(c.pedidoMinimo) < 0)
      throw new IllegalArgumentException(
          "Este cupom exige " + NumberFormat.getCurrencyInstance(PT_BR).format(c.pedidoMinimo) + " em produtos.");
    if (c.limiteTotal != null && usos.usosValidos(c.id) >= c.limiteTotal)
      throw new IllegalArgumentException("Este cupom atingiu o limite de usos.");
    if (usos.usosValidosDoCliente(c.id, usuario.getId()) >= c.limitePorCliente)
      throw new IllegalArgumentException("Você já usou este cupom.");
    if (c.apenasPrimeiraCompra
        && pedidos.comprasAnteriores(usuario.getId(), pedidoAtual == null ? -1L : pedidoAtual) > 0)
      throw new IllegalArgumentException("Este cupom vale só para a primeira compra.");
  }

  static BigDecimal desconto(CupomCampanha c, BigDecimal subtotal) {
    BigDecimal valor =
        c.tipo == CupomCampanha.Tipo.PERCENTUAL
            ? subtotal.multiply(c.valor).divide(BigDecimal.valueOf(100), 2, RoundingMode.DOWN)
            : c.valor;
    if (c.descontoMaximo != null) valor = valor.min(c.descontoMaximo);
    return valor.min(subtotal).max(BigDecimal.ZERO).setScale(2, RoundingMode.DOWN);
  }

  // ── Admin ──────────────────────────────────────────────

  @Transactional(readOnly = true)
  public List<Linha> listar() {
    Map<Long, Object[]> resumo = new HashMap<>();
    for (Object[] r : usos.resumo()) resumo.put((Long) r[0], r);
    LocalDateTime agora = LocalDateTime.now();
    return cupons.findAllByOrderByIdDesc().stream()
        .map(c -> {
          Object[] r = resumo.get(c.id);
          return new Linha(
              c,
              r == null ? 0 : ((Number) r[1]).longValue(),
              r == null ? BigDecimal.ZERO : (BigDecimal) r[2],
              c.ativo && !agora.isBefore(c.inicioEm) && agora.isBefore(c.fimEm));
        })
        .toList();
  }

  @Transactional
  public CupomCampanha criar(Formulario f, String admin) {
    String codigo = normalizar(f.codigo());
    if (!codigo.matches("[A-Z0-9_-]{4,30}"))
      throw new IllegalArgumentException("Código: 4 a 30 caracteres, só letras, números, - e _.");
    if (cupons.existsByCodigo(codigo)) throw new IllegalArgumentException("Já existe um cupom com este código.");
    String descricao = f.descricao() == null ? "" : f.descricao().strip();
    if (descricao.length() < 3 || descricao.length() > 160)
      throw new IllegalArgumentException("Descrição: 3 a 160 caracteres.");
    if (f.tipo() == null || f.valor() == null || f.valor().signum() <= 0)
      throw new IllegalArgumentException("Informe o tipo e um valor de desconto maior que zero.");
    if (f.tipo() == CupomCampanha.Tipo.PERCENTUAL && f.valor().compareTo(BigDecimal.valueOf(90)) > 0)
      throw new IllegalArgumentException("Desconto percentual máximo: 90%.");
    if (f.inicioEm() == null || f.fimEm() == null || !f.fimEm().isAfter(f.inicioEm()))
      throw new IllegalArgumentException("O fim da campanha precisa ser depois do início.");
    if (f.limiteTotal() != null && f.limiteTotal() < 1)
      throw new IllegalArgumentException("O limite total precisa ser de pelo menos 1 uso.");
    int porCliente = f.limitePorCliente() == null ? 1 : f.limitePorCliente();
    if (porCliente < 1 || porCliente > 100)
      throw new IllegalArgumentException("Limite por cliente: 1 a 100 usos.");
    var c = new CupomCampanha();
    c.codigo = codigo;
    c.descricao = descricao;
    c.tipo = f.tipo();
    c.valor = f.valor().setScale(2, RoundingMode.DOWN);
    c.pedidoMinimo = f.pedidoMinimo() == null ? BigDecimal.ZERO : f.pedidoMinimo().max(BigDecimal.ZERO);
    c.descontoMaximo = f.descontoMaximo() == null || f.descontoMaximo().signum() <= 0 ? null : f.descontoMaximo();
    c.inicioEm = f.inicioEm();
    c.fimEm = f.fimEm();
    c.limiteTotal = f.limiteTotal();
    c.limitePorCliente = porCliente;
    c.apenasPrimeiraCompra = f.apenasPrimeiraCompra();
    c.ativo = true;
    c.publico = f.publico();
    c.criadoEm = LocalDateTime.now();
    c.criadoPor = admin;
    return cupons.save(c);
  }

  @Transactional
  public void alterarPublico(Long id, boolean publico) {
    var c = cupons.findById(id).orElseThrow(() -> new IllegalArgumentException("Cupom não encontrado."));
    c.publico = publico;
    cupons.save(c);
  }

  @Transactional
  public void alterarAtivo(Long id, boolean ativo) {
    var c = cupons.findById(id).orElseThrow(() -> new IllegalArgumentException("Cupom não encontrado."));
    c.ativo = ativo;
    cupons.save(c);
  }
}
