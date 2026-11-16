-- ============================================================================
-- Datos de demostracion para el panel de reportes.
--
-- Genera ~60 dias de actividad sobre las estaciones y bicicletas que YA existen:
-- clientes nuevos, planes y pagos, viajes con horas pico (mañana y tarde de dias
-- de semana, fines de semana mas tranquilos), excesos de tiempo con sus strikes y
-- cobros, tickets de soporte, traslados de bicis y la serie de "usuarios en viaje".
--
-- Es reproducible (setseed) y NO toca nada de lo que ya hay: todo lo que crea queda
-- marcado como demo (usuarios @peoplebikes.demo, planes "Pase ..."). Si ya hay datos
-- demo, no carga nada. Para rehacerlos: docker/datos-reportes-borrar.sql.
--
-- Uso (con el stack de docker levantado):
--   docker exec -i mediconecta-postgres psql -U mediconecta -d mediconecta_db < docker/datos-reportes.sql
--
-- Los clientes demo no tienen contraseña conocida: no se puede iniciar sesion con ellos.
-- ============================================================================

SET client_encoding = 'UTF8';

-- Elige un indice (1..n) con probabilidad proporcional a los pesos.
CREATE FUNCTION pg_temp.elegir(w numeric[]) RETURNS int AS $$
DECLARE
	r numeric := random() * (SELECT sum(x) FROM unnest(w) x);
	acc numeric := 0;
	i int;
BEGIN
	FOR i IN 1..array_length(w, 1) LOOP
		acc := acc + w[i];
		IF r < acc THEN
			RETURN i;
		END IF;
	END LOOP;
	RETURN array_length(w, 1);
END
$$ LANGUAGE plpgsql;

DO $demo$
DECLARE
	v_ahora timestamptz := now();
	v_tz text := 'America/Argentina/Buenos_Aires';
	v_dias int := 60;
	v_hash text := '$2a$10$' || repeat('x', 53);   -- hash con formato valido que nadie puede adivinar
	v_cambio timestamptz := now() - interval '20 days';  -- cuando subio el precio del plan mensual

	-- planes (indices 1 diario, 2 semanal, 3 mensual)
	v_plan_id bigint[] := ARRAY[0, 0, 0]::bigint[];
	v_tmp bigint;
	v_plan_dias int[] := ARRAY[1, 7, 30];
	v_plan_perm int[] := ARRAY[45, 60, 90];
	v_plan_precio numeric[] := ARRAY[1500, 6500, 18000];
	v_plan_extra numeric[] := ARRAY[40, 35, 30];
	v_plan_vpd int[] := ARRAY[4, 6, 10];

	-- estaciones y bicis que ya existen
	v_est bigint[];
	v_abase bigint[] := ARRAY[]::bigint[];
	v_acnt int[] := ARRAY[]::int[];
	v_bicis bigint[];

	nombres text[] := ARRAY['Lucía','Martín','Camila','Joaquín','Valentina','Tomás','Sofía','Mateo','Julieta','Nicolás',
		'Florencia','Santiago','Agustina','Facundo','Micaela','Lautaro','Romina','Ignacio','Carolina','Federico',
		'Paula','Sebastián','Daniela','Gonzalo','Milagros','Emiliano','Rocío','Bruno','Natalia','Franco',
		'Antonella','Ezequiel','Belén','Maximiliano','Candela','Leandro'];
	apellidos text[] := ARRAY['Gómez','Fernández','López','Díaz','Martínez','Pérez','Romero','Sosa','Álvarez','Torres',
		'Ruiz','Ramírez','Flores','Benítez','Acosta','Medina','Herrera','Suárez','Aguirre','Giménez',
		'Castro','Molina','Silva','Rojas','Ortiz','Núñez','Luna','Cabrera','Ríos','Ferreyra',
		'Peralta','Vega','Navarro','Campos','Moreno','Domínguez'];

	v_soporte1 bigint;
	v_soporte2 bigint;
	v_logistica bigint;
	v_clientes bigint[] := ARRAY[]::bigint[];

	-- por usuario / suscripcion / dia / viaje
	i int; u_id bigint; u_perfil text; u_alta timestamptz; u_pexc numeric;
	v_t timestamptz; v_fin timestamptz; v_plan int; r numeric; v_estado text; v_sid bigint;
	v_precio numeric; v_extra numeric; v_gap numeric;
	v_dia timestamp; v_primer_dia timestamp; dow int; n int; k int; hora numeric;
	v_ini timestamptz; v_fin_viaje timestamptz; v_prev_fin timestamptz;
	dur_seg int; dur_min int; v_excedio boolean; v_condonado boolean;
	v_manana boolean; v_fin_semana boolean; i_o int; i_d int; v_vid bigint; v_pid bigint;
	v_bici bigint; v_monto numeric; v_estado_pago text; v_estado_strike text;
	v_seq int := 0;
	rec record;
	c int;
	v_cat text; v_mot text; v_tid bigint; v_creado timestamptz; v_toma timestamptz; v_cierre timestamptz;
	v_admin bigint; v_viaje bigint; v_origen int; v_destino int; v_mov bigint; m int;
BEGIN
	IF EXISTS (SELECT 1 FROM usuario WHERE email LIKE '%@peoplebikes.demo') THEN
		RAISE NOTICE 'Ya hay datos de demostracion: no se carga nada. Para rehacerlos, corre primero docker/datos-reportes-borrar.sql';
		RETURN;
	END IF;

	SELECT array_agg(id ORDER BY id) INTO v_est FROM (SELECT id FROM estacion WHERE activa ORDER BY id LIMIT 4) e;
	IF v_est IS NULL OR array_length(v_est, 1) < 4 THEN
		RAISE EXCEPTION 'Hacen falta al menos 4 estaciones activas (corre docker/datos-clase.mjs primero)';
	END IF;
	FOR i IN 1..4 LOOP
		v_abase := v_abase || (SELECT min(id) FROM anclaje WHERE estacion_id = v_est[i]);
		v_acnt := v_acnt || (SELECT count(*)::int FROM anclaje WHERE estacion_id = v_est[i]);
	END LOOP;

	-- Bicis en uso: BICI-008, -012 y -017 nunca salen (para que "sin viajes" muestre algo),
	-- BICI-020 casi no sale, y las cinco primeras son las favoritas (aparecen dos veces).
	SELECT array_agg(id) INTO v_bicis FROM (
		SELECT id FROM bicicleta WHERE codigo NOT IN ('BICI-008', 'BICI-012', 'BICI-017')
		UNION ALL
		SELECT id FROM bicicleta WHERE codigo IN ('BICI-001', 'BICI-002', 'BICI-003', 'BICI-004', 'BICI-005')
		UNION ALL
		SELECT id FROM bicicleta WHERE codigo IN ('BICI-006', 'BICI-011', 'BICI-014')
	) b;
	SELECT array_remove(v_bicis, id) INTO v_bicis FROM bicicleta WHERE codigo = 'BICI-020';
	v_bicis := v_bicis || (SELECT id FROM bicicleta WHERE codigo = 'BICI-020');

	PERFORM setseed(0.37);

	-- ------------------------------------------------------------------ personal demo
	INSERT INTO usuario (activo, apellido, email, fecha_creacion, nombre, password_hash, rol, es_prueba)
	VALUES (true, 'Soporte', 'demo.soporte1@peoplebikes.demo', v_ahora - interval '70 days', 'Valeria', v_hash, 'ADMIN', false)
	RETURNING id INTO v_soporte1;
	INSERT INTO usuario (activo, apellido, email, fecha_creacion, nombre, password_hash, rol, es_prueba)
	VALUES (true, 'Soporte', 'demo.soporte2@peoplebikes.demo', v_ahora - interval '70 days', 'Hernán', v_hash, 'ADMIN', false)
	RETURNING id INTO v_soporte2;
	INSERT INTO usuario (activo, apellido, email, fecha_creacion, nombre, password_hash, rol, es_prueba)
	VALUES (true, 'Logística', 'demo.logistica@peoplebikes.demo', v_ahora - interval '70 days', 'Marcos', v_hash, 'OPERADOR', false)
	RETURNING id INTO v_logistica;

	-- ------------------------------------------------------------------ planes
	INSERT INTO membresia (activa, nombre, precio, tarifa_minuto_extra, tiempo_espera_minutos, tiempo_permitido_minutos,
		tipo, viajes_por_dia, promocional, descripcion)
	VALUES (true, 'Pase Diario', 1500, 40, 0, 45, 'INDIVIDUAL', 4, false, 'Todo el día, para salir de paso.')
	RETURNING id INTO v_tmp;
	v_plan_id[1] := v_tmp;
	INSERT INTO membresia (activa, nombre, precio, tarifa_minuto_extra, tiempo_espera_minutos, tiempo_permitido_minutos,
		tipo, viajes_por_dia, promocional, descripcion)
	VALUES (true, 'Pase Semanal', 6500, 35, 5, 60, 'SEMANAL', 6, false, 'Siete días, ideal si vas y volvés del trabajo.')
	RETURNING id INTO v_tmp;
	v_plan_id[2] := v_tmp;
	INSERT INTO membresia (activa, nombre, precio, tarifa_minuto_extra, tiempo_espera_minutos, tiempo_permitido_minutos,
		tipo, viajes_por_dia, promocional, descripcion)
	VALUES (true, 'Pase Mensual', 18000, 30, 0, 90, 'MENSUAL', 10, false, 'El mejor precio por viaje: 30 días sin pensar.')
	RETURNING id INTO v_tmp;
	v_plan_id[3] := v_tmp;

	INSERT INTO historial_precio_membresia (admin_email, fecha, precio_anterior, precio_nuevo, tarifa_anterior, tarifa_nueva, membresia_id)
	VALUES ('admin@mediconecta.com', v_ahora - interval '62 days', NULL, 1500, NULL, 40, v_plan_id[1]),
	       ('admin@mediconecta.com', v_ahora - interval '62 days', NULL, 6500, NULL, 35, v_plan_id[2]),
	       ('admin@mediconecta.com', v_ahora - interval '62 days', NULL, 16000, NULL, 25, v_plan_id[3]),
	       ('admin@mediconecta.com', v_cambio, 16000, 18000, 25, 30, v_plan_id[3]);

	-- ------------------------------------------------------------------ clientes, suscripciones, pagos y viajes
	FOR i IN 1..36 LOOP
		-- Los primeros se anotaron hace dos meses y los ultimos esta semana: el crecimiento se ve en el reporte.
		u_alta := v_ahora - make_interval(days => 0, hours => (59 * 24 * (1 - power((i - 1) / 35.0, 0.8)))::int
			+ (random() * 10)::int);
		u_perfil := CASE i % 4 WHEN 0 THEN 'commuter' WHEN 1 THEN 'commuter' WHEN 2 THEN 'casual' ELSE 'finde' END;
		u_pexc := CASE WHEN i IN (6, 21) THEN 0.40 ELSE 0.05 END;   -- dos clientes que siempre se pasan del tiempo

		INSERT INTO usuario (activo, apellido, dni, email, fecha_creacion, nombre, password_hash, rol, telefono, es_prueba)
		VALUES (true, apellidos[((i * 7) % 36) + 1], (30000000 + i * 137)::text,
			translate(lower(nombres[i]), 'áéíóúñ', 'aeioun') || '.' || translate(lower(apellidos[((i * 7) % 36) + 1]), 'áéíóúñ', 'aeioun')
				|| '@peoplebikes.demo',
			u_alta, nombres[i], v_hash, 'CLIENTE', '11-5' || lpad((1000000 + i * 3571)::text, 7, '0'), false)
		RETURNING id INTO u_id;
		v_clientes := v_clientes || u_id;

		-- Compra el primer plan unos minutos despues de anotarse.
		v_t := u_alta + make_interval(mins => 5 + (random() * 85)::int);

		WHILE v_t < v_ahora - interval '1 hour' LOOP
			r := random();
			v_plan := CASE u_perfil
				WHEN 'commuter' THEN (CASE WHEN r < 0.15 THEN 1 WHEN r < 0.5 THEN 2 ELSE 3 END)
				WHEN 'casual' THEN (CASE WHEN r < 0.6 THEN 1 WHEN r < 0.9 THEN 2 ELSE 3 END)
				ELSE (CASE WHEN r < 0.5 THEN 1 WHEN r < 0.85 THEN 2 ELSE 3 END) END;
			v_precio := CASE WHEN v_plan = 3 AND v_t < v_cambio THEN 16000 ELSE v_plan_precio[v_plan] END;
			v_extra := CASE WHEN v_plan = 3 AND v_t < v_cambio THEN 25 ELSE v_plan_extra[v_plan] END;
			v_fin := v_t + make_interval(days => v_plan_dias[v_plan]);
			v_seq := v_seq + 1;

			-- A veces la tarjeta se rechaza y reintenta.
			IF random() < 0.12 THEN
				INSERT INTO pago (concepto, estado, fecha_creacion, fecha_resolucion, monto, usuario_id, membresia_id, referencia_externa)
				VALUES ('MEMBRESIA', 'RECHAZADO', v_t - interval '6 minutes', v_t - interval '5 minutes', v_precio, u_id,
					v_plan_id[v_plan], 'DEMO-RECH-' || v_seq);
			END IF;

			v_estado := CASE WHEN random() < 0.04 THEN 'CANCELADA' WHEN v_fin < v_ahora THEN 'VENCIDA' ELSE 'ACTIVA' END;
			INSERT INTO suscripcion_usuario (estado, fecha_fin, fecha_inicio, membresia_id, usuario_id, aviso_vencimiento_enviado)
			VALUES (v_estado, v_fin, v_t, v_plan_id[v_plan], u_id, v_estado = 'VENCIDA')
			RETURNING id INTO v_sid;

			v_estado_pago := 'PAGADO';
			IF v_plan > 1 AND v_fin < v_ahora - interval '2 days' AND random() < 0.04 THEN
				v_estado_pago := 'REEMBOLSADO';
			END IF;
			INSERT INTO pago (concepto, estado, fecha_creacion, fecha_resolucion, monto, referencia_pasarela, usuario_id,
				membresia_id, referencia_externa, suscripcion_id, fecha_reembolso, motivo_reembolso)
			VALUES ('MEMBRESIA', v_estado_pago, v_t - interval '90 seconds', v_t, v_precio, 'DEMO-' || (4000000 + v_seq),
				u_id, v_plan_id[v_plan], 'DEMO-PB-' || v_seq, v_sid,
				CASE WHEN v_estado_pago = 'REEMBOLSADO' THEN v_t + interval '1 day' END,
				CASE WHEN v_estado_pago = 'REEMBOLSADO' THEN 'El cliente se mudó y no iba a usar el plan' END);

			-- ---------------------------------------------------------- viajes de esta suscripcion
			v_primer_dia := date_trunc('day', v_t AT TIME ZONE v_tz);
			v_dia := v_primer_dia;
			WHILE v_dia < (LEAST(v_fin, v_ahora) AT TIME ZONE v_tz) LOOP
				dow := extract(isodow FROM v_dia)::int;
				n := CASE u_perfil
					WHEN 'commuter' THEN (CASE WHEN dow <= 5
						THEN (CASE WHEN random() < 0.85 THEN 2 + (random() < 0.2)::int ELSE 0 END)
						ELSE (CASE WHEN random() < 0.15 THEN 1 ELSE 0 END) END)
					WHEN 'casual' THEN (CASE WHEN random() < 0.35 THEN 1 + (random() < 0.3)::int ELSE 0 END)
					ELSE (CASE WHEN dow >= 6
						THEN (CASE WHEN random() < 0.8 THEN 1 + (random() < 0.5)::int ELSE 0 END)
						ELSE (CASE WHEN random() < 0.1 THEN 1 ELSE 0 END) END) END;
				IF v_plan = 1 AND v_dia = v_primer_dia THEN
					n := GREATEST(n, 1);   -- el pase diario se compra para usarlo hoy
				END IF;
				n := LEAST(n, v_plan_vpd[v_plan]);
				v_prev_fin := '-infinity';

				FOR k IN 1..n LOOP
					hora := CASE
						WHEN u_perfil = 'commuter' AND dow <= 5 THEN
							CASE k WHEN 1 THEN 7.5 + random() * 2 WHEN 2 THEN 17.5 + random() * 2.5 ELSE 12.5 + random() * 2 END
						ELSE 10 + random() * 8 END;
					v_ini := (v_dia + make_interval(secs => (hora * 3600)::int)) AT TIME ZONE v_tz;
					IF v_ini < v_t THEN
						v_ini := v_t + make_interval(mins => 5 + (random() * 180)::int);
					END IF;
					IF v_ini < v_prev_fin + interval '15 minutes' THEN
						v_ini := v_prev_fin + make_interval(mins => 15 + (random() * 60)::int);
					END IF;

					-- Duracion: la mayoria entre 10 y 35 min; algunos se pasan del tiempo del plan.
					dur_seg := ((7 + power(random(), 2) * 38 + random() * 8) * 60 + random() * 59)::int;
					IF random() < u_pexc THEN
						dur_seg := ((v_plan_perm[v_plan] + 3 + (random() * 30)::int) * 60 + random() * 59)::int;
					END IF;
					v_fin_viaje := v_ini + make_interval(secs => dur_seg);

					IF v_ini >= v_fin OR v_fin_viaje >= v_ahora - interval '5 minutes' THEN
						CONTINUE;
					END IF;
					v_prev_fin := v_fin_viaje;

					dur_min := dur_seg / 60;
					v_excedio := dur_min > v_plan_perm[v_plan];
					v_condonado := v_excedio AND random() < 0.08;

					-- Quien sale de donde: de mañana se va hacia UADE, de tarde se vuelve.
					v_manana := extract(hour FROM v_ini AT TIME ZONE v_tz) < 12;
					v_fin_semana := dow >= 6;
					IF u_perfil = 'commuter' AND NOT v_fin_semana AND k = 1 THEN
						i_o := pg_temp.elegir(ARRAY[10, 30, 20, 40]);
						i_d := pg_temp.elegir(ARRAY[55, 20, 15, 10]);
					ELSIF u_perfil = 'commuter' AND NOT v_fin_semana AND k = 2 THEN
						i_o := pg_temp.elegir(ARRAY[45, 20, 20, 15]);
						i_d := pg_temp.elegir(ARRAY[10, 30, 20, 40]);
					ELSE
						i_o := pg_temp.elegir(ARRAY[20, 20, 30, 30]);
						i_d := pg_temp.elegir(ARRAY[20, 20, 30, 30]);
					END IF;
					IF i_d = i_o AND random() < 0.8 THEN
						i_d := (i_o % 4) + 1;
					END IF;
					v_bici := v_bicis[1 + (random() * (array_length(v_bicis, 1) - 1))::int];

					INSERT INTO viaje (excedio_tiempo, exceso_condonado, fecha_fin, fecha_inicio, anclaje_destino_id,
						anclaje_origen_id, bicicleta_id, membresia_id, suscripcion_id, usuario_id)
					VALUES (v_excedio, v_condonado, v_fin_viaje, v_ini,
						v_abase[i_d] + (random() * (v_acnt[i_d] - 1))::int,
						v_abase[i_o] + (random() * (v_acnt[i_o] - 1))::int,
						v_bici, v_plan_id[v_plan], v_sid, u_id)
					RETURNING id INTO v_vid;

					-- Se paso del tiempo y no se lo perdonaron: strike y cobro del tiempo extra.
					IF v_excedio AND NOT v_condonado THEN
						v_monto := (dur_min - v_plan_perm[v_plan]) * v_extra;
						r := random();
						v_estado_pago := CASE WHEN r < 0.55 THEN 'PAGADO' WHEN r < 0.80 THEN 'PENDIENTE'
							WHEN r < 0.92 THEN 'ANULADO' ELSE 'RECHAZADO' END;
						v_estado_strike := CASE v_estado_pago WHEN 'PAGADO' THEN 'SALDADO' WHEN 'ANULADO' THEN 'ANULADO' ELSE 'ACTIVO' END;
						INSERT INTO pago (concepto, estado, fecha_creacion, fecha_resolucion, monto, referencia_pasarela,
							usuario_id, viaje_id, membresia_id, referencia_externa)
						VALUES ('TIEMPO_EXTRA', v_estado_pago, v_fin_viaje,
							CASE WHEN v_estado_pago = 'PENDIENTE' THEN NULL
								ELSE v_fin_viaje + make_interval(mins => 1 + (random() * 300)::int) END,
							v_monto, CASE WHEN v_estado_pago = 'PAGADO' THEN 'DEMO-' || (5000000 + v_vid) END,
							u_id, v_vid, v_plan_id[v_plan], 'DEMO-TE-' || v_vid)
						RETURNING id INTO v_pid;
						INSERT INTO strike (estado, fecha_generacion, pago_id, usuario_id, viaje_id)
						VALUES (v_estado_strike, v_fin_viaje + interval '1 minute', v_pid, u_id, v_vid);
						INSERT INTO notificacion (fecha_envio, leida, mensaje, tipo, usuario_id, viaje_id)
						VALUES (v_fin_viaje + interval '1 minute', random() < 0.7,
							'Te pasaste ' || (dur_min - v_plan_perm[v_plan]) || ' minutos del tiempo de tu plan: se generó un cobro de $' || v_monto || '.',
							'TIEMPO_EXTRA', u_id, v_vid);
					END IF;
				END LOOP;
				v_dia := v_dia + interval '1 day';
			END LOOP;

			-- ---------------------------------------------------------- ¿renueva?
			IF v_fin >= v_ahora THEN
				EXIT;
			END IF;
			IF random() > (CASE u_perfil WHEN 'commuter' THEN 0.88 ELSE 0.6 END) THEN
				EXIT;   -- se fue
			END IF;
			v_gap := CASE v_plan WHEN 1 THEN 1 + random() * 9 ELSE random() * 5 END;
			v_t := v_fin + make_interval(secs => (v_gap * 86400)::int);
		END LOOP;
	END LOOP;

	-- Algunos pagos de plan quedaron colgados sin pagar (el cliente abandono el checkout).
	FOR i IN 1..4 LOOP
		INSERT INTO pago (concepto, estado, fecha_creacion, monto, usuario_id, membresia_id, referencia_externa)
		VALUES ('MEMBRESIA', 'PENDIENTE', v_ahora - make_interval(hours => 5 + i * 31), v_plan_precio[2],
			v_clientes[30 + i], v_plan_id[2], 'DEMO-PEND-' || i);
	END LOOP;

	-- ------------------------------------------------------------------ bloqueos (dos clientes que se pasan siempre)
	c := 0;
	FOR rec IN
		SELECT usuario_id, count(*) AS cant, max(fecha_generacion) AS ultima
		FROM strike WHERE estado = 'ACTIVO' AND usuario_id = ANY (v_clientes)
		GROUP BY usuario_id ORDER BY cant DESC LIMIT 2
	LOOP
		c := c + 1;
		IF rec.cant >= 3 THEN
			IF c = 1 THEN
				INSERT INTO bloqueo_cuenta (activo, fecha_bloqueo, motivo, usuario_id)
				VALUES (true, rec.ultima, 'Llegó a 3 strikes sin pagar el tiempo extra', rec.usuario_id);
			ELSE
				INSERT INTO bloqueo_cuenta (activo, fecha_bloqueo, fecha_desbloqueo, motivo, admin_desbloqueo_id, usuario_id)
				VALUES (false, rec.ultima - interval '12 days', rec.ultima - interval '10 days',
					'Llegó a 3 strikes sin pagar el tiempo extra', v_soporte1, rec.usuario_id);
			END IF;
		END IF;
	END LOOP;

	-- ------------------------------------------------------------------ tickets de soporte
	FOR i IN 1..34 LOOP
		u_id := v_clientes[1 + (random() * 35)::int];
		r := random();
		v_cat := CASE WHEN r < 0.30 THEN 'ANCLAJE' WHEN r < 0.60 THEN 'BICICLETA' WHEN r < 0.80 THEN 'PAGO'
			WHEN r < 0.90 THEN 'CUENTA' ELSE 'OTRO' END;
		v_mot := CASE v_cat
			WHEN 'ANCLAJE' THEN (ARRAY['El anclaje no traba la bici', 'Devolví la bici pero el anclaje no registró la devolución',
				'La luz del anclaje no prende', 'No pude anclar: dice ocupado y está vacío'])[1 + (random() * 3)::int]
			WHEN 'BICICLETA' THEN (ARRAY['La cadena se salió en el camino', 'El freno trasero no frena', 'Pinchadura de la rueda delantera',
				'El asiento no se queda en su lugar'])[1 + (random() * 3)::int]
			WHEN 'PAGO' THEN (ARRAY['Pagué el plan y no se activó', 'Me cobraron tiempo extra que no usé',
				'El pago figura pendiente pero me descontaron', 'Quiero que me devuelvan el pago del plan'])[1 + (random() * 3)::int]
			WHEN 'CUENTA' THEN (ARRAY['Mi cuenta está bloqueada y ya pagué', 'No puedo iniciar sesión'])[1 + (random() * 1)::int]
			ELSE 'Consulta general sobre el servicio' END;

		-- Los ultimos tres siguen abiertos, los tres anteriores en chat; el resto ya se resolvio.
		IF i > 31 THEN
			v_creado := v_ahora - make_interval(mins => 8 + (i - 32) * 22);
		ELSIF i > 28 THEN
			v_creado := v_ahora - make_interval(hours => 2 + (i - 29) * 3);
		ELSE
			v_creado := v_ahora - make_interval(hours => 30 + (random() * 57 * 24)::int);
		END IF;
		v_admin := CASE WHEN random() < 0.6 THEN v_soporte1 ELSE v_soporte2 END;
		SELECT id INTO v_viaje FROM viaje WHERE usuario_id = u_id AND fecha_inicio < v_creado
			ORDER BY fecha_inicio DESC LIMIT 1;
		IF v_cat IN ('CUENTA', 'OTRO') THEN
			v_viaje := NULL;
		END IF;

		IF i > 31 THEN
			INSERT INTO ticket (categoria, estado, fecha_creacion, motivo, usuario_id, viaje_id)
			VALUES (v_cat, 'ABIERTO', v_creado, v_mot, u_id, v_viaje);
		ELSE
			v_toma := v_creado + make_interval(mins => 2 + (random() * 40)::int);
			v_cierre := v_toma + make_interval(mins => 10 + (random() * 170)::int);
			IF i > 28 THEN
				INSERT INTO ticket (categoria, estado, fecha_creacion, fecha_toma, fecha_notificacion_admin, motivo, admin_id, usuario_id, viaje_id)
				VALUES (v_cat, 'EN_CHAT', v_creado, v_toma, v_creado + interval '1 minute', v_mot, v_admin, u_id, v_viaje);
			ELSE
				INSERT INTO ticket (categoria, estado, fecha_creacion, fecha_toma, fecha_cierre, fecha_notificacion_admin, motivo, admin_id, usuario_id, viaje_id)
				VALUES (v_cat, 'RESUELTO', v_creado, v_toma, v_cierre, v_creado + interval '1 minute', v_mot, v_admin, u_id, v_viaje)
				RETURNING id INTO v_tid;
				-- A algunos se los resolvio con una accion concreta de soporte.
				IF random() < 0.45 THEN
					INSERT INTO accion_soporte (detalle, fecha, motivo, tipo, admin_id, ticket_id, usuario_id)
					VALUES (
						CASE v_cat WHEN 'ANCLAJE' THEN 'Marqué fuera de servicio el anclaje reportado.'
							WHEN 'BICICLETA' THEN 'Cerré tu viaje y la bici pasó a reparación.'
							WHEN 'PAGO' THEN 'Confirmé tu pago: el plan ya está activo.'
							ELSE 'Desbloqueé tu cuenta: ya podés volver a sacar bicis.' END,
						v_cierre - interval '5 minutes', 'Resuelto a pedido del cliente',
						CASE v_cat WHEN 'ANCLAJE' THEN 'ANCLAJE_FUERA_SERVICIO' WHEN 'BICICLETA' THEN 'CERRAR_VIAJE'
							WHEN 'PAGO' THEN 'CONFIRMAR_PAGO' ELSE 'DESBLOQUEAR_CUENTA' END,
						v_admin, v_tid, u_id);
				END IF;
			END IF;
		END IF;
	END LOOP;

	-- ------------------------------------------------------------------ traslados de bicis (el camion de redistribucion)
	FOR i IN 1..16 LOOP
		v_origen := pg_temp.elegir(ARRAY[35, 15, 20, 30]);
		v_destino := (v_origen + 1 + (random() * 2)::int - 1) % 4 + 1;
		IF v_destino = v_origen THEN
			v_destino := v_origen % 4 + 1;
		END IF;
		INSERT INTO movimiento_bicis (fecha, admin_id, origen_estacion_id, destino_estacion_id)
		VALUES (v_ahora - make_interval(hours => (random() * 58 * 24)::int), v_logistica, v_est[v_origen], v_est[v_destino])
		RETURNING id INTO v_mov;
		FOR m IN 1..(2 + (random() * 4)::int) LOOP
			INSERT INTO movimiento_bici_item (bicicleta_id, movimiento_id)
			VALUES (v_bicis[1 + (random() * (array_length(v_bicis, 1) - 1))::int], v_mov);
		END LOOP;
	END LOOP;

	-- ------------------------------------------------------------------ usuarios en viaje, hora por hora
	-- Se calcula contra los viajes que acabamos de crear, asi el grafico coincide con la realidad.
	INSERT INTO registro_usuarios_activos ("timestamp", cantidad)
	SELECT h, (SELECT count(*)::int FROM viaje v
		WHERE v.fecha_inicio <= h AND coalesce(v.fecha_fin, v_ahora) > h)
	FROM generate_series(date_trunc('hour', v_ahora - make_interval(days => v_dias)),
		date_trunc('hour', v_ahora), interval '1 hour') h
	WHERE NOT EXISTS (SELECT 1 FROM registro_usuarios_activos reg
		WHERE date_trunc('hour', reg."timestamp") = h);

	RAISE NOTICE 'Listo. Clientes demo: %, viajes demo: %, pagos demo: %',
		(SELECT count(*) FROM usuario WHERE email LIKE '%@peoplebikes.demo' AND rol = 'CLIENTE'),
		(SELECT count(*) FROM viaje v JOIN usuario u ON u.id = v.usuario_id WHERE u.email LIKE '%@peoplebikes.demo'),
		(SELECT count(*) FROM pago p JOIN usuario u ON u.id = p.usuario_id WHERE u.email LIKE '%@peoplebikes.demo');
END
$demo$;
