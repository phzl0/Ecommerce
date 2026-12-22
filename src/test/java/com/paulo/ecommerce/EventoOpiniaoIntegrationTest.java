package com.paulo.ecommerce;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.paulo.ecommerce.model.EventoSemanal;
import com.paulo.ecommerce.model.TipoEvento;
import com.paulo.ecommerce.model.Usuario;
import com.paulo.ecommerce.repository.EventoSemanalRepository;
import com.paulo.ecommerce.repository.UsuarioRepository;
import com.paulo.ecommerce.service.EventoOpiniaoService;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/** Curtidas e avaliações dos eventos: uma por cliente, nota só depois do início, equipe não opina. */
@SpringBootTest(properties = {"app.local-demo-enabled=true", "app.payments.enabled=false"})
@ActiveProfiles("local")
@AutoConfigureMockMvc
class EventoOpiniaoIntegrationTest {
  @Autowired MockMvc mvc;
  @Autowired EventoOpiniaoService opinioes;
  @Autowired EventoSemanalRepository eventos;
  @Autowired UsuarioRepository usuarios;

  private Usuario conta(Usuario.Role role) {
    var u = new Usuario();
    u.setNome("Cliente opinião");
    u.setEmail("opiniao-" + UUID.randomUUID() + "@example.test");
    u.setSenha("hashed-test");
    u.setRole(role);
    TestCpf.titular(u);
    return usuarios.saveAndFlush(u);
  }

  private EventoSemanal evento(LocalDateTime inicio) {
    var e = new EventoSemanal();
    e.titulo = "Evento opinião " + UUID.randomUUID().toString().substring(0, 6);
    e.descricao = "Teste";
    e.inicio = inicio;
    e.fim = inicio.plusDays(3);
    e.multiplicador = 2;
    e.limiteXp = 10_000;
    e.metaXp = 1_000;
    e.minimoCompra = BigDecimal.ZERO;
    e.selo = "Selo opinião";
    e.tipo = TipoEvento.CORRIDA_XP;
    return eventos.saveAndFlush(e);
  }

  private EventoOpiniaoService.Resumo resumo(Long evento, Long usuario) {
    return opinioes.resumo(java.util.List.of(evento), usuario).get(0);
  }

  @Test
  void curtidaEAvaliacaoContamUmaVezPorClienteEComentarioNaoSaiNaLoja() throws Exception {
    var evento = evento(LocalDateTime.now().minusHours(1));
    var ana = conta(Usuario.Role.CLIENTE);
    var bia = conta(Usuario.Role.CLIENTE);

    mvc.perform(post("/api/account/events/" + evento.id + "/like").with(user(ana.getEmail()).roles("CLIENTE")).with(csrf())
        .contentType(MediaType.APPLICATION_JSON).content("{\"curtir\":true}")).andExpect(status().isOk());
    opinioes.curtir(evento.id, ana.getEmail(), true); // repetir não soma
    opinioes.curtir(evento.id, bia.getEmail(), true);
    opinioes.avaliar(evento.id, ana.getEmail(), 5, "  Muito bom  ");
    opinioes.avaliar(evento.id, bia.getEmail(), 4, "");
    opinioes.avaliar(evento.id, bia.getEmail(), 2, null); // a nova nota troca a anterior

    var daAna = resumo(evento.id, ana.getId());
    assertEquals(2, daAna.curtidas());
    assertEquals(2, daAna.avaliacoes());
    assertEquals(3.5, daAna.media());
    assertTrue(daAna.curti());
    assertEquals(5, daAna.minhaNota());
    assertEquals("Muito bom", daAna.meuComentario());

    opinioes.curtir(evento.id, bia.getEmail(), false);
    assertEquals(1, resumo(evento.id, null).curtidas());
    assertNull(resumo(evento.id, null).meuComentario());

    // O resumo público não traz o comentário de ninguém; o admin vê.
    String publico = mvc.perform(get("/api/events/opinions")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    assertFalse(publico.contains("Muito bom"));
    assertTrue(opinioes.doEvento(evento.id).stream().anyMatch(o -> "Muito bom".equals(o.comentario())));
  }

  @Test
  void notaForaDoIntervaloAntesDoInicioOuDaEquipeERecusada() throws Exception {
    var futuro = evento(LocalDateTime.now().plusDays(2));
    var aoVivo = evento(LocalDateTime.now().minusHours(1));
    var cliente = conta(Usuario.Role.CLIENTE);
    var equipe = conta(Usuario.Role.ATENDIMENTO);

    assertThrows(IllegalStateException.class, () -> opinioes.avaliar(futuro.id, cliente.getEmail(), 4, null));
    opinioes.curtir(futuro.id, cliente.getEmail(), true); // curtir vale antes de começar
    assertThrows(IllegalArgumentException.class, () -> opinioes.avaliar(aoVivo.id, cliente.getEmail(), 6, null));
    assertThrows(IllegalArgumentException.class, () -> opinioes.avaliar(aoVivo.id, cliente.getEmail(), 3, "x".repeat(501)));
    assertThrows(IllegalStateException.class, () -> opinioes.curtir(aoVivo.id, equipe.getEmail(), true));
    mvc.perform(post("/api/account/events/" + aoVivo.id + "/like").with(csrf())
        .contentType(MediaType.APPLICATION_JSON).content("{\"curtir\":true}")).andExpect(status().is4xxClientError());
    assertEquals(0, resumo(aoVivo.id, null).curtidas());
  }
}
