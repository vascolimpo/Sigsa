package com.uem.gestaosalas.security;

import com.uem.gestaosalas.model.Administrador;
import com.uem.gestaosalas.repository.AdministradorRepository;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

/**
 * Ensina ao Spring Security como encontrar e validar um
 * administrador, usando a tabela "administradores" em vez do
 * utilizador em memória gerado automaticamente.
 */
@Service
public class AdministradorDetailsService implements UserDetailsService {

    private final AdministradorRepository administradorRepository;

    public AdministradorDetailsService(AdministradorRepository administradorRepository) {
        this.administradorRepository = administradorRepository;
    }

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        Administrador administrador = administradorRepository.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("Utilizador não encontrado: " + username));

        return User.builder()
                .username(administrador.getUsername())
                .password(administrador.getPasswordHash())
                .disabled(!Boolean.TRUE.equals(administrador.getAtivo()))
                .roles(administrador.isMaster() ? new String[] {"MASTER", "ADMIN"} : new String[] {"ADMIN"})
                .build();
    }
}
