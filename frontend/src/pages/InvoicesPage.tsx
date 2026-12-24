import { useCallback, useEffect, useState } from 'react'
import { AxiosError } from 'axios'
import {
  AlertCircle,
  Ban,
  ChevronLeft,
  ChevronRight,
  Eye,
  FileText,
  LoaderCircle,
  Printer,
  RefreshCw,
  X,
} from 'lucide-react'
import { api } from '../api/client'
import type { ApiResponse } from '../api/client'
import { useAuth } from '../auth/AuthContext'
import './InvoicesPage.css'

interface Page<T> {
  content: T[]
  number: number
  size: number
  totalElements: number
  totalPages: number
  first: boolean
  last: boolean
}

interface InvoiceListItem {
  id: string
  invoiceNumber: string
  financialYear: string
  documentStatus: string
  invoiceDate: string
  salesOrderId: string | null
  customerName: string
  grandTotal: number
}

interface InvoiceLine {
  id: string
  lineNumber: number
  sku: string
  productName: string
  hsnCode: string
  uomCode: string
  quantity: number
  unitSalePrice: number
  discountAmount: number
  taxableValue: number
  gstRate: number
  cgstAmount: number
  sgstAmount: number
  igstAmount: number
  lineTotal: number
}

interface Invoice {
  id: string
  invoiceNumber: string
  financialYear: string
  documentStatus: string
  invoiceDate: string
  salesOrderId: string
  sellerName: string
  sellerGstin: string | null
  sellerAddress: string
  sellerStateCode: string
  customerName: string
  customerGstin: string | null
  customerAddress: string
  placeOfSupplyStateCode: string
  subtotal: number
  discountTotal: number
  taxableTotal: number
  cgstTotal: number
  sgstTotal: number
  igstTotal: number
  grandTotal: number
  lines: InvoiceLine[]
}

interface ConfirmedOrder {
  id: string
  orderNumber: string
  customerName: string
  grandTotal: number
  status: string
}

const currency = (value: number) =>
  new Intl.NumberFormat('en-IN', {
    style: 'currency',
    currency: 'INR',
    maximumFractionDigits: 2,
  }).format(value || 0)

const dateLabel = (value: string) =>
  value ? new Date(value).toLocaleDateString('en-IN') : '—'

const getErrorMessage = (error: unknown): string => {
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

export default function InvoicesPage() {
  const { user } = useAuth()
  const [page, setPage] = useState(0)
  const [pageData, setPageData] = useState<Page<InvoiceListItem> | null>(null)
  const [invoices, setInvoices] = useState<InvoiceListItem[]>([])
  const [orders, setOrders] = useState<ConfirmedOrder[]>([])
  const [loading, setLoading] = useState(true)
  const [ordersLoading, setOrdersLoading] = useState(true)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const [issuingOrderId, setIssuingOrderId] = useState('')
  const [voidingInvoiceId, setVoidingInvoiceId] = useState('')
  const [selectedInvoice, setSelectedInvoice] = useState<Invoice | null>(null)
  const [detailLoading, setDetailLoading] = useState(false)
  const [detailError, setDetailError] = useState('')

  const loadInvoices = useCallback(async () => {
    setLoading(true)
    setError('')

    try {
      const response = await api.get<ApiResponse<Page<InvoiceListItem>>>(
        '/invoices',
        { params: { page, size: 20, sort: 'invoiceDate,desc' } },
      )

      setPageData(response.data.data)
      setInvoices(response.data.data.content)
    } catch (requestError) {
      setError(getErrorMessage(requestError))
    } finally {
      setLoading(false)
    }
  }, [page])

  const loadConfirmedOrders = useCallback(async () => {
    setOrdersLoading(true)

    try {
      const response = await api.get<ApiResponse<Page<ConfirmedOrder>>>(
        '/sales-orders',
        { params: { status: 'CONFIRMED', page: 0, size: 100 } },
      )

      setOrders(response.data.data.content)
    } catch (requestError) {
      setError(getErrorMessage(requestError))
    } finally {
      setOrdersLoading(false)
    }
  }, [])

  useEffect(() => {
    void Promise.resolve().then(() => loadInvoices())
  }, [loadInvoices])

  useEffect(() => {
    void Promise.resolve().then(() => loadConfirmedOrders())
  }, [loadConfirmedOrders])

  const openInvoice = async (invoiceId: string) => {
    setDetailLoading(true)
    setDetailError('')
    setSelectedInvoice(null)

    try {
      const response = await api.get<ApiResponse<Invoice>>(
        `/invoices/${invoiceId}`,
      )
      setSelectedInvoice(response.data.data)
    } catch (requestError) {
      setDetailError(getErrorMessage(requestError))
    } finally {
      setDetailLoading(false)
    }
  }

  const issueInvoice = async (order: ConfirmedOrder) => {
    const accepted = window.confirm(
      `Issue an invoice for sales order ${order.orderNumber} (${currency(order.grandTotal)})?`,
    )

    if (!accepted) return

    setIssuingOrderId(order.id)
    setError('')
    setNotice('')

    try {
      const response = await api.post<ApiResponse<Invoice>>(
        `/invoices/from-sales-order/${order.id}`,
      )

      setNotice(
        `Invoice ${response.data.data.invoiceNumber} issued successfully.`,
      )

      await Promise.all([loadInvoices(), loadConfirmedOrders()])
      await openInvoice(response.data.data.id)
    } catch (requestError) {
      setError(getErrorMessage(requestError))
    } finally {
      setIssuingOrderId('')
    }
  }

  const voidInvoice = async () => {
    if (
      user?.role !== 'ADMIN' ||
      !selectedInvoice ||
      selectedInvoice.documentStatus !== 'ISSUED'
    ) {
      return
    }

    const enteredReason = window.prompt(
      `Enter the reason for voiding invoice ${selectedInvoice.invoiceNumber}:`,
    )

    if (enteredReason === null) return

    const reason = enteredReason.trim()

    if (!reason) {
      setDetailError('A reason is required to void an invoice.')
      return
    }

    if (reason.length > 500) {
      setDetailError('Void reason cannot exceed 500 characters.')
      return
    }

    const accepted = window.confirm(
      `Void invoice ${selectedInvoice.invoiceNumber}? This action will also post the accounting reversal when applicable.`,
    )

    if (!accepted) return

    setVoidingInvoiceId(selectedInvoice.id)
    setDetailError('')
    setNotice('')

    try {
      const response = await api.post<ApiResponse<Invoice>>(
        `/invoices/${selectedInvoice.id}/void`,
        { reason },
      )

      setSelectedInvoice(response.data.data)
      setNotice(`Invoice ${response.data.data.invoiceNumber} voided successfully.`)
      await loadInvoices()
    } catch (requestError) {
      setDetailError(getErrorMessage(requestError))
    } finally {
      setVoidingInvoiceId('')
    }
  }

  const printInvoice = () => {
    window.print()
  }

  return (
    <div className="invoices-page">
      <div className="page-heading">
        <div>
          <h1>Invoices</h1>
          <p>Issue GST invoices from confirmed sales orders.</p>
        </div>
        <button
          className="button button-secondary"
          onClick={() => {
            void loadInvoices()
            void loadConfirmedOrders()
          }}
          disabled={loading || ordersLoading}
        >
          <RefreshCw size={16} />
          Refresh
        </button>
      </div>

      {error && (
        <div className="page-alert page-alert-error">
          <AlertCircle size={18} />
          <span>{error}</span>
        </div>
      )}

      {notice && (
        <div className="page-alert page-alert-success">{notice}</div>
      )}

      <section className="invoice-section">
        <div className="section-heading">
          <div>
            <h2>Ready to invoice</h2>
            <p>Confirmed sales orders that have not yet been invoiced.</p>
          </div>
        </div>

        {ordersLoading ? (
          <div className="page-loading">
            <LoaderCircle className="spin" size={20} />
            Loading confirmed orders…
          </div>
        ) : orders.length === 0 ? (
          <div className="empty-state">
            No confirmed sales orders are currently ready for invoicing.
          </div>
        ) : (
          <div className="table-wrapper">
            <table className="data-table">
              <thead>
                <tr>
                  <th>Sales order</th>
                  <th>Customer</th>
                  <th className="text-right">Order total</th>
                  <th className="text-right">Action</th>
                </tr>
              </thead>
              <tbody>
                {orders.map((order) => (
                  <tr key={order.id}>
                    <td className="table-primary">{order.orderNumber}</td>
                    <td>{order.customerName}</td>
                    <td className="text-right">{currency(order.grandTotal)}</td>
                    <td className="text-right">
                      <button
                        className="button button-primary button-small"
                        disabled={issuingOrderId === order.id}
                        onClick={() => void issueInvoice(order)}
                      >
                        {issuingOrderId === order.id ? (
                          <LoaderCircle className="spin" size={15} />
                        ) : (
                          <FileText size={15} />
                        )}
                        Issue invoice
                      </button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </section>

      <section className="invoice-section">
        <div className="section-heading">
          <div>
            <h2>Issued invoices</h2>
            <p>{pageData?.totalElements ?? 0} invoices</p>
          </div>
        </div>

        {loading ? (
          <div className="page-loading">
            <LoaderCircle className="spin" size={20} />
            Loading invoices…
          </div>
        ) : invoices.length === 0 ? (
          <div className="empty-state">No invoices have been issued yet.</div>
        ) : (
          <>
            <div className="table-wrapper">
              <table className="data-table">
                <thead>
                  <tr>
                    <th>Invoice number</th>
                    <th>Date</th>
                    <th>Customer</th>
                    <th>Status</th>
                    <th className="text-right">Total</th>
                    <th className="text-right">Details</th>
                  </tr>
                </thead>
                <tbody>
                  {invoices.map((invoice) => (
                    <tr key={invoice.id}>
                      <td className="table-primary">{invoice.invoiceNumber}</td>
                      <td>{dateLabel(invoice.invoiceDate)}</td>
                      <td>{invoice.customerName}</td>
                      <td>
                        <span className="status-badge">
                          {invoice.documentStatus}
                        </span>
                      </td>
                      <td className="text-right">
                        {currency(invoice.grandTotal)}
                      </td>
                      <td className="text-right">
                        <button
                          className="button button-secondary button-small"
                          onClick={() => void openInvoice(invoice.id)}
                        >
                          <Eye size={15} />
                          View
                        </button>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>

            <div className="pagination">
              <span>
                Page {(pageData?.number ?? 0) + 1} of{' '}
                {Math.max(pageData?.totalPages ?? 1, 1)}
              </span>
              <div className="pagination-actions">
                <button
                  className="button button-secondary button-small"
                  disabled={pageData?.first ?? true}
                  onClick={() => setPage((current) => Math.max(0, current - 1))}
                >
                  <ChevronLeft size={16} />
                  Previous
                </button>
                <button
                  className="button button-secondary button-small"
                  disabled={pageData?.last ?? true}
                  onClick={() => setPage((current) => current + 1)}
                >
                  Next
                  <ChevronRight size={16} />
                </button>
              </div>
            </div>
          </>
        )}
      </section>

      {(detailLoading || detailError || selectedInvoice) && (
        <div
          className="invoice-modal-backdrop"
          onClick={() => {
            if (!detailLoading) {
              setSelectedInvoice(null)
              setDetailError('')
            }
          }}
        >
          <div
            className="invoice-modal"
            onClick={(event) => event.stopPropagation()}
          >
            <div className="invoice-modal-toolbar">
              <h2>Invoice details</h2>
              <div className="invoice-modal-actions">
                {selectedInvoice && user?.role === 'ADMIN' &&
                  selectedInvoice.documentStatus === 'ISSUED' && (
                    <button
                      className="button button-secondary button-small"
                      disabled={voidingInvoiceId === selectedInvoice.id}
                      onClick={() => void voidInvoice()}
                    >
                      {voidingInvoiceId === selectedInvoice.id ? (
                        <LoaderCircle className="spin" size={15} />
                      ) : (
                        <Ban size={15} />
                      )}
                      Void invoice
                    </button>
                  )}
                {selectedInvoice && (
                  <button
                    className="button button-primary button-small"
                    onClick={printInvoice}
                  >
                    <Printer size={15} />
                    Print
                  </button>
                )}
                <button
                  className="icon-button"
                  aria-label="Close invoice"
                  onClick={() => {
                    setSelectedInvoice(null)
                    setDetailError('')
                  }}
                >
                  <X size={19} />
                </button>
              </div>
            </div>

            {detailLoading ? (
              <div className="page-loading">
                <LoaderCircle className="spin" size={20} />
                Loading invoice…
              </div>
            ) : detailError ? (
              <div className="page-alert page-alert-error">{detailError}</div>
            ) : selectedInvoice ? (
              <InvoicePrintView invoice={selectedInvoice} />
            ) : null}
          </div>
        </div>
      )}
    </div>
  )
}

function InvoicePrintView({ invoice }: { invoice: Invoice }) {
  return (
    <div className="invoice-print-area">
      <div className="invoice-paper">
        <div className="invoice-paper-title">
          <h1>TAX INVOICE</h1>
          <span>{invoice.documentStatus}</span>
        </div>

        <div className="invoice-parties">
          <div>
            <h3>Supplier</h3>
            <strong>{invoice.sellerName}</strong>
            <p>{invoice.sellerAddress}</p>
            <p>State code: {invoice.sellerStateCode}</p>
            {invoice.sellerGstin && <p>GSTIN: {invoice.sellerGstin}</p>}
          </div>
          <div>
            <h3>Bill to</h3>
            <strong>{invoice.customerName}</strong>
            <p>{invoice.customerAddress || '—'}</p>
            {invoice.customerGstin && <p>GSTIN: {invoice.customerGstin}</p>}
            <p>Place of supply: {invoice.placeOfSupplyStateCode}</p>
          </div>
        </div>

        <div className="invoice-meta">
          <div>
            <span>Invoice number</span>
            <strong>{invoice.invoiceNumber}</strong>
          </div>
          <div>
            <span>Financial year</span>
            <strong>{invoice.financialYear}</strong>
          </div>
          <div>
            <span>Invoice date</span>
            <strong>{dateLabel(invoice.invoiceDate)}</strong>
          </div>
          <div>
            <span>Sales order</span>
            <strong>{invoice.salesOrderId}</strong>
          </div>
        </div>

        <div className="table-wrapper invoice-lines-wrapper">
          <table className="data-table invoice-lines-table">
            <thead>
              <tr>
                <th>#</th>
                <th>Item / HSN</th>
                <th>UOM</th>
                <th className="text-right">Qty</th>
                <th className="text-right">Rate</th>
                <th className="text-right">Taxable</th>
                <th className="text-right">GST %</th>
                <th className="text-right">Total</th>
              </tr>
            </thead>
            <tbody>
              {invoice.lines.map((line) => (
                <tr key={line.id}>
                  <td>{line.lineNumber}</td>
                  <td>
                    <strong>{line.productName}</strong>
                    <small>{line.sku} · HSN {line.hsnCode || '—'}</small>
                  </td>
                  <td>{line.uomCode}</td>
                  <td className="text-right">{line.quantity}</td>
                  <td className="text-right">{currency(line.unitSalePrice)}</td>
                  <td className="text-right">{currency(line.taxableValue)}</td>
                  <td className="text-right">{line.gstRate}%</td>
                  <td className="text-right">{currency(line.lineTotal)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>

        <div className="invoice-total-area">
          <div className="invoice-tax-summary">
            <div><span>CGST</span><strong>{currency(invoice.cgstTotal)}</strong></div>
            <div><span>SGST</span><strong>{currency(invoice.sgstTotal)}</strong></div>
            <div><span>IGST</span><strong>{currency(invoice.igstTotal)}</strong></div>
          </div>
          <div className="invoice-grand-total">
            <div><span>Subtotal</span><strong>{currency(invoice.subtotal)}</strong></div>
            <div><span>Discount</span><strong>{currency(invoice.discountTotal)}</strong></div>
            <div><span>Taxable value</span><strong>{currency(invoice.taxableTotal)}</strong></div>
            <div className="grand-total-row">
              <span>Grand total</span>
              <strong>{currency(invoice.grandTotal)}</strong>
            </div>
          </div>
        </div>

        <div className="invoice-paper-footer">
          <p>This is a system-generated invoice.</p>
          <p>For {invoice.sellerName}</p>
          <strong>Authorised signatory</strong>
        </div>
      </div>
    </div>
  )
}
