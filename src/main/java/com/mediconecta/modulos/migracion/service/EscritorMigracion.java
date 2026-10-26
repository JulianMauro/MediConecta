package com.mediconecta.modulos.migracion.service;

import java.util.List;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.mediconecta.modulos.migracion.dto.ArchivoMigracion;
import com.mediconecta.modulos.migracion.entity.Migracion;
import com.mediconecta.modulos.migracion.repository.MigracionRepository;
import com.mediconecta.modulos.migracion.service.importador.ImportadorModulo;
import com.mediconecta.modulos.usuario.repository.UsuarioRepository;


/**
 * La unica parte de la migracion que escribe, en UNA transaccion: todo o nada. Una
 * migracion a medias deja bicis sin estacion o usuarios sin plan, y re-ejecutar el
 * archivo chocaria contra lo que si se creo.
 *
 * Es un bean aparte de MigracionService a proposito: @Transactional funciona por proxy,
 * y un metodo llamado desde la misma clase no pasa por el proxy (no abriria transaccion).
 * Ademas deja afuera de la transaccion lo lento y externo (el geocoding).
 */
@Component
class EscritorMigracion {

	private final MigracionRepository migracionRepository;
	private final UsuarioRepository usuarioRepository;

	EscritorMigracion(MigracionRepository migracionRepository, UsuarioRepository usuarioRepository) {
		this.migracionRepository = migracionRepository;
		this.usuarioRepository = usuarioRepository;
	}

	/**
	 * Corre los importadores en orden y deja el registro de auditoria EXITOSA en la misma
	 * transaccion: si el registro no se puede guardar, tampoco quedan los datos (y al reves).
	 */
	@Transactional
	public Migracion ejecutar(ArchivoMigracion archivo, ContextoMigracion contexto, List<ImportadorModulo> importadores,
			Long superadminId, String nombreArchivo, String sha256) {
		for (ImportadorModulo importador : importadores) {
			contexto.contarCreados(importador.modulo(), importador.importar(archivo, contexto));
		}
		// findById y no getReferenceById: el controller lee el email despues de cerrada la
		// transaccion, y un proxy sin inicializar fallaria (open-in-view esta apagado).
		return migracionRepository.save(Migracion.exitosa(usuarioRepository.findById(superadminId).orElseThrow(),
				nombreArchivo, sha256, archivo.empresa(), contexto.creados()));
	}
}
