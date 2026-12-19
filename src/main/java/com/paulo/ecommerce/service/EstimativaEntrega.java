package com.paulo.ecommerce.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Data de chegada em linguagem de cliente: "Chega entre 19 e 24 de dezembro" em vez de dias úteis. */
public final class EstimativaEntrega {
  private static final Locale PT_BR = Locale.forLanguageTag("pt-BR");
  private static final DateTimeFormatter DIA_MES = DateTimeFormatter.ofPattern("d 'de' MMMM", PT_BR);

  /** {@code condicao}: até quando o pagamento precisa ser aprovado para a data valer. */
  public record Estimativa(String chegada, String condicao) {}

  private EstimativaEntrega() {}

  /** Estimativa de quem ainda vai pagar. Null sem prazo (pedido digital ou endereço não informado). */
  public static Estimativa antesDoPagamento(Integer min, Integer max, int horaCorte, LocalDateTime agora) {
    if (min == null || max == null) return null;
    var hoje = agora.toLocalDate();
    var inicio = FreteService.inicioContagem(agora, horaCorte);
    String limite = inicio.equals(hoje) ? "hoje" : inicio.equals(hoje.plusDays(1)) ? "amanhã" : "dia " + inicio.format(DateTimeFormatter.ofPattern("dd/MM"));
    return new Estimativa(texto(inicio, min, max, hoje), "Com o pagamento aprovado até " + limite + " às " + horaCorte + "h.");
  }

  /** {@code inicio}: dia em que o prazo começou a contar ({@link FreteService#inicioContagem}). */
  public static String texto(LocalDate inicio, Integer min, Integer max, LocalDate hoje) {
    if (inicio == null || min == null || max == null) return null;
    var de = FreteService.somarDiasUteis(inicio, min);
    var ate = FreteService.somarDiasUteis(inicio, max);
    if (ate.isBefore(hoje)) return null;
    if (de.equals(ate)) return "Chega " + dia(ate, hoje);
    if (!de.isAfter(hoje)) return "Chega até " + (ate.equals(hoje) ? "hoje" : ate.format(DIA_MES));
    return "Chega entre " + (de.getMonth() == ate.getMonth() ? String.valueOf(de.getDayOfMonth()) : de.format(DIA_MES))
        + " e " + ate.format(DIA_MES);
  }

  static String diaMes(LocalDate dia) {
    return dia.format(DIA_MES);
  }

  private static String dia(LocalDate dia, LocalDate hoje) {
    if (dia.equals(hoje)) return "hoje";
    return dia.equals(hoje.plusDays(1)) ? "amanhã" : "em " + dia.format(DIA_MES);
  }
}
