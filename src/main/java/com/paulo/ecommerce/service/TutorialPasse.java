package com.paulo.ecommerce.service;

import com.paulo.ecommerce.model.Usuario;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Passos e bônus do tutorial do passe (etapa 6). O bônus é fixo e entra para quem conclui ou pula.
 * Os textos ficam aqui até o admin poder editá-los (etapa 7); {@code alvo} diz que parte da página
 * do passe cada passo destaca (vazio: só o cartão).
 */
@Component
public class TutorialPasse {

  public record Passo(String chave, String titulo, String texto, String alvo) {}

  public record Tutorial(int bonusXp, List<Passo> passos) {}

  static final List<Passo> PASSOS = List.of(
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

  @Value("${app.pass.tutorial-xp:50}")
  private int bonusXp;

  public int bonusXp() {
    return Math.max(0, bonusXp);
  }

  public int totalPassos() {
    return PASSOS.size();
  }

  /** O tutorial para quem ainda não o encerrou; null para quem já concluiu ou pulou. */
  public Tutorial pendente(Usuario usuario) {
    return usuario.getTutorialPasseEm() == null ? new Tutorial(bonusXp(), PASSOS) : null;
  }
}
