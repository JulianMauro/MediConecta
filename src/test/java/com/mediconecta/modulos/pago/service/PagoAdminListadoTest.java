package com.mediconecta.modulos.pago.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import com.mediconecta.modulos.pago.dto.PagoAdminDto.PagoAdminResponse;
import com.mediconecta.modulos.pago.entity.ConceptoPago;
import com.mediconecta.modulos.pago.entity.EstadoPago;
import com.mediconecta.modulos.pago.entity.Pago;
import com.mediconecta.modulos.pago.repository.PagoRepository;
import com.mediconecta.modulos.usuario.entity.Rol;
import com.mediconecta.modulos.usuario.entity.Usuario;
import com.mediconecta.modulos.usuario.repository.UsuarioRepository;

/** Los filtros de la tabla de pagos contra una base de verdad: son una consulta, un mock no los probaria. */
@SpringBootTest
@ActiveProfiles("h2")
@Transactional
class PagoAdminListadoTest {

	@Autowired
	private PagoAdminService service;
	@Autowired
	private PagoRepository pagos;
	@Autowired
	private UsuarioRepository usuarios;

	private String email;
	private Pago cobrado;
	private Pago pendiente;

	@BeforeEach
	void cargar() {
		String unico = UUID.randomUUID().toString().substring(0, 8);
		email = unico + "@ejemplo.com";
		Usuario usuario = usuarios.save(new Usuario("Juana", "Perez", email, "hash", unico, "111", Rol.CLIENTE));
		cobrado = pagos.save(new Pago(usuario, null, null, ConceptoPago.TIEMPO_EXTRA, BigDecimal.TEN));
		cobrado.confirmar("MP-" + unico);
		pendiente = pagos.save(new Pago(usuario, null, null, ConceptoPago.MEMBRESIA, BigDecimal.ONE));
		pagos.flush();
	}

	@Test
	void buscaPorEmailSinImportarMayusculas() {
		assertThat(buscar(null, null, email.toUpperCase(), null, null)).containsExactlyInAnyOrder(cobrado.getId(), pendiente.getId());
	}

	@Test
	void buscaPorReferenciaDeLaPasarelaYPorNumeroDePago() {
		assertThat(buscar(null, null, cobrado.getReferenciaPasarela(), null, null)).containsExactly(cobrado.getId());
		assertThat(buscar(null, null, pendiente.getId().toString(), null, null)).contains(pendiente.getId());
	}

	@Test
	void filtraPorEstadoYPorConcepto() {
		assertThat(buscar(EstadoPago.PENDIENTE, null, email, null, null)).containsExactly(pendiente.getId());
		assertThat(buscar(null, ConceptoPago.TIEMPO_EXTRA, email, null, null)).containsExactly(cobrado.getId());
	}

	@Test
	void filtraPorFecha() {
		Instant manana = Instant.now().plus(Duration.ofDays(1));
		Instant ayer = Instant.now().minus(Duration.ofDays(1));

		assertThat(buscar(null, null, email, ayer, manana)).hasSize(2);
		assertThat(buscar(null, null, email, manana, null)).isEmpty();
		assertThat(buscar(null, null, email, null, ayer)).isEmpty();
	}

	private List<Long> buscar(EstadoPago estado, ConceptoPago concepto, String q, Instant desde, Instant hasta) {
		return service.listar(estado, concepto, q, desde, hasta, 0, 50).map(PagoAdminResponse::id).getContent();
	}
}
