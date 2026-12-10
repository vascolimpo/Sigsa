package com.uem.gestaosalas.repository;

import com.uem.gestaosalas.model.Docente;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface DocenteRepository extends JpaRepository<Docente, Integer> {

    Optional<Docente> findByUidRfid(String uidRfid);

    Optional<Docente> findByEmail(String email);
}
