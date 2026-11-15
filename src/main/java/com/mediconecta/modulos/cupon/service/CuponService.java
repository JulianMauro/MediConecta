package com.mediconecta.modulos.cupon.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.mediconecta.modulos.auditoria.service.AuditoriaService;
import com.mediconecta.modulos.cupon.dto.CuponDto.CuponRequest;
import com.mediconecta.modulos.cupon.dto.CuponDto.CuponResponse;
import com.mediconecta.modulos.cupon.dto.CuponDto.PrevisualizacionCupon;
import com.mediconecta.modulos.cupon.entity.Cupon;
import com.mediconecta.modulos.cupon.entity.CuponCanje;
import com.mediconecta.modulos.cupon.entity.TipoCupon;
import com.mediconecta.modulos.cupon.repository.CuponCanjeRepository;
import com.mediconecta.modulos.cupon.repository.CuponRepository;
import com.mediconecta.modulos.membresia.entity.Membresia;
import com.mediconecta.modulos.membresia.repository.MembresiaRepository;
import com.mediconecta.modulos.pago.entity.Pago;
import com.mediconecta.modulos.usuario.entity.Usuario;

/** Alta y administracion de cupones, y las reglas para aplicarlos al contratar un plan. */
@Service
public class CuponService {

	private final CuponRepository cuponRepository;
	private final CuponCanjeRepository canjeRepository;
	private final MembresiaRepository membresiaRepository;
	private final AuditoriaService auditoriaService;

	public CuponService(CuponRepository cuponRepository, CuponCanjeRepository canjeRepository,
			MembresiaRepository membresiaRepository, AuditoriaService auditoriaService) {
		this.cuponRepository = cuponRepository;
		this.canjeRepository = canjeRepository;
		this.membresiaRepository = membresiaRepository;
		this.auditoriaService = auditoriaService;
	}

	// ------------------------------------------------------------------ cliente

	/** Lo que el cliente ve antes de contratar: cuanto le descuenta el codigo y cuanto termina pagando. */
	@Transactional(readOnly = true)
	public PrevisualizacionCupon previsualizar(Long usuarioId, String codigo, Long membresiaId) {
		Membresia membresia = membresiaRepository.findById(membresiaId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "membresia no encontrada"));
		Cupon cupon = validar(codigo, membresia, usuarioId);
		BigDecimal descuento = cupon.descuentoSobre(membresia.getPrecio());
		return new PrevisualizacionCupon(cupon.getCodigo(), cupon.getDescripcion(), membresia.getPrecio(), descuento,
				membresia.getPrecio().subtract(descuento));
	}

	/**
	 * Verifica que el codigo se pueda usar para este plan y este usuario. Los mensajes distinguen
	 * cada motivo porque el cliente tiene que saber por que no le funciona.
	 */
	@Transactional(readOnly = true)
	public Cupon validar(String codigo, Membresia membresia, Long usuarioId) {
		Cupon cupon = cuponRepository.findByCodigo(Cupon.normalizar(codigo))
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "el cupón no existe"));
		Instant ahora = Instant.now();
		if (!cupon.isActivo()) {
			throw conflicto("el cupón no está activo");
		}
		if (cupon.getVigenteDesde() != null && ahora.isBefore(cupon.getVigenteDesde())) {
			throw conflicto("el cupón todavía no está vigente");
		}
		if (cupon.getVigenteHasta() != null && !ahora.isBefore(cupon.getVigenteHasta())) {
			throw conflicto("el cupón venció");
		}
		if (cupon.getMembresia() != null && !cupon.getMembresia().getId().equals(membresia.getId())) {
			throw conflicto("el cupón es solo para el plan " + cupon.getMembresia().getNombre());
		}
		if (cupon.getUsosMaximos() != null && canjeRepository.contarUsos(cupon.getId()) >= cupon.getUsosMaximos()) {
			throw conflicto("el cupón ya se usó todas las veces posibles");
		}
		if (canjeRepository.contarUsosDelUsuario(cupon.getId(), usuarioId) > 0) {
			throw conflicto("ya usaste este cupón");
		}
		return cupon;
	}

	@Transactional
	public void registrarCanje(Cupon cupon, Usuario usuario, Pago pago, BigDecimal descuento) {
		canjeRepository.save(new CuponCanje(cupon, usuario, pago, descuento));
	}

	// ------------------------------------------------------------------ admin

	@Transactional(readOnly = true)
	public List<CuponResponse> listar() {
		return cuponRepository.findAll().stream()
				.sorted((a, b) -> b.getFechaCreacion().compareTo(a.getFechaCreacion()))
				.map(this::aRespuesta)
				.toList();
	}

	@Transactional
	public CuponResponse crear(Long adminId, CuponRequest request) {
		validarRequest(request);
		if (cuponRepository.existsByCodigo(Cupon.normalizar(request.codigo()))) {
			throw conflicto("ya existe un cupón con ese código");
		}
		Cupon cupon = cuponRepository.save(new Cupon(request.codigo(), request.descripcion(), request.tipo(),
				request.valor(), membresiaDe(request.membresiaId()), request.vigenteDesde(), request.vigenteHasta(),
				request.usosMaximos()));
		auditoriaService.registrar(adminId, "CREAR_CUPON", "CUPON", cupon.getId(), "Cupón " + cupon.getCodigo());
		return aRespuesta(cupon);
	}

	@Transactional
	public CuponResponse actualizar(Long adminId, Long id, CuponRequest request) {
		validarRequest(request);
		Cupon cupon = buscar(id);
		String nuevoCodigo = Cupon.normalizar(request.codigo());
		if (!nuevoCodigo.equals(cupon.getCodigo()) && cuponRepository.existsByCodigo(nuevoCodigo)) {
			throw conflicto("ya existe un cupón con ese código");
		}
		cupon.actualizar(request.codigo(), request.descripcion(), request.tipo(), request.valor(),
				membresiaDe(request.membresiaId()), request.vigenteDesde(), request.vigenteHasta(),
				request.usosMaximos());
		auditoriaService.registrar(adminId, "EDITAR_CUPON", "CUPON", id, "Cupón " + cupon.getCodigo() + " editado");
		return aRespuesta(cupon);
	}

	@Transactional
	public void cambiarEstado(Long adminId, Long id, boolean activo) {
		Cupon cupon = buscar(id);
		if (activo) {
			cupon.activar();
		} else {
			cupon.desactivar();
		}
		auditoriaService.registrar(adminId, activo ? "ACTIVAR_CUPON" : "DESACTIVAR_CUPON", "CUPON", id,
				"Cupón " + cupon.getCodigo() + (activo ? " activado" : " desactivado"));
	}

	private void validarRequest(CuponRequest request) {
		if (request.tipo() == TipoCupon.PORCENTAJE && request.valor().compareTo(BigDecimal.valueOf(100)) > 0) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "un porcentaje no puede superar el 100");
		}
		if (request.vigenteDesde() != null && request.vigenteHasta() != null
				&& !request.vigenteHasta().isAfter(request.vigenteDesde())) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "la fecha de fin tiene que ser posterior a la de inicio");
		}
	}

	private Membresia membresiaDe(Long id) {
		if (id == null) {
			return null;
		}
		return membresiaRepository.findById(id)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "membresia no encontrada"));
	}

	private Cupon buscar(Long id) {
		return cuponRepository.findById(id)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "cupon no encontrado"));
	}

	private CuponResponse aRespuesta(Cupon c) {
		long usos = canjeRepository.contarUsos(c.getId());
		Instant ahora = Instant.now();
		boolean utilizable = c.isActivo()
				&& (c.getVigenteDesde() == null || !ahora.isBefore(c.getVigenteDesde()))
				&& (c.getVigenteHasta() == null || ahora.isBefore(c.getVigenteHasta()))
				&& (c.getUsosMaximos() == null || usos < c.getUsosMaximos());
		return CuponResponse.desde(c, usos, utilizable);
	}

	private static ResponseStatusException conflicto(String mensaje) {
		return new ResponseStatusException(HttpStatus.CONFLICT, mensaje);
	}
}
