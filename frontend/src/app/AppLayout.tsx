import { useState, type ReactNode } from 'react'
import { NavLink, useLocation } from 'react-router-dom'
import { useAuth, type Role } from '../features/auth'
import { useQuestionMetrics } from '../features/metrics'
import {
  ChevronLeftIcon,
  ChevronRightIcon,
  CloseIcon,
  LogoutIcon,
  MenuIcon,
  MetricsIcon,
  OrdersIcon,
  QuestionsIcon,
  SellersIcon,
} from '../shared/components/icons'
import { useDocumentTitle } from '../shared/useDocumentTitle'
import { navGroupsForRole } from './navConfig'

/** Only the seller's pending-questions nav item gets a live unresolved-count badge. */
const BADGE_COUNT_PATH = '/questions'

const ICONS_BY_PATH: Record<string, (props: { className?: string }) => JSX.Element> = {
  '/metrics': MetricsIcon,
  '/orders': OrdersIcon,
  '/questions': QuestionsIcon,
  '/ops/questions': QuestionsIcon,
  '/ops/sellers': SellersIcon,
}

const SECTION_TITLES: Record<string, string> = {
  '/metrics': 'Métricas',
  '/orders': 'Órdenes',
  '/questions': 'Preguntas pendientes',
  '/ops/questions': 'Preguntas',
  '/ops/sellers': 'Vendedores',
}

/** More specific prefixes checked first so e.g. /orders/:id wins over /orders. */
const SECTION_TITLE_OVERRIDES: [string, string][] = [['/orders/', 'Detalle de orden']]

function sectionTitleFor(pathname: string): string {
  const override = SECTION_TITLE_OVERRIDES.find(([prefix]) => pathname.startsWith(prefix))
  if (override) {
    return override[1]
  }
  const match = Object.keys(SECTION_TITLES).find(
    (path) => pathname === path || pathname.startsWith(`${path}/`),
  )
  return match ? SECTION_TITLES[match] : ''
}

/** App name shown in the sidebar and the tab title, per role: sellers get the seller-facing name, Ops gets its own. */
function appNameForRole(role: Role): string {
  return role === 'OPS' ? 'Operaciones' : 'Panel del vendedor'
}

export function AppLayout({ children }: { children: ReactNode }) {
  const { user, logout } = useAuth()
  const location = useLocation()
  const [isMobileMenuOpen, setIsMobileMenuOpen] = useState(false)
  const [isCollapsed, setIsCollapsed] = useState(false)
  const { data: questionMetrics } = useQuestionMetrics({ enabled: user?.role === 'SELLER' })
  const appName = user ? appNameForRole(user.role) : undefined
  useDocumentTitle(sectionTitleFor(location.pathname), appName)

  if (!user) {
    return null
  }

  const groups = navGroupsForRole(user.role)
  const pendingCount = questionMetrics?.unresolvedCount ?? 0

  function closeMobileMenu() {
    setIsMobileMenuOpen(false)
  }

  const sidebarContent = (
    <>
      <div className="flex items-center justify-between px-4 py-4">
        {!isCollapsed && <span className="text-sm font-semibold text-gray-900">{appName}</span>}
        <button
          type="button"
          onClick={() => setIsCollapsed((prev) => !prev)}
          className="hidden h-8 w-8 items-center justify-center rounded-lg text-gray-500 hover:bg-gray-100 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-blue-700 lg:flex"
          aria-label={isCollapsed ? 'Expandir menú' : 'Contraer menú'}
        >
          {isCollapsed ? <ChevronRightIcon /> : <ChevronLeftIcon />}
        </button>
        <button
          type="button"
          onClick={closeMobileMenu}
          className="flex h-8 w-8 items-center justify-center rounded-lg text-gray-500 hover:bg-gray-100 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-blue-700 lg:hidden"
          aria-label="Cerrar menú"
        >
          <CloseIcon />
        </button>
      </div>
      <nav className="flex flex-1 flex-col gap-4 overflow-y-auto px-2" aria-label="Navegación principal">
        {groups.map((group) => (
          <div key={group.label}>
            {!isCollapsed && groups.length > 1 && (
              <p className="px-2 pb-1 text-xs font-semibold tracking-wide text-gray-400">{group.label}</p>
            )}
            <ul className="flex flex-col gap-1">
              {group.items.map((item) => {
                const Icon = ICONS_BY_PATH[item.to] ?? OrdersIcon
                const showBadge = item.to === BADGE_COUNT_PATH && pendingCount > 0
                return (
                  <li key={item.to}>
                    <NavLink
                      to={item.to}
                      onClick={closeMobileMenu}
                      className={({ isActive }) =>
                        `relative flex items-center gap-3 rounded-lg px-2 py-2 text-sm font-medium focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-blue-700 ${isActive ? 'bg-blue-50 text-blue-800' : 'text-gray-700 hover:bg-gray-100'
                        }`}
                    >
                      <span className="relative shrink-0">
                        <Icon className="h-5 w-5" />
                        {showBadge && isCollapsed && (
                          <span
                            className="absolute -right-1 -top-1 h-2 w-2 rounded-full bg-red-600"
                            aria-hidden="true"
                          />
                        )}
                      </span>
                      {!isCollapsed && <span>{item.label}</span>}
                      {!isCollapsed && showBadge && (
                        <span
                          className="ml-auto inline-flex h-5 min-w-[1.25rem] items-center justify-center rounded-full bg-red-600 px-1.5 text-xs font-semibold text-white"
                          aria-label={`${pendingCount} preguntas pendientes`}
                        >
                          {pendingCount}
                        </span>
                      )}
                    </NavLink>
                  </li>
                )
              })}
            </ul>
          </div>
        ))}
      </nav>
      <div className="border-t border-gray-200 px-4 py-4">
        {!isCollapsed && <p className="mb-2 truncate text-xs text-gray-500">{user.email}</p>}
        <button
          type="button"
          onClick={logout}
          className="flex items-center gap-2 rounded-lg px-2 py-2 text-sm font-medium text-gray-700 hover:bg-gray-100 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-blue-700"
        >
          <LogoutIcon className="h-5 w-5" />
          {!isCollapsed && <span>Salir</span>}
        </button>
      </div>
    </>
  )

  return (
    <div className="min-h-screen bg-gray-50">
      {/* Mobile overlay */}
      {isMobileMenuOpen && (
        <div className="fixed inset-0 z-40 lg:hidden">
          <button
            type="button"
            aria-label="Cerrar menú"
            className="absolute inset-0 bg-gray-900/40"
            onClick={closeMobileMenu}
            onKeyDown={(event) => {
              if (event.key === 'Escape') closeMobileMenu()
            }}
          />
          <div className="relative flex h-full w-64 max-w-[80vw] flex-col bg-white shadow-lg" role="dialog" aria-modal="true">
            {sidebarContent}
          </div>
        </div>
      )}

      {/* Desktop fixed sidebar */}
      <aside
        className={`fixed inset-y-0 left-0 z-30 hidden flex-col border-r border-gray-200 bg-white transition-all lg:flex ${isCollapsed ? 'w-16' : 'w-60'
          }`}
      >
        {sidebarContent}
      </aside>

      <div className={`transition-all ${isCollapsed ? 'lg:pl-16' : 'lg:pl-60'}`}>
        <header className="sticky top-0 z-20 flex h-14 items-center gap-3 border-b border-gray-200 bg-white px-4">
          <button
            type="button"
            onClick={() => setIsMobileMenuOpen(true)}
            className="flex h-10 w-10 items-center justify-center rounded-lg text-gray-700 hover:bg-gray-100 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-blue-700 lg:hidden"
            aria-label="Abrir menú"
          >
            <MenuIcon />
          </button>
          <h1 className="text-base font-semibold text-gray-900">
            {sectionTitleFor(location.pathname) || appName}
          </h1>
        </header>
        <main className="mx-auto max-w-6xl px-4 py-6">{children}</main>
      </div>
    </div>
  )
}
