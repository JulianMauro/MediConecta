package com.mediconecta.modulos.migracion.entity;


/** Como termino una ejecucion. Una validacion (dry-run) no deja registro. */
public enum EstadoMigracion {

	/** Se escribio todo. El mismo archivo (mismo SHA-256) ya no se puede volver a ejecutar. */
	EXITOSA,

	/** La transaccion se revirtio: no quedo ninguna fila de esta migracion. Se puede reintentar. */
	FALLIDA
}
