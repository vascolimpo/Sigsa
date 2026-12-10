package com.uem.gestaosalas.config;

import com.uem.gestaosalas.service.ChaveDispositivo;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Todas as rotas /api/esp32/** (toque de cartao, heartbeat, estado, registo de cartoes)
 * exigem o cabecalho X-Chave-Dispositivo com a chave de application.properties
 * (dispositivos.chave). Sem ele: 401; sem chave configurada no servidor: 503.
 * Uma rota nova debaixo de /api/esp32/ fica protegida sem mais nada.
 */
@Configuration
public class WebConfig implements WebMvcConfigurer {

    private final ChaveDispositivo chave;
    private final AuditoriaInterceptor auditoria;
    private final ExigirTrocaSenhaInterceptor trocaSenha;

    public WebConfig(ChaveDispositivo chave, AuditoriaInterceptor auditoria, ExigirTrocaSenhaInterceptor trocaSenha) {
        this.chave = chave;
        this.auditoria = auditoria;
        this.trocaSenha = trocaSenha;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new HandlerInterceptor() {
            @Override
            public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
                chave.validar(request.getHeader("X-Chave-Dispositivo"));
                return true;
            }
        }).addPathPatterns("/api/esp32/**");

        // Senha temporaria: quem a recebeu so pode definir a nova senha
        registry.addInterceptor(trocaSenha)
                .addPathPatterns("/**")
                .excludePathPatterns("/css/**", "/js/**", "/images/**", "/fonts/**",
                        "/painel.html", "/salas-reservadas.html", "/login", "/logout", "/error", "/recuperar/**");

        // Auditoria: so os POST das paginas do administrador (o proprio interceptor filtra o resto)
        registry.addInterceptor(auditoria)
                .addPathPatterns("/**")
                .excludePathPatterns("/api/**", "/avisos", "/css/**", "/js/**", "/images/**", "/fonts/**",
                        "/painel.html", "/salas-reservadas.html", "/login", "/logout", "/error", "/recuperar/**");
    }
}
