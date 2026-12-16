package com.paulo.ecommerce;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.paulo.ecommerce.model.Produto;
import com.paulo.ecommerce.model.Usuario;
import com.paulo.ecommerce.repository.ProdutoRepository;
import com.paulo.ecommerce.repository.UsuarioRepository;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** Titular da conta: adulto responsável com CPF único; contas antigas completam antes de comprar. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class CadastroTitularIntegrationTest {
  @Autowired MockMvc mvc;
  @Autowired UsuarioRepository usuarios;
  @Autowired ProdutoRepository produtos;

  private String cadastro(String email, String cpf, boolean maioridade) {
    return "{\"nome\":\"Cliente titular\",\"email\":\"" + email
        + "\",\"senha\":\"uma-senha-bem-longa-1\",\"cpf\":\"" + cpf + "\",\"maioridade\":" + maioridade + ",\"aceiteTermos\":true}";
  }

  private org.springframework.test.web.servlet.ResultActions registrar(String json) throws Exception {
    return mvc.perform(post("/api/auth/register").with(csrf()).contentType("application/json").content(json));
  }

  @Test
  void registrationRequiresValidUniqueCpfAndAdulthood() throws Exception {
    String cpf = TestCpf.novo();
    String pontuado = cpf.substring(0, 3) + "." + cpf.substring(3, 6) + "." + cpf.substring(6, 9) + "-" + cpf.substring(9);

    registrar(cadastro("menor@example.test", cpf, false))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("18 anos")));
    registrar(cadastro("invalido@example.test", "123.456.789-00", true))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("Informe um CPF válido."));
    registrar(cadastro("titular@example.test", pontuado, true)).andExpect(status().isCreated());
    registrar(cadastro("segunda-conta@example.test", cpf, true))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("Este CPF já está cadastrado em outra conta."));

    var criado = usuarios.findByEmail("titular@example.test").orElseThrow();
    assertEquals(cpf, criado.getCpf());
    assertNotNull(criado.getMaioridadeDeclaradaEm());
    assertTrue(usuarios.findByEmail("menor@example.test").isEmpty());

    mvc.perform(get("/api/account/profile").with(user(criado.getEmail()).roles("CLIENTE")))
        .andExpect(jsonPath("$.cadastroCompleto").value(true))
        .andExpect(jsonPath("$.cpfMascarado").value("***." + cpf.substring(3, 6) + "." + cpf.substring(6, 9) + "-**"))
        .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString(cpf))));
  }

  @Test
  void legacyAccountMustCompleteRegistrationBeforeBuying() throws Exception {
    var antigo = new Usuario();
    antigo.setNome("Cliente antigo");
    antigo.setEmail("antigo@example.test");
    antigo.setSenha("hashed-test");
    usuarios.saveAndFlush(antigo);
    var p = new Produto();
    p.setNome("Produto titular");
    p.setPreco(new BigDecimal("30.00"));
    p.setEstoque(5);
    produtos.saveAndFlush(p);
    String pedido =
        "{\"idempotencyKey\":\"titular-checkout-001\",\"nome\":\"Cliente antigo\",\"telefone\":\"11999999999\","
            + "\"cep\":\"01001000\",\"endereco\":\"Rua teste\",\"numero\":\"10\",\"bairro\":\"Centro\","
            + "\"cidade\":\"São Paulo\",\"estado\":\"SP\",\"pagamento\":\"pix\",\"itens\":[{\"produtoId\":"
            + p.getId() + ",\"quantidade\":1}]}";
    var comoCliente = user(antigo.getEmail()).roles("CLIENTE");

    mvc.perform(get("/api/auth/me").with(comoCliente)).andExpect(jsonPath("$.cadastroCompleto").value(false));
    mvc.perform(post("/api/checkout/orders").with(comoCliente).with(csrf())
            .contentType("application/json").content(pedido))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("CADASTRO_INCOMPLETO"));
    assertEquals(5, produtos.findById(p.getId()).orElseThrow().getEstoque());

    mvc.perform(put("/api/account/cadastro").with(comoCliente).with(csrf())
            .contentType("application/json").content("{\"cpf\":\"" + TestCpf.novo() + "\",\"maioridade\":false,\"aceiteTermos\":true}"))
        .andExpect(status().isBadRequest());
    String cpf = TestCpf.novo();
    mvc.perform(put("/api/account/cadastro").with(comoCliente).with(csrf())
            .contentType("application/json").content("{\"cpf\":\"" + cpf + "\",\"maioridade\":true,\"aceiteTermos\":true}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.cadastroCompleto").value(true));
    mvc.perform(put("/api/account/cadastro").with(comoCliente).with(csrf())
            .contentType("application/json").content("{\"cpf\":\"" + TestCpf.novo() + "\",\"maioridade\":true,\"aceiteTermos\":true}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("Seu cadastro já está completo."));
    assertEquals(cpf, usuarios.findByEmail(antigo.getEmail()).orElseThrow().getCpf());

    mvc.perform(post("/api/checkout/orders").with(comoCliente).with(csrf())
            .contentType("application/json").content(pedido))
        .andExpect(status().isOk());
  }

  @Test
  void legacyFormSignupAlsoRequiresCpfAndAdulthood() throws Exception {
    mvc.perform(post("/auth/cadastro").with(csrf())
            .param("nome", "Sem CPF").param("email", "form-sem-cpf@example.test")
            .param("senha", "uma-senha-de-teste-1"))
        .andExpect(redirectedUrl("/cadastro?erro=true"));
    assertTrue(usuarios.findByEmail("form-sem-cpf@example.test").isEmpty());
  }
}
