package com.mediconecta;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.context.ActiveProfiles;

/**
 * Levanta el contexto completo de Spring. Con el perfil "h2" (base en memoria, listeners
 * JMS apagados) igual que el resto de los @SpringBootTest: asi corre en el CI y en cualquier
 * maquina sin PostgreSQL ni ActiveMQ levantados.
 */
@SpringBootTest
@ActiveProfiles("h2")
class MediconectaApplicationTests {

	@Autowired
	private ApplicationContext contexto;

	@Test
	void elContextoLevantaConLaCadenaDeSeguridad() {
		assertThat(contexto.getBeansOfType(SecurityFilterChain.class)).hasSize(1);
	}

}
