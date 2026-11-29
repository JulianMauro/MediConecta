package com.mediconecta.modulos.reportes.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.mediconecta.modulos.membresia.entity.EstadoSuscripcion;
import com.mediconecta.modulos.pago.entity.ConceptoPago;
import com.mediconecta.modulos.pago.entity.EstadoPago;
import com.mediconecta.modulos.reportes.dto.ReporteResponse;
import com.mediconecta.modulos.reportes.dto.ViajeFila;
import com.mediconecta.modulos.reportes.repository.ReporteNegocioRepository;
import com.mediconecta.modulos.reportes.repository.ReporteNegocioRepository.PagoFila;
import com.mediconecta.modulos.reportes.repository.ReporteNegocioRepository.SuscripcionFila;
import com.mediconecta.modulos.reportes.repository.ReporteNegocioRepository.TicketFila;
import com.mediconecta.modulos.reportes.repository.ReporteRepository;
import com.mediconecta.modulos.tickets.entity.CategoriaTicket;
import com.mediconecta.modulos.tickets.entity.EstadoTicket;

class ReportesPorAreaTest {

	private static final ZoneId BA = ZoneId.of("America/Argentina/Buenos_Aires");
	private static final Instant AHORA = Instant.parse("2026-11-14T15:00:00Z");

	private final ReporteNegocioRepository negocio = mock(ReporteNegocioRepository.class);
	private final ReporteRepository repo = mock(ReporteRepository.class);

	private static RangoFechas rango(String desde, String hasta) {
		return RangoFechas.de(desde, hasta, "DIA", BA, 366);
	}

	private static PagoFila pago(long id, String monto, ConceptoPago concepto, EstadoPago estado, String resolucion) {
		return new PagoFila(id, new BigDecimal(monto), concepto, estado, Instant.parse("2026-10-31T12:00:00Z"),
				Instant.parse(resolucion), 1L, "Pase diario", id);
	}

	@Test
	void comercialSumaPorFechaDeResolucionYCalculaRechazoYTicketPromedio() {
		// creado el 31/10, aprobado el 1/11: es ingreso del 1/11
		when(negocio.pagosResueltosEntre(any(), any(), anyBoolean())).thenReturn(List.of(
				pago(1, "1000.00", ConceptoPago.MEMBRESIA, EstadoPago.PAGADO, "2026-11-01T15:00:00Z"),
				pago(2, "500.00", ConceptoPago.TIEMPO_EXTRA, EstadoPago.PAGADO, "2026-11-02T15:00:00Z"),
				pago(3, "700.00", ConceptoPago.MEMBRESIA, EstadoPago.RECHAZADO, "2026-11-02T16:00:00Z")));
		when(negocio.suscripcionesIniciadasEntre(any(), any(), anyBoolean())).thenReturn(List.of());
		when(negocio.suscripcionesQueVencenEntre(any(), any(), anyBoolean())).thenReturn(List.of());
		when(negocio.suscripcionesVigentesPorPlan(any(), anyBoolean())).thenReturn(List.of());
		when(negocio.pagosPendientes(anyBoolean())).thenReturn(List.of());

		ReporteResponse r = new ReporteComercialService(negocio).comercial(rango("2026-11-01", "2026-11-03"), false, false);

		assertThat(r.indicadores().get("recaudacion").valor()).isEqualByComparingTo("1500");
		assertThat(r.indicadores().get("ticketPromedio").valor()).isEqualByComparingTo("750");
		assertThat(r.indicadores().get("tasaRechazoPct").valor()).isEqualByComparingTo("33.33");
		assertThat(r.series().get("recaudacion.MEMBRESIA").get(0).periodo()).isEqualTo("2026-11-01");
		assertThat(r.series().get("recaudacion.MEMBRESIA").get(0).valor()).isEqualByComparingTo("1000");
		assertThat(r.series().get("recaudacion.TIEMPO_EXTRA").get(1).valor()).isEqualByComparingTo("500");
		assertThat(r.rankings().get("recaudacionPorPlan").get(0).valor()).isEqualByComparingTo("1000");
	}

	@Test
	void comercialSinPagosNoDivideEntreCeroYDejaElPromedioSinDatos() {
		when(negocio.pagosResueltosEntre(any(), any(), anyBoolean())).thenReturn(List.of());
		when(negocio.suscripcionesIniciadasEntre(any(), any(), anyBoolean())).thenReturn(List.of());
		when(negocio.suscripcionesQueVencenEntre(any(), any(), anyBoolean())).thenReturn(List.of());
		when(negocio.suscripcionesVigentesPorPlan(any(), anyBoolean())).thenReturn(List.of());
		when(negocio.pagosPendientes(anyBoolean())).thenReturn(List.of());

		ReporteResponse r = new ReporteComercialService(negocio).comercial(rango("2026-11-01", "2026-11-03"), false, false);

		assertThat(r.indicadores().get("ticketPromedio").valor()).isNull();
		assertThat(r.indicadores().get("tasaRechazoPct").valor()).isNull();
		assertThat(r.indicadores().get("recaudacion").valor()).isEqualByComparingTo("0");
		assertThat(r.rankings().get("pendientesPorAntiguedad")).hasSize(4);
	}

	@Test
	void comercialRenovacionCuentaALosQueContratanOtraDentroDeLosSieteDias() {
		Instant fin = Instant.parse("2026-11-05T12:00:00Z");
		SuscripcionFila vence1 = new SuscripcionFila(1L, 10L, 1L, "Mensual", Instant.parse("2026-10-05T12:00:00Z"), fin,
				EstadoSuscripcion.ACTIVA);
		SuscripcionFila vence2 = new SuscripcionFila(2L, 20L, 1L, "Mensual", Instant.parse("2026-10-05T12:00:00Z"), fin,
				EstadoSuscripcion.ACTIVA);
		SuscripcionFila nueva = new SuscripcionFila(3L, 10L, 1L, "Mensual", Instant.parse("2026-11-08T12:00:00Z"),
				Instant.parse("2026-12-08T12:00:00Z"), EstadoSuscripcion.ACTIVA);
		when(negocio.pagosResueltosEntre(any(), any(), anyBoolean())).thenReturn(List.of());
		when(negocio.suscripcionesIniciadasEntre(any(), any(), anyBoolean())).thenReturn(List.of(nueva));
		when(negocio.suscripcionesQueVencenEntre(any(), any(), anyBoolean())).thenReturn(List.of(vence1, vence2));
		when(negocio.suscripcionesVigentesPorPlan(any(), anyBoolean())).thenReturn(List.of());
		when(negocio.pagosPendientes(anyBoolean())).thenReturn(List.of());

		ReporteResponse r = new ReporteComercialService(negocio).comercial(rango("2026-11-01", "2026-11-10"), false, false);

		assertThat(r.indicadores().get("renovacionPct").valor()).isEqualByComparingTo("50");
	}

	private static TicketFila ticket(long id, String creacion, String toma, String cierre, Long adminId) {
		return new TicketFila(id, CategoriaTicket.PAGO, cierre == null ? EstadoTicket.EN_CHAT : EstadoTicket.RESUELTO,
				Instant.parse(creacion), toma == null ? null : Instant.parse(toma),
				cierre == null ? null : Instant.parse(cierre), adminId, adminId == null ? null : "Ana", null, null);
	}

	@Test
	void soporteIgnoraLosTicketsSinFechaDeTomaYMideLosTiemposEnMinutos() {
		when(negocio.ticketsDelRango(any(), any(), anyBoolean())).thenReturn(List.of(
				ticket(1, "2026-11-02T12:00:00Z", "2026-11-02T12:10:00Z", "2026-11-02T13:00:00Z", 5L),
				ticket(2, "2026-11-02T14:00:00Z", null, "2026-11-02T14:30:00Z", 5L), // viejo: sin fechaToma
				ticket(3, "2026-11-03T14:00:00Z", "2026-11-03T14:30:00Z", null, 6L)));
		when(negocio.strikesEntre(any(), any(), anyBoolean())).thenReturn(List.of());
		when(negocio.bloqueosEntre(any(), any(), anyBoolean())).thenReturn(List.of());
		when(negocio.accionesEntre(any(), any())).thenReturn(List.of());

		ReporteResponse r = new ReporteSoporteService(negocio).soporte(rango("2026-11-01", "2026-11-04"), false, false);

		assertThat(r.indicadores().get("ticketsCreados").valor()).isEqualByComparingTo("3");
		// solo cuentan el 1 (10 min) y el 3 (30 min): el 2 no tiene fechaToma
		assertThat(r.indicadores().get("tiempoTomaPromedioMin").valor()).isEqualByComparingTo("20");
		assertThat(r.indicadores().get("tiempoResolucionPromedioMin").valor()).isEqualByComparingTo("45");
		assertThat(r.rankings().get("resueltosPorAdmin")).hasSize(1);
		// el dia 2 terminaron abiertos el 3 (el 1 y el 2 ya se cerraron ese mismo dia)
		var pendientes = r.series().get("pendientesPorDia");
		assertThat(pendientes.get(1).valor()).isEqualByComparingTo("0");
		assertThat(pendientes.get(2).valor()).isEqualByComparingTo("1");
	}

	@Test
	void usuariosAgrupaLaRecurrenciaYNoCuentaDosVecesAlMismoUsuarioComoActivo() {
		ViajeFila v1 = viaje(1, 10L);
		ViajeFila v2 = viaje(2, 10L);
		ViajeFila v3 = viaje(3, 11L);
		when(negocio.fechasDeRegistro(any(), any(), anyBoolean())).thenReturn(List.of());
		when(repo.viajesEntre(any(), any(), anyBoolean())).thenReturn(List.of(v1, v2, v3));
		when(negocio.clientesActivos(anyBoolean())).thenReturn(4L);
		when(negocio.usuariosVigentes(any(), anyBoolean())).thenReturn(1L);
		when(negocio.usuariosConStrikesActivos(anyBoolean())).thenReturn(List.of());
		when(negocio.usuariosPorRol(anyBoolean())).thenReturn(List.of());
		when(negocio.usuariosPorIds(any())).thenReturn(List.of(
				new ReporteNegocioRepository.UsuarioFila(10L, "Juana", "Perez", "j@x.com"),
				new ReporteNegocioRepository.UsuarioFila(11L, "Luis", "Gomez", "l@x.com")));

		ReporteResponse r = new ReporteUsuariosService(repo, negocio).usuarios(rango("2026-11-01", "2026-11-01"), false, false);

		assertThat(r.indicadores().get("usuariosActivos").valor()).isEqualByComparingTo("2");
		assertThat(r.indicadores().get("conPlanVigentePct").valor()).isEqualByComparingTo("25");
		assertThat(r.rankings().get("recurrencia").get(0).valor()).isEqualByComparingTo("1"); // 1 viaje: el 11
		assertThat(r.rankings().get("recurrencia").get(1).valor()).isEqualByComparingTo("1"); // 2 a 5: el 10
		assertThat(r.rankings().get("topUsuarios").get(0).etiqueta()).isEqualTo("Juana Perez <j@x.com>");
	}

	private static ViajeFila viaje(long id, long usuarioId) {
		return new ViajeFila(id, Instant.parse("2026-11-01T15:00:00Z"), Instant.parse("2026-11-01T15:20:00Z"), false,
				false, 1L, "Plaza", 2L, "Facultad", 1L, "Pase", id, usuarioId);
	}
}
