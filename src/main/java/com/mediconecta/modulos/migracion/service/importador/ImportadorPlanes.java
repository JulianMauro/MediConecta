package com.mediconecta.modulos.migracion.service.importador;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import org.springframework.stereotype.Component;

import com.mediconecta.modulos.membresia.entity.Membresia;
import com.mediconecta.modulos.membresia.repository.MembresiaRepository;
import com.mediconecta.modulos.migracion.dto.ArchivoMigracion;
import com.mediconecta.modulos.migracion.dto.ModuloMigracion;
import com.mediconecta.modulos.migracion.dto.PlanMigracion;
import com.mediconecta.modulos.migracion.service.ContextoMigracion;
import com.mediconecta.modulos.migracion.service.Normalizacion;


/**
 * Crea las membresias del archivo.
 *
 * El nombre tiene que ser unico entre los planes activos: los usuarios del archivo
 * referencian su plan por nombre, y dos planes con el mismo nombre harian que esa
 * referencia dependa de cual encuentre primero la base.
 */
@Component
class ImportadorPlanes implements ImportadorModulo {

	private final MembresiaRepository membresiaRepository;

	ImportadorPlanes(MembresiaRepository membresiaRepository) {
		this.membresiaRepository = membresiaRepository;
	}

	@Override
	public ModuloMigracion modulo() {
		return ModuloMigracion.PLANES;
	}

	@Override
	public void validar(ArchivoMigracion archivo, ContextoMigracion contexto) {
		List<PlanMigracion> planes = archivo.planes();

		Set<String> nombres = new HashSet<>();
		for (PlanMigracion p : planes) {
			if (p != null && !Normalizacion.vacio(p.nombre())) {
				nombres.add(Normalizacion.clave(p.nombre()));
			}
		}
		Set<String> existentes = nombres.isEmpty()
				? Set.of()
				: new HashSet<>(membresiaRepository.nombresActivosEntre(nombres));

		Map<String, Integer> primeraAparicion = new HashMap<>();
		for (int i = 0; i < planes.size(); i++) {
			PlanMigracion p = planes.get(i);
			if (p == null || Normalizacion.vacio(p.nombre())) {
				continue;
			}
			String clave = Normalizacion.clave(p.nombre());
			String ruta = "planes[" + i + "].nombre";

			Integer anterior = primeraAparicion.putIfAbsent(clave, i);
			if (anterior != null) {
				contexto.agregarError(ruta, "nombre repetido: ya aparece en planes[" + anterior + "]");
			} else if (existentes.contains(clave)) {
				contexto.agregarError(ruta, "ya existe un plan activo con ese nombre: si es el mismo, sacalo de "
						+ "'planes' y referencialo por nombre desde los usuarios");
			}
		}
	}

	@Override
	public int importar(ArchivoMigracion archivo, ContextoMigracion contexto) {
		for (PlanMigracion p : archivo.planes()) {
			Objects.requireNonNull(p, "plan null: validar() tendria que haberlo frenado");
			Membresia plan = membresiaRepository.save(new Membresia(p.nombre().trim(), p.tipo(),
					p.tiempoPermitidoMinutos(), p.precio(), p.tarifaMinutoExtra(), p.viajesPorDia(),
					p.tiempoEsperaMinutos()));
			contexto.registrarPlan(p.nombre(), plan);
		}
		return archivo.planes().size();
	}
}
