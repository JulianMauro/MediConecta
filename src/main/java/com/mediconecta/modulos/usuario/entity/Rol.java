package com.mediconecta.modulos.usuario.entity;


/** Roles del sistema. Definen que puede hacer cada usuario. */
public enum Rol {

	/**
	 * Todo lo de ADMIN mas el Migration Manager. No se crea desde la app: solo lo da de
	 * alta SuperadminInicialSeeder con variables de entorno.
	 */
	SUPERADMIN,
	ADMIN,
	CLIENTE;

	/**
	 * Si este rol alcanza para lo que pide `requerido`. SUPERADMIN incluye a ADMIN.
	 *
	 * Es la misma jerarquia que el RoleHierarchy de SecurityConfig, para los chequeos
	 * que se hacen a mano en los services (ej. "el propio usuario o un admin"):
	 * comparar con == dejaria afuera al superadmin.
	 */
	public boolean incluye(Rol requerido) {
		return this == requerido || (this == SUPERADMIN && requerido == ADMIN);
	}
}
