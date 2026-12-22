package com.paulo.ecommerce.model;

import com.paulo.ecommerce.service.Cifra;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import org.springframework.stereotype.Component;

/**
 * Colunas cifradas no banco (ver {@link Cifra}). O código da aplicação vê o valor aberto; o banco, os
 * backups e as cópias guardam só o texto cifrado. O Hibernate pega estes conversores do Spring.
 */
public final class Cifrados {
  private Cifrados() {}

  public static final String CPF = "usuarios.cpf";
  public static final String CODIGO_DIGITAL = "digital_codigos.valor";
  public static final String ARQUIVO_DIGITAL = "digital_arquivos.dados";
  public static final String CNPJ = "vendedores.cnpj";
  public static final String RECEBIMENTO = "vendedores.recebimento";

  @Component @Converter
  public static class Cpf implements AttributeConverter<String, String> {
    private final Cifra cifra;
    public Cpf(Cifra cifra) { this.cifra = cifra; }
    @Override public String convertToDatabaseColumn(String valor) { return cifra.cifrar(CPF, valor); }
    @Override public String convertToEntityAttribute(String valor) { return cifra.decifrar(CPF, valor); }
  }

  @Component @Converter
  public static class CodigoDigital implements AttributeConverter<String, String> {
    private final Cifra cifra;
    public CodigoDigital(Cifra cifra) { this.cifra = cifra; }
    @Override public String convertToDatabaseColumn(String valor) { return cifra.cifrar(CODIGO_DIGITAL, valor); }
    @Override public String convertToEntityAttribute(String valor) { return cifra.decifrar(CODIGO_DIGITAL, valor); }
  }

  @Component @Converter
  public static class ArquivoDigital implements AttributeConverter<byte[], byte[]> {
    private final Cifra cifra;
    public ArquivoDigital(Cifra cifra) { this.cifra = cifra; }
    @Override public byte[] convertToDatabaseColumn(byte[] valor) { return cifra.cifrarArquivo(ARQUIVO_DIGITAL, valor); }
    @Override public byte[] convertToEntityAttribute(byte[] valor) { return cifra.decifrarArquivo(ARQUIVO_DIGITAL, valor); }
  }

  @Component @Converter
  public static class Cnpj implements AttributeConverter<String, String> {
    private final Cifra cifra;
    public Cnpj(Cifra cifra) { this.cifra = cifra; }
    @Override public String convertToDatabaseColumn(String valor) { return cifra.cifrar(CNPJ, valor); }
    @Override public String convertToEntityAttribute(String valor) { return cifra.decifrar(CNPJ, valor); }
  }

  @Component @Converter
  public static class Recebimento implements AttributeConverter<String, String> {
    private final Cifra cifra;
    public Recebimento(Cifra cifra) { this.cifra = cifra; }
    @Override public String convertToDatabaseColumn(String valor) { return cifra.cifrar(RECEBIMENTO, valor); }
    @Override public String convertToEntityAttribute(String valor) { return cifra.decifrar(RECEBIMENTO, valor); }
  }

  /** Mantém o índice do CPF em dia sempre que a conta é gravada. */
  @Component
  public static class IndiceCpf {
    private final Cifra cifra;
    public IndiceCpf(Cifra cifra) { this.cifra = cifra; }
    @PrePersist @PreUpdate
    void indexar(Usuario usuario) { usuario.definirCpfIndice(cifra.indice(CPF, usuario.getCpf())); }
  }
}
