import { useOutletContext } from 'react-router-dom';
import type { AdminContexto } from '../AdminPage';
import { EstacionesSection } from '../../components/admin/EstacionesSection';
import { AlmacenesSection } from '../../components/admin/AlmacenesSection';
import { BicicletasSection } from '../../components/admin/BicicletasSection';
import { MembresiasSection } from '../../components/admin/MembresiasSection';
import { MovimientosSection } from '../../components/admin/MovimientosSection';
import { CuponesSection } from '../../components/admin/CuponesSection';
import { AuditoriaSection } from '../../components/admin/AuditoriaSection';
import { DatosSection } from '../../components/admin/DatosSection';
import { SistemaSection } from '../../components/admin/SistemaSection';
import { PagosAdminSection } from '../../components/admin/PagosAdminSection';
import { OperacionFlota } from '../../components/admin/OperacionFlota';
import { QrSection } from '../../components/admin/QrSection';
import { UsuariosSection } from '../../components/admin/UsuariosSection';

/**
 * Adaptadores entre las rutas del panel y las secciones, que no conocen el router.
 * Cada uno toma del contexto solo lo que su seccion necesita.
 */

export function AdminEstaciones() {
	const { notificarCambio } = useOutletContext<AdminContexto>();
	return <EstacionesSection onCambio={notificarCambio} />;
}

export function AdminAlmacenes() {
	const { notificarCambio } = useOutletContext<AdminContexto>();
	return <AlmacenesSection onCambio={notificarCambio} />;
}

export function AdminFlota() {
	const { refrescarSenal } = useOutletContext<AdminContexto>();
	return <BicicletasSection refrescarSenal={refrescarSenal} />;
}

export function AdminMovimientos() {
	const { refrescarSenal, notificarCambio } = useOutletContext<AdminContexto>();
	return <MovimientosSection refrescarSenal={refrescarSenal} onMovido={notificarCambio} />;
}

export function AdminMembresias() {
	return <MembresiasSection />;
}

export function AdminQr() {
	return <QrSection />;
}

export function AdminUsuarios() {
	return <UsuariosSection />;
}

export function AdminOperacion() {
	return <OperacionFlota />;
}

export function AdminCupones() {
	return <CuponesSection />;
}

export function AdminPagos() {
	return <PagosAdminSection />;
}

export function AdminDatos() {
	return <DatosSection />;
}

export function AdminAuditoria() {
	return <AuditoriaSection />;
}

export function AdminSistema() {
	return <SistemaSection />;
}
