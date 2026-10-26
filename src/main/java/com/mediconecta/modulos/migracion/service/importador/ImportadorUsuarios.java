package com.mediconecta.modulos.migracion.service.importador;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import com.mediconecta.modulos.membresia.entity.Membresia;
import com.mediconecta.modulos.membresia.entity.SuscripcionUsuario;
import com.mediconecta.modulos.membresia.repository.MembresiaRepository;
import com.mediconecta.modulos.membresia.repository.SuscripcionUsuarioRepository;
import com.mediconecta.modulos.migracion.dto.ArchivoMigracion;
import com.mediconecta.modulos.migracion.dto.ModuloMigracion;
import com.mediconecta.modulos.migracion.dto.PlanMigracion;
import com.mediconecta.modulos.migracion.dto.UsuarioMigracion;
import com.mediconecta.modulos.migracion.service.ContextoMigracion;
import com.mediconecta.modulos.migracion.service.Normalizacion;
import com.mediconecta.modulos.usuario.entity.Rol;
import com.mediconecta.modulos.usuario.entity.Usuario;
import com.mediconecta.modulos.usuario.repository.UsuarioRepository;
import com.mediconecta.seguridad.hash.FuncionesHash;


/**
 * Crea los usuarios del archivo y, si traen plan, su suscripcion vigente hasta planVence.
 *
 * La clave llega ya hasheada y se guarda tal cual, con el prefijo de su funcion
 * ({bcrypt}$2a$...): NO pasa por passwordEncoder.encode(), que guardaria el hash del hash
 * y ningun usuario migrado podria entrar. Que funciones se aceptan lo decide FuncionesHash.
 */
@Component
class ImportadorUsuarios implements ImportadorModulo {

	private final UsuarioRepository usuarioRepository;
	private final MembresiaRepository membresiaRepository;
	private final SuscripcionUsuarioRepository suscripcionRepository;
	private final FuncionesHash funcionesHash;
	private final Clock clock;

	@Autowired
	ImportadorUsuarios(UsuarioRepository usuarioRepository, MembresiaRepository membresiaRepository,
			SuscripcionUsuarioRepository suscripcionRepository, FuncionesHash funcionesHash) {
		this(usuarioRepository, membresiaRepository, suscripcionRepository, funcionesHash, Clock.systemDefaultZone());
	}

	/** Para los tests: fija "hoy" para la regla de planes vencidos. */
	ImportadorUsuarios(UsuarioRepository usuarioRepository, MembresiaRepository membresiaRepository,
			SuscripcionUsuarioRepository suscripcionRepository, FuncionesHash funcionesHash, Clock clock) {
		this.usuarioRepository = usuarioRepository;
		this.membresiaRepository = membresiaRepository;
		this.suscripcionRepository = suscripcionRepository;
		this.funcionesHash = funcionesHash;
		this.clock = clock;
	}

	@Override
	public ModuloMigracion modulo() {
		return ModuloMigracion.USUARIOS;
	}

	@Override
	public void validar(ArchivoMigracion archivo, ContextoMigracion contexto) {
		List<UsuarioMigracion> usuarios = archivo.usuarios();

		validarUnicos(usuarios, contexto, "email", u -> Normalizacion.email(u.email()),
				usuarioRepository::emailsExistentesEntre);
		validarUnicos(usuarios, contexto, "dni", u -> Normalizacion.opcional(u.dni()),
				usuarioRepository::dnisExistentesEntre);
		validarHashes(archivo, contexto);
		validarPlanes(archivo, contexto);

		long admins = usuarios.stream().filter(u -> u != null && u.rol() == Rol.ADMIN).count();
		if (admins > 0) {
			// No es un error, pero una cuenta ADMIN puede ver los datos de todos: que se vea antes de ejecutar.
			contexto.agregarAdvertencia("usuarios", admins == 1 ? "se va a crear 1 cuenta con rol ADMIN"
					: "se van a crear " + admins + " cuentas con rol ADMIN");
		}
	}

	/** Email y DNI: unicos dentro del archivo y contra la base, con una sola query cada uno. */
	private static void validarUnicos(List<UsuarioMigracion> usuarios, ContextoMigracion contexto, String campo,
			Function<UsuarioMigracion, String> valor,
			Function<Set<String>, List<String>> existentesEnBase) {
		Set<String> valores = usuarios.stream()
				.filter(Objects::nonNull)
				.map(valor)
				.filter(v -> !Normalizacion.vacio(v))
				.collect(Collectors.toSet());
		Set<String> existentes = valores.isEmpty() ? Set.of() : new HashSet<>(existentesEnBase.apply(valores));

		Map<String, Integer> primeraAparicion = new HashMap<>();
		for (int i = 0; i < usuarios.size(); i++) {
			UsuarioMigracion u = usuarios.get(i);
			String v = u == null ? null : valor.apply(u);
			if (Normalizacion.vacio(v)) {
				continue;
			}
			String ruta = "usuarios[" + i + "]." + campo;
			Integer anterior = primeraAparicion.putIfAbsent(v, i);
			if (anterior != null) {
				contexto.agregarError(ruta, campo + " repetido: ya aparece en usuarios[" + anterior + "]");
			} else if (existentes.contains(v)) {
				contexto.agregarError(ruta, "ya existe un usuario con ese " + campo);
			}
		}
	}

	/**
	 * Cada hash tiene que ser de una funcion habilitada y tener su formato: un hash que no
	 * corresponde a la funcion declarada nunca valida, y ese usuario no podria entrar.
	 */
	private void validarHashes(ArchivoMigracion archivo, ContextoMigracion contexto) {
		String algoritmoRaiz = archivo.algoritmoHashEfectivo();
		Optional<String> problemaRaiz = funcionesHash.validarAlgoritmo(algoritmoRaiz);
		problemaRaiz.ifPresent(p -> contexto.agregarError("algoritmoHash", p));

		List<UsuarioMigracion> usuarios = archivo.usuarios();
		for (int i = 0; i < usuarios.size(); i++) {
			UsuarioMigracion u = usuarios.get(i);
			if (u == null) {
				continue;
			}
			if (u.algoritmoHash() != null) {
				Optional<String> problema = funcionesHash.validarAlgoritmo(u.algoritmoHash());
				if (problema.isPresent()) {
					contexto.agregarError("usuarios[" + i + "].algoritmoHash", problema.get());
					continue;
				}
			} else if (problemaRaiz.isPresent()) {
				// Ya se reporto una vez en la raiz: no repetirlo en cada usuario.
				continue;
			}
			if (!Normalizacion.vacio(u.passwordHash())) {
				String ruta = "usuarios[" + i + "].passwordHash";
				funcionesHash.validarImportado(algoritmo(archivo, u), u.passwordHash())
						.ifPresent(p -> contexto.agregarError(ruta, p));
			}
		}
	}

	/** El algoritmo del usuario, o el de la raiz del archivo (bcrypt si no hay ninguno). */
	private static String algoritmo(ArchivoMigracion archivo, UsuarioMigracion u) {
		return u.algoritmoHash() != null ? u.algoritmoHash() : archivo.algoritmoHashEfectivo();
	}

	private void validarPlanes(ArchivoMigracion archivo, ContextoMigracion contexto) {
		Set<String> planesDelArchivo = archivo.planes() == null ? Set.of() : archivo.planes().stream()
				.filter(p -> p != null && !Normalizacion.vacio(p.nombre()))
				.map(PlanMigracion::nombre)
				.map(Normalizacion::clave)
				.collect(Collectors.toSet());
		Map<String, Integer> enBase = new HashMap<>();
		LocalDate hoy = LocalDate.now(clock);

		List<UsuarioMigracion> usuarios = archivo.usuarios();
		for (int i = 0; i < usuarios.size(); i++) {
			UsuarioMigracion u = usuarios.get(i);
			if (u == null || Normalizacion.vacio(u.plan())) {
				continue;
			}
			String clave = Normalizacion.clave(u.plan());
			if (!planesDelArchivo.contains(clave)) {
				int encontrados = enBase.computeIfAbsent(clave,
						c -> membresiaRepository.findByNombreIgnoreCaseAndActivaTrue(c).size());
				if (encontrados == 0) {
					contexto.agregarError("usuarios[" + i + "].plan",
							"no existe ese plan ni en la seccion 'planes' ni entre los planes activos");
				} else if (encontrados > 1) {
					contexto.agregarError("usuarios[" + i + "].plan",
							"hay " + encontrados + " planes activos con ese nombre: no se sabe cual asignar");
				}
			}
			if (u.planVence() != null && u.planVence().isBefore(hoy)) {
				contexto.agregarError("usuarios[" + i + "].planVence",
						"el plan ya vencio: un plan vencido no se migra (sacale 'plan' y 'planVence')");
			}
		}
	}

	@Override
	public int importar(ArchivoMigracion archivo, ContextoMigracion contexto) {
		Instant ahora = clock.instant();

		for (UsuarioMigracion u : archivo.usuarios()) {
			Objects.requireNonNull(u, "usuario null: validar() tendria que haberlo frenado");

			Usuario usuario = usuarioRepository.save(new Usuario(
					u.nombre().trim(),
					u.apellido().trim(),
					Normalizacion.email(u.email()),
					funcionesHash.paraGuardar(algoritmo(archivo, u), u.passwordHash()),
					Normalizacion.opcional(u.dni()),
					Normalizacion.opcional(u.telefono()),
					u.rol()));

			if (u.plan() != null) {
				// Vigente hasta el final del dia de planVence, en la zona del servidor (la misma
				// que usa ViajeService para el limite de viajes por dia).
				Instant fin = u.planVence().plusDays(1).atStartOfDay(clock.getZone()).toInstant();
				suscripcionRepository.save(new SuscripcionUsuario(usuario, plan(u.plan(), contexto), ahora, fin));
			}
		}
		return archivo.usuarios().size();
	}

	private Membresia plan(String nombre, ContextoMigracion contexto) {
		return contexto.planCreado(nombre).orElseGet(() -> {
			List<Membresia> enBase = membresiaRepository.findByNombreIgnoreCaseAndActivaTrue(nombre.trim());
			if (enBase.size() != 1) {
				throw new ResponseStatusException(HttpStatus.CONFLICT,
						"el plan de un usuario cambio desde la validacion: volve a validar el archivo");
			}
			return enBase.get(0);
		});
	}
}
