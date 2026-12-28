import type { Role } from '../features/auth'

export type NavItem = {
  label: string
  to: string
}

export type NavGroup = {
  label: string
  items: NavItem[]
}

/** Menu groups per role, per the approved UX spec (Resumen/Gestión for sellers, Operaciones for Ops). */
export function navGroupsForRole(role: Role): NavGroup[] {
  if (role === 'OPS') {
    return [
      {
        label: 'Operaciones',
        items: [
          { label: 'Preguntas', to: '/ops/questions' },
          { label: 'Vendedores', to: '/ops/sellers' },
        ],
      },
    ]
  }
  return [
    {
      label: 'Resumen',
      items: [{ label: 'Métricas', to: '/metrics' }],
    },
    {
      label: 'Gestión',
      items: [
        { label: 'Órdenes', to: '/orders' },
        { label: 'Preguntas pendientes', to: '/questions' },
      ],
    },
  ]
}
