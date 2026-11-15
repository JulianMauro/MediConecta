package com.mediconecta.modulos.pago.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.mediconecta.modulos.membresia.entity.EstadoSuscripcion;
import com.mediconecta.modulos.membresia.repository.SuscripcionUsuarioRepository;
import com.mediconecta.modulos.pago.dto.PagoAdminDto.ConciliacionResponse;
import com.mediconecta.modulos.pago.dto.PagoAdminDto.FilaConciliacion;
import com.mediconecta.modulos.pago.entity.ConceptoPago;
import com.mediconecta.modulos.pago.entity.EstadoPago;
import com.mediconecta.modulos.pago.entity.Pago;
import com.mediconecta.modulos.pago.mercadopago.MercadoPagoCliente;
import com.mediconecta.modulos.pago.mercadopago.MercadoPagoCliente.PagoMercadoPago;
import com.mediconecta.modulos.pago.repository.PagoRepository;

/**
 * Conciliacion: que lo cobrado coincida con lo registrado.
 *
 * Con Mercado Pago activo se compara cada pago contra la API de MP (estado y monto) y se buscan
 * los cobros que MP tiene aprobados y aca siguen pendientes. Sin MP (modo simulado) no hay contra
 * que comparar, asi que solo se revisa la coherencia interna: un pago cobrado tiene que tener
 * referencia y, si es de un plan, su suscripcion.
 */
@Service
public class ConciliacionService {

	private final PagoRepository pagoRepository;
	private final SuscripcionUsuarioRepository suscripcionRepository;
	private final MercadoPagoCliente cliente;
	private final int maxConsultas;

	public ConciliacionService(PagoRepository pagoRepository, SuscripcionUsuarioRepository suscripcionRepository,
			MercadoPagoCliente cliente,
			@Value("${app.mercadopago.conciliacion-max-consultas:150}") int maxConsultas) {
		this.pagoRepository = pagoRepository;
		this.suscripcionRepository = suscripcionRepository;
		this.cliente = cliente;
		this.maxConsultas = maxConsultas;
	}

	@Transactional(readOnly = true)
	public ConciliacionResponse conciliar(Instant desde, Instant hasta) {
		List<Pago> pagos = pagoRepository.findAll().stream()
				.filter(p -> !p.getFechaCreacion().isBefore(desde) && p.getFechaCreacion().isBefore(hasta))
				.filter(p -> p.getEstado() == EstadoPago.PAGADO || p.getEstado() == EstadoPago.REEMBOLSADO
						|| (p.getEstado() == EstadoPago.PENDIENTE && p.getReferenciaExterna() != null))
				.sorted((a, b) -> b.getFechaCreacion().compareTo(a.getFechaCreacion()))
				.toList();

		boolean conPasarela = cliente.habilitado();
		List<FilaConciliacion> filas = new ArrayList<>();
		BigDecimal totalRegistrado = BigDecimal.ZERO;
		BigDecimal totalPasarela = BigDecimal.ZERO;
		int consultas = 0;
		int sinRevisar = 0;

		for (Pago p : pagos) {
			if (p.getEstado() == EstadoPago.PAGADO) {
				totalRegistrado = totalRegistrado.add(p.getMonto());
			}
			FilaConciliacion fila;
			if (!conPasarela) {
				fila = revisarInterno(p);
			} else if (consultas >= maxConsultas && necesitaConsulta(p)) {
				sinRevisar++;
				continue;
			} else {
				if (necesitaConsulta(p)) {
					consultas++;
				}
				fila = revisarContraPasarela(p);
				if (fila.montoPasarela() != null && "approved".equals(fila.estadoPasarela())) {
					totalPasarela = totalPasarela.add(fila.montoPasarela());
				}
			}
			filas.add(fila);
		}

		int conDiferencias = (int) filas.stream().filter(f -> !"OK".equals(f.resultado()) && !"SIN_PASARELA".equals(f.resultado())).count();
		// Las filas OK no aportan: se devuelven solo las que hay que mirar (y el total las cuenta).
		List<FilaConciliacion> aMirar = filas.stream().filter(f -> !"OK".equals(f.resultado())).toList();
		return new ConciliacionResponse(conPasarela ? "MERCADO_PAGO" : "SIMULADA", desde, hasta, filas.size(),
				conDiferencias, totalRegistrado, conPasarela ? totalPasarela : null, sinRevisar, aMirar);
	}

	private boolean tieneSuscripcionDelPlan(Pago p) {
		return p.getMembresia() != null && suscripcionRepository.findByUsuarioId(p.getUsuario().getId()).stream()
				.anyMatch(s -> s.getMembresia().getId().equals(p.getMembresia().getId()));
	}

	private boolean necesitaConsulta(Pago p) {
		return p.getEstado() == EstadoPago.PENDIENTE || PagoAdminService.esIdDeMercadoPago(p.getReferenciaPasarela());
	}

	private FilaConciliacion revisarInterno(Pago p) {
		if (p.getEstado() == EstadoPago.PAGADO) {
			if (p.getReferenciaPasarela() == null || p.getReferenciaPasarela().isBlank()) {
				return fila(p, null, null, "PAGADO_SIN_REFERENCIA", "Figura pagado pero no tiene referencia de cobro.");
			}
			// Los pagos anteriores al vinculo pago-suscripcion no lo tienen: se busca igual una del mismo usuario y plan.
			if (p.getConcepto() == ConceptoPago.MEMBRESIA && p.getSuscripcion() == null && !tieneSuscripcionDelPlan(p)) {
				return fila(p, null, null, "SIN_SUSCRIPCION",
						"Plan cobrado y el usuario nunca tuvo una suscripción de ese plan.");
			}
			if (p.getSuscripcion() != null && p.getSuscripcion().getEstado() == EstadoSuscripcion.CANCELADA) {
				return fila(p, null, null, "OK", "Suscripción cancelada después del cobro.");
			}
		}
		return fila(p, null, null, "OK", "");
	}

	private FilaConciliacion revisarContraPasarela(Pago p) {
		if (p.getEstado() == EstadoPago.PENDIENTE) {
			// Pendiente aca: si MP tiene alguno aprobado, se cobro y no se registro.
			List<PagoMercadoPago> intentos = cliente.buscarPagos(p.getReferenciaExterna());
			Optional<PagoMercadoPago> aprobado = intentos.stream().filter(PagoMercadoPago::aprobado).findFirst();
			if (aprobado.isPresent()) {
				return fila(p, aprobado.get().monto(), aprobado.get().estado(), "COBRADO_SIN_REGISTRAR",
						"Mercado Pago cobró (pago " + aprobado.get().id() + ") pero acá sigue pendiente. Reintentá el pago.");
			}
			return fila(p, null, intentos.isEmpty() ? null : intentos.get(0).estado(), "OK", "");
		}

		if (!PagoAdminService.esIdDeMercadoPago(p.getReferenciaPasarela())) {
			return fila(p, null, null, "SIN_PASARELA", "Se confirmó fuera de Mercado Pago (" + p.getReferenciaPasarela() + ").");
		}
		Optional<PagoMercadoPago> enMp = cliente.obtenerPago(p.getReferenciaPasarela());
		if (enMp.isEmpty()) {
			return fila(p, null, null, "NO_ENCONTRADO_EN_MP", "Mercado Pago no conoce el pago " + p.getReferenciaPasarela() + ".");
		}
		PagoMercadoPago mp = enMp.get();
		String esperado = p.getEstado() == EstadoPago.REEMBOLSADO ? "refunded" : "approved";
		if (!esperado.equals(mp.estado())) {
			return fila(p, mp.monto(), mp.estado(), "ESTADO_DISTINTO",
					"Acá figura " + p.getEstado() + " y en Mercado Pago está " + mp.estado() + ".");
		}
		if (mp.monto() == null || mp.monto().compareTo(p.getMonto()) != 0) {
			return fila(p, mp.monto(), mp.estado(), "DIFERENCIA_MONTO",
					"Acá $" + p.getMonto() + " y en Mercado Pago $" + mp.monto() + ".");
		}
		return fila(p, mp.monto(), mp.estado(), "OK", "");
	}

	private static FilaConciliacion fila(Pago p, BigDecimal montoPasarela, String estadoPasarela, String resultado,
			String detalle) {
		return new FilaConciliacion(p.getId(), p.getUsuario().getEmail(), p.getEstado(), p.getMonto(), montoPasarela,
				estadoPasarela, resultado, detalle);
	}
}
