package com.paulo.ecommerce.service;

import com.paulo.ecommerce.model.Cifrados;
import com.paulo.ecommerce.model.Vendedor;
import com.paulo.ecommerce.model.Vendedor.Status;
import com.paulo.ecommerce.repository.UsuarioRepository;
import com.paulo.ecommerce.repository.VendedorRepository;
import java.text.Normalizer;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cadastro e aprovação de vendedores terceiros (marketplace, etapa 1). Decidido em 22/12/2026: só CNPJ (MEI
 * incluso) e o dono aprova antes do primeiro anúncio. Cada decisão avisa o vendedor no Correio.
 */
@Service
public class VendedorService {
  private final VendedorRepository vendedores;
  private final UsuarioRepository usuarios;
  private final Cifra cifra;
  private final NotificacaoService notificacoes;
  private final VendedorAnuncioService anuncios;

  public VendedorService(VendedorRepository vendedores, UsuarioRepository usuarios, Cifra cifra,
      NotificacaoService notificacoes, VendedorAnuncioService anuncios) {
    this.vendedores = vendedores;
    this.usuarios = usuarios;
    this.cifra = cifra;
    this.notificacoes = notificacoes;
    this.anuncios = anuncios;
  }

  public record Cadastro(String cnpj, String razaoSocial, String nomeLoja, String descricao, String telefone,
      String recebimento) {}

  /** O que o próprio vendedor vê: o CNPJ completo é dele, o recebimento aparece só no fim. */
  public record Situacao(Long id, String status, String statusRotulo, String motivo, String nomeLoja, String slug,
      String razaoSocial, String cnpj, String descricao, String telefone, String recebimentoFinal,
      LocalDateTime criadoEm, LocalDateTime decididoEm, boolean lojaOficial) {
    static Situacao de(Vendedor v) {
      return new Situacao(v.getId(), v.getStatus().name(), v.getStatus().getRotulo(), v.getMotivo(), v.getNomeLoja(),
          v.getSlug(), v.getRazaoSocial(), Cnpj.formatar(v.getCnpj()), v.getDescricao(), v.getTelefone(),
          finalDe(v.getRecebimento()), v.getCriadoEm(), v.getDecididoEm(), v.isLojaOficial());
    }
  }

  static String finalDe(String recebimento) {
    if (recebimento == null || recebimento.isBlank()) return "";
    String limpo = recebimento.strip();
    return "•••• " + limpo.substring(Math.max(0, limpo.length() - 4));
  }

  @Transactional(readOnly = true)
  public Optional<Situacao> situacao(String email) {
    return vendedores.findByUsuarioEmail(email).map(Situacao::de);
  }

  @Transactional(readOnly = true)
  public Optional<Vendedor> aprovado(String email) {
    return vendedores.findByUsuarioEmail(email).filter(Vendedor::aprovado);
  }

  /**
   * Pedido de cadastro, ou reenvio depois de recusado. Pendente e aprovado não mudam por aqui (o aprovado edita
   * a loja no painel, na etapa 2).
   */
  @Transactional
  public Situacao solicitar(String email, Cadastro dados) {
    var usuario = usuarios.findLockedByEmail(email).orElseThrow(() -> new IllegalArgumentException("Conta não encontrada."));
    if (usuario.getRole() != com.paulo.ecommerce.model.Usuario.Role.CLIENTE)
      throw new IllegalArgumentException("Contas da equipe não podem vender no marketplace.");
    var existente = vendedores.findByUsuarioEmail(email);
    if (existente.isPresent() && existente.get().getStatus() != Status.RECUSADO)
      throw new IllegalArgumentException(existente.get().getStatus() == Status.SUSPENSO
          ? "Sua loja está suspensa. Fale com o atendimento." : "Você já tem um cadastro de vendedor.");

    String cnpj = Cnpj.limpar(dados.cnpj());
    if (!Cnpj.valido(cnpj)) throw new IllegalArgumentException("CNPJ inválido. Confira os 14 números.");
    String indice = cifra.indice(Cifrados.CNPJ, cnpj);
    Vendedor v = existente.orElseGet(Vendedor::new);
    if (!indice.equals(v.getCnpjIndice()) && vendedores.existsByCnpjIndice(indice))
      throw new IllegalArgumentException("Este CNPJ já tem cadastro de vendedor.");

    String razao = texto(dados.razaoSocial(), 3, 150, "Razão social");
    String nomeLoja = texto(dados.nomeLoja(), 3, 60, "Nome da loja");
    if (NomeExibicao.improprio(nomeLoja)) throw new IllegalArgumentException("Escolha outro nome para a loja.");
    String recebimento = texto(dados.recebimento(), 5, 300, "Dados para receber (chave Pix ou banco, agência e conta)");
    String descricao = opcional(dados.descricao(), 500);
    String telefone = opcional(dados.telefone(), 20);
    if (telefone != null && !telefone.matches("[0-9 ()+-]{8,20}")) throw new IllegalArgumentException("Telefone inválido.");

    v.setUsuario(usuario);
    v.setCnpj(cnpj);
    v.setCnpjIndice(indice);
    v.setRazaoSocial(razao);
    if (!nomeLoja.equals(v.getNomeLoja())) v.setSlug(slugLivre(nomeLoja));
    v.setNomeLoja(nomeLoja);
    v.setDescricao(descricao);
    v.setTelefone(telefone);
    v.setRecebimento(recebimento);
    v.setStatus(Status.PENDENTE);
    v.setMotivo(null);
    v.setDecididoEm(null);
    v.setDecididoPor(null);
    return Situacao.de(vendedores.save(v));
  }

  // ── Admin ───────────────────────────────────────────

  public record Linha(Long id, String nomeLoja, String razaoSocial, String cnpj, String email, String status,
      String statusRotulo, String motivo, LocalDateTime criadoEm, LocalDateTime decididoEm, String decididoPor,
      boolean lojaOficial, String recebimentoFinal, String telefone, String descricao) {}

  @Transactional(readOnly = true)
  public List<Linha> listar(Status filtro) {
    var lista = filtro == null ? vendedores.findAllByOrderByCriadoEmDesc() : vendedores.findByStatusOrderByCriadoEmAsc(filtro);
    return lista.stream().map(v -> new Linha(v.getId(), v.getNomeLoja(), v.getRazaoSocial(), Cnpj.formatar(v.getCnpj()),
        v.getUsuario().getEmail(), v.getStatus().name(), v.getStatus().getRotulo(), v.getMotivo(), v.getCriadoEm(),
        v.getDecididoEm(), v.getDecididoPor(), v.isLojaOficial(), finalDe(v.getRecebimento()), v.getTelefone(),
        v.getDescricao())).toList();
  }

  @Transactional(readOnly = true)
  public long pendentes() { return vendedores.countByStatus(Status.PENDENTE); }

  @Transactional
  public void aprovar(Long id, String admin) {
    var v = buscar(id);
    if (v.getStatus() != Status.PENDENTE && v.getStatus() != Status.SUSPENSO)
      throw new IllegalArgumentException("Só um cadastro em análise ou suspenso pode ser aprovado.");
    boolean voltando = v.getStatus() == Status.SUSPENSO;
    decidir(v, Status.APROVADO, null, admin);
    if (voltando) anuncios.reexibirTudo(v.getId());
    notificacoes.registrar(v.getUsuario().getId(), "Sua loja foi aprovada",
        "A loja " + v.getNomeLoja() + " já pode anunciar no marketplace da LEVEL.", "/vendedor");
  }

  @Transactional
  public void recusar(Long id, String motivo, String admin) {
    var v = buscar(id);
    if (v.getStatus() != Status.PENDENTE) throw new IllegalArgumentException("Só um cadastro em análise pode ser recusado.");
    decidir(v, Status.RECUSADO, texto(motivo, 5, 200, "Motivo"), admin);
    notificacoes.registrar(v.getUsuario().getId(), "Cadastro de vendedor recusado",
        "Motivo: " + v.getMotivo() + " Você pode corrigir e enviar de novo.", "/conta/vender");
  }

  @Transactional
  public void suspender(Long id, String motivo, String admin) {
    var v = buscar(id);
    if (v.getStatus() != Status.APROVADO) throw new IllegalArgumentException("Só uma loja aprovada pode ser suspensa.");
    decidir(v, Status.SUSPENSO, texto(motivo, 5, 200, "Motivo"), admin);
    anuncios.ocultarTudo(v.getId());
    notificacoes.registrar(v.getUsuario().getId(), "Sua loja foi suspensa",
        "Motivo: " + v.getMotivo() + " Seus anúncios saíram da loja.", "/conta/vender");
  }

  @Transactional
  public void lojaOficial(Long id, boolean oficial) {
    var v = buscar(id);
    if (oficial && !v.aprovado()) throw new IllegalArgumentException("Só uma loja aprovada pode ser oficial.");
    v.setLojaOficial(oficial);
  }

  private Vendedor buscar(Long id) {
    return vendedores.findById(id).orElseThrow(() -> new IllegalArgumentException("Vendedor não encontrado."));
  }

  private static void decidir(Vendedor v, Status status, String motivo, String admin) {
    v.setStatus(status);
    v.setMotivo(motivo);
    v.setDecididoEm(LocalDateTime.now());
    v.setDecididoPor(admin);
  }

  private String slugLivre(String nome) {
    String base = Normalizer.normalize(nome, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
        .toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("(^-|-$)", "");
    if (base.isEmpty()) base = "loja";
    if (base.length() > 60) base = base.substring(0, 60);
    String slug = base;
    for (int i = 2; vendedores.existsBySlug(slug); i++) slug = base + "-" + i;
    return slug;
  }

  private static String texto(String valor, int min, int max, String campo) {
    String limpo = valor == null ? "" : valor.strip().replaceAll("\\s+", " ");
    if (limpo.length() < min || limpo.length() > max)
      throw new IllegalArgumentException(campo + ": de " + min + " a " + max + " caracteres.");
    return limpo;
  }

  private static String opcional(String valor, int max) {
    if (valor == null || valor.isBlank()) return null;
    String limpo = valor.strip();
    if (limpo.length() > max) throw new IllegalArgumentException("Texto acima de " + max + " caracteres.");
    return limpo;
  }
}
