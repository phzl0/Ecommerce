package com.paulo.ecommerce;

import static org.junit.jupiter.api.Assertions.*;

import com.paulo.ecommerce.dto.api.PasseMissaoResponse;
import com.paulo.ecommerce.model.EnderecoEntrega;
import com.paulo.ecommerce.model.PasseAcaoTipo;
import com.paulo.ecommerce.model.PasseEvento;
import com.paulo.ecommerce.model.Produto;
import com.paulo.ecommerce.model.Usuario;
import com.paulo.ecommerce.repository.EnderecoEntregaRepository;
import com.paulo.ecommerce.repository.PasseEventoRepository;
import com.paulo.ecommerce.repository.PasseTemporadaRepository;
import com.paulo.ecommerce.repository.ProdutoRepository;
import com.paulo.ecommerce.repository.UsuarioRepository;
import com.paulo.ecommerce.service.FavoritoService;
import com.paulo.ecommerce.service.MissoesContaService;
import com.paulo.ecommerce.service.PasseService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/**
 * Etapa 3: favoritar, sequência de dias, confirmar o e-mail e completar o perfil contam nas missões. Sem
 * @Transactional, para o ouvinte que roda depois do commit funcionar como numa requisição de verdade.
 */
@SpringBootTest(properties = {"app.local-demo-enabled=true", "app.payments.enabled=false"})
@ActiveProfiles("local")
class MissoesNovasIntegrationTest {
  @Autowired PasseService passe;
  @Autowired MissoesContaService missoesConta;
  @Autowired FavoritoService favoritos;
  @Autowired UsuarioRepository usuarios;
  @Autowired ProdutoRepository produtos;
  @Autowired EnderecoEntregaRepository enderecos;
  @Autowired PasseEventoRepository eventos;
  @Autowired PasseTemporadaRepository temporadas;

  @BeforeEach
  void temporada() {
    passe.garantirPasseAtual();
  }

  @Test
  void favoritingAProductCompletesTheDailyMissionOnce() {
    var u = cliente(false);
    var p = new Produto();
    p.setNome("Produto favorito");
    p.setPreco(BigDecimal.TEN);
    p.setEstoque(5);
    produtos.saveAndFlush(p);

    favoritos.adicionar(u.getEmail(), p.getId());
    favoritos.remover(u.getEmail(), p.getId());
    favoritos.adicionar(u.getEmail(), p.getId()); // tirar e pôr de novo não conta outra vez

    var missao = missao(u, "Favoritar um produto");
    assertTrue(missao.concluida());
    assertEquals(1500, passe.carregarDashboard(u.getEmail()).xpTotal());
  }

  @Test
  void checkInStreakCountsConsecutiveDays() {
    var u = cliente(false);
    checkin(u, LocalDate.now().minusDays(1));
    checkin(u, LocalDate.now().minusDays(2));
    checkin(u, LocalDate.now().minusDays(4)); // depois do buraco de um dia, não conta

    passe.registrarAcaoNavegador(u.getEmail(), PasseAcaoTipo.CHECKIN, null);

    var painel = passe.carregarDashboard(u.getEmail());
    assertEquals(3, painel.sequenciaDias());
    assertTrue(missao(u, "Sequência de 3 dias").concluida());
    var sete = missao(u, "Sequência de 7 dias");
    assertFalse(sete.concluida());
    assertEquals(3, sete.progressoAtual());
  }

  @Test
  void confirmedEmailAndCompleteProfileGiveXpOnlyOncePerAccount() {
    var u = cliente(true);
    u.setEmailConfirmadoEm(LocalDateTime.now());
    usuarios.saveAndFlush(u);
    var endereco = new EnderecoEntrega();
    endereco.usuarioId = u.getId();
    endereco.principal = true;
    endereco.cep = "01001000";
    endereco.endereco = "Praça da Sé";
    endereco.numero = "1";
    endereco.bairro = "Sé";
    endereco.cidade = "São Paulo";
    endereco.estado = "SP";
    enderecos.saveAndFlush(endereco);

    missoesConta.verificarConta(u.getEmail());
    missoesConta.verificarConta(u.getEmail());

    assertTrue(missao(u, "Confirme seu e-mail").concluida());
    assertTrue(missao(u, "Complete seu perfil").concluida());
    assertEquals(15000, passe.carregarDashboard(u.getEmail()).xpTotal());
    assertTrue(eventos.existsByUsuarioIdAndAcao(u.getId(), PasseAcaoTipo.EMAIL_CONFIRMED));
    assertTrue(eventos.existsByUsuarioIdAndAcao(u.getId(), PasseAcaoTipo.PROFILE_COMPLETED));
  }

  @Test
  void oneTimeMissionsEarnedInAnEarlierSeasonAreHidden() {
    var u = cliente(false);
    var mes = YearMonth.now();
    var temporada = temporadas.findByAnoAndMes(mes.getYear(), mes.getMonthValue()).orElseThrow();
    var antes = new PasseEvento();
    antes.usuarioId = u.getId();
    antes.dia = temporada.getInicioEm().minusDays(3);
    antes.acao = PasseAcaoTipo.EMAIL_CONFIRMED;
    antes.referencia = "conta";
    eventos.saveAndFlush(antes);

    assertTrue(missoes(u).noneMatch(m -> m.titulo().equals("Confirme seu e-mail")));
    assertTrue(missoes(u).anyMatch(m -> m.titulo().equals("Complete seu perfil")));
  }

  @Test
  void incompleteProfileDoesNotCount() {
    var u = cliente(true); // titular completo, mas sem endereço salvo
    missoesConta.verificarConta(u.getEmail());
    assertFalse(missao(u, "Complete seu perfil").concluida());
    assertFalse(eventos.existsByUsuarioIdAndAcao(u.getId(), PasseAcaoTipo.PROFILE_COMPLETED));
  }

  private Usuario cliente(boolean titular) {
    var u = new Usuario();
    u.setNome("Cliente missões");
    u.setEmail("missoes-" + UUID.randomUUID() + "@example.test");
    u.setSenha("hashed-test");
    if (titular) TestCpf.titular(u);
    return usuarios.saveAndFlush(u);
  }

  private void checkin(Usuario u, LocalDate dia) {
    var e = new PasseEvento();
    e.usuarioId = u.getId();
    e.dia = dia;
    e.acao = PasseAcaoTipo.CHECKIN;
    e.referencia = "checkin";
    eventos.saveAndFlush(e);
  }

  private Stream<PasseMissaoResponse> missoes(Usuario u) {
    var painel = passe.carregarDashboard(u.getEmail());
    return Stream.of(painel.missoesDiarias(), painel.missoesSemanais(), painel.missoesMensais()).flatMap(List::stream);
  }

  private PasseMissaoResponse missao(Usuario u, String titulo) {
    return missoes(u).filter(m -> m.titulo().equals(titulo)).findFirst().orElseThrow();
  }
}
