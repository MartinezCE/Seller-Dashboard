import { formatArs } from '../../../shared/format'
import type { OrderItem } from '../types/orders.dto'

export function OrderItemsTable({ items }: { items: OrderItem[] }) {
  return (
    <div className="overflow-x-auto rounded-lg border border-gray-200 bg-white">
      <table className="w-full min-w-[480px] text-left text-sm">
        <thead className="border-b border-gray-200 text-xs uppercase tracking-wide text-gray-500">
          <tr>
            <th scope="col" className="px-4 py-3 font-medium">
              Producto
            </th>
            <th scope="col" className="px-4 py-3 text-right font-medium">
              Cantidad
            </th>
            <th scope="col" className="px-4 py-3 text-right font-medium">
              Precio unitario
            </th>
            <th scope="col" className="px-4 py-3 text-right font-medium">
              Subtotal
            </th>
          </tr>
        </thead>
        <tbody className="divide-y divide-gray-100">
          {items.map((item) => (
            <tr key={item.id}>
              <td className="px-4 py-3 text-gray-900">{item.productTitle}</td>
              <td className="px-4 py-3 text-right text-gray-700 [font-variant-numeric:tabular-nums]">{item.quantity}</td>
              <td className="px-4 py-3 text-right text-gray-700 [font-variant-numeric:tabular-nums]">
                {formatArs(item.unitPriceArs)}
              </td>
              <td className="px-4 py-3 text-right text-gray-700 [font-variant-numeric:tabular-nums]">
                {formatArs(item.unitPriceArs * item.quantity)}
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  )
}
