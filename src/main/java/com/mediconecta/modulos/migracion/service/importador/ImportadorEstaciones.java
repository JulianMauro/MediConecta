package com.mediconecta.modulos.migracion.service.importador;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.IntStream;

import org.springframework.stereotype.Component;

import com.mediconecta.modulos.estacion.entity.Anclaje;
import com.mediconecta.modulos.estacion.entity.Estacion;
import com.mediconecta.modulos.estacion.repository.AnclajeRepository;
import com.mediconecta.modulos.estacion.repository.EstacionRepository;
import com.mediconecta.modulos.estacion.service.Coordenadas;
import com.mediconecta.modulos.migracion.dto.ArchivoMigracion;
import com.mediconecta.modulos.migracion.dto.EstacionMigracion;
import com.mediconecta.modulos.migracion.dto.ModuloMigracion;
import com.mediconecta.modulos.migracion.service.ContextoMigracion;
import com.mediconecta.modulos.migracion.service.Normalizacion;


/**
 * Crea las estaciones del archivo con todos sus anclajes (1..capacidad), libres.
 *
 * El codigo de la estacion vive solo en el archivo: es la clave con la que las bicis
 * dicen donde van. No se persiste, asi que no se compara contra la base.
 */
@Component
class ImportadorEstaciones implements ImportadorModulo {

	private final EstacionRepository estacionRepository;
	private final AnclajeRepository anclajeRepository;

	ImportadorEstaciones(EstacionRepository estacionRepository, AnclajeRepository anclajeRepository) {
		this.estacionRepository = estacionRepository;
		this.anclajeRepository = anclajeRepository;
	}

	@Override
	public ModuloMigracion modulo() {
		return ModuloMigracion.ESTACIONES;
	}

	@Override
	public void validar(ArchivoMigracion archivo, ContextoMigracion contexto) {
		List<EstacionMigracion> estaciones = archivo.estaciones();
		Map<String, Integer> primeraAparicion = new HashMap<>();
		int sinCoordenadas = 0;

		for (int i = 0; i < estaciones.size(); i++) {
			EstacionMigracion e = estaciones.get(i);
			if (e == null) {
				continue;
			}
			if (!Normalizacion.vacio(e.codigo())) {
				Integer anterior = primeraAparicion.putIfAbsent(Normalizacion.clave(e.codigo()), i);
				if (anterior != null) {
					contexto.agregarError("estaciones[" + i + "].codigo",
							"codigo repetido: ya aparece en estaciones[" + anterior + "]");
				}
			}
			if (e.latitud() == null && e.longitud() == null) {
				sinCoordenadas++;
			}
		}

		if (sinCoordenadas > 0) {
			// Plural escrito entero: el reporte se muestra tal cual en pantalla, y "estacion(es)" se lee mal.
			contexto.agregarAdvertencia("estaciones", (sinCoordenadas == 1 ? "1 estacion no trae" : sinCoordenadas
					+ " estaciones no traen") + " latitud/longitud: se geocodifica la direccion al importar, y si no "
					+ "se puede queda fuera del mapa hasta completarla");
		}
	}

	@Override
	public int importar(ArchivoMigracion archivo, ContextoMigracion contexto) {
		for (EstacionMigracion e : archivo.estaciones()) {
			Objects.requireNonNull(e, "estacion null: validar() tendria que haberla frenado");

			Estacion estacion = new Estacion(e.nombre().trim(), e.direccion().trim(), e.latitud(), e.longitud(),
					e.capacidad());
			if (e.latitud() == null) {
				Optional<Coordenadas> geocodificadas = contexto.coordenadasGeocodificadas(e.codigo());
				geocodificadas.ifPresent(c -> estacion.asignarCoordenadas(c.latitud(), c.longitud()));
			}
			estacionRepository.save(estacion);

			List<Anclaje> anclajes = anclajeRepository.saveAll(IntStream.rangeClosed(1, e.capacidad())
					.mapToObj(numero -> new Anclaje(estacion, numero))
					.toList());
			contexto.registrarEstacion(e.codigo(), anclajes);
		}
		return archivo.estaciones().size();
	}
}
