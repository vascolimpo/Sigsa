package com.uem.gestaosalas.service;

import com.uem.gestaosalas.dto.AvisoInicioDTO;
import com.uem.gestaosalas.model.Deslocamento;
import com.uem.gestaosalas.model.Docente;
import com.uem.gestaosalas.model.EstadoDeslocamento;
import com.uem.gestaosalas.model.EstadoReserva;
import com.uem.gestaosalas.model.EstadoSala;
import com.uem.gestaosalas.model.Horario;
import com.uem.gestaosalas.model.Reserva;
import com.uem.gestaosalas.repository.DeslocamentoRepository;
import com.uem.gestaosalas.repository.EstadoSalaRepository;
import com.uem.gestaosalas.repository.HorarioRepository;
import com.uem.gestaosalas.repository.ReservaRepository;
import com.uem.gestaosalas.repository.SalaRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * O que o administrador precisa de ver logo ao entrar: dispositivos que deixaram de comunicar,
 * reservas com cartao que ainda ninguem iniciou, aulas deslocadas para hoje e docentes sem cartao.
 */
@Service
public class AtencaoService {

    /** Mesma regra do painel: sem heartbeat ha mais de 90 s = sem ligacao. */
    public static final long SEGUNDOS_SEM_LIGACAO = 90;

    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter DATA_HORA = DateTimeFormatter.ofPattern("dd/MM 'às' HH:mm");

    private final EstadoSalaRepository estadoSalaRepository;
    private final SalaRepository salaRepository;
    private final ReservaRepository reservaRepository;
    private final DeslocamentoRepository deslocamentoRepository;
    private final HorarioRepository horarioRepository;
    private final SalaEstadoService salaEstadoService;

    public AtencaoService(EstadoSalaRepository estadoSalaRepository,
                          SalaRepository salaRepository,
                          ReservaRepository reservaRepository,
                          DeslocamentoRepository deslocamentoRepository,
                          HorarioRepository horarioRepository,
                          SalaEstadoService salaEstadoService) {
        this.estadoSalaRepository = estadoSalaRepository;
        this.salaRepository = salaRepository;
        this.reservaRepository = reservaRepository;
        this.deslocamentoRepository = deslocamentoRepository;
        this.horarioRepository = horarioRepository;
        this.salaEstadoService = salaEstadoService;
    }

    public List<AvisoInicioDTO> avisos(LocalDateTime agora) {
        List<AvisoInicioDTO> r = new ArrayList<>();
        LocalDate hoje = agora.toLocalDate();

        // 1) salas cujo dispositivo ja comunicou mas deixou de o fazer
        LocalDateTime limite = agora.minusSeconds(SEGUNDOS_SEM_LIGACAO);
        for (EstadoSala e : estadoSalaRepository.findAll()) {
            if (e.getUltimoHeartbeat() != null && !e.getUltimoHeartbeat().isAfter(limite)) {
                String nome = salaRepository.findById(e.getSalaId()).map(s -> s.getIdentificador())
                        .orElse("Sala " + e.getSalaId());
                r.add(new AvisoInicioDTO("alerta", "Sala " + nome + " sem ligação ao dispositivo",
                        "Última comunicação a " + e.getUltimoHeartbeat().format(DATA_HORA)
                                + ". O estado mostrado pode estar desactualizado.",
                        "/salas", "Ver salas"));
            }
        }

        // 2) reservas com cartao que ja deviam ter comecado e ainda nao foram iniciadas
        int tolerancia = salaEstadoService.toleranciaReservaMinutos();
        for (Reserva res : reservaRepository.findByEstadoAndIniciadaEmIsNullAndDataLessThanEqual(EstadoReserva.ATIVA, hoje)) {
            if (res.getDisciplina() == null || !res.getData().equals(hoje)) {
                continue;
            }
            LocalDateTime inicio = LocalDateTime.of(res.getData(), res.getHoraInicio());
            LocalDateTime libertaEm = inicio.plusMinutes(tolerancia);
            if (!agora.isBefore(inicio) && agora.isBefore(libertaEm)) {
                r.add(new AvisoInicioDTO("aviso", "Reserva «" + res.getTitulo() + "» ainda não foi iniciada",
                        "Sala " + res.getSala().getIdentificador() + " · devia começar às " + res.getHoraInicio().format(HORA)
                                + ". Se ninguém passar o cartão, a reserva é libertada às " + libertaEm.format(HORA) + ".",
                        "/reservas", "Ver reservas"));
            }
        }

        // 3) aulas deslocadas para hoje (informacao)
        for (Deslocamento d : deslocamentoRepository.findByDataGreaterThanEqualAndEstado(hoje, EstadoDeslocamento.ATIVO)) {
            if (!d.getData().equals(hoje)) {
                continue;
            }
            Horario h = d.getHorario();
            r.add(new AvisoInicioDTO("info",
                    h.getDisciplina().getNome() + " deslocada para " + d.getSalaDestino().getIdentificador(),
                    "Hoje, " + h.getHoraInicio().format(HORA) + "–" + h.getHoraFim().format(HORA)
                            + " · sala original " + h.getSala().getIdentificador() + ". O painel já mostra a nova sala.",
                    "/deslocamentos", "Ver"));
        }

        // 4) docentes com aulas mas sem cartao (nao conseguem iniciar a aula)
        Set<String> semCartao = new LinkedHashSet<>();
        for (Horario h : horarioRepository.findAll()) {
            Docente doc = h.getDocente();
            if (doc != null && doc.getUidRfid() == null) {
                semCartao.add(doc.getNome());
            }
        }
        if (!semCartao.isEmpty()) {
            r.add(new AvisoInicioDTO("aviso",
                    semCartao.size() == 1 ? "1 docente com aulas e sem cartão" : semCartao.size() + " docentes com aulas e sem cartão",
                    String.join(", ", semCartao) + ". Sem cartão, não conseguem iniciar as aulas.",
                    "/docentes", "Ver docentes"));
        }
        return r;
    }
}
