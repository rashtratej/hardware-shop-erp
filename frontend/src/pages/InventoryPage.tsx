import { useCallback, useEffect, useState } from 'react'
import type { FormEvent } from 'react'
import { AxiosError } from 'axios'
import {
  AlertCircle,
  ArrowDownToLine,
  ArrowUpFromLine,
  ChevronLeft,
  ChevronRight,
  ClipboardList,
  LoaderCircle,
  RefreshCw,
  Search,
  SlidersHorizontal,
  X,
} from 'lucide-react'
import { api, type ApiResponse } from '../api/client'
import { useAuth } from '../auth/AuthContext'
import './InventoryPage.css'

interface InventoryItem {
  productId: string
  sku: string
  productName: string
  uomCode: string
  quantityOnHand: number
  quantityReserved: number
  availableQuantity: number
  reorderLevel: number
  lowStock: boolean
  updatedAt: string | null
}

interface PageData<T> {
  content: T[]
  number: number
  size: number
  totalElements: number
  totalPages: number
  first: boolean
  last: boolean
}

interface StockMovement {
  id: string
  productId: string
  sku: string
  movementType: string
  quantityChange: number
  referenceType: string | null
  referenceId: string | null
  notes: string | null
  createdBy: string | null
  createdAt: string
}

type StockAction = 'IN' | 'OUT' | 'ADJUSTMENT'

interface StockForm {
  quantity: string
  referenceType: string
  referenceId: string
  notes: string
}

const emptyForm: StockForm = {
  quantity: '',
  referenceType: '',
  referenceId: '',
  notes: '',
}

function getErrorMessage(error: unknown): string {
  if (error instanceof AxiosError) {
    const data = error.response?.data as
      | { message?: string; errors?: Record<string, string> }
      | undefined

    if (data?.errors && Object.keys(data.errors).length > 0) {
      return Object.values(data.errors).join(' ')
    }

    return data?.message || error.message || 'Request failed.'
  }

  return error instanceof Error
    ? error.message
    : 'An unexpected error occurred.'
}

function formatQuantity(value: number): string {
  return new Intl.NumberFormat('en-IN', {
    maximumFractionDigits: 3,
  }).format(value)
}

function formatDate(value: string | null): string {
  if (!value) return '—'

  const date = new Date(value)

  if (Number.isNaN(date.getTime())) return '—'

  return new Intl.DateTimeFormat('en-IN', {
    dateStyle: 'medium',
    timeStyle: 'short',
  }).format(date)
}

function actionLabel(action: StockAction): string {
  if (action === 'IN') return 'Stock in'
  if (action === 'OUT') return 'Stock out'
  return 'Adjust stock'
}

export default function InventoryPage() {
  const { user } = useAuth()
  const isAdmin = user?.role === 'ADMIN'

  const [items, setItems] = useState<InventoryItem[]>([])
  const [pageData, setPageData] = useState<PageData<InventoryItem> | null>(null)

  const [searchInput, setSearchInput] = useState('')
  const [search, setSearch] = useState('')
  const [lowStockOnly, setLowStockOnly] = useState(false)
  const [page, setPage] = useState(0)

  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')

  const [selectedItem, setSelectedItem] = useState<InventoryItem | null>(null)
  const [stockAction, setStockAction] = useState<StockAction | null>(null)
  const [form, setForm] = useState<StockForm>(emptyForm)
  const [saving, setSaving] = useState(false)
  const [formError, setFormError] = useState('')

  const [historyItem, setHistoryItem] = useState<InventoryItem | null>(null)
  const [movements, setMovements] = useState<StockMovement[]>([])
  const [movementPage, setMovementPage] =
    useState<PageData<StockMovement> | null>(null)
  const [movementPageNumber, setMovementPageNumber] = useState(0)
  const [movementLoading, setMovementLoading] = useState(false)
  const [movementError, setMovementError] = useState('')

  const loadInventory = useCallback(async () => {
    setLoading(true)
    setError('')

    try {
      const response = await api.get<ApiResponse<PageData<InventoryItem>>>(
        '/inventory',
        {
          params: {
            page,
            size: 20,
            search: search || undefined,
            lowStock: lowStockOnly,
          },
        },
      )

      setPageData(response.data.data)
      setItems(response.data.data.content)
    } catch (requestError) {
      setError(getErrorMessage(requestError))
    } finally {
      setLoading(false)
    }
  }, [page, search, lowStockOnly])

  useEffect(() => {
    void Promise.resolve().then(() => loadInventory())
  }, [loadInventory])

  function applySearch(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setPage(0)
    setSearch(searchInput.trim())
  }

  function openStockModal(item: InventoryItem, action: StockAction) {
    setSelectedItem(item)
    setStockAction(action)
    setForm(emptyForm)
    setFormError('')
  }

  function closeStockModal() {
    if (saving) return

    setSelectedItem(null)
    setStockAction(null)
    setForm(emptyForm)
    setFormError('')
  }

  function updateForm<K extends keyof StockForm>(
    field: K,
    value: StockForm[K],
  ) {
    setForm((current) => ({ ...current, [field]: value }))
  }

  async function submitStockAction(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()

    if (!selectedItem || !stockAction) return

    const quantity = Number(form.quantity)

    if (!Number.isFinite(quantity) || quantity <= 0) {
      setFormError('Enter a quantity greater than zero.')
      return
    }

    if (stockAction === 'ADJUSTMENT' && selectedItem.availableQuantity + quantity < 0) {
      setFormError(
        'This adjustment would result in a negative available quantity.',
      )
      return
    }

    setSaving(true)
    setFormError('')
    setError('')
    setNotice('')

    const payload = {
      productId: selectedItem.productId,
      ...(stockAction === 'ADJUSTMENT'
        ? { quantityChange: quantity }
        : { quantity }),
      referenceType: form.referenceType.trim() || null,
      referenceId: form.referenceId.trim() || null,
      notes: form.notes.trim() || null,
    }

    const endpoint =
      stockAction === 'IN'
        ? '/inventory/stock-in'
        : stockAction === 'OUT'
          ? '/inventory/stock-out'
          : '/inventory/adjustments'

    try {
      await api.post(endpoint, payload)

      setNotice(`${actionLabel(stockAction)} completed successfully.`)
      setSelectedItem(null)
      setStockAction(null)
      setForm(emptyForm)
      await loadInventory()
    } catch (requestError) {
      setFormError(getErrorMessage(requestError))
    } finally {
      setSaving(false)
    }
  }

  const loadMovements = useCallback(
    async (item: InventoryItem, requestedPage: number) => {
      setMovementLoading(true)
      setMovementError('')

      try {
        const response = await api.get<
          ApiResponse<PageData<StockMovement>>
        >(`/inventory/${item.productId}/movements`, {
          params: {
            page: requestedPage,
            size: 10,
          },
        })

        setMovements(response.data.data.content)
        setMovementPage(response.data.data)
        setMovementPageNumber(requestedPage)
      } catch (requestError) {
        setMovementError(getErrorMessage(requestError))
      } finally {
        setMovementLoading(false)
      }
    },
    [],
  )

  function openHistory(item: InventoryItem) {
    setHistoryItem(item)
    setMovements([])
    setMovementPage(null)
    setMovementPageNumber(0)
    void loadMovements(item, 0)
  }

  function closeHistory() {
    setHistoryItem(null)
    setMovements([])
    setMovementPage(null)
    setMovementError('')
  }

  return (
    <section className="inventory-page">
      <div className="page-heading inventory-heading">
        <div>
          <p className="eyebrow">STOCK CONTROL</p>
          <h1>Inventory</h1>
          <p className="page-description">
            Review stock balances, monitor reorder levels and record stock
            movements.
          </p>
        </div>

        <button
          type="button"
          className="inventory-secondary-button"
          onClick={() => void loadInventory()}
          disabled={loading}
        >
          {loading ? (
            <LoaderCircle size={16} className="inventory-spin" />
          ) : (
            <RefreshCw size={16} />
          )}
          Refresh
        </button>
      </div>

      {notice && (
        <div className="inventory-alert success">
          <span>{notice}</span>
          <button type="button" onClick={() => setNotice('')} aria-label="Dismiss">
            <X size={16} />
          </button>
        </div>
      )}

      {error && (
        <div className="inventory-alert error">
          <AlertCircle size={17} />
          <span>{error}</span>
        </div>
      )}

      <div className="inventory-toolbar">
        <form className="inventory-search" onSubmit={applySearch}>
          <Search size={17} />
          <input
            value={searchInput}
            onChange={(event) => setSearchInput(event.target.value)}
            placeholder="Search SKU or product name..."
            aria-label="Search inventory"
          />
          <button type="submit">Search</button>
        </form>

        <label className="inventory-filter">
          <SlidersHorizontal size={16} />
          <input
            type="checkbox"
            checked={lowStockOnly}
            onChange={(event) => {
              setPage(0)
              setLowStockOnly(event.target.checked)
            }}
          />
          Low stock only
        </label>
      </div>

      <div className="inventory-table-card">
        <div className="inventory-table-header">
          <div>
            <h2>Stock balances</h2>
            <p>
              {pageData
                ? `${pageData.totalElements} product${pageData.totalElements === 1 ? '' : 's'}`
                : 'Loading inventory...'}
            </p>
          </div>
          <span className="inventory-table-caption">MAIN WAREHOUSE</span>
        </div>

        <div className="inventory-table-wrap">
          <table className="inventory-table">
            <thead>
              <tr>
                <th>Product</th>
                <th>UOM</th>
                <th>On hand</th>
                <th>Reserved</th>
                <th>Available</th>
                <th>Reorder level</th>
                <th>Status</th>
                <th>Actions</th>
              </tr>
            </thead>
            <tbody>
              {loading ? (
                <tr>
                  <td colSpan={8} className="inventory-table-state">
                    <LoaderCircle size={20} className="inventory-spin" />
                    Loading inventory...
                  </td>
                </tr>
              ) : items.length === 0 ? (
                <tr>
                  <td colSpan={8} className="inventory-table-state">
                    No inventory records found. Change your search or filter.
                  </td>
                </tr>
              ) : (
                items.map((item) => (
                  <tr key={item.productId}>
                    <td>
                      <div className="inventory-product-cell">
                        <strong>{item.productName}</strong>
                        <span>{item.sku}</span>
                      </div>
                    </td>
                    <td>{item.uomCode}</td>
                    <td className="inventory-number">
                      {formatQuantity(item.quantityOnHand)}
                    </td>
                    <td className="inventory-number">
                      {formatQuantity(item.quantityReserved)}
                    </td>
                    <td className="inventory-number inventory-available">
                      {formatQuantity(item.availableQuantity)}
                    </td>
                    <td className="inventory-number">
                      {formatQuantity(item.reorderLevel)}
                    </td>
                    <td>
                      <span
                        className={`inventory-status ${item.lowStock ? 'low' : 'healthy'}`}
                      >
                        {item.lowStock ? 'Low stock' : 'In stock'}
                      </span>
                    </td>
                    <td>
                      <div className="inventory-row-actions">
                        <button
                          type="button"
                          className="inventory-action-button"
                          title="Movement history"
                          aria-label={`Movement history for ${item.productName}`}
                          onClick={() => openHistory(item)}
                        >
                          <ClipboardList size={16} />
                        </button>

                        {isAdmin && (
                          <>
                            <button
                              type="button"
                              className="inventory-action-button stock-in"
                              title="Stock in"
                              aria-label={`Stock in ${item.productName}`}
                              onClick={() => openStockModal(item, 'IN')}
                            >
                              <ArrowDownToLine size={16} />
                            </button>
                            <button
                              type="button"
                              className="inventory-action-button stock-out"
                              title="Stock out"
                              aria-label={`Stock out ${item.productName}`}
                              onClick={() => openStockModal(item, 'OUT')}
                            >
                              <ArrowUpFromLine size={16} />
                            </button>
                            <button
                              type="button"
                              className="inventory-adjust-button"
                              onClick={() => openStockModal(item, 'ADJUSTMENT')}
                            >
                              Adjust
                            </button>
                          </>
                        )}
                      </div>
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>

        <div className="inventory-pagination">
          <span>
            Page {pageData ? pageData.number + 1 : 1} of{' '}
            {pageData ? Math.max(pageData.totalPages, 1) : 1}
          </span>
          <div>
            <button
              type="button"
              className="inventory-page-button"
              disabled={loading || !pageData || pageData.first}
              onClick={() => setPage((current) => Math.max(current - 1, 0))}
              aria-label="Previous page"
            >
              <ChevronLeft size={17} />
            </button>
            <button
              type="button"
              className="inventory-page-button"
              disabled={loading || !pageData || pageData.last}
              onClick={() => setPage((current) => current + 1)}
              aria-label="Next page"
            >
              <ChevronRight size={17} />
            </button>
          </div>
        </div>
      </div>

      {stockAction && selectedItem && (
        <div className="inventory-modal-backdrop" role="presentation">
          <div
            className="inventory-modal"
            role="dialog"
            aria-modal="true"
            aria-labelledby="inventory-stock-modal-title"
          >
            <div className="inventory-modal-header">
              <div>
                <p className="eyebrow">STOCK TRANSACTION</p>
                <h2 id="inventory-stock-modal-title">
                  {actionLabel(stockAction)}
                </h2>
                <p>
                  {selectedItem.productName} · {selectedItem.sku}
                </p>
              </div>
              <button
                type="button"
                className="inventory-close-button"
                onClick={closeStockModal}
                disabled={saving}
                aria-label="Close"
              >
                <X size={19} />
              </button>
            </div>

            <div className="inventory-current-stock">
              <span>Current on hand</span>
              <strong>
                {formatQuantity(selectedItem.quantityOnHand)}{' '}
                {selectedItem.uomCode}
              </strong>
              <span>Available: {formatQuantity(selectedItem.availableQuantity)}</span>
            </div>

            {formError && (
              <div className="inventory-alert error">
                <AlertCircle size={17} />
                <span>{formError}</span>
              </div>
            )}

            <form className="inventory-form" onSubmit={submitStockAction}>
              <label>
                {stockAction === 'ADJUSTMENT'
                  ? 'Adjustment quantity (positive or negative) *'
                  : `Quantity (${selectedItem.uomCode}) *`}
                <input
                  type="number"
                  step="0.001"
                  value={form.quantity}
                  onChange={(event) => updateForm('quantity', event.target.value)}
                  placeholder={
                    stockAction === 'ADJUSTMENT' ? 'e.g. -2 or 5' : 'Enter quantity'
                  }
                  required
                />
              </label>

              <label>
                Reference type
                <input
                  value={form.referenceType}
                  onChange={(event) =>
                    updateForm('referenceType', event.target.value)
                  }
                  placeholder="e.g. MANUAL, DAMAGE, COUNT"
                  maxLength={100}
                />
              </label>

              <label>
                Reference ID
                <input
                  value={form.referenceId}
                  onChange={(event) =>
                    updateForm('referenceId', event.target.value)
                  }
                  placeholder="Optional reference number"
                  maxLength={100}
                />
              </label>

              <label>
                Notes
                <textarea
                  value={form.notes}
                  onChange={(event) => updateForm('notes', event.target.value)}
                  placeholder="Reason or additional details"
                  rows={3}
                  maxLength={500}
                />
              </label>

              <div className="inventory-form-actions">
                <button
                  type="button"
                  className="inventory-secondary-button"
                  onClick={closeStockModal}
                  disabled={saving}
                >
                  Cancel
                </button>
                <button
                  type="submit"
                  className="inventory-primary-button"
                  disabled={saving}
                >
                  {saving && <LoaderCircle size={16} className="inventory-spin" />}
                  {saving ? 'Saving...' : actionLabel(stockAction)}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}

      {historyItem && (
        <div className="inventory-modal-backdrop" role="presentation">
          <div
            className="inventory-modal inventory-history-modal"
            role="dialog"
            aria-modal="true"
            aria-labelledby="inventory-history-title"
          >
            <div className="inventory-modal-header">
              <div>
                <p className="eyebrow">STOCK LEDGER</p>
                <h2 id="inventory-history-title">Movement history</h2>
                <p>
                  {historyItem.productName} · {historyItem.sku}
                </p>
              </div>
              <button
                type="button"
                className="inventory-close-button"
                onClick={closeHistory}
                aria-label="Close"
              >
                <X size={19} />
              </button>
            </div>

            {movementError && (
              <div className="inventory-alert error">
                <AlertCircle size={17} />
                <span>{movementError}</span>
              </div>
            )}

            <div className="inventory-history-table-wrap">
              <table className="inventory-history-table">
                <thead>
                  <tr>
                    <th>Date</th>
                    <th>Type</th>
                    <th>Change</th>
                    <th>Reference</th>
                    <th>Notes</th>
                  </tr>
                </thead>
                <tbody>
                  {movementLoading ? (
                    <tr>
                      <td colSpan={5} className="inventory-table-state">
                        <LoaderCircle size={20} className="inventory-spin" />
                        Loading movements...
                      </td>
                    </tr>
                  ) : movements.length === 0 ? (
                    <tr>
                      <td colSpan={5} className="inventory-table-state">
                        No movements found for this product.
                      </td>
                    </tr>
                  ) : (
                    movements.map((movement) => (
                      <tr key={movement.id}>
                        <td>{formatDate(movement.createdAt)}</td>
                        <td>{movement.movementType}</td>
                        <td
                          className={
                            movement.quantityChange >= 0
                              ? 'movement-positive'
                              : 'movement-negative'
                          }
                        >
                          {movement.quantityChange > 0 ? '+' : ''}
                          {formatQuantity(movement.quantityChange)}
                        </td>
                        <td>
                          {movement.referenceType || '—'}
                          {movement.referenceId
                            ? ` · ${movement.referenceId}`
                            : ''}
                        </td>
                        <td>{movement.notes || '—'}</td>
                      </tr>
                    ))
                  )}
                </tbody>
              </table>
            </div>

            <div className="inventory-pagination">
              <span>
                {movementPage
                  ? `${movementPage.totalElements} movement${movementPage.totalElements === 1 ? '' : 's'}`
                  : 'Movement history'}
              </span>
              <div>
                <button
                  type="button"
                  className="inventory-page-button"
                  disabled={
                    movementLoading || !movementPage || movementPage.first
                  }
                  onClick={() => void loadMovements(historyItem, movementPageNumber - 1)}
                  aria-label="Previous movement page"
                >
                  <ChevronLeft size={17} />
                </button>
                <button
                  type="button"
                  className="inventory-page-button"
                  disabled={
                    movementLoading || !movementPage || movementPage.last
                  }
                  onClick={() => void loadMovements(historyItem, movementPageNumber + 1)}
                  aria-label="Next movement page"
                >
                  <ChevronRight size={17} />
                </button>
              </div>
            </div>
          </div>
        </div>
      )}
    </section>
  )
}
