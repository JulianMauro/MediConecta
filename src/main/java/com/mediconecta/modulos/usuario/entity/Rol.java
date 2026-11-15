package com.mediconecta.modulos.usuario.entity;


/** Roles del sistema. Definen que puede hacer cada usuario. */
public enum Rol {

	/**
	 * Todo lo de ADMIN mas el Migration Manager. No se crea desde la app: solo lo da de
	 * alta SuperadminInicialSeeder con variables de entorno.
	 */
	SUPERADMIN,
	ADMIN,
	/** Personal de flota: mueve bicis, rebalancea y maneja el taller. No ve pagos ni cuentas. */
	OPERADOR,
	/** Personal comercial: planes, cupones, pagos y reembolsos. No toca la flota. */
	FINANZAS,
	/** Solo lectura: ve reportes, tablas, fichas y el log de auditoria, y no cambia nada. */
	AUDITOR,
	CLIENTE;

	/**
	 * Si este rol alcanza para lo que pide `requerido`.
	 * SUPERADMIN incluye a todos los de personal; ADMIN, a OPERADOR, FINANZAS y AUDITOR; y
	 * OPERADOR y FINANZAS, a AUDITOR (todo el personal puede mirar).
	 *
	 * Es la misma jerarquia que el RoleHierarchy de SecurityConfig, para los chequeos
	 * que se hacen a mano en los services (ej. "el propio usuario o un admin"):
	 * comparar con == dejaria afuera al superadmin.
	 */
	public boolean incluye(Rol requerido) {
		if (this == requerido) {
			return true;
		}
		return switch (this) {
			case SUPERADMIN -> requerido != CLIENTE;
			case ADMIN -> requerido == OPERADOR || requerido == FINANZAS || requerido == AUDITOR;
			case OPERADOR, FINANZAS -> requerido == AUDITOR;
			default -> false;
		};
	}

	/** Cualquier rol que entra al panel (todos menos el cliente). */
	public boolean esPersonal() {
		return this != CLIENTE;
	}
}
