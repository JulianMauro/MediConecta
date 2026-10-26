package com.mediconecta.modulos.migracion.service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.mediconecta.modulos.estacion.entity.Anclaje;
import com.mediconecta.modulos.estacion.service.Coordenadas;
import com.mediconecta.modulos.membresia.entity.Membresia;
import com.mediconecta.modulos.migracion.dto.ArchivoMigracion;
import com.mediconecta.modulos.migracion.dto.ErrorMigracion;
import com.mediconecta.modulos.migracion.dto.ModuloMigracion;
import com.mediconecta.modulos.migracion.dto.ReporteMigracion;
import com.mediconecta.modulos.migracion.dto.ReporteMigracion.ModuloDetectado;


/**
 * Estado de UNA migracion mientras dura el request. No es un bean.
 *
 * Dos usos:
 * - Validar: acumula TODOS los errores en vez de cortar en el primero, para que la
 *   empresa corrija el export de una sola vez.
 * - Importar: guarda lo que ya se creo para que los modulos siguientes lo referencien
 *   (las bicis buscan los anclajes de las estaciones del archivo por su codigo, los
 *   usuarios buscan los planes del archivo por su nombre).
 */
public class ContextoMigracion {

	/** Un export roto puede tener un error por fila: mas que esto no se lee en pantalla. */
	static final int MAX_ERRORES_REPORTADOS = 200;

	private static final Pattern NUMERO = Pattern.compile("\\d+");

	private final List<ErrorMigracion> errores = new ArrayList<>();
	private final List<ErrorMigracion> advertencias = new ArrayList<>();

	private final Map<String, Membresia> planesCreados = new HashMap<>();
	private final Map<String, List<Anclaje>> anclajesPorEstacion = new HashMap<>();
	private final Map<String, Coordenadas> coordenadasGeocodificadas = new HashMap<>();
	private final Map<ModuloMigracion, Integer> creados = new EnumMap<>(ModuloMigracion.class);

	// --- validacion ---

	public void agregarError(String ruta, String mensaje) {
		errores.add(new ErrorMigracion(ruta, mensaje));
	}

	public void agregarAdvertencia(String ruta, String mensaje) {
		advertencias.add(new ErrorMigracion(ruta, mensaje));
	}

	public boolean tieneErrores() {
		return !errores.isEmpty();
	}

	public int cantidadAdvertencias() {
		return advertencias.size();
	}

	/** Las advertencias agregadas desde la posicion dada (ej. solo las de la ejecucion, no las de la revision). */
	public List<ErrorMigracion> advertenciasDesde(int desde) {
		return List.copyOf(advertencias.subList(desde, advertencias.size()));
	}

	// --- referencias entre modulos durante la importacion ---

	public void registrarPlan(String nombre, Membresia plan) {
		planesCreados.put(Normalizacion.clave(nombre), plan);
	}

	/** Un plan creado por este mismo archivo, por nombre (sin distinguir mayusculas). */
	public Optional<Membresia> planCreado(String nombre) {
		return Optional.ofNullable(planesCreados.get(Normalizacion.clave(nombre)));
	}

	public void registrarEstacion(String codigo, List<Anclaje> anclajes) {
		anclajesPorEstacion.put(Normalizacion.clave(codigo), anclajes);
	}

	/** Los anclajes de una estacion creada por este archivo, ordenados por numero. */
	public List<Anclaje> anclajesDeEstacion(String codigo) {
		List<Anclaje> anclajes = anclajesPorEstacion.get(Normalizacion.clave(codigo));
		if (anclajes == null) {
			throw new IllegalStateException("la estacion " + codigo + " no se importo antes que sus bicis");
		}
		return anclajes;
	}

	/** Coordenadas resueltas antes de importar, para las estaciones que no las traian. */
	public void asignarCoordenadas(String codigoEstacion, Coordenadas coordenadas) {
		coordenadasGeocodificadas.put(Normalizacion.clave(codigoEstacion), coordenadas);
	}

	public Optional<Coordenadas> coordenadasGeocodificadas(String codigoEstacion) {
		return Optional.ofNullable(coordenadasGeocodificadas.get(Normalizacion.clave(codigoEstacion)));
	}

	public void contarCreados(ModuloMigracion modulo, int cantidad) {
		creados.merge(modulo, cantidad, Integer::sum);
	}

	public Map<ModuloMigracion, Integer> creados() {
		return Map.copyOf(creados);
	}

	// --- reporte ---

	/** archivo es null cuando ni siquiera se pudo leer. */
	public ReporteMigracion reporte(ArchivoMigracion archivo) {
		List<ErrorMigracion> ordenados = errores.stream().sorted(POR_RUTA).toList();
		List<ErrorMigracion> visibles = ordenados.stream().limit(MAX_ERRORES_REPORTADOS).toList();

		List<ModuloDetectado> modulos = archivo == null
				? List.of()
				: archivo.modulosPresentes().entrySet().stream()
						.map(e -> new ModuloDetectado(e.getKey(), e.getValue()))
						.toList();

		return new ReporteMigracion(
				errores.isEmpty(),
				archivo != null ? archivo.version() : null,
				archivo != null ? archivo.empresa() : null,
				modulos,
				visibles,
				ordenados.size() - visibles.size(),
				advertencias.stream().sorted(POR_RUTA).toList());
	}

	/**
	 * Orden "natural": bicicletas[2] antes que bicicletas[10]. Con el orden de String
	 * quedaria al reves, y el reporte saltaria de fila en fila.
	 */
	private static final Comparator<ErrorMigracion> POR_RUTA = (a, b) -> compararNatural(a.ruta(), b.ruta());

	private static int compararNatural(String a, String b) {
		Matcher ma = NUMERO.matcher(a);
		Matcher mb = NUMERO.matcher(b);
		int ia = 0;
		int ib = 0;
		while (ma.find() && mb.find()) {
			int texto = a.substring(ia, ma.start()).compareTo(b.substring(ib, mb.start()));
			if (texto != 0) {
				return texto;
			}
			int numero = Long.compare(Long.parseLong(ma.group()), Long.parseLong(mb.group()));
			if (numero != 0) {
				return numero;
			}
			ia = ma.end();
			ib = mb.end();
		}
		return a.substring(ia).compareTo(b.substring(ib));
	}
}
