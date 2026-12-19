import { useCallback, useEffect, useState } from 'react'
import type { FormEvent } from 'react'
import {
  AlertCircle,
  Check,
  ChevronLeft,
  ChevronRight,
  Eye,
  LoaderCircle,
  Pencil,
  Plus,
  RefreshCw,
  Search,
  X,
} from 'lucide-react'
import { api } from '../api/client'
import { getApiErrorMessage as getErrorMessage } from '../api/errors'
import type { ApiResponse } from '../api/client'
import { useAuth } from '../auth/AuthContext'
import './SalesOrdersPage.css'

type OrderStatus = 'DRAFT' | 'CONFIRMED' | 'INVOICED' | 'CANCELLED'

interface Customer {
  id: string
  name: string
  customerType: string
  active: boolean
}

interface Product {
  id: string
  sku: string
  name: string
  uomCode: string
  gstRate: number
  defaultSalePrice: number
  active: boolean
}

interface Warehouse {
  id: string
  code: string
  name: string
  active: boolean
}

interface OrderAllocation {
  id: string
  warehouseId: string
  warehouseCode: string
  warehouseName: string
  dispatchedQuantity: number
  unitCostSnapshot: number | null
  lineCostSnapshot: number | null
}

interface AllocationForm {
  warehouseId: string
  quantity: string
}

interface OrderItem {
  id: string
  productId: string
  sku: string
  productName: string
  hsnCode: string
  uomCode: string
  lineNumber: number
  quantity: number
  unitSalePrice: number
  gstRate: number
  taxableValue: number
  taxAmount: number
  lineTotal: number
  allocations: OrderAllocation[]
}

interface SalesOrder {
  id: string
  orderNumber: string
  customerId: string
  customerName: string
  orderDate: string
  status: OrderStatus
  subtotal: number
  taxTotal: number
  grandTotal: number
  notes: string | null
  createdBy: string
  createdAt: string
  confirmedAt: string | null
  cancelledAt: string | null
  cancellationReason: string | null
  items: OrderItem[]
}

interface Page<T> {
  content: T[]
  number: number
  size: number
  totalElements: number
  totalPages: number
  first: boolean
  last: boolean
}

interface OrderLineForm {
  productId: string
  quantity: string
  unitSalePrice: string
  allocations: AllocationForm[]
}

interface OrderForm {
  customerId: string
  orderDate: string
  notes: string
  items: OrderLineForm[]
}

const today = () => {
  const date = new Date()
  const offset = date.getTimezoneOffset()
  return new Date(date.getTime() - offset * 60_000)
    .toISOString()
    .slice(0, 10)
}

const emptyLine = (): OrderLineForm => ({
  productId: '',
  quantity: '1',
  unitSalePrice: '',
  allocations: [],
})

const emptyForm = (): OrderForm => ({
  customerId: '',
  orderDate: today(),
  notes: '',
  items: [emptyLine()],
})

const currency = (value: number) =>
  new Intl.NumberFormat('en-IN', {
    style: 'currency',
    currency: 'INR',
    maximumFractionDigits: 2,
  }).format(value || 0)



const statusLabel = (status: OrderStatus) =>
  status.charAt(0) + status.slice(1).toLowerCase()

export default function SalesOrdersPage() {
  const { user } = useAuth()
  const isAdmin = user?.role === 'ADMIN'

  const [orders, setOrders] = useState<SalesOrder[]>([])
  const [page, setPage] = useState(0)
  const [pageData, setPageData] = useState<Page<SalesOrder> | null>(null)
  const [statusFilter, setStatusFilter] = useState('')
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')

  const [customers, setCustomers] = useState<Customer[]>([])
  const [products, setProducts] = useState<Product[]>([])
  const [warehouses, setWarehouses] = useState<Warehouse[]>([])
  const [lookupsLoading, setLookupsLoading] = useState(false)

  const [formOpen, setFormOpen] = useState(false)
  const [editingOrder, setEditingOrder] = useState<SalesOrder | null>(null)
  const [form, setForm] = useState<OrderForm>(emptyForm())
  const [saving, setSaving] = useState(false)
  const [formError, setFormError] = useState('')

  const [selectedOrder, setSelectedOrder] = useState<SalesOrder | null>(null)
  const [detailLoading, setDetailLoading] = useState(false)
  const [actionLoading, setActionLoading] = useState(false)

  const loadOrders = useCallback(async () => {
    setLoading(true)
    setError('')

    try {
      const response = await api.get<ApiResponse<Page<SalesOrder>>>(
        '/sales-orders',
        {
          params: {
            page,
            size: 20,
            status: statusFilter || undefined,
          },
        },
      )

      setPageData(response.data.data)
      setOrders(response.data.data.content)
    } catch (requestError) {
      setError(getErrorMessage(requestError))
    } finally {
      setLoading(false)
    }
  }, [page, statusFilter])

  const loadLookups = useCallback(async () => {
    setLookupsLoading(true)

    try {
      const [customerResponse, productResponse, warehouseResponse] =
        await Promise.all([
          api.get<ApiResponse<Page<Customer>>>('/customers', {
            params: { page: 0, size: 100, active: true },
          }),
          api.get<ApiResponse<{ content: Product[] }>>('/products', {
            params: {
              page: 0,
              size: 100,
              active: true,
              sortBy: 'name',
              direction: 'asc',
            },
          }),
          api.get<ApiResponse<Warehouse[]>>('/warehouses', {
            params: { activeOnly: true },
          }),
        ])

      setCustomers(customerResponse.data.data.content)
      setProducts(productResponse.data.data.content)
      setWarehouses(warehouseResponse.data.data)
    } catch (requestError) {
      setError(getErrorMessage(requestError))
    } finally {
      setLookupsLoading(false)
    }
  }, [])

  useEffect(() => {
    void Promise.resolve().then(() => loadOrders())
  }, [loadOrders])

  useEffect(() => {
    void Promise.resolve().then(() => loadLookups())
  }, [loadLookups])

  const defaultAllocation = (quantity: string): AllocationForm[] => {
    const mainWarehouse = warehouses.find(
      (warehouse) => warehouse.code === 'MAIN',
    )

    return mainWarehouse
      ? [{ warehouseId: mainWarehouse.id, quantity }]
      : []
  }

  const openCreateForm = () => {
    setEditingOrder(null)
    setForm({
      ...emptyForm(),
      items: [{
        ...emptyLine(),
        allocations: defaultAllocation('1'),
      }],
    })
    setFormError('')
    setFormOpen(true)
  }

  const openEditForm = (order: SalesOrder) => {
    setEditingOrder(order)
    setForm({
      customerId: order.customerId,
      orderDate: order.orderDate,
      notes: order.notes || '',
      items: order.items.map((item) => ({
        productId: item.productId,
        quantity: String(item.quantity),
        unitSalePrice: String(item.unitSalePrice),
        allocations:
          item.allocations?.map((allocation) => ({
            warehouseId: allocation.warehouseId,
            quantity: String(allocation.dispatchedQuantity),
          })) ?? defaultAllocation(String(item.quantity)),
      })),
    })
    setFormError('')
    setFormOpen(true)
  }

  const openDetails = async (order: SalesOrder) => {
    setSelectedOrder(order)
    setDetailLoading(true)

    try {
      const response = await api.get<ApiResponse<SalesOrder>>(
        `/sales-orders/${order.id}`,
      )
      setSelectedOrder(response.data.data)
    } catch (requestError) {
      setError(getErrorMessage(requestError))
    } finally {
      setDetailLoading(false)
    }
  }

  const updateLine = (
    index: number,
    field: keyof OrderLineForm,
    value: string,
  ) => {
    setForm((current) => ({
      ...current,
      items: current.items.map((line, lineIndex) => {
        if (lineIndex !== index) return line

        if (field === 'productId') {
          const product = products.find((item) => item.id === value)
          return {
            ...line,
            productId: value,
            unitSalePrice: product
              ? String(product.defaultSalePrice ?? 0)
              : '',
          }
        }

        if (field === 'quantity') {
          return {
            ...line,
            quantity: value,
            allocations:
              line.allocations.length === 1
                ? [{ ...line.allocations[0], quantity: value }]
                : line.allocations,
          }
        }

        return { ...line, [field]: value }
      }),
    }))
  }

  const updateAllocation = (
    lineIndex: number,
    allocationIndex: number,
    field: keyof AllocationForm,
    value: string,
  ) => {
    setForm((current) => ({
      ...current,
      items: current.items.map((line, index) =>
        index !== lineIndex
          ? line
          : {
              ...line,
              allocations: line.allocations.map(
                (allocation, currentAllocationIndex) =>
                  currentAllocationIndex !== allocationIndex
                    ? allocation
                    : { ...allocation, [field]: value },
              ),
            },
      ),
    }))
  }

  const addAllocation = (lineIndex: number) => {
    setForm((current) => ({
      ...current,
      items: current.items.map((line, index) =>
        index !== lineIndex
          ? line
          : {
              ...line,
              allocations: [
                ...line.allocations,
                {
                  warehouseId: '',
                  quantity: '',
                },
              ],
            },
      ),
    }))
  }

  const removeAllocation = (
    lineIndex: number,
    allocationIndex: number,
  ) => {
    setForm((current) => ({
      ...current,
      items: current.items.map((line, index) =>
        index !== lineIndex
          ? line
          : {
              ...line,
              allocations: line.allocations.filter(
                (_, currentIndex) => currentIndex !== allocationIndex,
              ),
            },
      ),
    }))
  }

  const addLine = () => {
    setForm((current) => ({
      ...current,
      items: [
        ...current.items,
        {
          ...emptyLine(),
          allocations: defaultAllocation('1'),
        },
      ],
    }))
  }

  const removeLine = (index: number) => {
    setForm((current) => ({
      ...current,
      items:
        current.items.length === 1
          ? current.items
          : current.items.filter((_, lineIndex) => lineIndex !== index),
    }))
  }

  const saveOrder = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault()
    setFormError('')

    if (!form.customerId) {
      setFormError('Select a customer.')
      return
    }

    if (!form.orderDate) {
      setFormError('Select an order date.')
      return
    }

    if (
      form.items.some(
        (item) =>
          !item.productId ||
          !Number.isFinite(Number(item.quantity)) ||
          Number(item.quantity) < 0.001 ||
          !Number.isFinite(Number(item.unitSalePrice)) ||
          Number(item.unitSalePrice) < 0,
      )
    ) {
      setFormError(
        'Select a product for every line and enter a valid quantity and price.',
      )
      return
    }

    for (let index = 0; index < form.items.length; index += 1) {
      const item = form.items[index]
      const allocations = item.allocations

      if (allocations.length === 0) {
        setFormError(`Item ${index + 1}: allocate its quantity to a warehouse.`)
        return
      }

      if (
        allocations.some(
          (allocation) =>
            !allocation.warehouseId ||
            !Number.isFinite(Number(allocation.quantity)) ||
            Number(allocation.quantity) <= 0,
        )
      ) {
        setFormError(
          `Item ${index + 1}: select a warehouse and enter a positive allocation quantity.`,
        )
        return
      }

      const warehouseIds = allocations.map(
        (allocation) => allocation.warehouseId,
      )

      if (new Set(warehouseIds).size !== warehouseIds.length) {
        setFormError(
          `Item ${index + 1}: each warehouse can appear only once. Combine its quantities into one allocation.`,
        )
        return
      }

      const allocatedQuantity = allocations.reduce(
        (total, allocation) => total + Number(allocation.quantity),
        0,
      )

      if (Math.abs(allocatedQuantity - Number(item.quantity)) > 0.000001) {
        setFormError(
          `Item ${index + 1}: warehouse allocations total ${allocatedQuantity}, but the order quantity is ${item.quantity}.`,
        )
        return
      }
    }

    setSaving(true)

    const payload = {
      customerId: form.customerId,
      orderDate: form.orderDate,
      notes: form.notes.trim() || null,
      items: form.items.map((item) => ({
        productId: item.productId,
        quantity: Number(item.quantity),
        unitSalePrice: Number(item.unitSalePrice),
        allocations: item.allocations.map((allocation) => ({
          warehouseId: allocation.warehouseId,
          quantity: Number(allocation.quantity),
        })),
      })),
    }

    try {
      if (editingOrder) {
        await api.put(`/sales-orders/${editingOrder.id}`, payload)
        setNotice('Draft sales order updated.')
      } else {
        await api.post('/sales-orders', payload)
        setNotice('Sales order draft created.')
      }

      setFormOpen(false)
      setEditingOrder(null)
      await loadOrders()
    } catch (requestError) {
      setFormError(getErrorMessage(requestError))
    } finally {
      setSaving(false)
    }
  }

  const confirmOrder = async (order: SalesOrder) => {
    const accepted = window.confirm(
      `Confirm ${order.orderNumber}?\n\nConfirming this order deducts stock from inventory.`,
    )

    if (!accepted) return

    setActionLoading(true)
    setError('')

    try {
      const response = await api.post<ApiResponse<SalesOrder>>(
        `/sales-orders/${order.id}/confirm`,
      )
      setSelectedOrder(response.data.data)
      setNotice(`${order.orderNumber} confirmed. Stock has been deducted.`)
      await loadOrders()
    } catch (requestError) {
      setError(getErrorMessage(requestError))
    } finally {
      setActionLoading(false)
    }
  }

  const cancelOrder = async (order: SalesOrder) => {
    if (!isAdmin) return

    const reason = window.prompt(
      `Enter the cancellation reason for ${order.orderNumber}:`,
    )

    if (reason === null) return

    if (!reason.trim()) {
      setError('A cancellation reason is required.')
      return
    }

    if (!window.confirm(`Cancel ${order.orderNumber}?`)) return

    setActionLoading(true)
    setError('')

    try {
      const response = await api.post<ApiResponse<SalesOrder>>(
        `/sales-orders/${order.id}/cancel`,
        { reason: reason.trim() },
      )
      setSelectedOrder(response.data.data)
      setNotice(`${order.orderNumber} cancelled.`)
      await loadOrders()
    } catch (requestError) {
      setError(getErrorMessage(requestError))
    } finally {
      setActionLoading(false)
    }
  }

  const closeDetails = () => setSelectedOrder(null)

  return (
    <div className="sales-page">
      <div className="page-heading sales-heading">
        <div>
          <p className="eyebrow">ORDER MANAGEMENT</p>
          <h1>Sales Orders</h1>
          <p className="page-description">
            Create, review and confirm customer orders.
          </p>
        </div>

        <button
          className="primary-button"
          onClick={openCreateForm}
          disabled={lookupsLoading}
        >
          <Plus size={17} />
          New sales order
        </button>
      </div>

      {notice && (
        <div className="sales-alert success">
          <Check size={17} />
          <span>{notice}</span>
          <button onClick={() => setNotice('')} aria-label="Dismiss notice">
            <X size={16} />
          </button>
        </div>
      )}

      {error && (
        <div className="sales-alert error">
          <AlertCircle size={17} />
          <span>{error}</span>
          <button onClick={() => setError('')} aria-label="Dismiss error">
            <X size={16} />
          </button>
        </div>
      )}

      <section className="sales-toolbar">
        <div className="sales-filter">
          <Search size={17} />
          <select
            aria-label="Filter by order status"
            value={statusFilter}
            onChange={(event) => {
              setPage(0)
              setStatusFilter(event.target.value)
            }}
          >
            <option value="">All statuses</option>
            <option value="DRAFT">Draft</option>
            <option value="CONFIRMED">Confirmed</option>
            <option value="INVOICED">Invoiced</option>
            <option value="CANCELLED">Cancelled</option>
          </select>
        </div>

        <button
          className="secondary-button"
          onClick={() => void loadOrders()}
          disabled={loading}
        >
          <RefreshCw size={16} />
          Refresh
        </button>
      </section>

      <section className="sales-table-card">
        {loading ? (
          <div className="sales-loading">
            <LoaderCircle className="spin" size={24} />
            <span>Loading sales orders…</span>
          </div>
        ) : orders.length === 0 ? (
          <div className="sales-empty">
            <div className="sales-empty-icon">
              <Search size={22} />
            </div>
            <h3>No sales orders found</h3>
            <p>Create a new order or change the status filter.</p>
          </div>
        ) : (
          <div className="sales-table-scroll">
            <table className="sales-table">
              <thead>
                <tr>
                  <th>Order</th>
                  <th>Customer</th>
                  <th>Order date</th>
                  <th>Status</th>
                  <th className="numeric">Total</th>
                  <th>Actions</th>
                </tr>
              </thead>
              <tbody>
                {orders.map((order) => (
                  <tr key={order.id}>
                    <td>
                      <strong>{order.orderNumber}</strong>
                    </td>
                    <td>{order.customerName}</td>
                    <td>{order.orderDate}</td>
                    <td>
                      <span
                        className={`order-status status-${order.status.toLowerCase()}`}
                      >
                        {statusLabel(order.status)}
                      </span>
                    </td>
                    <td className="numeric">
                      <strong>{currency(order.grandTotal)}</strong>
                    </td>
                    <td>
                      <div className="sales-row-actions">
                        <button
                          className="icon-button"
                          title="View order"
                          aria-label={`View ${order.orderNumber}`}
                          onClick={() => void openDetails(order)}
                        >
                          <Eye size={16} />
                        </button>
                        {order.status === 'DRAFT' && (
                          <button
                            className="icon-button"
                            title="Edit draft"
                            aria-label={`Edit ${order.orderNumber}`}
                            onClick={() => openEditForm(order)}
                          >
                            <Pencil size={16} />
                          </button>
                        )}
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}

        <div className="sales-pagination">
          <span>
            {pageData
              ? `${pageData.totalElements} order${pageData.totalElements === 1 ? '' : 's'}`
              : ' '}
          </span>
          <div>
            <button
              className="icon-button"
              aria-label="Previous page"
              disabled={loading || page === 0}
              onClick={() => setPage((current) => Math.max(0, current - 1))}
            >
              <ChevronLeft size={18} />
            </button>
            <span>
              Page {pageData ? pageData.number + 1 : page + 1}
              {pageData && pageData.totalPages > 0
                ? ` of ${pageData.totalPages}`
                : ''}
            </span>
            <button
              className="icon-button"
              aria-label="Next page"
              disabled={
                loading ||
                !pageData ||
                pageData.last ||
                page + 1 >= pageData.totalPages
              }
              onClick={() => setPage((current) => current + 1)}
            >
              <ChevronRight size={18} />
            </button>
          </div>
        </div>
      </section>

      {formOpen && (
        <div className="sales-modal-backdrop" role="presentation">
          <section
            className="sales-modal sales-order-form-modal"
            role="dialog"
            aria-modal="true"
            aria-labelledby="sales-form-title"
          >
            <div className="sales-modal-header">
              <div>
                <p className="eyebrow">
                  {editingOrder ? 'UPDATE DRAFT' : 'NEW ORDER'}
                </p>
                <h2 id="sales-form-title">
                  {editingOrder ? editingOrder.orderNumber : 'Create sales order'}
                </h2>
              </div>
              <button
                className="icon-button"
                onClick={() => setFormOpen(false)}
                aria-label="Close form"
              >
                <X size={18} />
              </button>
            </div>

            {lookupsLoading ? (
              <div className="sales-loading">
                <LoaderCircle className="spin" size={22} />
                Loading customers and products…
              </div>
            ) : (
              <form onSubmit={saveOrder}>
                {formError && (
                  <div className="sales-alert error">
                    <AlertCircle size={17} />
                    <span>{formError}</span>
                  </div>
                )}

                <div className="sales-form-grid">
                  <label>
                    Customer <span className="required">*</span>
                    <select
                      required
                      value={form.customerId}
                      onChange={(event) =>
                        setForm((current) => ({
                          ...current,
                          customerId: event.target.value,
                        }))
                      }
                    >
                      <option value="">Select customer</option>
                      {customers.map((customer) => (
                        <option key={customer.id} value={customer.id}>
                          {customer.name} ({customer.customerType})
                        </option>
                      ))}
                    </select>
                  </label>

                  <label>
                    Order date <span className="required">*</span>
                    <input
                      type="date"
                      required
                      value={form.orderDate}
                      onChange={(event) =>
                        setForm((current) => ({
                          ...current,
                          orderDate: event.target.value,
                        }))
                      }
                    />
                  </label>
                </div>

                <div className="sales-lines-heading">
                  <h3>Order items</h3>
                  <button
                    type="button"
                    className="secondary-button small"
                    onClick={addLine}
                  >
                    <Plus size={15} />
                    Add item
                  </button>
                </div>

                <div className="sales-form-lines">
                  {form.items.map((line, index) => {
                    const product = products.find(
                      (item) => item.id === line.productId,
                    )

                    return (
                      <div className="sales-form-line" key={index}>
                        <div className="sales-line-product">
                          <label>
                            Product <span className="required">*</span>
                            <select
                              required
                              value={line.productId}
                              onChange={(event) =>
                                updateLine(index, 'productId', event.target.value)
                              }
                            >
                              <option value="">Select product</option>
                              {products.map((item) => (
                                <option key={item.id} value={item.id}>
                                  {item.sku} — {item.name}
                                </option>
                              ))}
                            </select>
                          </label>
                          {product && (
                            <span className="sales-product-meta">
                              Unit: {product.uomCode} · GST: {product.gstRate}%
                            </span>
                          )}
                        </div>

                        <label>
                          Qty <span className="required">*</span>
                          <input
                            required
                            type="number"
                            min="0.001"
                            step="0.001"
                            value={line.quantity}
                            onChange={(event) =>
                              updateLine(index, 'quantity', event.target.value)
                            }
                          />
                        </label>

                        <label>
                          Unit price <span className="required">*</span>
                          <input
                            required
                            type="number"
                            min="0"
                            step="0.01"
                            value={line.unitSalePrice}
                            onChange={(event) =>
                              updateLine(
                                index,
                                'unitSalePrice',
                                event.target.value,
                              )
                            }
                          />
                        </label>

                        <button
                          type="button"
                          className="icon-button remove-line-button"
                          title="Remove item"
                          aria-label={`Remove item ${index + 1}`}
                          disabled={form.items.length === 1}
                          onClick={() => removeLine(index)}
                        >
                          <X size={16} />
                        </button>

                        <div className="sales-allocation-editor">
                          <div className="sales-allocation-heading">
                            <strong>Warehouse allocation</strong>
                            <button
                              type="button"
                              className="secondary-button small"
                              onClick={() => addAllocation(index)}
                              disabled={warehouses.length === 0}
                            >
                              <Plus size={14} />
                              Add warehouse
                            </button>
                          </div>

                          {line.allocations.map((allocation, allocationIndex) => (
                            <div
                              className="sales-allocation-row"
                              key={`${index}-${allocationIndex}`}
                            >
                              <label>
                                Warehouse
                                <select
                                  required
                                  value={allocation.warehouseId}
                                  onChange={(event) =>
                                    updateAllocation(
                                      index,
                                      allocationIndex,
                                      'warehouseId',
                                      event.target.value,
                                    )
                                  }
                                >
                                  <option value="">Select warehouse</option>
                                  {warehouses.map((warehouse) => (
                                    <option
                                      key={warehouse.id}
                                      value={warehouse.id}
                                      disabled={line.allocations.some(
                                        (other, otherIndex) =>
                                          otherIndex !== allocationIndex &&
                                          other.warehouseId === warehouse.id,
                                      )}
                                    >
                                      {warehouse.code} — {warehouse.name}
                                    </option>
                                  ))}
                                </select>
                              </label>

                              <label>
                                Allocated qty
                                <input
                                  required
                                  type="number"
                                  min="0.001"
                                  step="0.001"
                                  value={allocation.quantity}
                                  onChange={(event) =>
                                    updateAllocation(
                                      index,
                                      allocationIndex,
                                      'quantity',
                                      event.target.value,
                                    )
                                  }
                                />
                              </label>

                              <button
                                type="button"
                                className="icon-button"
                                title="Remove warehouse allocation"
                                aria-label={`Remove warehouse allocation ${allocationIndex + 1}`}
                                onClick={() =>
                                  removeAllocation(index, allocationIndex)
                                }
                              >
                                <X size={15} />
                              </button>
                            </div>
                          ))}

                          <p className="sales-allocation-total">
                            Allocated: {line.allocations.reduce(
                              (total, allocation) =>
                                total + (Number(allocation.quantity) || 0),
                              0,
                            )} / {line.quantity || '0'} {product?.uomCode || ''}
                          </p>
                        </div>
                      </div>
                    )
                  })}
                </div>

                <label className="sales-notes-field">
                  Notes
                  <textarea
                    rows={3}
                    maxLength={1000}
                    value={form.notes}
                    onChange={(event) =>
                      setForm((current) => ({
                        ...current,
                        notes: event.target.value,
                      }))
                    }
                    placeholder="Optional order notes"
                  />
                </label>

                <div className="sales-form-footer">
                  <p>GST and order totals are calculated by the backend.</p>
                  <div>
                    <button
                      type="button"
                      className="secondary-button"
                      onClick={() => setFormOpen(false)}
                      disabled={saving}
                    >
                      Close
                    </button>
                    <button
                      type="submit"
                      className="primary-button"
                      disabled={saving}
                    >
                      {saving ? (
                        <LoaderCircle className="spin" size={16} />
                      ) : (
                        <Check size={16} />
                      )}
                      {saving
                        ? 'Saving…'
                        : editingOrder
                          ? 'Update draft'
                          : 'Create draft'}
                    </button>
                  </div>
                </div>
              </form>
            )}
          </section>
        </div>
      )}

      {selectedOrder && (
        <div className="sales-modal-backdrop" role="presentation">
          <section
            className="sales-modal sales-detail-modal"
            role="dialog"
            aria-modal="true"
            aria-labelledby="sales-detail-title"
          >
            <div className="sales-modal-header">
              <div>
                <p className="eyebrow">SALES ORDER DETAILS</p>
                <h2 id="sales-detail-title">{selectedOrder.orderNumber}</h2>
              </div>
              <button
                className="icon-button"
                onClick={closeDetails}
                aria-label="Close details"
              >
                <X size={18} />
              </button>
            </div>

            {detailLoading ? (
              <div className="sales-loading">
                <LoaderCircle className="spin" size={22} />
                Loading order…
              </div>
            ) : (
              <>
                <div className="sales-detail-summary">
                  <div>
                    <span>Customer</span>
                    <strong>{selectedOrder.customerName}</strong>
                  </div>
                  <div>
                    <span>Order date</span>
                    <strong>{selectedOrder.orderDate}</strong>
                  </div>
                  <div>
                    <span>Status</span>
                    <strong>
                      <span
                        className={`order-status status-${selectedOrder.status.toLowerCase()}`}
                      >
                        {statusLabel(selectedOrder.status)}
                      </span>
                    </strong>
                  </div>
                </div>

                {selectedOrder.notes && (
                  <div className="sales-detail-notes">
                    <span>Notes</span>
                    <p>{selectedOrder.notes}</p>
                  </div>
                )}

                {selectedOrder.cancellationReason && (
                  <div className="sales-detail-notes">
                    <span>Cancellation reason</span>
                    <p>{selectedOrder.cancellationReason}</p>
                  </div>
                )}

                <div className="sales-table-scroll">
                  <table className="sales-table detail-items-table">
                    <thead>
                      <tr>
                        <th>Item</th>
                        <th className="numeric">Qty</th>
                        <th className="numeric">Price</th>
                        <th className="numeric">GST</th>
                        <th className="numeric">Line total</th>
                      </tr>
                    </thead>
                    <tbody>
                      {selectedOrder.items.map((item) => (
                        <tr key={item.id}>
                          <td>
                            <strong>{item.productName}</strong>
                            <small>{item.sku}</small>
                            <div className="sales-detail-allocations">
                              {(item.allocations || []).map((allocation) => (
                                <div
                                  className="sales-detail-allocation"
                                  key={allocation.id}
                                >
                                  <span>
                                    {allocation.warehouseCode} —{' '}
                                    {allocation.dispatchedQuantity} {item.uomCode}
                                  </span>
                                  {allocation.unitCostSnapshot !== null &&
                                    allocation.unitCostSnapshot !== undefined && (
                                      <small>
                                        Cost: {currency(allocation.unitCostSnapshot)}
                                        {' / unit'}
                                      </small>
                                    )}
                                </div>
                              ))}
                            </div>
                          </td>
                          <td className="numeric">
                            {item.quantity} {item.uomCode}
                          </td>
                          <td className="numeric">
                            {currency(item.unitSalePrice)}
                          </td>
                          <td className="numeric">
                            {currency(item.taxAmount)}
                          </td>
                          <td className="numeric">
                            <strong>{currency(item.lineTotal)}</strong>
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>

                <div className="sales-totals">
                  <div>
                    <span>Subtotal</span>
                    <strong>{currency(selectedOrder.subtotal)}</strong>
                  </div>
                  <div>
                    <span>GST</span>
                    <strong>{currency(selectedOrder.taxTotal)}</strong>
                  </div>
                  <div className="grand-total">
                    <span>Grand total</span>
                    <strong>{currency(selectedOrder.grandTotal)}</strong>
                  </div>
                </div>

                <div className="sales-detail-footer">
                  <button
                    className="secondary-button"
                    onClick={closeDetails}
                    disabled={actionLoading}
                  >
                    Close
                  </button>

                  {selectedOrder.status === 'DRAFT' && (
                    <>
                      <button
                        className="secondary-button"
                        onClick={() => {
                          openEditForm(selectedOrder)
                          closeDetails()
                        }}
                        disabled={actionLoading}
                      >
                        <Pencil size={16} />
                        Edit draft
                      </button>
                      <button
                        className="primary-button"
                        onClick={() => void confirmOrder(selectedOrder)}
                        disabled={actionLoading}
                      >
                        {actionLoading ? (
                          <LoaderCircle className="spin" size={16} />
                        ) : (
                          <Check size={16} />
                        )}
                        Confirm order
                      </button>
                    </>
                  )}

                  {isAdmin &&
                    (selectedOrder.status === 'DRAFT' ||
                      selectedOrder.status === 'CONFIRMED') && (
                      <button
                        className="danger-button"
                        onClick={() => void cancelOrder(selectedOrder)}
                        disabled={actionLoading}
                      >
                        Cancel order
                      </button>
                    )}
                </div>
              </>
            )}
          </section>
        </div>
      )}
    </div>
  )
}
