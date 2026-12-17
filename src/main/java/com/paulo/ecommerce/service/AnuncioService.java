package com.paulo.ecommerce.service;

import com.paulo.ecommerce.model.Anuncio;
import com.paulo.ecommerce.repository.AnuncioRepository;
import com.paulo.ecommerce.repository.NotificacaoRepository;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class AnuncioService {
  private static final int RESUMO = 160;
  private final AnuncioRepository anuncios;
  private final NotificacaoRepository notificacoes;

  public AnuncioService(AnuncioRepository anuncios, NotificacaoRepository notificacoes) {
    this.anuncios = anuncios;
    this.notificacoes = notificacoes;
  }

  @Transactional(readOnly = true)
  public List<Anuncio> listar() {
    return anuncios.findTop50ByOrderByIdDesc();
  }

  /** Entrega no Correio de cada conta ativa. Não envia e-mail. */
  public Anuncio publicar(String titulo, String mensagem, String destino, String admin) {
    var a = new Anuncio();
    a.titulo = texto(titulo, 3, 140, "O título");
    a.mensagem = texto(mensagem, 5, 2000, "A mensagem");
    a.destino = pagina(destino);
    a.criadoEm = LocalDateTime.now();
    a.criadoPor = admin;
    anuncios.saveAndFlush(a);
    String linha = a.mensagem.replaceAll("\\s+", " ");
    String resumo = linha.length() <= RESUMO ? linha : linha.substring(0, RESUMO - 1) + "…";
    a.destinatarios = notificacoes.entregarAnuncio(a.id, a.titulo, resumo, a.mensagem,
        a.destino == null ? "/conta/correio" : a.destino, a.criadoEm);
    return a;
  }

  /** Tira o anúncio do Correio de todos, lido ou não. */
  public void retirar(Long id) {
    var a = anuncios.findById(id).orElseThrow(() -> new IllegalArgumentException("Anúncio não encontrado."));
    if (a.retiradoEm != null) return;
    a.retiradoEm = LocalDateTime.now();
    notificacoes.retirarAnuncio(id);
  }

  private static String texto(String valor, int min, int max, String campo) {
    String v = valor == null ? "" : valor.strip().replace("\r\n", "\n");
    if (v.length() < min || v.length() > max)
      throw new IllegalArgumentException(campo + " deve ter de " + min + " a " + max + " caracteres.");
    return v;
  }

  /** Só páginas da própria loja: o anúncio não leva o cliente para fora. */
  private static String pagina(String valor) {
    if (valor == null || valor.isBlank()) return null;
    String v = valor.strip();
    if (v.length() > 120 || !v.matches("/(?![/\\\\])[^\\s\\\\]*") || v.startsWith("/admin"))
      throw new IllegalArgumentException("O link deve ser uma página da loja, começando com / (ex.: /ofertas).");
    return v;
  }
}
