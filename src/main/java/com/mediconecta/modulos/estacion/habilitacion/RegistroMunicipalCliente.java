package com.mediconecta.modulos.estacion.habilitacion;

import java.io.IOException;
import java.io.StringWriter;
import java.time.DateTimeException;
import java.time.Duration;
import java.time.LocalDate;

import javax.xml.stream.XMLOutputFactory;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamWriter;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;
import org.w3c.dom.Document;
import org.w3c.dom.NodeList;
import org.xml.sax.SAXException;

import com.mediconecta.integracion.CortaCircuito;


/**
 * Cliente SOAP del registro municipal de habilitaciones, un sistema legado. El contrato es
 * docker/legado/habilitaciones.wsdl. Traduce (Adapter): el resto de la app no ve XML ni Faults.
 *
 *   respuesta valida          -> Habilitacion
 *   Fault de negocio          -> 422 con el motivo del municipio
 *   Fault tecnico o XML raro  -> 502 con un texto propio: el del Fault puede revelar datos internos
 *   sin respuesta en 5 s      -> 503, y la estacion sigue funcionando sin verificar
 */
@Component
public class RegistroMunicipalCliente {

	static final String ESPACIO = "http://municipio.example/habilitaciones";
	static final Duration TIMEOUT = Duration.ofSeconds(5);
	private static final String SOAP = "http://schemas.xmlsoap.org/soap/envelope/";
	private static final Logger log = LoggerFactory.getLogger(RegistroMunicipalCliente.class);

	private final RestClient restClient;
	private final CortaCircuito cortaCircuito = new CortaCircuito(3, Duration.ofSeconds(30));

	public RegistroMunicipalCliente(@Value("${app.registro-municipal.url}") String url) {
		SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
		factory.setConnectTimeout(TIMEOUT);
		factory.setReadTimeout(TIMEOUT);
		this.restClient = RestClient.builder().baseUrl(url).requestFactory(factory).build();
	}

	public Habilitacion consultar(String direccion) {
		if (cortaCircuito.abierto()) {
			throw sinRespuesta();
		}
		byte[] respuesta;
		try {
			respuesta = restClient.post()
					.contentType(MediaType.TEXT_XML)
					.header("SOAPAction", "\"" + ESPACIO + "/ConsultarHabilitacion\"")
					.body(pedido(direccion))
					// SOAP manda los Fault con estado 500: el cuerpo se lee igual.
					.exchange((pedido, resultado) -> resultado.getBody().readAllBytes());
		} catch (ResourceAccessException e) {
			log.warn("el registro municipal no responde: {}", e.getMessage());
			cortaCircuito.fallo();
			throw sinRespuesta();
		}
		return interpretar(respuesta);
	}

	/** El XML lo arma un escritor, no texto concatenado: una direccion con "<" no puede alterar el mensaje. */
	static String pedido(String direccion) {
		try {
			StringWriter texto = new StringWriter();
			XMLStreamWriter xml = XMLOutputFactory.newFactory().createXMLStreamWriter(texto);
			xml.writeStartDocument("UTF-8", "1.0");
			xml.writeStartElement("soap", "Envelope", SOAP);
			xml.writeNamespace("soap", SOAP);
			xml.writeStartElement("soap", "Body", SOAP);
			xml.writeStartElement("h", "ConsultarHabilitacion", ESPACIO);
			xml.writeNamespace("h", ESPACIO);
			xml.writeStartElement("h", "direccion", ESPACIO);
			xml.writeCharacters(direccion);
			xml.writeEndDocument();
			xml.close();
			return texto.toString();
		} catch (XMLStreamException e) {
			throw new IllegalStateException("no se pudo armar el pedido SOAP", e);
		}
	}

	private Habilitacion interpretar(byte[] respuesta) {
		Document xml;
		try {
			xml = XmlSeguro.leer(respuesta);
		} catch (SAXException | IOException e) {
			throw errorTecnico("XML invalido o no permitido: " + e.getMessage());
		}
		String motivo = texto(xml, "motivo");
		if (motivo != null) {
			cortaCircuito.exito();
			throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
					"el municipio rechazo la habilitacion: " + motivo);
		}
		if (xml.getElementsByTagNameNS(SOAP, "Fault").getLength() > 0) {
			throw errorTecnico("Fault: " + xml.getDocumentElement().getTextContent().strip());
		}
		try {
			Habilitacion habilitacion = new Habilitacion(texto(xml, "expediente"), LocalDate.parse(texto(xml, "vence")));
			cortaCircuito.exito();
			return habilitacion;
		} catch (DateTimeException | NullPointerException e) {
			throw errorTecnico("la respuesta no cumple el contrato");
		}
	}

	private static String texto(Document xml, String etiqueta) {
		NodeList nodos = xml.getElementsByTagNameNS(ESPACIO, etiqueta);
		return nodos.getLength() > 0 ? nodos.item(0).getTextContent().strip() : null;
	}

	private ResponseStatusException errorTecnico(String detalle) {
		log.warn("el registro municipal fallo: {}", detalle);
		cortaCircuito.fallo();
		return new ResponseStatusException(HttpStatus.BAD_GATEWAY,
				"el registro municipal tuvo un error: proba de nuevo mas tarde");
	}

	private static ResponseStatusException sinRespuesta() {
		return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
				"el registro municipal no responde: la estacion sigue funcionando y la podes verificar mas tarde");
	}
}
