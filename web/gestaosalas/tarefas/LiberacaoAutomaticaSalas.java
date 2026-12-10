package com.uem.gestaosalas.tarefas;

import com.uem.gestaosalas.model.EstadoOcupacao;
import com.uem.gestaosalas.model.EstadoReserva;
import com.uem.gestaosalas.model.EstadoSala;
import com.uem.gestaosalas.repository.AulaTerminadaRepository;
import com.uem.gestaosalas.repository.EstadoSalaRepository;
import com.uem.gestaosalas.repository.ReservaRepository;
import com.uem.gestaosalas.service.SalaEstadoService;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Regra de segurança definida desde o início do projecto: se o
 * docente se esquecer de tocar o cartão para terminar a aula, o
 * sistema liberta a sala automaticamente assim que o horário
 * agendado termina -- sem depender de nenhuma acção humana.
 *
 * Liberta tambem salas "em curso" cuja aula era de outro dia (por
 * exemplo, o servidor esteve desligado durante a noite) ou que
 * ficaram sem horario associado.
 *
 * Ao contrário do "online/offline" (calculado só na leitura), aqui
 * é preciso mesmo GRAVAR a mudança na base de dados: se não
 * gravássemos, um novo docente que tentasse iniciar a sua própria
 * aula nessa sala seria incorrectamente recusado com
 * "sala_ja_em_uso", porque o estado antigo nunca teria sido
 * corrigido.
 */
@Component
public class LiberacaoAutomaticaSalas {

    private final EstadoSalaRepository estadoSalaRepository;
    private final SalaEstadoService salaEstadoService;
    private final ReservaRepository reservaRepository;
    private final AulaTerminadaRepository aulaTerminadaRepository;

    public LiberacaoAutomaticaSalas(EstadoSalaRepository estadoSalaRepository,
                                    SalaEstadoService salaEstadoService,
                                    ReservaRepository reservaRepository,
                                    AulaTerminadaRepository aulaTerminadaRepository) {
        this.estadoSalaRepository = estadoSalaRepository;
        this.salaEstadoService = salaEstadoService;
        this.reservaRepository = reservaRepository;
        this.aulaTerminadaRepository = aulaTerminadaRepository;
    }

    // Corre a cada 60 segundos.
    @Scheduled(fixedRate = 60_000)
    @Transactional
    public void libertarSalasComAulaTerminada() {
        LocalDateTime agora = LocalDateTime.now();

        List<Integer> candidatas = estadoSalaRepository.findAll().stream()
                .filter(estado -> estado.getEstado() == EstadoOcupacao.EM_CURSO)
                .filter(estado -> salaEstadoService.aulaExpirada(estado, agora))
                .map(EstadoSala::getSalaId)
                .toList();

        for (Integer salaId : candidatas) {
            // Bloqueia a linha e volta a verificar: entretanto um
            // docente pode ter tocado o cartao nessa sala.
            estadoSalaRepository.findByIdParaActualizar(salaId).ifPresent(estado -> {
                if (salaEstadoService.aulaExpirada(estado, agora)) {
                    estado.libertar();
                    estadoSalaRepository.save(estado);
                }
            });
        }
    }

    /**
     * Reservas COM disciplina em que ninguem passou o cartao dentro da
     * tolerancia (reservas.tolerancia-minutos, 15 por omissao): ficam
     * marcadas como "nao usadas" e a sala deixa de as considerar.
     * As reservas sem disciplina nao entram aqui: nao ha cartao, e se o
     * evento nao se realizar a secretaria cancela-as.
     */
    @Scheduled(fixedRate = 60_000)
    @Transactional
    public void marcarReservasNaoUsadas() {
        LocalDateTime agora = LocalDateTime.now();

        // De hoje, e de dias anteriores que ficaram por marcar (servidor desligado)
        reservaRepository.findByEstadoAndIniciadaEmIsNullAndDataLessThanEqual(EstadoReserva.ATIVA, agora.toLocalDate()).stream()
                .filter(r -> salaEstadoService.reservaNaoUsada(r, agora))
                .forEach(r -> {
                    r.setEstado(EstadoReserva.NAO_USADA);
                    reservaRepository.save(r);
                });
    }

    /** Apaga, de madrugada, os registos de aulas terminadas com mais de uma semana. */
    @Scheduled(cron = "0 30 3 * * *")
    public void limparAulasTerminadas() {
        aulaTerminadaRepository.apagarAnterioresA(LocalDateTime.now().toLocalDate().minusDays(7));
    }
}
