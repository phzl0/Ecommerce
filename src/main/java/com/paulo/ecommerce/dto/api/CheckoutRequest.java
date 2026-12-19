package com.paulo.ecommerce.dto.api;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;

public class CheckoutRequest {
  /** Campos obrigatórios só quando o pedido tem produto físico. */
  public interface Entrega {}

  /** Guarda o endereço desta compra na conta do cliente. */
  private boolean salvarEndereco;

  public boolean isSalvarEndereco() {
    return salvarEndereco;
  }

  public void setSalvarEndereco(boolean value) {
    salvarEndereco = value;
  }

  @Size(max = 60)
  private String cupom;

  public String getCupom() {
    return cupom;
  }

  public void setCupom(String value) {
    cupom = value;
  }

  @NotBlank
  @Pattern(regexp = "[a-zA-Z0-9-]{16,64}")
  private String idempotencyKey;

  public String getIdempotencyKey() {
    return idempotencyKey;
  }

  public void setIdempotencyKey(String value) {
    idempotencyKey = value;
  }

  @NotBlank(groups = Entrega.class, message = "Informe quem vai receber.")
  @Size(max = 120, message = "Use até 120 caracteres.")
  private String nome;

  @NotBlank(groups = Entrega.class, message = "Informe um telefone para contato.")
  @Size(max = 20, message = "Use até 20 caracteres.")
  private String telefone;

  @NotBlank(groups = Entrega.class, message = "Informe o CEP.")
  @Pattern(regexp = "\\d{5}-?\\d{3}", message = "O CEP tem 8 números.")
  private String cep;

  @NotBlank(groups = Entrega.class, message = "Informe a rua ou avenida.")
  @Size(max = 160, message = "Use até 160 caracteres.")
  private String endereco;

  @NotBlank(groups = Entrega.class, message = "Informe o número.")
  @Size(max = 20, message = "Use até 20 caracteres.")
  private String numero;

  @Size(max = 80, message = "Use até 80 caracteres.")
  private String complemento;

  @NotBlank(groups = Entrega.class, message = "Informe o bairro.")
  @Size(max = 80, message = "Use até 80 caracteres.")
  private String bairro;

  @NotBlank(groups = Entrega.class, message = "Informe a cidade.")
  @Size(max = 80, message = "Use até 80 caracteres.")
  private String cidade;

  @NotBlank(groups = Entrega.class, message = "Informe a UF.")
  @Size(min = 2, max = 2, message = "Use a sigla, como SP.")
  private String estado;

  @NotBlank
  @Pattern(regexp = "pix|cartao")
  private String pagamento;

  @Valid
  @NotEmpty
  @Size(max = 100)
  private List<@NotNull CheckoutItemRequest> itens;

  public String getNome() {
    return nome;
  }

  public void setNome(String nome) {
    this.nome = nome;
  }

  public String getTelefone() {
    return telefone;
  }

  public void setTelefone(String telefone) {
    this.telefone = telefone;
  }

  public String getCep() {
    return cep;
  }

  public void setCep(String cep) {
    this.cep = cep;
  }

  public String getEndereco() {
    return endereco;
  }

  public void setEndereco(String endereco) {
    this.endereco = endereco;
  }

  public String getNumero() {
    return numero;
  }

  public void setNumero(String numero) {
    this.numero = numero;
  }

  public String getComplemento() {
    return complemento;
  }

  public void setComplemento(String complemento) {
    this.complemento = complemento;
  }

  public String getBairro() {
    return bairro;
  }

  public void setBairro(String bairro) {
    this.bairro = bairro;
  }

  public String getCidade() {
    return cidade;
  }

  public void setCidade(String cidade) {
    this.cidade = cidade;
  }

  public String getEstado() {
    return estado;
  }

  public void setEstado(String estado) {
    this.estado = estado;
  }

  public String getPagamento() {
    return pagamento;
  }

  public void setPagamento(String pagamento) {
    this.pagamento = pagamento;
  }

  public List<CheckoutItemRequest> getItens() {
    return itens;
  }

  public void setItens(List<CheckoutItemRequest> itens) {
    this.itens = itens;
  }
}
