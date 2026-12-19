import { useCallback, useEffect, useMemo, useState } from 'react'
import type { FormEvent } from 'react'
import {
  AlertCircle,
  CheckCircle2,
  Eye,
  LoaderCircle,
  Plus,
  RefreshCw,
  X,
} from 'lucide-react'
import { api, type ApiResponse } from '../api/client'
import { getApiErrorMessage } from '../api/errors'
import { useAuth } from '../auth/AuthContext'
import './GoodsReceiptsPage.css'

interface Page<T> {
  content: T[]
  totalPages: number
  totalElements: number
  number: number
  size: number
}

interface PurchaseOrderItem {
  id: string
  productId: string
  sku: string
  productName: string
  uomCode: string
  orderedQuantity: number
  receivedQuantity: number
  outstandingQuantity: number
  unitCost: number
  gstRate: number
}

interface PurchaseOrder {
  id: string
  poNumber: string
  supplierId: string
  supplierName: string
  orderDate: string
  expectedDeliveryDate: string | null
  status: string
  grandTotal: number
  items: PurchaseOrderItem[]
}

interface Warehouse {
  id: string
  code: string
  name: string
  active: boolean
}

interface GoodsReceiptAllocation {
  id: string
  warehouseId: string
  warehouseCode: string
  warehouseName: string
  allocatedQuantity: number
  unitCostSnapshot: number
}

interface GoodsReceiptItem {
  id: string
  purchaseOrderItemId: string
  productId: string
  sku: string
  productName: string
  uomCode: string
  receivedQuantity: number
  allocations: GoodsReceiptAllocation[]
}

interface GoodsReceipt {
  id: string
  receiptNumber: string
  purchaseOrderId: string
  poNumber: string
  receiptDate: string
  supplierDeliveryNote: string | null
  notes: string | null
  createdAt: string
  items: GoodsReceiptItem[]
}

interface AllocationDraft {
  warehouseId: string
  quantity: string
}

interface ReceiptLineDraft {
  purchaseOrderItemId: string
  receivedQuantity: string
  allocations: AllocationDraft[]
}

interface ReceiptForm {
  receiptDate: string
  supplierDeliveryNote: string
  notes: string
  lines: ReceiptLineDraft[]
}

const today = () => new Date().toISOString().slice(0, 10)

const emptyForm = (): ReceiptForm => ({
  receiptDate: today(),
  supplierDeliveryNote: '',
  notes: '',
  lines: [],
})

function quantity(value: number | string): string {
  return new Intl.NumberFormat('en-IN', {
    maximumFractionDigits: 3,
  }).format(Number(value))
}

function money(value: number | string): string {
  return new Intl.NumberFormat('en-IN', {
    style: 'currency',
    currency: 'INR',
    maximumFractionDigits: 2,
  }).format(Number(value) || 0)
}

function dateText(value: string | null | undefined): string {
  if (!value) return '—'
  const date = new Date(`${value.slice(0, 10)}T00:00:00`)
  return Number.isNaN(date.getTime()) ? '—' : date.toLocaleDateString('en-IN')
}

export default function GoodsReceiptsPage() {
  const { user } = useAuth()
  const isAdmin = user?.role === 'ADMIN'

  const [orders, setOrders] = useState<PurchaseOrder[]>([])
  const [warehouses, setWarehouses] = useState<Warehouse[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const [statusFilter, setStatusFilter] = useState('')

  const [selectedOrder, setSelectedOrder] = useState<PurchaseOrder | null>(null)
  const [receipts, setReceipts] = useState<GoodsReceipt[]>([])
  const [receiptsLoading, setReceiptsLoading] = useState(false)

  const [createOpen, setCreateOpen] = useState(false)
  const [form, setForm] = useState<ReceiptForm>(emptyForm())
  const [saving, setSaving] = useState(false)
  const [formError, setFormError] = useState('')

  const [detail, setDetail] = useState<GoodsReceipt | null>(null)
  const [detailLoading, setDetailLoading] = useState(false)

  const loadOrders = useCallback(async () => {
    setLoading(true)
    setError('')

    try {
      const params = new URLSearchParams({
        page: '0',
        size: '100',
      })

      if (statusFilter) params.set('status', statusFilter)

      const response = await api.get<ApiResponse<Page<PurchaseOrder>>>(
        `/purchase-orders?${params.toString()}`,
      )

      setOrders(
        (response.data.data.content ?? []).filter((order) =>
          ['APPROVED', 'PARTIALLY_RECEIVED', 'RECEIVED'].includes(order.status),
        ),
      )
    } catch (requestError) {
      setError(getApiErrorMessage(requestError))
    } finally {
      setLoading(false)
    }
  }, [statusFilter])

  const loadWarehouses = useCallback(async () => {
    try {
      const response = await api.get<ApiResponse<Warehouse[]>>(
        '/warehouses?activeOnly=true',
      )
      setWarehouses(response.data.data ?? [])
    } catch (requestError) {
      setError(getApiErrorMessage(requestError))
    }
  }, [])

  useEffect(() => {
    void Promise.resolve().then(() => loadOrders())
  }, [loadOrders])

  useEffect(() => {
    void Promise.resolve().then(() => loadWarehouses())
  }, [loadWarehouses])

  const loadReceipts = useCallback(async (orderId: string) => {
    setReceiptsLoading(true)
    setReceipts([])

    try {
      const response = await api.get<ApiResponse<GoodsReceipt[]>>(
        `/purchase-orders/${orderId}/goods-receipts`,
      )
      setReceipts(response.data.data ?? [])
    } catch (requestError) {
      setError(getApiErrorMessage(requestError))
    } finally {
      setReceiptsLoading(false)
    }
  }, [])

  const openOrder = useCallback(async (order: PurchaseOrder) => {
    setSelectedOrder(order)
    setError('')
    await loadReceipts(order.id)
  }, [loadReceipts])

  const openCreate = useCallback(() => {
    if (!selectedOrder) return

    setForm({
      ...emptyForm(),
      lines: selectedOrder.items
        .filter((item) => Number(item.outstandingQuantity) > 0)
        .map((item) => ({
          purchaseOrderItemId: item.id,
          receivedQuantity: '',
          allocations: [{
            warehouseId: warehouses.find((warehouse) => warehouse.code === 'MAIN')?.id ?? '',
            quantity: '',
          }],
        })),
    })

    setFormError('')
    setCreateOpen(true)
  }, [selectedOrder, warehouses])

  const outstandingItems = useMemo(
    () => selectedOrder?.items.filter(
      (item) => Number(item.outstandingQuantity) > 0,
    ) ?? [],
    [selectedOrder],
  )

  async function openReceiptDetail(receiptId: string) {
    setDetailLoading(true)
    setDetail(null)

    try {
      const response = await api.get<ApiResponse<GoodsReceipt>>(
        `/goods-receipts/${receiptId}`,
      )
      setDetail(response.data.data)
    } catch (requestError) {
      setError(getApiErrorMessage(requestError))
    } finally {
      setDetailLoading(false)
    }
  }

  function updateLine(
    index: number,
    field: 'receivedQuantity',
    value: string,
  ) {
    setForm((current) => ({
      ...current,
      lines: current.lines.map((line, lineIndex) =>
        lineIndex === index ? { ...line, [field]: value } : line,
      ),
    }))
  }

  function updateAllocation(
    lineIndex: number,
    allocationIndex: number,
    field: keyof AllocationDraft,
    value: string,
  ) {
    setForm((current) => ({
      ...current,
      lines: current.lines.map((line, index) => {
        if (index !== lineIndex) return line

        return {
          ...line,
          allocations: line.allocations.map((allocation, allocationIndexCurrent) =>
            allocationIndexCurrent === allocationIndex
              ? { ...allocation, [field]: value }
              : allocation,
          ),
        }
      }),
    }))
  }

  function addAllocation(lineIndex: number) {
    setForm((current) => ({
      ...current,
      lines: current.lines.map((line, index) =>
        index === lineIndex
          ? {
              ...line,
              allocations: [
                ...line.allocations,
                { warehouseId: '', quantity: '' },
              ],
            }
          : line,
      ),
    }))
  }

  function removeAllocation(lineIndex: number, allocationIndex: number) {
    setForm((current) => ({
      ...current,
      lines: current.lines.map((line, index) =>
        index === lineIndex
          ? {
              ...line,
              allocations: line.allocations.filter(
                (_, allocationIndexCurrent) =>
                  allocationIndexCurrent !== allocationIndex,
              ),
            }
          : line,
      ),
    }))
  }

  async function submitReceipt(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()

    if (!selectedOrder) return

    setFormError('')

    const submittedLines = form.lines.filter(
      (line) => Number(line.receivedQuantity) > 0,
    )

    if (submittedLines.length === 0) {
      setFormError('Enter a received quantity for at least one purchase order item.')
      return
    }

    for (const line of submittedLines) {
      const poItem = selectedOrder.items.find(
        (item) => item.id === line.purchaseOrderItemId,
      )

      if (!poItem) {
        setFormError('A selected purchase order item could not be found.')
        return
      }

      const received = Number(line.receivedQuantity)

      if (!Number.isFinite(received) || received <= 0) {
        setFormError(`Enter a valid received quantity for ${poItem.sku}.`)
        return
      }

      if (received > Number(poItem.outstandingQuantity)) {
        setFormError(
          `${poItem.sku}: received quantity exceeds outstanding quantity (${quantity(poItem.outstandingQuantity)} ${poItem.uomCode}).`,
        )
        return
      }

      if (line.allocations.length === 0) {
        setFormError(`${poItem.sku}: add at least one warehouse allocation.`)
        return
      }

      const warehouseIds = line.allocations.map(
        (allocation) => allocation.warehouseId,
      )

      if (warehouseIds.some((id) => !id) || new Set(warehouseIds).size !== warehouseIds.length) {
        setFormError(`${poItem.sku}: select a different warehouse for each allocation.`)
        return
      }

      if (line.allocations.some(
        (allocation) => !Number.isFinite(Number(allocation.quantity))
          || Number(allocation.quantity) <= 0,
      )) {
        setFormError(`${poItem.sku}: every allocation quantity must be greater than zero.`)
        return
      }

      const allocated = line.allocations.reduce(
        (sum, allocation) => sum + Number(allocation.quantity),
        0,
      )

      if (Math.abs(allocated - received) > 0.000001) {
        setFormError(
          `${poItem.sku}: warehouse allocations total ${quantity(allocated)}, but received quantity is ${quantity(received)}.`,
        )
        return
      }
    }

    setSaving(true)

    try {
      const response = await api.post<ApiResponse<GoodsReceipt>>(
        `/purchase-orders/${selectedOrder.id}/goods-receipts`,
        {
          receiptDate: form.receiptDate,
          supplierDeliveryNote: form.supplierDeliveryNote.trim() || null,
          notes: form.notes.trim() || null,
          items: submittedLines.map((line) => ({
            purchaseOrderItemId: line.purchaseOrderItemId,
            receivedQuantity: Number(line.receivedQuantity),
            allocations: line.allocations.map((allocation) => ({
              warehouseId: allocation.warehouseId,
              quantity: Number(allocation.quantity),
            })),
          })),
        },
      )

      setCreateOpen(false)
      setNotice(`Goods receipt ${response.data.data.receiptNumber} created successfully.`)
      setForm(emptyForm())

      await Promise.all([
        loadOrders(),
        loadReceipts(selectedOrder.id),
      ])

      const refreshedOrder = await api.get<ApiResponse<PurchaseOrder>>(
        `/purchase-orders/${selectedOrder.id}`,
      )
      setSelectedOrder(refreshedOrder.data.data)
    } catch (requestError) {
      setFormError(getApiErrorMessage(requestError))
    } finally {
      setSaving(false)
    }
  }

  return (
    <main className="goods-receipts-page">
      <header className="gr-header">
        <div>
          <h1>Goods Receipts</h1>
          <p>Receive approved purchase orders into one or more warehouses.</p>
        </div>
        <button className="gr-button secondary" onClick={() => void loadOrders()} disabled={loading}>
          <RefreshCw size={16} />
          Refresh
        </button>
      </header>

      {error && <div className="gr-alert error" role="alert"><AlertCircle size={17} />{error}</div>}
      {notice && <div className="gr-alert success" role="status"><CheckCircle2 size={17} />{notice}<button onClick={() => setNotice('')} aria-label="Dismiss"><X size={15} /></button></div>}

      <section className="gr-filters">
        <label>
          Purchase order status
          <select value={statusFilter} onChange={(event) => setStatusFilter(event.target.value)}>
            <option value="">All receivable orders</option>
            <option value="APPROVED">Approved</option>
            <option value="PARTIALLY_RECEIVED">Partially received</option>
            <option value="RECEIVED">Fully received</option>
          </select>
        </label>
      </section>

      <section className="gr-panel">
        <div className="gr-panel-heading">
          <div>
            <h2>Purchase orders</h2>
            <p>Select an order to inspect receipts and outstanding quantities.</p>
          </div>
          <span>{orders.length} orders</span>
        </div>

        <div className="gr-table-wrap">
          <table className="gr-table">
            <thead>
              <tr>
                <th>PO number</th>
                <th>Supplier</th>
                <th>Order date</th>
                <th>Expected delivery</th>
                <th>Status</th>
                <th>Outstanding lines</th>
                <th>Total</th>
                <th />
              </tr>
            </thead>
            <tbody>
              {loading && <tr><td colSpan={8} className="gr-empty"><LoaderCircle size={18} className="gr-spin" />Loading purchase orders…</td></tr>}
              {!loading && orders.length === 0 && <tr><td colSpan={8} className="gr-empty">No receivable purchase orders found.</td></tr>}
              {!loading && orders.map((order) => (
                <tr key={order.id} className={selectedOrder?.id === order.id ? 'selected' : ''}>
                  <td><strong>{order.poNumber}</strong></td>
                  <td>{order.supplierName}</td>
                  <td>{dateText(order.orderDate)}</td>
                  <td>{dateText(order.expectedDeliveryDate)}</td>
                  <td><span className={`gr-status ${order.status.toLowerCase()}`}>{order.status.replace('_', ' ')}</span></td>
                  <td>{order.items.filter((item) => Number(item.outstandingQuantity) > 0).length}</td>
                  <td>{money(order.grandTotal)}</td>
                  <td><button className="gr-button secondary small" onClick={() => void openOrder(order)}><Eye size={15} />View</button></td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </section>

      {selectedOrder && (
        <section className="gr-panel">
          <div className="gr-panel-heading">
            <div>
              <h2>{selectedOrder.poNumber}</h2>
              <p>{selectedOrder.supplierName} · {selectedOrder.status.replace('_', ' ')}</p>
            </div>
            <div className="gr-heading-actions">
              {isAdmin && selectedOrder.status !== 'RECEIVED' && (
                <button className="gr-button" onClick={openCreate} disabled={warehouses.length === 0}>
                  <Plus size={16} />Create goods receipt
                </button>
              )}
              <button className="gr-button secondary icon-only" onClick={() => { setSelectedOrder(null); setReceipts([]) }} aria-label="Close purchase order"><X size={17} /></button>
            </div>
          </div>

          <div className="gr-table-wrap">
            <table className="gr-table">
              <thead><tr><th>Product</th><th>Ordered</th><th>Received</th><th>Outstanding</th><th>Unit cost</th></tr></thead>
              <tbody>
                {selectedOrder.items.map((item) => (
                  <tr key={item.id}>
                    <td><strong>{item.productName}</strong><small>{item.sku}</small></td>
                    <td>{quantity(item.orderedQuantity)} {item.uomCode}</td>
                    <td>{quantity(item.receivedQuantity)} {item.uomCode}</td>
                    <td>{quantity(item.outstandingQuantity)} {item.uomCode}</td>
                    <td>{money(item.unitCost)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>

          <h3 className="gr-subheading">Receipt history</h3>
          <div className="gr-table-wrap">
            <table className="gr-table">
              <thead><tr><th>Receipt number</th><th>Receipt date</th><th>Delivery note</th><th>Items</th><th /></tr></thead>
              <tbody>
                {receiptsLoading && <tr><td colSpan={5} className="gr-empty">Loading receipts…</td></tr>}
                {!receiptsLoading && receipts.length === 0 && <tr><td colSpan={5} className="gr-empty">No goods receipts recorded for this order.</td></tr>}
                {!receiptsLoading && receipts.map((receipt) => (
                  <tr key={receipt.id}>
                    <td><strong>{receipt.receiptNumber}</strong></td>
                    <td>{dateText(receipt.receiptDate)}</td>
                    <td>{receipt.supplierDeliveryNote || '—'}</td>
                    <td>{receipt.items?.length ?? 0}</td>
                    <td><button className="gr-button secondary small" onClick={() => void openReceiptDetail(receipt.id)}><Eye size={15} />Details</button></td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </section>
      )}

      {createOpen && selectedOrder && (
        <div className="gr-overlay">
          <section className="gr-modal gr-modal-wide">
            <header className="gr-modal-header">
              <div>
                <h2>Create goods receipt</h2>
                <p>{selectedOrder.poNumber} · {selectedOrder.supplierName}</p>
              </div>
              <button className="gr-close" onClick={() => setCreateOpen(false)} aria-label="Close"><X size={19} /></button>
            </header>

            <form className="gr-form" onSubmit={submitReceipt}>
              <div className="gr-form-grid">
                <label>Receipt date
                  <input type="date" required value={form.receiptDate} onChange={(event) => setForm((current) => ({ ...current, receiptDate: event.target.value }))} />
                </label>
                <label>Supplier delivery note
                  <input maxLength={100} value={form.supplierDeliveryNote} onChange={(event) => setForm((current) => ({ ...current, supplierDeliveryNote: event.target.value }))} />
                </label>
              </div>

              <div className="gr-form-section">
                <div className="gr-panel-heading">
                  <div><h3>Items to receive</h3><p>Enter the quantity received and split it across warehouses.</p></div>
                </div>

                {outstandingItems.map((item) => {
                  const lineIndex = form.lines.findIndex((line) => line.purchaseOrderItemId === item.id)
                  const line = form.lines[lineIndex]
                  if (!line) return null

                  return (
                    <div className="gr-receipt-line" key={item.id}>
                      <div className="gr-line-heading">
                        <div><strong>{item.productName}</strong><small>{item.sku} · {item.uomCode}</small></div>
                        <span>Outstanding: {quantity(item.outstandingQuantity)} {item.uomCode}</span>
                      </div>

                      <label className="gr-received-field">Received quantity
                        <input
                          type="number"
                          min="0"
                          max={item.outstandingQuantity}
                          step="0.001"
                          value={line.receivedQuantity}
                          onChange={(event) => updateLine(lineIndex, 'receivedQuantity', event.target.value)}
                          placeholder="0"
                        />
                      </label>

                      <div className="gr-allocation-heading">
                        <strong>Warehouse allocations</strong>
                        <button type="button" className="gr-text-button" onClick={() => addAllocation(lineIndex)}><Plus size={14} />Add warehouse</button>
                      </div>

                      {line.allocations.map((allocation, allocationIndex) => (
                        <div className="gr-allocation-row" key={`${item.id}-${allocationIndex}`}>
                          <label>Warehouse
                            <select
                              value={allocation.warehouseId}
                              onChange={(event) => updateAllocation(lineIndex, allocationIndex, 'warehouseId', event.target.value)}
                            >
                              <option value="">Choose warehouse</option>
                              {warehouses
                                .filter((warehouse) =>
                                  warehouse.id === allocation.warehouseId
                                  || !line.allocations.some(
                                    (other, index) => index !== allocationIndex
                                      && other.warehouseId === warehouse.id,
                                  ),
                                )
                                .map((warehouse) => (
                                  <option key={warehouse.id} value={warehouse.id}>{warehouse.code} · {warehouse.name}</option>
                                ))}
                            </select>
                          </label>
                          <label>Allocated quantity
                            <input
                              type="number"
                              min="0.001"
                              step="0.001"
                              value={allocation.quantity}
                              onChange={(event) => updateAllocation(lineIndex, allocationIndex, 'quantity', event.target.value)}
                            />
                          </label>
                          <button
                            type="button"
                            className="gr-remove-allocation"
                            onClick={() => removeAllocation(lineIndex, allocationIndex)}
                            disabled={line.allocations.length === 1}
                            aria-label="Remove allocation"
                          ><X size={16} /></button>
                        </div>
                      ))}

                      <div className="gr-allocation-total">
                        Allocated: {quantity(line.allocations.reduce((sum, allocation) => sum + (Number(allocation.quantity) || 0), 0))}
                        {' / '}
                        Received: {quantity(Number(line.receivedQuantity) || 0)}
                        {' '}{item.uomCode}
                      </div>
                    </div>
                  )
                })}
              </div>

              <label>Notes
                <textarea rows={3} maxLength={1000} value={form.notes} onChange={(event) => setForm((current) => ({ ...current, notes: event.target.value }))} />
              </label>

              {formError && <div className="gr-alert error" role="alert"><AlertCircle size={17} />{formError}</div>}

              <div className="gr-modal-actions">
                <button type="button" className="gr-button secondary" onClick={() => setCreateOpen(false)}>Cancel</button>
                <button type="submit" className="gr-button" disabled={saving}>
                  {saving ? <><LoaderCircle size={16} className="gr-spin" />Creating…</> : 'Create goods receipt'}
                </button>
              </div>
            </form>
          </section>
        </div>
      )}

      {(detail || detailLoading) && (
        <div className="gr-overlay">
          <section className="gr-modal gr-modal-wide">
            <header className="gr-modal-header">
              <div><h2>Goods receipt details</h2><p>{detail?.receiptNumber ?? 'Loading receipt…'}</p></div>
              <button className="gr-close" onClick={() => setDetail(null)} aria-label="Close"><X size={19} /></button>
            </header>

            {detailLoading && <p>Loading receipt details…</p>}

            {detail && (
              <>
                <div className="gr-detail-summary">
                  <div><span>Purchase order</span><strong>{detail.poNumber}</strong></div>
                  <div><span>Receipt date</span><strong>{dateText(detail.receiptDate)}</strong></div>
                  <div><span>Delivery note</span><strong>{detail.supplierDeliveryNote || '—'}</strong></div>
                </div>

                <div className="gr-table-wrap">
                  <table className="gr-table">
                    <thead><tr><th>Product</th><th>Received</th><th>Warehouse</th><th>Unit cost</th></tr></thead>
                    <tbody>
                      {detail.items.map((item) => item.allocations.map((allocation) => (
                        <tr key={allocation.id}>
                          <td><strong>{item.productName}</strong><small>{item.sku}</small></td>
                          <td>{quantity(allocation.allocatedQuantity)} {item.uomCode}</td>
                          <td>{allocation.warehouseCode} · {allocation.warehouseName}</td>
                          <td>{money(allocation.unitCostSnapshot)}</td>
                        </tr>
                      )))}
                    </tbody>
                  </table>
                </div>

                {detail.notes && <p className="gr-notes">{detail.notes}</p>}
              </>
            )}

            <div className="gr-modal-actions">
              <button className="gr-button secondary" onClick={() => setDetail(null)}>Close</button>
            </div>
          </section>
        </div>
      )}
    </main>
  )
}
