package com.mediconecta.modulos.cupon.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.mediconecta.modulos.cupon.entity.CuponCanje;

public interface CuponCanjeRepository extends JpaRepository<CuponCanje, Long> {

	/** Usos que cuentan: los de pagos que no se cayeron (rechazado o anulado liberan el cupon). */
	@Query("""
			select count(c) from CuponCanje c
			where c.cupon.id = :cuponId
			  and c.pago.estado not in (com.mediconecta.modulos.pago.entity.EstadoPago.RECHAZADO,
			                            com.mediconecta.modulos.pago.entity.EstadoPago.ANULADO)
			""")
	long contarUsos(@Param("cuponId") Long cuponId);

	@Query("""
			select count(c) from CuponCanje c
			where c.cupon.id = :cuponId and c.usuario.id = :usuarioId
			  and c.pago.estado not in (com.mediconecta.modulos.pago.entity.EstadoPago.RECHAZADO,
			                            com.mediconecta.modulos.pago.entity.EstadoPago.ANULADO)
			""")
	long contarUsosDelUsuario(@Param("cuponId") Long cuponId, @Param("usuarioId") Long usuarioId);

	boolean existsByPagoId(Long pagoId);
}
