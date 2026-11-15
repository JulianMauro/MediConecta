package com.mediconecta.modulos.pago.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.mediconecta.modulos.pago.entity.ConceptoPago;
import com.mediconecta.modulos.pago.entity.EstadoPago;
import com.mediconecta.modulos.pago.entity.Pago;

import jakarta.persistence.LockModeType;

public interface PagoRepository extends JpaRepository<Pago, Long>, org.springframework.data.jpa.repository.JpaSpecificationExecutor<Pago> {

	List<Pago> findByUsuarioIdAndEstado(Long usuarioId, EstadoPago estado);

	List<Pago> findByUsuarioIdAndConceptoAndEstado(Long usuarioId, ConceptoPago concepto, EstadoPago estado);

	List<Pago> findByUsuarioIdOrderByFechaCreacionDesc(Long usuarioId);

	List<Pago> findTop5ByReferenciaPasarelaContainingIgnoreCaseOrReferenciaExternaContainingIgnoreCase(String a,
			String b);

	Optional<Pago> findByReferenciaExterna(String referenciaExterna);

	/**
	 * Lee el pago bloqueando la fila (SELECT ... FOR UPDATE) hasta el fin de la transaccion.
	 * Lo usa todo lo que confirma o rechaza: el webhook de Mercado Pago, el retorno del
	 * checkout y el boton del usuario pueden llegar al mismo tiempo, y sin el bloqueo los
	 * dos leen PENDIENTE y los dos aplican el efecto (dos suscripciones por un solo pago).
	 */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select p from Pago p where p.id = :id")
	Optional<Pago> findByIdParaActualizar(@Param("id") Long id);
}
