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
}
