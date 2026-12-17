package com.paulo.ecommerce.service;

import com.paulo.ecommerce.model.Cifrados;
import jakarta.persistence.EntityManager;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Na subida, cifra o que ainda estiver aberto no banco (dados gravados antes da V43): CPF, códigos e
 * arquivos digitais. Roda em lotes pequenos, cada um na própria transação, e não faz nada quando já está
 * tudo cifrado. Usa SQL direto para enxergar o valor gravado, sem passar pelos conversores.
 */
@Component
@Order(0)
public class CriptografiaLegado implements ApplicationRunner {
  private static final Logger log = LoggerFactory.getLogger(CriptografiaLegado.class);
  private static final int LOTE = 200;

  private final EntityManager banco;
  private final Cifra cifra;
  private final TransactionTemplate transacao;

  public CriptografiaLegado(EntityManager banco, Cifra cifra, PlatformTransactionManager transacoes) {
    this.banco = banco;
    this.cifra = cifra;
    this.transacao = new TransactionTemplate(transacoes);
  }

  @Override
  public void run(ApplicationArguments args) {
    int cpfs = repetir(this::cpfs), codigos = repetir(this::codigos), arquivos = arquivos();
    if (cpfs + codigos + arquivos > 0)
      log.info("Dados cifrados na subida: {} CPF, {} códigos digitais, {} arquivos digitais.", cpfs, codigos, arquivos);
  }

  private int repetir(java.util.function.IntSupplier lote) {
    int total = 0;
    for (int feitos; (feitos = lote.getAsInt()) > 0; ) total += feitos;
    return total;
  }

  @SuppressWarnings("unchecked")
  private int cpfs() {
    return transacao.execute(t -> {
      List<Object[]> linhas = banco.createNativeQuery(
          "select id, cpf from usuarios where cpf is not null and cpf not like 'v1:%' order by id")
          .setMaxResults(LOTE).getResultList();
      for (Object[] l : linhas) {
        String cpf = (String) l[1];
        banco.createNativeQuery("update usuarios set cpf = :cpf, cpf_indice = :indice where id = :id")
            .setParameter("cpf", cifra.cifrar(Cifrados.CPF, cpf)).setParameter("indice", cifra.indice(Cifrados.CPF, cpf))
            .setParameter("id", ((Number) l[0]).longValue()).executeUpdate();
      }
      return linhas.size();
    });
  }

  @SuppressWarnings("unchecked")
  private int codigos() {
    return transacao.execute(t -> {
      List<Object[]> linhas = banco.createNativeQuery(
          "select id, valor from digital_codigos where valor not like 'v1:%' order by id")
          .setMaxResults(LOTE).getResultList();
      for (Object[] l : linhas) {
        String valor = (String) l[1];
        banco.createNativeQuery("update digital_codigos set valor = :valor, hash = :hash where id = :id")
            .setParameter("valor", cifra.cifrar(Cifrados.CODIGO_DIGITAL, valor))
            .setParameter("hash", cifra.indice(Cifrados.CODIGO_DIGITAL, valor))
            .setParameter("id", ((Number) l[0]).longValue()).executeUpdate();
      }
      return linhas.size();
    });
  }

  /** Arquivos podem ser grandes: um por transação. */
  @SuppressWarnings("unchecked")
  private int arquivos() {
    List<Number> ids = transacao.execute(t -> banco.createNativeQuery("select id from digital_arquivos order by id").getResultList());
    int total = 0;
    for (Number id : ids) {
      Boolean feito = transacao.execute(t -> {
        byte[] dados = (byte[]) banco.createNativeQuery("select dados from digital_arquivos where id = :id")
            .setParameter("id", id.longValue()).getSingleResult();
        if (Cifra.cifrado(dados)) return false;
        banco.createNativeQuery("update digital_arquivos set dados = :dados where id = :id")
            .setParameter("dados", cifra.cifrarArquivo(Cifrados.ARQUIVO_DIGITAL, dados))
            .setParameter("id", id.longValue()).executeUpdate();
        return true;
      });
      if (Boolean.TRUE.equals(feito)) total++;
    }
    return total;
  }
}
