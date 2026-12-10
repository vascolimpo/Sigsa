package com.uem.gestaosalas.config;

import com.uem.gestaosalas.service.AuditoriaService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.support.RequestContextUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Regista na auditoria cada pedido POST do administrador (criar, editar, remover, cancelar, anular),
 * depois de o servidor responder, para saber tambem se a accao foi feita ou recusada.
 *
 * Nunca se registam valores de campos de palavra-passe: so uma lista fixa de campos inofensivos
 * (nome, sigla, data...) entra no detalhe.
 */
@Component
public class AuditoriaInterceptor implements HandlerInterceptor {

    private static final Map<String, String> ENTIDADES = Map.of(
            "horarios", "horário",
            "docentes", "docente",
            "disciplinas", "disciplina",
            "cursos", "curso",
            "salas", "sala",
            "departamentos", "departamento",
            "reservas", "reserva",
            "deslocamentos", "deslocamento",
            "administradores", "administrador",
            "perfil", "perfil");

    private static final List<String> CAMPOS = List.of(
            "nome", "identificador", "sigla", "codigo", "titulo", "username",
            "papel", "data", "diaSemana", "horaInicio", "horaFim");

    private final AuditoriaService auditoria;

    public AuditoriaInterceptor(AuditoriaService auditoria) {
        this.auditoria = auditoria;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response,
                                Object handler, Exception ex) {
        if (!"POST".equalsIgnoreCase(request.getMethod()) || request.getUserPrincipal() == null) {
            return;
        }
        String[] partes = request.getServletPath().replaceFirst("^/", "").split("/");
        String entidade = ENTIDADES.get(partes[0]);
        if (entidade == null || (partes.length > 1 && "leitura".equals(partes[1]))) {
            return;
        }

        if ("perfil".equals(partes[0])) {
            boolean senha = partes.length > 1 && "senha".equals(partes[1]);
            boolean troca = partes.length > 1 && "trocar-senha".equals(partes[1]);
            auditoria.registar(troca ? "TROCA_SENHA" : "EDITAR", request.getUserPrincipal().getName(),
                    request.getRemoteAddr(),
                    troca ? "Definiu a nova senha (senha temporária)"
                            : senha ? "Alterou a sua senha" : "Alterou os seus dados",
                    resultado(request, response, ex));
            return;
        }

        String idCaminho = partes.length >= 2 && partes[1].matches("\\d+") ? partes[1] : null;
        String verbo = partes.length >= 3 ? partes[2] : null;
        String idCampo = request.getParameter("id");
        boolean temId = idCaminho != null || (idCampo != null && !idCampo.isBlank());
        String id = idCaminho != null ? idCaminho : (temId ? idCampo.trim() : null);

        String accao;
        String frase;
        if ("remover".equals(verbo)) {
            accao = "REMOVER"; frase = "Removeu";
        } else if ("cancelar".equals(verbo)) {
            accao = "CANCELAR"; frase = "Cancelou";
        } else if ("anular".equals(verbo)) {
            accao = "ANULAR"; frase = "Anulou";
        } else if ("repor-senha".equals(verbo)) {
            accao = "REPOR_SENHA"; frase = "Repôs a senha de";
        } else if (temId) {
            accao = "EDITAR"; frase = "Editou";
        } else {
            accao = "CRIAR"; frase = "Criou";
        }

        StringBuilder detalhe = new StringBuilder(frase).append(' ').append(entidade);
        if (id != null) {
            detalhe.append(" #").append(id);
        }
        List<String> extra = new ArrayList<>();
        for (String campo : CAMPOS) {
            String valor = request.getParameter(campo);
            if (valor != null && !valor.isBlank()) {
                extra.add(valor.trim());
            }
        }
        if (!extra.isEmpty()) {
            detalhe.append(" (").append(String.join(", ", extra)).append(')');
        }

        auditoria.registar(accao, request.getUserPrincipal().getName(), request.getRemoteAddr(),
                detalhe.toString(), resultado(request, response, ex));
    }

    /**
     * OK: a accao foi feita. RECUSADO: o formulario voltou com erros (resposta 200) ou o
     * redirecionamento leva uma mensagem de erro. ERRO: falha do servidor.
     */
    private static String resultado(HttpServletRequest request, HttpServletResponse response, Exception ex) {
        int estado = response.getStatus();
        if (ex != null || estado >= 500) {
            return "ERRO";
        }
        if (estado >= 400 || estado == 200) {
            return "RECUSADO";
        }
        if (estado >= 300) {
            Map<String, ?> flash = RequestContextUtils.getOutputFlashMap(request);
            if (flash != null && flash.containsKey("erro")) {
                return "RECUSADO";
            }
        }
        return "OK";
    }
}
