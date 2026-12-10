package com.uem.gestaosalas.repository;

import com.uem.gestaosalas.model.Curso;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface CursoRepository extends JpaRepository<Curso, Integer> {

    Optional<Curso> findBySigla(String sigla);
}
