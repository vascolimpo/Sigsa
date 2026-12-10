package com.uem.gestaosalas.security;

import com.uem.gestaosalas.service.AuditoriaService;
import com.uem.gestaosalas.service.LimiteTentativas;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.LocalDateTime;

/**
 * Recusa o pedido de login (POST /login) de quem ja falhou demasiadas vezes, antes de
 * o Spring Security sequer verificar a palavra-passe. E criado em SecurityConfig
 * (nao e um bean) para correr so dentro da cadeia de seguranca.
 */
public class FiltroLimiteLogin extends OncePerRequestFilter {

    private final LimiteTentativas limite;
    private final AuditoriaService auditoria;

    public FiltroLimiteLogin(LimiteTentativas limite, AuditoriaService auditoria) {
        this.limite = limite;
        this.auditoria = auditoria;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !("POST".equalsIgnoreCase(request.getMethod()) && "/login".equals(request.getServletPath()));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        long minutos = limite.minutosDeBloqueio(request.getRemoteAddr(), request.getParameter("username"),
                LocalDateTime.now());
        if (minutos > 0) {
            auditoria.registarBloqueio(request.getParameter("username"), request.getRemoteAddr(),
                    "Tentativa recusada: bloqueado por mais " + minutos + " min");
            response.sendRedirect(request.getContextPath() + "/login?bloqueado=" + minutos);
            return;
        }
        chain.doFilter(request, response);
    }
}
