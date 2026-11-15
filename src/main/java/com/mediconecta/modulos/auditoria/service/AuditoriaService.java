package com.mediconecta.modulos.auditoria.service;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.mediconecta.modulos.auditoria.dto.RegistroAuditoriaResponse;
import com.mediconecta.modulos.auditoria.entity.RegistroAuditoria;
import com.mediconecta.modulos.auditoria.repository.RegistroAuditoriaRepository;
import com.mediconecta.modulos.usuario.repository.UsuarioRepository;

/**
 * Punto unico para dejar rastro de lo que hace un admin. Se llama desde dentro de la misma
 * transaccion que la accion: si la accion falla y se revierte, el registro tambien, y si
 * la accion se aplica nunca queda sin su registro.
 */
@Service
public class AuditoriaService {

	private final RegistroAuditoriaRepository repository;
	private final UsuarioRepository usuarioRepository;

	public AuditoriaService(RegistroAuditoriaRepository repository, UsuarioRepository usuarioRepository) {
		this.repository = repository;
		this.usuarioRepository = usuarioRepository;
	}

	@Transactional
	public void registrar(Long adminId, String accion, String entidad, Long entidadId, String detalle, String motivo) {
		String email = adminId == null ? null
				: usuarioRepository.findById(adminId).map(u -> u.getEmail()).orElse(null);
		repository.save(new RegistroAuditoria(adminId, email, accion, entidad, entidadId, detalle, motivo));
	}

	/** Sin motivo: para ABM donde el cambio habla por si solo. */
	@Transactional
	public void registrar(Long adminId, String accion, String entidad, Long entidadId, String detalle) {
		registrar(adminId, accion, entidad, entidadId, detalle, null);
	}

	/** Para las tareas automaticas (vencimientos, avisos): no hay admin detras. */
	@Transactional
	public void registrarSistema(String accion, String entidad, Long entidadId, String detalle) {
		repository.save(new RegistroAuditoria(null, "sistema", accion, entidad, entidadId, detalle, null));
	}

	@Transactional(readOnly = true)
	public Page<RegistroAuditoriaResponse> buscar(String entidad, String accion, Long entidadId, String q, int pagina,
			int tamano) {
		return repository.buscar(vacioANull(entidad), vacioANull(accion), entidadId, vacioANull(q),
				PageRequest.of(Math.max(pagina, 0), Math.min(Math.max(tamano, 1), 200)))
				.map(RegistroAuditoriaResponse::desde);
	}

	private static String vacioANull(String valor) {
		return valor == null || valor.isBlank() ? null : valor.trim();
	}
}
