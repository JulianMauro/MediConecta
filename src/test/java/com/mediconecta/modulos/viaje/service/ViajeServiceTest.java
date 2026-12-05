package com.mediconecta.modulos.viaje.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.eq;
import java.math.BigDecimal;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import com.mediconecta.modulos.flota.entity.Bicicleta;
import com.mediconecta.modulos.membresia.entity.EstadoSuscripcion;
import com.mediconecta.modulos.membresia.entity.Membresia;
import com.mediconecta.modulos.membresia.entity.SuscripcionUsuario;
import com.mediconecta.modulos.membresia.entity.TipoMembresia;
import com.mediconecta.modulos.usuario.entity.BloqueoCuenta;
import com.mediconecta.modulos.viaje.dto.ViajeIniciarRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;

import com.mediconecta.modulos.almacen.entity.Almacen;
import com.mediconecta.modulos.estacion.entity.Anclaje;
import com.mediconecta.modulos.estacion.entity.EstadoDock;
import com.mediconecta.modulos.estacion.repository.AnclajeRepository;
import com.mediconecta.modulos.flota.entity.EstadoBicicleta;
import com.mediconecta.modulos.flota.repository.BicicletaRepository;
import com.mediconecta.modulos.membresia.repository.SuscripcionUsuarioRepository;
import com.mediconecta.modulos.monitoreo.service.UsuariosActivosService;
import com.mediconecta.modulos.strike.service.StrikeService;
import com.mediconecta.modulos.usuario.entity.Usuario;
import com.mediconecta.modulos.usuario.repository.BloqueoCuentaRepository;
import com.mediconecta.modulos.usuario.repository.UsuarioRepository;
import com.mediconecta.modulos.viaje.dto.ViajeFinalizarRequest;
import com.mediconecta.modulos.viaje.entity.Viaje;
import com.mediconecta.modulos.viaje.messaging.ViajeEventosProducer;
import com.mediconecta.modulos.viaje.repository.ViajeRepository;
import com.mediconecta.testutil.Datos;

/** El cierre de viaje es comun al cliente y a soporte: se prueba una sola vez, aca. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ViajeServiceTest {

	@Mock
	private ViajeRepository viajeRepository;
	@Mock
	private UsuarioRepository usuarioRepository;
	@Mock
	private BicicletaRepository bicicletaRepository;
	@Mock
	private AnclajeRepository anclajeRepository;
	@Mock
	private SuscripcionUsuarioRepository suscripcionUsuarioRepository;
	@Mock
	private BloqueoCuentaRepository bloqueoCuentaRepository;
	@Mock
	private StrikeService strikeService;
	@Mock
	private UsuariosActivosService usuariosActivosService;

	@Mock
	private ViajeEventosProducer eventos;

	private ViajeService viajeService;
	private Usuario cliente;

	@BeforeEach
	void setUp() {
		viajeService = new ViajeService(viajeRepository, usuarioRepository, bicicletaRepository, anclajeRepository,
				suscripcionUsuarioRepository, bloqueoCuentaRepository, strikeService, usuariosActivosService, eventos);
		cliente = Datos.cliente(10L);
	}

	@Test
	void finalizarDentroDelTiempoAnclaLaBiciSinStrike() {
		Viaje viaje = Datos.viajeEnCurso(1L, cliente, 10);
		Anclaje destino = Datos.anclajeLibre(5L);
		when(viajeRepository.findEnCursoParaCerrar(10L)).thenReturn(Optional.of(viaje));
		when(anclajeRepository.findParaOcupar(5L)).thenReturn(Optional.of(destino));

		viajeService.finalizar(10L, new ViajeFinalizarRequest(5L));

		assertThat(viaje.getFechaFin()).isNotNull();
		assertThat(viaje.isExcedioTiempo()).isFalse();
		assertThat(viaje.getBicicleta().getAnclaje()).isSameAs(destino);
		assertThat(viaje.getBicicleta().getEstado()).isEqualTo(EstadoBicicleta.DISPONIBLE);
		assertThat(destino.getEstado()).isEqualTo(EstadoDock.OCUPADO);
		verify(usuariosActivosService).decrementar();
		verify(strikeService, never()).generarPorExceso(any(), any());
		verify(eventos).publicarFinalizado(viaje);
	}

	@Test
	void finalizarFueraDeTiempoGeneraStrike() {
		Viaje viaje = Datos.viajeEnCurso(1L, cliente, 45);
		when(viajeRepository.findEnCursoParaCerrar(10L)).thenReturn(Optional.of(viaje));
		when(anclajeRepository.findParaOcupar(5L)).thenReturn(Optional.of(Datos.anclajeLibre(5L)));

		viajeService.finalizar(10L, new ViajeFinalizarRequest(5L));

		assertThat(viaje.isExcedioTiempo()).isTrue();
		verify(strikeService).generarPorExceso(cliente, viaje);
	}

	/** Si el cliente y soporte cierran a la vez, el segundo ya no encuentra el viaje en curso. */
	@Test
	void finalizarSinViajeEnCursoDevuelve409YNoTocaNada() {
		when(viajeRepository.findEnCursoParaCerrar(10L)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> viajeService.finalizar(10L, new ViajeFinalizarRequest(5L)))
				.isInstanceOf(ResponseStatusException.class)
				.hasMessageContaining("no tenes un viaje en curso");
		verify(usuariosActivosService, never()).decrementar();
		verify(eventos, never()).publicarFinalizado(any());
	}

	@Test
	void cerrarEnAnclajeOcupadoDevuelve409() {
		Viaje viaje = Datos.viajeEnCurso(1L, cliente, 10);
		Anclaje ocupado = Datos.anclajeLibre(5L);
		ocupado.ocupar();
		when(anclajeRepository.findParaOcupar(5L)).thenReturn(Optional.of(ocupado));

		assertThatThrownBy(() -> viajeService.cerrarEnAnclaje(viaje, 5L, Instant.now(), false))
				.isInstanceOf(ResponseStatusException.class)
				.hasMessageContaining("no esta libre");
		assertThat(viaje.getFechaFin()).isNull();
	}

	@Test
	void cerrarConHoraAnteriorEvitaElExceso() {
		Viaje viaje = Datos.viajeEnCurso(1L, cliente, 50);
		when(anclajeRepository.findParaOcupar(5L)).thenReturn(Optional.of(Datos.anclajeLibre(5L)));

		// Llego a la estacion a los 20 minutos y no pudo anclar hasta ahora.
		viajeService.cerrarEnAnclaje(viaje, 5L, viaje.getFechaInicio().plus(Duration.ofMinutes(20)), false);

		assertThat(viaje.duracionMinutos()).isEqualTo(20);
		assertThat(viaje.isExcedioTiempo()).isFalse();
		verify(strikeService, never()).generarPorExceso(any(), any());
	}

	@Test
	void condonarElExcesoNoGeneraStrikePeroDejaRegistradoQueSePaso() {
		Viaje viaje = Datos.viajeEnCurso(1L, cliente, 45);
		when(anclajeRepository.findParaOcupar(5L)).thenReturn(Optional.of(Datos.anclajeLibre(5L)));

		viajeService.cerrarEnAnclaje(viaje, 5L, Instant.now(), true);

		assertThat(viaje.isExcedioTiempo()).isTrue();
		assertThat(viaje.isExcesoCondonado()).isTrue();
		verify(strikeService, never()).generarPorExceso(any(), any());
	}

	@Test
	void cerrarEnAlmacenDejaLaBiciEnReparacionYSinAnclaje() {
		Viaje viaje = Datos.viajeEnCurso(1L, cliente, 10);
		Almacen almacen = Datos.almacen(3L);

		viajeService.cerrarEnAlmacen(viaje, almacen, EstadoBicicleta.EN_REPARACION, Instant.now(), true);

		assertThat(viaje.getFechaFin()).isNotNull();
		assertThat(viaje.getAnclajeDestino()).isNull();
		assertThat(viaje.getBicicleta().getAlmacen()).isSameAs(almacen);
		assertThat(viaje.getBicicleta().getAnclaje()).isNull();
		assertThat(viaje.getBicicleta().getEstado()).isEqualTo(EstadoBicicleta.EN_REPARACION);
		verify(usuariosActivosService).decrementar();
	}

	@Test
	void cerrarEnAlmacenComoDisponibleSeRechaza() {
		Viaje viaje = Datos.viajeEnCurso(1L, cliente, 10);

		assertThatThrownBy(() -> viajeService.cerrarEnAlmacen(viaje, Datos.almacen(3L), EstadoBicicleta.DISPONIBLE,
				Instant.now(), false))
				.isInstanceOf(ResponseStatusException.class);
		assertThat(viaje.getFechaFin()).isNull();
	}

	@Test
	void horaDeFinFuturaOAnteriorAlInicioSeRechaza() {
		Viaje viaje = Datos.viajeEnCurso(1L, cliente, 10);
		when(anclajeRepository.findParaOcupar(5L)).thenReturn(Optional.of(Datos.anclajeLibre(5L)));

		assertThatThrownBy(() -> viajeService.cerrarEnAnclaje(viaje, 5L, Instant.now().plus(Duration.ofHours(1)), false))
				.hasMessageContaining("futura");
		assertThatThrownBy(() -> viajeService.cerrarEnAnclaje(viaje, 5L,
				viaje.getFechaInicio().minus(Duration.ofMinutes(1)), false))
				.hasMessageContaining("anterior al inicio");
		assertThat(viaje.getFechaFin()).isNull();
		verify(usuariosActivosService, never()).decrementar();
	}

	@Test
	void unViajeCerradoNoSePuedeVolverACerrar() {
		Viaje viaje = Datos.viajeEnCurso(1L, cliente, 10);
		viaje.cerrar(null, Instant.now(), false);

		assertThatThrownBy(() -> viaje.cerrar(null, Instant.now(), false)).isInstanceOf(IllegalStateException.class);
	}

	// --- Sacar una bici ---

	@Test
	void iniciarRetiraLaBiciLiberaElAnclajeYSumaUnUsuarioActivo() {
		Bicicleta bici = listoParaIniciar(plan(0));
		Anclaje origen = bici.getAnclaje();

		viajeService.iniciar(10L, new ViajeIniciarRequest("PB-001"));

		assertThat(bici.getEstado()).isEqualTo(EstadoBicicleta.EN_VIAJE);
		assertThat(bici.getAnclaje()).isNull();
		assertThat(origen.getEstado()).isEqualTo(EstadoDock.LIBRE);
		verify(usuariosActivosService).incrementar();
	}

	@Test
	void conLaCuentaBloqueadaNoSeSacaUnaBici() {
		when(usuarioRepository.findById(10L)).thenReturn(Optional.of(cliente));
		when(bloqueoCuentaRepository.findByUsuarioIdAndActivoTrue(10L))
				.thenReturn(Optional.of(new BloqueoCuenta(cliente, "3 strikes")));

		noSePuedeIniciar("bloqueada");
	}

	@Test
	void conUnViajeEnCursoNoSeSacaOtraBici() {
		when(usuarioRepository.findById(10L)).thenReturn(Optional.of(cliente));
		when(viajeRepository.findByUsuarioIdAndFechaFinIsNull(10L)).thenReturn(Optional.of(Datos.viajeEnCurso(1L, cliente, 5)));

		noSePuedeIniciar("ya tenes un viaje en curso");
	}

	@Test
	void sinPlanVigenteNoSeSacaUnaBici() {
		when(usuarioRepository.findById(10L)).thenReturn(Optional.of(cliente));

		noSePuedeIniciar("no tenes un plan activo");
	}

	/** El plan de prueba incluye 5 viajes por dia. */
	@Test
	void conCuatroViajesHoySePuedeSacarOtraYConCincoNo() {
		listoParaIniciar(plan(0));
		when(viajeRepository.countBySuscripcionIdAndFechaInicioAfter(eq(1L), any())).thenReturn(5L, 4L);

		noSePuedeIniciar("los 5 viajes de hoy");
		assertThat(viajeService.iniciar(10L, new ViajeIniciarRequest("PB-001"))).isNotNull();
	}

	@Test
	void hayQueEsperarLoQueDiceElPlanDesdeElUltimoViaje() {
		listoParaIniciar(plan(15));
		Viaje haceDiez = Datos.viajeEnCurso(1L, cliente, 20);
		haceDiez.cerrar(null, Instant.now().minus(Duration.ofMinutes(10)), false);
		Viaje haceQuince = Datos.viajeEnCurso(2L, cliente, 30);
		haceQuince.cerrar(null, Instant.now().minus(Duration.ofMinutes(15)), false);
		when(viajeRepository.findFirstBySuscripcionIdAndFechaFinIsNotNullOrderByFechaFinDesc(1L))
				.thenReturn(Optional.of(haceDiez), Optional.of(haceQuince));

		noSePuedeIniciar("esperar 5 minuto(s)");
		assertThat(viajeService.iniciar(10L, new ViajeIniciarRequest("PB-001"))).isNotNull();
	}

	@Test
	void unaBiciQueNoEstaDisponibleNoSePuedeSacar() {
		Bicicleta bici = listoParaIniciar(plan(0));
		bici.moverAAlmacen(Datos.almacen(3L), EstadoBicicleta.EN_REPARACION);

		noSePuedeIniciar("no esta disponible");
	}

	@Test
	void unCodigoDeBiciInexistenteDa404() {
		listoParaIniciar(plan(0));
		when(bicicletaRepository.findByCodigo("PB-001")).thenReturn(Optional.empty());

		noSePuedeIniciar("bicicleta no encontrada");
	}

	private void noSePuedeIniciar(String motivo) {
		assertThatThrownBy(() -> viajeService.iniciar(10L, new ViajeIniciarRequest("PB-001")))
				.isInstanceOf(ResponseStatusException.class).hasMessageContaining(motivo);
		verify(viajeRepository, never()).save(any());
		verify(usuariosActivosService, never()).incrementar();
	}

	private SuscripcionUsuario plan(int esperaMinutos) {
		Membresia membresia = new Membresia("Pase", TipoMembresia.INDIVIDUAL, 30, BigDecimal.TEN, BigDecimal.ONE, 5, esperaMinutos);
		return Datos.conId(new SuscripcionUsuario(cliente, membresia, Instant.now(), Instant.now().plus(Duration.ofDays(1))), 1L);
	}

	private Bicicleta listoParaIniciar(SuscripcionUsuario plan) {
		Bicicleta bici = Datos.conId(new Bicicleta("PB-001", Datos.almacen(1L)), 1L);
		Anclaje anclaje = Datos.anclajeLibre(5L);
		anclaje.ocupar();
		bici.anclarEn(anclaje);
		when(usuarioRepository.findById(10L)).thenReturn(Optional.of(cliente));
		when(suscripcionUsuarioRepository.findByUsuarioIdAndEstadoAndFechaFinAfter(eq(10L), eq(EstadoSuscripcion.ACTIVA), any()))
				.thenReturn(Optional.of(plan));
		when(bicicletaRepository.findByCodigo("PB-001")).thenReturn(Optional.of(bici));
		when(viajeRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
		return bici;
	}
}
