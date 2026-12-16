package com.paulo.ecommerce.service;

import java.time.LocalDate;
import java.time.MonthDay;
import java.util.Set;

/**
 * Dias úteis no Brasil: sem fins de semana, feriados nacionais e os dias em que bancos e
 * transportadoras param (segunda e terça de Carnaval e Corpus Christi). Feriados estaduais e
 * municipais não entram.
 */
public final class DiasUteis {
  private static final Set<MonthDay> FIXOS = Set.of(
      MonthDay.of(1, 1), MonthDay.of(4, 21), MonthDay.of(5, 1), MonthDay.of(9, 7), MonthDay.of(10, 12),
      MonthDay.of(11, 2), MonthDay.of(11, 15), MonthDay.of(11, 20), MonthDay.of(12, 25));

  private DiasUteis() {}

  public static boolean util(LocalDate dia) {
    return dia.getDayOfWeek().getValue() <= 5 && !feriado(dia);
  }

  static boolean feriado(LocalDate dia) {
    if (FIXOS.contains(MonthDay.from(dia))) return true;
    long daPascoa = java.time.temporal.ChronoUnit.DAYS.between(pascoa(dia.getYear()), dia);
    return daPascoa == -48 || daPascoa == -47 || daPascoa == -2 || daPascoa == 60;
  }

  /** Algoritmo de Meeus para o calendário gregoriano. */
  static LocalDate pascoa(int ano) {
    int a = ano % 19, b = ano / 100, c = ano % 100;
    int d = b / 4, e = b % 4, f = (b + 8) / 25, g = (b - f + 1) / 3;
    int h = (19 * a + b - d - g + 15) % 30;
    int i = c / 4, k = c % 4, l = (32 + 2 * e + 2 * i - h - k) % 7;
    int m = (a + 11 * h + 22 * l) / 451;
    int n = h + l - 7 * m + 114;
    return LocalDate.of(ano, n / 31, n % 31 + 1);
  }
}
