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
	AdminEstaciones,
	AdminFlota,
	AdminMembresias,
	AdminMovimientos,
	AdminQr,
	AdminUsuarios,
} from './pages/admin/secciones';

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
								<ProtectedRoute rolRequerido="ADMIN">
									<AdminPage />
								</ProtectedRoute>
							}
						>
							<Route index element={<Navigate to="estaciones" replace />} />
							<Route path="estaciones" element={<AdminEstaciones />} />
							<Route path="almacenes" element={<AdminAlmacenes />} />
							<Route path="flota" element={<AdminFlota />} />
							<Route path="movimientos" element={<AdminMovimientos />} />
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
