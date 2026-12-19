package com.paulo.ecommerce.repository;

import com.paulo.ecommerce.model.PasseProgressoUsuario;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface PasseProgressoUsuarioRepository extends JpaRepository<PasseProgressoUsuario, Long> {
    Optional<PasseProgressoUsuario> findByUsuarioIdAndTemporadaId(Long usuarioId, Long temporadaId);

    /** Clientes que chegaram ao menos a um nível na temporada (candidatos a prêmios no Baú). */
    @org.springframework.data.jpa.repository.Query(
        "select p.usuario.id from PasseProgressoUsuario p where p.temporada.id = :temporada and p.xpTotal >= :xp")
    java.util.List<Long> usuariosComXp(Long temporada, int xp);

    /** [id do cliente, nível mais alto em qualquer temporada]: define as molduras conquistadas. */
    @org.springframework.data.jpa.repository.Query(
        "select p.usuario.id, max(p.nivelAtual) from PasseProgressoUsuario p where p.usuario.id in :ids group by p.usuario.id")
    java.util.List<Object[]> nivelMaximo(java.util.Collection<Long> ids);
}
