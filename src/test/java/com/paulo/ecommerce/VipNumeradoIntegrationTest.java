package com.paulo.ecommerce;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;

import com.paulo.ecommerce.model.Usuario;
import com.paulo.ecommerce.repository.UsuarioRepository;
import com.paulo.ecommerce.repository.VipBeneficioRepository;
import com.paulo.ecommerce.repository.VipNivelRepository;
import com.paulo.ecommerce.service.FidelidadeService;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** Redesenho, etapa 5: VIP numerado de 1 a 15 com pontos em ordem, selo por nível e benefícios da tabela. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class VipNumeradoIntegrationTest {
  @Autowired MockMvc mvc;
  @Autowired VipNivelRepository niveis;
  @Autowired VipBeneficioRepository beneficios;
  @Autowired UsuarioRepository usuarios;
  @Autowired FidelidadeService vip;

  private void criar(int numero, long pontos, String selo, String erroEsperado) throws Exception {
    var pedido = post("/admin/fidelidade/nivel").with(user("admin").roles("ADMIN")).with(csrf())
        .param("nome", "Nível " + numero).param("numero", String.valueOf(numero)).param("pontos", String.valueOf(pontos))
        .param("premio", "Selo " + numero).param("selo", selo);
    mvc.perform(pedido).andExpect(erroEsperado == null ? flash().attribute("msg", "VIP " + numero + " criado.")
        : flash().attribute("erro", org.hamcrest.Matchers.containsString(erroEsperado)));
  }

  @Test
  void adminKeepsNumbersUniqueAndPointsInOrderAndTheAccountSeesNumberSeloAndBenefits() throws Exception {
    niveis.findAll().forEach(n -> n.ativo = false);
    List<Integer> usados = niveis.findAll().stream().map(n -> n.numero).toList();
    var livres = IntStream.rangeClosed(1, 15).filter(i -> !usados.contains(i)).boxed().toList();
    assertTrue(livres.size() >= 2, "o teste precisa de dois números livres");
    int menor = livres.get(0), maior = livres.get(livres.size() - 1);
    long base = niveis.findAll().stream().mapToLong(n -> n.pontos).max().orElse(0) + 1000;

    criar(maior, base + 500, "RUBI", null);
    criar(maior, base + 900, "", "Já existe um VIP " + maior);
    criar(menor, base + 600, "OURO", "precisa de menos pontos");
    criar(16, base, "", "de 1 a 15");
    criar(menor, base + 100, "OURO", null);

    mvc.perform(post("/admin/fidelidade/beneficio").with(user("admin").roles("ADMIN")).with(csrf())
        .param("nome", "Atendimento prioritário").param("vipMinimo", "8").param("exemplo", "true"))
        .andExpect(flash().attribute("msg", "Benefício criado."));

    var u = new Usuario(); u.setNome("Cliente VIP"); u.setEmail("vip-numerado@example.test"); u.setSenha("hashed-test");
    TestCpf.titular(u);
    usuarios.saveAndFlush(u);
    vip.creditar(u.getId(), "EVENTO-VIP", base + 200, null);
    var perfil = vip.perfil(u.getEmail());
    assertEquals(menor, perfil.get("vip"));
    assertEquals("VIP " + menor, perfil.get("nivel"));
    assertEquals("OURO", vip.vipPublico(u.getId()).selo());
    @SuppressWarnings("unchecked")
    var lista = (List<java.util.Map<String, Object>>) perfil.get("beneficios");
    assertTrue(lista.stream().anyMatch(b -> "Atendimento prioritário".equals(b.get("nome")) && Integer.valueOf(8).equals(b.get("vipMinimo"))
        && Boolean.TRUE.equals(b.get("exemplo"))));
    assertFalse(beneficios.findAll().isEmpty());
  }
}
