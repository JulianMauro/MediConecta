-- ============================================================================
-- Borra los datos de demostracion creados por docker/datos-reportes.sql.
-- Solo toca lo marcado como demo (usuarios @peoplebikes.demo, planes "Pase ...",
-- y los registros de "usuarios en viaje" generados hora en punto exacta). Los viajes,
-- pagos y bicis reales no se tocan.
--
--   docker exec -i mediconecta-postgres psql -U mediconecta -d mediconecta_db < docker/datos-reportes-borrar.sql
-- ============================================================================

BEGIN;

CREATE TEMP TABLE demo_usuarios AS SELECT id FROM usuario WHERE email LIKE '%@peoplebikes.demo';

DELETE FROM accion_soporte WHERE usuario_id IN (SELECT id FROM demo_usuarios) OR admin_id IN (SELECT id FROM demo_usuarios);
DELETE FROM notificacion WHERE usuario_id IN (SELECT id FROM demo_usuarios);
DELETE FROM strike WHERE usuario_id IN (SELECT id FROM demo_usuarios);
DELETE FROM bloqueo_cuenta WHERE usuario_id IN (SELECT id FROM demo_usuarios);
DELETE FROM ticket WHERE usuario_id IN (SELECT id FROM demo_usuarios) OR admin_id IN (SELECT id FROM demo_usuarios);
DELETE FROM pago WHERE usuario_id IN (SELECT id FROM demo_usuarios);
DELETE FROM viaje WHERE usuario_id IN (SELECT id FROM demo_usuarios);
DELETE FROM suscripcion_usuario WHERE usuario_id IN (SELECT id FROM demo_usuarios);
DELETE FROM movimiento_bici_item WHERE movimiento_id IN
	(SELECT id FROM movimiento_bicis WHERE admin_id IN (SELECT id FROM demo_usuarios));
DELETE FROM movimiento_bicis WHERE admin_id IN (SELECT id FROM demo_usuarios);
DELETE FROM historial_precio_membresia WHERE membresia_id IN
	(SELECT id FROM membresia WHERE nombre IN ('Pase Diario', 'Pase Semanal', 'Pase Mensual'));
DELETE FROM membresia WHERE nombre IN ('Pase Diario', 'Pase Semanal', 'Pase Mensual');
DELETE FROM usuario WHERE id IN (SELECT id FROM demo_usuarios);
-- Los de la app real se guardan con fracciones de segundo; los demo, en la hora exacta.
DELETE FROM registro_usuarios_activos
	WHERE extract(microseconds FROM "timestamp") = 0 AND extract(second FROM "timestamp") = 0;

COMMIT;
