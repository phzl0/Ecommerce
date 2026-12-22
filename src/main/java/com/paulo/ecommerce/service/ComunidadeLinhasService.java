package com.paulo.ecommerce.service;

import com.paulo.ecommerce.model.*;
import com.paulo.ecommerce.repository.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Linhas de chegada da Missão da Comunidade (etapa 4 de 22/12/2026, V64): cada marco (25%, 50%, 75% e 100% da meta
 * da loja, e 0 = meta do grupo) rende XP e, se o admin quiser, um cupom pessoal de uso único (30 dias) ou um
 * produto (físico ou digital) que vai para o Baú. O estoque do produto só é separado quando o cliente clica em
 * "Receber" no Baú. Sem linha gravada vale o XP das regras. Tudo determinístico: quem chegou, ganha (regra 7).
 */
@Service
public class ComunidadeLinhasService {
  public static final int[] TODAS = {25, 50, 75, 100, EventoComunidadePremio.MARCO_GRUPO};
  public static final int DIAS_CUPOM = 30;

  private final EventoComunidadeLinhaRepository linhas;
  private final ProdutoRepository produtos;
  private final DigitalConfigRepository digitais;
  private final CupomCampanhaService cupons;
  private final BauService bau;

  public ComunidadeLinhasService(EventoComunidadeLinhaRepository linhas, ProdutoRepository produtos,
      DigitalConfigRepository digitais, CupomCampanhaService cupons, BauService bau) {
    this.linhas = linhas;
    this.produtos = produtos;
    this.digitais = digitais;
    this.cupons = cupons;
    this.bau = bau;
  }

  /** O que cada linha dá. {@code produtoTipo}: FISICO, DIGITAL ou null. */
  public record Linha(int marco, int xp, Integer cupomPercentual, Long produtoId, String produtoSku, String produtoNome,
      String produtoImagem, String produtoTipo, java.util.Map<String, String> angulos) {}

  @Transactional(readOnly = true)
  public List<Linha> linhas(Long eventoId, EventoComunidade regra) {
    var gravadas = linhas.findByEventoIdOrderByMarcoAsc(eventoId);
    var lista = new ArrayList<Linha>();
    for (int marco : TODAS) {
      var linha = gravadas.stream().filter(l -> l.marco == marco).findFirst().orElse(null);
      int xp = linha != null ? linha.xp : marco == EventoComunidadePremio.MARCO_GRUPO ? regra.xpGrupo : regra.xpMarco;
      Produto p = linha == null ? null : linha.produto;
      lista.add(new Linha(marco, xp, linha == null ? null : linha.cupomPercentual, p == null ? null : p.getId(),
          p == null ? null : p.getSku(), p == null ? null : p.nomeCompra(), p == null ? null : p.getImagemUrl(),
          p == null ? null : p.getTipo().name(), p == null ? java.util.Map.of() : p.visualizador()));
    }
    return lista;
  }

  public Linha linha(Long eventoId, EventoComunidade regra, int marco) {
    return linhas(eventoId, regra).stream().filter(l -> l.marco() == marco).findFirst().orElseThrow();
  }

  /** Admin, antes da largada: XP, cupom (1% a 50%, vazio = sem cupom) e SKU do produto (vazio = sem produto). */
  @Transactional
  public void definir(Long eventoId, int marco, int xp, Integer cupomPercentual, String sku) {
    if (java.util.Arrays.stream(TODAS).noneMatch(m -> m == marco)) throw new IllegalArgumentException("Linha de chegada inválida.");
    if (xp < 0 || xp > 200_000) throw new IllegalArgumentException("O XP de cada linha vai de 0 a 200.000.");
    if (cupomPercentual != null && (cupomPercentual < 1 || cupomPercentual > 50))
      throw new IllegalArgumentException("O cupom de cada linha vale de 1% a 50%.");
    Produto produto = null;
    String limpo = sku == null ? "" : sku.strip().toUpperCase(Locale.ROOT);
    if (!limpo.isEmpty()) {
      produto = produtos.findBySku(limpo).orElseThrow(() -> new IllegalArgumentException("SKU não encontrado: " + limpo));
      if (produto.getTipo() == Produto.Tipo.DIGITAL && !digitais.existsById(produto.getId()))
        throw new IllegalArgumentException("Configure o conteúdo digital de " + limpo + " antes de usá-lo como prêmio.");
    }
    if (cupomPercentual != null && produto != null)
      throw new IllegalArgumentException("Cada linha dá um cupom ou um produto, não os dois.");
    var linha = linhas.findById(new EventoComunidadeLinha.Chave(eventoId, marco)).orElseGet(EventoComunidadeLinha::new);
    linha.eventoId = eventoId;
    linha.marco = marco;
    linha.xp = xp;
    linha.cupomPercentual = cupomPercentual;
    linha.produto = produto;
    linhas.save(linha);
  }

  /** Entrega o cupom e o produto da linha (o XP fica com quem chamou). Chamado com a conta já travada. */
  void entregarExtras(Usuario usuario, EventoSemanal evento, Linha linha, EventoComunidadePremio recibo, String descricao) {
    if (linha.cupomPercentual() != null)
      recibo.cupomCodigo = cupons.criarPessoal(usuario.getId(), linha.cupomPercentual(), descricao, DIAS_CUPOM);
    if (linha.produtoId() != null)
      recibo.bauItemId = bau.guardarParaEscolher(usuario.getId(), "COMUNIDADE-" + evento.id + "-" + linha.marco(),
          linha.produtoNome()).id;
  }

  /** Texto curto do prêmio de uma linha, para o Correio. */
  static String resumo(Linha linha) {
    var partes = new ArrayList<String>();
    if (linha.xp() > 0) partes.add("+" + Pontos.formatar(linha.xp()) + " XP");
    if (linha.cupomPercentual() != null) partes.add("cupom de " + linha.cupomPercentual() + "%");
    if (linha.produtoNome() != null) partes.add(linha.produtoNome() + " no Baú");
    return String.join(" + ", partes);
  }
}
