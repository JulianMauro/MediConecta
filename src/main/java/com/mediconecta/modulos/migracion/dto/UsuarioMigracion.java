package com.mediconecta.modulos.migracion.dto;

import java.time.LocalDate;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import com.mediconecta.modulos.usuario.entity.Rol;


/**
 * Un usuario del archivo. Mismas reglas que UsuarioRequest, salvo la clave: aca nunca
 * llega en texto plano, viene el hash que exporto la empresa.
 */
public record UsuarioMigracion(

		@NotBlank(message = "el nombre es obligatorio")
		@Size(max = 100, message = "el nombre no puede superar los 100 caracteres")
		String nombre,

		@NotBlank(message = "el apellido es obligatorio")
		@Size(max = 100, message = "el apellido no puede superar los 100 caracteres")
		String apellido,

		@NotBlank(message = "el email es obligatorio")
		@Email(message = "el email no tiene un formato valido")
		@Size(max = 150, message = "el email no puede superar los 150 caracteres")
		String email,

		@Size(max = 20, message = "el dni no puede superar los 20 caracteres")
		String dni,

		@Size(max = 30, message = "el telefono no puede superar los 30 caracteres")
		String telefono,

		@NotNull(message = "el rol es obligatorio")
		Rol rol,

		/** Se guarda tal cual, con el prefijo de su funcion hash. Nunca se re-hashea. */
		@NotBlank(message = "el passwordHash es obligatorio")
		@Size(max = 255, message = "el passwordHash no puede superar los 255 caracteres")
		String passwordHash,

		/** Pisa el algoritmoHash de la raiz del archivo para este usuario. */
		@Pattern(regexp = ArchivoMigracion.FORMATO_ID_HASH, message = ArchivoMigracion.MENSAJE_ID_HASH)
		String algoritmoHash,

		/** Nombre de un plan de este archivo o de una membresia activa que ya exista. */
		@Size(max = 100, message = "el nombre del plan no puede superar los 100 caracteres")
		String plan,

		LocalDate planVence
) {

	/** SUPERADMIN solo lo crea el seeder: un archivo no puede fabricar uno. */
	@AssertTrue(message = "el rol SUPERADMIN no se puede migrar: usa CLIENTE o ADMIN")
	public boolean isRolMigrable() {
		return rol != Rol.SUPERADMIN;
	}

	@AssertTrue(message = "si viene 'plan' tiene que venir 'planVence' (y al reves)")
	public boolean isPlanCompleto() {
		return (plan == null) == (planVence == null);
	}
}
