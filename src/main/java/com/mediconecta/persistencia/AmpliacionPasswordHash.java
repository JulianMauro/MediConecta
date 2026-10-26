package com.mediconecta.persistencia;

import java.sql.Connection;
import java.sql.SQLException;

import javax.sql.DataSource;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;


/**
 * Lleva usuario.password_hash de varchar(100) a varchar(255) en las bases ya creadas.
 *
 * Hace falta porque ddl-auto=update crea columnas nuevas pero NO agranda las existentes:
 * cambiar el length en Usuario no alcanza. Con 100, un hash con prefijo de otra funcion
 * ({argon2}..., {pbkdf2-django}...) no entra y el INSERT de una migracion falla.
 *
 * Mismo enfoque que SincronizadorChecksDeEnums: corre al arrancar, antes de atender
 * requests y antes de los seeders, y no hace nada si la columna ya esta bien. Solo en
 * PostgreSQL: el perfil h2 crea la base de cero con el largo nuevo.
 */
@Component
public class AmpliacionPasswordHash implements SmartInitializingSingleton {

	private static final Logger log = LoggerFactory.getLogger(AmpliacionPasswordHash.class);
	private static final int LARGO = 255;

	private final DataSource dataSource;
	private final JdbcTemplate jdbcTemplate;

	public AmpliacionPasswordHash(DataSource dataSource, JdbcTemplate jdbcTemplate) {
		this.dataSource = dataSource;
		this.jdbcTemplate = jdbcTemplate;
	}

	@Override
	public void afterSingletonsInstantiated() {
		if (!esPostgres()) {
			return;
		}
		Integer actual = jdbcTemplate.query(
				"select character_maximum_length from information_schema.columns "
						+ "where table_name = 'usuario' and column_name = 'password_hash'",
				rs -> rs.next() ? rs.getInt(1) : null);
		if (actual == null || actual >= LARGO) {
			return;
		}
		jdbcTemplate.execute("alter table usuario alter column password_hash type varchar(" + LARGO + ")");
		log.info("usuario.password_hash ampliada de varchar({}) a varchar({})", actual, LARGO);
	}

	private boolean esPostgres() {
		try (Connection conexion = dataSource.getConnection()) {
			return "PostgreSQL".equals(conexion.getMetaData().getDatabaseProductName());
		} catch (SQLException e) {
			throw new IllegalStateException("no se pudo leer el tipo de base de datos", e);
		}
	}
}
