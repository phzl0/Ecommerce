package com.paulo.ecommerce.service;

import static org.junit.jupiter.api.Assertions.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

class DiasUteisTest {
  @Test void skipsWeekendsFixedAndMovableHolidays() {
    for (String dia : new String[] {"2026-12-25", "2027-01-01", "2027-02-08", "2027-02-09", "2027-03-26", "2027-05-27", "2026-11-20", "2026-12-19"})
      assertFalse(DiasUteis.util(LocalDate.parse(dia)), dia);
    for (String dia : new String[] {"2026-12-24", "2027-02-10", "2027-03-29"}) assertTrue(DiasUteis.util(LocalDate.parse(dia)), dia);
    assertEquals(LocalDate.of(2027, 3, 28), DiasUteis.pascoa(2027));
    assertEquals(LocalDate.of(2026, 4, 5), DiasUteis.pascoa(2026));
  }

  @Test void deliveryEstimateDoesNotCountChristmas() {
    assertEquals(LocalDate.of(2026, 12, 28), FreteService.somarDiasUteis(LocalDate.of(2026, 12, 24), 1));
    assertEquals(LocalDate.of(2026, 12, 28), FreteService.inicioContagem(LocalDateTime.of(2026, 12, 25, 9, 0), 12));
  }
}
