package com.paulo.ecommerce.service;

import com.paulo.ecommerce.model.*;
import com.paulo.ecommerce.repository.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Marketplace de demonstração (etapa 7, só com DEMO_DATA_ENABLED): uma loja parceira de exemplo e 6 produtos reais
 * vendidos no Mercado Livre, com nome, marca, ficha técnica e preço de referência parecidos (dezembro de 2026).
 * A descrição é escrita pela LEVEL e a foto é uma ilustração marcada "EXEMPLO" (nada copiado dos anúncios).
 * A conta da loja não tem senha utilizável: o painel do vendedor se testa com uma conta própria em /conta/vender.
 */
@Service
public class MarketplaceDemoService {
  static final String EMAIL = "loja-parceira.exemplo@level.local";
  private final UsuarioRepository usuarios;
  private final VendedorRepository vendedores;
  private final CategoriaRepository categorias;
  private final ProdutoRepository produtos;
  private final EstoqueService estoque;
  private final Cifra cifra;
  private final PasswordEncoder senhas;

  public MarketplaceDemoService(UsuarioRepository usuarios, VendedorRepository vendedores, CategoriaRepository categorias,
      ProdutoRepository produtos, EstoqueService estoque, Cifra cifra, PasswordEncoder senhas) {
    this.usuarios = usuarios;
    this.vendedores = vendedores;
    this.categorias = categorias;
    this.produtos = produtos;
    this.estoque = estoque;
    this.cifra = cifra;
    this.senhas = senhas;
  }

  record Modelo(String sku, String nome, String marca, String modelo, String preco, int estoque, Produto.Envio envio,
      String imagem, String resumo, String descricao, String ficha, int garantia, String peso) {}

  static final List<Modelo> MODELOS = List.of(
      new Modelo("MKT-SUPERLIGHT2", "Mouse Gamer Sem Fio Logitech G PRO X SUPERLIGHT 2 Preto", "Logitech G", "PRO X SUPERLIGHT 2",
          "799.00", 12, Produto.Envio.LEVEL, "mkt-mouse",
          "60 g, sensor HERO 2 e até 95 horas de bateria",
          "Exemplo de anúncio de loja parceira. Mouse sem fio pensado para jogos competitivos: leve o bastante para movimentos rápidos e preciso nas viradas de mira. Conecta pelo receptor sem fio ou pelo cabo USB-C, que também recarrega. Ideal para quem joga FPS e quer menos peso na mão.",
          "Conexão: Sem fio (receptor) e cabo USB-C\nSensor: HERO 2\nResolução máxima: 32.000 DPI\nPeso: 60 g\nBateria: até 95 horas\nBotões: 5", 24, "0.25"),
      new Modelo("MKT-KUMARA", "Teclado Mecânico Gamer Redragon Kumara K552 RGB Switch Blue", "Redragon", "Kumara K552",
          "199.90", 20, Produto.Envio.VENDEDOR, "mkt-teclado",
          "Compacto sem teclado numérico, switch clicky e RGB",
          "Exemplo de anúncio de loja parceira. Teclado mecânico compacto, sem o bloco numérico, que libera espaço na mesa para o mouse. O switch azul tem clique audível e resposta firme. Iluminação RGB com efeitos e estrutura reforçada para o uso do dia a dia.",
          "Formato: Compacto (TKL, 87 teclas)\nSwitch: Outemu Blue\nIluminação: RGB\nConexão: USB com fio\nAnti-ghosting: Sim", 12, "0.95"),
      new Modelo("MKT-STINGER2", "Headset Gamer HyperX Cloud Stinger 2 Core P2 Preto", "HyperX", "Cloud Stinger 2 Core",
          "235.00", 15, Produto.Envio.VENDEDOR, "mkt-headset",
          "Drivers de 40 mm e microfone que silencia ao levantar",
          "Exemplo de anúncio de loja parceira. Headset leve para longas partidas, com som claro para ouvir passos e comunicação com o time. O microfone gira para cima e silencia sozinho. Funciona no PC, nos consoles e no celular pela entrada P2.",
          "Drivers: 40 mm\nConexão: P2 (3,5 mm)\nMicrofone: giratório, silencia ao levantar\nCompatibilidade: PC, consoles e celular", 12, "0.45"),
      new Modelo("MKT-DUALSENSE", "Controle Sem Fio Sony DualSense para PS5 Branco", "Sony", "DualSense",
          "399.00", 10, Produto.Envio.LEVEL, "mkt-controle",
          "Feedback háptico, gatilhos adaptáveis e microfone embutido",
          "Exemplo de anúncio de loja parceira. Controle sem fio do PS5 com vibração detalhada e gatilhos que mudam de resistência conforme o jogo. Tem microfone embutido e recarrega pelo cabo USB-C. Também conecta no PC por Bluetooth.",
          "Conexão: Bluetooth e USB-C\nVibração: feedback háptico\nGatilhos: adaptáveis\nMicrofone: embutido\nCompatibilidade: PS5 e PC", 12, "0.40"),
      new Modelo("MKT-24GS60F", "Monitor Gamer LG UltraGear 24GS60F 23,8\" Full HD IPS 180Hz 1ms", "LG", "UltraGear 24GS60F",
          "799.00", 6, Produto.Envio.VENDEDOR, "mkt-monitor",
          "180 Hz, 1 ms e painel IPS com HDR10",
          "Exemplo de anúncio de loja parceira. Monitor de 23,8 polegadas para quem quer imagem fluida sem gastar com resolução maior: 180 Hz deixam o movimento mais suave e o painel IPS mantém as cores fiéis em qualquer ângulo. Compatível com AMD FreeSync.",
          "Tela: 23,8\"\nResolução: 1920 x 1080 (Full HD)\nPainel: IPS\nTaxa de atualização: 180 Hz\nTempo de resposta: 1 ms (GtG)\nHDR: HDR10\nSincronização: AMD FreeSync", 12, "4.50"),
      new Modelo("MKT-G640", "Mousepad Gamer Logitech G640 Grande Tecido 46 x 40 cm", "Logitech G", "G640",
          "199.00", 25, Produto.Envio.LEVEL, "mkt-mousepad",
          "Grande, base de borracha e superfície de tecido",
          "Exemplo de anúncio de loja parceira. Mousepad grande que cabe mouse e teclado, com superfície de tecido para deslizar de forma estável e base de borracha que não sai do lugar. Bom para quem usa sensibilidade baixa e faz movimentos largos.",
          "Dimensões: 46 x 40 cm\nEspessura: 3 mm\nSuperfície: tecido\nBase: borracha", 0, "0.60"));

  @Transactional
  public void preparar() {
    var vendedor = vendedores.findByUsuarioEmail(EMAIL).orElseGet(this::criarLoja);
    var categoria = categorias.findByNomeIgnoreCase("Periféricos Gamer").orElseGet(() -> {
      var c = new Categoria();
      c.setNome("Periféricos Gamer");
      c.setDescricao("Mouses, teclados, headsets, controles e monitores.");
      return categorias.save(c);
    });
    for (var m : MODELOS) {
      if (produtos.findBySku(m.sku()).isPresent()) continue;
      var p = new Produto();
      p.setSku(m.sku());
      p.setNome(m.nome());
      p.setMarca(m.marca());
      p.setModelo(m.modelo());
      p.setDescricaoCurta(m.resumo());
      p.setDescricao(m.descricao());
      p.setFichaTecnica(m.ficha());
      p.setPreco(new BigDecimal(m.preco()));
      p.setEstoque(m.estoque());
      p.setPesoKg(new BigDecimal(m.peso()));
      p.setGarantiaMeses(m.garantia() == 0 ? null : m.garantia());
      p.setImagemUrl("/app/demo/" + m.imagem() + ".svg");
      p.setCategoria(categoria);
      p.setVendedor(vendedor);
      p.setEnvioPor(m.envio());
      p.setTipo(Produto.Tipo.FISICO);
      var salvo = produtos.save(p);
      estoque.registrar(salvo, salvo.getEstoque(), "ENTRADA", "Cadastro inicial (exemplo)", EMAIL);
    }
  }

  private Vendedor criarLoja() {
    var u = usuarios.findByEmail(EMAIL).orElseGet(() -> {
      var n = new Usuario();
      n.setNome("Loja Parceira (exemplo)");
      n.setEmail(EMAIL);
      n.setSenha(senhas.encode(java.util.UUID.randomUUID().toString())); // senha aleatória e descartada: sem login
      n.setRole(Usuario.Role.CLIENTE);
      n.setEmailConfirmadoEm(LocalDateTime.now());
      return usuarios.save(n);
    });
    String cnpj = cnpjDeExemplo();
    var v = new Vendedor();
    v.setUsuario(u);
    v.setCnpj(cnpj);
    v.setCnpjIndice(cifra.indice(Cifrados.CNPJ, cnpj));
    v.setRazaoSocial("Loja Parceira de Exemplo LTDA");
    v.setNomeLoja("Arena Parceira (exemplo)");
    v.setSlug("arena-parceira-exemplo");
    v.setDescricao("Exemplo: loja parceira fictícia para demonstrar o marketplace. Produtos reais, textos próprios e ilustrações de exemplo.");
    v.setRecebimento("exemplo-sem-conta-0000");
    v.setStatus(Vendedor.Status.APROVADO);
    v.setDecididoEm(LocalDateTime.now());
    v.setDecididoPor("demonstração");
    return vendedores.save(v);
  }

  /** CNPJ fictício com dígitos válidos, só para a loja de exemplo (nunca aparece na vitrine). */
  static String cnpjDeExemplo() {
    String base = "990000000001";
    for (int d = 0; d <= 99; d++) {
      String c = base + String.format("%02d", d);
      if (Cnpj.valido(c)) return c;
    }
    throw new IllegalStateException("CNPJ de exemplo inválido");
  }
}
