package com.mediconecta.modulos.migracion.service.importador;

import com.mediconecta.modulos.migracion.dto.ArchivoMigracion;
import com.mediconecta.modulos.migracion.dto.ModuloMigracion;
import com.mediconecta.modulos.migracion.service.ContextoMigracion;


/**
 * Un modulo del archivo (planes, estaciones, bicicletas, usuarios). Sumar un modulo es
 * sumar una implementacion: el orquestador recibe todas por inyeccion y corre solo las
 * de las secciones que vinieron, en el orden de ModuloMigracion.
 *
 * Usan las entidades y sus metodos de dominio (anclarEn, ocupar, constructores) y los
 * repositorios, no los services de cada modulo: esos estan pensados para un request
 * (cortan en el primer error, geocodifican adentro de la transaccion) y aca hace falta
 * juntar todos los errores y escribir miles de filas.
 */
public interface ImportadorModulo {

	ModuloMigracion modulo();

	/**
	 * Validaciones que miran el archivo entero y la base: duplicados, referencias entre
	 * secciones, datos que ya existen. No escribe nada.
	 *
	 * Corre aunque Bean Validation haya encontrado errores (asi el reporte trae todo de
	 * una vez), por eso tiene que tolerar campos en null: los saltea, ya estan reportados.
	 */
	void validar(ArchivoMigracion archivo, ContextoMigracion contexto);

	/**
	 * Escribe. Se llama dentro de una transaccion y solo si validar() no dejo errores.
	 * Si igual encuentra un problema (algo cambio en la base entre validar e importar),
	 * lanza una excepcion y la transaccion se revierte entera.
	 *
	 * @return cuantas filas principales creo
	 */
	int importar(ArchivoMigracion archivo, ContextoMigracion contexto);
}
