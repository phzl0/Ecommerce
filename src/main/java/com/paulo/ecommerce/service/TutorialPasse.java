package com.paulo.ecommerce.service;

import com.paulo.ecommerce.model.TutorialPasso;
import com.paulo.ecommerce.model.Usuario;
import com.paulo.ecommerce.repository.TutorialPassoRepository;
import com.paulo.ecommerce.repository.UsuarioRepository;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Passos e bônus do tutorial do passe (etapa 6). O bônus é fixo e entra para quem conclui ou pula.
 * Título e texto de cada passo são editados no admin (etapa 7, tabela tutorial_passos). Onde cada passo acontece
 * (página, parte destacada e o link que leva até ela) fica no ROTEIRO de tutorial.js, pela chave; {@code alvo} é legado.
 */
@Component
public class TutorialPasse {

  public record Passo(String chave, String titulo, String texto, String alvo) {}

  public record Tutorial(int bonusXp, List<Passo> passos) {}

  /** Uma linha do painel: quantas contas pararam em cada passo. */
  public record Painel(long clientes, long concluiram, long pularam, long naoViram, List<Map<String, Object>> funil) {}

  /** Textos de fábrica, gravados quando a tabela está vazia; depois o admin edita título e texto. */
  static final List<Passo> PADRAO = List.of(
      new Passo("passe", "Este é o seu passe",
          "Cada temporada tem 30 níveis. Quanto mais XP, mais alto você chega e mais prêmios libera.", "passe"),
      new Passo("missao", "Comece por uma missão fácil",
          "As missões dão XP por coisas simples, como entrar na loja todo dia. O check-in de hoje já contou.", "missao"),
      new Passo("xp", "Seu XP fica sempre à vista",
          "A barra no topo da loja mostra quanto falta para o próximo nível. Comprar é o que mais rende XP.", "xp"),
      new Passo("recompensa", "Cada nível libera um prêmio",
          "Na trilha, os prêmios liberados ficam acesos. Toque em Receber para pegar o seu.", "recompensa"),
      new Passo("bau", "Tudo vai para o Baú",
          "O que você recebe fica guardado no Baú, em Minha conta. O que ficar para trás vai para lá no fim da temporada.", ""),
      new Passo("vip", "Suba também no VIP",
          "Compras e missões dão pontos VIP, que valem a temporada inteira e liberam benefícios.", ""));

  @Value("${app.pass.tutorial-xp:5000}")
  private int bonusXp;

  private final TutorialPassoRepository repositorio;
  private final UsuarioRepository usuarios;

  public TutorialPasse(TutorialPassoRepository repositorio, UsuarioRepository usuarios) {
    this.repositorio = repositorio;
    this.usuarios = usuarios;
  }

  public int bonusXp() {
    return Math.max(0, bonusXp);
  }

  /** Grava os textos de fábrica já na subida, para nenhuma requisição precisar fazer isso. */
  @org.springframework.context.event.EventListener(org.springframework.boot.context.event.ApplicationReadyEvent.class)
  public void aoSubir() {
    gravados();
  }

  private List<TutorialPasso> gravados() {
    var lista = repositorio.findAllByOrderByOrdemAsc();
    if (!lista.isEmpty()) return lista;
    var novos = new ArrayList<TutorialPasso>();
    for (int i = 0; i < PADRAO.size(); i++) {
      var p = new TutorialPasso();
      p.chave = PADRAO.get(i).chave();
      p.ordem = i + 1;
      p.titulo = PADRAO.get(i).titulo();
      p.texto = PADRAO.get(i).texto();
      p.alvo = PADRAO.get(i).alvo();
      novos.add(p);
    }
    try {
      return repositorio.saveAll(novos);
    } catch (org.springframework.dao.DataIntegrityViolationException outraRequisicao) {
      return repositorio.findAllByOrderByOrdemAsc(); // outra requisição gravou primeiro
    }
  }

  public List<Passo> passos() {
    return gravados().stream()
        .map(p -> new Passo(p.chave, p.titulo, p.texto, p.alvo == null ? "" : p.alvo)).toList();
  }

  public int totalPassos() {
    return gravados().size();
  }

  /** O tutorial para quem ainda não o encerrou; null para quem já concluiu ou pulou. */
  public Tutorial pendente(Usuario usuario) {
    return usuario.getTutorialPasseEm() == null ? new Tutorial(bonusXp(), passos()) : null;
  }

  public List<TutorialPasso> paraEditar() {
    return gravados();
  }

  @Transactional
  public void salvar(String chave, String titulo, String texto, String admin) {
    gravados();
    var passo = repositorio.findById(chave).orElseThrow(() -> new IllegalArgumentException("Passo não encontrado."));
    String t = titulo == null ? "" : titulo.strip();
    String x = texto == null ? "" : texto.strip();
    if (t.length() < 3 || t.length() > 80) throw new IllegalArgumentException("O título precisa ter de 3 a 80 caracteres.");
    if (x.length() < 10 || x.length() > 300) throw new IllegalArgumentException("O texto precisa ter de 10 a 300 caracteres.");
    passo.titulo = t;
    passo.texto = x;
    passo.atualizadoEm = LocalDateTime.now();
    passo.atualizadoPor = admin;
  }

  /** Concluíram, pularam e em que passo quem pulou parou (o passo 0 é o convite). */
  public Painel painel() {
    var passos = passos();
    long concluiram = 0, pularam = 0;
    long[] paradas = new long[passos.size() + 1];
    for (Object[] linha : usuarios.resumoTutorialPasse()) {
      long total = ((Number) linha[2]).longValue();
      if ("CONCLUIDO".equals(linha[0])) concluiram += total;
      else {
        pularam += total;
        int passo = linha[1] == null ? 0 : Math.max(0, Math.min(passos.size(), ((Number) linha[1]).intValue()));
        paradas[passo] += total;
      }
    }
    long clientes = usuarios.countByRole(Usuario.Role.CLIENTE);
    var funil = new ArrayList<Map<String, Object>>();
    for (int i = 0; i <= passos.size(); i++) {
      var linha = new LinkedHashMap<String, Object>();
      linha.put("passo", i == 0 ? "Convite (pulou sem começar)" : i + ". " + passos.get(i - 1).titulo());
      linha.put("pularam", paradas[i]);
      linha.put("percentual", pularam == 0 ? 0 : Math.round(paradas[i] * 100.0 / pularam));
      funil.add(linha);
    }
    return new Painel(clientes, concluiram, pularam, Math.max(0, clientes - concluiram - pularam), funil);
  }
}
