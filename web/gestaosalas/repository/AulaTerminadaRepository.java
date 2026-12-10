package com.uem.gestaosalas.repository;

import com.uem.gestaosalas.model.AulaTerminada;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

public interface AulaTerminadaRepository extends JpaRepository<AulaTerminada, Integer> {

    /** Aulas terminadas num dia. */
    List<AulaTerminada> findByData(LocalDate data);

    boolean existsByHorarioIdAndData(Integer horarioId, LocalDate data);

    /** Limpeza: apaga as de antes de uma data. */
    @Modifying
    @Transactional
    @Query("delete from AulaTerminada a where a.data < :antes")
    int apagarAnterioresA(@Param("antes") LocalDate antes);
}
