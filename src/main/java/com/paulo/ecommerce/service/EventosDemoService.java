package com.paulo.ecommerce.service;

import com.paulo.ecommerce.model.EventoSemanal;
import com.paulo.ecommerce.model.TipoEvento;
import com.paulo.ecommerce.repository.EventoSemanalRepository;
import com.paulo.ecommerce.repository.ProdutoRepository;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.YearMonth;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Eventos de demonstração (só com {@code DEMO_DATA_ENABLED}): o fluxo fixo do mês, um tipo por semana
 * (dias 1, 8, 15 e 22), no mês atual e no seguinte, e um sazonal de fim de ano em dezembro. Valores de
 * exemplo; não recria um evento que já existe (mesmo tipo e mesmo início).
 */
@Service
public class EventosDemoService {
  private static final TipoEvento[] FLUXO = {TipoEvento.CORRIDA_XP, TipoEvento.COMUNIDADE, TipoEvento.OFERTAS, TipoEvento.COMBO};
  private final EventoSemanalRepository eventos;
  private final EventoFaixaService faixa;
  private final EventoProdutosService vitrine;
  private final ProdutoRepository produtos;

  public EventosDemoService(EventoSemanalRepository eventos, EventoFaixaService faixa, EventoProdutosService vitrine,
      ProdutoRepository produtos) {
    this.eventos = eventos;
    this.faixa = faixa;
    this.vitrine = vitrine;
    this.produtos = produtos;
  }

  @Transactional
  public void preparar() {
    YearMonth mes = YearMonth.now();
    for (YearMonth m : new YearMonth[] {mes, mes.plusMonths(1)}) {
      for (int semana = 0; semana < FLUXO.length; semana++) {
        LocalDateTime inicio = m.atDay(1 + semana * 7).atStartOfDay();
        criar(FLUXO[semana], inicio, inicio.plusDays(7));
      }
      if (m.getMonthValue() == 12) criar(TipoEvento.SAZONAL, m.atDay(19).atStartOfDay(), m.atDay(26).atStartOfDay());
    }
    faixa.limpar();
  }

  private void criar(TipoEvento tipo, LocalDateTime inicio, LocalDateTime fim) {
    var existente = eventos.findFirstByTipoAndInicio(tipo, inicio);
    if (existente.isPresent()) {
      vitrineDeExemplo(existente.get());
      linhasDeExemplo(existente.get());
      return;
    }
    var evento = new EventoSemanal();
    evento.tipo = tipo;
    evento.inicio = inicio;
    evento.fim = fim;
    evento.minimoCompra = BigDecimal.ZERO;
    evento.limiteXp = EventoSemanalService.SEM_LIMITE;
    evento.metaXp = 2_000;
    switch (tipo) {
      case CORRIDA_XP -> texto(evento, "Corrida XP", "Exemplo: a semana para acelerar no passe. Compras rendem XP em dobro no evento.", 2, "Piloto da Corrida");
      case COMUNIDADE -> texto(evento, "Missão da Comunidade", "Exemplo: a loja inteira soma compras para bater a meta. Batida a meta, todo mundo que participou ganha.", 1, "Força da Comunidade");
      case OFERTAS -> texto(evento, "Semana de Ofertas", "Exemplo: ofertas da semana em destaque e XP em dobro nas compras.", 2, "Caçador de Ofertas");
      case COMBO -> texto(evento, "Combo Level", "Exemplo: monte o seu kit. Compras rendem XP triplo no evento.", 3, "Mestre do Combo");
      case SAZONAL -> texto(evento, "Fim de Ano LEVEL", "Exemplo de evento sazonal: XP em dobro nas compras de fim de ano.", 2, "Festa de Fim de Ano");
      default -> texto(evento, "Evento especial", "Exemplo de evento especial.", 2, "Convidado Especial");
    }
    vitrineDeExemplo(eventos.save(evento));
    linhasDeExemplo(evento);
  }

  @org.springframework.beans.factory.annotation.Autowired private ComunidadeLinhasService linhas;
  @org.springframework.beans.factory.annotation.Autowired private com.paulo.ecommerce.repository.EventoComunidadeLinhaRepository linhasGravadas;

  /** Missão da Comunidade de exemplo: XP em todas as linhas, cupom de 10% aos 50%, produto digital aos 75% e
   *  físico aos 100% (se os produtos de demonstração existirem). Não mexe em prêmios já gravados. */
  private void linhasDeExemplo(EventoSemanal evento) {
    if (evento.tipo != TipoEvento.COMUNIDADE || !linhasGravadas.findByEventoIdOrderByMarcoAsc(evento.id).isEmpty()) return;
    linhas.definir(evento.id, 25, 10_000, null, null);
    linhas.definir(evento.id, 50, 10_000, 10, null);
    linhas.definir(evento.id, 75, 15_000, null, existe("DEMO-WALLPAPER"));
    linhas.definir(evento.id, 100, 20_000, null, existe("DEMO-RELOGIO"));
    linhas.definir(evento.id, 0, 20_000, null, null);
  }

  private String existe(String sku) {
    return produtos.findBySku(sku).filter(p -> p.getTipo() == com.paulo.ecommerce.model.Produto.Tipo.FISICO
        || p.getEstoque() > 0).map(p -> sku).orElse(null);
  }

  /** Até 6 produtos à venda em destaque, variando por tipo; não mexe numa vitrine já escolhida. */
  private void vitrineDeExemplo(EventoSemanal evento) {
    if (!vitrine.skus(evento.id).isEmpty()) return;
    var lista = produtos.findAll().stream()
        .filter(p -> p.publicado() && p.getProdutoPrincipalId() == null && p.getSku() != null)
        .sorted(java.util.Comparator.comparing(com.paulo.ecommerce.model.Produto::getId)).toList();
    if (lista.isEmpty()) return;
    int inicio = (evento.tipo.ordinal() * 3) % lista.size();
    var skus = new java.util.ArrayList<String>();
    for (int i = 0; i < Math.min(6, lista.size()); i++) skus.add(lista.get((inicio + i) % lista.size()).getSku());
    vitrine.definir(evento.id, String.join("\n", skus));
  }

  private static void texto(EventoSemanal evento, String titulo, String descricao, int multiplicador, String selo) {
    evento.titulo = titulo;
    evento.descricao = descricao;
    evento.multiplicador = multiplicador;
    evento.selo = selo;
  }
}
