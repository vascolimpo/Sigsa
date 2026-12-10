package com.uem.gestaosalas.repository;

import com.uem.gestaosalas.model.Deslocamento;
import com.uem.gestaosalas.model.EstadoDeslocamento;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;

public interface DeslocamentoRepository extends JpaRepository<Deslocamento, Integer> {

    /** Deslocamentos activos a partir de uma data (qualquer sala). */
    List<Deslocamento> findByDataGreaterThanEqualAndEstado(LocalDate desde, EstadoDeslocamento estado);

    /** Deslocamento activo de uma aula fixa numa data (no maximo um). */
    List<Deslocamento> findByHorarioIdAndDataAndEstado(Integer horarioId, LocalDate data, EstadoDeslocamento estado);

    /** Deslocamentos feitos por causa de uma reserva (para os devolver ao cancelar). */
    List<Deslocamento> findByReservaOrigemIdAndEstado(Integer reservaId, EstadoDeslocamento estado);

    /** Por realizar ou de hoje, mais proximos primeiro. */
    List<Deslocamento> findByDataGreaterThanEqualOrderByDataAscIdAsc(LocalDate desde);

    /** Historico: anteriores a hoje, mais recentes primeiro. */
    List<Deslocamento> findByDataLessThanOrderByDataDescIdDesc(LocalDate antes);
}
