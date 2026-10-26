package com.mediconecta.modulos.migracion.service.importador;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import com.mediconecta.modulos.estacion.entity.Anclaje;
import com.mediconecta.modulos.estacion.entity.Estacion;
import com.mediconecta.modulos.estacion.entity.EstadoDock;
import com.mediconecta.modulos.estacion.repository.AnclajeRepository;
import com.mediconecta.modulos.estacion.repository.EstacionRepository;
import com.mediconecta.modulos.flota.entity.Bicicleta;
import com.mediconecta.modulos.flota.repository.BicicletaRepository;
import com.mediconecta.modulos.migracion.dto.ArchivoMigracion;
import com.mediconecta.modulos.migracion.dto.BicicletaMigracion;
import com.mediconecta.modulos.migracion.dto.EstacionMigracion;
import com.mediconecta.modulos.migracion.dto.ModuloMigracion;
import com.mediconecta.modulos.migracion.service.ContextoMigracion;
import com.mediconecta.modulos.migracion.service.Normalizacion;


/**
 * Crea las bicis del archivo YA ANCLADAS en una estacion, sin pasar por el almacen: la
 * empresa las tenia operando en la calle.
 *
 * La estacion puede ser una del mismo archivo (por codigo) o una que ya existe (por id).
 * Con `anclaje` la bici va a ese numero; sin el, al primer anclaje libre que no haya
 * pedido otra bici del archivo.
 */
@Component
class ImportadorBicicletas implements ImportadorModulo {

	private final BicicletaRepository bicicletaRepository;
	private final EstacionRepository estacionRepository;
	private final AnclajeRepository anclajeRepository;

	ImportadorBicicletas(BicicletaRepository bicicletaRepository, EstacionRepository estacionRepository,
			AnclajeRepository anclajeRepository) {
		this.bicicletaRepository = bicicletaRepository;
		this.estacionRepository = estacionRepository;
		this.anclajeRepository = anclajeRepository;
	}

	@Override
	public ModuloMigracion modulo() {
		return ModuloMigracion.BICICLETAS;
	}

	/** A donde va una bici: estacion del archivo (por codigo normalizado) o existente (por id). */
	private record Destino(String codigoArchivo, Long estacionId) {

		static Destino de(BicicletaMigracion b) {
			return b.estacion() != null ? new Destino(Normalizacion.clave(b.estacion()), null)
					: new Destino(null, b.estacionId());
		}

		String ruta(int i) {
			return "bicicletas[" + i + "]." + (codigoArchivo != null ? "estacion" : "estacionId");
		}

		String nombre() {
			return codigoArchivo != null ? "'" + codigoArchivo + "'" : "con id " + estacionId;
		}
	}

	@Override
	public void validar(ArchivoMigracion archivo, ContextoMigracion contexto) {
		List<BicicletaMigracion> bicis = archivo.bicicletas();
		validarCodigos(bicis, contexto);

		// Anclajes libres de cada destino: numero -> libre o no.
		Map<Destino, Map<Integer, Boolean>> anclajes = anclajesDisponibles(archivo, bicis);

		Map<Destino, List<Integer>> bicisPorDestino = new LinkedHashMap<>();
		Map<String, Integer> anclajePedido = new HashMap<>();
		for (int i = 0; i < bicis.size(); i++) {
			BicicletaMigracion b = bicis.get(i);
			if (b == null || !b.isReferenciaValida()) {
				continue;
			}
			Destino destino = Destino.de(b);
			Map<Integer, Boolean> numeros = anclajes.get(destino);
			if (numeros == null) {
				contexto.agregarError(destino.ruta(i), destino.codigoArchivo != null
						? "no hay ninguna estacion con ese codigo en la seccion 'estaciones' del archivo"
						: "no existe una estacion activa con ese id");
				continue;
			}
			bicisPorDestino.computeIfAbsent(destino, d -> new ArrayList<>()).add(i);

			if (b.anclaje() != null) {
				String ruta = "bicicletas[" + i + "].anclaje";
				Boolean libre = numeros.get(b.anclaje());
				if (libre == null) {
					contexto.agregarError(ruta, "la estacion " + destino.nombre() + " no tiene un anclaje con ese numero");
				} else if (!libre) {
					contexto.agregarError(ruta, "ese anclaje de la estacion " + destino.nombre()
							+ " no esta libre (ocupado o fuera de servicio)");
				}
				Integer anterior = anclajePedido.putIfAbsent(destino + "#" + b.anclaje(), i);
				if (anterior != null) {
					contexto.agregarError(ruta, "ese anclaje ya lo pidio bicicletas[" + anterior + "]");
				}
			}
		}

		// No pueden ir mas bicis que anclajes libres. Se marca la primera que no entra.
		bicisPorDestino.forEach((destino, indices) -> {
			long libres = anclajes.get(destino).values().stream().filter(Boolean::booleanValue).count();
			if (indices.size() > libres) {
				contexto.agregarError(destino.ruta(indices.get((int) libres)), "la estacion " + destino.nombre()
						+ " tiene " + libres + " anclajes libres y el archivo le asigna " + indices.size() + " bicis");
			}
		});
	}

	private void validarCodigos(List<BicicletaMigracion> bicis, ContextoMigracion contexto) {
		Set<String> codigos = bicis.stream()
				.filter(b -> b != null && !Normalizacion.vacio(b.codigo()))
				.map(b -> b.codigo().trim())
				.collect(Collectors.toSet());
		Set<String> existentes = codigos.isEmpty()
				? Set.of()
				: new HashSet<>(bicicletaRepository.codigosExistentesEntre(codigos));

		Map<String, Integer> primeraAparicion = new HashMap<>();
		for (int i = 0; i < bicis.size(); i++) {
			BicicletaMigracion b = bicis.get(i);
			if (b == null || Normalizacion.vacio(b.codigo())) {
				continue;
			}
			String codigo = b.codigo().trim();
			String ruta = "bicicletas[" + i + "].codigo";
			Integer anterior = primeraAparicion.putIfAbsent(codigo, i);
			if (anterior != null) {
				contexto.agregarError(ruta, "codigo repetido: ya aparece en bicicletas[" + anterior + "]");
			} else if (existentes.contains(codigo)) {
				contexto.agregarError(ruta, "ya existe una bicicleta con ese codigo");
			}
		}
	}

	/**
	 * Para cada estacion que se puede referenciar, sus anclajes y si estan libres.
	 * Las del archivo nacen con todos libres; las existentes se leen de la base.
	 */
	private Map<Destino, Map<Integer, Boolean>> anclajesDisponibles(ArchivoMigracion archivo,
			List<BicicletaMigracion> bicis) {
		Map<Destino, Map<Integer, Boolean>> anclajes = new HashMap<>();

		if (archivo.estaciones() != null) {
			for (EstacionMigracion e : archivo.estaciones()) {
				if (e != null && !Normalizacion.vacio(e.codigo()) && e.capacidad() != null && e.capacidad() > 0) {
					Map<Integer, Boolean> numeros = new HashMap<>();
					for (int n = 1; n <= e.capacidad(); n++) {
						numeros.put(n, true);
					}
					anclajes.putIfAbsent(new Destino(Normalizacion.clave(e.codigo()), null), numeros);
				}
			}
		}

		Set<Long> ids = bicis.stream()
				.filter(b -> b != null && b.estacionId() != null)
				.map(BicicletaMigracion::estacionId)
				.collect(Collectors.toSet());
		for (Estacion estacion : estacionRepository.findAllById(ids)) {
			if (!estacion.isActiva()) {
				continue;
			}
			Map<Integer, Boolean> numeros = anclajeRepository.findByEstacionIdOrderByNumero(estacion.getId()).stream()
					.collect(Collectors.toMap(Anclaje::getNumero, a -> a.getEstado() == EstadoDock.LIBRE));
			anclajes.put(new Destino(null, estacion.getId()), numeros);
		}
		return anclajes;
	}

	@Override
	public int importar(ArchivoMigracion archivo, ContextoMigracion contexto) {
		Map<Destino, List<BicicletaMigracion>> porDestino = new LinkedHashMap<>();
		for (BicicletaMigracion b : archivo.bicicletas()) {
			Objects.requireNonNull(b, "bicicleta null: validar() tendria que haberla frenado");
			porDestino.computeIfAbsent(Destino.de(b), d -> new ArrayList<>()).add(b);
		}

		List<Bicicleta> nuevas = new ArrayList<>();
		porDestino.forEach((destino, bicis) -> {
			// Se vuelven a leer adentro de la transaccion: entre validar e importar alguien
			// pudo devolver una bici a una estacion existente.
			List<Anclaje> libres = destino.codigoArchivo != null
					? contexto.anclajesDeEstacion(destino.codigoArchivo)
					: anclajeRepository.findByEstacionIdAndEstado(destino.estacionId, EstadoDock.LIBRE);
			Map<Integer, Anclaje> porNumero = libres.stream()
					.sorted(Comparator.comparingInt(Anclaje::getNumero))
					.collect(Collectors.toMap(Anclaje::getNumero, Function.identity(), (a, b) -> a, LinkedHashMap::new));

			// Primero las que piden un anclaje puntual, asi las otras no se lo quitan.
			for (BicicletaMigracion b : bicis) {
				if (b.anclaje() != null) {
					Anclaje anclaje = porNumero.remove(b.anclaje());
					if (anclaje == null) {
						throw new ResponseStatusException(HttpStatus.CONFLICT, "el anclaje " + b.anclaje()
								+ " de la estacion " + destino.nombre() + " dejo de estar libre: volve a validar el archivo");
					}
					nuevas.add(anclar(b, anclaje));
				}
			}
			var restantes = porNumero.values().iterator();
			for (BicicletaMigracion b : bicis) {
				if (b.anclaje() == null) {
					if (!restantes.hasNext()) {
						throw new ResponseStatusException(HttpStatus.CONFLICT, "la estacion " + destino.nombre()
								+ " se quedo sin anclajes libres: volve a validar el archivo");
					}
					Anclaje anclaje = restantes.next();
					restantes.remove();
					nuevas.add(anclar(b, anclaje));
				}
			}
		});

		bicicletaRepository.saveAll(nuevas);
		return nuevas.size();
	}

	private static Bicicleta anclar(BicicletaMigracion b, Anclaje anclaje) {
		anclaje.ocupar();
		return Bicicleta.migradaEn(b.codigo().trim(), anclaje);
	}
}
