package com.paulo.ecommerce.model;

import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import jakarta.validation.constraints.Size;
import java.util.List;

@Entity
@Table(name = "usuarios")
@EntityListeners(Cifrados.IndiceCpf.class)
public class Usuario extends BaseEntity {
  private Long avatarPasse;
  private Long badgePasse;

  /** Foto de perfil (etapa D4): nome do arquivo em storage/perfis; só o dono vê. */
  @Column(name = "foto_perfil", length = 80)
  private String fotoPerfil;

  public String getFotoPerfil() { return fotoPerfil; }
  public void setFotoPerfil(String value) { fotoPerfil = value; }

  public Long getAvatarPasse() {
    return avatarPasse;
  }

  public void setAvatarPasse(Long id) {
    avatarPasse = id;
  }

  public Long getBadgePasse() {
    return badgePasse;
  }

  public void setBadgePasse(Long id) {
    badgePasse = id;
  }

  private String temaPasse;

  public String getTemaPasse() {
    return temaPasse;
  }

  public void setTemaPasse(String value) {
    temaPasse = value;
  }

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @NotBlank(message = "Nome é obrigatório")
  @Size(min = 2, max = 100, message = "Nome deve ter entre 2 e 100 caracteres")
  @Column(nullable = false)
  private String nome;

  @Email(message = "E-mail inválido")
  @NotBlank(message = "E-mail é obrigatório")
  @Column(nullable = false, unique = true)
  private String email;

  @NotBlank(message = "Senha é obrigatória")
  @Size(min = 6, message = "A senha deve ter no mínimo 6 caracteres")
  @Column(nullable = false)
  private String senha;

  /** Somente dígitos, cifrado no banco. Não é exibido por inteiro fora do próprio cadastro. */
  @Convert(converter = Cifrados.Cpf.class)
  @Column(length = 200)
  private String cpf;

  /** Índice do CPF (HMAC): único por conta e usado na busca, sem guardar o CPF aberto. */
  @Column(name = "cpf_indice", length = 64, unique = true)
  private String cpfIndice;

  void definirCpfIndice(String indice) { cpfIndice = indice; }

  /** Momento em que o titular declarou ter 18 anos ou mais. */
  @Column(name = "maioridade_declarada_em")
  private java.time.LocalDateTime maioridadeDeclaradaEm;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private Role role = Role.CLIENTE;

  /** Consentimento para e-mails de favorito com desconto; null = não quer receber. */
  @Column(name = "aviso_desconto_em")
  private java.time.LocalDateTime avisoDescontoEm;

  public java.time.LocalDateTime getAvisoDescontoEm() { return avisoDescontoEm; }
  public void setAvisoDescontoEm(java.time.LocalDateTime value) { avisoDescontoEm = value; }

  /** Quando o cliente abriu o link enviado ao e-mail do cadastro; null = ainda não confirmou. */
  @Column(name = "email_confirmado_em")
  private java.time.LocalDateTime emailConfirmadoEm;

  public java.time.LocalDateTime getEmailConfirmadoEm() {
    return emailConfirmadoEm;
  }

  public void setEmailConfirmadoEm(java.time.LocalDateTime value) {
    emailConfirmadoEm = value;
  }

  /** Tutorial do passe: quando foi encerrado, se foi concluído ou pulado e até que passo a pessoa foi. */
  @Column(name = "tutorial_passe_em")
  private java.time.LocalDateTime tutorialPasseEm;

  @Column(name = "tutorial_passe_resultado", length = 12)
  private String tutorialPasseResultado;

  @Column(name = "tutorial_passe_passo")
  private Short tutorialPassePasso;

  public java.time.LocalDateTime getTutorialPasseEm() { return tutorialPasseEm; }
  public String getTutorialPasseResultado() { return tutorialPasseResultado; }
  public Short getTutorialPassePasso() { return tutorialPassePasso; }

  public void encerrarTutorialPasse(String resultado, int passo, java.time.LocalDateTime quando) {
    tutorialPasseEm = quando;
    tutorialPasseResultado = resultado;
    tutorialPassePasso = (short) passo;
  }

  /** Versão dos termos de uso/política de privacidade aceita pelo titular, e quando. */
  @Column(name = "termos_versao", length = 40)
  private String termosVersao;

  @Column(name = "termos_aceitos_em")
  private java.time.LocalDateTime termosAceitosEm;

  /** Conta bloqueada pelo admin não consegue entrar; o histórico é preservado. */
  @Column(nullable = false)
  private boolean bloqueado;

  @Column(name = "bloqueado_em")
  private java.time.LocalDateTime bloqueadoEm;

  @Column(name = "bloqueado_por")
  private String bloqueadoPor;

  @Column(name = "bloqueio_motivo", length = 300)
  private String bloqueioMotivo;

  /** Preenchido quando o titular excluiu a conta; os dados pessoais já foram apagados. */
  @Column(name = "excluida_em")
  private java.time.LocalDateTime excluidaEm;

  public java.time.LocalDateTime getExcluidaEm() { return excluidaEm; }

  /** Apaga o que identifica o titular. O registro fica para os pedidos, que a lei manda guardar. */
  public void anonimizar(String emailInvalido, String senhaInutil) {
    nome = "Cliente";
    email = emailInvalido;
    senha = senhaInutil;
    cpf = null;
    avatarPasse = null;
    badgePasse = null;
    fotoPerfil = null;
    nomeExibicao = null;
    perfilPublico = false;
    moldura = null;
    emailConfirmadoEm = null;
    avisoDescontoEm = null;
    excluidaEm = java.time.LocalDateTime.now();
    bloquear("Titular", "Conta excluída pelo titular");
  }

  // Perfil público (V48): o endereço usa um código aleatório, nunca o id nem o e-mail.
  private static final java.security.SecureRandom SORTEIO_CODIGO = new java.security.SecureRandom();
  private static final String LETRAS_CODIGO = "abcdefghjkmnpqrstuvwxyz23456789";

  @Column(name = "perfil_codigo", nullable = false, unique = true, length = 12)
  private String perfilCodigo = novoCodigoPerfil();
  @Column(name = "nome_exibicao", length = 24)
  private String nomeExibicao;
  @Column(name = "perfil_publico", nullable = false)
  private boolean perfilPublico = true;
  @Column(length = 20)
  private String moldura;

  private static String novoCodigoPerfil() {
    var codigo = new StringBuilder(10);
    for (int i = 0; i < 10; i++) codigo.append(LETRAS_CODIGO.charAt(SORTEIO_CODIGO.nextInt(LETRAS_CODIGO.length())));
    return codigo.toString();
  }

  public String getPerfilCodigo() { return perfilCodigo; }
  public String getNomeExibicao() { return nomeExibicao; }
  public boolean isPerfilPublico() { return perfilPublico; }
  public String getMoldura() { return moldura; }

  /** Valores já validados por {@code PerfilPublicoService}. */
  public void definirPerfilPublico(String nomeExibicao, boolean publico, String moldura) {
    this.nomeExibicao = nomeExibicao;
    this.perfilPublico = publico;
    this.moldura = moldura;
  }

  public void removerNomeExibicao() { nomeExibicao = null; }

  public boolean isBloqueado() { return bloqueado; }
  public java.time.LocalDateTime getBloqueadoEm() { return bloqueadoEm; }
  public String getBloqueadoPor() { return bloqueadoPor; }
  public String getBloqueioMotivo() { return bloqueioMotivo; }

  public void bloquear(String admin, String motivo) {
    this.bloqueado = true;
    this.bloqueadoEm = java.time.LocalDateTime.now();
    this.bloqueadoPor = admin;
    this.bloqueioMotivo = motivo;
  }

  public void desbloquear() {
    this.bloqueado = false;
    this.bloqueadoEm = null;
    this.bloqueadoPor = null;
    this.bloqueioMotivo = null;
  }

  public String getTermosVersao() { return termosVersao; }
  public java.time.LocalDateTime getTermosAceitosEm() { return termosAceitosEm; }

  public void aceitarTermos(String versao) {
    this.termosVersao = versao;
    this.termosAceitosEm = java.time.LocalDateTime.now();
  }

  public String getCpf() { return cpf; }
  public void setCpf(String cpf) { this.cpf = cpf; }
  public java.time.LocalDateTime getMaioridadeDeclaradaEm() { return maioridadeDeclaradaEm; }
  public void setMaioridadeDeclaradaEm(java.time.LocalDateTime quando) { this.maioridadeDeclaradaEm = quando; }

  /** CPF informado e maioridade declarada (sem considerar os termos; ver CadastroTitular). */
  public boolean cadastroCompleto() {
    return cpf != null && maioridadeDeclaradaEm != null;
  }

  @OneToMany(mappedBy = "usuario", cascade = CascadeType.ALL)
  private List<Pedido> pedidos;

  /** ADMIN é o dono (tudo). OPERACAO, ATENDIMENTO e CATALOGO são a equipe; o que cada um abre está em AcessoEquipe. */
  public enum Role {
    ADMIN("Dono"),
    CLIENTE("Cliente"),
    OPERACAO("Operação"),
    ATENDIMENTO("Atendimento"),
    CATALOGO("Catálogo");

    private final String rotulo;
    Role(String rotulo) { this.rotulo = rotulo; }
    public String rotulo() { return rotulo; }
    public boolean equipe() { return this != CLIENTE; }
    public static final java.util.List<Role> EQUIPE = java.util.List.of(ADMIN, OPERACAO, ATENDIMENTO, CATALOGO);
  }

  // Getters e Setters
  public Long getId() {
    return id;
  }

  public void setId(Long id) {
    this.id = id;
  }

  public String getNome() {
    return nome;
  }

  public void setNome(String nome) {
    this.nome = nome;
  }

  public String getEmail() {
    return email;
  }

  public void setEmail(String email) {
    this.email = email;
  }

  public String getSenha() {
    return senha;
  }

  public void setSenha(String senha) {
    this.senha = senha;
  }

  public Role getRole() {
    return role;
  }

  public void setRole(Role role) {
    this.role = role;
  }

  public List<Pedido> getPedidos() {
    return pedidos;
  }

  public void setPedidos(List<Pedido> pedidos) {
    this.pedidos = pedidos;
  }
}
