package com.mediconecta.ia;


/** Un modelo de IA. La app habla con GatewayIA; esto es lo unico que cambia si se cambia de proveedor. */
public interface ProveedorIA {

	/** false = falta la API key: la app funciona igual, sin IA. */
	boolean habilitado();

	/**
	 * @param instrucciones lo que tiene que hacer, escrito por nosotros
	 * @param datos         sobre que trabaja: puede traer texto de usuarios
	 * @param formato       record que la respuesta tiene que cumplir
	 */
	<T> T completar(String instrucciones, String datos, Class<T> formato);
}
