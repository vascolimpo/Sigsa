package com.uem.gestaosalas;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.util.TimeZone;

// @EnableScheduling liga o suporte a tarefas agendadas (@Scheduled),
// necessario para a libertacao automatica de salas cuja aula ja
// terminou (ver com.uem.gestaosalas.tarefas.LiberacaoAutomaticaSalas).
// @EnableAsync: o envio de emails (recuperacao de senha) corre em segundo plano.
@SpringBootApplication
@EnableScheduling
@EnableAsync
public class GestaoSalasApplication {

    public static void main(String[] args) {
        // Todo o sistema (horarios, estado das salas, tarefa agendada)
        // usa LocalTime.now() / LocalDate.now(). Fixar aqui o fuso de
        // Maputo garante que o resultado e o mesmo em qualquer
        // computador ou servidor onde a aplicacao corra.
        TimeZone.setDefault(TimeZone.getTimeZone("Africa/Maputo"));
        SpringApplication.run(GestaoSalasApplication.class, args);
    }

}
