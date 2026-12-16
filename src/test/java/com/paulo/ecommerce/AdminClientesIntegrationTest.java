package com.paulo.ecommerce;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.paulo.ecommerce.model.Usuario;
import com.paulo.ecommerce.repository.UsuarioRepository;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AdminClientesIntegrationTest {
  @Autowired MockMvc mvc;
  @Autowired UsuarioRepository usuarios;
  @Autowired PasswordEncoder encoder;
  @Autowired SessionRegistry sessoes;

  private Usuario conta(String nome, String email, Usuario.Role role) {
    var u = new Usuario();
    u.setNome(nome);
    u.setEmail(email);
    u.setSenha(encoder.encode("senha-do-cliente-de-teste"));
    u.setRole(role);
    TestCpf.titular(u);
    return usuarios.saveAndFlush(u);
  }

  private static org.springframework.test.web.servlet.request.RequestPostProcessor admin() {
    return user("admin-clientes@example.test").roles("ADMIN");
  }

  @Test
  void searchesByNameEmailOrFullCpfAndMasksCpf() throws Exception {
    var ana = conta("Ana Busca", "ana.busca@example.test", Usuario.Role.CLIENTE);
    conta("Bruno Outro", "bruno@example.test", Usuario.Role.CLIENTE);
    conta("Admin Oculto", "admin.oculto@example.test", Usuario.Role.ADMIN);

    mvc.perform(get("/admin/clientes").param("busca", "ana busca").with(admin()))
        .andExpect(status().isOk())
        .andExpect(content().string(Matchers.containsString("ana.busca@example.test")))
        .andExpect(content().string(Matchers.not(Matchers.containsString("bruno@example.test"))));
    String cpf = ana.getCpf();
    String pontuado = cpf.substring(0, 3) + "." + cpf.substring(3, 6) + "." + cpf.substring(6, 9) + "-" + cpf.substring(9);
    mvc.perform(get("/admin/clientes").param("busca", pontuado).with(admin()))
        .andExpect(content().string(Matchers.containsString("ana.busca@example.test")))
        .andExpect(content().string(Matchers.not(Matchers.containsString(cpf))));
    mvc.perform(get("/admin/clientes").param("busca", "admin.oculto").with(admin()))
        .andExpect(content().string(Matchers.containsString("Nenhum cliente encontrado")));
    mvc.perform(get("/admin/clientes").with(user("cliente@example.test").roles("CLIENTE")))
        .andExpect(status().isForbidden());
  }

  @Test
  void blockingPreventsLoginEndsSessionsAndCanBeUndone() throws Exception {
    var c = conta("Carla Bloqueio", "carla.bloqueio@example.test", Usuario.Role.CLIENTE);
    var principal = org.springframework.security.core.userdetails.User.withUsername(c.getEmail())
        .password("x").roles("CLIENTE").build();
    sessoes.registerNewSession("sessao-carla", principal);

    mvc.perform(post("/admin/clientes/" + c.getId() + "/bloquear").param("motivo", "x").with(admin()).with(csrf()))
        .andExpect(flash().attributeExists("erro"));
    mvc.perform(post("/admin/clientes/" + c.getId() + "/bloquear")
            .param("motivo", "Contas duplicadas para acumular recompensas").with(admin()).with(csrf()))
        .andExpect(flash().attributeExists("msg"));
    var bloqueada = usuarios.findById(c.getId()).orElseThrow();
    assertTrue(bloqueada.isBloqueado());
    assertEquals("admin-clientes@example.test", bloqueada.getBloqueadoPor());
    assertTrue(sessoes.getSessionInformation("sessao-carla").isExpired());

    mvc.perform(post("/auth/login").with(csrf())
            .param("email", c.getEmail()).param("senha", "senha-do-cliente-de-teste"))
        .andExpect(redirectedUrl("/login?bloqueada=true"));

    mvc.perform(get("/admin/clientes/" + c.getId()).with(admin()))
        .andExpect(status().isOk())
        .andExpect(content().string(Matchers.containsString("Conta bloqueada")))
        .andExpect(content().string(Matchers.containsString("Contas duplicadas")));

    mvc.perform(post("/admin/clientes/" + c.getId() + "/desbloquear").with(admin()).with(csrf()))
        .andExpect(flash().attributeExists("msg"));
    mvc.perform(post("/auth/login").with(csrf())
            .param("email", c.getEmail()).param("senha", "senha-do-cliente-de-teste"))
        .andExpect(redirectedUrl("/"));
  }

  @Test
  void adminAccountsCannotBeBlockedHere() throws Exception {
    var outroAdmin = conta("Outro Admin", "outro.admin@example.test", Usuario.Role.ADMIN);
    mvc.perform(post("/admin/clientes/" + outroAdmin.getId() + "/bloquear")
            .param("motivo", "Tentativa de bloquear admin").with(admin()).with(csrf()))
        .andExpect(flash().attribute("erro", "Contas administrativas não são geridas por esta tela."));
    assertFalse(usuarios.findById(outroAdmin.getId()).orElseThrow().isBloqueado());
  }
}
