package com.uem.gestaosalas.config;

import com.uem.gestaosalas.repository.AdministradorRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.io.IOException;

/**
 * Depois de o master repor a senha de um administrador, esse administrador so pode usar
 * a pagina "definir nova senha" (e terminar a sessao) ate trocar a senha temporaria.
 */
@Component
public class ExigirTrocaSenhaInterceptor implements HandlerInterceptor {

    public static final String PAGINA_TROCA = "/perfil/trocar-senha";

    private final AdministradorRepository administradores;

    public ExigirTrocaSenhaInterceptor(AdministradorRepository administradores) {
        this.administradores = administradores;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws IOException {
        if (request.getUserPrincipal() == null || PAGINA_TROCA.equals(request.getServletPath())) {
            return true;
        }
        boolean deveMudar = administradores.findByUsername(request.getUserPrincipal().getName())
                .map(a -> Boolean.TRUE.equals(a.getDeveMudarSenha()))
                .orElse(false);
        if (deveMudar) {
            response.sendRedirect(request.getContextPath() + PAGINA_TROCA);
            return false;
        }
        return true;
    }
}
