package com.paulo.ecommerce;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.paulo.ecommerce.config.AcessoEquipe;
import com.paulo.ecommerce.model.Usuario;
import com.paulo.ecommerce.model.Usuario.Role;
import com.paulo.ecommerce.repository.UsuarioRepository;
import com.paulo.ecommerce.service.EquipeService;
import com.paulo.ecommerce.service.email.EmailEnvio;
import com.paulo.ecommerce.service.email.EmailMensagem;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;

/** Funções da equipe no admin e a tela de equipe do dono. */
@SpringBootTest(properties = {"app.local-demo-enabled=true", "app.payments.enabled=false"})
@ActiveProfiles("local") @AutoConfigureMockMvc
class EquipeIntegrationTest {
  @Autowired MockMvc mvc;
  @Autowired AcessoEquipe acesso;
  @Autowired EquipeService equipe;
  @Autowired UsuarioRepository usuarios;
  @MockitoSpyBean EmailEnvio envio;

  @Test
  void eachRoleOpensOnlyItsArea() throws Exception {
    assertTrue(acesso.pode(Role.ATENDIMENTO, "GET", "/admin/pedidos/10"));
    assertTrue(acesso.pode(Role.ATENDIMENTO, "POST", "/admin/pedidos/10/atendimento"));
    assertFalse(acesso.pode(Role.ATENDIMENTO, "POST", "/admin/pedidos/10/status"));
    assertFalse(acesso.pode(Role.ATENDIMENTO, "POST", "/admin/pedidos/10/reembolso"));
    assertFalse(acesso.pode(Role.ATENDIMENTO, "GET", "/admin/pedidos/10/reembolso"));
    assertTrue(acesso.pode(Role.OPERACAO, "POST", "/admin/pedidos/10/reembolso"));
    assertFalse(acesso.pode(Role.OPERACAO, "POST", "/admin/pedidos/10/simular"));
    assertTrue(acesso.pode(Role.OPERACAO, "POST", "/admin/estoque/3/ajustar"));
    assertTrue(acesso.pode(Role.CATALOGO, "POST", "/admin/estoque/3/ajustar"));
    assertFalse(acesso.pode(Role.CATALOGO, "GET", "/admin/pedidos"));
    assertTrue(acesso.pode(Role.CATALOGO, "POST", "/admin/produtos/salvar"));
    for (Role r : new Role[] {Role.OPERACAO, Role.ATENDIMENTO, Role.CATALOGO}) {
      assertTrue(acesso.pode(r, "GET", "/admin"));
      for (String dono : new String[] {"/admin/equipe", "/admin/configuracoes", "/admin/relatorios/pedidos.csv", "/admin/frete",
          "/admin/temporadas/1", "/admin/integracoes", "/admin/pagamentos/conciliar", "/admin/qualquer-coisa-nova"})
        assertFalse(acesso.pode(r, "GET", dono), r + " " + dono);
    }
    assertTrue(acesso.pode(Role.ADMIN, "POST", "/admin/equipe"));
    assertFalse(acesso.pode(Role.CLIENTE, "GET", "/admin"));

    mvc.perform(get("/admin/produtos").with(user("c@example.test").roles("CATALOGO"))).andExpect(status().isOk())
        .andExpect(content().string(containsString("href=\"/admin/produtos\"")))
        .andExpect(content().string(not(containsString("href=\"/admin/pedidos\""))))
        .andExpect(content().string(not(containsString("href=\"/admin/equipe\""))));
    mvc.perform(get("/admin/pedidos").with(user("c@example.test").roles("CATALOGO"))).andExpect(status().isForbidden());
    mvc.perform(get("/admin/equipe").with(user("o@example.test").roles("OPERACAO"))).andExpect(status().isForbidden());
    mvc.perform(get("/admin/clientes").with(user("a@example.test").roles("ATENDIMENTO"))).andExpect(status().isOk());
    mvc.perform(get("/admin").with(user("cliente@example.test").roles("CLIENTE"))).andExpect(status().isForbidden());
    // A equipe continua podendo comprar.
    mvc.perform(get("/api/account/favorites/ids").with(user("a@example.test").roles("ATENDIMENTO"))).andExpect(r -> assertNotEquals(403, r.getResponse().getStatus()));
  }

  @Test
  void ownerAddsChangesAndRemovesPeople() throws Exception {
    String dono = "dono-" + UUID.randomUUID() + "@example.test";
    var donoConta = conta(dono, Role.ADMIN);
    String nova = "nova-" + UUID.randomUUID() + "@example.test";
    mvc.perform(post("/admin/equipe").with(user(dono).roles("ADMIN")).with(csrf())
            .param("nome", "Bia Equipe").param("email", nova.toUpperCase()).param("funcao", "ATENDIMENTO"))
        .andExpect(status().is3xxRedirection()).andExpect(flash().attribute("msg", containsString("criar a senha")));
    var bia = usuarios.findByEmail(nova).orElseThrow();
    assertEquals(Role.ATENDIMENTO, bia.getRole());
    var enviado = ArgumentCaptor.forClass(EmailMensagem.class);
    Mockito.verify(envio, Mockito.atLeastOnce()).enviar(enviado.capture());
    assertTrue(enviado.getAllValues().stream().anyMatch(m -> m.para().equals(nova) && m.texto().contains("Atendimento")));

    var cliente = conta("cliente-" + UUID.randomUUID() + "@example.test", Role.CLIENTE);
    equipe.adicionar(null, cliente.getEmail(), "CATALOGO", dono);
    assertEquals(Role.CATALOGO, usuarios.findById(cliente.getId()).orElseThrow().getRole());
    assertThrows(IllegalArgumentException.class, () -> equipe.adicionar(null, cliente.getEmail(), "OPERACAO", dono));
    assertThrows(IllegalArgumentException.class, () -> equipe.adicionar("X", "sem-arroba", "OPERACAO", dono));
    assertThrows(IllegalArgumentException.class, () -> equipe.adicionar("X", "x-" + UUID.randomUUID() + "@example.test", "CLIENTE", dono));

    equipe.mudarFuncao(bia.getId(), "OPERACAO", dono);
    assertEquals(Role.OPERACAO, usuarios.findById(bia.getId()).orElseThrow().getRole());
    assertThrows(IllegalArgumentException.class, () -> equipe.mudarFuncao(donoConta.getId(), "CATALOGO", dono));
    assertThrows(IllegalArgumentException.class, () -> equipe.remover(donoConta.getId(), dono));
    equipe.remover(bia.getId(), dono);
    assertEquals(Role.CLIENTE, usuarios.findById(bia.getId()).orElseThrow().getRole());

    mvc.perform(get("/admin/equipe").with(user(dono).roles("ADMIN"))).andExpect(status().isOk())
        .andExpect(content().string(containsString(cliente.getEmail())))
        .andExpect(content().string(not(containsString(nova))));
  }

  private Usuario conta(String email, Role role) {
    var u = new Usuario(); u.setNome("Pessoa Teste"); u.setEmail(email); u.setSenha("hashed-test"); u.setRole(role);
    if (role == Role.CLIENTE) TestCpf.titular(u);
    return usuarios.saveAndFlush(u);
  }
}
