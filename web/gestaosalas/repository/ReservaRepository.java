package com.uem.gestaosalas.repository;

import com.uem.gestaosalas.model.EstadoReserva;
import com.uem.gestaosalas.model.Reserva;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;

public interface ReservaRepository extends JpaRepository<Reserva, Integer> {

    /** Reservas de uma sala a partir de uma data (para o calculo de estado e conflitos). */
    List<Reserva> findBySalaIdAndDataGreaterThanEqualAndEstado(Integer salaId, LocalDate desde, EstadoReserva estado);

    /** Reservas por realizar ou em curso (hoje em diante), da mais proxima para a mais distante. */
    List<Reserva> findByDataGreaterThanEqualOrderByDataAscHoraInicioAsc(LocalDate desde);

    /** Historico: reservas anteriores a hoje, da mais recente para a mais antiga. */
    List<Reserva> findByDataLessThanOrderByDataDescHoraInicioDesc(LocalDate antes);

    /** Para a tarefa que marca como "nao usadas" as reservas com disciplina sem cartao. */
    List<Reserva> findByEstadoAndIniciadaEmIsNullAndDataLessThanEqual(EstadoReserva estado, LocalDate ate);
}
