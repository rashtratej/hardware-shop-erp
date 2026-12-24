import { useCallback, useEffect, useMemo, useState } from 'react'
import { api } from '../api/client'
import type { ApiResponse } from '../api/client'
import { useAuth } from '../auth/AuthContext'
import './SupplierBillsPage.css'

type BillStatus = 'DRAFT' | 'ISSUED' | 'VOID' | string
type PaymentStatus = 'UNPAID' | 'PARTIALLY_PAID' | 'PAID' | string

interface Page<T> {
    content: T[]
    totalPages: number
    totalElements: number
    number: number
    size: number
}

interface Supplier {
    id: string
    name: string
}

interface SupplierBill {
    id: string
    supplierId: string
    supplierName: string
    supplierInvoiceNumber: string
    billDate: string
    dueDate: string
    status: BillStatus
    subtotal: number
    taxTotal: number
    grandTotal: number
}

interface BillItem {
    id: string
    goodsReceiptItemId: string
    productName: string
    sku: string
    billedQuantity: number
    unitCost: number
    gstRate: number
    taxableAmount: number
    taxAmount: number
    lineTotal: number
}

interface BillDetail extends SupplierBill {
    notes: string | null
    items: BillItem[]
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
    status: string
    items: PurchaseOrderItem[]
}

interface GoodsReceipt {
    id: string
    receiptNumber: string
    purchaseOrderId: string
    poNumber: string
    receiptDate: string
    items?: GoodsReceiptItem[]
}

interface GoodsReceiptItem {
    id: string
    purchaseOrderItemId: string
    productId: string
    sku: string
    productName: string
    uomCode: string
    receivedQuantity: number
}

interface BillBalance {
    supplierBillId: string
    supplierName: string
    supplierInvoiceNumber: string
    billStatus: string
    paymentStatus: PaymentStatus
    billTotal: number
    amountPaid: number
    amountCredited: number
    outstanding: number
}

interface BillPayment {
    id: string
    amount: number
    paymentMethod: string
    paymentReference: string | null
    paidAt: string
}

interface BillLineDraft {
    goodsReceiptItemId: string
    productName: string
    sku: string
    receivedQuantity: number
    billedQuantity: string
    unitCost: string
    gstRate: string
}

const BILL_STATUSES = ['', 'DRAFT', 'ISSUED', 'VOID']
const PAYMENT_METHODS = ['CASH', 'UPI', 'BANK_TRANSFER', 'CARD', 'CHEQUE', 'OTHER']

function currency(value: number | string | null | undefined): string {
    const amount = Number(value ?? 0)
    return new Intl.NumberFormat('en-IN', {
        style: 'currency',
        currency: 'INR',
        maximumFractionDigits: 2,
    }).format(Number.isFinite(amount) ? amount : 0)
}

function dateText(value?: string | null): string {
    if (!value) return '—'
    return new Date(`${value.slice(0, 10)}T00:00:00`).toLocaleDateString('en-IN')
}

function today(): string {
    return new Date().toISOString().slice(0, 10)
}

function defaultDueDate(): string {
    const date = new Date()
    date.setDate(date.getDate() + 30)
    return date.toISOString().slice(0, 10)
}

function getError(error: unknown): string {
    const candidate = error as {
        response?: { data?: { message?: string; errors?: Record<string, string> } }
        message?: string
    }
    const data = candidate?.response?.data
    if (data?.message) return data.message
    if (data?.errors) return Object.values(data.errors).join(', ')
    return candidate?.message ?? 'Request failed. Please try again.'
}

export default function SupplierBillsPage() {
    const { user } = useAuth()
    const isAdmin = user?.role === 'ADMIN'

    const [bills, setBills] = useState<SupplierBill[]>([])
    const [suppliers, setSuppliers] = useState<Supplier[]>([])
    const [page, setPage] = useState(0)
    const [totalPages, setTotalPages] = useState(0)
    const [statusFilter, setStatusFilter] = useState('')
    const [supplierFilter, setSupplierFilter] = useState('')
    const [loading, setLoading] = useState(false)
    const [error, setError] = useState('')

    const [detail, setDetail] = useState<BillDetail | null>(null)
    const [balance, setBalance] = useState<BillBalance | null>(null)
    const [payments, setPayments] = useState<BillPayment[]>([])
    const [detailLoading, setDetailLoading] = useState(false)

    const [createOpen, setCreateOpen] = useState(false)
    const [supplierId, setSupplierId] = useState('')
    const [purchaseOrders, setPurchaseOrders] = useState<PurchaseOrder[]>([])
    const [purchaseOrderId, setPurchaseOrderId] = useState('')
    const [receipts, setReceipts] = useState<GoodsReceipt[]>([])
    const [receiptId, setReceiptId] = useState('')
    const [billLines, setBillLines] = useState<BillLineDraft[]>([])
    const [invoiceNumber, setInvoiceNumber] = useState('')
    const [billDate, setBillDate] = useState(today())
    const [dueDate, setDueDate] = useState(defaultDueDate())
    const [notes, setNotes] = useState('')
    const [createBusy, setCreateBusy] = useState(false)

    const [paymentAmount, setPaymentAmount] = useState('')
    const [paymentMethod, setPaymentMethod] = useState('BANK_TRANSFER')
    const [paymentReference, setPaymentReference] = useState('')
    const [paidAt, setPaidAt] = useState(new Date().toISOString().slice(0, 16))
    const [paymentBusy, setPaymentBusy] = useState(false)
    const [paymentError, setPaymentError] = useState('')

    const loadBills = useCallback(async () => {
        setLoading(true)
        setError('')
        try {
            const params = new URLSearchParams({ page: String(page), size: '15' })
            if (statusFilter) params.set('status', statusFilter)
            if (supplierFilter) params.set('supplierId', supplierFilter)
            const response = await api.get<ApiResponse<Page<SupplierBill>>>(
                `/supplier-bills?${params.toString()}`,
            )
            setBills(response.data.data.content ?? [])
            setTotalPages(response.data.data.totalPages ?? 0)
        } catch (requestError) {
            setError(getError(requestError))
        } finally {
            setLoading(false)
        }
    }, [page, statusFilter, supplierFilter])

    const loadSuppliers = useCallback(async () => {
        try {
            const response = await api.get<ApiResponse<Page<Supplier>>>('/suppliers?page=0&size=100')
            setSuppliers(response.data.data.content ?? [])
        } catch (requestError) {
            setError(getError(requestError))
        }
    }, [])

    useEffect(() => {
        void Promise.resolve().then(() => loadBills())
    }, [loadBills])

    useEffect(() => {
        void Promise.resolve().then(() => loadSuppliers())
    }, [loadSuppliers])

    const loadBillDetail = useCallback(async (billId: string) => {
        setDetailLoading(true)
        setError('')
        setPaymentError('')
        try {
            const [billResponse, balanceResponse, paymentsResponse] = await Promise.all([
                api.get<ApiResponse<BillDetail>>(`/supplier-bills/${billId}`),
                api.get<ApiResponse<BillBalance>>(`/supplier-bills/${billId}/balance`),
                api.get<ApiResponse<BillPayment[]>>(`/supplier-bills/${billId}/payments`),
            ])
            setDetail(billResponse.data.data)
            setBalance(balanceResponse.data.data)
            setPayments(paymentsResponse.data.data ?? [])
        } catch (requestError) {
            setError(getError(requestError))
        } finally {
            setDetailLoading(false)
        }
    }, [])

    const loadSupplierPurchaseOrders = useCallback(async (nextSupplierId: string) => {
        setSupplierId(nextSupplierId)
        setPurchaseOrderId('')
        setPurchaseOrders([])
        setReceipts([])
        setReceiptId('')
        setBillLines([])
        if (!nextSupplierId) return

        try {
            const response = await api.get<ApiResponse<Page<PurchaseOrder>>>(
                `/purchase-orders?supplierId=${encodeURIComponent(nextSupplierId)}&page=0&size=100`,
            )
            setPurchaseOrders(
                (response.data.data.content ?? []).filter((order) =>
                    ['APPROVED', 'PARTIALLY_RECEIVED', 'RECEIVED'].includes(order.status),
                ),
            )
        } catch (requestError) {
            setError(getError(requestError))
        }
    }, [])

    const loadPurchaseOrderReceipts = useCallback(async (nextPurchaseOrderId: string) => {
        setPurchaseOrderId(nextPurchaseOrderId)
        setReceipts([])
        setReceiptId('')
        setBillLines([])
        if (!nextPurchaseOrderId) return

        try {
            const response = await api.get<ApiResponse<GoodsReceipt[]>>(
                `/purchase-orders/${nextPurchaseOrderId}/goods-receipts`,
            )
            setReceipts(response.data.data ?? [])
        } catch (requestError) {
            setError(getError(requestError))
        }
    }, [])

    const loadReceiptItems = useCallback(async (nextReceiptId: string) => {
        setReceiptId(nextReceiptId)
        setBillLines([])
        if (!nextReceiptId || !purchaseOrderId) return

        try {
            const [receiptResponse, orderResponse] = await Promise.all([
                api.get<ApiResponse<GoodsReceipt>>(`/goods-receipts/${nextReceiptId}`),
                api.get<ApiResponse<PurchaseOrder>>(`/purchase-orders/${purchaseOrderId}`),
            ])
            const items = receiptResponse.data.data.items ?? []
            const poItems = orderResponse.data.data.items ?? []
            const poItemById = new Map(poItems.map((item) => [item.id, item]))

            const drafts = items.map((receiptItem) => {
                const poItem = poItemById.get(receiptItem.purchaseOrderItemId)
                return {
                    goodsReceiptItemId: receiptItem.id,
                    productName: receiptItem.productName,
                    sku: receiptItem.sku,
                    receivedQuantity: Number(receiptItem.receivedQuantity),
                    billedQuantity: String(receiptItem.receivedQuantity),
                    unitCost: String(poItem?.unitCost ?? 0),
                    gstRate: String(poItem?.gstRate ?? 0),
                }
            })
            setBillLines(drafts)
        } catch (requestError) {
            setError(getError(requestError))
        }
    }, [purchaseOrderId])

    const billTotals = useMemo(() => {
        return billLines.reduce(
            (total, line) => {
                const qty = Number(line.billedQuantity) || 0
                const cost = Number(line.unitCost) || 0
                const gst = Number(line.gstRate) || 0
                const taxable = qty * cost
                total.subtotal += taxable
                total.tax += taxable * gst / 100
                return total
            },
            { subtotal: 0, tax: 0 },
        )
    }, [billLines])

    const updateBillLine = (index: number, field: keyof BillLineDraft, value: string) => {
        setBillLines((current) =>
            current.map((line, lineIndex) =>
                lineIndex === index ? { ...line, [field]: value } : line,
            ),
        )
    }

    const resetCreate = () => {
        setCreateOpen(false)
        setSupplierId('')
        setPurchaseOrders([])
        setPurchaseOrderId('')
        setReceipts([])
        setReceiptId('')
        setBillLines([])
        setInvoiceNumber('')
        setBillDate(today())
        setDueDate(defaultDueDate())
        setNotes('')
    }

    const createDraft = async (event: React.FormEvent<HTMLFormElement>) => {
        event.preventDefault()
        setError('')
        if (!supplierId || !invoiceNumber.trim() || !receiptId || billLines.length === 0) {
            setError('Select a supplier, invoice number, and goods receipt with items.')
            return
        }
        const invalidLine = billLines.some((line) => {
            const qty = Number(line.billedQuantity)
            const cost = Number(line.unitCost)
            const gst = Number(line.gstRate)
            return !Number.isFinite(qty) || qty <= 0 || qty > line.receivedQuantity
                || !Number.isFinite(cost) || cost < 0
                || !Number.isFinite(gst) || gst < 0 || gst > 100
        })
        if (invalidLine) {
            setError('Check billed quantities, unit costs, and GST rates. Quantity cannot exceed this receipt quantity.')
            return
        }

        setCreateBusy(true)
        try {
            const payload = {
                supplierId,
                supplierInvoiceNumber: invoiceNumber.trim(),
                billDate,
                dueDate,
                notes: notes.trim() || null,
                items: billLines.map((line) => ({
                    goodsReceiptItemId: line.goodsReceiptItemId,
                    billedQuantity: Number(line.billedQuantity),
                    unitCost: Number(line.unitCost),
                    gstRate: Number(line.gstRate),
                })),
            }
            const response = await api.post<ApiResponse<SupplierBill>>('/supplier-bills', payload)
            resetCreate()
            await loadBills()
            await loadBillDetail(response.data.data.id)
        } catch (requestError) {
            setError(getError(requestError))
        } finally {
            setCreateBusy(false)
        }
    }

    const issueBill = async (billId: string) => {
        if (!window.confirm('Issue this supplier bill? Issued bills cannot be edited.')) return
        try {
            await api.post<ApiResponse<SupplierBill>>(`/supplier-bills/${billId}/issue`)
            await loadBills()
            await loadBillDetail(billId)
        } catch (requestError) {
            setError(getError(requestError))
        }
    }

    const voidBill = async (billId: string) => {
        if (!window.confirm('Void this draft supplier bill?')) return
        try {
            await api.post<ApiResponse<SupplierBill>>(`/supplier-bills/${billId}/void`)
            await loadBills()
            await loadBillDetail(billId)
        } catch (requestError) {
            setError(getError(requestError))
        }
    }

    const recordPayment = async (event: React.FormEvent<HTMLFormElement>) => {
        event.preventDefault()
        if (!detail) return
        setPaymentError('')
        const amount = Number(paymentAmount)
        if (!Number.isFinite(amount) || amount <= 0) {
            setPaymentError('Enter a payment amount greater than zero.')
            return
        }
        if (balance && amount > Number(balance.outstanding)) {
            setPaymentError('Payment cannot exceed the outstanding balance.')
            return
        }

        setPaymentBusy(true)
        try {
            await api.post<ApiResponse<BillPayment>>(`/supplier-bills/${detail.id}/payments`, {
                amount,
                paymentMethod,
                paymentReference: paymentReference.trim() || null,
                paidAt: paidAt ? new Date(paidAt).toISOString() : null,
            })
            setPaymentAmount('')
            setPaymentReference('')
            await loadBillDetail(detail.id)
            await loadBills()
        } catch (requestError) {
            setPaymentError(getError(requestError))
        } finally {
            setPaymentBusy(false)
        }
    }

    return (
        <main className="supplier-bills-page">
            <header className="supplier-bills-header">
                <div>
                    <h1>Supplier Bills</h1>
                    <p>Manage supplier invoices, bill balances, and payments.</p>
                </div>
                {isAdmin && (
                    <button className="sb-button" onClick={() => { setError(''); setCreateOpen(true) }}>
                        Create supplier bill
                    </button>
                )}
            </header>

            {error && <div className="sb-error" role="alert">{error}</div>}

            <section className="sb-filters">
                <label>
                    Status
                    <select value={statusFilter} onChange={(event) => { setStatusFilter(event.target.value); setPage(0) }}>
                        {BILL_STATUSES.map((status) => (
                            <option key={status} value={status}>{status || 'All statuses'}</option>
                        ))}
                    </select>
                </label>
                <label>
                    Supplier
                    <select value={supplierFilter} onChange={(event) => { setSupplierFilter(event.target.value); setPage(0) }}>
                        <option value="">All suppliers</option>
                        {suppliers.map((supplier) => (
                            <option key={supplier.id} value={supplier.id}>{supplier.name}</option>
                        ))}
                    </select>
                </label>
                <button className="sb-button secondary" onClick={() => void loadBills()} disabled={loading}>
                    {loading ? 'Loading…' : 'Refresh'}
                </button>
            </section>

            <div className="sb-table-wrap">
                <table className="sb-table">
                    <thead>
                    <tr>
                        <th>Supplier invoice</th>
                        <th>Supplier</th>
                        <th>Bill date</th>
                        <th>Due date</th>
                        <th>Status</th>
                        <th>Total</th>
                        <th />
                    </tr>
                    </thead>
                    <tbody>
                    {loading && <tr><td colSpan={7} className="sb-empty">Loading supplier bills…</td></tr>}
                    {!loading && bills.length === 0 && <tr><td colSpan={7} className="sb-empty">No supplier bills found.</td></tr>}
                    {!loading && bills.map((bill) => (
                        <tr key={bill.id}>
                            <td>{bill.supplierInvoiceNumber}</td>
                            <td>{bill.supplierName}</td>
                            <td>{dateText(bill.billDate)}</td>
                            <td>{dateText(bill.dueDate)}</td>
                            <td><span className={`sb-status ${bill.status.toLowerCase()}`}>{bill.status}</span></td>
                            <td>{currency(bill.grandTotal)}</td>
                            <td><button className="sb-button secondary" onClick={() => void loadBillDetail(bill.id)}>View</button></td>
                        </tr>
                    ))}
                    </tbody>
                </table>
            </div>

            <footer className="sb-pagination">
                <span>Page {totalPages ? page + 1 : 0} of {totalPages}</span>
                <div>
                    <button className="sb-button secondary" disabled={page <= 0 || loading} onClick={() => setPage((current) => current - 1)}>Previous</button>
                    <button className="sb-button secondary" disabled={page + 1 >= totalPages || loading} onClick={() => setPage((current) => current + 1)}>Next</button>
                </div>
            </footer>

            {createOpen && (
                <div className="sb-overlay">
                    <section className="sb-modal sb-modal-wide">
                        <header className="sb-modal-header">
                            <div><h2>Create supplier bill</h2><p>Enter supplier invoice details and select receipt items.</p></div>
                            <button className="sb-close" onClick={resetCreate} aria-label="Close">×</button>
                        </header>
                        <form onSubmit={createDraft} className="sb-form">
                            <div className="sb-form-grid">
                                <label>Supplier
                                    <select required value={supplierId} onChange={(event) => void loadSupplierPurchaseOrders(event.target.value)}>
                                        <option value="">Choose supplier</option>
                                        {suppliers.map((supplier) => <option key={supplier.id} value={supplier.id}>{supplier.name}</option>)}
                                    </select>
                                </label>
                                <label>Purchase order
                                    <select required value={purchaseOrderId} onChange={(event) => void loadPurchaseOrderReceipts(event.target.value)} disabled={!supplierId}>
                                        <option value="">Choose PO</option>
                                        {purchaseOrders.map((order) => <option key={order.id} value={order.id}>{order.poNumber} · {order.status}</option>)}
                                    </select>
                                </label>
                                <label>Goods receipt
                                    <select required value={receiptId} onChange={(event) => void loadReceiptItems(event.target.value)} disabled={!purchaseOrderId}>
                                        <option value="">Choose receipt</option>
                                        {receipts.map((receipt) => <option key={receipt.id} value={receipt.id}>{receipt.receiptNumber} · {dateText(receipt.receiptDate)}</option>)}
                                    </select>
                                </label>
                                <label>Supplier invoice number
                                    <input required maxLength={100} value={invoiceNumber} onChange={(event) => setInvoiceNumber(event.target.value)} />
                                </label>
                                <label>Bill date
                                    <input required type="date" value={billDate} onChange={(event) => setBillDate(event.target.value)} />
                                </label>
                                <label>Due date
                                    <input required type="date" value={dueDate} min={billDate} onChange={(event) => setDueDate(event.target.value)} />
                                </label>
                            </div>

                            {billLines.length > 0 && (
                                <div className="sb-table-wrap">
                                    <table className="sb-table sb-lines-table">
                                        <thead><tr><th>Item</th><th>Received</th><th>Bill qty</th><th>Unit cost</th><th>GST %</th></tr></thead>
                                        <tbody>
                                        {billLines.map((line, index) => (
                                            <tr key={line.goodsReceiptItemId}>
                                                <td>{line.productName}<div className="sb-subtext">{line.sku}</div></td>
                                                <td>{line.receivedQuantity}</td>
                                                <td><input aria-label={`Billed quantity ${line.productName}`} type="number" min="0.001" max={line.receivedQuantity} step="0.001" value={line.billedQuantity} onChange={(event) => updateBillLine(index, 'billedQuantity', event.target.value)} /></td>
                                                <td><input aria-label={`Unit cost ${line.productName}`} type="number" min="0" step="0.01" value={line.unitCost} onChange={(event) => updateBillLine(index, 'unitCost', event.target.value)} /></td>
                                                <td><input aria-label={`GST rate ${line.productName}`} type="number" min="0" max="100" step="0.01" value={line.gstRate} onChange={(event) => updateBillLine(index, 'gstRate', event.target.value)} /></td>
                                            </tr>
                                        ))}
                                        </tbody>
                                    </table>
                                </div>
                            )}
                            <label>Notes
                                <textarea maxLength={1000} rows={3} value={notes} onChange={(event) => setNotes(event.target.value)} />
                            </label>
                            <div className="sb-totals">
                                <span>Subtotal <strong>{currency(billTotals.subtotal)}</strong></span>
                                <span>GST <strong>{currency(billTotals.tax)}</strong></span>
                                <span>Total <strong>{currency(billTotals.subtotal + billTotals.tax)}</strong></span>
                            </div>
                            <div className="sb-modal-actions">
                                <button type="button" className="sb-button secondary" onClick={resetCreate}>Cancel</button>
                                <button type="submit" className="sb-button" disabled={createBusy || billLines.length === 0}>{createBusy ? 'Creating…' : 'Create draft'}</button>
                            </div>
                        </form>
                    </section>
                </div>
            )}

            {(detail || detailLoading) && (
                <div className="sb-overlay">
                    <section className="sb-modal sb-modal-wide">
                        <header className="sb-modal-header">
                            <div><h2>Supplier bill details</h2><p>{detail?.supplierInvoiceNumber ?? 'Loading bill…'}</p></div>
                            <button className="sb-close" onClick={() => { setDetail(null); setBalance(null); setPayments([]) }} aria-label="Close">×</button>
                        </header>
                        {detailLoading && <p>Loading bill details…</p>}
                        {detail && !detailLoading && (
                            <>
                                <div className="sb-detail-summary">
                                    <div><span>Supplier</span><strong>{detail.supplierName}</strong></div>
                                    <div><span>Status</span><strong>{detail.status}</strong></div>
                                    <div><span>Bill date</span><strong>{dateText(detail.billDate)}</strong></div>
                                    <div><span>Due date</span><strong>{dateText(detail.dueDate)}</strong></div>
                                    <div><span>Bill total</span><strong>{currency(balance?.billTotal ?? detail.grandTotal)}</strong></div>
                                    <div><span>Paid</span><strong>{currency(balance?.amountPaid)}</strong></div>
                                    <div><span>Amount credited</span><strong>{currency(balance?.amountCredited)}</strong></div>
                                    <div><span>Outstanding</span><strong>{currency(balance?.outstanding)}</strong></div>
                                </div>
                                <div className="sb-table-wrap">
                                    <table className="sb-table">
                                        <thead><tr><th>Item</th><th>Qty</th><th>Unit cost</th><th>GST</th><th>Line total</th></tr></thead>
                                        <tbody>
                                        {detail.items.map((item) => <tr key={item.id}>
                                            <td>{item.productName}<div className="sb-subtext">{item.sku}</div></td>
                                            <td>{item.billedQuantity}</td>
                                            <td>{currency(item.unitCost)}</td>
                                            <td>{item.gstRate}%</td>
                                            <td>{currency(item.lineTotal)}</td>
                                        </tr>)}
                                        </tbody>
                                    </table>
                                </div>
                                {detail.notes && <p className="sb-notes">{detail.notes}</p>}
                                <div className="sb-modal-actions sb-detail-actions">
                                    {isAdmin && detail.status === 'DRAFT' && <button className="sb-button" onClick={() => void issueBill(detail.id)}>Issue bill</button>}
                                    {isAdmin && detail.status === 'DRAFT' && <button className="sb-button danger" onClick={() => void voidBill(detail.id)}>Void draft</button>}
                                </div>

                                <h3 className="sb-section-title">Payment history</h3>
                                <div className="sb-table-wrap">
                                    <table className="sb-table">
                                        <thead><tr><th>Date</th><th>Method</th><th>Reference</th><th>Amount</th></tr></thead>
                                        <tbody>
                                        {payments.length === 0 && <tr><td colSpan={4} className="sb-empty">No payments recorded.</td></tr>}
                                        {payments.map((payment) => <tr key={payment.id}>
                                            <td>{payment.paidAt ? new Date(payment.paidAt).toLocaleString('en-IN') : '—'}</td>
                                            <td>{payment.paymentMethod}</td>
                                            <td>{payment.paymentReference || '—'}</td>
                                            <td>{currency(payment.amount)}</td>
                                        </tr>)}
                                        </tbody>
                                    </table>
                                </div>

                                {isAdmin && detail.status === 'ISSUED' && Number(balance?.outstanding ?? 0) > 0 && (
                                    <form className="sb-payment-form" onSubmit={recordPayment}>
                                        <h3>Record payment</h3>
                                        {paymentError && <div className="sb-error" role="alert">{paymentError}</div>}
                                        <div className="sb-form-grid">
                                            <label>Amount
                                                <input required type="number" min="0.01" max={balance?.outstanding} step="0.01" value={paymentAmount} onChange={(event) => setPaymentAmount(event.target.value)} />
                                            </label>
                                            <label>Method
                                                <select value={paymentMethod} onChange={(event) => setPaymentMethod(event.target.value)}>
                                                    {PAYMENT_METHODS.map((method) => <option key={method} value={method}>{method.replace('_', ' ')}</option>)}
                                                </select>
                                            </label>
                                            <label>Payment date/time
                                                <input type="datetime-local" value={paidAt} onChange={(event) => setPaidAt(event.target.value)} />
                                            </label>
                                            <label>Reference
                                                <input maxLength={100} value={paymentReference} onChange={(event) => setPaymentReference(event.target.value)} />
                                            </label>
                                        </div>
                                        <div className="sb-modal-actions">
                                            <button className="sb-button" type="submit" disabled={paymentBusy}>{paymentBusy ? 'Recording…' : 'Record payment'}</button>
                                        </div>
                                    </form>
                                )}
                                <div className="sb-modal-actions">
                                    <button className="sb-button secondary" onClick={() => { setDetail(null); setBalance(null); setPayments([]) }}>Close</button>
                                </div>
                            </>
                        )}
                    </section>
                </div>
            )}
        </main>
    )
}
