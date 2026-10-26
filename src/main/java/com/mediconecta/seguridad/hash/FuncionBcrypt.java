package com.mediconecta.seguridad.hash;

import java.util.regex.Pattern;

import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;


/**
 * BCrypt: la funcion propia del sistema (lenta a proposito) y la que usan la mayoria de
 * los frameworks. Acepta $2a$, $2b$ y $2y$ (PHP/Laravel). El costo viaja dentro del hash,
 * asi que uno importado con costo 12 se verifica aunque las claves nuevas se hagan con 10.
 */
@Component
class FuncionBcrypt implements FuncionHash {

	static final String ID = "bcrypt";

	private static final Pattern FORMATO = Pattern.compile("^\\$2[aby]\\$(0[4-9]|[12]\\d|3[01])\\$[./A-Za-z0-9]{53}$");

	private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

	@Override
	public String id() {
		return ID;
	}

	@Override
	public boolean reconoce(String hash) {
		return FORMATO.matcher(hash).matches();
	}

	@Override
	public PasswordEncoder encoder() {
		return encoder;
	}
}
