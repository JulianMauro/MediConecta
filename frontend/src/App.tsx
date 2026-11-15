import { lazy, Suspense } from 'react';
import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom';
import { AuthProvider } from './context/AuthContext';
import { ProtectedRoute } from './components/ProtectedRoute';
import { Nav } from './components/Nav';
import { EstiloToggle } from './components/ui/EstiloToggle';
import { LoginPage } from './pages/LoginPage';
import { RegisterPage } from './pages/RegisterPage';
import { HomePage } from './pages/HomePage';
import { CuentaPage } from './pages/CuentaPage';
import { PlanesPage } from './pages/PlanesPage';
import { EstacionesPage } from './pages/EstacionesPage';
import { MapPage } from './pages/MapPage';
import { AdminPage } from './pages/AdminPage';
import { TicketsPage } from './pages/TicketsPage';
import { PagoResultadoPage } from './pages/PagoResultadoPage';
import { MigracionesPage } from './pages/MigracionesPage';
import {
	AdminAlmacenes,
	AdminAuditoria,
	AdminCupones,
	AdminDatos,
	AdminEstaciones,
	AdminFlota,
	AdminMembresias,
	AdminMovimientos,
	AdminOperacion,
	AdminPagos,
	AdminSistema,
	AdminQr,
	AdminUsuarios,
} from './pages/admin/secciones';
import { InicioAdmin } from './pages/admin/InicioAdmin';
import { BusquedaPage, FichaBicicletaPage, FichaUsuarioPage } from './pages/admin/FichasPage';

// Recharts pesa: la pantalla de reportes se baja solo cuando un admin entra a ella.
const ReportesPage = lazy(() => import('./pages/admin/ReportesPage'));

export default function App() {
	return (
		<BrowserRouter>
			<AuthProvider>
				{/* Primer elemento tabulable de la pagina: salta la navegacion entera. */}
				<a className="salto-contenido" href="#contenido-principal">
					Saltar al contenido
				</a>
				<Nav />
				{/* Fuera de <main> y del Routes: acompaña a todas las paginas, con y sin sesion. */}
				<EstiloToggle />
				<main id="contenido-principal" tabIndex={-1}>
					<Routes>
						<Route path="/login" element={<LoginPage />} />
						<Route path="/register" element={<RegisterPage />} />
						<Route
							path="/"
							element={
								<ProtectedRoute>
									<HomePage />
								</ProtectedRoute>
							}
						/>
						<Route
							path="/estaciones"
							element={
								<ProtectedRoute>
									<EstacionesPage />
								</ProtectedRoute>
							}
						/>
						<Route
							path="/mapa"
							element={
								<ProtectedRoute>
									<MapPage />
								</ProtectedRoute>
							}
						/>
						<Route
							path="/planes"
							element={
								<ProtectedRoute>
									<PlanesPage />
								</ProtectedRoute>
							}
						/>
						<Route
							path="/tickets"
							element={
								<ProtectedRoute>
									<TicketsPage />
								</ProtectedRoute>
							}
						/>
						<Route
							path="/cuenta"
							element={
								<ProtectedRoute>
									<CuentaPage />
								</ProtectedRoute>
							}
						/>
						{/* back_urls del checkout de Mercado Pago */}
						<Route
							path="/pagos/resultado"
							element={
								<ProtectedRoute>
									<PagoResultadoPage />
								</ProtectedRoute>
							}
						/>
						<Route
							path="/admin"
							element={
								<ProtectedRoute rolRequerido="AUDITOR">
									<AdminPage />
								</ProtectedRoute>
							}
						>
							<Route index element={<InicioAdmin />} />
							<Route path="reportes" element={<Navigate to="operacion" replace />} />
							<Route
								path="reportes/:area"
								element={
									<Suspense fallback={<p className="texto-suave">Cargando reportes…</p>}>
										<ReportesPage />
									</Suspense>
								}
							/>
							<Route path="estaciones" element={<AdminEstaciones />} />
							<Route path="almacenes" element={<AdminAlmacenes />} />
							<Route path="flota" element={<AdminFlota />} />
							<Route path="movimientos" element={<AdminMovimientos />} />
							<Route path="operacion" element={<AdminOperacion />} />
							<Route path="cupones" element={<AdminCupones />} />
							<Route path="pagos" element={<AdminPagos />} />
							<Route path="datos" element={<AdminDatos />} />
							<Route path="auditoria" element={<AdminAuditoria />} />
							<Route path="sistema" element={<AdminSistema />} />
							<Route path="buscar" element={<BusquedaPage />} />
							<Route path="usuarios/:id" element={<FichaUsuarioPage />} />
							<Route path="bicicletas/:id" element={<FichaBicicletaPage />} />
							<Route path="membresias" element={<AdminMembresias />} />
							<Route path="qr" element={<AdminQr />} />
							<Route path="usuarios" element={<AdminUsuarios />} />
						</Route>
						{/* Solo SUPERADMIN: ProtectedRoute no aplica la jerarquia hacia arriba, un ADMIN vuelve al inicio. */}
						<Route
							path="/superadmin/migraciones"
							element={
								<ProtectedRoute rolRequerido="SUPERADMIN">
									<MigracionesPage />
								</ProtectedRoute>
							}
						/>
						<Route path="*" element={<Navigate to="/" replace />} />
					</Routes>
				</main>
			</AuthProvider>
		</BrowserRouter>
	);
}
