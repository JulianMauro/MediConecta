package com.mediconecta.modulos.pago.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import com.mediconecta.modulos.pago.entity.WebhookMercadoPago;

public interface WebhookMercadoPagoRepository
		extends JpaRepository<WebhookMercadoPago, Long>, JpaSpecificationExecutor<WebhookMercadoPago> {
}
