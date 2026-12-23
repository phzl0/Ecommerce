package com.paulo.ecommerce.model;

import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;

@Entity
@Table(name = "produtos")
public class Produto extends BaseEntity{

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank
    @Column(nullable = false)
    private String nome;

    @Size(max = 40)
    @Column(length = 40, unique = true)
    private String sku;

    @Size(max = 80)
    @Column(length = 80)
    private String marca;

    @Size(max = 180)
    @Column(length = 180)
    private String descricaoCurta;

    @Column(columnDefinition = "TEXT")
    private String descricao;

    @NotNull
    @DecimalMin("0.01")
    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal preco;

    @Min(0)
    @Column(nullable = false)
    private Integer estoque = 0;

    @Min(0) @Column(nullable=false) private Integer estoqueMinimo = 5;
    public Integer getEstoqueMinimo() { return estoqueMinimo; }
    public void setEstoqueMinimo(Integer valor) { estoqueMinimo = valor; }
    private String imagemUrl;

    private boolean ativo = true;

    private boolean destaque = false;

    @ManyToOne
    @JoinColumn(name = "categoria_id")
    private Categoria categoria;

    public enum Tipo { FISICO, DIGITAL }
    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Tipo tipo = Tipo.FISICO;
    public Tipo getTipo() { return tipo; }
    public void setTipo(Tipo tipo) { this.tipo = tipo; }

    public enum Publicacao { RASCUNHO, PUBLICADO, DESATIVADO }
    /** Quem despacha (marketplace): a LEVEL, com o estoque guardado nela, ou o próprio vendedor. */
    public enum Envio { LEVEL, VENDEDOR }
    /** Vendedor terceiro do marketplace; vazio = produto da própria LEVEL. */
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "vendedor_id") private Vendedor vendedor;
    @Enumerated(EnumType.STRING) @Column(name = "envio_por", nullable = false, length = 10) private Envio envioPor = Envio.LEVEL;
    public Vendedor getVendedor() { return vendedor; }
    public void setVendedor(Vendedor vendedor) { this.vendedor = vendedor; }
    public Envio getEnvioPor() { return envioPor; }
    public void setEnvioPor(Envio envioPor) { this.envioPor = envioPor == null ? Envio.LEVEL : envioPor; }
    public boolean deTerceiro() { return vendedor != null; }
    @Enumerated(EnumType.STRING) @Column(nullable=false,length=20)
    private Publicacao publicacao = Publicacao.PUBLICADO;
    private Long produtoPrincipalId;
    @Size(max=40) @Column(length=40) private String tamanho;
    @Size(max=40) @Column(length=40) private String cor;
    @Size(max=80) @Column(length=80) private String modelo;
    @Column(columnDefinition="TEXT") private String galeria;
    @DecimalMin("0.001") @DecimalMax("1000") @Column(precision=10,scale=3) private BigDecimal pesoKg;
    @DecimalMin("0.1") @DecimalMax("1000") @Column(precision=10,scale=2) private BigDecimal comprimentoCm;
    @DecimalMin("0.1") @DecimalMax("1000") @Column(precision=10,scale=2) private BigDecimal larguraCm;
    @DecimalMin("0.1") @DecimalMax("1000") @Column(precision=10,scale=2) private BigDecimal alturaCm;
    @Min(0) @Max(1000000) @Column(nullable=false) private int xpExtra;
    /** Raridade do produto digital nos cards do passe (lendario, epico, raro, comum); vazio = automática. */
    @Size(max=10) @Column(length=10) private String raridade;
    /** Produto digital: mostra a etiqueta de raridade em cima do card. Físico sempre mostra. */
    @Column(nullable=false) private boolean raridadeEtiqueta;
    @org.springframework.format.annotation.DateTimeFormat(pattern="yyyy-MM-dd'T'HH:mm") private java.time.LocalDateTime xpExtraInicio;
    @org.springframework.format.annotation.DateTimeFormat(pattern="yyyy-MM-dd'T'HH:mm") private java.time.LocalDateTime xpExtraFim;
    /** Uma característica por linha, no formato "Nome: valor". */
    @Column(columnDefinition="TEXT") private String fichaTecnica;
    /** Garantia do fabricante em meses; vazio = só a garantia legal. Variação sem valor usa a do produto principal. */
    @Min(0) @Max(120) @Column(name="garantia_meses") private Integer garantiaMeses;
    /** Visualizador 3D (V51): fotos por ângulo, sem a traseira. Sem setter de propósito: só o admin, por {@link #definirAngulo}. */
    @Column(nullable=false) private boolean visualizavel;
    @Column(name="foto_frente") private String fotoFrente;
    @Column(name="foto_esquerda") private String fotoEsquerda;
    @Column(name="foto_direita") private String fotoDireita;
    @Column(name="foto_cima") private String fotoCima;
    @Column(name="foto_baixo") private String fotoBaixo;
    /** Compre junto: até dois produtos principais sugeridos e o desconto (%) sobre eles quando comprados com este. */
    @Column(name="compre_junto_1_id") private Long compreJunto1Id;
    @Column(name="compre_junto_2_id") private Long compreJunto2Id;
    @Min(1) @Max(50) @Column(name="compre_junto_desconto") private Integer compreJuntoDesconto;
    public Long getCompreJunto1Id(){return compreJunto1Id;} public void setCompreJunto1Id(Long v){compreJunto1Id=v;}
    public Long getCompreJunto2Id(){return compreJunto2Id;} public void setCompreJunto2Id(Long v){compreJunto2Id=v;}
    public Integer getCompreJuntoDesconto(){return compreJuntoDesconto;} public void setCompreJuntoDesconto(Integer v){compreJuntoDesconto=v;}
    public Long raizId(){return produtoPrincipalId==null?id:produtoPrincipalId;}
    public Integer getGarantiaMeses(){return garantiaMeses;} public void setGarantiaMeses(Integer v){garantiaMeses=v;}
    public String getFichaTecnica(){return fichaTecnica;} public void setFichaTecnica(String v){fichaTecnica=v;}
    /** Preço só para pagamento com Pix. */
    @DecimalMin("0.01") @Column(precision=10,scale=2) private BigDecimal precoPromocional;
    @org.springframework.format.annotation.DateTimeFormat(pattern="yyyy-MM-dd'T'HH:mm") private java.time.LocalDateTime promocaoInicio;
    @org.springframework.format.annotation.DateTimeFormat(pattern="yyyy-MM-dd'T'HH:mm") private java.time.LocalDateTime promocaoFim;
    /** Custo interno: usado só para proteger a margem; nunca sai nas APIs da loja. */
    @DecimalMin("0.01") @Column(precision=10,scale=2) private BigDecimal custo;
    public BigDecimal getPrecoPromocional(){return precoPromocional;} public void setPrecoPromocional(BigDecimal v){precoPromocional=v;}
    public java.time.LocalDateTime getPromocaoInicio(){return promocaoInicio;} public void setPromocaoInicio(java.time.LocalDateTime v){promocaoInicio=v;}
    public java.time.LocalDateTime getPromocaoFim(){return promocaoFim;} public void setPromocaoFim(java.time.LocalDateTime v){promocaoFim=v;}
    public BigDecimal getCusto(){return custo;} public void setCusto(BigDecimal v){custo=v;}
    /** Preço no Pix vigente agora, ou null. Sem início ou fim, vale sem limite daquele lado. */
    public BigDecimal precoPix(){var agora=java.time.LocalDateTime.now();return precoPromocional!=null&&(promocaoInicio==null||!agora.isBefore(promocaoInicio))&&(promocaoFim==null||agora.isBefore(promocaoFim))?precoPromocional:null;}
    /** Preço unitário cobrado nesta forma de pagamento. */
    public BigDecimal precoPara(boolean pix){var especial=pix?precoPix():null;return especial==null?preco:especial;}
    public Publicacao getPublicacao(){return publicacao;}
    public void setPublicacao(Publicacao v){publicacao=v;}
    public Long getProdutoPrincipalId(){return produtoPrincipalId;}
    public void setProdutoPrincipalId(Long v){produtoPrincipalId=v;}
    public String getTamanho(){return tamanho;} public void setTamanho(String v){tamanho=v;}
    public String getCor(){return cor;} public void setCor(String v){cor=v;}
    public String getModelo(){return modelo;} public void setModelo(String v){modelo=v;}
    public String getGaleria(){return galeria;} public void setGaleria(String v){galeria=v;}
    public BigDecimal getPesoKg(){return pesoKg;} public void setPesoKg(BigDecimal v){pesoKg=v;}
    public BigDecimal getComprimentoCm(){return comprimentoCm;} public void setComprimentoCm(BigDecimal v){comprimentoCm=v;}
    public BigDecimal getLarguraCm(){return larguraCm;} public void setLarguraCm(BigDecimal v){larguraCm=v;}
    public BigDecimal getAlturaCm(){return alturaCm;} public void setAlturaCm(BigDecimal v){alturaCm=v;}
    public int getXpExtra(){return xpExtra;} public void setXpExtra(int v){xpExtra=v;}
    public java.time.LocalDateTime getXpExtraInicio(){return xpExtraInicio;} public void setXpExtraInicio(java.time.LocalDateTime v){xpExtraInicio=v;}
    public java.time.LocalDateTime getXpExtraFim(){return xpExtraFim;} public void setXpExtraFim(java.time.LocalDateTime v){xpExtraFim=v;}
    public String getRaridade(){return raridade;}
    public void setRaridade(String valor){raridade=valor==null||valor.isBlank()?null:valor.strip();}
    public boolean isRaridadeEtiqueta(){return raridadeEtiqueta;}
    public void setRaridadeEtiqueta(boolean valor){raridadeEtiqueta=valor;}
    public int xpExtraAtual(){var agora=java.time.LocalDateTime.now();return xpExtra>0&&xpExtraInicio!=null&&xpExtraFim!=null&&!agora.isBefore(xpExtraInicio)&&agora.isBefore(xpExtraFim)?xpExtra:0;}
    public boolean publicado(){return ativo&&publicacao==Publicacao.PUBLICADO;}
    public String opcao(){return java.util.stream.Stream.of(tamanho,cor,modelo).filter(v->v!=null&&!v.isBlank()).collect(java.util.stream.Collectors.joining(" · "));}
    public String nomeCompra(){return nome+(opcao().isBlank()?"":" · "+opcao());}
    public java.util.List<String> imagens(){var imagens=new java.util.LinkedHashSet<String>();if(imagemUrl!=null&&!imagemUrl.isBlank())imagens.add(imagemUrl);if(galeria!=null)galeria.lines().filter(v->!v.isBlank()).forEach(imagens::add);return java.util.List.copyOf(imagens);}

    /** Ângulos aceitos pelo visualizador, na ordem em que aparecem. */
    public static final java.util.List<String> ANGULOS=java.util.List.of("frente","esquerda","direita","cima","baixo");
    /** Fotos de ângulo já enviadas (só as que existem), na ordem de {@link #ANGULOS}. */
    public java.util.Map<String,String> angulos(){var m=new java.util.LinkedHashMap<String,String>();
      for(var a:ANGULOS){var u=angulo(a);if(u!=null&&!u.isBlank())m.put(a,u);}return m;}
    public String angulo(String a){return switch(a){case "frente"->fotoFrente;case "esquerda"->fotoEsquerda;case "direita"->fotoDireita;
      case "cima"->fotoCima;case "baixo"->fotoBaixo;default->throw new IllegalArgumentException("Ângulo inválido.");};}
    public void definirAngulo(String a,String url){switch(a){case "frente"->fotoFrente=url;case "esquerda"->fotoEsquerda=url;
      case "direita"->fotoDireita=url;case "cima"->fotoCima=url;case "baixo"->fotoBaixo=url;default->throw new IllegalArgumentException("Ângulo inválido.");}
      if(fotoFrente==null)visualizavel=false;}
    public boolean isVisualizavel(){return visualizavel;}
    /** Liga o visualizador; exige a foto de frente. */
    public void ligarVisualizador(boolean ligar){if(ligar&&(fotoFrente==null||fotoFrente.isBlank()))
      throw new IllegalArgumentException("Envie ao menos a foto de frente antes de ligar o visualizador.");visualizavel=ligar;}
    /** Fotos que a loja usa no visualizador; vazio quando ele está desligado. */
    public java.util.Map<String,String> visualizador(){return visualizavel?angulos():java.util.Map.of();}

    // Getters e Setters
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getNome() { return nome; }
    public void setNome(String nome) { this.nome = nome; }
    public String getSku() { return sku; }
    public void setSku(String sku) { this.sku = sku; }
    public String getMarca() { return marca; }
    public void setMarca(String marca) { this.marca = marca; }
    public String getDescricaoCurta() { return descricaoCurta; }
    public void setDescricaoCurta(String descricaoCurta) { this.descricaoCurta = descricaoCurta; }
    public String getDescricao() { return descricao; }
    public void setDescricao(String descricao) { this.descricao = descricao; }
    public BigDecimal getPreco() { return preco; }
    public void setPreco(BigDecimal preco) { this.preco = preco; }
    public Integer getEstoque() { return estoque; }
    public void setEstoque(Integer estoque) { this.estoque = estoque; }
    public String getImagemUrl() { return imagemUrl; }
    public void setImagemUrl(String imagemUrl) { this.imagemUrl = imagemUrl; }
    public boolean isAtivo() { return ativo; }
    public void setAtivo(boolean ativo) { this.ativo = ativo; }
    public boolean isDestaque() { return destaque; }
    public void setDestaque(boolean destaque) { this.destaque = destaque; }
    public Categoria getCategoria() { return categoria; }
    public void setCategoria(Categoria categoria) { this.categoria = categoria; }
}
