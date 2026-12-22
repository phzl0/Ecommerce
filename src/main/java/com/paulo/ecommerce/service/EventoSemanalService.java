package com.paulo.ecommerce.service;

import com.paulo.ecommerce.model.EventoResgate;
import com.paulo.ecommerce.model.EventoSemanal;
import com.paulo.ecommerce.model.TipoEvento;
import com.paulo.ecommerce.repository.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class EventoSemanalService {
  @org.springframework.beans.factory.annotation.Autowired private FidelidadeService fidelidade;
  @org.springframework.beans.factory.annotation.Autowired private EventoFaixaService faixa;
  private final EventoSemanalRepository eventos;
  private final EventoResgateRepository resgates;
  private final PedidoRepository pedidos;
  private final UsuarioRepository usuarios;
  private final NotificacaoService notificacoes;

  public EventoSemanalService(EventoSemanalRepository eventos, EventoResgateRepository resgates,
      PedidoRepository pedidos, UsuarioRepository usuarios, NotificacaoService notificacoes) {
    this.eventos = eventos;
    this.resgates = resgates;
    this.pedidos = pedidos;
    this.usuarios = usuarios;
    this.notificacoes = notificacoes;
  }

  /** Valor gravado em limite_xp: o medidor do evento não tem mais teto por cliente. */
  public static final int SEM_LIMITE = Integer.MAX_VALUE;

  public record Visao(Long id, String titulo, String descricao, LocalDateTime inicio,
      LocalDateTime fim, int multiplicador, int limiteXp, int metaXp, BigDecimal minimoCompra,
      String selo, String estado, int xp, boolean resgatado, boolean podeResgatar,
      LocalDateTime resgatadoEm, String tipo, String tipoRotulo) {}

  public List<Visao> listar(Long usuarioId) {
    LocalDateTime agora = LocalDateTime.now();
    // Compras e resgates lidos uma vez só, e não uma vez por evento.
    var compras = usuarioId == null ? List.<com.paulo.ecommerce.model.Pedido>of() : compras(usuarioId);
    var resgatadosEm = new java.util.HashMap<Long, LocalDateTime>();
    if (usuarioId != null)
      for (var r : resgates.findByUsuarioIdOrderByResgatadoEmDesc(usuarioId)) resgatadosEm.put(r.eventoId, r.resgatadoEm);
    return eventos.findTop30ByOrderByInicioDesc().stream().map(evento -> {
      int xp = (int) Math.min(Integer.MAX_VALUE, xpBruto(evento, compras));
      LocalDateTime resgatadoEm = resgatadosEm.get(evento.id);
      boolean resgatado = resgatadoEm != null;
      String estado = agora.isBefore(evento.inicio) ? "Agendado"
          : agora.isBefore(evento.fim) ? "Em andamento" : "Encerrado";
      return new Visao(evento.id, evento.titulo, evento.descricao, evento.inicio, evento.fim,
          evento.multiplicador, evento.limiteXp, evento.metaXp, evento.minimoCompra, evento.selo,
          estado, xp, resgatado, !resgatado && xp >= evento.metaXp && agora.isBefore(evento.fim.plusDays(7)),
          resgatadoEm, evento.tipo.name(), evento.tipo.rotulo());
    }).toList();
  }

  @Transactional
  public void publicar(String titulo, String descricao, LocalDateTime inicio, LocalDateTime fim,
      int multiplicador, int limite, int meta, BigDecimal minimo, String selo, TipoEvento tipo) {
    eventos.save(preparar(titulo, descricao, inicio, fim, multiplicador, limite, meta, minimo, selo, tipo));
    faixa.limpar();
  }

  public EventoSemanal preparar(String titulo, String descricao, LocalDateTime inicio, LocalDateTime fim,
      int multiplicador, int limite, int meta, BigDecimal minimo, String selo, TipoEvento tipo) {
    titulo = titulo.trim();
    descricao = descricao.trim();
    selo = selo.trim();
    if (titulo.isEmpty() || titulo.length() > 100 || descricao.isEmpty() || descricao.length() > 500
        || selo.isEmpty() || selo.length() > 80)
      throw new IllegalArgumentException("Confira o título, a descrição e o nome do selo.");
    LocalDateTime agora = LocalDateTime.now();
    if (inicio.isBefore(agora.minusMinutes(15)) || !fim.isAfter(agora)
        || !fim.isAfter(inicio) || fim.isAfter(inicio.plusDays(7)))
      throw new IllegalArgumentException("Defina um período futuro ou com início agora, de até sete dias.");
    // Sem limite por cliente desde 22/12/2026: a coluna fica só por compatibilidade com eventos antigos.
    if (multiplicador < 1 || multiplicador > 5 || meta < 1 || meta > 10_000_000
        || minimo.signum() < 0 || minimo.compareTo(new BigDecimal("999999.99")) > 0
        || minimo.stripTrailingZeros().scale() > 2)
      throw new IllegalArgumentException("Confira o multiplicador, a meta de XP e o valor mínimo.");

    var evento = new EventoSemanal();
    evento.titulo = titulo;
    evento.descricao = descricao;
    evento.inicio = inicio.isBefore(agora) ? agora : inicio;
    evento.fim = fim;
    evento.multiplicador = multiplicador;
    evento.limiteXp = SEM_LIMITE;
    evento.metaXp = meta;
    evento.minimoCompra = minimo;
    evento.selo = selo;
    evento.tipo = tipo == null ? TipoEvento.ESPECIAL : tipo;
    return evento;
  }

  @Transactional
  public void resgatar(Long id, String email) {
    var usuario = usuarios.findLockedByEmail(email).orElseThrow();
    var evento = eventos.findById(id).orElseThrow(() -> new IllegalArgumentException("Evento indisponível."));
    if (resgates.existsByEventoIdAndUsuarioId(id, usuario.getId())) return;
    if (!LocalDateTime.now().isBefore(evento.fim.plusDays(7)) || xp(evento, usuario.getId()) < evento.metaXp)
      throw new IllegalStateException("O selo ainda não está disponível para resgate.");

    var resgate = new EventoResgate();
    resgate.eventoId = id;
    resgate.usuarioId = usuario.getId();
    resgate.resgatadoEm = LocalDateTime.now();
    resgates.save(resgate);
    fidelidade.creditar(usuario.getId(), "EVENTO-" + id, fidelidade.config().pontosEvento, null);
    notificacoes.registrar(usuario.getId(), "Selo resgatado", evento.selo, "/eventos");
  }

  public List<String> selos(Long usuarioId) {
    return selosConquistados(usuarioId).stream().map(evento -> evento.selo).toList();
  }

  /** Eventos cujo selo a conta resgatou e ainda vale (um reembolso pode tirar a meta). Mais novos primeiro. */
  public List<EventoSemanal> selosConquistados(Long usuarioId) {
    return resgates.findByUsuarioIdOrderByResgatadoEmDesc(usuarioId).stream()
        .map(resgate -> eventos.findById(resgate.eventoId).orElseThrow())
        .filter(evento -> xp(evento, usuarioId) >= evento.metaXp).toList();
  }

  public void notificarMeta(Long usuarioId, LocalDateTime aprovadoEm, BigDecimal valor) {
    for (var evento : eventos.findByInicioLessThanEqualAndFimGreaterThan(aprovadoEm, aprovadoEm)) {
      if(resgates.existsByEventoIdAndUsuarioId(evento.id,usuarioId))
        fidelidade.reconciliarMissao(usuarioId,"EVENTO-"+evento.id,xp(evento,usuarioId)>=evento.metaXp);
      if (valor.compareTo(evento.minimoCompra) < 0) continue;
      long pontos = pontos(evento, valor);
      long total = xpBruto(evento, usuarioId);
      if (total >= evento.metaXp && total - pontos < evento.metaXp
          && !resgates.existsByEventoIdAndUsuarioId(evento.id, usuarioId)) {
        notificacoes.registrar(usuarioId, "Recompensa de evento disponível", evento.selo, "/eventos");
      }
    }
  }

  /** XP do evento que a conta juntou no período (pódio da Missão da Comunidade). */
  @Transactional(readOnly = true)
  public int xpDoEvento(EventoSemanal evento, Long usuarioId) {
    return xp(evento, usuarioId);
  }

  private int xp(EventoSemanal evento, Long usuarioId) {
    return (int) Math.min(Integer.MAX_VALUE, xpBruto(evento, usuarioId));
  }

  private long xpBruto(EventoSemanal evento, Long usuarioId) {
    return xpBruto(evento, compras(usuarioId));
  }

  private long xpBruto(EventoSemanal evento, List<com.paulo.ecommerce.model.Pedido> compras) {
    return compras.stream().filter(p->p.getPagamento().getPagoEm()!=null
        &&!p.getPagamento().getPagoEm().isBefore(evento.inicio)&&p.getPagamento().getPagoEm().isBefore(evento.fim))
        .map(p->p.valorElegivel()).filter(v->v.compareTo(evento.minimoCompra)>=0).mapToLong(v->pontos(evento,v)).sum();
  }
  private List<com.paulo.ecommerce.model.Pedido> compras(Long usuario) {
    return pedidos.findByUsuarioIdOrderByDataPedidoDesc(usuario).stream().filter(p->!p.isRecompensa()&&p.getPedidoOrigemId()==null&&p.getTemporadaPasseId()==null
      &&p.getStatus()!=com.paulo.ecommerce.model.Pedido.Status.CANCELADO&&p.getPagamento()!=null
      &&p.getPagamento().getStatus()==com.paulo.ecommerce.model.Pagamento.StatusPagamento.APROVADO).toList();
  }
  public boolean metaAtingida(Long id,int xp) {return xp>=eventos.findById(id).orElseThrow().metaXp;}
  public List<ImpactoReembolsoService.EventoImpacto> impactos(com.paulo.ecommerce.model.Pedido pedido,BigDecimal acumulado) {
    var compras=compras(pedido.getUsuario().getId());
    return eventos.findAll().stream().sorted(java.util.Comparator.comparing(e->e.id)).map(e->{
      long antes=0,depois=0;
      for(var p:compras) {
        var pago=p.getPagamento().getPagoEm();if(pago==null||pago.isBefore(e.inicio)||!pago.isBefore(e.fim))continue;
        var atual=p.valorElegivel();var novo=p.getId().equals(pedido.getId())?p.valorElegivel(acumulado):atual;
        if(atual.compareTo(e.minimoCompra)>=0)antes+=pontos(e,atual);
        if(novo.compareTo(e.minimoCompra)>=0)depois+=pontos(e,novo);
      }
      return new ImpactoReembolsoService.EventoImpacto(e.id,e.titulo,(int)Math.min(Integer.MAX_VALUE,antes),(int)Math.min(Integer.MAX_VALUE,depois));
    }).filter(e->e.antes()!=e.depois()).toList();
  }

  private long pontos(EventoSemanal evento, BigDecimal valor) {
    return valor.multiply(BigDecimal.TEN).longValue() * evento.multiplicador; // 10 XP por real (escala ×100, V56)
  }
}
