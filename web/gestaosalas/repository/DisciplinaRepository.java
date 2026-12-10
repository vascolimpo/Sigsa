package com.uem.gestaosalas.repository;

import com.uem.gestaosalas.model.Disciplina;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface DisciplinaRepository extends JpaRepository<Disciplina, Integer> {

    Optional<Disciplina> findByCodigo(String codigo);
}
