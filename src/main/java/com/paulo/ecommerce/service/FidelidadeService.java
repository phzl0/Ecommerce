package com.paulo.ecommerce.service;

import com.paulo.ecommerce.model.*;
import com.paulo.ecommerce.repository.*;
import java.time.LocalDateTime;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FidelidadeService {
  private final FidelidadeConfigRepository configuracoes;
  private final VipContaRepository contas;
  private final VipMovimentoRepository movimentos;
  private final VipNivelRepository niveis;
  private final UsuarioRepository usuarios;
  private final BauService bau;
  private final VipBeneficioRepository beneficios;

  public FidelidadeService(FidelidadeConfigRepository configuracoes, VipContaRepository contas,
      VipMovimentoRepository movimentos, VipNivelRepository niveis, UsuarioRepository usuarios, BauService bau,
      VipBeneficioRepository beneficios) {
    this.beneficios = beneficios;
    this.configuracoes = configuracoes;
    this.contas = contas;
    this.movimentos = movimentos;
    this.niveis = niveis;
    this.usuarios = usuarios;
    this.bau = bau;
  }

  @Transactional
  public FidelidadeConfig config() {
    return configuracoes.findById(1L).orElseGet(() -> configuracoes.save(new FidelidadeConfig()));
  }

  private VipConta conta(Long usuarioId) {
    var conta = contas.findById(usuarioId).orElseGet(() -> {
      var nova = new VipConta();
      nova.usuarioId = usuarioId;
      return contas.save(nova);
    });
    if (conta.ultimaAtividade != null && !conta.expirado
        && !conta.ultimaAtividade.plusDays(config().diasInatividade).isAfter(LocalDateTime.now())) {
      conta.cicloInicio = LocalDateTime.now();
      conta.expirado = true;
    }
    return conta;
  }

  @Transactional
  public void creditar(Long usuarioId, String referencia, long pontos, Long pedidoId) {
    usuarios.findLockedById(usuarioId).orElseThrow();
    var conta = conta(usuarioId);
    if (movimentos.existsByUsuarioIdAndReferencia(usuarioId, referencia)) return;
    if (pontos <= 0) return;
    var movimento = new VipMovimento();
    movimento.usuarioId = usuarioId;
    movimento.referencia = referencia;
    movimento.pontos = pontos;
    movimento.pedidoId = pedidoId;
    movimentos.save(movimento);
    conta.ultimaAtividade = movimento.criadoEm;
    conta.expirado = false;
  }

  /**
   * Ajuste manual da loja (etapa 7), com a conta já travada por quem chama. Tirar pontos nunca deixa o
   * saldo negativo. Devolve os pontos de fato aplicados.
   */
  @Transactional
  public long ajustar(Long usuarioId, String referencia, long pontos) {
    var conta = conta(usuarioId);
    long aplicado = pontos < 0 ? Math.max(pontos, -saldo(conta)) : pontos;
    if (aplicado == 0) return 0;
    var movimento = new VipMovimento();
    movimento.usuarioId = usuarioId;
    movimento.referencia = referencia;
    movimento.pontos = aplicado;
    movimentos.save(movimento);
    if (aplicado > 0) {
      conta.ultimaAtividade = movimento.criadoEm;
      conta.expirado = false;
    }
    return aplicado;
  }

  public long saldo(Long usuarioId) {
    return saldo(conta(usuarioId));
  }

  @Transactional
  public void compra(Pedido pedido) {
    if (pedido.isRecompensa()) return;
    long pontos = pedido.getSubtotal().subtract(pedido.getDesconto())
        .multiply(java.math.BigDecimal.valueOf(config().pontosPorReal)).longValue();
    creditar(pedido.getUsuario().getId(), "COMPRA-" + pedido.getId(), pontos, pedido.getId());
    if (pedido.getTemporadaPasseId() != null) {
      creditar(pedido.getUsuario().getId(), "PRIMEIRO-PASSE", config().bonusPrimeiroPasse, pedido.getId());
      creditar(pedido.getUsuario().getId(), "PASSE-" + pedido.getTemporadaPasseId(),
          config().bonusPasseTemporada, pedido.getId());
    }
  }

  @Transactional
  public void estornar(Long pedidoId) {
    var afetados = movimentos.findByPedidoId(pedidoId);
    for (var movimento : afetados) movimento.estornado = true;
    movimentos.flush();
    afetados.stream().map(m -> m.usuarioId).distinct().forEach(id -> contas.findById(id).ifPresent(c -> {
      c.ultimaAtividade = movimentos.findByUsuarioIdAndEstornadoFalseOrderByCriadoEmDesc(id).stream()
          .filter(m -> !m.criadoEm.isBefore(c.cicloInicio)).map(m -> m.criadoEm).findFirst().orElse(null);
    }));
  }

  @Transactional
  public void reconciliarMissao(Long usuarioId, String referencia, boolean completa) {
    movimentos.findByUsuarioIdAndReferencia(usuarioId, referencia).ifPresent(m -> m.estornado = !completa);
  }

  /** VIP 0 a 15 para o perfil público, com o selo mais alto já alcançado. Só lê: não cria conta nem reinicia o ciclo. */
  @Transactional(readOnly = true)
  public VipPublico vipPublico(Long usuarioId) {
    var conta = contas.findById(usuarioId).orElse(null);
    boolean vencida = conta == null || conta.expirado || (conta.ultimaAtividade != null
        && !conta.ultimaAtividade.plusDays(config().diasInatividade).isAfter(LocalDateTime.now()));
    long pontos = vencida ? 0 : saldo(conta);
    var alcancados = escada().stream().filter(n -> pontos >= n.pontos).toList();
    int numero = alcancados.stream().mapToInt(n -> n.numero).max().orElse(0);
    String selo = alcancados.stream().filter(n -> n.selo != null).reduce((a, b) -> b).map(n -> n.selo).orElse(null);
    return new VipPublico(numero, selo);
  }

  public record VipPublico(int numero, String selo) {}

  /** VIP atual da conta (número e selo), só leitura: o passe da página inicial mostra junto da foto. */
  @Transactional(readOnly = true)
  public VipPublico vipAtual(String email) {
    return vipPublico(usuarios.findByEmail(email).orElseThrow().getId());
  }

  /** Níveis ativos com número (VIP 1 a 15), em ordem. */
  private List<VipNivel> escada() {
    return niveis.findByAtivoTrueOrderByPontosAsc().stream().filter(n -> n.numero != null)
        .sorted(Comparator.comparingInt(n -> n.numero)).toList();
  }

  private long saldo(VipConta conta) {
    return movimentos.findByUsuarioIdAndEstornadoFalseOrderByCriadoEmDesc(conta.usuarioId).stream()
        .filter(m -> !m.criadoEm.isBefore(conta.cicloInicio)).mapToLong(m -> m.liquido()).sum();
  }

  @Transactional
  public Map<String, Object> perfil(String email) {
    var usuario = usuarios.findLockedByEmail(email).orElseThrow();
    var conta = conta(usuario.getId());
    long pontos = saldo(conta);
    var ativos = escada();
    int vip = ativos.stream().filter(n -> pontos >= n.pontos).mapToInt(n -> n.numero).max().orElse(0);
    var resposta = new LinkedHashMap<String, Object>();
    resposta.put("pontos", pontos);
    resposta.put("vip", vip);
    resposta.put("nivel", "VIP " + vip);
    resposta.put("expirado", conta.expirado);
    resposta.put("validade", conta.ultimaAtividade == null ? null
        : conta.ultimaAtividade.plusDays(config().diasInatividade));
    resposta.put("diasInatividade", config().diasInatividade);
    resposta.put("niveis", ativos.stream().map(n -> {
      boolean resgatado = bau.existe(usuario.getId(), "VIP-" + n.id);
      var dados = new LinkedHashMap<String, Object>();
      dados.put("id", n.id);
      dados.put("nome", n.nome);
      dados.put("numero", n.numero);
      dados.put("selo", n.selo);
      dados.put("pontos", n.pontos);
      dados.put("premio", n.premio);
      dados.put("fisico", n.produto != null);
      dados.put("imagem", n.produto == null ? null : n.produto.getImagemUrl());
      dados.put("disponivel", pontos >= n.pontos && !resgatado);
      dados.put("resgatado", resgatado);
      return dados;
    }).toList());
    // Tabela de 0 a 15: benefícios cadastrados (exibição; os marcados como exemplo ainda não valem na loja).
    resposta.put("beneficios", beneficios.findByAtivoTrueOrderByVipMinimoAscOrdemAscIdAsc().stream().map(b -> {
      var dados = new LinkedHashMap<String, Object>();
      dados.put("nome", b.nome);
      dados.put("descricao", b.descricao);
      dados.put("vipMinimo", b.vipMinimo);
      dados.put("exemplo", b.exemplo);
      return dados;
    }).toList());
    // Quanto rende cada fonte, para a tela mostrar a compra como a maior.
    var cfg = config();
    resposta.put("ganhos", Map.of("porReal", cfg.pontosPorReal, "missao", cfg.pontosMissao,
        "evento", cfg.pontosEvento, "primeiroPasse", cfg.bonusPrimeiroPasse));
    resposta.put("historico", movimentos.findByUsuarioIdAndEstornadoFalseOrderByCriadoEmDesc(usuario.getId())
        .stream().limit(20).map(m -> Map.of("origem", m.referencia, "pontos", m.liquido(), "data", m.criadoEm)).toList());
    return resposta;
  }

  @Transactional
  public Long resgatar(String email, Long id) {
    var usuario = usuarios.findLockedByEmail(email).orElseThrow();
    var nivel = niveis.findById(id).orElseThrow();
    if (!nivel.ativo || nivel.numero == null || saldo(conta(usuario.getId())) < nivel.pontos)
      throw new IllegalStateException("Este nível VIP ainda está bloqueado.");
    return bau.conceder(usuario.getId(), "VIP-" + id, nivel.premio, nivel.produto).id;
  }
}
