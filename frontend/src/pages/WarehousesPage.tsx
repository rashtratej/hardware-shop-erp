import { useCallback, useEffect, useMemo, useState } from 'react'
import type { FormEvent } from 'react'
import {
  AlertCircle,
  ArrowLeftRight,
  CheckCircle2,
  Eye,
  LoaderCircle,
  Plus,
  RefreshCw,
  Search,
  Warehouse as WarehouseIcon,
  X,
} from 'lucide-react'
import { api, type ApiResponse } from '../api/client'
import { getApiErrorMessage as getErrorMessage } from '../api/errors'
import { useAuth } from '../auth/AuthContext'
import './WarehousesPage.css'

interface Warehouse {
  id: string
  code: string
  name: string
  address: string | null
  active: boolean
  createdAt: string
  updatedAt: string
}

interface WarehouseStock {
  warehouseId: string
  warehouseCode: string
  productId: string
  sku: string
  productName: string
  uomCode: string
  quantityOnHand: number
  quantityReserved: number
  availableQuantity: number
  weightedAverageCost: number
  costInitialized: boolean
  updatedAt: string | null
}

interface Product {
  id: string
  sku: string
  name: string
  uomCode: string
  active: boolean
}

interface ProductPage {
  content: Product[]
  page: number
  size: number
  totalElements: number
  totalPages: number
}

interface TransferLine {
  id: string
  productId: string
  sku: string
  productName: string
  uomCode: string
  quantity: number
  unitCostSnapshot: number
  lineValue: number
}

interface StockTransfer {
  id: string
  transferNumber: string
  sourceWarehouseId: string
  sourceWarehouseCode: string
  sourceWarehouseName: string
  destinationWarehouseId: string
  destinationWarehouseCode: string
  destinationWarehouseName: string
  status: 'DRAFT' | 'COMPLETED' | 'CANCELLED' | 'REVERSED'
  note: string | null
  createdBy: string
  completedBy: string | null
  createdAt: string
  completedAt: string | null
  lines: TransferLine[]
  totalQuantity: number
  totalValue: number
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

interface TransferDraftLine {
  productId: string
  quantity: string
}

interface WarehouseForm {
  code: string
  name: string
  address: string
}

const emptyWarehouseForm: WarehouseForm = {
  code: '',
  name: '',
  address: '',
}

const emptyTransferLine: TransferDraftLine = {
  productId: '',
  quantity: '',
}



function formatQuantity(value: number): string {
  return new Intl.NumberFormat('en-IN', {
    maximumFractionDigits: 3,
  }).format(value)
}

function formatMoney(value: number): string {
  return new Intl.NumberFormat('en-IN', {
    style: 'currency',
    currency: 'INR',
    maximumFractionDigits: 2,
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

function statusClass(status: string): string {
  return status.toLowerCase()
}

export default function WarehousesPage() {
  const { user } = useAuth()
  const isAdmin = user?.role === 'ADMIN'

  const [warehouses, setWarehouses] = useState<Warehouse[]>([])
  const [selectedWarehouseId, setSelectedWarehouseId] = useState('')
  const [stock, setStock] = useState<WarehouseStock[]>([])
  const [stockSearch, setStockSearch] = useState('')
  const [stockSearchInput, setStockSearchInput] = useState('')
  const [warehouseLoading, setWarehouseLoading] = useState(true)
  const [stockLoading, setStockLoading] = useState(false)

  const [transfers, setTransfers] = useState<StockTransfer[]>([])
  const [transferPage, setTransferPage] = useState<PageData<StockTransfer> | null>(null)
  const [transferStatus, setTransferStatus] = useState('')
  const [transferWarehouseId, setTransferWarehouseId] = useState('')
  const [transferPageNumber, setTransferPageNumber] = useState(0)
  const [transferLoading, setTransferLoading] = useState(false)

  const [products, setProducts] = useState<Product[]>([])
  const [productsLoading, setProductsLoading] = useState(false)

  const [, setLoading] = useState(false)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')

  const [warehouseModalOpen, setWarehouseModalOpen] = useState(false)
  const [warehouseForm, setWarehouseForm] = useState(emptyWarehouseForm)
  const [warehouseSaving, setWarehouseSaving] = useState(false)
  const [warehouseFormError, setWarehouseFormError] = useState('')

  const [transferModalOpen, setTransferModalOpen] = useState(false)
  const [transferSourceId, setTransferSourceId] = useState('')
  const [transferDestinationId, setTransferDestinationId] = useState('')
  const [transferNote, setTransferNote] = useState('')
  const [transferLines, setTransferLines] = useState<TransferDraftLine[]>([
    emptyTransferLine,
  ])
  const [transferSaving, setTransferSaving] = useState(false)
  const [transferFormError, setTransferFormError] = useState('')

  const [selectedTransfer, setSelectedTransfer] = useState<StockTransfer | null>(null)
  const [transferDetailLoading, setTransferDetailLoading] = useState(false)
  const [transferActionLoading, setTransferActionLoading] = useState(false)

  const selectedWarehouse = useMemo(
    () => warehouses.find((warehouse) => warehouse.id === selectedWarehouseId) ?? null,
    [warehouses, selectedWarehouseId],
  )

  const loadWarehouses = useCallback(async () => {
    setWarehouseLoading(true)
    setError('')

    try {
      const response = await api.get<ApiResponse<Warehouse[]>>('/warehouses')
      const data = response.data.data

      setWarehouses(data)

      setSelectedWarehouseId((current) => {
        if (current && data.some((warehouse) => warehouse.id === current)) {
          return current
        }

        return data.find((warehouse) => warehouse.code === 'MAIN')?.id
          ?? data[0]?.id
          ?? ''
      })
    } catch (requestError) {
      setError(getErrorMessage(requestError))
    } finally {
      setWarehouseLoading(false)
    }
  }, [])

  const loadStock = useCallback(async () => {
    if (!selectedWarehouseId) {
      setStock([])
      return
    }

    setStockLoading(true)

    try {
      const response = await api.get<ApiResponse<WarehouseStock[]>>(
        `/warehouses/${selectedWarehouseId}/stock`,
        {
          params: {
            search: stockSearch || undefined,
          },
        },
      )
      setStock(response.data.data)
    } catch (requestError) {
      setError(getErrorMessage(requestError))
    } finally {
      setStockLoading(false)
    }
  }, [selectedWarehouseId, stockSearch])

  const loadTransfers = useCallback(async () => {
    setTransferLoading(true)

    try {
      const response = await api.get<ApiResponse<PageData<StockTransfer>>>(
        '/stock-transfers',
        {
          params: {
            page: transferPageNumber,
            size: 20,
            status: transferStatus || undefined,
            warehouseId: transferWarehouseId || undefined,
          },
        },
      )

      setTransfers(response.data.data.content)
      setTransferPage(response.data.data)
    } catch (requestError) {
      setError(getErrorMessage(requestError))
    } finally {
      setTransferLoading(false)
    }
  }, [transferPageNumber, transferStatus, transferWarehouseId])

  const loadProducts = useCallback(async () => {
    setProductsLoading(true)

    try {
      const response = await api.get<ApiResponse<ProductPage>>('/products', {
        params: {
          page: 0,
          size: 100,
          active: true,
          sortBy: 'name',
          direction: 'asc',
        },
      })

      setProducts(response.data.data.content)
    } catch (requestError) {
      setTransferFormError(getErrorMessage(requestError))
    } finally {
      setProductsLoading(false)
    }
  }, [])

  useEffect(() => {
    void Promise.resolve().then(() => loadWarehouses())
  }, [loadWarehouses])

  useEffect(() => {
    void Promise.resolve().then(() => loadStock())
  }, [loadStock])

  useEffect(() => {
    void Promise.resolve().then(() => loadTransfers())
  }, [loadTransfers])

  function applyStockSearch(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setStockSearch(stockSearchInput.trim())
  }

  async function refreshAll() {
    await Promise.all([loadWarehouses(), loadStock(), loadTransfers()])
  }

  function openWarehouseModal() {
    setWarehouseForm(emptyWarehouseForm)
    setWarehouseFormError('')
    setWarehouseModalOpen(true)
  }

  async function submitWarehouse(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setWarehouseSaving(true)
    setWarehouseFormError('')

    try {
      await api.post('/warehouses', {
        code: warehouseForm.code.trim(),
        name: warehouseForm.name.trim(),
        address: warehouseForm.address.trim() || null,
      })

      setWarehouseModalOpen(false)
      setWarehouseForm(emptyWarehouseForm)
      setNotice('Warehouse created successfully.')
      await loadWarehouses()
    } catch (requestError) {
      setWarehouseFormError(getErrorMessage(requestError))
    } finally {
      setWarehouseSaving(false)
    }
  }

  async function changeWarehouseStatus(warehouse: Warehouse) {
    const action = warehouse.active ? 'deactivate' : 'activate'
    const confirmed = window.confirm(
      `${warehouse.active ? 'Deactivate' : 'Activate'} warehouse ${warehouse.code}?`,
    )

    if (!confirmed) return

    setLoading(true)
    setError('')
    setNotice('')

    try {
      if (warehouse.active) {
        await api.delete(`/warehouses/${warehouse.id}`)
      } else {
        await api.patch(`/warehouses/${warehouse.id}/activate`)
      }

      setNotice(`Warehouse ${warehouse.code} ${action}d successfully.`)
      await loadWarehouses()
      await loadStock()
    } catch (requestError) {
      setError(getErrorMessage(requestError))
    } finally {
      setLoading(false)
    }
  }

  function openTransferModal() {
    const active = warehouses.filter((warehouse) => warehouse.active)
    setTransferSourceId(selectedWarehouse?.active ? selectedWarehouse.id : active[0]?.id ?? '')
    setTransferDestinationId(
      active.find((warehouse) => warehouse.id !== selectedWarehouseId)?.id ?? '',
    )
    setTransferNote('')
    setTransferLines([emptyTransferLine])
    setTransferFormError('')
    setTransferModalOpen(true)
    void loadProducts()
  }

  function updateTransferLine(
    index: number,
    field: keyof TransferDraftLine,
    value: string,
  ) {
    setTransferLines((current) =>
      current.map((line, lineIndex) =>
        lineIndex === index ? { ...line, [field]: value } : line,
      ),
    )
  }

  function addTransferLine() {
    setTransferLines((current) => [...current, emptyTransferLine])
  }

  function removeTransferLine(index: number) {
    setTransferLines((current) =>
      current.length === 1
        ? current
        : current.filter((_, lineIndex) => lineIndex !== index),
    )
  }

  async function submitTransfer(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()

    if (!transferSourceId || !transferDestinationId) {
      setTransferFormError('Select both source and destination warehouses.')
      return
    }

    if (transferSourceId === transferDestinationId) {
      setTransferFormError('Source and destination warehouses must be different.')
      return
    }

    const validLines = transferLines.filter(
      (line) => line.productId && Number(line.quantity) > 0,
    )

    if (validLines.length === 0) {
      setTransferFormError('Add at least one product with a positive quantity.')
      return
    }

    if (validLines.length !== transferLines.length) {
      setTransferFormError('Complete or remove every empty transfer line.')
      return
    }

    if (new Set(validLines.map((line) => line.productId)).size !== validLines.length) {
      setTransferFormError('A product can appear only once in a transfer.')
      return
    }

    setTransferSaving(true)
    setTransferFormError('')

    try {
      await api.post('/stock-transfers', {
        sourceWarehouseId: transferSourceId,
        destinationWarehouseId: transferDestinationId,
        note: transferNote.trim() || null,
        lines: validLines.map((line) => ({
          productId: line.productId,
          quantity: Number(line.quantity),
        })),
      })

      setTransferModalOpen(false)
      setNotice('Stock transfer draft created successfully.')
      setTransferPageNumber(0)
      await Promise.all([loadTransfers(), loadStock()])
    } catch (requestError) {
      setTransferFormError(getErrorMessage(requestError))
    } finally {
      setTransferSaving(false)
    }
  }

  async function openTransferDetail(transfer: StockTransfer) {
    setSelectedTransfer(transfer)
    setTransferDetailLoading(true)

    try {
      const response = await api.get<ApiResponse<StockTransfer>>(
        `/stock-transfers/${transfer.id}`,
      )
      setSelectedTransfer(response.data.data)
    } catch (requestError) {
      setError(getErrorMessage(requestError))
    } finally {
      setTransferDetailLoading(false)
    }
  }

  async function runTransferAction(
    transfer: StockTransfer,
    action: 'complete' | 'cancel' | 'reverse',
  ) {
    const messages = {
      complete: `Complete transfer ${transfer.transferNumber}? Stock will move from source to destination.`,
      cancel: `Cancel draft transfer ${transfer.transferNumber}?`,
      reverse: `Reverse transfer ${transfer.transferNumber}? This will move stock back to the source warehouse.`,
    }

    if (!window.confirm(messages[action])) return

    setTransferActionLoading(true)
    setError('')
    setNotice('')

    try {
      const response = await api.post<ApiResponse<StockTransfer>>(
        `/stock-transfers/${transfer.id}/${action}`,
      )

      setSelectedTransfer(response.data.data)
      setNotice(`Transfer ${transfer.transferNumber} ${action}d successfully.`)
      await Promise.all([loadTransfers(), loadStock()])
      await loadWarehouses()
    } catch (requestError) {
      setError(getErrorMessage(requestError))
    } finally {
      setTransferActionLoading(false)
    }
  }

  const activeWarehouses = warehouses.filter((warehouse) => warehouse.active)

  return (
    <section className="warehouses-page">
      <div className="page-heading warehouses-heading">
        <div>
          <p className="eyebrow">INVENTORY OPERATIONS</p>
          <h1>Warehouses & Transfers</h1>
          <p className="page-description">
            Manage warehouse locations, inspect stock by location and control
            inter-warehouse transfers.
          </p>
        </div>

        <div className="warehouse-heading-actions">
          <button
            type="button"
            className="warehouse-secondary-button"
            onClick={() => void refreshAll()}
            disabled={warehouseLoading || stockLoading || transferLoading}
          >
            <RefreshCw size={16} />
            Refresh
          </button>
          {isAdmin && (
            <>
              <button
                type="button"
                className="warehouse-secondary-button"
                onClick={openWarehouseModal}
              >
                <Plus size={16} />
                Add warehouse
              </button>
              <button
                type="button"
                className="warehouse-primary-button"
                onClick={openTransferModal}
                disabled={activeWarehouses.length < 2}
              >
                <ArrowLeftRight size={16} />
                New transfer
              </button>
            </>
          )}
        </div>
      </div>

      {notice && (
        <div className="warehouse-alert success">
          <CheckCircle2 size={17} />
          <span>{notice}</span>
          <button type="button" onClick={() => setNotice('')} aria-label="Dismiss">
            <X size={16} />
          </button>
        </div>
      )}

      {error && (
        <div className="warehouse-alert error">
          <AlertCircle size={17} />
          <span>{error}</span>
          <button type="button" onClick={() => setError('')} aria-label="Dismiss">
            <X size={16} />
          </button>
        </div>
      )}

      <div className="warehouse-summary-grid">
        <div className="warehouse-summary-card">
          <span>All warehouses</span>
          <strong>{warehouses.length}</strong>
        </div>
        <div className="warehouse-summary-card">
          <span>Active locations</span>
          <strong>{activeWarehouses.length}</strong>
        </div>
        <div className="warehouse-summary-card">
          <span>Transfer records</span>
          <strong>{transferPage?.totalElements ?? transfers.length}</strong>
        </div>
      </div>

      <section className="warehouse-panel">
        <div className="warehouse-panel-header">
          <div>
            <h2>Warehouse locations</h2>
            <p>Select a location to inspect its stock balances.</p>
          </div>
          <WarehouseIcon size={19} />
        </div>

        {warehouseLoading ? (
          <div className="warehouse-empty">
            <LoaderCircle className="warehouse-spin" size={20} />
            Loading warehouses...
          </div>
        ) : warehouses.length === 0 ? (
          <div className="warehouse-empty">No warehouses found.</div>
        ) : (
          <div className="warehouse-location-grid">
            {warehouses.map((warehouse) => (
                <div
                    key={warehouse.id}
                    className={`warehouse-location-card${selectedWarehouseId === warehouse.id ? ' selected' : ''}`}
                >
                  <button
                      type="button"
                      className="warehouse-location-select"
                      onClick={() => setSelectedWarehouseId(warehouse.id)}
                  >
                    <div className="warehouse-location-top">
                      <strong>{warehouse.code}</strong>
                      <span className={`warehouse-status ${warehouse.active ? 'active' : 'inactive'}`}>
          {warehouse.active ? 'Active' : 'Inactive'}
        </span>
                    </div>
                    <span className="warehouse-location-name">{warehouse.name}</span>
                    <span className="warehouse-location-address">
        {warehouse.address || 'No address recorded'}
      </span>
                  </button>

                  {isAdmin && warehouse.code !== 'MAIN' && (
                      <button
                          type="button"
                          className="warehouse-location-action"
                          onClick={() => void changeWarehouseStatus(warehouse)}
                      >
                        {warehouse.active ? 'Deactivate location' : 'Activate location'}
                      </button>
                  )}
                </div>
            ))}
          </div>
        )}
      </section>

      <section className="warehouse-panel">
        <div className="warehouse-panel-header">
          <div>
            <h2>{selectedWarehouse ? `${selectedWarehouse.name} stock` : 'Warehouse stock'}</h2>
            <p>
              {selectedWarehouse
                ? `${selectedWarehouse.code} · ${stock.length} product records`
                : 'Select a warehouse to view stock.'}
            </p>
          </div>
          <span className="warehouse-panel-tag">LOCATION BALANCES</span>
        </div>

        <form className="warehouse-search" onSubmit={applyStockSearch}>
          <Search size={17} />
          <input
            value={stockSearchInput}
            onChange={(event) => setStockSearchInput(event.target.value)}
            placeholder="Search product name or SKU..."
            aria-label="Search warehouse stock"
          />
          <button type="submit">Search</button>
        </form>

        <div className="warehouse-table-wrap">
          <table className="warehouse-table">
            <thead>
              <tr>
                <th>Product</th>
                <th>UOM</th>
                <th>On hand</th>
                <th>Reserved</th>
                <th>Available</th>
                <th>Weighted cost</th>
                <th>Cost status</th>
              </tr>
            </thead>
            <tbody>
              {stockLoading ? (
                <tr>
                  <td colSpan={7} className="warehouse-table-state">
                    <LoaderCircle className="warehouse-spin" size={20} />
                    Loading warehouse stock...
                  </td>
                </tr>
              ) : stock.length === 0 ? (
                <tr>
                  <td colSpan={7} className="warehouse-table-state">
                    No stock records found for this warehouse.
                  </td>
                </tr>
              ) : (
                stock.map((item) => (
                  <tr key={item.productId}>
                    <td>
                      <div className="warehouse-product-cell">
                        <strong>{item.productName}</strong>
                        <span>{item.sku}</span>
                      </div>
                    </td>
                    <td>{item.uomCode}</td>
                    <td className="warehouse-number">{formatQuantity(item.quantityOnHand)}</td>
                    <td className="warehouse-number">{formatQuantity(item.quantityReserved)}</td>
                    <td className="warehouse-number warehouse-available">
                      {formatQuantity(item.availableQuantity)}
                    </td>
                    <td className="warehouse-number">
                      {item.costInitialized ? formatMoney(item.weightedAverageCost) : '—'}
                    </td>
                    <td>
                      <span className={`warehouse-status ${item.costInitialized ? 'active' : 'inactive'}`}>
                        {item.costInitialized ? 'Initialized' : 'Unknown'}
                      </span>
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      </section>

      <section className="warehouse-panel">
        <div className="warehouse-panel-header">
          <div>
            <h2>Stock transfers</h2>
            <p>Track drafts, completed movements and reversals.</p>
          </div>
          <ArrowLeftRight size={19} />
        </div>

        <div className="warehouse-transfer-filters">
          <label>
            Status
            <select
              value={transferStatus}
              onChange={(event) => {
                setTransferPageNumber(0)
                setTransferStatus(event.target.value)
              }}
            >
              <option value="">All statuses</option>
              <option value="DRAFT">Draft</option>
              <option value="COMPLETED">Completed</option>
              <option value="CANCELLED">Cancelled</option>
              <option value="REVERSED">Reversed</option>
            </select>
          </label>

          <label>
            Warehouse
            <select
              value={transferWarehouseId}
              onChange={(event) => {
                setTransferPageNumber(0)
                setTransferWarehouseId(event.target.value)
              }}
            >
              <option value="">All warehouses</option>
              {warehouses.map((warehouse) => (
                <option key={warehouse.id} value={warehouse.id}>
                  {warehouse.code} — {warehouse.name}
                </option>
              ))}
            </select>
          </label>
        </div>

        <div className="warehouse-table-wrap">
          <table className="warehouse-table">
            <thead>
              <tr>
                <th>Transfer</th>
                <th>Source</th>
                <th>Destination</th>
                <th>Lines</th>
                <th>Quantity</th>
                <th>Value / estimate</th>
                <th>Status</th>
                <th>Created</th>
                <th>Details</th>
              </tr>
            </thead>
            <tbody>
              {transferLoading ? (
                <tr>
                  <td colSpan={9} className="warehouse-table-state">
                    <LoaderCircle className="warehouse-spin" size={20} />
                    Loading transfers...
                  </td>
                </tr>
              ) : transfers.length === 0 ? (
                <tr>
                  <td colSpan={9} className="warehouse-table-state">
                    No stock transfers found.
                  </td>
                </tr>
              ) : (
                transfers.map((transfer) => (
                  <tr key={transfer.id}>
                    <td><strong>{transfer.transferNumber}</strong></td>
                    <td>{transfer.sourceWarehouseCode}</td>
                    <td>{transfer.destinationWarehouseCode}</td>
                    <td className="warehouse-number">{transfer.lines.length}</td>
                    <td className="warehouse-number">{formatQuantity(transfer.totalQuantity)}</td>
                    <td className="warehouse-number">{formatMoney(transfer.totalValue)}</td>
                    <td>
                      <span className={`warehouse-status ${statusClass(transfer.status)}`}>
                        {transfer.status}
                      </span>
                    </td>
                    <td>{formatDate(transfer.createdAt)}</td>
                    <td>
                      <button
                        type="button"
                        className="warehouse-icon-button"
                        onClick={() => void openTransferDetail(transfer)}
                        aria-label={`View ${transfer.transferNumber}`}
                      >
                        <Eye size={16} />
                      </button>
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>

        <div className="warehouse-pagination">
          <span>
            Page {(transferPage?.number ?? 0) + 1} of{' '}
            {Math.max(transferPage?.totalPages ?? 1, 1)}
          </span>
          <div>
            <button
              type="button"
              disabled={transferLoading || !transferPage || transferPage.first}
              onClick={() => setTransferPageNumber((current) => Math.max(0, current - 1))}
            >
              Previous
            </button>
            <button
              type="button"
              disabled={transferLoading || !transferPage || transferPage.last}
              onClick={() => setTransferPageNumber((current) => current + 1)}
            >
              Next
            </button>
          </div>
        </div>
      </section>

      {warehouseModalOpen && (
        <div className="warehouse-modal-backdrop" role="presentation">
          <div className="warehouse-modal" role="dialog" aria-modal="true">
            <div className="warehouse-modal-header">
              <div>
                <p className="eyebrow">LOCATION SETUP</p>
                <h2>Add warehouse</h2>
              </div>
              <button
                type="button"
                className="warehouse-close-button"
                onClick={() => setWarehouseModalOpen(false)}
                disabled={warehouseSaving}
                aria-label="Close"
              >
                <X size={19} />
              </button>
            </div>

            {warehouseFormError && (
              <div className="warehouse-alert error">
                <AlertCircle size={17} />
                {warehouseFormError}
              </div>
            )}

            <form className="warehouse-form" onSubmit={submitWarehouse}>
              <label>
                Warehouse code *
                <input
                  value={warehouseForm.code}
                  onChange={(event) =>
                    setWarehouseForm((current) => ({ ...current, code: event.target.value }))
                  }
                  placeholder="e.g. WH-02"
                  maxLength={30}
                  required
                />
              </label>
              <label>
                Warehouse name *
                <input
                  value={warehouseForm.name}
                  onChange={(event) =>
                    setWarehouseForm((current) => ({ ...current, name: event.target.value }))
                  }
                  placeholder="e.g. Secondary Storage"
                  maxLength={120}
                  required
                />
              </label>
              <label>
                Address
                <textarea
                  value={warehouseForm.address}
                  onChange={(event) =>
                    setWarehouseForm((current) => ({ ...current, address: event.target.value }))
                  }
                  rows={3}
                  maxLength={1000}
                  placeholder="Warehouse address"
                />
              </label>
              <div className="warehouse-form-actions">
                <button
                  type="button"
                  className="warehouse-secondary-button"
                  onClick={() => setWarehouseModalOpen(false)}
                  disabled={warehouseSaving}
                >
                  Cancel
                </button>
                <button
                  type="submit"
                  className="warehouse-primary-button"
                  disabled={warehouseSaving}
                >
                  {warehouseSaving ? <LoaderCircle className="warehouse-spin" size={16} /> : <Plus size={16} />}
                  Create warehouse
                </button>
              </div>
            </form>
          </div>
        </div>
      )}

      {transferModalOpen && (
        <div className="warehouse-modal-backdrop" role="presentation">
          <div className="warehouse-modal warehouse-transfer-modal" role="dialog" aria-modal="true">
            <div className="warehouse-modal-header">
              <div>
                <p className="eyebrow">INVENTORY MOVEMENT</p>
                <h2>Create stock transfer</h2>
                <p>Costs are captured from the source warehouse during completion.</p>
              </div>
              <button
                type="button"
                className="warehouse-close-button"
                onClick={() => setTransferModalOpen(false)}
                disabled={transferSaving}
                aria-label="Close"
              >
                <X size={19} />
              </button>
            </div>

            {transferFormError && (
              <div className="warehouse-alert error">
                <AlertCircle size={17} />
                {transferFormError}
              </div>
            )}

            <form className="warehouse-form" onSubmit={submitTransfer}>
              <div className="warehouse-form-grid">
                <label>
                  Source warehouse *
                  <select
                    value={transferSourceId}
                    onChange={(event) => setTransferSourceId(event.target.value)}
                    required
                  >
                    <option value="">Select source</option>
                    {activeWarehouses.map((warehouse) => (
                      <option key={warehouse.id} value={warehouse.id}>
                        {warehouse.code} — {warehouse.name}
                      </option>
                    ))}
                  </select>
                </label>
                <label>
                  Destination warehouse *
                  <select
                    value={transferDestinationId}
                    onChange={(event) => setTransferDestinationId(event.target.value)}
                    required
                  >
                    <option value="">Select destination</option>
                    {activeWarehouses.map((warehouse) => (
                      <option
                        key={warehouse.id}
                        value={warehouse.id}
                        disabled={warehouse.id === transferSourceId}
                      >
                        {warehouse.code} — {warehouse.name}
                      </option>
                    ))}
                  </select>
                </label>
              </div>

              <div className="warehouse-transfer-lines-header">
                <strong>Products</strong>
                <button type="button" onClick={addTransferLine}>
                  <Plus size={15} />
                  Add line
                </button>
              </div>

              {productsLoading ? (
                <div className="warehouse-empty">
                  <LoaderCircle className="warehouse-spin" size={18} />
                  Loading products...
                </div>
              ) : (
                <div className="warehouse-transfer-lines">
                  {transferLines.map((line, index) => (
                    <div className="warehouse-transfer-line" key={index}>
                      <label>
                        Product *
                        <select
                          value={line.productId}
                          onChange={(event) =>
                            updateTransferLine(index, 'productId', event.target.value)
                          }
                          required
                        >
                          <option value="">Select product</option>
                          {products.map((product) => (
                            <option
                              key={product.id}
                              value={product.id}
                              disabled={transferLines.some(
                                (other, otherIndex) =>
                                  otherIndex !== index && other.productId === product.id,
                              )}
                            >
                              {product.name} ({product.sku})
                            </option>
                          ))}
                        </select>
                      </label>
                      <label>
                        Quantity *
                        <input
                          type="number"
                          min="0.001"
                          step="0.001"
                          value={line.quantity}
                          onChange={(event) =>
                            updateTransferLine(index, 'quantity', event.target.value)
                          }
                          required
                        />
                      </label>
                      <button
                        type="button"
                        className="warehouse-remove-line"
                        onClick={() => removeTransferLine(index)}
                        disabled={transferLines.length === 1}
                        aria-label={`Remove line ${index + 1}`}
                      >
                        <X size={17} />
                      </button>
                    </div>
                  ))}
                </div>
              )}

              <label>
                Note
                <textarea
                  value={transferNote}
                  onChange={(event) => setTransferNote(event.target.value)}
                  rows={2}
                  maxLength={2000}
                  placeholder="Reason or transfer instructions"
                />
              </label>

              <div className="warehouse-form-actions">
                <button
                  type="button"
                  className="warehouse-secondary-button"
                  onClick={() => setTransferModalOpen(false)}
                  disabled={transferSaving}
                >
                  Cancel
                </button>
                <button
                  type="submit"
                  className="warehouse-primary-button"
                  disabled={transferSaving || productsLoading}
                >
                  {transferSaving ? <LoaderCircle className="warehouse-spin" size={16} /> : <ArrowLeftRight size={16} />}
                  Create draft
                </button>
              </div>
            </form>
          </div>
        </div>
      )}

      {selectedTransfer && (
        <div className="warehouse-modal-backdrop" role="presentation">
          <div className="warehouse-modal warehouse-detail-modal" role="dialog" aria-modal="true">
            <div className="warehouse-modal-header">
              <div>
                <p className="eyebrow">TRANSFER DETAILS</p>
                <h2>{selectedTransfer.transferNumber}</h2>
                <span className={`warehouse-status ${statusClass(selectedTransfer.status)}`}>
                  {selectedTransfer.status}
                </span>
              </div>
              <button
                type="button"
                className="warehouse-close-button"
                onClick={() => setSelectedTransfer(null)}
                disabled={transferActionLoading}
                aria-label="Close"
              >
                <X size={19} />
              </button>
            </div>

            {transferDetailLoading ? (
              <div className="warehouse-empty">
                <LoaderCircle className="warehouse-spin" size={20} />
                Loading transfer details...
              </div>
            ) : (
              <>
                <div className="warehouse-transfer-summary">
                  <div>
                    <span>Source</span>
                    <strong>{selectedTransfer.sourceWarehouseCode} — {selectedTransfer.sourceWarehouseName}</strong>
                  </div>
                  <div>
                    <span>Destination</span>
                    <strong>{selectedTransfer.destinationWarehouseCode} — {selectedTransfer.destinationWarehouseName}</strong>
                  </div>
                  <div>
                    <span>Created</span>
                    <strong>{formatDate(selectedTransfer.createdAt)}</strong>
                  </div>
                  <div>
                    <span>Completed</span>
                    <strong>{formatDate(selectedTransfer.completedAt)}</strong>
                  </div>
                </div>

                <div className="warehouse-table-wrap">
                  <table className="warehouse-table">
                    <thead>
                      <tr>
                        <th>Product</th>
                        <th>Quantity</th>
                        <th>Unit cost</th>
                        <th>Line value</th>
                      </tr>
                    </thead>
                    <tbody>
                      {selectedTransfer.lines.map((line) => (
                        <tr key={line.id}>
                          <td>
                            <div className="warehouse-product-cell">
                              <strong>{line.productName}</strong>
                              <span>{line.sku}</span>
                            </div>
                          </td>
                          <td className="warehouse-number">
                            {formatQuantity(line.quantity)} {line.uomCode}
                          </td>
                          <td className="warehouse-number">{formatMoney(line.unitCostSnapshot)}</td>
                          <td className="warehouse-number">{formatMoney(line.lineValue)}</td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>

                <div className="warehouse-transfer-total">
                  <span>
                    {selectedTransfer.status === 'DRAFT'
                      ? 'Estimated value · Total quantity:'
                      : 'Transfer value · Total quantity:'}{' '}
                    {formatQuantity(selectedTransfer.totalQuantity)}
                  </span>
                  <strong>{formatMoney(selectedTransfer.totalValue)}</strong>
                </div>
                {selectedTransfer.status === 'DRAFT' && (
                  <p className="warehouse-transfer-note">
                    Estimated using the source warehouse cost captured when this draft was created.
                    The final cost is recalculated from source stock when the transfer is completed.
                  </p>
                )}

                {selectedTransfer.note && (
                  <p className="warehouse-transfer-note">{selectedTransfer.note}</p>
                )}

                {isAdmin && (
                  <div className="warehouse-form-actions">
                    {selectedTransfer.status === 'DRAFT' && (
                      <>
                        <button
                          type="button"
                          className="warehouse-secondary-button"
                          onClick={() => void runTransferAction(selectedTransfer, 'cancel')}
                          disabled={transferActionLoading}
                        >
                          Cancel draft
                        </button>
                        <button
                          type="button"
                          className="warehouse-primary-button"
                          onClick={() => void runTransferAction(selectedTransfer, 'complete')}
                          disabled={transferActionLoading}
                        >
                          {transferActionLoading ? <LoaderCircle className="warehouse-spin" size={16} /> : <CheckCircle2 size={16} />}
                          Complete transfer
                        </button>
                      </>
                    )}
                    {selectedTransfer.status === 'COMPLETED' && (
                      <button
                        type="button"
                        className="warehouse-secondary-button"
                        onClick={() => void runTransferAction(selectedTransfer, 'reverse')}
                        disabled={transferActionLoading}
                      >
                        {transferActionLoading ? <LoaderCircle className="warehouse-spin" size={16} /> : <ArrowLeftRight size={16} />}
                        Reverse transfer
                      </button>
                    )}
                  </div>
                )}
              </>
            )}
          </div>
        </div>
      )}
    </section>
  )
}
