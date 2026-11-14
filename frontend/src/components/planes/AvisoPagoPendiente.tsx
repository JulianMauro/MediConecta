import { Link } from 'react-router-dom';
import type { MembresiaResponse, PagoResponse } from '../../types/dto';

interface Props {
	pago: PagoResponse;
	membresias: MembresiaResponse[];
	/** En Mi cuenta la tabla de pagos esta en la misma pagina: el link va al ancla. */
	enCuenta?: boolean;
}

/** Explica por que los botones de los otros planes estan deshabilitados. */
export function AvisoPagoPendiente({ pago, membresias, enCuenta }: Props) {
	const plan = membresias.find((m) => m.id === pago.membresiaId)?.nombre ?? `#${pago.membresiaId}`;
	return (
		<p className="aviso aviso-alerta">
			Tenés un pago pendiente de ${pago.monto} por el plan <strong>{plan}</strong>. Pagalo para activarlo, o cancelalo
			desde {enCuenta ? <a href="#pagos">Pagos</a> : <Link to="/cuenta#pagos">Mi cuenta → Pagos</Link>} si preferís
			otro plan.
		</p>
	);
}
