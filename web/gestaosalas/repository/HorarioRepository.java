package com.uem.gestaosalas.repository;

import com.uem.gestaosalas.model.DiaSemana;
import com.uem.gestaosalas.model.Horario;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface HorarioRepository extends JpaRepository<Horario, Integer> {

    /**
     * Usado na validacao de conflito de horarios: antes de gravar um
     * novo horario, procuram-se os horarios existentes na mesma sala
     * e dia, para verificar se ha sobreposicao de hora_inicio/hora_fim.
     */
    List<Horario> findBySalaIdAndDiaSemana(Integer salaId, DiaSemana diaSemana);

    /**
     * Todos os horarios de uma sala (qualquer dia). Usado para
     * descobrir a proxima aula da sala.
     */
    List<Horario> findBySalaId(Integer salaId);

    /**
     * Usado na pagina inicial (dashboard), para mostrar a agenda do
     * dia actual, ordenada pela hora de inicio.
     */
    List<Horario> findByDiaSemanaOrderByHoraInicio(DiaSemana diaSemana);
}
