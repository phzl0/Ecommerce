package com.paulo.ecommerce.service;

import com.paulo.ecommerce.config.RateLimitConfig;
import com.paulo.ecommerce.exception.EmailJaCadastradoException;
import com.paulo.ecommerce.exception.RecursoNaoEncontradoException;
import com.paulo.ecommerce.model.Usuario;
import com.paulo.ecommerce.repository.UsuarioRepository;
import org.springframework.security.core.session.SessionInformation;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
public class UsuarioService {

  private final UsuarioRepository usuarioRepository;
  private final PasswordEncoder passwordEncoder;
  private final EmailService emailService;
  private final SessionRegistry sessoes;
  private final RateLimitConfig limiteTentativas;
  /** Conta a ação nas missões do passe depois de gravada (MissoesContaService). */
  @org.springframework.beans.factory.annotation.Autowired(required = false)
  private org.springframework.context.ApplicationEventPublisher eventosPasse;
  @org.springframework.beans.factory.annotation.Autowired private Cifra cifra;

  public UsuarioService(
      UsuarioRepository usuarioRepository,
      PasswordEncoder passwordEncoder,
      EmailService emailService,
      SessionRegistry sessoes,
      RateLimitConfig limiteTentativas) {
    this.usuarioRepository = usuarioRepository;
    this.passwordEncoder = passwordEncoder;
    this.emailService = emailService;
    this.sessoes = sessoes;
    this.limiteTentativas = limiteTentativas;
  }

  /**
   * Cria a conta de um cliente. O titular precisa ser maior de idade (declaração) e informar um
   * CPF válido que ainda não esteja em outra conta.
   */
  @Transactional
  public Usuario cadastrar(
      Usuario dados, String cpfInformado, boolean declaraMaioridade, boolean aceitaTermos) {
    String nome = dados.getNome().trim();
    String email = dados.getEmail().trim().toLowerCase(java.util.Locale.ROOT);
    validarSenha(dados.getSenha());
    String cpf = validarTitular(cpfInformado, declaraMaioridade);
    exigirAceite(aceitaTermos);
    if (nome.length() < 2 || nome.length() > 100)
      throw new IllegalArgumentException("Informe um nome de 2 a 100 caracteres.");
    if (email.length() > 254) throw new IllegalArgumentException("Informe um e-mail válido.");
    if (com.paulo.ecommerce.config.LocalDevelopmentConfig.ADMIN_EMAIL.equals(email)
        || usuarioRepository.existsByEmailIgnoreCase(email)) {
      throw new EmailJaCadastradoException(email);
    }

    Usuario novo = new Usuario();
    novo.setNome(nome);
    novo.setEmail(email);
    novo.setSenha(passwordEncoder.encode(dados.getSenha()));
    novo.setRole(Usuario.Role.CLIENTE);
    novo.setCpf(cpf);
    novo.setMaioridadeDeclaradaEm(java.time.LocalDateTime.now());
    novo.aceitarTermos(titular.versaoTermos());
    Usuario salvo = usuarioRepository.saveAndFlush(novo);
    emailService.enviarBoasVindas(salvo); // enviado após o commit
    confirmacaoEmail.enviar(salvo);
    return salvo;
  }

  public static final String REGRA_SENHA =
      "Use de 8 a 72 caracteres, com letras, números e pelo menos um caractere especial (ex.: ! @ # $ %).";

  /** Letras, números e um caractere especial; 8 caracteres a 72 bytes (limite do BCrypt). */
  public static void validarSenha(String senha) {
    if (senha == null || senha.isBlank() || senha.codePointCount(0, senha.length()) < 8
        || senha.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72
        || senha.codePoints().noneMatch(Character::isLetter)
        || senha.codePoints().noneMatch(Character::isDigit)
        || senha.codePoints().noneMatch(c -> !Character.isLetterOrDigit(c) && !Character.isWhitespace(c)))
      throw new IllegalArgumentException(REGRA_SENHA);
  }

  public Usuario buscarPorEmail(String email) {
    return usuarioRepository
        .findByEmail(email)
        .orElseThrow(() -> new RecursoNaoEncontradoException("Usuário", 0L));
  }

  public Usuario buscarPorId(Long id) {
    return usuarioRepository
        .findById(id)
        .orElseThrow(() -> new RecursoNaoEncontradoException("Usuário", id));
  }

  /**
   * Contas criadas antes da exigência de CPF completam o cadastro aqui. O CPF, uma vez gravado,
   * não é trocado por este caminho (correção só pelo atendimento).
   */
  @Transactional
  public Usuario completarCadastro(
      String email, String cpfInformado, boolean declaraMaioridade, boolean aceitaTermos) {
    Usuario usuario =
        usuarioRepository
            .findLockedByEmail(email)
            .orElseThrow(() -> new RecursoNaoEncontradoException("Usuário", 0L));
    if (titular.completo(usuario)) throw new IllegalArgumentException("Seu cadastro já está completo.");
    if (!declaraMaioridade)
      throw new IllegalArgumentException("A conta precisa ser de um adulto responsável (18 anos ou mais).");
    exigirAceite(aceitaTermos);
    if (usuario.getCpf() == null) {
      String cpf = validarTitular(cpfInformado, true);
      usuario.setCpf(cpf);
    }
    if (usuario.getMaioridadeDeclaradaEm() == null)
      usuario.setMaioridadeDeclaradaEm(java.time.LocalDateTime.now());
    usuario.aceitarTermos(titular.versaoTermos());
    if (eventosPasse != null) eventosPasse.publishEvent(AcaoPasseEvento.conta(email));
    try {
      return usuarioRepository.saveAndFlush(usuario);
    } catch (org.springframework.dao.DataIntegrityViolationException corrida) {
      throw new IllegalArgumentException(CPF_EM_USO);
    }
  }

  @org.springframework.beans.factory.annotation.Autowired private CadastroTitular titular;
  @org.springframework.beans.factory.annotation.Autowired private ConfirmacaoEmailService confirmacaoEmail;

  private static void exigirAceite(boolean aceitaTermos) {
    if (!aceitaTermos)
      throw new IllegalArgumentException("Para criar a conta, aceite os Termos de uso e a Política de privacidade.");
  }

  private static final String CPF_EM_USO = "Este CPF já está cadastrado em outra conta.";

  private String validarTitular(String cpfInformado, boolean declaraMaioridade) {
    if (!declaraMaioridade)
      throw new IllegalArgumentException("A conta precisa ser de um adulto responsável (18 anos ou mais).");
    String cpf = Cpf.normalizar(cpfInformado);
    if (usuarioRepository.existsByCpfIndice(cifra.indice(com.paulo.ecommerce.model.Cifrados.CPF, cpf))) throw new IllegalArgumentException(CPF_EM_USO);
    return cpf;
  }

  /**
   * Atualiza nome e, opcionalmente, a senha. Trocar a senha exige a senha atual e, depois do
   * commit, encerra as outras sessões do usuário (a sessão {@code sessaoAtualId} continua ativa).
   */
  @Transactional
  public Usuario atualizarPerfil(
      Long id, String nome, String novaSenha, String senhaAtual, String sessaoAtualId) {
    Usuario usuario = buscarPorId(id);
    boolean trocaSenha = novaSenha != null && !novaSenha.isBlank();
    if (trocaSenha) {
      String chaveLimite = "troca-senha:" + usuario.getId();
      if (limiteTentativas.isBlockeado(chaveLimite))
        throw new IllegalArgumentException(
            "Muitas tentativas com a senha atual incorreta. Aguarde 15 minutos.");
      if (senhaAtual == null
          || senhaAtual.isBlank()
          || !passwordEncoder.matches(senhaAtual, usuario.getSenha())) {
        limiteTentativas.registrarTentativaFalha(chaveLimite);
        throw new IllegalArgumentException("Senha atual incorreta.");
      }
      limiteTentativas.resetar(chaveLimite);
      validarSenha(novaSenha);
    }
    if (nome != null) {
      nome = nome.trim();
      if (nome.length() < 2 || nome.length() > 100)
        throw new IllegalArgumentException("Nome deve ter entre 2 e 100 caracteres.");
      usuario.setNome(nome);
    }
    if (trocaSenha) {
      usuario.setSenha(passwordEncoder.encode(novaSenha));
      String email = usuario.getEmail();
      Runnable encerrarOutras = () -> encerrarOutrasSessoes(email, sessaoAtualId);
      if (TransactionSynchronizationManager.isSynchronizationActive()) {
        TransactionSynchronizationManager.registerSynchronization(
            new TransactionSynchronization() {
              @Override
              public void afterCommit() {
                encerrarOutras.run();
              }
            });
      } else {
        encerrarOutras.run();
      }
    }
    return usuarioRepository.save(usuario);
  }

  private void encerrarOutrasSessoes(String email, String sessaoAtualId) {
    sessoes.getAllPrincipals().stream()
        .filter(p -> p instanceof UserDetails details && email.equals(details.getUsername()))
        .flatMap(p -> sessoes.getAllSessions(p, false).stream())
        .filter(sessao -> !sessao.getSessionId().equals(sessaoAtualId))
        .forEach(SessionInformation::expireNow);
  }
}
