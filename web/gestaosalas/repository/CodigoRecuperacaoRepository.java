package com.uem.gestaosalas.repository;

import com.uem.gestaosalas.model.CodigoRecuperacao;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Optional;

public interface CodigoRecuperacaoRepository extends JpaRepository<CodigoRecuperacao, Integer> {

    /** O codigo mais recente ainda por usar (e o unico valido). */
    Optional<CodigoRecuperacao> findFirstByAdministradorIdAndUsadoEmIsNullOrderByCriadoEmDesc(Integer administradorId);

    /** O codigo mais recente, usado ou nao (para o intervalo minimo entre pedidos). */
    Optional<CodigoRecuperacao> findFirstByAdministradorIdOrderByCriadoEmDesc(Integer administradorId);

    long countByAdministradorIdAndCriadoEmAfter(Integer administradorId, LocalDateTime desde);

    long countByIpPedidoAndCriadoEmAfter(String ipPedido, LocalDateTime desde);

    /** Invalida todos os codigos ainda por usar de um administrador. */
    @Modifying
    @Transactional
    @Query("update CodigoRecuperacao c set c.usadoEm = :agora where c.administradorId = :id and c.usadoEm is null")
    int invalidarActivos(@Param("id") Integer administradorId, @Param("agora") LocalDateTime agora);

    /** Limpeza: apaga os codigos cujo prazo terminou antes de uma data. */
    @Modifying
    @Transactional
    @Query("delete from CodigoRecuperacao c where c.expiraEm < :antes")
    int apagarExpiradosAntesDe(@Param("antes") LocalDateTime antes);
}
