package com.mediconecta.seguridad.hash;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.DelegatingPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;


/**
 * Las funciones hash habilitadas por config. Arma el PasswordEncoder de todo el sistema y
 * valida los hashes que llegan en una migracion.
 *
 * app.seguridad.hash.habilitados: las que se pueden verificar (y migrar).
 * app.seguridad.hash.default: con cual se hashean las claves nuevas y el re-hasheo.
 *
 * Una config mal escrita frena el arranque: es mejor que enterarse en el primer login.
 */
@Component
public class FuncionesHash {

	private static final Pattern FORMATO_ID = Pattern.compile("^[a-z0-9-]{1,30}$");

	private final Map<String, FuncionHash> habilitadas;
	private final Set<String> implementadas;
	private final String porDefecto;

	public FuncionesHash(List<FuncionHash> funciones,
			@Value("${app.seguridad.hash.habilitados}") List<String> habilitados,
			@Value("${app.seguridad.hash.default}") String porDefecto) {
		Map<String, FuncionHash> porId = funciones.stream()
				.collect(Collectors.toMap(FuncionHash::id, Function.identity(), (a, b) -> {
					throw new IllegalStateException("dos FuncionHash con el mismo id: " + a.id());
				}, LinkedHashMap::new));
		porId.keySet().stream()
				.filter(id -> !FORMATO_ID.matcher(id).matches())
				.findFirst()
				.ifPresent(id -> {
					throw new IllegalStateException("id de FuncionHash invalido '" + id
							+ "': solo minusculas, numeros y guiones");
				});

		Map<String, FuncionHash> elegidas = new LinkedHashMap<>();
		for (String crudo : habilitados) {
			String id = crudo.trim();
			FuncionHash funcion = porId.get(id);
			if (funcion == null) {
				throw new IllegalStateException("app.seguridad.hash.habilitados: no hay una FuncionHash con id '" + id
						+ "'. Implementadas: " + porId.keySet());
			}
			elegidas.put(id, funcion);
		}
		String idDefault = porDefecto.trim();
		if (!elegidas.containsKey(idDefault)) {
			throw new IllegalStateException("app.seguridad.hash.default ('" + idDefault
					+ "') tiene que estar en app.seguridad.hash.habilitados " + elegidas.keySet());
		}

		this.habilitadas = Map.copyOf(elegidas);
		this.implementadas = Set.copyOf(porId.keySet());
		this.porDefecto = idDefault;
	}

	/**
	 * El encoder de todo el sistema (login, altas, seeders).
	 *
	 * - encode() siempre usa la funcion default y le pone su prefijo: {bcrypt}$2a$10$...
	 * - matches() mira el prefijo del hash guardado y delega en esa funcion.
	 * - Los hashes SIN prefijo son los creados antes de este cambio, todos BCrypt: se
	 *   verifican con BCrypt. Ese mismo encoder recibe los de un prefijo deshabilitado, que
	 *   simplemente no validan (401, no 500).
	 * - upgradeEncoding() da true para todo hash que no sea de la default: en el proximo
	 *   login se re-hashea (ver UserDetailsServiceImpl.updatePassword).
	 */
	public PasswordEncoder passwordEncoder() {
		Map<String, PasswordEncoder> encoders = habilitadas.entrySet().stream()
				.collect(Collectors.toMap(Map.Entry::getKey, e -> e.getValue().encoder()));
		DelegatingPasswordEncoder delegating = new DelegatingPasswordEncoder(porDefecto, encoders);
		delegating.setDefaultPasswordEncoderForMatches(implementada(FuncionBcrypt.ID).encoder());
		return delegating;
	}

	/** Si se pueden importar hashes de esta funcion. Devuelve el problema, o vacio. */
	public Optional<String> validarAlgoritmo(String id) {
		if (habilitadas.containsKey(id)) {
			return Optional.empty();
		}
		return Optional.of("algoritmoHash '" + id + "' no soportado. Validos: " + habilitadasOrdenadas());
	}

	/** Validacion de un hash importado. Devuelve el problema, o vacio si se puede guardar. */
	public Optional<String> validarImportado(String id, String hash) {
		Optional<String> algoritmo = validarAlgoritmo(id);
		if (algoritmo.isPresent()) {
			return algoritmo;
		}
		if (!habilitadas.get(id).reconoce(hash)) {
			return Optional.of("el passwordHash no tiene el formato de " + id);
		}
		return Optional.empty();
	}

	/**
	 * Lo que se guarda en password_hash para un hash importado ya validado: {id} + el hash
	 * (o el hash envuelto, si la funcion lo pide). NUNCA pasar por encode(): seria el hash
	 * del hash y el usuario no podria entrar.
	 */
	public String paraGuardar(String id, String hash) {
		FuncionHash funcion = habilitadas.get(id);
		if (funcion == null) {
			throw new IllegalArgumentException("algoritmoHash no habilitado: " + id);
		}
		return "{" + id + "}" + funcion.paraGuardar(hash);
	}

	/** Implementadas pero apagadas por config: si quedan usuarios con ese prefijo, no pueden entrar. */
	public Set<String> implementadasNoHabilitadas() {
		return implementadas.stream().filter(id -> !habilitadas.containsKey(id)).collect(Collectors.toSet());
	}

	private FuncionHash implementada(String id) {
		FuncionHash funcion = habilitadas.get(id);
		if (funcion != null) {
			return funcion;
		}
		// BCrypt siempre existe (es el formato de los hashes sin prefijo), aunque no este habilitado.
		return new FuncionBcrypt();
	}

	private List<String> habilitadasOrdenadas() {
		return habilitadas.keySet().stream().sorted().toList();
	}
}
