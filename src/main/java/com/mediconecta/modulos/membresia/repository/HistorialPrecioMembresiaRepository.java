package com.mediconecta.modulos.membresia.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.mediconecta.modulos.membresia.entity.HistorialPrecioMembresia;

public interface HistorialPrecioMembresiaRepository extends JpaRepository<HistorialPrecioMembresia, Long> {

	List<HistorialPrecioMembresia> findByMembresiaIdOrderByFechaDescIdDesc(Long membresiaId);
}
