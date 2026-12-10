package com.uem.gestaosalas.repository;

import com.uem.gestaosalas.model.Auditoria;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

public interface AuditoriaRepository extends JpaRepository<Auditoria, Integer> {

    /** Os 2000 registos mais recentes (o que a pagina mostra). */
    List<Auditoria> findTop2000ByOrderByDataHoraDescIdDesc();

    /** Os dois logins mais recentes de um utilizador (o primeiro e a sessao actual). */
    List<Auditoria> findTop2ByUtilizadorAndAccaoOrderByDataHoraDesc(String utilizador, String accao);

    /** Limpeza: apaga os anteriores a uma data. */
    @Modifying
    @Transactional
    @Query("delete from Auditoria a where a.dataHora < :antes")
    int apagarAnterioresA(@Param("antes") LocalDateTime antes);
}
