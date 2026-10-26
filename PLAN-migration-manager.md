# Migration Manager (rol SUPERADMIN) — plan de trabajo

Documento de arranque para implementar la migración masiva de datos de una empresa que ya
opera bicis y se pasa a PeopleBikes. Está escrito para que una sesión nueva pueda tomarlo
sin más contexto que el repo.

## Estado (26/10/2026)

Etapas 1 a 5 implementadas y con tests (sin commitear): rol SUPERADMIN, `/validar`,
importadores, `POST /api/migraciones` con auditoría, y funciones hash (`seguridad/hash/`:
`FuncionHash`, `FuncionesHash`, `DelegatingPasswordEncoder`, re-hasheo en el login,
`password_hash` a 255) y el frontend (`/superadmin/migraciones`: subir y revisar solo,
ejecutar con confirmación, historial). Falta: documentación en `MODULOS.md`. Por ahora la
única función implementada es `bcrypt`; las demás se suman cuando una empresa las pida.

Decisiones tomadas al implementar, que ajustan lo de abajo:

- `/validar` responde **siempre 200** con el reporte, aunque el JSON esté roto (el error
  aparece como uno más). `POST /api/migraciones` responde 422 con ese mismo reporte.
- Un `planVence` ya pasado es **error**, no advertencia.
- Una migración a la vez (lock en memoria): con más de una instancia del backend habría
  que llevarlo a la base.
- El registro `EXITOSA` se guarda en la misma transacción que los datos; el `FALLIDA`,
  después del rollback, con un motivo propio (nunca el mensaje de la base, que trae valores).
- El re-hasheo del login corre en `REQUIRES_NEW`: `AuthService.login` es `readOnly` y
  adentro de esa transacción el cambio no se escribiría.
- Los usuarios existentes (hash sin prefijo) también se re-hashean en su próximo login y
  quedan con `{bcrypt}`: un UPDATE por usuario, una sola vez.
- La columna se amplía sola al arrancar en PostgreSQL (`AmpliacionPasswordHash`), sin ALTER
  manual. Si se saca una función de `habilitados` y quedan usuarios con ese prefijo, se
  avisa en el log al arrancar.

## Objetivo

Un **SUPERADMIN** sube **un archivo** y el sistema crea, en una sola operación:

| Módulo        | Qué crea                                                                 |
|---------------|--------------------------------------------------------------------------|
| `estaciones`  | `Estacion` + sus `Anclaje` numerados `1..capacidad`                      |
| `bicicletas`  | `Bicicleta` **ya ancladas** en una estación (no pasan por el almacén)    |
| `planes`      | `Membresia`                                                              |
| `usuarios`    | `Usuario` (y opcionalmente una `SuscripcionUsuario` vigente a un plan)   |

Los cuatro son **opcionales**: el sistema detecta qué secciones vinieron y procesa solo
esas. Un archivo puede traer solo usuarios, solo estaciones con bicis, o todo junto.

## Decisiones (proponemos estas; confirmar antes de codear)

| Decisión | Por qué |
|---|---|
| **Formato v1: JSON** con un campo `version` | Un solo archivo con las 4 secciones, tipado, lo valida Jackson + Bean Validation sin parser propio. El lector queda detrás de una interfaz para sumar **ZIP con CSVs** después (lo que una empresa exporta de Excel). |
| **Secciones planas con referencias**, no anidadas | `bicicletas` es un módulo propio: puede venir sin `estaciones` y apuntar a estaciones que ya existen en la base. Además mapea 1:1 a un CSV por sección. |
| **Dos pasos: validar (dry-run) → ejecutar** | El superadmin ve el reporte de errores completo antes de tocar la base. Nada se escribe en `validar`. |
| **Todo o nada** (una transacción) | Una migración a medias es peor que ninguna: deja bicis sin estación, usuarios sin plan, y re-ejecutar el archivo choca contra lo ya creado. |
| **SUPERADMIN ⊃ ADMIN** (jerarquía de roles) | El superadmin también entra al panel de admin. El Migration Manager es **solo** SUPERADMIN: un ADMIN recibe 403. |
| **El SUPERADMIN no se crea desde la app** | Solo por seeder con variables de entorno. Ni el panel, ni el registro, ni el archivo de migración pueden crear o asignar el rol (si no, un ADMIN se auto-escala). |
| **Passwords: vienen ya hasheadas** | `passwordHash` es obligatorio y se guarda tal cual: el sistema nunca ve una clave en texto plano, y el usuario migrado entra con su clave de siempre. |
| **Cada usuario guarda con qué función se hasheó su clave** | Las empresas usan funciones distintas (BCrypt, PBKDF2, Argon2...). Se guarda como prefijo dentro de `password_hash` (`{pbkdf2-django}pbkdf2_sha256$...`) con el `DelegatingPasswordEncoder` de Spring, y en la config se elige qué funciones están habilitadas. Ver punto 11. |
| **El prefijo lo declara el JSON (`algoritmoHash`) y el código lo valida** | Cada función está implementada en el código con su lógica para reconocer el formato. Un id desconocido o un hash que no corresponde frena la validación. Nadie edita el archivo a mano. |
| **Auditoría en tabla `migracion`** | Quién, cuándo, qué archivo (SHA-256), qué módulos y cuántas filas. **No** se guarda el contenido del archivo (datos personales, Ley 25.326). El mismo SHA-256 no se puede ejecutar dos veces. |

## Formato del archivo (v1)

```json
{
  "version": 1,
  "empresa": "BiciFlota SA",
  "algoritmoHash": "bcrypt",

  "planes": [
    { "nombre": "Mensual Flota", "tipo": "MENSUAL", "tiempoPermitidoMinutos": 45,
      "precio": 15000, "tarifaMinutoExtra": 50, "viajesPorDia": 6, "tiempoEsperaMinutos": 10 }
  ],

  "estaciones": [
    { "codigo": "EST-PALERMO", "nombre": "Plaza Italia", "direccion": "Av. Santa Fe 3900, CABA",
      "latitud": -34.5813, "longitud": -58.4210, "capacidad": 12 }
  ],

  "bicicletas": [
    { "codigo": "BF-0001", "estacion": "EST-PALERMO", "anclaje": 1 },
    { "codigo": "BF-0002", "estacion": "EST-PALERMO" },
    { "codigo": "BF-0003", "estacionId": 4 }
  ],

  "usuarios": [
    { "nombre": "Ana", "apellido": "Gómez", "email": "ana@mail.com", "dni": "30111222",
      "telefono": "1155550000", "rol": "CLIENTE",
      "passwordHash": "$2a$10$....",
      "plan": "Mensual Flota", "planVence": "2026-12-31" }
  ]
}
```

Reglas de detección y referencias:

- **Sección ausente o `null` → módulo no enviado.** Lista vacía `[]` → advertencia y se ignora.
  Si no vino ninguna sección → error.
- `estaciones[].codigo`: clave **solo dentro del archivo** para que las bicis la referencien.
  No se persiste (ver "Más adelante").
- `bicicletas[]`: lleva `estacion` (código de una estación **del archivo**) **o** `estacionId`
  (una estación que **ya existe** en la base), nunca los dos. `anclaje` es opcional: si no
  viene, se usa el primer anclaje `LIBRE` de esa estación.
- `usuarios[].plan`: nombre de un plan del archivo o de una `Membresia` activa existente.
  `planVence` es obligatorio si viene `plan`.
- `usuarios[].rol`: `CLIENTE` o `ADMIN`. `SUPERADMIN` → error.
- `usuarios[].passwordHash`: **obligatorio**, en el formato que exporta la empresa.
- `algoritmoHash` (raíz del archivo, default `"bcrypt"`): con qué función están hasheadas
  las claves. Tiene que ser una de las habilitadas en `app.seguridad.hash.habilitados`. Un
  usuario puede pisarlo con su propio `usuarios[].algoritmoHash` (empresas que ya venían de
  una migración anterior y tienen hashes mezclados).
- Cada hash se valida contra el formato de su algoritmo (ver punto 11): un hash que no
  corresponde a la función declarada es error, porque ese usuario no podría entrar nunca.
- Campos desconocidos → error (`FAIL_ON_UNKNOWN_PROPERTIES`): un typo como `"capacidd"` no
  puede pasar en silencio y crear estaciones con capacidad 0.

## Arquitectura

```
modulos/migracion/
├── controller/MigracionController.java      @PreAuthorize("hasRole('SUPERADMIN')") a nivel clase
├── dto/
│   ├── ArchivoMigracion.java                record raíz (version, empresa, 4 listas)
│   ├── EstacionMigracion.java, BicicletaMigracion.java, PlanMigracion.java, UsuarioMigracion.java
│   ├── ReporteMigracion.java                módulos detectados, conteos, errores, advertencias
│   └── ErrorMigracion.java                  (ruta "bicicletas[12].codigo", mensaje)
├── entity/Migracion.java, EstadoMigracion.java
├── repository/MigracionRepository.java
├── lector/
│   ├── LectorArchivoMigracion.java          interfaz: bytes -> ArchivoMigracion
│   └── LectorJsonMigracion.java             v1 (después: LectorZipCsvMigracion)
└── service/
    ├── MigracionService.java                orquestador (NO transaccional)
    ├── EscritorMigracion.java               @Transactional: corre los importadores
    ├── ContextoMigracion.java               índices en memoria: códigos de estación -> entidad, planes por nombre, etc.
    └── importador/
        ├── ImportadorModulo.java            interfaz común (Strategy)
        ├── ImportadorPlanes.java            orden 1
        ├── ImportadorEstaciones.java        orden 2
        ├── ImportadorBicicletas.java        orden 3
        └── ImportadorUsuarios.java          orden 4 (necesita planes)
```

Flujo:

```
POST /api/migraciones/validar  (multipart: archivo)
  Lector -> Bean Validation (@Valid anidado) -> cada importador presente valida
  -> ReporteMigracion { modulos: [PLANES, ESTACIONES, ...], conteos, errores[], advertencias[] }
  (no escribe nada)

POST /api/migraciones  (multipart: archivo)
  mismo pipeline de validación -> si hay errores: 422 con el reporte
  -> geocodifica estaciones sin lat/long (FUERA de la transacción)
  -> EscritorMigracion.ejecutar(...)  @Transactional, importadores en orden
  -> guarda Migracion (auditoría) -> 201 con el reporte

GET  /api/migraciones          historial (sin datos personales)
GET  /api/migraciones/plantilla  JSON de ejemplo para descargar
```

### Por qué importadores propios y no los services existentes

`EstacionService.crear`, `UsuarioService.crear`, etc. están pensados para **un request**:
geocodifican adentro de la transacción, cortan con `ResponseStatusException` al primer
conflicto y loguean auditoría por fila. Para una migración necesitamos **todos** los errores
juntos y escribir miles de filas. Los importadores usan **las mismas entidades y sus métodos
de dominio** (`anclarEn`, `ocupar`, constructores) y los repositorios; las reglas de negocio
siguen en las entidades, no se duplican.

## Código

### 1. Rol y jerarquía

`Rol.java`:

```java
/** Roles del sistema. Definen que puede hacer cada usuario. */
public enum Rol {

	SUPERADMIN,
	ADMIN,
	CLIENTE;

	/**
	 * Si este rol alcanza para lo que pide `requerido`. SUPERADMIN incluye a ADMIN.
	 * Es la misma jerarquia que el RoleHierarchy de SecurityConfig, para los chequeos
	 * que se hacen a mano en los services (ej. "el propio usuario o un admin").
	 */
	public boolean incluye(Rol requerido) {
		return this == requerido || (this == SUPERADMIN && requerido == ADMIN);
	}
}
```

No hace falta migración SQL: `SincronizadorChecksDeEnums` regenera `usuario_rol_check` al
arrancar en PostgreSQL.

`SecurityConfig.java` — con este bean, `hasRole('ADMIN')` deja pasar al SUPERADMIN en todos
los controllers existentes sin tocarlos:

```java
/** SUPERADMIN puede todo lo que puede un ADMIN. Lo usan @PreAuthorize y las reglas de URL. */
@Bean
static RoleHierarchy roleHierarchy() {
	return RoleHierarchyImpl.withDefaultRolePrefix()
			.role("SUPERADMIN").implies("ADMIN")
			.build();
}
```

Chequeos manuales a actualizar (hoy comparan `!= Rol.ADMIN` y dejarían afuera al superadmin):

- `UsuarioService.obtenerPorId(UserPrincipal, Long)` → `!solicitante.getRol().incluye(Rol.ADMIN)`
- `PagoService` línea ~153 → ídem

### 2. Cerrar la escalada de privilegios

En `UsuarioService`:

```java
// crear(): un admin no puede fabricar superadmins
if (request.rol() == Rol.SUPERADMIN) {
	throw new ResponseStatusException(HttpStatus.FORBIDDEN, "el rol SUPERADMIN no se asigna desde el panel");
}

// actualizar() y desactivar(): ni asignarlo, ni sacarlo, ni dar de baja a un superadmin
if (request.rol() == Rol.SUPERADMIN || usuario.getRol() == Rol.SUPERADMIN) {
	throw new ResponseStatusException(HttpStatus.FORBIDDEN, "un SUPERADMIN no se edita desde el panel");
}
```

### 3. Seeder del SUPERADMIN

Igual que `AdminInicialSeeder`, pero **opcional**: si no hay variables, no se crea y el
módulo queda inaccesible (default seguro).

```java
@Component
public class SuperadminInicialSeeder implements CommandLineRunner {
	// ...
	public SuperadminInicialSeeder(UsuarioRepository usuarioRepository, PasswordEncoder passwordEncoder,
			@Value("${app.superadmin-inicial.email:}") String email,
			@Value("${app.superadmin-inicial.password:}") String password) { ... }

	@Override
	public void run(String... args) {
		if (email.isBlank() || usuarioRepository.existsByEmail(email)) {
			return;
		}
		usuarioRepository.save(new Usuario("Super", "Admin", email, passwordEncoder.encode(password),
				null, null, Rol.SUPERADMIN));
		log.info("usuario SUPERADMIN inicial creado");
	}
}
```

`application.properties`:

```properties
app.superadmin-inicial.email=${SUPERADMIN_EMAIL:}
app.superadmin-inicial.password=${SUPERADMIN_PASSWORD:}
```

`ValidacionSecretosConfig`: si `SUPERADMIN_EMAIL` está seteado, exigir password ≥ 16
caracteres con letras y números. Sumar ambas variables a `.env.example` y `.env.prod.example`.

### 4. DTOs del archivo

Bean Validation con `@Valid` anidado devuelve rutas como `bicicletas[12].codigo` gratis:

```java
public record ArchivoMigracion(
		@NotNull(message = "falta la version del formato") Integer version,
		@Size(max = 150) String empresa,
		@Valid List<PlanMigracion> planes,
		@Valid List<EstacionMigracion> estaciones,
		@Valid List<BicicletaMigracion> bicicletas,
		@Valid List<UsuarioMigracion> usuarios
) {
	/** Que secciones vinieron. null = no se envio; [] se reporta como advertencia. */
	public Set<ModuloMigracion> modulosPresentes() {
		Set<ModuloMigracion> presentes = EnumSet.noneOf(ModuloMigracion.class);
		if (planes != null) presentes.add(ModuloMigracion.PLANES);
		if (estaciones != null) presentes.add(ModuloMigracion.ESTACIONES);
		if (bicicletas != null) presentes.add(ModuloMigracion.BICICLETAS);
		if (usuarios != null) presentes.add(ModuloMigracion.USUARIOS);
		return presentes;
	}
}

public record BicicletaMigracion(
		@NotBlank @Size(max = 30) String codigo,
		@Size(max = 50) String estacion,   // codigo de una estacion del archivo
		Long estacionId,                   // o una estacion existente
		@Positive Integer anclaje
) {
	@AssertTrue(message = "indica 'estacion' o 'estacionId', exactamente uno")
	boolean isReferenciaValida() {
		return (estacion == null) != (estacionId == null);
	}
}
```

`PlanMigracion` repite las validaciones de `MembresiaRequest`; `UsuarioMigracion` las de
`UsuarioRequest` sin `password` y con `passwordHash`, `plan`, `planVence`:

```java
public record UsuarioMigracion(
		// ... nombre, apellido, email, dni, telefono, rol: igual que UsuarioRequest

		/** Hash que exporta la empresa. Se guarda tal cual: aca nunca llega la clave. */
		@NotBlank(message = "el passwordHash es obligatorio")
		@Size(max = 255, message = "el passwordHash no puede superar los 255 caracteres")
		String passwordHash,

		/** Pisa el algoritmoHash de la raiz del archivo para este usuario. */
		@Size(max = 30) String algoritmoHash,

		@Size(max = 100) String plan,
		LocalDate planVence
) {
	@AssertTrue(message = "si viene 'plan' tiene que venir 'planVence'")
	boolean isPlanCompleto() {
		return plan == null || planVence != null;
	}
}
```

### 5. Lector

Spring Boot 4 trae **Jackson 3** (`tools.jackson.databind`), no `com.fasterxml`.

```java
@Component
public class LectorJsonMigracion implements LectorArchivoMigracion {

	private final JsonMapper mapper;

	public LectorJsonMigracion(JsonMapper mapper) {
		// Estricto: un campo mal escrito tiene que ser un error, no un dato perdido.
		this.mapper = mapper.rebuild()
				.enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
				.build();
	}

	@Override
	public ArchivoMigracion leer(byte[] contenido) {
		try {
			return mapper.readValue(contenido, ArchivoMigracion.class);
		} catch (JacksonException e) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
					"el archivo no es un JSON valido: " + e.getOriginalMessage());
		}
	}
}
```

### 6. Importadores (Strategy)

```java
public interface ImportadorModulo {

	ModuloMigracion modulo();

	/** Orden de ejecucion: los planes antes que los usuarios que los referencian. */
	int orden();

	/** Validaciones cruzadas (duplicados en el archivo y contra la base). No escribe. */
	void validar(ArchivoMigracion archivo, ContextoMigracion contexto);

	/** Escribe. Se llama dentro de la transaccion y solo si validar() no dejo errores. */
	int importar(ArchivoMigracion archivo, ContextoMigracion contexto);
}
```

`ImportadorEstaciones` — crea la estación y **todos** sus anclajes de una:

```java
@Override
public int importar(ArchivoMigracion archivo, ContextoMigracion contexto) {
	for (EstacionMigracion e : archivo.estaciones()) {
		Estacion estacion = estacionRepository.save(new Estacion(e.nombre().trim(), e.direccion().trim(),
				contexto.latitud(e), contexto.longitud(e), e.capacidad()));

		List<Anclaje> anclajes = IntStream.rangeClosed(1, e.capacidad())
				.mapToObj(numero -> new Anclaje(estacion, numero))
				.toList();
		anclajeRepository.saveAll(anclajes);

		contexto.registrarEstacion(e.codigo(), estacion, anclajes);
	}
	return archivo.estaciones().size();
}
```

`ImportadorBicicletas` — validaciones que tiene que hacer `validar()`:

- `codigo` único dentro del archivo y `!bicicletaRepository.existsByCodigo(codigo)`.
- `estacion` existe en el archivo / `estacionId` existe y está activa en la base.
- `anclaje` entre `1..capacidad`, sin dos bicis en el mismo anclaje, y (para estaciones
  existentes) que esté `LIBRE`.
- Bicis por estación ≤ anclajes libres.

Escritura — hace falta un constructor nuevo en `Bicicleta`, porque el actual obliga a
nacer en un almacén:

```java
// Bicicleta.java
/**
 * Alta por migracion: la empresa ya tenia la bici operando en la calle, asi que
 * nace anclada y DISPONIBLE en vez de pasar por el almacen.
 */
public static Bicicleta migradaEn(String codigo, Anclaje anclaje) {
	Bicicleta bici = new Bicicleta();
	bici.codigo = codigo;
	bici.anclarEn(anclaje);
	return bici;
}
```

```java
// ImportadorBicicletas.importar
for (BicicletaMigracion b : archivo.bicicletas()) {
	Anclaje anclaje = contexto.reservarAnclaje(b);   // el pedido, o el primer LIBRE
	anclaje.ocupar();
	bicicletaRepository.save(Bicicleta.migradaEn(b.codigo().trim(), anclaje));
}
```

`ImportadorUsuarios`:

```java
// validar() ya comprobo que el algoritmo esta habilitado y que el hash tiene su formato.
// Se guarda sin re-hashear, con el prefijo que le dice al DelegatingPasswordEncoder
// que funcion usar en el login. NO usar passwordEncoder.encode(): seria el hash del hash.
String algoritmo = contexto.algoritmoHash(u);              // el del usuario, o el de la raiz
String hashGuardado = funcionesHash.paraGuardar(algoritmo, u.passwordHash());
Usuario usuario = usuarioRepository.save(new Usuario(u.nombre().trim(), u.apellido().trim(),
		u.email().trim().toLowerCase(), hashGuardado, normalizar(u.dni()), normalizar(u.telefono()),
		u.rol()));

if (u.plan() != null) {
	Membresia plan = contexto.plan(u.plan());
	suscripcionRepository.save(new SuscripcionUsuario(usuario, plan, Instant.now(),
			u.planVence().atTime(LocalTime.MAX).atZone(ZONA_AR).toInstant()));
}
```

### 7. Orquestador y transacción

La geocodificación (HTTP a Google) va **antes** de abrir la transacción: no queremos una
transacción con locks abiertos esperando a una API externa por cada estación. Por eso el
orquestador no es `@Transactional` y delega la escritura en otro bean (si fuera un método
del mismo bean, el proxy de Spring no abriría la transacción).

```java
@Service
public class MigracionService {

	public ReporteMigracion validar(MultipartFile archivo) {
		ArchivoMigracion datos = lector.leer(bytes(archivo));
		return validarInterno(datos).reporte();
	}

	public ReporteMigracion ejecutar(UserPrincipal superadmin, MultipartFile archivo) {
		byte[] contenido = bytes(archivo);
		String sha256 = sha256(contenido);
		if (migracionRepository.existsBySha256AndEstado(sha256, EstadoMigracion.EXITOSA)) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "este archivo ya se migro");
		}

		ArchivoMigracion datos = lector.leer(contenido);
		ContextoMigracion contexto = validarInterno(datos);
		if (contexto.tieneErrores()) {
			throw new MigracionInvalidaException(contexto.reporte());   // -> 422 con el reporte
		}

		contexto.geocodificarEstacionesSinCoordenadas(geocodingService);

		ReporteMigracion reporte = escritor.ejecutar(datos, contexto, importadoresPresentes(datos));
		migracionRepository.save(Migracion.exitosa(superadmin.getId(), archivo.getOriginalFilename(),
				sha256, reporte));
		log.info("auditoria: el superadmin {} ejecuto la migracion {}", superadmin.getId(), reporte.conteos());
		return reporte;
	}

	private ContextoMigracion validarInterno(ArchivoMigracion datos) {
		ContextoMigracion contexto = new ContextoMigracion();
		validator.validate(datos).forEach(contexto::agregarError);        // Bean Validation
		if (datos.modulosPresentes().isEmpty()) {
			contexto.agregarError("", "el archivo no trae ninguna seccion");
		}
		importadoresPresentes(datos).forEach(i -> i.validar(datos, contexto));
		return contexto;
	}

	private List<ImportadorModulo> importadoresPresentes(ArchivoMigracion datos) {
		Set<ModuloMigracion> presentes = datos.modulosPresentes();
		return importadores.stream()                 // Spring inyecta List<ImportadorModulo>
				.filter(i -> presentes.contains(i.modulo()))
				.sorted(Comparator.comparingInt(ImportadorModulo::orden))
				.toList();
	}
}

@Component
class EscritorMigracion {

	/** Todo o nada: si cualquier insert falla, no queda ninguna fila de esta migracion. */
	@Transactional
	public ReporteMigracion ejecutar(ArchivoMigracion datos, ContextoMigracion contexto,
			List<ImportadorModulo> importadores) {
		importadores.forEach(i -> contexto.contar(i.modulo(), i.importar(datos, contexto)));
		return contexto.reporte();
	}
}
```

Si la transacción falla igual (carrera: alguien creó la misma bici entre validar y
ejecutar), se guarda una `Migracion` con estado `FALLIDA` en un `try/catch` del orquestador,
fuera de la transacción revertida.

### 8. Controller

```java
@RestController
@RequestMapping("/api/migraciones")
@PreAuthorize("hasRole('SUPERADMIN')")
public class MigracionController {

	@PostMapping(path = "/validar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	public ReporteMigracion validar(@RequestPart("archivo") MultipartFile archivo) {
		return migracionService.validar(archivo);
	}

	@PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	@ResponseStatus(HttpStatus.CREATED)
	public ReporteMigracion ejecutar(@AuthenticationPrincipal UserPrincipal superadmin,
			@RequestPart("archivo") MultipartFile archivo) {
		return migracionService.ejecutar(superadmin, archivo);
	}

	@GetMapping
	public List<MigracionResponse> historial() { ... }

	@GetMapping("/plantilla")
	public ResponseEntity<Resource> plantilla() { ... }   // classpath:migracion/plantilla-v1.json
}
```

`GlobalExceptionHandler`: handler para `MigracionInvalidaException` → 422 con el
`ReporteMigracion` como body (el handler actual de `ResponseStatusException` solo devuelve
un mensaje).

### 9. Límites de tamaño (los tres, o el upload falla con un error confuso)

```properties
# application.properties
spring.servlet.multipart.max-file-size=10MB
spring.servlet.multipart.max-request-size=10MB
app.migracion.max-filas=5000
```

```nginx
# frontend/nginx.conf y nginx.prod.conf (el default de nginx es 1 MB -> 413)
location /api/migraciones {
	client_max_body_size 10m;
	proxy_read_timeout 300s;
	# ... mismo proxy_pass y headers que location /api/
}
```

### 10. Frontend

- `types/dto.ts`: `export type Rol = 'SUPERADMIN' | 'ADMIN' | 'CLIENTE';` + tipos
  `ReporteMigracion`, `ErrorMigracion`, `MigracionResponse`.
- `lib/roles.ts` (nuevo) — misma jerarquía que el backend:

  ```ts
  export function tieneRol(actual: Rol, requerido: Rol): boolean {
      return actual === requerido || (actual === 'SUPERADMIN' && requerido === 'ADMIN');
  }
  ```

  y `ProtectedRoute` pasa a `if (rolRequerido && !tieneRol(usuario.rol, rolRequerido))`.
  Revisar los otros chequeos `rol === 'ADMIN'` en `Nav.tsx`, `LoginPage.tsx`,
  `TicketsPage.tsx` y `UsuariosSection.tsx` (en este último, **sacar** SUPERADMIN del select).
- `api/migraciones.ts`: `validar(file)`, `ejecutar(file)`, `historial()`, `plantilla()` con
  `FormData`.
- `pages/MigracionesPage.tsx` en `/superadmin/migraciones` con
  `<ProtectedRoute rolRequerido="SUPERADMIN">`. Pantalla en tres estados:
  1. **Subir**: dropzone + link "Descargar plantilla".
  2. **Revisión** (respuesta de `validar`): chips con los módulos detectados y sus conteos,
     tabla de errores (ruta → mensaje) y advertencias. "Ejecutar migración" deshabilitado si
     hay errores; con confirmación que repite los conteos.
  3. **Resultado**: conteos de lo creado por módulo.
  Abajo, el historial.
- `Nav.tsx`: link "Migraciones" solo si `usuario.rol === 'SUPERADMIN'`.

### 11. Varias funciones hash

**Idea:** cada usuario lleva anotado con qué función se hasheó su clave, y en la config se
listan las funciones disponibles. En el login se usa la del usuario.

**Dónde se anota: como prefijo dentro de `password_hash`, no en una columna aparte.** Es
exactamente lo que hace `DelegatingPasswordEncoder` de Spring Security:

```
password_hash
───────────────────────────────────────────────────────────────
$2a$10$N9qo8uLOickgx2ZMRZoMye...          <- usuarios actuales: sin prefijo = bcrypt
{bcrypt}$2a$10$N9qo8uLOickgx2ZMRZoMye...  <- usuarios nuevos
{pbkdf2-django}pbkdf2_sha256$600000$Xy...  <- migrados de una empresa en Django
```

Por qué prefijo y no columna:

- El algoritmo y el hash **no pueden separarse**: si una columna dice `argon2` y el hash es
  BCrypt, el usuario no entra. Guardándolos juntos no hay forma de que se desincronicen
  (por ejemplo, un `UPDATE` que cambia uno y no el otro).
- No hace falta columna nueva ni migrar datos: los hashes actuales (sin prefijo) siguen
  andando con `setDefaultPasswordEncoderForMatches(bcrypt)`.
- Spring ya trae el mecanismo, incluido el **re-hasheo automático** (ver abajo).

**Por qué no un nombre camuflado tipo "genero":** el algoritmo no es secreto. Cualquiera
que tenga un volcado de la base lo reconoce por la forma del hash (`$2a$`, `$argon2id$`,
`pbkdf2_sha256$`), así que esconder el nombre de la columna no protege nada: la seguridad
viene del algoritmo, no de ocultarlo. Además, `genero` es un dato personal: en una
auditoría de Ley 25.326, o para quien mantenga el sistema, una columna con ese nombre
parece guardar el género de la persona y genera confusión o un falso positivo. Si igual se
prefiere una columna aparte, que tenga un nombre claro como `algoritmo_hash`.

**Ampliar `password_hash` antes de nada.** Hoy es `varchar(100)` (`Usuario.java:34`),
pensado para un BCrypt pelado (60). Con prefijo no entran: `{argon2}` + un Argon2id son
~105 caracteres, y `{pbkdf2-django}` + un hash de Django ~103. Pasar a `length = 255`.
`ddl-auto=update` **no agranda columnas existentes** en PostgreSQL, así que en las bases
ya creadas (docker, prod) hay que correr una vez:

```sql
alter table usuario alter column password_hash type varchar(255);
```

Es idempotente; se puede documentar en `DEPLOY.md` o ejecutarlo al arrancar con un
componente como `SincronizadorChecksDeEnums`. El perfil h2 la crea de cero y no lo necesita.

**Quién define el prefijo: el JSON, y el código lo valida.** La empresa declara en
`algoritmoHash` el id de la función (`"pbkdf2-django"`). Ese id **es** el prefijo que se va
a guardar, y tiene que corresponder a una `FuncionHash` implementada en el código, que sabe
reconocer su formato y verificar claves. Se descartó la alternativa de que la empresa nos
diga el algoritmo y nosotros escribamos el prefijo a mano en el archivo antes de importar:

| | JSON declara + código reconoce (elegida) | Prefijo a mano |
|---|---|---|
| Error de tipeo en el id | Lo frena la validación | Se guarda; esos usuarios no entran nunca |
| Hash que no es del algoritmo declarado | `reconoce()` lo rechaza antes de escribir | Pasa sin que nadie lo note |
| Algoritmo que todavía no soportamos | Error claro: "no soportado, ids válidos: ..." | Prefijo huérfano: el login da 500 |
| Datos personales | El archivo va de la empresa al sistema | Alguien del equipo abre y edita un archivo con emails y DNIs |
| Segunda empresa con el mismo algoritmo | Ya funciona | Otra vez a mano |

Si la empresa usa un algoritmo que no está implementado, la validación lo rechaza y la
migración queda frenada hasta que se suma la `FuncionHash` (un deploy). Eso es lo que
queremos: nunca se guarda un hash que el sistema no sabe verificar.

**Config:**

```properties
# Funciones que el sistema sabe verificar. Solo se migran usuarios con una de estas.
app.seguridad.hash.habilitados=bcrypt,pbkdf2-django
# Con cual se hashean las claves nuevas (registro, cambio de clave, re-hasheo).
app.seguridad.hash.default=bcrypt
```

**Código** — reemplaza al `passwordEncoder()` actual de `SecurityConfig`:

```java
/**
 * Cada hash guardado lleva adelante la funcion con la que se hizo ({bcrypt}, {pbkdf2-django}...),
 * asi conviven usuarios propios y migrados de otras empresas. Las claves nuevas siempre van
 * con app.seguridad.hash.default.
 */
@Bean
public PasswordEncoder passwordEncoder(FuncionesHash funcionesHash) {
	DelegatingPasswordEncoder encoder = new DelegatingPasswordEncoder(
			funcionesHash.porDefecto(), funcionesHash.habilitadas());
	// Los usuarios creados antes de este cambio no tienen prefijo: son todos BCrypt.
	encoder.setDefaultPasswordEncoderForMatches(new BCryptPasswordEncoder());
	return encoder;
}
```

Cada función es una clase propia (`seguridad/hash/`). Sumar una = una clase `@Component`
nueva + su id en `habilitados`; no se toca nada más:

```java
/**
 * Una funcion hash que el sistema sabe verificar. El id es lo que la empresa pone en
 * algoritmoHash y lo que queda como prefijo en password_hash: {id}hash.
 */
public interface FuncionHash {

	/** Ej. "bcrypt", "pbkdf2-django". Solo minusculas, numeros y guiones: va entre llaves. */
	String id();

	/** Si el hash tiene el formato de esta funcion. Lo usa la validacion de la migracion. */
	boolean reconoce(String hash);

	/** El que verifica la clave en el login (y hashea, si es la funcion default). */
	PasswordEncoder encoder();

	/**
	 * Lo que se guarda despues del prefijo. Por defecto el hash tal cual; las funciones
	 * debiles lo envuelven en BCrypt para no dejar un MD5 expuesto en la base.
	 */
	default String paraGuardar(String hashImportado) {
		return hashImportado;
	}
}
```

```java
@Component
class FuncionBcrypt implements FuncionHash {

	private static final Pattern FORMATO = Pattern.compile("^\\$2[aby]\\$(0[4-9]|[12]\\d|3[01])\\$[./A-Za-z0-9]{53}$");
	private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

	public String id() { return "bcrypt"; }
	public boolean reconoce(String hash) { return FORMATO.matcher(hash).matches(); }
	public PasswordEncoder encoder() { return encoder; }
}

@Component
class FuncionPbkdf2Django implements FuncionHash {

	/** pbkdf2_sha256$<iteraciones>$<salt>$<hash base64 de 32 bytes> */
	private static final Pattern FORMATO = Pattern.compile("^pbkdf2_sha256\\$\\d+\\$[^$]+\\$[A-Za-z0-9+/]{43}=$");

	public String id() { return "pbkdf2-django"; }
	public boolean reconoce(String hash) { return FORMATO.matcher(hash).matches(); }
	public PasswordEncoder encoder() { return new DjangoPbkdf2PasswordEncoder(); }  // solo matches()
}
```

```java
/** Las funciones hash habilitadas por config. Arma el DelegatingPasswordEncoder y valida imports. */
@Component
public class FuncionesHash {

	private final Map<String, FuncionHash> habilitadas;
	private final String porDefecto;

	public FuncionesHash(List<FuncionHash> implementadas,
			@Value("${app.seguridad.hash.habilitados}") List<String> habilitados,
			@Value("${app.seguridad.hash.default}") String porDefecto) {
		Map<String, FuncionHash> porId = implementadas.stream()
				.collect(Collectors.toMap(FuncionHash::id, f -> f));
		// Un typo en la config tiene que frenar el arranque, no aparecer en el primer login.
		for (String id : habilitados) {
			if (!porId.containsKey(id)) {
				throw new IllegalStateException("app.seguridad.hash.habilitados: no hay una FuncionHash con id '"
						+ id + "'. Implementadas: " + porId.keySet());
			}
		}
		if (!habilitados.contains(porDefecto)) {
			throw new IllegalStateException("app.seguridad.hash.default tiene que estar en los habilitados");
		}
		this.habilitadas = habilitados.stream().collect(Collectors.toMap(id -> id, porId::get));
		this.porDefecto = porDefecto;
	}

	/** Validacion de un usuario del archivo. Devuelve el error, o vacio si esta bien. */
	public Optional<String> validarImportado(String id, String hash) {
		FuncionHash funcion = habilitadas.get(id);
		if (funcion == null) {
			return Optional.of("algoritmoHash '" + id + "' no soportado. Validos: " + habilitadas.keySet());
		}
		if (!funcion.reconoce(hash)) {
			return Optional.of("el passwordHash no tiene el formato de " + id);
		}
		return Optional.empty();
	}

	/** Lo que se guarda en password_hash para un hash importado ya validado. */
	public String paraGuardar(String id, String hash) {
		return "{" + id + "}" + habilitadas.get(id).paraGuardar(hash);
	}

	Map<String, PasswordEncoder> encoders() {
		return habilitadas.entrySet().stream()
				.collect(Collectors.toMap(Map.Entry::getKey, e -> e.getValue().encoder()));
	}
	// ...
}
```

El `ImportadorUsuarios.validar()` llama a `validarImportado(...)` por cada usuario y
registra el error en `usuarios[i].passwordHash`; `importar()` usa `paraGuardar(...)`.
`ApplicationRunner` no hace falta: `FuncionesHash` falla en el arranque si la config está mal.

**Re-hasheo automático en el login.** Spring lo hace solo si `UserDetailsServiceImpl`
implementa `UserDetailsPasswordService`: cuando un usuario migrado entra con su clave
correcta, `DaoAuthenticationProvider` ve que su hash no es de la función default y llama a
`updatePassword` con la clave rehasheada en BCrypt. Con el tiempo, los hashes heredados
desaparecen solos y se puede deshabilitar la función vieja.

```java
@Override
@Transactional
public UserDetails updatePassword(UserDetails user, String nuevoHash) {
	Usuario usuario = usuarioRepository.findByEmail(user.getUsername()).orElseThrow();
	usuario.reemplazarPasswordHash(nuevoHash);   // metodo nuevo en Usuario
	return UserPrincipal.desde(usuario);
}
```

**Qué pedirle a la empresa para sumar su función.** El nombre ("usamos PBKDF2") **no
alcanza**: cada framework guarda el mismo algoritmo en un formato distinto. Django escribe
`pbkdf2_sha256$600000$<salt>$<hash en base64>`, y el `Pbkdf2PasswordEncoder` de Spring
espera salt y hash pegados en hex, así que no lo lee. Lo que hay que pedir:

1. Framework/librería y versión (Django 4.2, Laravel 10, ASP.NET Identity v3...).
2. Parámetros si no vienen en el hash (iteraciones, largo del salt, pepper si hay).
3. **Dos o tres hashes de ejemplo con su clave en claro**, de cuentas de prueba. Son la base
   del test del encoder nuevo.

Con eso se escribe la `FuncionHash`: el `reconoce()` con el formato exacto, y un
`PasswordEncoder` adaptador que solo necesita `matches()`. Su `encode()` puede tirar
`UnsupportedOperationException`: nunca se hashea nada nuevo con funciones heredadas, porque
las nuevas van siempre con la default. Los hashes de ejemplo van a un test de la clase
(`matches("clave-de-ejemplo", hash)` → `true`, con otra clave → `false`).

Pasos para sumar una función cuando una empresa la pide:

1. Pedir lo de arriba.
2. Crear `Funcion<Nombre>` + su encoder + test con los hashes de ejemplo.
3. Agregar el id a `app.seguridad.hash.habilitados` y deployar.
4. Pasarle a la empresa el id para su `algoritmoHash`.

**Funciones débiles (MD5, SHA-1, SHA-256 sin salt).** Se pueden aceptar para no dejar a
nadie afuera, pero un volcado de esos hashes se rompe en minutos. Su `FuncionHash`
sobreescribe `paraGuardar()` para **envolver** el hash: se guarda
`{md5-envuelto}bcrypt(md5_heredado)`, y su encoder verifica
`bcrypt.matches(md5(clave), guardado)`. Así la base nunca tiene un MD5 expuesto, ni
siquiera de usuarios que todavía no volvieron a entrar. Ojo: envolver cuesta un BCrypt por
usuario (~80 ms), así que una migración grande con MD5 tarda minutos.

## Etapas

1. **Rol SUPERADMIN** — enum, `RoleHierarchy`, `Rol.incluye`, cierre de escalada en
   `UsuarioService`, seeder, variables de entorno, frontend `tieneRol`. Se puede mergear sola.
2. **Esqueleto del módulo** — DTOs, lector JSON, `POST /validar` con Bean Validation y
   detección de módulos. Sin escritura.
3. **Importadores** uno por uno, con su `validar` + `importar` y test: planes → estaciones
   → bicicletas → usuarios.
4. **Ejecutar + auditoría** — `EscritorMigracion`, `Migracion`, SHA-256, 422, límites de
   tamaño.
5. **Funciones hash** — `FuncionesHash`, `DelegatingPasswordEncoder`, re-hasheo en el
   login. Al principio solo con `bcrypt` habilitado; cada función nueva se suma cuando una
   empresa la pide, con los hashes de ejemplo como test.
6. **Frontend** — página, API, nav.
7. **Plantilla + documentación** — `plantilla-v1.json`, sección en `MODULOS.md`.

## Cómo verificar

- Tests de integración (perfil h2, MockMvc multipart):
  - CLIENTE → 403, ADMIN → 403, SUPERADMIN → 200 en `/validar`.
  - SUPERADMIN entra a `GET /api/estaciones` admin-only (jerarquía funciona).
  - ADMIN intenta `POST /api/usuarios` con `rol: SUPERADMIN` → 403.
  - Archivo solo con `usuarios` → `modulos: [USUARIOS]`, nada más creado.
  - Archivo completo → conteos correctos; las bicis tienen `anclaje != null`,
    `almacen == null`, `estado == DISPONIBLE`, y su anclaje está `OCUPADO`.
  - **Rollback**: archivo válido cuyo último usuario choca contra un email insertado
    entre validar y ejecutar → 0 estaciones, 0 bicis, 0 planes nuevos.
  - Mismo archivo dos veces → 409.
  - `"capacidd": 10` → error de campo desconocido.
  - Usuario sin `passwordHash`, o con `"passwordHash": "1234"` → error en
    `usuarios[i].passwordHash`.
  - `"algoritmoHash": "md5"` sin estar en `habilitados` → error.
  - Usuario migrado con el hash de `"clave-prueba-1"` → `POST /api/auth/login` con esa
    clave devuelve tokens (prueba que el hash se guardó sin re-hashear).
  - Después de ese login, su `password_hash` empieza con `{bcrypt}` (re-hasheo).
  - Un usuario creado **antes** del cambio (hash sin prefijo) sigue entrando.
  - `app.seguridad.hash.habilitados=bcrypt,inventada` → la app no arranca.
- Manual: subir `plantilla-v1.json`, ver las estaciones en el mapa y desbloquear una bici
  migrada con el flujo normal (`POST /api/viajes/iniciar`).

## Trampas conocidas

- **No pasar el hash por `passwordEncoder.encode()`**: quedaría guardado el hash del hash y
  ningún usuario migrado podría entrar. El test de login del punto anterior lo detecta.
- **Hashes de PHP (`$2y$`)**: `BCryptPasswordEncoder` los acepta desde Spring Security 5.2,
  pero conviene un test con uno real porque es lo que exportan muchos sistemas en Laravel.
- **`password_hash` es `varchar(100)`**: con prefijo, los hashes de Argon2 o Django no
  entran y el INSERT falla adentro de la transacción (toda la migración se revierte). Ver
  punto 11: hay que ampliarla a mano en las bases que ya existen.
- **`Argon2PasswordEncoder` necesita BouncyCastle** (`org.bouncycastle:bcprov-jdk18on`):
  sin esa dependencia en el `pom.xml`, falla en runtime y no al compilar.
- **No sacar una función de `habilitados` mientras queden hashes con ese prefijo**: esos
  usuarios no podrían entrar más. Antes, contar `password_hash like '{id}%'`.
- **`DelegatingPasswordEncoder` con un prefijo desconocido tira excepción** en vez de
  devolver `false`: el login daría 500 en lugar de 401. La validación de la migración evita
  que se guarde uno, pero conviene un test.
- **`GenerationType.IDENTITY` desactiva el batch de JDBC** en Hibernate: cada `save` es un
  INSERT. Para volúmenes de miles va bien; si molesta, `flush()` + `clear()` cada 500 filas
  para que el contexto de persistencia no crezca.
- **No geocodificar dentro de la transacción** (ver punto 7).
- **`@Transactional` en un método llamado desde el mismo bean no abre transacción**: por eso
  existe `EscritorMigracion` aparte.
- **Jackson 3**: los imports son `tools.jackson.*`, no `com.fasterxml.jackson.*`.
- **Nunca loguear** el contenido del archivo, emails, DNIs ni los hashes (en los errores de
  validación tampoco: el reporte dice la ruta, no el valor). En logs solo ids y conteos,
  como hace `UsuarioService`.
- El check de rol en PostgreSQL lo regenera `SincronizadorChecksDeEnums`; en una base vieja
  sin ese componente el INSERT del SUPERADMIN fallaría.

## Más adelante (fuera de v1)

- Lector **ZIP con CSVs** (`estaciones.csv`, `bicicletas.csv`, ...) detrás de la misma interfaz.
- Persistir `codigoExterno` en `Estacion` para que una segunda migración pueda referenciar
  estaciones migradas por su código de origen y no por id.
- **Deshacer una migración**: marcar las filas con `migracion_id` y permitir revertir mientras
  no tengan viajes.
- Métrica en el panel: cuántos usuarios quedan por función hash, para saber cuándo se
  puede deshabilitar una.
