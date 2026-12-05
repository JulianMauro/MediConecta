# Componentes stateful y stateless

**Stateful:** guarda datos en memoria entre un pedido y otro. **Stateless:** cada pedido trae todo lo que necesita.

## Stateful: `UsuariosActivosService`

Cuenta cuántas personas están andando en bici en este momento.

- **Qué recuerda:** un contador en memoria, que sube al sacar una bici y baja al devolverla.
- **Por qué en memoria:** es un dato del instante que se consulta todo el tiempo. Contar en la base en cada consulta sería más lento.
- **Quién maneja su ciclo de vida:** Spring. Crea una sola instancia y, antes de usarla, llama a `inicializar()` (`@PostConstruct`), que la carga con los viajes en curso. Por eso reiniciar la app no la deja en cero.
- **Costo:** con dos instancias del backend, cada una tendría su propio contador. Para escalar habría que llevarlo a un lugar compartido.

## Stateless: `TicketService`

- **Qué recuerda:** nada. Quién es el usuario llega en el token de cada pedido, y los tickets están en la base.
- **Por qué:** cualquier instancia puede atender cualquier pedido, y si una se cae no se pierde nada.

Casi todos los servicios del sistema son stateless, y la sesión también: se usa JWT, sin sesión en el servidor.
