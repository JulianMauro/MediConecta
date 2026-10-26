package com.mediconecta.seguridad.hash;

import org.springframework.security.crypto.password.PasswordEncoder;


/**
 * Una funcion hash de claves que el sistema sabe verificar.
 *
 * Cada hash guardado en usuario.password_hash lleva adelante el id de su funcion entre
 * llaves ({bcrypt}$2a$10$...): asi conviven las claves propias con las de usuarios
 * migrados de otras empresas, y en el login se usa la que corresponde a cada uno.
 *
 * Sumar una funcion (cuando una empresa migra con otro algoritmo) es sumar una clase
 * @Component que implemente esto y agregar su id a app.seguridad.hash.habilitados.
 * Ver PLAN-migration-manager.md, punto 11, para lo que hay que pedirle a la empresa.
 */
public interface FuncionHash {

	/**
	 * Lo que la empresa pone en algoritmoHash y lo que queda como prefijo: {id}hash.
	 * Solo minusculas, numeros y guiones (va entre llaves y en la config).
	 */
	String id();

	/**
	 * Si el hash tiene el formato de esta funcion. Lo usa la migracion para rechazar, antes
	 * de escribir, un hash que no corresponde al algoritmo declarado: ese usuario no podria
	 * entrar nunca.
	 */
	boolean reconoce(String hash);

	/**
	 * Verifica claves en el login. Solo la funcion default necesita encode(): las heredadas
	 * pueden tirar UnsupportedOperationException, porque nunca se hashea nada nuevo con ellas.
	 */
	PasswordEncoder encoder();

	/**
	 * Lo que se guarda despues del prefijo para un hash importado. Por defecto, tal cual.
	 * Una funcion debil (MD5, SHA-1 sin salt) lo sobreescribe para envolverlo en BCrypt y no
	 * dejar el hash debil expuesto en la base.
	 */
	default String paraGuardar(String hashImportado) {
		return hashImportado;
	}
}
