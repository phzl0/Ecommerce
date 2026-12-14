package com.paulo.ecommerce;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.paulo.ecommerce.exception.PagamentoDivergenteException;
import com.paulo.ecommerce.model.Usuario;
import com.paulo.ecommerce.repository.NotificacaoRepository;
import com.paulo.ecommerce.repository.PagamentoDivergenciaRepository;
import com.paulo.ecommerce.repository.UsuarioRepository;
import com.paulo.ecommerce.service.PagamentoService;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

/** P0.2: o webhook só pede nova tentativa (503) em falha temporária; divergência responde 200. */
@SpringBootTest(properties = "app.payments.webhook-secret=" + PagamentoConciliacaoIntegrationTest.SEGREDO)
@AutoConfigureMockMvc
@Transactional
class PagamentoConciliacaoIntegrationTest {
  static final String SEGREDO = "segredo-de-teste-do-webhook";

  @Autowired MockMvc mvc;
  @Autowired PagamentoDivergenciaRepository divergencias;
  @Autowired NotificacaoRepository notificacoes;
  @Autowired UsuarioRepository usuarios;
  @MockitoBean PagamentoService pagamentos;

  private Usuario admin;

  @BeforeEach
  void setUp() {
    admin = new Usuario();
    admin.setNome("Admin conciliação");
    admin.setEmail("admin-conciliacao@example.test");
    admin.setSenha("hashed-test");TestCpf.titular(admin);
    admin.setRole(Usuario.Role.ADMIN);
    admin = usuarios.saveAndFlush(admin);
  }

  private ResultActions webhook(String paymentId) throws Exception {
    String requestId = "req-" + paymentId;
    long ts = Instant.now().getEpochSecond();
    String manifest = "id:" + paymentId + ";request-id:" + requestId + ";ts:" + ts + ";";
    Mac mac = Mac.getInstance("HmacSHA256");
    mac.init(new SecretKeySpec(SEGREDO.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
    String v1 = HexFormat.of().formatHex(mac.doFinal(manifest.getBytes(StandardCharsets.UTF_8)));
    return mvc.perform(
        post("/pagamento/webhook")
            .param("type", "payment")
            .param("data.id", paymentId)
            .header("x-signature", "ts=" + ts + ",v1=" + v1)
            .header("x-request-id", requestId));
  }

  private long notificacoesDoAdmin() {
    return notificacoes.findAll().stream().filter(n -> admin.getId().equals(n.usuarioId)).count();
  }

  @Test
  void divergentPaymentIsRecordedNotifiedAndAcknowledged() throws Exception {
    doThrow(new PagamentoDivergenteException(
            "Pagamento aprovado com o pedido já cancelado.", "555", 42L, "approved",
            new BigDecimal("80.00"), "BRL"))
        .when(pagamentos).processarWebhook("555", "payment");

    webhook("555").andExpect(status().isOk());
    webhook("555").andExpect(status().isOk());

    var d = divergencias.findByMpPaymentId("555").orElseThrow();
    assertEquals(42L, d.pedidoId);
    assertEquals(2, d.ocorrencias);
    assertFalse(d.resolvida);
    assertEquals(new BigDecimal("80.00"), d.valor);
    assertEquals(1, notificacoesDoAdmin(), "o admin é avisado uma vez, não a cada reenvio");

    mvc.perform(get("/admin/pedidos").with(user(admin.getEmail()).roles("ADMIN")))
        .andExpect(status().isOk())
        .andExpect(content().string(org.hamcrest.Matchers.containsString("Pagamentos que exigem conciliação")))
        .andExpect(content().string(org.hamcrest.Matchers.containsString("pedido já cancelado")));

    mvc.perform(post("/admin/pagamentos/divergencias/" + d.id + "/resolver")
            .param("observacao", "x")
            .with(user(admin.getEmail()).roles("ADMIN")).with(csrf()))
        .andExpect(flash().attributeExists("erro"));
    assertFalse(divergencias.findById(d.id).orElseThrow().resolvida);

    mvc.perform(post("/admin/pagamentos/divergencias/" + d.id + "/resolver")
            .param("observacao", "Estornado no Mercado Pago em 15/12")
            .with(user(admin.getEmail()).roles("ADMIN")).with(csrf()))
        .andExpect(flash().attributeExists("msg"));
    var resolvida = divergencias.findById(d.id).orElseThrow();
    assertTrue(resolvida.resolvida);
    assertEquals(admin.getEmail(), resolvida.resolvidaPor);
  }

  @Test
  void temporaryProviderFailureStillAsksForRetry() throws Exception {
    doThrow(new IllegalStateException("Não foi possível consultar o pagamento."))
        .when(pagamentos).processarWebhook("777", "payment");
    webhook("777").andExpect(status().isServiceUnavailable());
    assertTrue(divergencias.findByMpPaymentId("777").isEmpty());
  }

  @Test
  void processedPaymentIsAcknowledged() throws Exception {
    webhook("888").andExpect(status().isOk());
    verify(pagamentos).processarWebhook("888", "payment");
    assertTrue(divergencias.findByMpPaymentId("888").isEmpty());
  }
}
