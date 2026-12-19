package com.paulo.ecommerce.repository;

import com.paulo.ecommerce.model.Usuario;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UsuarioRepository extends JpaRepository<Usuario, Long> {
  @org.springframework.data.jpa.repository.Query("select u.id from Usuario u where u.avisoDescontoEm is not null and u.bloqueado = false and exists (select f.id from Favorito f where f.usuarioId = u.id) order by u.id")
  java.util.List<Long> queremAvisoDeDesconto();

  @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
  @org.springframework.data.jpa.repository.Query("select x from Usuario x where x.email = :value")
  java.util.Optional<Usuario> findLockedByEmail(
      @org.springframework.data.repository.query.Param("value") String value);

  @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
  @org.springframework.data.jpa.repository.Query("select x from Usuario x where x.id = :id")
  Optional<Usuario> findLockedById(Long id);

  Optional<Usuario> findByEmail(String email);
  Optional<Usuario> findByPerfilCodigo(String perfilCodigo);
  java.util.List<Usuario> findByEmailIgnoreCase(String email);
  boolean existsByEmailIgnoreCase(String email);

  boolean existsByEmail(String email);

  boolean existsByCpfIndice(String cpfIndice);

  long countByRole(Usuario.Role role);

  /** Tutorial do passe por resultado e passo alcançado (painel do admin, só clientes). */
  @org.springframework.data.jpa.repository.Query("select u.tutorialPasseResultado, u.tutorialPassePasso, count(u) from Usuario u"
      + " where u.tutorialPasseEm is not null and u.role = com.paulo.ecommerce.model.Usuario.Role.CLIENTE"
      + " group by u.tutorialPasseResultado, u.tutorialPassePasso")
  java.util.List<Object[]> resumoTutorialPasse();

  java.util.List<Usuario> findByRole(Usuario.Role role);
  java.util.List<Usuario> findByRoleInOrderByNomeAsc(java.util.Collection<Usuario.Role> roles);

  /** Busca de clientes no admin: nome ou e-mail (parcial) ou CPF (só dígitos, exato). */
  @org.springframework.data.jpa.repository.Query(
      "select u from Usuario u where u.role = com.paulo.ecommerce.model.Usuario.Role.CLIENTE"
          + " and (:busca = '' or lower(u.nome) like concat('%', :busca, '%')"
          + " or lower(u.email) like concat('%', :busca, '%') or u.cpfIndice = :cpf)"
          + " and (:somenteBloqueados = false or u.bloqueado = true)")
  org.springframework.data.domain.Page<Usuario> buscarClientes(
      @org.springframework.data.repository.query.Param("busca") String busca,
      @org.springframework.data.repository.query.Param("cpf") String cpf,
      @org.springframework.data.repository.query.Param("somenteBloqueados") boolean somenteBloqueados,
      org.springframework.data.domain.Pageable pagina);

  /** Clientes cadastrados no intervalo: id e data de cadastro. */
  @org.springframework.data.jpa.repository.Query("select u.id, u.criadoEm from Usuario u where u.role = com.paulo.ecommerce.model.Usuario.Role.CLIENTE"
      + " and u.criadoEm >= :inicio and u.criadoEm < :fim")
  java.util.List<Object[]> clientesCadastrados(@org.springframework.data.repository.query.Param("inicio") java.time.LocalDateTime inicio, @org.springframework.data.repository.query.Param("fim") java.time.LocalDateTime fim);
}
