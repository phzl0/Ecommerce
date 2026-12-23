package com.paulo.ecommerce.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * Vendedor terceiro do marketplace (etapa 1). Preso a uma conta de cliente; só empresa (CNPJ) e só anuncia
 * depois que o dono aprova. CNPJ e dados de recebimento são cifrados; {@code cnpjIndice} é o HMAC usado para
 * impedir dois cadastros com o mesmo CNPJ.
 */
@Entity
@Table(name = "vendedores")
public class Vendedor {

  public enum Status {
    PENDENTE("Em análise"), APROVADO("Aprovado"), RECUSADO("Recusado"), SUSPENSO("Suspenso");
    private final String rotulo;
    Status(String rotulo) { this.rotulo = rotulo; }
    public String getRotulo() { return rotulo; }
  }

  @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;

  @OneToOne(optional = false) @JoinColumn(name = "usuario_id", nullable = false, unique = true)
  private Usuario usuario;

  @Convert(converter = Cifrados.Cnpj.class) @Column(nullable = false) private String cnpj;
  @Column(name = "cnpj_indice", nullable = false, unique = true, length = 64) private String cnpjIndice;
  @Column(name = "razao_social", nullable = false, length = 150) private String razaoSocial;
  @Column(name = "nome_loja", nullable = false, length = 60) private String nomeLoja;
  @Column(nullable = false, unique = true, length = 70) private String slug;
  @Column(length = 500) private String descricao;
  @Column(length = 20) private String telefone;
  @Convert(converter = Cifrados.Recebimento.class) @Column(nullable = false, length = 600) private String recebimento;
  @Enumerated(EnumType.STRING) @Column(nullable = false, length = 12) private Status status = Status.PENDENTE;
  @Column(length = 500) private String motivo;
  @Column(name = "loja_oficial", nullable = false) private boolean lojaOficial;
  @Column(name = "criado_em", nullable = false) private LocalDateTime criadoEm = LocalDateTime.now();
  @Column(name = "decidido_em") private LocalDateTime decididoEm;
  @Column(name = "decidido_por") private String decididoPor;

  public boolean aprovado() { return status == Status.APROVADO; }

  public Long getId() { return id; }
  public Usuario getUsuario() { return usuario; }
  public void setUsuario(Usuario usuario) { this.usuario = usuario; }
  public String getCnpj() { return cnpj; }
  public void setCnpj(String cnpj) { this.cnpj = cnpj; }
  public String getCnpjIndice() { return cnpjIndice; }
  public void setCnpjIndice(String cnpjIndice) { this.cnpjIndice = cnpjIndice; }
  public String getRazaoSocial() { return razaoSocial; }
  public void setRazaoSocial(String razaoSocial) { this.razaoSocial = razaoSocial; }
  public String getNomeLoja() { return nomeLoja; }
  public void setNomeLoja(String nomeLoja) { this.nomeLoja = nomeLoja; }
  public String getSlug() { return slug; }
  public void setSlug(String slug) { this.slug = slug; }
  public String getDescricao() { return descricao; }
  public void setDescricao(String descricao) { this.descricao = descricao; }
  public String getTelefone() { return telefone; }
  public void setTelefone(String telefone) { this.telefone = telefone; }
  public String getRecebimento() { return recebimento; }
  public void setRecebimento(String recebimento) { this.recebimento = recebimento; }
  public Status getStatus() { return status; }
  public void setStatus(Status status) { this.status = status; }
  public String getMotivo() { return motivo; }
  public void setMotivo(String motivo) { this.motivo = motivo; }
  public boolean isLojaOficial() { return lojaOficial; }
  public void setLojaOficial(boolean lojaOficial) { this.lojaOficial = lojaOficial; }
  public LocalDateTime getCriadoEm() { return criadoEm; }
  public LocalDateTime getDecididoEm() { return decididoEm; }
  public void setDecididoEm(LocalDateTime decididoEm) { this.decididoEm = decididoEm; }
  public String getDecididoPor() { return decididoPor; }
  public void setDecididoPor(String decididoPor) { this.decididoPor = decididoPor; }
}
