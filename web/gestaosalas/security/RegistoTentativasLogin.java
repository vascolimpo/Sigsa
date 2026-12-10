package com.uem.gestaosalas.security;

import com.uem.gestaosalas.service.AuditoriaService;
import com.uem.gestaosalas.service.LimiteTentativas;
import org.springframework.context.event.EventListener;
import org.springframework.security.authentication.event.AbstractAuthenticationFailureEvent;
import org.springframework.security.authentication.event.AuthenticationSuccessEvent;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.WebAuthenticationDetails;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/** Conta as falhas e os sucessos de login para o LimiteTentativas e regista-os na auditoria. */
@Component
public class RegistoTentativasLogin {

    private final LimiteTentativas limite;
    private final AuditoriaService auditoria;

    public RegistoTentativasLogin(LimiteTentativas limite, AuditoriaService auditoria) {
        this.limite = limite;
        this.auditoria = auditoria;
    }

    @EventListener
    public void aoFalhar(AbstractAuthenticationFailureEvent evento) {
        Authentication a = evento.getAuthentication();
        limite.registarFalha(ip(a), a.getName(), LocalDateTime.now());
        auditoria.registar("LOGIN_FALHADO", a.getName(), ip(a), "Utilizador ou palavra-passe incorretos", "RECUSADO");
    }

    @EventListener
    public void aoEntrar(AuthenticationSuccessEvent evento) {
        Authentication a = evento.getAuthentication();
        limite.registarSucesso(ip(a), a.getName());
        auditoria.registar("LOGIN", a.getName(), ip(a), "Sessão iniciada", "OK");
    }

    private static String ip(Authentication a) {
        return a.getDetails() instanceof WebAuthenticationDetails d ? d.getRemoteAddress() : null;
    }
}
