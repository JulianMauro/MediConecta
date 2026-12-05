package com.mediconecta.web.idempotencia;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;


/** Cada paso va en su propia transaccion: la reserva tiene que verse desde otros pedidos enseguida. */
@Service
public class PedidosIdempotentes {

	/** Si la app se corta a mitad de un pedido, la reserva no puede bloquear la clave para siempre. */
	private static final Duration RESERVA_VENCIDA = Duration.ofMinutes(2);
	private static final Duration GUARDAR = Duration.ofDays(1);

	private final PedidoIdempotenteRepository repository;

	public PedidosIdempotentes(PedidoIdempotenteRepository repository) {
		this.repository = repository;
	}

	/**
	 * Vacio = clave nueva, quedo reservada y hay que procesar el pedido. Si no, el pedido anterior.
	 * Si dos llegan en el mismo instante, la clave primaria deja pasar a uno solo.
	 */
	@Transactional
	public Optional<PedidoIdempotente> reservar(String id, String huella) {
		Optional<PedidoIdempotente> anterior = repository.findById(id)
				.filter(p -> p.getEstado() != null || p.getFecha().isAfter(Instant.now().minus(RESERVA_VENCIDA)));
		if (anterior.isEmpty()) {
			repository.saveAndFlush(new PedidoIdempotente(id, huella));
		}
		return anterior;
	}

	@Transactional
	public void completar(String id, int estado, String tipoContenido, String cuerpo) {
		repository.findById(id).ifPresent(p -> p.completar(estado, tipoContenido, cuerpo));
	}

	@Transactional
	public void liberar(String id) {
		repository.deleteById(id);
	}

	@Scheduled(cron = "0 45 4 * * *")
	@Transactional
	public void borrarViejos() {
		repository.borrarAnterioresA(Instant.now().minus(GUARDAR));
	}
}
