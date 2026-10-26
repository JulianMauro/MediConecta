package com.mediconecta.modulos.migracion.service;

import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.concurrent.locks.ReentrantLock;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import com.mediconecta.modulos.estacion.service.GeocodingService;
import com.mediconecta.modulos.migracion.dto.ArchivoMigracion;
import com.mediconecta.modulos.migracion.dto.EstacionMigracion;
import com.mediconecta.modulos.migracion.dto.MigracionResponse;
import com.mediconecta.modulos.migracion.dto.ModuloMigracion;
import com.mediconecta.modulos.migracion.dto.ReporteMigracion;
import com.mediconecta.modulos.migracion.dto.ResultadoMigracion;
import com.mediconecta.modulos.migracion.entity.EstadoMigracion;
import com.mediconecta.modulos.migracion.entity.Migracion;
import com.mediconecta.modulos.migracion.lector.ArchivoIlegibleException;
import com.mediconecta.modulos.migracion.lector.LectorArchivoMigracion;
import com.mediconecta.modulos.migracion.repository.MigracionRepository;
import com.mediconecta.modulos.migracion.service.importador.ImportadorModulo;
import com.mediconecta.modulos.usuario.repository.UsuarioRepository;
import com.mediconecta.seguridad.UserPrincipal;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;


/**
 * Orquesta la migracion de una empresa existente: lee el archivo, detecta que modulos
 * trae, lo valida entero y recien entonces escribe.
 *
 * No es @Transactional a proposito: la escritura vive en EscritorMigracion, y lo que va
 * antes (validar, geocodificar contra Google) y despues (registrar un fallo) tiene que
 * quedar afuera de esa transaccion.
 */
@Service
public class MigracionService {

	private static final Logger log = LoggerFactory.getLogger(MigracionService.class);

	private final LectorArchivoMigracion lector;
	private final Validator validator;
	private final List<ImportadorModulo> importadores;
	private final EscritorMigracion escritor;
	private final GeocodingService geocodingService;
	private final MigracionRepository migracionRepository;
	private final UsuarioRepository usuarioRepository;
	private final int maxFilas;

	/**
	 * Una migracion a la vez. Dos ejecuciones del mismo archivo en paralelo pasarian las
	 * dos el chequeo de SHA-256, y dos archivos distintos podrian pedir el mismo anclaje.
	 * Es un lock en memoria: alcanza mientras el backend corra en una sola instancia
	 * (docker-compose.prod.yml levanta una). Con varias habria que llevarlo a la base.
	 */
	private final ReentrantLock enCurso = new ReentrantLock();

	public MigracionService(LectorArchivoMigracion lector, Validator validator, List<ImportadorModulo> importadores,
			EscritorMigracion escritor, GeocodingService geocodingService, MigracionRepository migracionRepository,
			UsuarioRepository usuarioRepository, @Value("${app.migracion.max-filas}") int maxFilas) {
		this.lector = lector;
		this.validator = validator;
		this.importadores = importadores;
		this.escritor = escritor;
		this.geocodingService = geocodingService;
		this.migracionRepository = migracionRepository;
		this.usuarioRepository = usuarioRepository;
		this.maxFilas = maxFilas;
	}

	/**
	 * Revisa el archivo sin escribir nada.
	 *
	 * Siempre devuelve un reporte, aunque el archivo sea ilegible: un JSON roto es un
	 * problema del archivo, igual que un email mal escrito, y la pantalla lo muestra en
	 * el mismo lugar.
	 */
	public ReporteMigracion validar(MultipartFile archivo) {
		ContextoMigracion contexto = new ContextoMigracion();
		ArchivoMigracion datos = revisar(bytes(archivo), contexto);
		return contexto.reporte(datos);
	}

	/**
	 * Ejecuta la migracion: la misma revision que validar(), y si no hay ningun error,
	 * escribe todo en una transaccion y deja el registro de auditoria.
	 *
	 * @throws MigracionInvalidaException si el archivo tiene errores (-> 422 con el reporte)
	 * @throws ResponseStatusException 409 si el archivo ya se migro, si hay otra migracion
	 *         en curso, o si la base cambio entre la revision y la escritura
	 */
	public ResultadoMigracion ejecutar(UserPrincipal superadmin, MultipartFile archivo) {
		byte[] contenido = bytes(archivo);
		String sha256 = sha256(contenido);

		if (!enCurso.tryLock()) {
			throw new ResponseStatusException(HttpStatus.CONFLICT,
					"ya hay una migracion en curso: espera a que termine y volve a intentar");
		}
		try {
			if (migracionRepository.existsBySha256AndEstado(sha256, EstadoMigracion.EXITOSA)) {
				throw new ResponseStatusException(HttpStatus.CONFLICT,
						"este archivo ya se migro: ejecutarlo de nuevo duplicaria la flota y los usuarios");
			}

			ContextoMigracion contexto = new ContextoMigracion();
			ArchivoMigracion datos = revisar(contenido, contexto);
			if (contexto.tieneErrores()) {
				throw new MigracionInvalidaException(contexto.reporte(datos));
			}

			// Las de la revision ya se vieron antes de ejecutar (y hablan en futuro: "se va a
			// crear..."): la respuesta lleva solo lo que paso al ejecutar.
			int advertenciasDeLaRevision = contexto.cantidadAdvertencias();
			geocodificarEstacionesSinCoordenadas(datos, contexto);

			Migracion migracion;
			try {
				migracion = escritor.ejecutar(datos, contexto, importadoresPresentes(datos), superadmin.getId(),
						archivo.getOriginalFilename(), sha256);
			} catch (RuntimeException e) {
				throw registrarFallo(superadmin, archivo.getOriginalFilename(), sha256, datos, e);
			}

			// Ids y conteos, nunca datos del archivo (Ley 25.326).
			log.info("auditoria: el superadmin {} ejecuto la migracion {}: {}", superadmin.getId(), migracion.getId(),
					contexto.creados());
			return new ResultadoMigracion(MigracionResponse.desde(migracion),
					contexto.advertenciasDesde(advertenciasDeLaRevision));
		} finally {
			enCurso.unlock();
		}
	}

	@Transactional(readOnly = true)
	public List<MigracionResponse> historial() {
		return migracionRepository.findAllByOrderByFechaDescIdDesc().stream()
				.map(MigracionResponse::desde)
				.toList();
	}

	/** Los importadores de las secciones que vinieron, en orden de ejecucion (el de ModuloMigracion). */
	List<ImportadorModulo> importadoresPresentes(ArchivoMigracion datos) {
		Map<ModuloMigracion, Integer> presentes = datos.modulosPresentes();
		return importadores.stream()
				.filter(i -> presentes.containsKey(i.modulo()))
				.sorted(Comparator.comparing(ImportadorModulo::modulo))
				.toList();
	}

	/**
	 * Lee y valida el archivo, acumulando los problemas en el contexto.
	 * Devuelve null si ni siquiera se pudo leer (el error ya quedo en el contexto).
	 */
	private ArchivoMigracion revisar(byte[] contenido, ContextoMigracion contexto) {
		ArchivoMigracion datos;
		try {
			datos = lector.leer(contenido);
		} catch (ArchivoIlegibleException e) {
			contexto.agregarError(e.getRuta(), e.getMessage());
			return null;
		}

		validarEstructura(datos, contexto);
		// Corre aunque la estructura tenga errores: asi el reporte trae los de la base
		// tambien (emails tomados, codigos repetidos) y se corrige todo en una vuelta.
		importadoresPresentes(datos).forEach(i -> i.validar(datos, contexto));
		return datos;
	}

	/** Lo que se puede revisar sin mirar la base: formato, obligatorios, rangos, modulos. */
	private void validarEstructura(ArchivoMigracion datos, ContextoMigracion contexto) {
		for (ConstraintViolation<ArchivoMigracion> violacion : validator.validate(datos)) {
			contexto.agregarError(ruta(violacion), violacion.getMessage());
		}

		if (datos.version() != null && datos.version() != ArchivoMigracion.VERSION_SOPORTADA) {
			contexto.agregarError("version", "version " + datos.version() + " no soportada: este sistema lee la "
					+ ArchivoMigracion.VERSION_SOPORTADA);
		}

		Map<ModuloMigracion, Integer> modulos = datos.modulosPresentes();
		if (modulos.isEmpty()) {
			contexto.agregarError("", "el archivo no trae ninguna seccion: indica al menos una de planes, "
					+ "estaciones, bicicletas o usuarios");
		}
		modulos.forEach((modulo, filas) -> {
			if (filas == 0) {
				contexto.agregarAdvertencia(modulo.name().toLowerCase(), "la seccion vino vacia: no se importa nada");
			}
		});

		if (datos.totalFilas() > maxFilas) {
			contexto.agregarError("", "el archivo trae " + datos.totalFilas() + " filas y el maximo por migracion es "
					+ maxFilas + ": dividilo en varios archivos");
		}

		if (datos.algoritmoHash() != null && !modulos.containsKey(ModuloMigracion.USUARIOS)) {
			contexto.agregarAdvertencia("algoritmoHash", "no hay usuarios en el archivo: el algoritmoHash se ignora");
		}
	}

	/**
	 * Resuelve las coordenadas ANTES de abrir la transaccion: son llamadas HTTP a Google
	 * (hasta 8s cada una con los timeouts de GeocodingService) y no tiene sentido tener
	 * una transaccion abierta, con locks y una conexion del pool, esperandolas.
	 *
	 * Que falle no frena la migracion: la estacion se crea igual, sin pin en el mapa, como
	 * en el alta manual. Queda como advertencia en la respuesta.
	 */
	private void geocodificarEstacionesSinCoordenadas(ArchivoMigracion datos, ContextoMigracion contexto) {
		if (datos.estaciones() == null) {
			return;
		}
		for (int i = 0; i < datos.estaciones().size(); i++) {
			EstacionMigracion e = datos.estaciones().get(i);
			if (e.latitud() != null) {
				continue;
			}
			String ruta = "estaciones[" + i + "].direccion";
			geocodingService.geocodificar(e.direccion().trim()).ifPresentOrElse(
					c -> contexto.asignarCoordenadas(e.codigo(), c),
					() -> contexto.agregarAdvertencia(ruta, "no se pudo geocodificar: la estacion quedo sin "
							+ "ubicacion en el mapa (completala con 'Geocodificar' desde el panel)"));
		}
	}

	/**
	 * La transaccion ya se revirtio: no quedo nada de esta migracion. Se deja constancia
	 * del intento y se devuelve la excepcion a lanzar.
	 *
	 * El motivo que se guarda y se loguea es propio, nunca el mensaje de la excepcion: el
	 * de una violacion de constraint trae el valor (ej. el email repetido).
	 */
	private RuntimeException registrarFallo(UserPrincipal superadmin, String nombreArchivo, String sha256,
			ArchivoMigracion datos, RuntimeException e) {
		RuntimeException aLanzar;
		String motivo;
		if (e instanceof ResponseStatusException rse) {
			aLanzar = rse;
			motivo = rse.getReason();
		} else if (e instanceof DataIntegrityViolationException) {
			motivo = "un dato del archivo ya existe en la base (se creo despues de validar): volve a validar el archivo";
			aLanzar = new ResponseStatusException(HttpStatus.CONFLICT, motivo);
		} else {
			motivo = "error inesperado al escribir (" + e.getClass().getSimpleName() + ")";
			aLanzar = e;
		}

		log.warn("auditoria: fallo la migracion del superadmin {}: {}", superadmin.getId(), motivo);
		try {
			migracionRepository.save(Migracion.fallida(usuarioRepository.getReferenceById(superadmin.getId()),
					nombreArchivo, sha256, datos.empresa(), motivo));
		} catch (RuntimeException alGuardar) {
			// No tapar el error original con uno de la auditoria.
			log.error("no se pudo registrar la migracion fallida: {}", alGuardar.getClass().getSimpleName());
		}
		return aLanzar;
	}

	/**
	 * Hibernate Validator arma rutas como "planes[0].<list element>" para las
	 * restricciones sobre los elementos de una lista: se limpia para que quede "planes[0]".
	 */
	private static String ruta(ConstraintViolation<?> violacion) {
		return violacion.getPropertyPath().toString().replaceAll("\\.?<list element>", "");
	}

	private static String sha256(byte[] contenido) {
		try {
			return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(contenido));
		} catch (NoSuchAlgorithmException e) {
			// Toda JVM esta obligada a traer SHA-256.
			throw new IllegalStateException(e);
		}
	}

	private static byte[] bytes(MultipartFile archivo) {
		if (archivo == null || archivo.isEmpty()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "no se recibio ningun archivo");
		}
		try {
			return archivo.getBytes();
		} catch (IOException e) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "no se pudo leer el archivo subido");
		}
	}
}
