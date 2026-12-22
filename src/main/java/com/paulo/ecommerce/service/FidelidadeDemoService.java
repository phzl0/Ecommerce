package com.paulo.ecommerce.service;

import com.paulo.ecommerce.model.*;
import com.paulo.ecommerce.repository.*;
import java.math.BigDecimal;
import java.time.YearMonth;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FidelidadeDemoService {
  @org.springframework.beans.factory.annotation.Autowired private DigitalService digitais;
  @org.springframework.beans.factory.annotation.Autowired private DigitalConfigRepository digitalConfigs;
  @org.springframework.beans.factory.annotation.Autowired private VipBeneficioRepository beneficios;
  private final ProdutoRepository produtos;
  private final CategoriaRepository categorias;
  private final VipNivelRepository niveis;
  private final PasseTemporadaRepository temporadas;
  private final PasseRecompensaNivelRepository recompensas;
  private final RecompensaOpcaoRepository opcoes;
  public FidelidadeDemoService(ProdutoRepository produtos, CategoriaRepository categorias,
      VipNivelRepository niveis, PasseTemporadaRepository temporadas,
      PasseRecompensaNivelRepository recompensas, RecompensaOpcaoRepository opcoes) {
    this.produtos = produtos; this.categorias = categorias; this.niveis = niveis;
    this.temporadas = temporadas; this.recompensas = recompensas; this.opcoes = opcoes;
  }

  @Transactional
  public void preparar() {
    var camisa = produto("DEMO-CAMISA-M", "Camisa LEVEL · tamanho M · demonstração", Produto.Tipo.FISICO, "Moda LEVEL");
    var mochila = produto("DEMO-MOCHILA", "Mochila LEVEL · demonstração", Produto.Tipo.FISICO, "Acessórios LEVEL");
    var garrafa = produto("DEMO-GARRAFA", "Garrafa térmica LEVEL · demonstração", Produto.Tipo.FISICO, "Acessórios LEVEL");
    var headset = produto("DEMO-HEADSET", "Headset LEVEL · demonstração", Produto.Tipo.FISICO, "Acessórios LEVEL");
    var caixa = produto("DEMO-CAIXA-SOM", "Caixa de som LEVEL · demonstração", Produto.Tipo.FISICO, "Acessórios LEVEL");
    var relogio = produto("DEMO-RELOGIO", "Relógio LEVEL · demonstração", Produto.Tipo.FISICO, "Acessórios LEVEL");
    var pack = produto("DEMO-WALLPAPER", "Pack digital LEVEL · demonstração", Produto.Tipo.DIGITAL, "Digitais LEVEL");
    if(!digitalConfigs.existsById(pack.getId())) digitais.arquivo(pack.getId(),"leia-me-level-demo.txt",
        "LEVEL Commerce — arquivo demonstrativo. Nenhum conteúdo comercial incluído.".getBytes(java.nio.charset.StandardCharsets.UTF_8));
    var licenca=produto("DEMO-LICENCA", "Código LEVEL · demonstração", Produto.Tipo.DIGITAL,"Digitais LEVEL");
    if(!digitalConfigs.existsById(licenca.getId())) {
      licenca.setEstoque(0);
      digitais.importarCodigos(licenca.getId(),"DEMO-SEM-VALOR-001\nDEMO-SEM-VALOR-002\nDEMO-SEM-VALOR-003", "demo");
    }
    if (produtos.findBySku("DEMO-CATALOGO-P").isEmpty()) {
      var principal = produto("DEMO-CATALOGO-P", "Camiseta LEVEL Essential · demo", Produto.Tipo.FISICO, "Moda LEVEL");
      principal.setTamanho("P"); principal.setCor("Preto"); principal.setPesoKg(new BigDecimal("0.250"));
      principal.setImagemUrl("/app/demo/produto-camiseta.svg"); principal.setGaleria("/app/demo/produto-camiseta-verde.svg");
      principal.setXpExtra(5000); principal.setXpExtraInicio(java.time.LocalDateTime.now().minusDays(1)); principal.setXpExtraFim(java.time.LocalDateTime.now().plusDays(30));
      produtos.saveAndFlush(principal);
      var variacao = produto("DEMO-CATALOGO-M", principal.getNome(), Produto.Tipo.FISICO, "Moda LEVEL");
      variacao.setProdutoPrincipalId(principal.getId()); variacao.setTamanho("M"); variacao.setCor("Verde"); variacao.setPreco(new BigDecimal("59.90"));
      variacao.setImagemUrl("/app/demo/produto-camiseta-verde.svg"); produtos.save(variacao);
    }
    escadaDemo(camisa, mochila);
    var mes = YearMonth.now();
    var temporada = temporadas.findByAnoAndMes(mes.getYear(), mes.getMonthValue()).orElseThrow();
    if (temporada.isGerenciada()) return;
    recompensas.findByTemporadaIdOrderByNivelAsc(temporada.getId()).stream()
        .filter(r -> r.isPremium() && r.getNivel().equals(temporada.getTotalNiveis()))
        .filter(r -> opcoes.findByRecompensaIdOrderByIdAsc(r.getId()).isEmpty())
        .forEach(r -> {
          r.setTitulo("Escolha seu prêmio LEVEL");
          r.setDescricao("Camisa ou mochila de demonstração. Resgate para guardar no Baú.");
          r.setTipoDigital("Fisico");
          for (var produto : java.util.List.of(camisa, mochila)) {
            var opcao = new RecompensaOpcao(); opcao.recompensa = r; opcao.produto = produto;
            opcoes.save(opcao);
          }
        });
    // Lendário também no fim da trilha gratuita (21/12/2026): escolha entre caixa de som e relógio.
    recompensas.findByTemporadaIdOrderByNivelAsc(temporada.getId()).stream()
        .filter(r -> !r.isPremium() && r.getNivel().equals(temporada.getTotalNiveis()))
        .filter(r -> opcoes.findByRecompensaIdOrderByIdAsc(r.getId()).isEmpty())
        .forEach(r -> {
          r.setTitulo("Escolha seu prêmio grátis");
          r.setDescricao("Caixa de som ou relógio de demonstração. Resgate para guardar no Baú.");
          r.setTipoDigital("Fisico");
          for (var produto : java.util.List.of(caixa, relogio)) {
            var opcao = new RecompensaOpcao(); opcao.recompensa = r; opcao.produto = produto;
            opcoes.save(opcao);
          }
        });
    // Lendários físicos de exemplo nos níveis 1 (garantido ao comprar o Premium) e 15 da trilha Premium.
    recompensas.findByTemporadaIdOrderByNivelAsc(temporada.getId()).stream()
        .filter(r -> r.isPremium() && (r.getNivel() == 1 || r.getNivel() == 15))
        .filter(r -> opcoes.findByRecompensaIdOrderByIdAsc(r.getId()).isEmpty())
        .forEach(r -> {
          var produto = r.getNivel() == 1 ? garrafa : headset;
          r.setTitulo(r.getNivel() == 1 ? "Garrafa térmica LEVEL" : "Headset LEVEL");
          r.setDescricao("Prêmio físico de demonstração. Resgate para guardar no Baú.");
          r.setTipoDigital("Fisico");
          var opcao = new RecompensaOpcao(); opcao.recompensa = r; opcao.produto = produto;
          opcoes.save(opcao);
        });
  }

  private Produto produto(String sku, String nome, Produto.Tipo tipo, String categoria) {
    return produtos.findBySku(sku).orElseGet(() -> {
      var c = categorias.findByNomeIgnoreCase(categoria).orElseGet(() -> {
        var nova = new Categoria(); nova.setNome(categoria); nova.setDescricao("Catálogo demonstrativo.");
        return categorias.save(nova);
      });
      var p = new Produto(); p.setSku(sku); p.setNome(nome); p.setTipo(tipo); p.setCategoria(c);
      p.setDescricaoCurta("Produto demonstrativo para testar a operação LEVEL.");
      p.setDescricao("Exemplo de desenvolvimento. Configure fornecedor, conteúdo e condições antes de vender.");
      p.setPreco(new BigDecimal("49.90")); p.setEstoque(100);
      p.setImagemUrl(com.paulo.ecommerce.config.ImagensDemo.de(sku));
      return produtos.save(p);
    });
  }

  private VipNivel nivel(String nome, long pontos, String premio, Produto produto) {
    var n = new VipNivel(); n.nome = nome; n.pontos = pontos; n.premio = premio; n.produto = produto;
    return niveis.save(n);
  }

  /** VIP 1 a 15 de exemplo (valores de demonstração): completa os números que faltam e põe os selos combinados. */
  private static final Object[][] ESCADA = {
      {1, "Bronze", 10_000L, "Selo Bronze LEVEL", null}, {2, "Prata", 50_000L, "Selo Prata LEVEL", null},
      {3, "Ouro", 150_000L, "Camisa LEVEL · demonstração", "OURO"}, {4, "Platina", 250_000L, "Emblema Platina", null},
      {5, "Cobalto", 400_000L, "Emblema Cobalto", null}, {6, "Titânio", 600_000L, "Emblema Titânio", null},
      {7, "Diamante", 850_000L, "Selo Diamante", "DIAMANTE"}, {8, "Safira", 1_100_000L, "Emblema Safira", null},
      {9, "Ônix", 1_400_000L, "Emblema Ônix", null}, {10, "Esmeralda", 1_800_000L, "Mochila LEVEL · demonstração", "ESMERALDA"},
      {11, "Âmbar", 2_300_000L, "Emblema Âmbar", null}, {12, "Obsidiana", 2_900_000L, "Emblema Obsidiana", null},
      {13, "Quasar", 3_600_000L, "Emblema Quasar", null}, {14, "Nebulosa", 4_500_000L, "Emblema Nebulosa", null},
      {15, "Rubi", 6_000_000L, "Selo Rubi", "RUBI"}};

  private void escadaDemo(Produto camisa, Produto mochila) {
    var existentes = niveis.findAll();
    for (var linha : ESCADA) {
      int numero = (Integer) linha[0];
      var nivel = existentes.stream().filter(n -> Integer.valueOf(numero).equals(n.numero)).findFirst()
          .orElseGet(() -> {
            var novo = nivel((String) linha[1], (Long) linha[2], (String) linha[3], numero == 3 ? camisa : numero == 10 ? mochila : null);
            novo.numero = numero;
            return novo;
          });
      if (nivel.selo == null && linha[4] != null) nivel.selo = (String) linha[4];
    }
    if (beneficios.count() == 0) {
      beneficio("Pontos VIP em toda compra", "Cada real em produtos vira pontos.", 0, 0);
      beneficio("Missões e eventos da loja", "XP e pontos extras participando.", 0, 1);
      beneficio("Cupom de aniversário", "Um cupom no mês do seu aniversário.", 2, 0);
      beneficio("Frete grátis uma vez por mês", "Em um pedido por mês.", 4, 0);
      beneficio("Acesso antecipado a lançamentos", "Compre antes da abertura geral.", 6, 0);
      beneficio("Atendimento prioritário", "Sua conversa entra na frente da fila.", 8, 0);
      beneficio("Cupom mensal de 10%", "Um cupom pessoal por mês.", 11, 0);
      beneficio("Presente de fim de ano", "Um presente exclusivo em dezembro.", 13, 0);
    }
  }

  private void beneficio(String nome, String descricao, int vipMinimo, int ordem) {
    var b = new VipBeneficio(); b.nome = nome; b.descricao = descricao; b.vipMinimo = vipMinimo; b.ordem = ordem;
    beneficios.save(b);
  }
}
