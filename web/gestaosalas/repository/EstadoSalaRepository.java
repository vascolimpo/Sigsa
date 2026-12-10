package com.uem.gestaosalas.repository;

import com.uem.gestaosalas.model.EstadoSala;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Optional;

public interface EstadoSalaRepository extends JpaRepository<EstadoSala, Integer> {

    /**
     * Le o estado da sala BLOQUEANDO a linha ate ao fim da transaccao.
     * Assim, dois toques de cartao ao mesmo tempo na mesma sala sao
     * processados um de cada vez (o segundo espera e ja ve o resultado
     * do primeiro). Tem de ser chamado dentro de um metodo @Transactional.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from EstadoSala e where e.salaId = :id")
    Optional<EstadoSala> findByIdParaActualizar(@Param("id") Integer id);

    /**
     * Regista o heartbeat actualizando SO estas duas colunas. Com o
     * save() normal, o Hibernate regrava a linha inteira e podia
     * desfazer uma ocupacao gravada no mesmo instante por um toque
     * de cartao.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update EstadoSala e set e.ultimoHeartbeat = :agora, e.dispositivoOnline = true where e.salaId = :id")
    int registarHeartbeat(@Param("id") Integer id, @Param("agora") LocalDateTime agora);
}
