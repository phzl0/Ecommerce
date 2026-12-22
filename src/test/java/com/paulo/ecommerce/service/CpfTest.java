package com.paulo.ecommerce.service;

import static org.junit.jupiter.api.Assertions.*;

import com.paulo.ecommerce.TestCpf;
import org.junit.jupiter.api.Test;

class CpfTest {
  @Test
  void acceptsValidCpfWithOrWithoutPunctuation() {
    assertEquals("52998224725", Cpf.normalizar("529.982.247-25"));
    assertEquals("52998224725", Cpf.normalizar("52998224725"));
    String gerado = TestCpf.novo();
    assertEquals(gerado, Cpf.normalizar(gerado));
  }

  @Test
  void rejectsInvalidCpf() {
    for (String invalido : new String[] {null, "", "123", "529.982.247-26", "111.111.111-11",
        "00000000000", "5299822472a", "529982247255"}) {
      assertThrows(IllegalArgumentException.class, () -> Cpf.normalizar(invalido), String.valueOf(invalido));
    }
  }

  @Test
  void masksAllButTheMiddleDigits() {
    assertEquals("***.982.247-**", Cpf.mascarar("52998224725"));
    assertNull(Cpf.mascarar(null));
  }
}
