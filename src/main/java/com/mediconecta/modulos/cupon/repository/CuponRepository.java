package com.mediconecta.modulos.cupon.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.mediconecta.modulos.cupon.entity.Cupon;

public interface CuponRepository extends JpaRepository<Cupon, Long> {

	Optional<Cupon> findByCodigo(String codigo);

	boolean existsByCodigo(String codigo);

	java.util.List<Cupon> findTop5ByCodigoContainingIgnoreCase(String texto);
}
