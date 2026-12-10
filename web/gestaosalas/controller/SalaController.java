package com.uem.gestaosalas.controller;

import com.uem.gestaosalas.model.Deslocamento;
import com.uem.gestaosalas.model.EstadoDeslocamento;
import com.uem.gestaosalas.model.EstadoOcupacao;
import com.uem.gestaosalas.model.EstadoReserva;
import com.uem.gestaosalas.model.Reserva;
import com.uem.gestaosalas.repository.DeslocamentoRepository;
import com.uem.gestaosalas.repository.HorarioRepository;
import com.uem.gestaosalas.repository.ReservaRepository;
import com.uem.gestaosalas.model.EstadoSala;
import com.uem.gestaosalas.model.Sala;
import com.uem.gestaosalas.model.Departamento;
import com.uem.gestaosalas.repository.DepartamentoRepository;
import com.uem.gestaosalas.repository.EstadoSalaRepository;
import com.uem.gestaosalas.repository.SalaRepository;
import jakarta.validation.Valid;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Controller
@RequestMapping("/salas")
public class SalaController {

    private final SalaRepository salaRepository;
    private final EstadoSalaRepository estadoSalaRepository;

    private final HorarioRepository horarioRepository;
    private final ReservaRepository reservaRepository;
    private final DeslocamentoRepository deslocamentoRepository;
    private final DepartamentoRepository departamentoRepository;

    public SalaController(SalaRepository salaRepository, EstadoSalaRepository estadoSalaRepository,
                          HorarioRepository horarioRepository, ReservaRepository reservaRepository,
                          DeslocamentoRepository deslocamentoRepository,
                          DepartamentoRepository departamentoRepository) {
        this.departamentoRepository = departamentoRepository;
        this.horarioRepository = horarioRepository;
        this.reservaRepository = reservaRepository;
        this.deslocamentoRepository = deslocamentoRepository;
        this.salaRepository = salaRepository;
        this.estadoSalaRepository = estadoSalaRepository;
    }

    @GetMapping
    public String listar(Model model) {
        List<Sala> salas = salaRepository.findAll();

        // Mapa sala_id -> estado atual, para o template poder mostrar
        // o "badge" correto (livre / agendada / em curso) sem termos
        // de alterar a entidade Sala para conhecer o seu estado.
        Map<Integer, EstadoOcupacao> estadosPorSala = estadoSalaRepository.findAll().stream()
                .collect(Collectors.toMap(EstadoSala::getSalaId, EstadoSala::getEstado));

        model.addAttribute("salas", salas);
        model.addAttribute("departamentos", departamentoRepository.findAllByOrderBySiglaAsc());
        model.addAttribute("estadosPorSala", estadosPorSala);

        // Para o filtro "dispositivo": ligado = heartbeat nos ultimos 90 s (mesma regra do painel)
        LocalDateTime limite = LocalDateTime.now().minusSeconds(90);
        Map<Integer, String> dispositivos = new HashMap<>();
        for (EstadoSala e : estadoSalaRepository.findAll()) {
            boolean ligado = e.getUltimoHeartbeat() != null && e.getUltimoHeartbeat().isAfter(limite);
            dispositivos.put(e.getSalaId(), ligado ? "Ligado" : "Desligado");
        }
        model.addAttribute("dispositivoPorSala", dispositivos);
        return "salas/lista";
    }

    @GetMapping("/novo")
    public String formNovo(Model model) {
        model.addAttribute("sala", new Sala());
        carregarDepartamentos(model, null);
        return "salas/formulario";
    }

    @GetMapping("/{id}/editar")
    public String formEditar(@PathVariable Integer id, Model model) {
        Sala sala = salaRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Sala não encontrada: " + id));
        model.addAttribute("sala", sala);
        carregarDepartamentos(model, sala.getDepartamento() != null ? sala.getDepartamento().getId() : null);
        return "salas/formulario";
    }

    private void carregarDepartamentos(Model model, Integer escolhido) {
        model.addAttribute("departamentos", departamentoRepository.findAllByOrderBySiglaAsc());
        model.addAttribute("departamentoId", escolhido);
    }

    @PostMapping
    @Transactional
    public String salvar(@Valid @ModelAttribute("sala") Sala sala,
                          BindingResult resultado,
                          @RequestParam(required = false) Integer departamentoId,
                          Model model,
                          RedirectAttributes redirectAttributes) {

        // O departamento vem de um menu (campo departamentoId): resolve-se aqui, nunca pelo binding directo.
        sala.setDepartamento(null);
        if (departamentoId != null) {
            Departamento dep = departamentoRepository.findById(departamentoId).orElse(null);
            if (dep == null) {
                resultado.reject("departamento.invalido", "O departamento escolhido já não existe.");
            }
            sala.setDepartamento(dep);
        } else if (!departamentoRepository.findAll().isEmpty()) {
            resultado.reject("departamento.obrigatorio", "Escolha o departamento da sala.");
        }

        if (sala.getIdentificador() != null && !resultado.hasFieldErrors("identificador")) {
            salaRepository.findByIdentificador(sala.getIdentificador().trim()).ifPresent(outra -> {
                if (!outra.getId().equals(sala.getId())) {
                    resultado.rejectValue("identificador", "identificador.duplicado", "Já existe uma sala com este identificador.");
                }
            });
        }
        if (resultado.hasErrors()) {
            carregarDepartamentos(model, departamentoId);
            return "salas/formulario";
        }

        boolean isNova = (sala.getId() == null);
        Sala salaGuardada = salaRepository.save(sala);

        // Sempre que uma sala nova é criada, também criamos logo o seu
        // registo de estado (começa "livre", sem dispositivo online),
        // porque "estado_salas" existe numa relação 1-para-1 obrigatória
        // com "salas" -- sem isto, a sala ficaria sem estado associado.
        if (isNova) {
            EstadoSala estado = new EstadoSala();
            estado.setSala(salaGuardada);
            estado.setEstado(EstadoOcupacao.LIVRE);
            estado.setDispositivoOnline(false);
            estadoSalaRepository.save(estado);
        }

        redirectAttributes.addFlashAttribute("mensagem", "Sala guardada com sucesso.");
        return "redirect:/salas";
    }

    @PostMapping("/{id}/remover")
    public String remover(@PathVariable Integer id, RedirectAttributes redirectAttributes) {
        // A base apagaria em silencio as reservas e deslocamentos desta sala (ON DELETE CASCADE):
        // bloqueia-se se houver algum por realizar; o historico ja passado e apagado e avisa-se.
        LocalDate hoje = LocalDate.now();
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("dd/MM/yyyy");
        List<String> futuros = new java.util.ArrayList<>();
        int passados = 0;
        for (Reserva r : reservaRepository.findAll()) {
            if (r.getSala().getId().equals(id)) {
                if (r.getEstado() == EstadoReserva.ATIVA && !r.getData().isBefore(hoje)) {
                    futuros.add("reserva «" + r.getTitulo() + "» em " + r.getData().format(fmt));
                } else {
                    passados++;
                }
            }
        }
        for (Deslocamento d : deslocamentoRepository.findAll()) {
            if (d.getSalaDestino().getId().equals(id)) {
                if (d.getEstado() == EstadoDeslocamento.ATIVO && !d.getData().isBefore(hoje)) {
                    futuros.add("aula deslocada para esta sala em " + d.getData().format(fmt));
                } else {
                    passados++;
                }
            }
        }
        if (!futuros.isEmpty()) {
            String mostrar = String.join("; ", futuros.size() > 3 ? futuros.subList(0, 3) : futuros)
                    + (futuros.size() > 3 ? " e mais " + (futuros.size() - 3) : "");
            redirectAttributes.addFlashAttribute("erro",
                    "Não é possível remover esta sala: tem marcações por realizar (" + mostrar
                    + "). Cancele-as primeiro.");
            return "redirect:/salas";
        }
        if (!horarioRepository.findBySalaId(id).isEmpty()) {
            redirectAttributes.addFlashAttribute("erro",
                    "Não é possível remover esta sala: ainda existem horários associados a ela.");
            return "redirect:/salas";
        }
        try {
            salaRepository.deleteById(id);
            redirectAttributes.addFlashAttribute("mensagem", passados == 0 ? "Sala removida."
                    : "Sala removida (e " + passados + " registo(s) antigo(s) de reservas/deslocamentos).");
        } catch (DataIntegrityViolationException e) {
            // Acontece quando a sala ainda tem horarios associados
            // (protecao "ON DELETE RESTRICT" definida em schema.sql).
            // Nota: estado_salas tem ON DELETE CASCADE, por isso essa
            // parte seria removida automaticamente -- só os horarios
            // bloqueiam a remoção.
            redirectAttributes.addFlashAttribute("erro",
                    "Não é possível remover esta sala: ainda existem horários associados a ela.");
        }
        return "redirect:/salas";
    }
}