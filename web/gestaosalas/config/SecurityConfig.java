package com.uem.gestaosalas.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import com.uem.gestaosalas.security.FiltroLimiteLogin;
import com.uem.gestaosalas.service.AuditoriaService;
import com.uem.gestaosalas.service.LimiteTentativas;

/**
 * Configuracao definitiva de seguranca.
 *
 * Rotas publicas (nao exigem login):
 *  - /login                : a propria pagina de login
 *  - /painel.html          : o painel de estado, feito para ficar
 *                            visivel permanentemente num ecra, sem
 *                            ninguem ter de se autenticar para o ver
 *  - /api/painel/**        : a rota que o painel consulta
 *  - /css, /js, /images   : estilos, scripts e imagens (login e painel)
 *  - /api/esp32/**         : rotas consumidas pelo ESP32 (protegidas pela
 *                            chave X-Chave-Dispositivo, ver WebConfig) -- o
 *                            dispositivo nao tem forma de fazer
 *                            login interactivo nem de fornecer um
 *                            token CSRF, por isso ficam tambem
 *                            isentas dessa protecao especificamente
 *
 * Todas as outras rotas (docentes, disciplinas, cursos, salas,
 * horarios, administradores) exigem que o administrador esteja
 * autenticado.
 */
@Configuration
public class SecurityConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http, LimiteTentativas limiteTentativas,
                                           AuditoriaService auditoria) throws Exception {
        http
            .addFilterBefore(new FiltroLimiteLogin(limiteTentativas, auditoria), UsernamePasswordAuthenticationFilter.class)
            .authorizeHttpRequests(auth -> auth
                    .requestMatchers("/login", "/painel.html", "/salas-reservadas.html", "/api/painel/**", "/api/esp32/**").permitAll()
                    // Recuperacao de senha (codigo por email): tem de funcionar sem login
                    .requestMatchers("/recuperar", "/recuperar/**").permitAll()
                    // Ficheiros estaticos (estilos, scripts, imagens): a pagina de
                    // login e o painel publico precisam deles sem autenticacao
                    .requestMatchers("/css/**", "/js/**", "/images/**").permitAll()
                    // So o master gere administradores e ve a auditoria
                    .requestMatchers("/administradores/**", "/auditoria/**").hasRole("MASTER")
                    .anyRequest().authenticated()
            )
            .formLogin(login -> login
                    .loginPage("/login")
                    .loginProcessingUrl("/login")
                    .defaultSuccessUrl("/", true)
                    .failureUrl("/login?error")
                    .permitAll()
            )
            .logout(logout -> logout
                    .logoutUrl("/logout")
                    .addLogoutHandler((pedido, resposta, autenticacao) -> {
                        if (autenticacao != null) {
                            auditoria.registar("LOGOUT", autenticacao.getName(), pedido.getRemoteAddr(),
                                    "Sessão terminada", "OK");
                        }
                    })
                    .logoutSuccessUrl("/login?logout")
                    .permitAll()
            )
            .exceptionHandling(e -> e.accessDeniedPage("/acesso-negado"))
            .csrf(csrf -> csrf
                    // O ESP32 nao tem sessao de navegador nem consegue
                    // fornecer um token CSRF -- por isso as suas rotas
                    // ficam explicitamente isentas desta protecao.
                    // Todas as outras rotas (formularios do administrador)
                    // continuam protegidas normalmente.
                    .ignoringRequestMatchers("/api/esp32/**")
            );

        return http.build();
    }
}