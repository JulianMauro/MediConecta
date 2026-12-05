package com.mediconecta.modulos.estacion.habilitacion;

import java.io.ByteArrayInputStream;
import java.io.IOException;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;

import org.w3c.dom.Document;
import org.xml.sax.SAXException;
import org.xml.sax.helpers.DefaultHandler;


/**
 * Lee XML de afuera sin riesgo de XXE. Un DOCTYPE permite definir "entidades" que el parser
 * reemplaza por el contenido de un archivo del servidor o de una URL interna. Los mensajes SOAP
 * no llevan DOCTYPE, asi que cualquiera que lo traiga se rechaza entero.
 */
final class XmlSeguro {

	private XmlSeguro() {
	}

	static Document leer(byte[] xml) throws SAXException, IOException {
		try {
			DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
			factory.setNamespaceAware(true);
			factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
			factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
			factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
			factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
			factory.setXIncludeAware(false);
			factory.setExpandEntityReferences(false);
			DocumentBuilder lector = factory.newDocumentBuilder();
			// El de fabrica imprime los errores por consola.
			lector.setErrorHandler(new DefaultHandler());
			return lector.parse(new ByteArrayInputStream(xml));
		} catch (ParserConfigurationException e) {
			throw new IllegalStateException("el parser XML no soporta las opciones de seguridad", e);
		}
	}
}
