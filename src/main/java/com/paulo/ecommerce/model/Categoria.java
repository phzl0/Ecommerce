package com.paulo.ecommerce.model;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import java.util.List;

@Entity
@Table(name = "categorias")
public class Categoria extends BaseEntity  {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank
    @Column(nullable = false, unique = true)
    private String nome;

    private String descricao;

    /** Comissão da LEVEL sobre a venda de vendedor terceiro nesta categoria (marketplace; exemplo: 12%). */
    @jakarta.validation.constraints.DecimalMin("0.00") @jakarta.validation.constraints.DecimalMax("50.00")
    @Column(name = "comissao_percentual", nullable = false, precision = 5, scale = 2)
    private java.math.BigDecimal comissaoPercentual = new java.math.BigDecimal("12.00");

    @OneToMany(mappedBy = "categoria")
    private List<Produto> produtos;

    // Getters e Setters
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getNome() { return nome; }
    public void setNome(String nome) { this.nome = nome; }
    public String getDescricao() { return descricao; }
    public void setDescricao(String descricao) { this.descricao = descricao; }
    public java.math.BigDecimal getComissaoPercentual() { return comissaoPercentual; }
    public void setComissaoPercentual(java.math.BigDecimal comissaoPercentual) { this.comissaoPercentual = comissaoPercentual; }
    public List<Produto> getProdutos() { return produtos; }
    public void setProdutos(List<Produto> produtos) { this.produtos = produtos; }
}