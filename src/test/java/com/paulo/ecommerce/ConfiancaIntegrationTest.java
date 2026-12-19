package com.paulo.ecommerce;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.paulo.ecommerce.model.*;
import com.paulo.ecommerce.repository.*;
import com.paulo.ecommerce.service.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/** Fotos do cliente, download dos dados e exclusão da conta. */
@SpringBootTest @AutoConfigureMockMvc @Transactional
class ConfiancaIntegrationTest {
  @TempDir static Path pasta;
  @DynamicPropertySource static void armazenamento(DynamicPropertyRegistry r) { r.add("app.storage-dir", pasta::toString); }
  @Autowired ProdutoRepository produtos;
  @Autowired UsuarioRepository usuarios;
  @Autowired com.paulo.ecommerce.service.Cifra cifra;
  @Autowired PedidoService pedidos;
  @Autowired AnexoClienteRepository anexos;
  @Autowired PedidoAtendimentoRepository mensagens;
  @Autowired PasswordEncoder senhas;
  @Autowired jakarta.persistence.EntityManager banco;
  @Autowired MockMvc mvc;
  Usuario ana, bia;

  @BeforeEach void contas() { ana = usuario("confia-ana@example.test"); bia = usuario("confia-bia@example.test"); }

  private Usuario usuario(String email) {
    var u = new Usuario(); u.setNome("Ana Sobrenome"); u.setEmail(email); u.setSenha(senhas.encode("teste-local-1!"));
    u.setRole(Usuario.Role.CLIENTE); TestCpf.titular(u); return usuarios.saveAndFlush(u);
  }

  private Pedido pedido(Usuario u) {
    var p = new Produto(); p.setNome("Produto confiança"); p.setPreco(BigDecimal.TEN); p.setEstoque(5); produtos.saveAndFlush(p);
    var f = new com.paulo.ecommerce.dto.CheckoutForm(); f.setNomeDestinatario("Ana Sobrenome"); f.setTelefoneContato("11999999999"); f.setCep("06400000");
    f.setLogradouro("Rua Teste"); f.setNumero("1"); f.setBairro("Centro"); f.setCidade("Barueri"); f.setUf("SP");
    var salvo = pedidos.finalizarPedidoApi(u.getEmail(), f, List.of(new com.paulo.ecommerce.dto.api.CheckoutItemRequest(p.getId(), 1)), java.util.UUID.randomUUID().toString());
    banco.flush(); return salvo;
  }

  private MockHttpServletRequestBuilder como(Usuario u, MockHttpServletRequestBuilder r) {
    return r.with(user(u.getEmail()).roles("CLIENTE")).with(csrf()).contentType(MediaType.APPLICATION_JSON);
  }

  private long foto(Usuario u) throws Exception {
    var bytes = new ByteArrayOutputStream(); ImageIO.write(new BufferedImage(20, 20, BufferedImage.TYPE_INT_RGB), "jpg", bytes);
    String json = mvc.perform(multipart("/api/account/photos").file(new MockMultipartFile("foto", "x.jpg", "image/jpeg", bytes.toByteArray()))
        .with(user(u.getEmail()).roles("CLIENTE")).with(csrf())).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    return new ObjectMapper().readTree(json).get("id").asLong();
  }

  @Test void photosBelongToTheMessageAndOnlyOwnerOrAdminSeeThem() throws Exception {
    var p = pedido(ana); long id = foto(ana); long alheia = foto(bia);
    String url = "/api/account/orders/" + p.getId() + "/operation/messages";
    String corpo = "{\"mensagem\":\"Veja a foto\",\"chave\":\"foto-0000001\",\"fotos\":[" + id + "]}";
    mvc.perform(como(ana, post(url)).content(corpo)).andExpect(status().isOk());
    mvc.perform(como(ana, post(url)).content(corpo)).andExpect(status().isOk());
    mvc.perform(como(ana, get("/api/account/orders/" + p.getId() + "/operation"))).andExpect(jsonPath("$.mensagens.length()").value(1))
        .andExpect(jsonPath("$.mensagens[0].fotos[0]").value(id));
    mvc.perform(como(ana, get("/api/account/photos/" + id))).andExpect(status().isOk()).andExpect(content().contentType("image/jpeg"));
    mvc.perform(como(bia, get("/api/account/photos/" + id))).andExpect(status().isNotFound());
    mvc.perform(get("/api/account/photos/" + id)).andExpect(status().isUnauthorized());
    mvc.perform(get("/api/account/photos/" + id).with(user("adm@example.test").roles("ADMIN"))).andExpect(status().isOk());
    mvc.perform(get("/admin/pedidos/" + p.getId()).with(user("adm@example.test").roles("ADMIN"))).andExpect(status().isOk())
        .andExpect(content().string(org.hamcrest.Matchers.containsString("/api/account/photos/" + id)));
    for (long invalida : new long[] {alheia, id})
      mvc.perform(como(ana, post(url)).content("{\"mensagem\":\"Outra mensagem\",\"chave\":\"foto-000000" + invalida + "x\",\"fotos\":[" + invalida + "]}"))
          .andExpect(status().isBadRequest());
  }

  @Test void onlyRealImagesAreAccepted() throws Exception {
    mvc.perform(multipart("/api/account/photos").file(new MockMultipartFile("foto", "x.jpg", "image/jpeg", "<script>".getBytes()))
        .with(user(ana.getEmail()).roles("CLIENTE")).with(csrf())).andExpect(status().isBadRequest());
  }

  @Test void customerDownloadsOnlyTheirOwnData() throws Exception {
    var p = pedido(ana); pedido(bia);
    mvc.perform(como(ana, get("/api/account/data"))).andExpect(status().isOk())
        .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString("attachment")))
        .andExpect(jsonPath("$.cadastro.email").value(ana.getEmail())).andExpect(jsonPath("$.cadastro.senha").doesNotExist())
        .andExpect(jsonPath("$.pedidos.length()").value(1)).andExpect(jsonPath("$.pedidos[0].numero").value(p.getNumero()));
  }

  private org.springframework.test.web.servlet.ResultActions excluir(Usuario u, String senha) throws Exception {
    return mvc.perform(como(u, post("/api/account/deletion")).content("{\"senha\":\"" + senha + "\"}"));
  }

  @Test void deletionWaitsForOpenOrdersAndThenErasesPersonalData() throws Exception {
    var p = pedido(ana); String email = ana.getEmail(); String cpf = ana.getCpf();
    foto(ana);
    mvc.perform(como(ana, post("/api/account/orders/" + p.getId() + "/operation/messages")).content("{\"mensagem\":\"Oi, loja\",\"chave\":\"nota-0000001\"}")).andExpect(status().isOk());
    mvc.perform(como(ana, get("/api/account/deletion"))).andExpect(jsonPath("$.pendencias.length()").value(1));
    excluir(ana, "teste-local-1!").andExpect(status().isBadRequest());
    pedidos.cancelarPedido(p.getId(), email); banco.flush();
    excluir(ana, "errada-000!").andExpect(status().isBadRequest());
    excluir(ana, "teste-local-1!").andExpect(status().isNoContent());
    banco.flush(); banco.clear();
    var u = usuarios.findById(ana.getId()).orElseThrow();
    assertEquals("Cliente", u.getNome()); assertNull(u.getCpf()); assertTrue(u.isBloqueado()); assertNotNull(u.getExcluidaEm());
    assertTrue(usuarios.findByEmail(email).isEmpty()); assertFalse(usuarios.existsByCpfIndice(cifra.indice(com.paulo.ecommerce.model.Cifrados.CPF, cpf)));
    assertTrue(anexos.findByUsuarioId(u.getId()).isEmpty());
    assertTrue(mensagens.findAll().stream().noneMatch(m -> email.equals(m.autor)));
    assertTrue(pedidos.buscarPorIdDoUsuario(p.getId(), u.getEmail()).getEnderecoEntrega().contains("Rua Teste"));
    assertEquals(0L, banco.createNativeQuery("select count(*) from pedidos where criado_por = :e or atualizado_por = :e", Long.class).setParameter("e", email).getSingleResult());
  }
}
