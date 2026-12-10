package com.uem.gestaosalas.repository;

import com.uem.gestaosalas.model.Departamento;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface DepartamentoRepository extends JpaRepository<Departamento, Integer> {

    Optional<Departamento> findBySigla(String sigla);

    List<Departamento> findAllByOrderBySiglaAsc();
}
