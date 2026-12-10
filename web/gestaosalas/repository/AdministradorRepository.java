package com.uem.gestaosalas.repository;

import com.uem.gestaosalas.model.Administrador;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface AdministradorRepository extends JpaRepository<Administrador, Integer> {

    Optional<Administrador> findByUsername(String username);

    Optional<Administrador> findByEmailIgnoreCase(String email);
}
