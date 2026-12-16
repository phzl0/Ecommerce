package com.paulo.ecommerce.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.paulo.ecommerce.service.PagamentoService;
import org.junit.jupiter.api.Test;

class PagamentoRetornoTest {
  private final PagamentoService pagamentos = mock(PagamentoService.class);
  private final PagamentoController controller =
      new PagamentoController(pagamentos, null, null, null);

  @Test
  void preferenceIdDoNavegadorNaoInjetaParametros() {
    when(pagamentos.buscarPorPreferenceId(any())).thenThrow(new IllegalArgumentException());
    assertEquals(
        "redirect:/pagamento/retorno?status=falha&preferenceId=x%26status%3Dsucesso%23%7Ba%7D",
        controller.falha("x&status=sucesso#{a}"));
  }

  @Test
  void semPreferenceIdMantemApenasOStatus() {
    assertEquals("redirect:/pagamento/retorno?status=pendente", controller.pendente(null));
  }
}
