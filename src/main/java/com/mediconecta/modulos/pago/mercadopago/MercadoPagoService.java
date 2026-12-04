package com.mediconecta.modulos.pago.mercadopago;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.server.ResponseStatusException;

import com.mediconecta.modulos.pago.dto.CheckoutResponse;
import com.mediconecta.modulos.pago.dto.PagoResponse;
import com.mediconecta.modulos.pago.dto.SincronizacionPagoResponse;
import com.mediconecta.modulos.pago.entity.ConceptoPago;
import com.mediconecta.modulos.pago.entity.EstadoPago;
import com.mediconecta.modulos.pago.entity.Pago;
import com.mediconecta.modulos.pago.mercadopago.MercadoPagoCliente.PagoMercadoPago;
import com.mediconecta.modulos.pago.mercadopago.MercadoPagoCliente.Preferencia;
import com.mediconecta.modulos.pago.repository.PagoRepository;
import com.mediconecta.modulos.pago.service.PagoService;
import com.mediconecta.modulos.usuario.entity.Usuario;


/**
 * Pasarela de pagos con Mercado Pago Checkout Pro.
 *
 * Flujo:
 *  1. El usuario toca "Pagar": se crea una preferencia (POST /checkout/preferences) con
 *     el monto del Pago y su referencia externa, y el front redirige al init_point.
 *  2. El usuario paga en el sitio de MP. La tarjeta nunca pasa por nuestro servidor.
 *  3. MP avisa por webhook (notification_url) y ademas devuelve al usuario a back_urls.
 *  4. En los dos casos el backend va a buscar el pago a la API de MP con su token y,
 *     si esta "approved", por el monto correcto y con nuestra referencia, lo confirma.
 *
 * Nunca se confirma con lo que dice el navegador (los query params del retorno se
 * pueden escribir a mano) ni con el cuerpo del webhook: solo con la respuesta de la API.
 *
 * El retorno (paso 3, "sincronizar") existe ademas del webhook porque en desarrollo MP
 * no puede llegar a localhost: sin el, el pago quedaria PENDIENTE hasta tener un tunel.
 */
@Service
public class MercadoPagoService {

	private static final Logger log = LoggerFactory.getLogger(MercadoPagoService.class);

	/** Mensaje al usuario cuando MP no contesta en el tiempo maximo (ver MercadoPagoCliente.TIMEOUT). */
	static final String MP_NO_RESPONDE =
			"Mercado Pago no respondio a tiempo. Tu pago sigue pendiente: proba de nuevo en unos minutos.";
	private static final String MONEDA = "ARS";

	private final MercadoPagoCliente cliente;
	private final PagoService pagoService;
	private final PagoRepository pagoRepository;
	private final String notificationUrl;
	private final String frontendUrl;

	public MercadoPagoService(MercadoPagoCliente cliente, PagoService pagoService, PagoRepository pagoRepository,
			@Value("${app.mercadopago.notification-url:}") String notificationUrl,
			@Value("${app.mercadopago.frontend-url:http://localhost:5173}") String frontendUrl) {
		this.cliente = cliente;
		this.pagoService = pagoService;
		this.pagoRepository = pagoRepository;
		this.notificationUrl = notificationUrl == null ? "" : notificationUrl.trim();
		this.frontendUrl = sinBarraFinal(frontendUrl);
	}

	public boolean habilitado() {
		return cliente.habilitado();
	}

	/**
	 * Crea el checkout de un pago pendiente del usuario.
	 *
	 * @param origen el header Origin del request: a donde vuelve el usuario despues de
	 *               pagar. Asi el retorno anda igual con Vite (localhost:5173) que con el
	 *               nginx de la clase (https://IP). Si no vino, se usa el configurado.
	 */
	@Transactional
	public CheckoutResponse iniciarCheckout(Usuario usuario, Long pagoId, String origen) {
		exigirHabilitado();
		Pago pago = pagoService.buscarConPermiso(usuario, pagoId);

		// Soporte (ADMIN) puede ver pagos ajenos, pero pagar le toca al dueño.
		if (!pago.getUsuario().getId().equals(usuario.getId())) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "solo el dueño del pago puede pagarlo");
		}
		if (pago.getEstado() != EstadoPago.PENDIENTE) {
			throw new ResponseStatusException(HttpStatus.CONFLICT,
					"el pago esta " + pago.getEstado() + ": no hay nada que pagar");
		}

		String retorno = urlBase(origen) + "/pagos/resultado?pago=" + pago.getId();

		Map<String, Object> item = new HashMap<>();
		item.put("id", "pago-" + pago.getId());
		item.put("title", titulo(pago));
		item.put("quantity", 1);
		item.put("unit_price", pago.getMonto());
		item.put("currency_id", MONEDA);

		Map<String, Object> preferencia = new HashMap<>();
		preferencia.put("items", List.of(item));
		preferencia.put("external_reference", pago.asegurarReferenciaExterna());
		preferencia.put("back_urls", Map.of("success", retorno, "failure", retorno, "pending", retorno));
		preferencia.put("statement_descriptor", "PEOPLEBIKES");
		// MP solo acepta auto_return con back_urls https; en http el usuario vuelve con el boton.
		if (retorno.startsWith("https://")) {
			preferencia.put("auto_return", "approved");
		}
		// MP rechaza notification_url que no sea publica (localhost): en ese caso se omite
		// y la confirmacion llega por el retorno (sincronizar).
		if (!notificationUrl.isEmpty()) {
			preferencia.put("notification_url", notificationUrl);
		}

		Preferencia creada;
		try {
			creada = cliente.crearPreferencia(preferencia);
		} catch (ResourceAccessException e) {
			// Timeout o red caida: el pago no se toca (sigue PENDIENTE) y se puede reintentar.
			log.warn("Mercado Pago no respondio al crear el checkout del pago {}: {}", pago.getId(), e.getMessage());
			throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, MP_NO_RESPONDE);
		}
		pago.asociarPreferencia(creada.id());
		return new CheckoutResponse(pago.getId(), creada.id(), creada.urlCheckout());
	}

	/** Webhook: MP avisa que un pago cambio. Se consulta la API y se aplica. */
	public void procesarNotificacion(String paymentId) {
		if (!habilitado()) {
			return;
		}
		Optional<PagoMercadoPago> pago = cliente.obtenerPago(paymentId);
		if (pago.isEmpty()) {
			log.warn("webhook de MP por el pago {}, que la API no reconoce: se ignora", paymentId);
			return;
		}
		aplicar(pago.get());
	}

	/**
	 * Lo llama el front al volver del checkout: busca en MP los intentos de pago de este
	 * Pago y, si alguno quedo aprobado, lo confirma (si el webhook ya lo hizo, no pasa nada).
	 */
	public SincronizacionPagoResponse sincronizar(Usuario usuario, Long pagoId) {
		Pago pago = pagoService.buscarConPermiso(usuario, pagoId);
		String referencia = pago.getReferenciaExterna();
		if (!habilitado() || pago.getEstado() != EstadoPago.PENDIENTE || referencia == null) {
			return new SincronizacionPagoResponse(pagoService.obtener(usuario, pagoId), null, null);
		}

		List<PagoMercadoPago> intentos;
		try {
			intentos = cliente.buscarPagos(referencia);
		} catch (ResourceAccessException e) {
			// Fallback: se devuelve el estado que ya conocemos. La confirmacion igual puede
			// entrar despues por el webhook o por otro "sincronizar".
			log.warn("Mercado Pago no respondio al sincronizar el pago {}: {}", pagoId, e.getMessage());
			return new SincronizacionPagoResponse(pagoService.obtener(usuario, pagoId), null, null);
		}
		Optional<PagoMercadoPago> aprobado = intentos.stream().filter(PagoMercadoPago::aprobado).findFirst();
		aprobado.ifPresent(this::aplicar);

		PagoMercadoPago ultimo = aprobado.orElse(intentos.isEmpty() ? null : intentos.get(0));
		PagoResponse actualizado = pagoService.obtener(usuario, pagoId);
		return new SincronizacionPagoResponse(actualizado,
				ultimo != null ? ultimo.estado() : null,
				ultimo != null ? ultimo.detalleEstado() : null);
	}

	/**
	 * Solo "approved" confirma. Un rechazo NO pasa el Pago a RECHAZADO: en Checkout Pro
	 * el usuario puede reintentar con otra tarjeta sobre la misma preferencia, asi que el
	 * cobro sigue pendiente hasta que alguno salga aprobado.
	 */
	void aplicar(PagoMercadoPago mp) {
		if (!mp.aprobado()) {
			log.info("pago de MP {} en estado {} ({}): no se confirma nada", mp.id(), mp.estado(), mp.detalleEstado());
			return;
		}
		if (mp.referenciaExterna() == null) {
			log.warn("pago de MP {} aprobado sin external_reference: no es de un checkout nuestro", mp.id());
			return;
		}
		Pago pago = pagoRepository.findByReferenciaExterna(mp.referenciaExterna()).orElse(null);
		if (pago == null) {
			log.warn("pago de MP {} aprobado con referencia {} que no existe aca", mp.id(), mp.referenciaExterna());
			return;
		}
		// Defensa por si la preferencia se armo con otro monto (ej. soporte ajusto el
		// cobro despues de crear el checkout): no se salda una deuda con menos plata.
		if (mp.monto() == null || mp.monto().compareTo(pago.getMonto()) != 0 || !MONEDA.equals(mp.moneda())) {
			log.error("pago de MP {} aprobado por {} {} pero el pago {} es de {} {}: no se confirma, revisar a mano",
					mp.id(), mp.monto(), mp.moneda(), pago.getId(), pago.getMonto(), MONEDA);
			return;
		}
		if (pago.getEstado() == EstadoPago.ANULADO || pago.getEstado() == EstadoPago.RECHAZADO
				|| pago.getEstado() == EstadoPago.REEMBOLSADO) {
			log.error("pago de MP {} aprobado pero el pago {} esta {}: hay que devolver la plata desde el panel de MP",
					mp.id(), pago.getId(), pago.getEstado());
			return;
		}
		pagoService.confirmarPorPasarela(pago.getId(), mp.id());
	}

	private void exigirHabilitado() {
		if (!habilitado()) {
			throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
					"Mercado Pago no esta configurado (falta MP_ACCESS_TOKEN)");
		}
	}

	private String urlBase(String origen) {
		if (origen != null && (origen.startsWith("http://") || origen.startsWith("https://"))) {
			return sinBarraFinal(origen);
		}
		return frontendUrl;
	}

	private static String titulo(Pago pago) {
		if (pago.getConcepto() == ConceptoPago.MEMBRESIA && pago.getMembresia() != null) {
			return "PeopleBikes - Plan " + pago.getMembresia().getNombre();
		}
		if (pago.getViaje() != null) {
			return "PeopleBikes - Tiempo extra del viaje #" + pago.getViaje().getId();
		}
		return "PeopleBikes - Pago #" + pago.getId();
	}

	private static String sinBarraFinal(String url) {
		String limpia = url == null ? "" : url.trim();
		return limpia.endsWith("/") ? limpia.substring(0, limpia.length() - 1) : limpia;
	}
}
