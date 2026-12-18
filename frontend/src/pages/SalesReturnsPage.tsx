import { useCallback, useEffect, useState } from 'react'
import { AxiosError } from 'axios'
import {
  AlertCircle,
  CheckCircle2,
  Eye,
  FileText,
  LoaderCircle,
  RefreshCw,
  RotateCcw,
} from 'lucide-react'
import { api } from '../api/client'
import type { ApiResponse } from '../api/client'
import './SalesReturnsPage.css'

interface SalesReturnLine {
  id: string
  invoiceLineId: string
  productId: string
  sku: string
  productName: string
  hsnCode: string
  uomCode: string
  originalQuantity: number
  previouslyReturnedQuantity: number
  quantity: number
  disposition: string
  unitSalePrice: number
  discountAmount: number
  taxableValue: number
  gstRate: number
  cgstAmount: number
  sgstAmount: number
  igstAmount: number
  lineTotal: number
  unitCostSnapshot: number
}

interface SalesReturn {
  id: string
  returnNumber: string
  invoiceId: string
  invoiceNumber: string
  customerId: string
  customerName: string
  status: string
  reason: string
  returnDate: string
  subtotal: number
  discountTotal: number
  taxableTotal: number
  cgstTotal: number
  sgstTotal: number
  igstTotal: number
  grandTotal: number
  createdAt: string
  lines: SalesReturnLine[]
}

interface CreditNoteLine {
  id: string
  invoiceLineId: string
  productId: string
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

interface CreditNoteBalance {
  creditNoteId: string
  creditNoteNumber: string
  customerId: string
  creditNoteTotal: number
  amountApplied: number
  amountRefunded: number
  remainingCredit: number
}

interface CreditNote {
  id: string
  creditNoteNumber: string
  financialYear: string
  salesReturnId: string
  salesReturnNumber: string
  invoiceId: string
  invoiceNumber: string
  customerId: string
  customerName: string
  status: string
  issueDate: string
  issuedAt: string
  sellerNameSnapshot: string
  sellerGstinSnapshot: string | null
  sellerAddressSnapshot: string
  sellerStateCodeSnapshot: string
  customerNameSnapshot: string
  customerGstinSnapshot: string | null
  customerAddressSnapshot: string
  placeOfSupplyStateCode: string
  subtotal: number
  discountTotal: number
  taxableTotal: number
  cgstTotal: number
  sgstTotal: number
  igstTotal: number
  grandTotal: number
  reason: string
  balance: CreditNoteBalance
  lines: CreditNoteLine[]
}

interface InvoiceListItem {
  id: string
  invoiceNumber: string
  financialYear: string
  documentStatus: string
  invoiceDate: string
  dueDate: string
  salesOrderId: string
  customerId: string
  customerName: string
  grandTotal: number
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

interface InvoiceDetailLine {
  id: string
  lineNumber: number
  sku: string
  productName: string
  hsnCode: string
  uomCode: string
  quantity: number
  unitSalePrice: number
  lineTotal: number
}

interface InvoiceDetail {
  id: string
  invoiceNumber: string
  documentStatus: string
  invoiceDate: string
  customerName: string
  grandTotal: number
  lines: InvoiceDetailLine[]
}

interface DraftLineInput {
  quantity: string
  disposition: 'RESTOCK' | 'DAMAGED'
}

interface InvoiceBalance {
  invoiceId: string
  invoiceNumber: string
  paymentStatus: string
  invoiceTotal: number
  amountPaid: number
  amountCredited: number
  outstanding: number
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

export default function SalesReturnsPage() {
  const [salesReturns, setSalesReturns] = useState<SalesReturn[]>([])
  const [creditNotes, setCreditNotes] = useState<CreditNote[]>([])
  const [invoices, setInvoices] = useState<InvoiceListItem[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [activeTab, setActiveTab] = useState<'returns' | 'credits'>('returns')

  const [draftOpen, setDraftOpen] = useState(false)
  const [selectedInvoiceId, setSelectedInvoiceId] = useState('')
  const [invoiceDetail, setInvoiceDetail] = useState<InvoiceDetail | null>(null)
  const [returnReason, setReturnReason] = useState('')
  const [returnDate, setReturnDate] = useState(
    new Date().toLocaleDateString('en-CA'),
  )
  const [draftLines, setDraftLines] = useState<Record<string, DraftLineInput>>({})
  const [loadingInvoice, setLoadingInvoice] = useState(false)
  const [savingDraft, setSavingDraft] = useState(false)

  const [detailReturn, setDetailReturn] = useState<SalesReturn | null>(null)
  const [loadingReturn, setLoadingReturn] = useState(false)
  const [approvingReturn, setApprovingReturn] = useState(false)

  const [detailCreditNote, setDetailCreditNote] = useState<CreditNote | null>(null)
  const [loadingCreditNote, setLoadingCreditNote] = useState(false)
  const [settlementInvoiceId, setSettlementInvoiceId] = useState('')
  const [settlementInvoiceBalance, setSettlementInvoiceBalance] =
    useState<InvoiceBalance | null>(null)
  const [loadingInvoiceBalance, setLoadingInvoiceBalance] = useState(false)
  const [applicationAmount, setApplicationAmount] = useState('')
  const [refundAmount, setRefundAmount] = useState('')
  const [settlementMethod, setSettlementMethod] = useState('BANK_TRANSFER')
  const [settlementReference, setSettlementReference] = useState('')
  const [settlementNote, setSettlementNote] = useState('')
  const [settlementBusy, setSettlementBusy] = useState(false)

  const loadData = useCallback(async () => {
    setLoading(true)
    setError('')

    try {
      const [returnsResponse, creditsResponse, invoicesResponse] =
        await Promise.all([
          api.get<ApiResponse<SalesReturn[]>>('/sales-returns'),
          api.get<ApiResponse<CreditNote[]>>('/credit-notes'),
          api.get<ApiResponse<Page<InvoiceListItem>>>('/invoices', {
            params: { page: 0, size: 100, sort: 'invoiceDate,desc' },
          }),
        ])

      setSalesReturns(returnsResponse.data.data)
      setCreditNotes(creditsResponse.data.data)
      setInvoices(invoicesResponse.data.data.content)
    } catch (requestError) {
      setError(getErrorMessage(requestError))
    } finally {
      setLoading(false)
    }
  }, [])

  useEffect(() => {
    void Promise.resolve().then(() => loadData())
  }, [loadData])

  const approvedReturnedQuantity = useCallback(
    (invoiceLineId: string) =>
      salesReturns
        .filter((item) => item.status === 'APPROVED')
        .flatMap((item) => item.lines)
        .filter((line) => line.invoiceLineId === invoiceLineId)
        .reduce((total, line) => total + line.quantity, 0),
    [salesReturns],
  )

  const loadInvoiceDetail = async (invoiceId: string) => {
    setSelectedInvoiceId(invoiceId)
    setInvoiceDetail(null)
    setDraftLines({})
    if (!invoiceId) return

    setLoadingInvoice(true)
    setError('')

    try {
      const response = await api.get<ApiResponse<InvoiceDetail>>(
        `/invoices/${invoiceId}`,
      )
      const detail = response.data.data

      if (detail.documentStatus !== 'ISSUED') {
        throw new Error('Only issued invoices can be returned.')
      }

      setInvoiceDetail(detail)
      setDraftLines(
        Object.fromEntries(
          detail.lines.map((line) => [
            line.id,
            { quantity: '', disposition: 'RESTOCK' as const },
          ]),
        ),
      )
    } catch (requestError) {
      setError(getErrorMessage(requestError))
    } finally {
      setLoadingInvoice(false)
    }
  }

  const openCreditNoteDetail = async (creditNoteId: string) => {
    setLoadingCreditNote(true)
    setError('')
    setDetailCreditNote(null)
    setSettlementInvoiceId('')
    setSettlementInvoiceBalance(null)
    setApplicationAmount('')
    setRefundAmount('')
    setSettlementReference('')
    setSettlementNote('')

    try {
      const response = await api.get<ApiResponse<CreditNote>>(
        `/credit-notes/${creditNoteId}`,
      )
      setDetailCreditNote(response.data.data)
    } catch (requestError) {
      setError(getErrorMessage(requestError))
    } finally {
      setLoadingCreditNote(false)
    }
  }

  const loadSettlementInvoiceBalance = async (invoiceId: string) => {
    setSettlementInvoiceId(invoiceId)
    setSettlementInvoiceBalance(null)
    setApplicationAmount('')
    if (!invoiceId) return

    setLoadingInvoiceBalance(true)
    setError('')

    try {
      const response = await api.get<ApiResponse<InvoiceBalance>>(
        `/invoices/${invoiceId}/balance`,
      )
      setSettlementInvoiceBalance(response.data.data)
    } catch (requestError) {
      setError(getErrorMessage(requestError))
    } finally {
      setLoadingInvoiceBalance(false)
    }
  }

  const refreshCreditNoteDetail = async () => {
    if (!detailCreditNote) return

    const response = await api.get<ApiResponse<CreditNote>>(
      `/credit-notes/${detailCreditNote.id}`,
    )
    setDetailCreditNote(response.data.data)
    await loadData()
  }

  const applyCredit = async () => {
    if (!detailCreditNote || !settlementInvoiceId || !applicationAmount) {
      setError('Select an invoice and enter an application amount.')
      return
    }

    const amount = Number(applicationAmount)
    if (!Number.isFinite(amount) || amount <= 0) {
      setError('Enter a valid application amount.')
      return
    }

    setSettlementBusy(true)
    setError('')

    try {
      await api.post<ApiResponse<CreditNoteBalance>>(
        `/credit-notes/${detailCreditNote.id}/applications`,
        {
          invoiceId: settlementInvoiceId,
          amount,
          idempotencyKey: crypto.randomUUID(),
        },
      )
      setApplicationAmount('')
      setSettlementInvoiceBalance(null)
      setSettlementInvoiceId('')
      await refreshCreditNoteDetail()
    } catch (requestError) {
      setError(getErrorMessage(requestError))
    } finally {
      setSettlementBusy(false)
    }
  }

  const refundCredit = async () => {
    if (!detailCreditNote || !refundAmount) {
      setError('Enter a refund amount.')
      return
    }

    const amount = Number(refundAmount)
    if (!Number.isFinite(amount) || amount <= 0) {
      setError('Enter a valid refund amount.')
      return
    }

    if (!window.confirm(
      `Record a refund of ${currency(amount)} against ${detailCreditNote.creditNoteNumber}?`,
    )) return

    setSettlementBusy(true)
    setError('')

    try {
      await api.post<ApiResponse<CreditNoteBalance>>(
        `/credit-notes/${detailCreditNote.id}/refunds`,
        {
          amount,
          paymentMethod: settlementMethod,
          transactionReference: settlementReference.trim() || null,
          note: settlementNote.trim() || null,
          idempotencyKey: crypto.randomUUID(),
        },
      )
      setRefundAmount('')
      setSettlementReference('')
      setSettlementNote('')
      await refreshCreditNoteDetail()
    } catch (requestError) {
      setError(getErrorMessage(requestError))
    } finally {
      setSettlementBusy(false)
    }
  }

  const openReturnDetail = async (returnId: string) => {
    setLoadingReturn(true)
    setError('')
    setDetailReturn(null)

    try {
      const response = await api.get<ApiResponse<SalesReturn>>(
        `/sales-returns/${returnId}`,
      )
      setDetailReturn(response.data.data)
    } catch (requestError) {
      setError(getErrorMessage(requestError))
    } finally {
      setLoadingReturn(false)
    }
  }

  const approveReturn = async () => {
    if (!detailReturn || detailReturn.status !== 'DRAFT') return

    const confirmed = window.confirm(
      `Approve ${detailReturn.returnNumber}? This will issue a credit note and process the return stock movements.`,
    )
    if (!confirmed) return

    setApprovingReturn(true)
    setError('')

    try {
      await api.post<ApiResponse<unknown>>(
        `/sales-returns/${detailReturn.id}/approve`,
      )
      setDetailReturn(null)
      await loadData()
      setActiveTab('credits')
    } catch (requestError) {
      setError(getErrorMessage(requestError))
    } finally {
      setApprovingReturn(false)
    }
  }

  const updateDraftLine = (
    lineId: string,
    patch: Partial<DraftLineInput>,
  ) => {
    setDraftLines((current) => ({
      ...current,
      [lineId]: { ...current[lineId], ...patch },
    }))
  }

  const submitDraft = async () => {
    if (!invoiceDetail || !returnReason.trim() || !returnDate) {
      setError('Select an invoice and provide a reason and return date.')
      return
    }

    const lines = invoiceDetail.lines
      .map((line) => {
        const input = draftLines[line.id]
        const quantity = Number(input?.quantity || 0)
        const previouslyReturned = approvedReturnedQuantity(line.id)
        const remaining = Math.max(0, line.quantity - previouslyReturned)

        if (!Number.isFinite(quantity) || quantity <= 0) return null
        if (quantity > remaining + 0.000001) {
          throw new Error(
            `${line.productName}: quantity exceeds the remaining returnable quantity (${remaining}).`,
          )
        }

        return {
          invoiceLineId: line.id,
          quantity,
          disposition: input.disposition,
        }
      })
      .filter((line): line is NonNullable<typeof line> => line !== null)

    if (lines.length === 0) {
      setError('Enter a return quantity for at least one invoice line.')
      return
    }

    setSavingDraft(true)
    setError('')

    try {
      await api.post<ApiResponse<SalesReturn>>('/sales-returns', {
        invoiceId: invoiceDetail.id,
        reason: returnReason.trim(),
        returnDate,
        lines,
      })

      setDraftOpen(false)
      setSelectedInvoiceId('')
      setInvoiceDetail(null)
      setReturnReason('')
      await loadData()
    } catch (requestError) {
      setError(getErrorMessage(requestError))
    } finally {
      setSavingDraft(false)
    }
  }

  return (
    <div className="sales-returns-page">
      <div className="sr-header">
        <div>
          <h1>Sales Returns &amp; Credit Notes</h1>
          <p>
            Manage returned goods, issue credit notes, apply customer credit,
            and record refunds.
          </p>
        </div>

        <button
          className="sr-button secondary"
          onClick={() => void loadData()}
          disabled={loading}
        >
          <RefreshCw size={16} />
          Refresh
        </button>
        <button
          className="sr-button"
          onClick={() => {
            setError('')
            setDraftOpen(true)
          }}
          disabled={loading}
        >
          <RotateCcw size={16} />
          Create sales return
        </button>
      </div>

      {error && (
        <div className="sr-error">
          <AlertCircle size={18} />
          {error}
        </div>
      )}

      <div className="sr-metrics">
        <div>
          <span>Sales returns</span>
          <strong>{salesReturns.length}</strong>
        </div>
        <div>
          <span>Credit notes</span>
          <strong>{creditNotes.length}</strong>
        </div>
        <div>
          <span>Outstanding credit</span>
          <strong>
            {currency(
              creditNotes.reduce(
                (total, note) => total + note.balance.remainingCredit,
                0,
              ),
            )}
          </strong>
        </div>
      </div>

      <div className="sr-tabs">
        <button
          className={activeTab === 'returns' ? 'active' : ''}
          onClick={() => setActiveTab('returns')}
        >
          <RotateCcw size={16} />
          Sales returns
        </button>
        <button
          className={activeTab === 'credits' ? 'active' : ''}
          onClick={() => setActiveTab('credits')}
        >
          <FileText size={16} />
          Credit notes
        </button>
      </div>

      <section className="sr-section">
        {loading ? (
          <div className="sr-loading">
            <LoaderCircle className="sr-spin" size={20} />
            Loading records…
          </div>
        ) : activeTab === 'returns' ? (
          <>
            <div className="sr-section-heading">
              <div>
                <h2>Sales return register</h2>
                <p>{salesReturns.length} records</p>
              </div>
            </div>

            {salesReturns.length === 0 ? (
              <div className="sr-empty">No sales returns recorded yet.</div>
            ) : (
              <div className="sr-table-wrap">
                <table className="sr-table">
                  <thead>
                    <tr>
                      <th>Return number</th>
                      <th>Invoice</th>
                      <th>Customer</th>
                      <th>Return date</th>
                      <th>Status</th>
                      <th className="sr-right">Credit amount</th>
                      <th>Actions</th>
                    </tr>
                  </thead>
                  <tbody>
                    {salesReturns.map((item) => (
                      <tr key={item.id}>
                        <td><strong>{item.returnNumber}</strong></td>
                        <td>{item.invoiceNumber}</td>
                        <td>{item.customerName}</td>
                        <td>{dateLabel(item.returnDate)}</td>
                        <td>
                          <span className={`sr-status ${item.status.toLowerCase()}`}>
                            {item.status}
                          </span>
                        </td>
                        <td className="sr-right">{currency(item.grandTotal)}</td>
                        <td>
                          <button
                            type="button"
                            className="sr-button secondary sr-small-button"
                            onClick={() => void openReturnDetail(item.id)}
                          >
                            <Eye size={14} />
                            View
                          </button>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </>
        ) : (
          <>
            <div className="sr-section-heading">
              <div>
                <h2>Credit note register</h2>
                <p>{creditNotes.length} records</p>
              </div>
            </div>

            {creditNotes.length === 0 ? (
              <div className="sr-empty">No credit notes issued yet.</div>
            ) : (
              <div className="sr-table-wrap">
                <table className="sr-table">
                  <thead>
                    <tr>
                      <th>Credit note</th>
                      <th>Sales return</th>
                      <th>Invoice</th>
                      <th>Customer</th>
                      <th>Issue date</th>
                      <th className="sr-right">Total</th>
                      <th className="sr-right">Remaining credit</th>
                      <th>Actions</th>
                    </tr>
                  </thead>
                  <tbody>
                    {creditNotes.map((note) => (
                      <tr key={note.id}>
                        <td><strong>{note.creditNoteNumber}</strong></td>
                        <td>{note.salesReturnNumber}</td>
                        <td>{note.invoiceNumber}</td>
                        <td>{note.customerName}</td>
                        <td>{dateLabel(note.issueDate)}</td>
                        <td className="sr-right">{currency(note.grandTotal)}</td>
                        <td className="sr-right">
                          {currency(note.balance.remainingCredit)}
                        </td>
                        <td>
                          <button
                            type="button"
                            className="sr-button secondary sr-small-button"
                            onClick={() => void openCreditNoteDetail(note.id)}
                          >
                            <Eye size={14} />
                            Manage
                          </button>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </>
        )}
      </section>

      {(loadingCreditNote || detailCreditNote) && (
        <div className="sr-overlay" role="presentation">
          <section
            className="sr-modal"
            role="dialog"
            aria-modal="true"
            aria-labelledby="sr-credit-detail-title"
          >
            <div className="sr-modal-header">
              <div>
                <h2 id="sr-credit-detail-title">
                  {detailCreditNote?.creditNoteNumber ?? 'Loading credit note…'}
                </h2>
                {detailCreditNote && (
                  <p>
                    {detailCreditNote.customerName} · Invoice {detailCreditNote.invoiceNumber}
                  </p>
                )}
              </div>
              <button
                type="button"
                className="sr-close"
                onClick={() => setDetailCreditNote(null)}
                aria-label="Close"
                disabled={settlementBusy}
              >
                ×
              </button>
            </div>

            {loadingCreditNote ? (
              <div className="sr-loading">
                <LoaderCircle className="sr-spin" size={20} />
                Loading credit note…
              </div>
            ) : detailCreditNote && (
              <>
                <div className="sr-detail-grid">
                  <div><span>Issue date</span><strong>{dateLabel(detailCreditNote.issueDate)}</strong></div>
                  <div><span>Credit note total</span><strong>{currency(detailCreditNote.grandTotal)}</strong></div>
                  <div><span>Applied</span><strong>{currency(detailCreditNote.balance.amountApplied)}</strong></div>
                  <div><span>Refunded</span><strong>{currency(detailCreditNote.balance.amountRefunded)}</strong></div>
                  <div><span>Remaining credit</span><strong>{currency(detailCreditNote.balance.remainingCredit)}</strong></div>
                  <div><span>Reason</span><strong>{detailCreditNote.reason}</strong></div>
                </div>

                <div>
                  <h3>Credit note lines</h3>
                  <div className="sr-table-wrap">
                    <table className="sr-table">
                      <thead>
                        <tr>
                          <th>Product</th>
                          <th>Quantity</th>
                          <th className="sr-right">Credit</th>
                        </tr>
                      </thead>
                      <tbody>
                        {detailCreditNote.lines.map((line) => (
                          <tr key={line.id}>
                            <td>
                              <strong>{line.productName}</strong>
                              <small>{line.sku}</small>
                            </td>
                            <td>{line.quantity} {line.uomCode}</td>
                            <td className="sr-right">{currency(line.lineTotal)}</td>
                          </tr>
                        ))}
                      </tbody>
                    </table>
                  </div>
                </div>

                {detailCreditNote.balance.remainingCredit > 0 && (
                  <div className="sr-settlement-section">
                    <h3>Apply credit to another invoice</h3>
                    <p>Select an issued invoice belonging to {detailCreditNote.customerName}.</p>

                    <label>
                      Target invoice
                      <select
                        value={settlementInvoiceId}
                        onChange={(event) => void loadSettlementInvoiceBalance(event.target.value)}
                        disabled={settlementBusy || loadingInvoiceBalance}
                      >
                        <option value="">Select invoice</option>
                        {invoices
                          .filter((invoice) =>
                            invoice.documentStatus === 'ISSUED'
                            && invoice.id !== detailCreditNote.invoiceId
                            && invoice.customerId === detailCreditNote.customerId,
                          )
                          .map((invoice) => (
                            <option key={invoice.id} value={invoice.id}>
                              {invoice.invoiceNumber} — {currency(invoice.grandTotal)}
                            </option>
                          ))}
                      </select>
                    </label>

                    {loadingInvoiceBalance ? (
                      <div className="sr-loading">Loading invoice balance…</div>
                    ) : settlementInvoiceBalance && (
                      <div className="sr-invoice-summary">
                        <span>Outstanding: <strong>{currency(settlementInvoiceBalance.outstanding)}</strong></span>
                        <span>Available credit: <strong>{currency(detailCreditNote.balance.remainingCredit)}</strong></span>
                      </div>
                    )}

                    <div className="sr-settlement-controls">
                      <label>
                        Application amount
                        <input
                          type="number"
                          min="0.01"
                          max={Math.min(
                            detailCreditNote.balance.remainingCredit,
                            settlementInvoiceBalance?.outstanding ?? 0,
                          )}
                          step="0.01"
                          value={applicationAmount}
                          onChange={(event) => setApplicationAmount(event.target.value)}
                          disabled={!settlementInvoiceBalance || settlementBusy}
                        />
                      </label>
                      <button
                        type="button"
                        className="sr-button"
                        onClick={() => void applyCredit()}
                        disabled={
                          !settlementInvoiceBalance
                          || settlementInvoiceBalance.outstanding <= 0
                          || settlementBusy
                        }
                      >
                        Apply credit
                      </button>
                    </div>
                  </div>
                )}

                {detailCreditNote.balance.remainingCredit > 0 && (
                  <div className="sr-settlement-section">
                    <h3>Refund remaining credit</h3>
                    <div className="sr-form-grid">
                      <label>
                        Refund amount
                        <input
                          type="number"
                          min="0.01"
                          max={detailCreditNote.balance.remainingCredit}
                          step="0.01"
                          value={refundAmount}
                          onChange={(event) => setRefundAmount(event.target.value)}
                          disabled={settlementBusy}
                        />
                      </label>
                      <label>
                        Payment method
                        <select
                          value={settlementMethod}
                          onChange={(event) => setSettlementMethod(event.target.value)}
                          disabled={settlementBusy}
                        >
                          <option value="CASH">Cash</option>
                          <option value="UPI">UPI</option>
                          <option value="BANK_TRANSFER">Bank transfer</option>
                          <option value="CARD">Card</option>
                          <option value="CHEQUE">Cheque</option>
                          <option value="OTHER">Other</option>
                        </select>
                      </label>
                      <label>
                        Transaction reference
                        <input
                          value={settlementReference}
                          onChange={(event) => setSettlementReference(event.target.value)}
                          maxLength={100}
                          disabled={settlementBusy}
                        />
                      </label>
                      <label>
                        Note
                        <input
                          value={settlementNote}
                          onChange={(event) => setSettlementNote(event.target.value)}
                          maxLength={2000}
                          disabled={settlementBusy}
                        />
                      </label>
                    </div>
                    <div className="sr-modal-actions">
                      <button
                        type="button"
                        className="sr-button"
                        onClick={() => void refundCredit()}
                        disabled={settlementBusy}
                      >
                        Record refund
                      </button>
                    </div>
                  </div>
                )}

                <div className="sr-modal-actions">
                  <button
                    type="button"
                    className="sr-button secondary"
                    onClick={() => setDetailCreditNote(null)}
                    disabled={settlementBusy}
                  >
                    Close
                  </button>
                </div>
              </>
            )}
          </section>
        </div>
      )}

      {(loadingReturn || detailReturn) && (
        <div className="sr-overlay" role="presentation">
          <section
            className="sr-modal"
            role="dialog"
            aria-modal="true"
            aria-labelledby="sr-return-detail-title"
          >
            <div className="sr-modal-header">
              <div>
                <h2 id="sr-return-detail-title">
                  {detailReturn?.returnNumber ?? 'Loading return…'}
                </h2>
                {detailReturn && (
                  <p>
                    {detailReturn.invoiceNumber} · {detailReturn.customerName}
                  </p>
                )}
              </div>
              <button
                type="button"
                className="sr-close"
                onClick={() => setDetailReturn(null)}
                aria-label="Close"
                disabled={approvingReturn}
              >
                ×
              </button>
            </div>

            {loadingReturn ? (
              <div className="sr-loading">
                <LoaderCircle className="sr-spin" size={20} />
                Loading return details…
              </div>
            ) : detailReturn && (
              <>
                <div className="sr-detail-grid">
                  <div><span>Status</span><strong>{detailReturn.status}</strong></div>
                  <div><span>Return date</span><strong>{dateLabel(detailReturn.returnDate)}</strong></div>
                  <div><span>Reason</span><strong>{detailReturn.reason}</strong></div>
                  <div><span>Credit amount</span><strong>{currency(detailReturn.grandTotal)}</strong></div>
                </div>

                <div className="sr-table-wrap">
                  <table className="sr-table">
                    <thead>
                      <tr>
                        <th>Product</th>
                        <th>Quantity</th>
                        <th>Disposition</th>
                        <th className="sr-right">Line credit</th>
                      </tr>
                    </thead>
                    <tbody>
                      {detailReturn.lines.map((line) => (
                        <tr key={line.id}>
                          <td>
                            <strong>{line.productName}</strong>
                            <small>{line.sku}</small>
                          </td>
                          <td>{line.quantity} {line.uomCode}</td>
                          <td>{line.disposition}</td>
                          <td className="sr-right">{currency(line.lineTotal)}</td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>

                <div className="sr-detail-total">
                  <span>Return total</span>
                  <strong>{currency(detailReturn.grandTotal)}</strong>
                </div>

                <div className="sr-modal-actions">
                  <button
                    type="button"
                    className="sr-button secondary"
                    onClick={() => setDetailReturn(null)}
                    disabled={approvingReturn}
                  >
                    Close
                  </button>
                  {detailReturn.status === 'DRAFT' && (
                    <button
                      type="button"
                      className="sr-button"
                      onClick={() => void approveReturn()}
                      disabled={approvingReturn}
                    >
                      <CheckCircle2 size={16} />
                      {approvingReturn ? 'Approving…' : 'Approve and issue credit note'}
                    </button>
                  )}
                </div>
              </>
            )}
          </section>
        </div>
      )}

      {draftOpen && (
        <div className="sr-overlay" role="presentation">
          <section
            className="sr-modal"
            role="dialog"
            aria-modal="true"
            aria-labelledby="sr-draft-title"
          >
            <div className="sr-modal-header">
              <div>
                <h2 id="sr-draft-title">Create sales return</h2>
                <p>Select an issued invoice and enter the returned quantities.</p>
              </div>
              <button
                type="button"
                className="sr-close"
                onClick={() => setDraftOpen(false)}
                aria-label="Close"
              >
                ×
              </button>
            </div>

            <div className="sr-form-grid">
              <label>
                Invoice
                <select
                  value={selectedInvoiceId}
                  onChange={(event) => void loadInvoiceDetail(event.target.value)}
                  disabled={loadingInvoice || savingDraft}
                >
                  <option value="">Select issued invoice</option>
                  {invoices
                    .filter((invoice) => invoice.documentStatus === 'ISSUED')
                    .map((invoice) => (
                      <option key={invoice.id} value={invoice.id}>
                        {invoice.invoiceNumber} — {invoice.customerName} — {currency(invoice.grandTotal)}
                      </option>
                    ))}
                </select>
              </label>

              <label>
                Return date
                <input
                  type="date"
                  value={returnDate}
                  onChange={(event) => setReturnDate(event.target.value)}
                  disabled={savingDraft}
                />
              </label>

              <label className="sr-form-full">
                Return reason
                <textarea
                  value={returnReason}
                  onChange={(event) => setReturnReason(event.target.value)}
                  maxLength={500}
                  rows={2}
                  placeholder="Describe why the goods are being returned"
                  disabled={savingDraft}
                />
              </label>
            </div>

            {loadingInvoice ? (
              <div className="sr-loading">
                <LoaderCircle className="sr-spin" size={20} />
                Loading invoice lines…
              </div>
            ) : invoiceDetail ? (
              <>
                <div className="sr-invoice-summary">
                  <strong>{invoiceDetail.invoiceNumber}</strong>
                  <span>{invoiceDetail.customerName}</span>
                  <span>Invoice total: {currency(invoiceDetail.grandTotal)}</span>
                </div>

                <div className="sr-table-wrap">
                  <table className="sr-table sr-draft-table">
                    <thead>
                      <tr>
                        <th>Product</th>
                        <th>Invoiced</th>
                        <th>Previously returned</th>
                        <th>Returnable</th>
                        <th>Return quantity</th>
                        <th>Disposition</th>
                      </tr>
                    </thead>
                    <tbody>
                      {invoiceDetail.lines.map((line) => {
                        const returned = approvedReturnedQuantity(line.id)
                        const remaining = Math.max(0, line.quantity - returned)
                        const input = draftLines[line.id]

                        return (
                          <tr key={line.id}>
                            <td>
                              <strong>{line.productName}</strong>
                              <small>{line.sku}</small>
                            </td>
                            <td>{line.quantity} {line.uomCode}</td>
                            <td>{returned.toFixed(3)}</td>
                            <td>{remaining.toFixed(3)}</td>
                            <td>
                              <input
                                className="sr-quantity-input"
                                type="number"
                                min="0"
                                max={remaining}
                                step="0.001"
                                value={input?.quantity ?? ''}
                                onChange={(event) =>
                                  updateDraftLine(line.id, { quantity: event.target.value })
                                }
                                disabled={remaining <= 0 || savingDraft}
                                placeholder="0.000"
                              />
                            </td>
                            <td>
                              <select
                                value={input?.disposition ?? 'RESTOCK'}
                                onChange={(event) =>
                                  updateDraftLine(line.id, {
                                    disposition: event.target.value as 'RESTOCK' | 'DAMAGED',
                                  })
                                }
                                disabled={remaining <= 0 || savingDraft}
                              >
                                <option value="RESTOCK">Restock</option>
                                <option value="DAMAGED">Damaged</option>
                              </select>
                            </td>
                          </tr>
                        )
                      })}
                    </tbody>
                  </table>
                </div>
              </>
            ) : (
              <div className="sr-empty">
                Select an issued invoice to load its returnable lines.
              </div>
            )}

            <div className="sr-modal-actions">
              <button
                type="button"
                className="sr-button secondary"
                onClick={() => setDraftOpen(false)}
                disabled={savingDraft}
              >
                Cancel
              </button>
              <button
                type="button"
                className="sr-button"
                onClick={() => void submitDraft()}
                disabled={!invoiceDetail || loadingInvoice || savingDraft}
              >
                {savingDraft ? 'Saving…' : 'Save draft'}
              </button>
            </div>
          </section>
        </div>
      )}

      <div className="sr-subtext">
        {invoices.length} invoices available for return and credit workflows.
      </div>
    </div>
  )
}
