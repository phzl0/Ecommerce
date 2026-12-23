package com.paulo.ecommerce;

import com.paulo.ecommerce.model.Categoria;
import com.paulo.ecommerce.model.Usuario;
import com.paulo.ecommerce.model.Vendedor;
import com.paulo.ecommerce.repository.CategoriaRepository;
import com.paulo.ecommerce.repository.UsuarioRepository;
import com.paulo.ecommerce.service.VendedorService;
import java.util.UUID;

/** Peças comuns aos testes do marketplace: conta, loja aprovada e categoria. */
final class MarketplaceTeste {
  private MarketplaceTeste() {}

  static Usuario conta(UsuarioRepository usuarios, Usuario.Role role) {
    var u = new Usuario(); u.setNome("Vera Vendedora"); u.setEmail("mkt-" + UUID.randomUUID() + "@example.test");
    u.setSenha("hashed-test"); u.setRole(role); TestCpf.titular(u); return usuarios.saveAndFlush(u);
  }

  static Vendedor lojaAprovada(UsuarioRepository usuarios, VendedorService vendedores,
      com.paulo.ecommerce.repository.VendedorRepository repo) {
    var u = conta(usuarios, Usuario.Role.CLIENTE);
    vendedores.solicitar(u.getEmail(), new VendedorService.Cadastro(MarketplaceVendedorIntegrationTest.cnpjNovo(),
        "Loja Teste LTDA", "Loja Numero " + MarketplaceTeste.sufixo(), null, null, "pix-teste-0000"));
    var v = repo.findByUsuarioEmail(u.getEmail()).orElseThrow();
    vendedores.aprovar(v.getId(), "dono@example.test");
    return repo.findById(v.getId()).orElseThrow();
  }

  static Categoria categoria(CategoriaRepository categorias, String percentual) {
    var c = new Categoria(); c.setNome("Mkt " + UUID.randomUUID()); c.setComissaoPercentual(new java.math.BigDecimal(percentual));
    return categorias.saveAndFlush(c);
  }

  /** Sufixo único só com consoantes: o filtro de nomes lê dígitos como letras disfarçadas e um número poderia formar palavrão. */
  static String sufixo() {
    String c = "bcdfghjklmnpqrstvwxz";
    var r = new java.util.Random();
    var b = new StringBuilder();
    for (int i = 0; i < 8; i++) b.append(c.charAt(r.nextInt(c.length())));
    return b.toString();
  }
}
