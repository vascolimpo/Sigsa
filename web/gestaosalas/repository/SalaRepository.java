package com.uem.gestaosalas.repository;

import com.uem.gestaosalas.model.Sala;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface SalaRepository extends JpaRepository<Sala, Integer> {

    Optional<Sala> findByIdentificador(String identificador);

    long countByDepartamentoId(Integer departamentoId);
}
