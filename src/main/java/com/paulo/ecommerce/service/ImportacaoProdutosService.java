package com.paulo.ecommerce.service;

import com.paulo.ecommerce.model.Categoria;
import com.paulo.ecommerce.model.Produto;
import com.paulo.ecommerce.repository.CategoriaRepository;
import com.paulo.ecommerce.repository.ProdutoRepository;
import com.paulo.ecommerce.service.planilha.Planilha;
import java.io.Serializable;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Importa produtos por planilha. Cada linha passa pelo mesmo cadastro do admin (mesmas validações) e
 * roda na sua própria transação: a prévia executa tudo e desfaz, a importação grava só as linhas sem
 * erro. SKU existente atualiza os campos preenchidos; SKU novo cria o produto como rascunho, salvo
 * "publicar = sim". Mudança de estoque vira um ajuste com motivo no histórico.
 */
@Service
public class ImportacaoProdutosService {

  public static final List<String> COLUNAS = List.of("sku", "nome", "categoria", "tipo", "preco", "custo", "estoque",
      "marca", "descricao_curta", "descricao", "peso_kg", "comprimento_cm", "largura_cm", "altura_cm",
      "garantia_meses", "publicar");
  private static final List<String> CABECALHO = List.of("SKU", "Nome", "Categoria", "Tipo", "Preço", "Custo", "Estoque",
      "Marca", "Descrição curta", "Descrição", "Peso kg", "Comprimento cm", "Largura cm", "Altura cm",
      "Garantia meses", "Publicar");

  public record Resultado(int linha, String sku, String acao, String detalhe, String erro) implements Serializable {}

  public record Relatorio(List<Resultado> linhas, boolean gravado) implements Serializable {
    public long novos() { return linhas.stream().filter(r -> r.erro() == null && "Novo".equals(r.acao())).count(); }
    public long atualizados() { return linhas.stream().filter(r -> r.erro() == null && "Atualizar".equals(r.acao())).count(); }
    public long iguais() { return linhas.stream().filter(r -> r.erro() == null && "Sem mudança".equals(r.acao())).count(); }
    public long erros() { return linhas.stream().filter(r -> r.erro() != null).count(); }
    public long validos() { return linhas.size() - erros(); }
  }

  private final ProdutoRepository produtos;
  private final ProdutoService catalogo;
  private final CategoriaRepository categorias; // direto no banco: a lista do CategoriaService fica em cache
  private final EstoqueService estoque;
  private final TransactionTemplate transacao;

  public ImportacaoProdutosService(ProdutoRepository produtos, ProdutoService catalogo, CategoriaRepository categorias,
      EstoqueService estoque, PlatformTransactionManager transacoes) {
    this.produtos = produtos;
    this.catalogo = catalogo;
    this.categorias = categorias;
    this.estoque = estoque;
    this.transacao = new TransactionTemplate(transacoes);
    this.transacao.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
  }

  /** Confere o cabeçalho: sem SKU não dá para importar; colunas desconhecidas são avisadas. */
  public List<String> colunasIgnoradas(List<Planilha.Linha> linhas) {
    if (linhas.isEmpty()) throw new IllegalArgumentException("A planilha não tem nenhum produto.");
    var colunas = linhas.get(0).valores().keySet();
    if (!colunas.contains("sku")) throw new IllegalArgumentException("A planilha precisa da coluna SKU. Baixe o modelo para ver as colunas.");
    return colunas.stream().filter(c -> !COLUNAS.contains(c)).toList();
  }

  public Relatorio processar(List<Planilha.Linha> linhas, boolean gravar, String autor) {
    colunasIgnoradas(linhas);
    var vistos = new HashSet<String>();
    var resultados = new ArrayList<Resultado>();
    for (var linha : linhas) {
      String sku = linha.get("sku") == null ? null : linha.get("sku").toUpperCase(Locale.ROOT);
      if (sku == null) { resultados.add(new Resultado(linha.numero(), "", "", "", "Informe o SKU.")); continue; }
      if (!vistos.add(sku)) { resultados.add(new Resultado(linha.numero(), sku, "", "", "SKU repetido na planilha.")); continue; }
      try {
        resultados.add(transacao.execute(status -> {
          var r = aplicar(linha, sku, autor);
          if (!gravar) status.setRollbackOnly();
          return r;
        }));
      } catch (RuntimeException erro) {
        resultados.add(new Resultado(linha.numero(), sku, "", "", mensagem(erro)));
      }
    }
    return new Relatorio(resultados, gravar);
  }

  private Resultado aplicar(Planilha.Linha l, String sku, String autor) {
    var existente = produtos.findBySkuIgnoreCase(sku);
    Produto p = existente.map(ImportacaoProdutosService::copia).orElseGet(Produto::new);
    var antes = existente.map(ImportacaoProdutosService::resumo).orElse(null);
    if (existente.isEmpty()) {
      p.setSku(sku);
      p.setPublicacao(Produto.Publicacao.RASCUNHO);
      if (l.get("nome") == null || l.get("preco") == null) throw new IllegalArgumentException("Produto novo precisa de nome e preço.");
    }
    if (l.get("nome") != null) p.setNome(l.get("nome"));
    if (l.get("marca") != null) p.setMarca(l.get("marca"));
    if (l.get("descricao_curta") != null) p.setDescricaoCurta(l.get("descricao_curta"));
    if (l.get("descricao") != null) p.setDescricao(l.get("descricao"));
    if (l.get("categoria") != null) p.setCategoria(categoria(l.get("categoria")));
    if (l.get("tipo") != null) {
      Produto.Tipo tipo = tipo(l.get("tipo"));
      if (existente.isPresent() && tipo != p.getTipo())
        throw new IllegalArgumentException("Não dá para mudar o tipo de um SKU existente. Crie um SKU novo.");
      p.setTipo(tipo);
    }
    if (l.get("preco") != null) p.setPreco(dinheiro(l, "preco"));
    if (l.get("custo") != null) p.setCusto(dinheiro(l, "custo"));
    if (l.get("peso_kg") != null) p.setPesoKg(numero(l, "peso_kg"));
    if (l.get("comprimento_cm") != null) p.setComprimentoCm(numero(l, "comprimento_cm"));
    if (l.get("largura_cm") != null) p.setLarguraCm(numero(l, "largura_cm"));
    if (l.get("altura_cm") != null) p.setAlturaCm(numero(l, "altura_cm"));
    if (l.get("garantia_meses") != null) p.setGarantiaMeses(inteiro(l, "garantia_meses"));
    if (l.get("publicar") != null)
      p.setPublicacao(sim(l.get("publicar")) ? Produto.Publicacao.PUBLICADO
          : existente.isPresent() && p.getPublicacao() == Produto.Publicacao.RASCUNHO ? Produto.Publicacao.RASCUNHO
          : existente.isPresent() ? Produto.Publicacao.DESATIVADO : Produto.Publicacao.RASCUNHO);
    Integer novoEstoque = l.get("estoque") == null ? null : inteiro(l, "estoque");
    if (novoEstoque != null && novoEstoque < 0) throw new IllegalArgumentException("Estoque não pode ser negativo.");
    if (existente.isEmpty()) {
      p.setEstoque(novoEstoque == null ? 0 : novoEstoque);
      var novo = catalogo.salvarCadastro(p, null);
      return new Resultado(l.numero(), sku, "Novo", resumo(novo), null);
    }
    var salvo = catalogo.salvarCadastro(p, p.getEstoque());
    if (novoEstoque != null && novoEstoque != salvo.getEstoque())
      estoque.ajustar(salvo.getId(), novoEstoque - salvo.getEstoque(), salvo.getEstoqueMinimo(), "Importação de planilha", autor);
    var depois = resumo(produtos.findById(salvo.getId()).orElseThrow());
    return Objects.equals(antes, depois) ? new Resultado(l.numero(), sku, "Sem mudança", "", null)
        : new Resultado(l.numero(), sku, "Atualizar", antes + " → " + depois, null);
  }

  /** Cópia solta do cadastro: o ProdutoService compara e grava no produto bloqueado. */
  private static Produto copia(Produto o) {
    var p = new Produto();
    p.setId(o.getId()); p.setProdutoPrincipalId(o.getProdutoPrincipalId());
    p.setNome(o.getNome()); p.setSku(o.getSku()); p.setMarca(o.getMarca()); p.setTipo(o.getTipo());
    p.setCategoria(o.getCategoria()); p.setPreco(o.getPreco()); p.setEstoque(o.getEstoque());
    p.setFichaTecnica(o.getFichaTecnica()); p.setGarantiaMeses(o.getGarantiaMeses()); p.setCusto(o.getCusto());
    p.setPrecoPromocional(o.getPrecoPromocional()); p.setPromocaoInicio(o.getPromocaoInicio()); p.setPromocaoFim(o.getPromocaoFim());
    p.setDescricaoCurta(o.getDescricaoCurta()); p.setDescricao(o.getDescricao()); p.setDestaque(o.isDestaque());
    p.setPublicacao(o.getPublicacao()); p.setCor(o.getCor()); p.setTamanho(o.getTamanho()); p.setModelo(o.getModelo());
    p.setPesoKg(o.getPesoKg()); p.setComprimentoCm(o.getComprimentoCm()); p.setLarguraCm(o.getLarguraCm()); p.setAlturaCm(o.getAlturaCm());
    p.setXpExtra(o.getXpExtra()); p.setXpExtraInicio(o.getXpExtraInicio()); p.setXpExtraFim(o.getXpExtraFim());
    return p;
  }

  private static String resumo(Produto p) {
    return "R$ " + p.getPreco().toPlainString().replace('.', ',') + " · estoque " + p.getEstoque() + " · "
        + switch (p.getPublicacao()) { case PUBLICADO -> "publicado"; case RASCUNHO -> "rascunho"; case DESATIVADO -> "desativado"; }
        + (Objects.equals(p.getNome(), null) ? "" : " · " + p.getNome())
        + (p.getCategoria() == null ? "" : " · " + p.getCategoria().getNome());
  }

  private Categoria categoria(String nome) {
    String alvo = Planilha.coluna(nome);
    return categorias.findAll().stream().filter(c -> Planilha.coluna(c.getNome()).equals(alvo)).findFirst()
        .orElseThrow(() -> new IllegalArgumentException("A categoria \"" + nome + "\" não existe. Crie em Admin → Categorias."));
  }

  private static Produto.Tipo tipo(String texto) {
    return switch (Planilha.coluna(texto)) {
      case "fisico" -> Produto.Tipo.FISICO;
      case "digital" -> Produto.Tipo.DIGITAL;
      default -> throw new IllegalArgumentException("Tipo deve ser Físico ou Digital.");
    };
  }

  private static boolean sim(String texto) {
    return switch (Planilha.coluna(texto)) {
      case "sim", "s", "1", "true", "verdadeiro", "publicado" -> true;
      case "nao", "n", "0", "false", "falso", "rascunho", "desativado" -> false;
      default -> throw new IllegalArgumentException("Publicar deve ser Sim ou Não.");
    };
  }

  private static BigDecimal dinheiro(Planilha.Linha l, String coluna) {
    BigDecimal v = numero(l, coluna);
    if (v.scale() > 2 && v.stripTrailingZeros().scale() > 2)
      throw new IllegalArgumentException(coluna + ": use no máximo 2 casas decimais (ex.: 199,90).");
    return v.setScale(2, java.math.RoundingMode.UNNECESSARY);
  }

  private static BigDecimal numero(Planilha.Linha l, String coluna) {
    try {
      return Planilha.numero(l.get(coluna));
    } catch (IllegalArgumentException e) {
      throw new IllegalArgumentException(coluna.replace('_', ' ') + ": " + e.getMessage());
    }
  }

  private static Integer inteiro(Planilha.Linha l, String coluna) {
    BigDecimal v = numero(l, coluna);
    try {
      return v.stripTrailingZeros().intValueExact();
    } catch (ArithmeticException e) {
      throw new IllegalArgumentException(coluna.replace('_', ' ') + ": use um número inteiro.");
    }
  }

  private static String mensagem(RuntimeException erro) {
    Throwable causa = erro;
    while (causa.getCause() != null && !(causa instanceof IllegalArgumentException || causa instanceof IllegalStateException)) causa = causa.getCause();
    if (causa instanceof IllegalArgumentException || causa instanceof IllegalStateException) return causa.getMessage();
    if (causa instanceof jakarta.validation.ConstraintViolationException v)
      return v.getConstraintViolations().stream().map(c -> c.getPropertyPath() + ": " + c.getMessage()).findFirst().orElse("Dados inválidos.");
    if (erro instanceof org.springframework.dao.DataIntegrityViolationException) return "Dados inválidos ou SKU em uso.";
    return "Não foi possível salvar esta linha.";
  }

  // ── Modelo e exportação ──────────────────────────────────────────────────

  public List<String> cabecalho() { return CABECALHO; }

  public List<List<String>> exemplo() {
    return List.of(List.of("MOUSE-EXEMPLO-01", "Mouse gamer de exemplo", nomeCategoria(), "Físico", "199,90", "120,00", "10",
        "Marca", "Mouse com 6 botões", "Descrição completa do produto.", "0,2", "15", "10", "5", "12", "Não"));
  }

  private String nomeCategoria() {
    return categorias.findAll().stream().findFirst().map(Categoria::getNome).orElse("");
  }

  public List<List<String>> exportar() {
    var linhas = new ArrayList<List<String>>();
    for (Produto p : produtos.findAll(org.springframework.data.domain.Sort.by("id"))) {
      if (p.getSku() != null && p.getSku().startsWith("PASSE-")) continue;
      linhas.add(java.util.Arrays.asList(p.getSku(), p.getNome(), p.getCategoria() == null ? "" : p.getCategoria().getNome(),
          p.getTipo() == Produto.Tipo.DIGITAL ? "Digital" : "Físico", br(p.getPreco()), br(p.getCusto()),
          String.valueOf(p.getEstoque()), texto(p.getMarca()), texto(p.getDescricaoCurta()), texto(p.getDescricao()),
          br(p.getPesoKg()), br(p.getComprimentoCm()), br(p.getLarguraCm()), br(p.getAlturaCm()),
          p.getGarantiaMeses() == null ? "" : String.valueOf(p.getGarantiaMeses()),
          p.getPublicacao() == Produto.Publicacao.PUBLICADO ? "Sim" : "Não"));
    }
    return linhas;
  }

  private static String br(BigDecimal v) { return v == null ? "" : v.toPlainString().replace('.', ','); }
  private static String texto(String v) { return v == null ? "" : v; }
}
