package com.mediconecta.modulos.admin.service;

import java.lang.management.ManagementFactory;
import java.sql.Connection;
import java.time.Instant;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.Map;

import javax.sql.DataSource;

import org.springframework.stereotype.Service;

import com.mediconecta.modulos.admin.dto.AdminDto.SistemaResponse;
import com.mediconecta.modulos.flota.repository.BicicletaRepository;
import com.mediconecta.modulos.membresia.service.VencimientoSuscripcionService;
import com.mediconecta.modulos.membresia.service.VencimientoSuscripcionService.Resultado;
import com.mediconecta.modulos.pago.entity.EstadoPago;
import com.mediconecta.modulos.pago.entity.ResultadoWebhook;
import com.mediconecta.modulos.pago.mercadopago.MercadoPagoService;
import com.mediconecta.modulos.pago.repository.PagoRepository;
import com.mediconecta.modulos.pago.repository.WebhookMercadoPagoRepository;
import com.mediconecta.modulos.usuario.repository.UsuarioRepository;
import com.mediconecta.modulos.viaje.repository.ViajeRepository;

import jakarta.jms.ConnectionFactory;

/** Estado del sistema: lo que un admin mira para saber si la app y sus dependencias estan bien. */
@Service
public class SistemaService {

	private final DataSource dataSource;
	private final ConnectionFactory connectionFactory;
	private final MercadoPagoService mercadoPagoService;
	private final VencimientoSuscripcionService vencimientoService;
	private final UsuarioRepository usuarioRepository;
	private final BicicletaRepository bicicletaRepository;
	private final ViajeRepository viajeRepository;
	private final PagoRepository pagoRepository;
	private final WebhookMercadoPagoRepository webhookRepository;

	public SistemaService(DataSource dataSource, ConnectionFactory connectionFactory,
			MercadoPagoService mercadoPagoService, VencimientoSuscripcionService vencimientoService,
			UsuarioRepository usuarioRepository, BicicletaRepository bicicletaRepository,
			ViajeRepository viajeRepository, PagoRepository pagoRepository,
			WebhookMercadoPagoRepository webhookRepository) {
		this.dataSource = dataSource;
		this.connectionFactory = connectionFactory;
		this.mercadoPagoService = mercadoPagoService;
		this.vencimientoService = vencimientoService;
		this.usuarioRepository = usuarioRepository;
		this.bicicletaRepository = bicicletaRepository;
		this.viajeRepository = viajeRepository;
		this.pagoRepository = pagoRepository;
		this.webhookRepository = webhookRepository;
	}

	public SistemaResponse estado() {
		Runtime rt = Runtime.getRuntime();
		long usada = rt.totalMemory() - rt.freeMemory();
		Map<String, Object> memoria = new LinkedHashMap<>();
		memoria.put("usadaMb", usada / (1024 * 1024));
		memoria.put("maximaMb", rt.maxMemory() / (1024 * 1024));

		Map<String, Object> pasarela = new LinkedHashMap<>();
		pasarela.put("modo", mercadoPagoService.habilitado() ? "MERCADO_PAGO" : "SIMULADA");
		pasarela.put("webhooksConErrorUltimas24h", webhookRepository
				.countByResultadoAndFechaRecepcionAfter(ResultadoWebhook.ERROR, Instant.now().minusSeconds(86_400)));

		Map<String, Object> vencimientos = new LinkedHashMap<>();
		Resultado r = vencimientoService.ultimaEjecucion();
		vencimientos.put("ejecutada", r != null);
		if (r != null) {
			vencimientos.put("ejecutadaEn", r.ejecutadaEn().toString());
			vencimientos.put("vencidas", r.vencidas());
			vencimientos.put("avisosPrevios", r.avisosPrevios());
		}

		Map<String, Long> contadores = new LinkedHashMap<>();
		contadores.put("usuarios", usuarioRepository.count());
		contadores.put("bicicletas", bicicletaRepository.count());
		contadores.put("viajesTotales", viajeRepository.count());
		contadores.put("viajesEnCurso", viajeRepository.countByFechaFinIsNull());
		contadores.put("pagosPendientes", (long) pagoRepository.findAll().stream()
				.filter(p -> p.getEstado() == EstadoPago.PENDIENTE).count());

		return new SistemaResponse(Instant.now(), ZoneId.systemDefault().getId(),
				ManagementFactory.getRuntimeMXBean().getUptime() / 1000, System.getProperty("java.version"),
				baseDeDatos(), colaMensajes(), pasarela, vencimientos, memoria, contadores);
	}

	private Map<String, Object> baseDeDatos() {
		Map<String, Object> m = new LinkedHashMap<>();
		long inicio = System.nanoTime();
		try (Connection c = dataSource.getConnection()) {
			boolean ok = c.isValid(3);
			m.put("ok", ok);
			m.put("producto", c.getMetaData().getDatabaseProductName() + " " + c.getMetaData().getDatabaseProductVersion());
			m.put("latenciaMs", (System.nanoTime() - inicio) / 1_000_000);
		} catch (Exception e) {
			m.put("ok", false);
			m.put("error", e.getMessage());
		}
		return m;
	}

	private Map<String, Object> colaMensajes() {
		Map<String, Object> m = new LinkedHashMap<>();
		long inicio = System.nanoTime();
		try (var conexion = connectionFactory.createConnection()) {
			m.put("ok", true);
			m.put("latenciaMs", (System.nanoTime() - inicio) / 1_000_000);
		} catch (Exception e) {
			m.put("ok", false);
			m.put("error", e.getMessage());
		}
		return m;
	}
}
