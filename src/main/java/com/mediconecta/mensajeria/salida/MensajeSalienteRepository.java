package com.mediconecta.mensajeria.salida;

import java.time.Instant;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;

import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;


public interface MensajeSalienteRepository extends JpaRepository<MensajeSaliente, Long> {

	/**
	 * Los mas viejos sin enviar, en orden. Quedan bloqueados hasta el fin de la transaccion y
	 * se saltean los que ya tomo otra instancia (-2 = SKIP LOCKED): no se publican dos veces.
	 */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "-2"))
	List<MensajeSaliente> findTop50ByFechaEnvioIsNullOrderByIdAsc();

	long countByFechaEnvioIsNull();

	@Modifying
	@Query("delete from MensajeSaliente m where m.fechaEnvio < :limite")
	int borrarEnviadosAntesDe(Instant limite);
}
