package com.mediconecta.modulos.pago.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import com.mediconecta.modulos.pago.entity.ConceptoPago;
import com.mediconecta.modulos.pago.entity.EstadoPago;
import com.mediconecta.modulos.pago.entity.Pago;
import com.mediconecta.modulos.pago.entity.ResultadoWebhook;
import com.mediconecta.modulos.pago.entity.WebhookMercadoPago;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Pedidos y respuestas del panel de pagos: tabla global, reembolsos, conciliacion y webhooks. */
public final class PagoAdminDto {

	private PagoAdminDto() {
	}

	public record PagoAdminResponse(
			Long id,
			Long usuarioId,
			String usuarioEmail,
			ConceptoPago concepto,
			String detalle,
			BigDecimal monto,
			EstadoPago estado,
			Instant fechaCreacion,
			Instant fechaResolucion,
			String referenciaPasarela,
			Instant fechaReembolso,
			String motivoReembolso
	) {

		public static PagoAdminResponse desde(Pago p) {
			String detalle = p.getConcepto() == ConceptoPago.MEMBRESIA
					? "Plan " + (p.getMembresia() != null ? p.getMembresia().getNombre() : "?")
					: "Tiempo extra" + (p.getViaje() != null ? " del viaje #" + p.getViaje().getId() : "");
			return new PagoAdminResponse(p.getId(), p.getUsuario().getId(), p.getUsuario().getEmail(), p.getConcepto(),
					detalle, p.getMonto(), p.getEstado(), p.getFechaCreacion(), p.getFechaResolucion(),
					p.getReferenciaPasarela(), p.getFechaReembolso(), p.getMotivoReembolso());
		}
	}

	public record ReembolsoRequest(
			@NotBlank(message = "contá por qué se devuelve la plata")
			@Size(max = 300, message = "el motivo no puede superar los 300 caracteres")
			String motivo
	) {
	}

	public record ReintentoResponse(
			Long pagoId,
			EstadoPago estado,
			/** Como figura el cobro en Mercado Pago (approved, rejected, pending...). Null si MP no lo conoce todavia. */
			String estadoPasarela,
			String detallePasarela
	) {
	}

	public record ReintentoMasivoResponse(
			int revisados,
			int confirmados,
			int fallidos
	) {
	}

	/** Una linea de la conciliacion: lo registrado aca contra lo que dice Mercado Pago. */
	public record FilaConciliacion(
			Long pagoId,
			String usuarioEmail,
			EstadoPago estado,
			BigDecimal montoRegistrado,
			BigDecimal montoPasarela,
			String estadoPasarela,
			/** OK, DIFERENCIA_MONTO, ESTADO_DISTINTO, NO_ENCONTRADO_EN_MP, COBRADO_SIN_REGISTRAR, SIN_PASARELA, PAGADO_SIN_REFERENCIA, SIN_SUSCRIPCION. */
			String resultado,
			String detalle
	) {
	}

	public record ConciliacionResponse(
			/** MERCADO_PAGO: se comparo contra la API. SIMULADA: solo se revisa la consistencia interna. */
			String modo,
			Instant desde,
			Instant hasta,
			int revisados,
			int conDiferencias,
			BigDecimal totalRegistrado,
			BigDecimal totalPasarela,
			/** Si se corto por el tope de consultas a MP, cuantos pagos quedaron sin revisar. */
			int sinRevisar,
			List<FilaConciliacion> filas
	) {
	}

	public record WebhookResponse(
			Long id,
			Instant fechaRecepcion,
			String tipo,
			String paymentId,
			String requestId,
			ResultadoWebhook resultado,
			String detalle,
			Instant fechaResolucion,
			int reintentos
	) {

		public static WebhookResponse desde(WebhookMercadoPago w) {
			return new WebhookResponse(w.getId(), w.getFechaRecepcion(), w.getTipo(), w.getPaymentId(), w.getRequestId(),
					w.getResultado(), w.getDetalle(), w.getFechaResolucion(), w.getReintentos());
		}
	}
}
