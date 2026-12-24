import { lazy, Suspense } from 'react'
import {
  Navigate,
  NavLink,
  Outlet,
  Route,
  Routes,
  useLocation,
} from 'react-router-dom'
import {
  Boxes,
  ChartNoAxesCombined,
  ClipboardList,
  FileText,
  LayoutDashboard,
  Landmark,
  LogOut,
  Package,
  ShoppingCart,
  RotateCcw,
  Store,
  Users,
  Wallet,
  Warehouse,
} from 'lucide-react'
import { useAuth } from './auth/AuthContext'
const LoginPage = lazy(() => import('./pages/LoginPage'))
const ProductsPage = lazy(() => import('./pages/ProductsPage'))
const InventoryPage = lazy(() => import('./pages/InventoryPage'))
const SalesOrdersPage = lazy(() => import('./pages/SalesOrdersPage'))
const InvoicesPage = lazy(() => import('./pages/InvoicesPage'))
const SalesReturnsPage = lazy(() => import('./pages/SalesReturnsPage'))
const CustomersPage = lazy(() => import('./pages/CustomersPage'))
import './App.css'
const ReportsPage = lazy(() => import('./pages/ReportsPage'))
const SuppliersPage = lazy(() => import('./pages/SuppliersPage'))
const SupplierBillsPage = lazy(() => import('./pages/SupplierBillsPage'))
const PurchasingPage = lazy(() => import('./pages/PurchasingPage'))
const WarehousesPage = lazy(() => import('./pages/WarehousesPage'))
const ChartOfAccountsPage = lazy(() => import('./pages/ChartOfAccountsPage'))
const JournalEntriesPage = lazy(() => import('./pages/JournalEntriesPage'))

const navigation = [
  { label: 'Dashboard', path: '/', icon: LayoutDashboard },
  { label: 'Products', path: '/products', icon: Package },
  { label: 'Inventory', path: '/inventory', icon: Boxes },
  { label: 'Warehouses', path: '/warehouses', icon: Warehouse },
  { label: 'Sales Orders', path: '/sales', icon: ShoppingCart },
  { label: 'Purchasing', path: '/purchasing', icon: ClipboardList },
  { label: 'Invoices', path: '/invoices', icon: FileText },
  { label: 'Sales Returns', path: '/sales-returns', icon: RotateCcw },
  { label: 'Customers', path: '/customers', icon: Users },
  { label: 'Suppliers', path: '/suppliers', icon: Store },
  { label: 'Payments', path: '/payments', icon: Wallet },
  { label: 'Reports', path: '/reports', icon: ChartNoAxesCombined },
  { label: 'Chart of Accounts', path: '/accounting/accounts', icon: Landmark },
  { label: 'Journal Entries', path: '/accounting/journals', icon: FileText },
]

function ProtectedRoute() {
  const { user } = useAuth()
  const location = useLocation()

  if (!user) {
    return <Navigate to="/login" replace state={{ from: location }} />
  }

  return <AppLayout />
}

function AppLayout() {
  const { user, logout } = useAuth()

  return (
    <div className="app-shell">
      <aside className="sidebar">
        <div className="sidebar-brand">
          <div className="brand-mark small">
            <Store size={20} />
          </div>
          <div>
            <strong>Hardware ERP</strong>
            <span>Store management</span>
          </div>
        </div>

        <p className="nav-heading">WORKSPACE</p>

        <nav className="sidebar-nav">
          {navigation.map(({ label, path, icon: Icon }) => (
            <NavLink
              key={path}
              to={path}
              end={path === '/'}
              className={({ isActive }) =>
                `nav-link${isActive ? ' active' : ''}`
              }
            >
              <Icon size={18} />
              <span>{label}</span>
            </NavLink>
          ))}
        </nav>

        <div className="sidebar-bottom">
          <div className="user-info">
            <div className="user-avatar">
              {user?.displayName?.charAt(0).toUpperCase() || 'U'}
            </div>
            <div className="user-details">
              <strong>{user?.displayName}</strong>
              <span>{user?.role}</span>
            </div>
          </div>

          <button className="logout-button" onClick={logout}>
            <LogOut size={17} />
            Sign out
          </button>
        </div>
      </aside>

      <main className="main-panel">
        <header className="topbar">
          <div>
            <span className="topbar-label">ERP WORKSPACE</span>
            <strong>Hardware Shop</strong>
          </div>
          <div className="topbar-user">
            <span className="status-dot" />
            {user?.email}
          </div>
        </header>

        <div className="page-content">
          <Outlet />
        </div>
      </main>
    </div>
  )
}

function DashboardPage() {
  const { user } = useAuth()

  return (
    <>
      <div className="page-heading">
        <div>
          <p className="eyebrow">OVERVIEW</p>
          <h1>Dashboard</h1>
          <p className="page-description">
            Welcome, {user?.displayName}. Here is your workspace.
          </p>
        </div>
      </div>

      <div className="dashboard-grid">
        <div className="metric-card">
          <div className="metric-icon blue"><Package size={20} /></div>
          <span className="metric-label">Product Catalogue</span>
          <strong>Products</strong>
          <p>Manage items, pricing and GST details.</p>
          <NavLink to="/products">Open catalogue →</NavLink>
        </div>

        <div className="metric-card">
          <div className="metric-icon violet"><Boxes size={20} /></div>
          <span className="metric-label">Stock Control</span>
          <strong>Inventory</strong>
          <p>Review balances and stock movements.</p>
          <NavLink to="/inventory">View inventory →</NavLink>
        </div>

        <div className="metric-card">
          <div className="metric-icon amber"><ShoppingCart size={20} /></div>
          <span className="metric-label">Order Management</span>
          <strong>Sales & Purchasing</strong>
          <p>Manage orders and goods receipts.</p>
          <NavLink to="/sales">Open sales →</NavLink>
        </div>

        <div className="metric-card">
          <div className="metric-icon green"><FileText size={20} /></div>
          <span className="metric-label">Billing</span>
          <strong>Invoices & Payments</strong>
          <p>Track invoices and payment records.</p>
          <NavLink to="/invoices">Open invoices →</NavLink>
        </div>
      </div>

      <section className="dashboard-note">
        <h2>Workspace ready</h2>
        <p>
          Authentication is connected. ERP screens will be added here and
          connected to the existing REST API.
        </p>
      </section>
    </>
  )
}

function ModulePlaceholder() {
  const location = useLocation()
  const moduleName =
    navigation.find((item) => item.path === location.pathname)?.label ??
    'Module'

  return (
    <div className="module-placeholder">
      <p className="eyebrow">WORKSPACE MODULE</p>
      <h1>{moduleName}</h1>
      <p>
        This screen is reserved for the {moduleName.toLowerCase()} workflow.
        The next implementation step will connect it to the backend API.
      </p>
    </div>
  )
}

export default function App() {
  return (
    <Suspense
      fallback={
        <div className="module-placeholder">
          <p className="eyebrow">LOADING</p>
          <h1>Loading module...</h1>
        </div>
      }
    >
      <Routes>
        <Route path="/login" element={<LoginPage />} />
      <Route element={<ProtectedRoute />}>
        <Route path="/" element={<DashboardPage />} />
        {navigation
          .filter((item) => item.path !== '/')
          .map((item) => (
            <Route
              key={item.path}
              path={item.path}
              element={
                item.path === '/accounting/accounts' ? (
                  <ChartOfAccountsPage />
                ) : item.path === '/accounting/journals' ? (
                  <JournalEntriesPage />
                ) : item.path === '/purchasing' ? (
                  <PurchasingPage />
                ) : item.path === '/payments' ? (
                  <SupplierBillsPage />
                ) : item.path === '/products' ? (
                    <ProductsPage />
                ) : item.path === '/inventory' ? (
                  <InventoryPage />
                ) : item.path === '/warehouses' ? (
                  <WarehousesPage />
                ) : item.path === '/sales' ? (
                  <SalesOrdersPage />
                ) : item.path === '/invoices' ? (
                  <InvoicesPage />
                ) : item.path === '/sales-returns' ? (
                  <SalesReturnsPage />
                ) : item.path === '/customers' ? (
                  <CustomersPage />
                ) : item.path === '/suppliers' ? (
                    <SuppliersPage />
                ) : item.path === '/reports' ? (
                    <ReportsPage />
                ) : (
                  <ModulePlaceholder />
                )
              }
            />
          ))}
      </Route>
        <Route path="*" element={<Navigate to="/" replace />} />
      </Routes>
    </Suspense>
  )
}
