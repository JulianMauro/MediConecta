package com.mediconecta.modulos.migracion.lector;

import java.util.Arrays;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import com.mediconecta.modulos.migracion.dto.ArchivoMigracion;

import tools.jackson.core.JacksonException;
import tools.jackson.core.StreamReadFeature;
import tools.jackson.core.TokenStreamLocation;
import tools.jackson.core.exc.StreamReadException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.exc.MismatchedInputException;
import tools.jackson.databind.exc.UnrecognizedPropertyException;
import tools.jackson.databind.json.JsonMapper;


/**
 * Lector del formato v1 (JSON).
 *
 * Es estricto a proposito, mas que el JsonMapper de los controllers:
 * - Campo desconocido -> error. Un typo como "capacidd" no puede pasar en silencio y
 *   dejar la capacidad en null; en un archivo de miles de filas nadie lo veria.
 * - Clave repetida en un mismo objeto -> error. Si no, {"capacidad":10,"capacidad":0}
 *   se queda con el ultimo valor sin avisar.
 * - Basura despues del JSON -> error (dos exports pegados, por ejemplo).
 *
 * Los mensajes NUNCA incluyen el valor leido: los de Jackson si lo hacen, y el archivo
 * trae emails, DNIs y hashes que terminarian en pantalla.
 */
@Component
public class LectorJsonMigracion implements LectorArchivoMigracion {

	private final JsonMapper mapper;

	public LectorJsonMigracion(JsonMapper mapper) {
		this.mapper = mapper.rebuild()
				.enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
				.enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
				.enable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
				.enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
				.build();
	}

	@Override
	public ArchivoMigracion leer(byte[] contenido) {
		if (contenido.length == 0) {
			throw new ArchivoIlegibleException("", "el archivo esta vacio");
		}

		ArchivoMigracion archivo;
		try {
			archivo = mapper.readValue(contenido, ArchivoMigracion.class);
		} catch (JacksonException e) {
			throw new ArchivoIlegibleException(ruta(e), mensaje(e));
		}

		if (archivo == null) {
			throw new ArchivoIlegibleException("", "el archivo tiene que ser un objeto JSON, no null");
		}
		return archivo;
	}

	private static String mensaje(JacksonException e) {
		if (e instanceof UnrecognizedPropertyException u) {
			return "campo desconocido '" + u.getPropertyName() + "': revisa que este bien escrito";
		}
		if (e instanceof MismatchedInputException m && m.getTargetType() != null) {
			return "valor de tipo incorrecto: se esperaba " + tipoEsperado(m.getTargetType());
		}
		if (e instanceof StreamReadException) {
			// Clave duplicada, JSON cortado o mal formado, basura al final.
			String detalle = e.getOriginalMessage() != null && e.getOriginalMessage().startsWith("Duplicate")
					? "hay una clave repetida en el mismo objeto"
					: "el archivo no es un JSON valido";
			return detalle + ubicacion(e.getLocation());
		}
		return "el archivo no respeta el formato" + ubicacion(e.getLocation());
	}

	/** Describe el tipo sin mostrar el valor que vino. Para un enum, lista los validos. */
	private static String tipoEsperado(Class<?> tipo) {
		if (tipo.isEnum()) {
			return "uno de " + Arrays.stream(tipo.getEnumConstants())
					.map(c -> ((Enum<?>) c).name())
					.collect(Collectors.joining(", ", "[", "]"));
		}
		if (Number.class.isAssignableFrom(tipo) || (tipo.isPrimitive() && tipo != boolean.class)) {
			return "un numero";
		}
		if (tipo == String.class) {
			return "un texto";
		}
		if (tipo == java.time.LocalDate.class) {
			return "una fecha AAAA-MM-DD";
		}
		if (java.util.Collection.class.isAssignableFrom(tipo)) {
			return "una lista [...]";
		}
		return "un objeto {...}";
	}

	private static String ubicacion(TokenStreamLocation location) {
		if (location == null || location.getLineNr() < 0) {
			return "";
		}
		return " (linea " + location.getLineNr() + ", columna " + location.getColumnNr() + ")";
	}

	/** De la ruta de Jackson (lista de campos e indices) a "estaciones[3].capacidad". */
	private static String ruta(JacksonException e) {
		StringBuilder ruta = new StringBuilder();
		for (JacksonException.Reference ref : e.getPath()) {
			if (ref.getPropertyName() != null) {
				if (!ruta.isEmpty()) {
					ruta.append('.');
				}
				ruta.append(ref.getPropertyName());
			} else if (ref.getIndex() >= 0) {
				ruta.append('[').append(ref.getIndex()).append(']');
			}
		}
		return ruta.toString();
	}
}
