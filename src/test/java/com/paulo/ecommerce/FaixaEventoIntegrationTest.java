package com.paulo.ecommerce;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.paulo.ecommerce.config.LojaAssets;
import com.paulo.ecommerce.model.EventoSemanal;
import com.paulo.ecommerce.repository.EventoSemanalRepository;
import com.paulo.ecommerce.service.EventoFaixaService;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

/** Faixa do evento no topo da loja: vem na própria página, só com dados públicos e escapados. */
@SpringBootTest
@AutoConfigureMockMvc
class FaixaEventoIntegrationTest {
  @Autowired MockMvc mvc;
  @Autowired EventoSemanalRepository eventos;
  @Autowired EventoFaixaService faixa;
  @Autowired LojaAssets assets;

  @AfterEach void limpar() {
    eventos.deleteAll();
    faixa.limpar();
  }

  private EventoSemanal evento(String titulo, LocalDateTime inicio, LocalDateTime fim) {
    var e = new EventoSemanal();
    e.titulo = titulo;
    e.descricao = "Descrição";
    e.inicio = inicio;
    e.fim = fim;
    e.multiplicador = 3;
    e.limiteXp = 500;
    e.metaXp = 100;
    e.minimoCompra = BigDecimal.ZERO;
    e.selo = "Selo de teste";
    return eventos.save(e);
  }

  private String pagina(String caminho) throws Exception {
    faixa.limpar();
    // /perfil e /pedidos pedem conta; o conteúdo da página é o mesmo para todos.
    return mvc.perform(get(caminho).with(user("cliente@faixa.test").roles("CLIENTE"))).andReturn().getResponse().getContentAsString();
  }

  /** A página diz só se há sessão (para reservar o lugar do passe antes de a conta carregar), nada da conta. */
  @Test void pageMarksAnOpenSessionWithoutAccountData() throws Exception {
    faixa.limpar();
    String anonimo = mvc.perform(get("/passe")).andReturn().getResponse().getContentAsString();
    assertFalse(anonimo.contains("lc-sessao"));
    String comConta = pagina("/passe");
    assertTrue(comConta.contains("<meta name=\"lc-sessao\" content=\"1\">"));
    assertFalse(comConta.contains("cliente@faixa.test"));
  }

  @Test void activeOrSoonEventGoesIntoThePageEscaped() throws Exception {
    var agora = LocalDateTime.now();
    eventos.deleteAll();
    evento("Encerrado", agora.minusDays(3), agora.minusHours(1));
    evento("Distante", agora.plusDays(5), agora.plusDays(6));
    assertFalse(pagina("/").contains("name=\"lc-evento\""), "Sem evento ativo nem próximo, a página não leva a faixa");

    var proximo = evento("Começa logo", agora.plusHours(5), agora.plusDays(2));
    String comProximo = pagina("/catalogo");
    assertTrue(comProximo.contains("name=\"lc-evento\""));
    assertTrue(comProximo.contains("Começa logo"), "Evento que começa em até 48 h já aparece");

    evento("Semana <b>\"2x\"</b>", agora.minusHours(2), agora.plusDays(1));
    String inicio = pagina("/");
    assertTrue(inicio.contains("Semana &lt;b&gt;"), "O título entra escapado");
    assertFalse(inicio.contains("<b>"));
    assertFalse(inicio.contains("Começa logo"), "O evento em andamento tem preferência");
    assertFalse(inicio.contains("Descrição"), "Só os dados da faixa");
    assertTrue(inicio.indexOf("lc-evento") < inicio.indexOf("</head>"));
    assertEquals(proximo.id, eventos.findById(proximo.id).orElseThrow().id);
  }

  @Test void eventsModuleLoadsOnlyWithEventsPage() throws Exception {
    String prefixo = assets.prefixo();
    assertFalse(assets.modulosIniciais().contains("eventos.js"), "Eventos não pesam na primeira tela");
    assertFalse(pagina("/").contains(prefixo + "/eventos.js"), "A trilha da página inicial não precisa dos eventos");
    // Eventos têm página própria; o passe só mostra a faixa do topo quando há um.
    assertFalse(pagina("/passe").contains(prefixo + "/eventos.js"));
    String eventosPagina = pagina("/eventos");
    assertTrue(eventosPagina.contains(prefixo + "/eventos-pagina.js") && eventosPagina.contains(prefixo + "/eventos.js"),
        "A página de eventos pré-carrega o módulo dela e as peças que ele importa");
    assertFalse(pagina("/perfil").contains(prefixo + "/eventos-pagina.js"), "O perfil só usa a coleção de selos");
    assertTrue(eventosPagina.contains("<title>Eventos | "), "Página de eventos com título próprio");
    String perfil = pagina("/perfil");
    assertTrue(perfil.contains(prefixo + "/perfil.js") && perfil.contains(prefixo + "/loja.pacote.css"),
        "Perfil sai do LojaAssets como as outras páginas da loja");
    assertTrue(perfil.contains(prefixo + "/eventos.js"), "A coleção de selos de eventos voltou para a aba Progresso (22/12/2026)");
    assertTrue(pagina("/pedidos").contains(prefixo + "/pedidos.js"));
  }
}
