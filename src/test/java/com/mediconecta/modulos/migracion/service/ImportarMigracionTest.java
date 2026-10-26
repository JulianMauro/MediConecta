package com.mediconecta.modulos.migracion.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import com.mediconecta.modulos.estacion.entity.Anclaje;
import com.mediconecta.modulos.estacion.entity.Estacion;
import com.mediconecta.modulos.estacion.entity.EstadoDock;
import com.mediconecta.modulos.estacion.repository.AnclajeRepository;
import com.mediconecta.modulos.estacion.repository.EstacionRepository;
import com.mediconecta.modulos.flota.entity.Bicicleta;
import com.mediconecta.modulos.flota.entity.EstadoBicicleta;
import com.mediconecta.modulos.flota.repository.BicicletaRepository;
import com.mediconecta.modulos.membresia.entity.Membresia;
import com.mediconecta.modulos.membresia.entity.SuscripcionUsuario;
import com.mediconecta.modulos.membresia.entity.TipoMembresia;
import com.mediconecta.modulos.membresia.repository.MembresiaRepository;
import com.mediconecta.modulos.membresia.repository.SuscripcionUsuarioRepository;
import com.mediconecta.modulos.migracion.dto.ArchivoMigracion;
import com.mediconecta.modulos.migracion.dto.ErrorMigracion;
import com.mediconecta.modulos.migracion.dto.ModuloMigracion;
import com.mediconecta.modulos.migracion.dto.ReporteMigracion;
import com.mediconecta.modulos.migracion.lector.LectorArchivoMigracion;
import com.mediconecta.modulos.usuario.entity.Rol;
import com.mediconecta.modulos.usuario.entity.Usuario;
import com.mediconecta.modulos.usuario.repository.UsuarioRepository;

/**
 * Validaciones contra la base y escritura de los importadores. Cada test corre en una
 * transaccion que se revierte al final: lo que importa no queda para los demas.
 */
@SpringBootTest
@ActiveProfiles("h2")
@Transactional
class ImportarMigracionTest {

	private static final String CLAVE = "clave-prueba-1";
	private static final String HASH = new BCryptPasswordEncoder().encode(CLAVE);

	@Autowired private MigracionService migracionService;
	@Autowired private LectorArchivoMigracion lector;
	@Autowired private AuthenticationManager authenticationManager;
	@Autowired private EstacionRepository estacionRepository;
	@Autowired private AnclajeRepository anclajeRepository;
	@Autowired private BicicletaRepository bicicletaRepository;
	@Autowired private MembresiaRepository membresiaRepository;
	@Autowired private SuscripcionUsuarioRepository suscripcionRepository;
	@Autowired private UsuarioRepository usuarioRepository;

	private ReporteMigracion validar(String json) {
		return migracionService.validar(new MockMultipartFile("archivo", "m.json", "application/json",
				json.getBytes(StandardCharsets.UTF_8)));
	}

	/** Lo que hara la ejecucion: validar, y si no hay errores, correr los importadores en orden. */
	private ContextoMigracion importar(String json) {
		ReporteMigracion reporte = validar(json);
		assertThat(reporte.errores()).as("el archivo tendria que ser valido").isEmpty();

		ArchivoMigracion archivo = lector.leer(json.getBytes(StandardCharsets.UTF_8));
		ContextoMigracion contexto = new ContextoMigracion();
		migracionService.importadoresPresentes(archivo)
				.forEach(i -> contexto.contarCreados(i.modulo(), i.importar(archivo, contexto)));
		return contexto;
	}

	private static List<String> rutas(ReporteMigracion reporte) {
		return reporte.errores().stream().map(ErrorMigracion::ruta).toList();
	}

	private static String usuario(String email, String extra) {
		return """
				{"nombre":"Ana","apellido":"Gomez","email":"%s","rol":"CLIENTE","passwordHash":"%s"%s}
				""".formatted(email, HASH, extra);
	}

	/** Estacion que ya existe, con anclajes: 1 ocupado, 2 libre, 3 fuera de servicio, 4 libre. */
	private Estacion estacionExistente() {
		Estacion estacion = estacionRepository.save(new Estacion("Existente", "Calle 1", -34.6, -58.4, 4));
		List<Anclaje> anclajes = anclajeRepository.saveAll(List.of(new Anclaje(estacion, 1), new Anclaje(estacion, 2),
				new Anclaje(estacion, 3), new Anclaje(estacion, 4)));
		anclajes.get(0).ocupar();
		anclajes.get(2).marcarFueraServicio();
		return estacion;
	}

	// --- importacion completa ---

	@Test
	void laPlantillaCreaTodoConLasBicisAncladas() throws Exception {
		String plantilla = new ClassPathResource("migracion/plantilla-v1.json").getContentAsString(StandardCharsets.UTF_8);

		ContextoMigracion contexto = importar(plantilla);

		assertThat(contexto.creados()).containsEntry(ModuloMigracion.PLANES, 1)
				.containsEntry(ModuloMigracion.ESTACIONES, 2)
				.containsEntry(ModuloMigracion.BICICLETAS, 3)
				.containsEntry(ModuloMigracion.USUARIOS, 2);

		Bicicleta bf1 = bicicletaRepository.findByCodigo("BF-0001").orElseThrow();
		assertThat(bf1.getEstado()).isEqualTo(EstadoBicicleta.DISPONIBLE);
		assertThat(bf1.getAlmacen()).isNull();
		assertThat(bf1.getAnclaje().getNumero()).isEqualTo(1);
		assertThat(bf1.getAnclaje().getEstado()).isEqualTo(EstadoDock.OCUPADO);
		assertThat(bf1.getAnclaje().getEstacion().getCapacidad()).isEqualTo(12);
		// La que no pidio anclaje va al primer libre que no pidio otra: el 2.
		assertThat(bicicletaRepository.findByCodigo("BF-0002").orElseThrow().getAnclaje().getNumero()).isEqualTo(2);

		Estacion congreso = bicicletaRepository.findByCodigo("BF-0003").orElseThrow().getAnclaje().getEstacion();
		assertThat(anclajeRepository.findByEstacionIdOrderByNumero(congreso.getId())).hasSize(8)
				.filteredOn(a -> a.getEstado() == EstadoDock.LIBRE).hasSize(7);

		Usuario ana = usuarioRepository.findByEmail("ana.gomez@ejemplo.com").orElseThrow();
		assertThat(ana.getDni()).isEqualTo("30111222");
		List<SuscripcionUsuario> suscripciones = suscripcionRepository.findByUsuarioId(ana.getId());
		assertThat(suscripciones).hasSize(1);
		assertThat(suscripciones.get(0).getMembresia().getNombre()).isEqualTo("Mensual Flota");
		assertThat(suscripciones.get(0).getFechaFin())
				.isEqualTo(LocalDate.of(2031, 1, 1).atStartOfDay(ZoneId.systemDefault()).toInstant());

		Usuario bruno = usuarioRepository.findByEmail("bruno.diaz@ejemplo.com").orElseThrow();
		assertThat(bruno.getRol()).isEqualTo(Rol.ADMIN);
		assertThat(suscripcionRepository.findByUsuarioId(bruno.getId())).isEmpty();
	}

	@Test
	void elUsuarioMigradoEntraConSuClaveDeSiempre() {
		importar("{\"version\":1,\"usuarios\":[" + usuario("Login.Migrado@Ejemplo.com", "") + "]}");

		Usuario usuario = usuarioRepository.findByEmail("login.migrado@ejemplo.com").orElseThrow();
		// Guardado tal cual, con el prefijo de su funcion: si se hubiera re-hasheado, seria el hash del hash.
		assertThat(usuario.getPasswordHash()).isEqualTo("{bcrypt}" + HASH);
		assertThat(authenticationManager.authenticate(
				new UsernamePasswordAuthenticationToken("login.migrado@ejemplo.com", CLAVE)).isAuthenticated()).isTrue();
	}

	// --- bicis en estaciones que ya existen ---

	@Test
	void lasBicisVanALosAnclajesLibresDeUnaEstacionExistente() {
		Long id = estacionExistente().getId();

		importar("""
				{"version":1,"bicicletas":[{"codigo":"EX-1","estacionId":%d},{"codigo":"EX-2","estacionId":%d,"anclaje":2}]}
				""".formatted(id, id));

		// EX-2 pidio el 2; EX-1 no pidio, y el 1 esta ocupado y el 3 fuera de servicio: va al 4.
		assertThat(bicicletaRepository.findByCodigo("EX-2").orElseThrow().getAnclaje().getNumero()).isEqualTo(2);
		assertThat(bicicletaRepository.findByCodigo("EX-1").orElseThrow().getAnclaje().getNumero()).isEqualTo(4);
	}

	@Test
	void anclajesNoLibresInexistentesYSinLugar() {
		Long id = estacionExistente().getId();

		ReporteMigracion reporte = validar("""
				{"version":1,"bicicletas":[
				  {"codigo":"X-0","estacionId":%1$d,"anclaje":1},
				  {"codigo":"X-1","estacionId":%1$d,"anclaje":3},
				  {"codigo":"X-2","estacionId":%1$d,"anclaje":9},
				  {"codigo":"X-3","estacionId":999999}
				]}
				""".formatted(id));

		assertThat(rutas(reporte)).containsExactly(
				"bicicletas[0].anclaje",
				"bicicletas[1].anclaje",
				"bicicletas[2].anclaje",
				// 2 libres (el 2 y el 4) y 3 bicis: la tercera no entra.
				"bicicletas[2].estacionId",
				"bicicletas[3].estacionId");
	}

	@Test
	void referenciasAEstacionesDelArchivoYAnclajesRepetidos() {
		ReporteMigracion reporte = validar("""
				{"version":1,
				 "estaciones":[{"codigo":"E1","nombre":"A","direccion":"B","capacidad":2},
				               {"codigo":"e1","nombre":"C","direccion":"D","capacidad":2}],
				 "bicicletas":[{"codigo":"Y-0","estacion":"E1","anclaje":1},
				               {"codigo":"Y-1","estacion":"E1","anclaje":1},
				               {"codigo":"Y-2","estacion":"NO-EXISTE"},
				               {"codigo":"Y-0","estacion":"E1","anclaje":3}]}
				""");

		assertThat(rutas(reporte)).containsExactly(
				"bicicletas[1].anclaje",
				"bicicletas[2].estacion",
				"bicicletas[3].anclaje",
				"bicicletas[3].codigo",
				"bicicletas[3].estacion",
				"estaciones[1].codigo");
	}

	// --- duplicados contra la base ---

	@Test
	void loQueYaExisteEnLaBaseEsError() {
		usuarioRepository.save(new Usuario("Ya", "Existe", "ya.existe@ejemplo.com", "hash", "99887766", null, Rol.CLIENTE));
		membresiaRepository.save(new Membresia("Plan Viejo", TipoMembresia.MENSUAL, 30, BigDecimal.TEN,
				BigDecimal.ONE, 3, 0));
		Anclaje anclaje = anclajeRepository.findByEstacionIdOrderByNumero(estacionExistente().getId()).get(1);
		anclaje.ocupar();
		bicicletaRepository.save(Bicicleta.migradaEn("YA-EXISTE", anclaje));

		ReporteMigracion reporte = validar("""
				{"version":1,
				 "planes":[{"nombre":"plan viejo","tipo":"MENSUAL","tiempoPermitidoMinutos":1,"precio":1,
				            "tarifaMinutoExtra":1,"viajesPorDia":1,"tiempoEsperaMinutos":0}],
				 "estaciones":[{"codigo":"E1","nombre":"A","direccion":"B","capacidad":2}],
				 "bicicletas":[{"codigo":"YA-EXISTE","estacion":"E1"}],
				 "usuarios":[%s,%s]}
				""".formatted(usuario("YA.EXISTE@ejemplo.com", ""), usuario("otro@ejemplo.com", ",\"dni\":\"99887766\"")));

		assertThat(rutas(reporte)).containsExactly(
				"bicicletas[0].codigo",
				"planes[0].nombre",
				"usuarios[0].email",
				"usuarios[1].dni");
	}

	@Test
	void unUsuarioPuedeReferenciarUnPlanQueYaExiste() {
		membresiaRepository.save(new Membresia("Plan Existente", TipoMembresia.SEMANAL, 30, BigDecimal.TEN,
				BigDecimal.ONE, 3, 0));

		importar("{\"version\":1,\"usuarios\":["
				+ usuario("con.plan@ejemplo.com", ",\"plan\":\"PLAN EXISTENTE\",\"planVence\":\"2030-01-31\"") + "]}");

		Usuario usuario = usuarioRepository.findByEmail("con.plan@ejemplo.com").orElseThrow();
		assertThat(suscripcionRepository.findByUsuarioId(usuario.getId()))
				.extracting(s -> s.getMembresia().getNombre())
				.containsExactly("Plan Existente");
	}

	// --- usuarios dentro del archivo ---

	@Test
	void duplicadosHashesYPlanesDeLosUsuarios() {
		ReporteMigracion reporte = validar("""
				{"version":1,"usuarios":[
				  %s,
				  %s,
				  {"nombre":"A","apellido":"B","email":"c@ejemplo.com","rol":"ADMIN","passwordHash":"no-es-bcrypt"},
				  {"nombre":"A","apellido":"B","email":"d@ejemplo.com","rol":"CLIENTE","passwordHash":"x","algoritmoHash":"md5"},
				  %s,
				  %s
				]}
				""".formatted(
				usuario("dup@ejemplo.com", ""),
				usuario("DUP@ejemplo.com", ""),
				usuario("e@ejemplo.com", ",\"plan\":\"Fantasma\",\"planVence\":\"2030-01-01\""),
				usuario("f@ejemplo.com", ",\"plan\":\"Fantasma\",\"planVence\":\"2020-01-01\"")));

		assertThat(rutas(reporte)).containsExactly(
				"usuarios[1].email",
				"usuarios[2].passwordHash",
				"usuarios[3].algoritmoHash",
				"usuarios[4].plan",
				"usuarios[5].plan",
				"usuarios[5].planVence");
		assertThat(reporte.advertencias()).extracting(ErrorMigracion::mensaje)
				.anyMatch(m -> m.contains("1 cuenta con rol ADMIN"));
	}

	@Test
	void unAlgoritmoNoSoportadoEnLaRaizSeReportaUnaSolaVez() {
		ReporteMigracion reporte = validar("{\"version\":1,\"algoritmoHash\":\"pbkdf2-django\",\"usuarios\":["
				+ usuario("g@ejemplo.com", "") + "," + usuario("h@ejemplo.com", "") + "]}");

		assertThat(rutas(reporte)).containsExactly("algoritmoHash");
	}
}
