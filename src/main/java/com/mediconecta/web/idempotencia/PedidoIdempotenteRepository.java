package com.mediconecta.web.idempotencia;

import java.time.Instant;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;


public interface PedidoIdempotenteRepository extends JpaRepository<PedidoIdempotente, String> {

	@Modifying
	@Query("delete from PedidoIdempotente p where p.fecha < :limite")
	int borrarAnterioresA(Instant limite);
}
