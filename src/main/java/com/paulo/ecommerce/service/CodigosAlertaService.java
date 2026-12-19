package com.paulo.ecommerce.service;

import com.paulo.ecommerce.model.Produto;
import com.paulo.ecommerce.model.Usuario;
import com.paulo.ecommerce.repository.*;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Aviso de códigos digitais acabando. O limite é o "estoque mínimo" do produto (editável no admin):
 * a loja é avisada uma vez quando uma venda faz o saldo cruzar esse limite e outra quando esgota.
 */
@Service
@Transactional
public class CodigosAlertaService {

  public record Saldo(Long produtoId, String nome, long livres, int minimo) {
    public boolean esgotado() { return livres == 0; }
  }

  private final DigitalConfigRepository configs;
  private final DigitalCodigoRepository codigos;
  private final ProdutoRepository produtos;
  private final UsuarioRepository usuarios;
  private final NotificacaoService notificacoes;
  private final EmailService email;

  public CodigosAlertaService(DigitalConfigRepository configs, DigitalCodigoRepository codigos,
      ProdutoRepository produtos, UsuarioRepository usuarios, NotificacaoService notificacoes, EmailService email) {
    this.configs = configs; this.codigos = codigos; this.produtos = produtos;
    this.usuarios = usuarios; this.notificacoes = notificacoes; this.email = email;
  }

  /** Produtos ativos vendidos por código com saldo no mínimo ou abaixo, do mais crítico. */
  @Transactional(readOnly = true)
  public List<Saldo> baixos() {
    return configs.findAll().stream().filter(c -> "CODIGO".equals(c.modo))
        .map(c -> produtos.findById(c.produtoId).orElse(null))
        .filter(p -> p != null && p.isAtivo())
        .map(p -> new Saldo(p.getId(), p.getNome(), codigos.countByProdutoIdAndEstado(p.getId(), "DISPONIVEL"), p.getEstoqueMinimo()))
        .filter(s -> s.livres() <= s.minimo())
        .sorted(Comparator.comparingLong(Saldo::livres).thenComparing(Saldo::nome))
        .toList();
  }

  /** Chamado depois de reservar códigos: {@code consumidos} = produtoId → quantos saíram agora. */
  public void verificar(Map<Long, Integer> consumidos) {
    consumidos.forEach((produtoId, saiu) -> {
      if (saiu == null || saiu <= 0) return;
      var p = produtos.findById(produtoId).orElse(null);
      if (p == null) return;
      long agora = codigos.countByProdutoIdAndEstado(produtoId, "DISPONIVEL");
      long antes = agora + saiu;
      int minimo = p.getEstoqueMinimo();
      if (agora == 0) avisar(p, "Códigos esgotados: " + p.getNome(),
          "Os códigos de " + p.getNome() + " acabaram. O produto aparece como indisponível até você importar mais.");
      else if (antes > minimo && agora <= minimo) avisar(p, "Códigos acabando: " + p.getNome(),
          "Restam " + agora + " código(s) de " + p.getNome() + " (aviso configurado para " + minimo + ").");
    });
  }

  private static String cortar(String texto, int max) {
    return texto.length() <= max ? texto : texto.substring(0, max - 1) + "…";
  }

  private void avisar(Produto p, String titulo, String mensagem) {
    String destino = "/admin/digitais?produtoId=" + p.getId();
    for (Usuario admin : usuarios.findByRole(Usuario.Role.ADMIN))
      notificacoes.registrar(admin.getId(), cortar(titulo, 140), cortar(mensagem, 300), destino);
    email.enviarAlertaLoja(titulo, mensagem, "Importar códigos", destino);
  }
}
