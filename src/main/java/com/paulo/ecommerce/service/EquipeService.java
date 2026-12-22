package com.paulo.ecommerce.service;

import com.paulo.ecommerce.model.Usuario;
import com.paulo.ecommerce.model.Usuario.Role;
import com.paulo.ecommerce.repository.UsuarioRepository;
import java.util.List;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Equipe do admin, gerida só pelo dono. Conta nova recebe um convite e cria a senha em "Esqueci minha
 * senha"; conta de cliente que entra na equipe continua comprando na loja. Mudar a função ou tirar da
 * equipe encerra as sessões da pessoa na hora (a função vale a partir do próximo login).
 */
@Service
public class EquipeService {
  private static final Logger log = LoggerFactory.getLogger(EquipeService.class);
  private final UsuarioRepository usuarios;
  private final PasswordEncoder senhas;
  private final SessionRegistry sessoes;
  private final EmailEquipe emails;

  public EquipeService(UsuarioRepository usuarios, PasswordEncoder senhas, SessionRegistry sessoes, EmailEquipe emails) {
    this.usuarios = usuarios;
    this.senhas = senhas;
    this.sessoes = sessoes;
    this.emails = emails;
  }

  @Transactional(readOnly = true)
  public List<Usuario> listar() {
    return usuarios.findByRoleInOrderByNomeAsc(Role.EQUIPE);
  }

  /** Adiciona por e-mail. Devolve true se a conta foi criada agora (recebeu convite). */
  @Transactional
  public boolean adicionar(String nome, String email, String funcao, String dono) {
    Role role = funcao(funcao);
    String endereco = email == null ? "" : email.strip().toLowerCase(Locale.ROOT);
    if (!endereco.matches("[^@\\s]{1,64}@[^@\\s]+\\.[^@\\s]{2,}") || endereco.length() > 254)
      throw new IllegalArgumentException("Informe um e-mail válido.");
    var existente = usuarios.findByEmailIgnoreCase(endereco);
    if (existente.size() > 1) throw new IllegalArgumentException("Há mais de uma conta com este e-mail. Fale com o suporte técnico.");
    if (!existente.isEmpty()) {
      Usuario u = existente.get(0);
      if (u.getRole().equipe()) throw new IllegalArgumentException(u.getNome() + " já está na equipe. Mude a função na lista.");
      if (u.isBloqueado()) throw new IllegalArgumentException("Esta conta está bloqueada. Desbloqueie em Clientes antes.");
      u.setRole(role);
      encerrarSessoes(u);
      log.info("{} colocou o usuário {} na equipe como {}", dono, u.getId(), role);
      return false;
    }
    String limpo = nome == null ? "" : nome.strip();
    if (limpo.length() < 2 || limpo.length() > 100) throw new IllegalArgumentException("Informe o nome (2 a 100 caracteres).");
    var novo = new Usuario();
    novo.setNome(limpo);
    novo.setEmail(endereco);
    // Senha que ninguém conhece: a pessoa cria a sua pelo link de recuperação.
    novo.setSenha(senhas.encode(LinkToken.novo()));
    novo.setRole(role);
    var salvo = usuarios.saveAndFlush(novo);
    emails.enviarConvite(salvo, role.rotulo());
    log.info("{} criou o usuário {} na equipe como {}", dono, salvo.getId(), role);
    return true;
  }

  @Transactional
  public void mudarFuncao(Long id, String funcao, String dono) {
    Usuario u = membro(id, dono);
    Role role = funcao(funcao);
    if (u.getRole() == role) return;
    u.setRole(role);
    encerrarSessoes(u);
    log.info("{} mudou a função do usuário {} para {}", dono, u.getId(), role);
  }

  @Transactional
  public void remover(Long id, String dono) {
    Usuario u = membro(id, dono);
    u.setRole(Role.CLIENTE);
    encerrarSessoes(u);
    log.info("{} tirou o usuário {} da equipe", dono, u.getId());
  }

  private Usuario membro(Long id, String dono) {
    Usuario u = usuarios.findById(id).orElseThrow(() -> new IllegalArgumentException("Pessoa não encontrada."));
    if (!u.getRole().equipe()) throw new IllegalArgumentException("Esta conta não é da equipe.");
    if (u.getEmail().equalsIgnoreCase(dono)) throw new IllegalArgumentException("Você não pode mudar a sua própria função.");
    return u;
  }

  private static Role funcao(String texto) {
    try {
      Role r = Role.valueOf(texto == null ? "" : texto);
      if (r.equipe()) return r;
    } catch (IllegalArgumentException invalida) {
      // cai no erro abaixo
    }
    throw new IllegalArgumentException("Escolha a função.");
  }

  private void encerrarSessoes(Usuario u) {
    sessoes.getAllPrincipals().stream()
        .filter(p -> p instanceof UserDetails d && d.getUsername().equalsIgnoreCase(u.getEmail()))
        .flatMap(p -> sessoes.getAllSessions(p, false).stream())
        .forEach(s -> s.expireNow());
  }
}
