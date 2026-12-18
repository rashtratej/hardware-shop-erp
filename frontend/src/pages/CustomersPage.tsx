import { useCallback, useEffect, useState } from 'react'
import type { FormEvent } from 'react'
import axios from 'axios'
import {
  Check,
  ChevronLeft,
  ChevronRight,
  Edit,
  History,
  Plus,
  RefreshCw,
  Search,
  Users,
  X,
} from 'lucide-react'
import { api, type ApiResponse } from '../api/client'
import { useAuth } from '../auth/AuthContext'
import './CustomersPage.css'

type CustomerType = 'INDIVIDUAL' | 'BUSINESS'

interface Customer {
  id: string
  name: string
  customerType: CustomerType
  gstin: string | null
  contactPerson: string | null
  phone: string | null
  email: string | null
  billingAddressLine1: string | null
  billingAddressLine2: string | null
  billingCity: string | null
  billingState: string | null
  billingStateCode: string | null
  billingPostalCode: string | null
  shippingAddressLine1: string | null
  shippingAddressLine2: string | null
  shippingCity: string | null
  shippingState: string | null
  shippingStateCode: string | null
  shippingPostalCode: string | null
  notes: string | null
  active: boolean
  createdBy: string | null
  createdAt: string
  updatedAt: string
  paymentTermsDays: number
}

interface PageData<T> {
  content: T[]
  totalElements: number
  totalPages: number
  number: number
  size: number
}

interface CustomerOrder {
  id: string
  orderNumber: string
  customerId: string
  customerName: string
  orderDate: string
  status: string
  subtotal: number
  taxTotal: number
  grandTotal: number
}
interface StatementInvoice {
  invoiceId: string
  invoiceNumber: string
  invoiceDate: string
  dueDate: string
  invoiceTotal: number
  amountPaid: number
  amountCredited: number
  outstanding: number
  documentStatus: string
}

interface CustomerStatement {
  customerId: string
  customerName: string
  totalInvoiced: number
  totalPaid: number
  totalCredited: number
  outstanding: number
  invoices: StatementInvoice[]
}

interface CustomerReceipt {
  id: string
  customerId: string
  customerName: string
  paymentType: string
  amount: number
  allocatedAmount: number
  unallocatedAmount: number
  paymentMethod: string
  transactionReference: string | null
  receivedAt: string
  note: string | null
  recordedBy: string
}

interface PaymentAllocation {
  id: string
  paymentId: string
  invoiceId: string
  invoiceNumber: string
  amount: number
  createdAt: string
}

interface CustomerForm {
  name: string
  customerType: CustomerType
  gstin: string
  contactPerson: string
  phone: string
  email: string
  billingAddressLine1: string
  billingAddressLine2: string
  billingCity: string
  billingState: string
  billingStateCode: string
  billingPostalCode: string
  shippingAddressLine1: string
  shippingAddressLine2: string
  shippingCity: string
  shippingState: string
  shippingStateCode: string
  shippingPostalCode: string
  notes: string
  paymentTermsDays: number
}

const emptyForm: CustomerForm = {
  name: '',
  customerType: 'BUSINESS',
  gstin: '',
  contactPerson: '',
  phone: '',
  email: '',
  billingAddressLine1: '',
  billingAddressLine2: '',
  billingCity: '',
  billingState: '',
  billingStateCode: '',
  billingPostalCode: '',
  shippingAddressLine1: '',
  shippingAddressLine2: '',
  shippingCity: '',
  shippingState: '',
  shippingStateCode: '',
  shippingPostalCode: '',
  notes: '',
  paymentTermsDays: 0,
}

function toForm(customer: Customer): CustomerForm {
  return {
    name: customer.name ?? '',
    customerType: customer.customerType,
    gstin: customer.gstin ?? '',
    contactPerson: customer.contactPerson ?? '',
    phone: customer.phone ?? '',
    email: customer.email ?? '',
    billingAddressLine1: customer.billingAddressLine1 ?? '',
    billingAddressLine2: customer.billingAddressLine2 ?? '',
    billingCity: customer.billingCity ?? '',
    billingState: customer.billingState ?? '',
    billingStateCode: customer.billingStateCode ?? '',
    billingPostalCode: customer.billingPostalCode ?? '',
    shippingAddressLine1: customer.shippingAddressLine1 ?? '',
    shippingAddressLine2: customer.shippingAddressLine2 ?? '',
    shippingCity: customer.shippingCity ?? '',
    shippingState: customer.shippingState ?? '',
    shippingStateCode: customer.shippingStateCode ?? '',
    shippingPostalCode: customer.shippingPostalCode ?? '',
    notes: customer.notes ?? '',
    paymentTermsDays: customer.paymentTermsDays ?? 0,
  }
}

function getErrorMessage(error: unknown): string {
  if (axios.isAxiosError(error)) {
    const responseData = error.response?.data as
      | { message?: string; errors?: string[] }
      | undefined

    if (responseData?.errors?.length) {
      return responseData.errors.join(', ')
    }

    if (responseData?.message) {
      return responseData.message
    }
  }

  return error instanceof Error ? error.message : 'An unexpected error occurred.'
}

function formatDate(value: string): string {
  return new Date(value).toLocaleDateString('en-IN', {
    day: '2-digit',
    month: 'short',
    year: 'numeric',
  })
}

function parseLocalDate(value: string): Date {
  const [year, month, day] = value.split('-').map(Number)
  return new Date(year, month - 1, day)
}

function formatDueDate(value: string): string {
  return parseLocalDate(value).toLocaleDateString('en-IN', {
    day: '2-digit',
    month: 'short',
    year: 'numeric',
  })
}

function getDaysOverdue(dueDate: string): number {
  const due = parseLocalDate(dueDate)
  const today = new Date()
  today.setHours(0, 0, 0, 0)
  return Math.max(0, Math.floor((today.getTime() - due.getTime()) / 86400000))
}

function formatCurrency(value: number): string {
  return Number(value).toLocaleString('en-IN', {
    style: 'currency',
    currency: 'INR',
  })
}

function addressSummary(customer: Customer): string {
  return [
    customer.billingCity,
    customer.billingState,
    customer.billingPostalCode,
  ]
    .filter(Boolean)
    .join(', ') || 'Address not provided'
}

export default function CustomersPage() {
  const { user } = useAuth()
  const isAdmin = user?.role === 'ADMIN'

  const [customers, setCustomers] = useState<Customer[]>([])
  const [page, setPage] = useState(0)
  const [totalPages, setTotalPages] = useState(0)
  const [totalElements, setTotalElements] = useState(0)
  const [search, setSearch] = useState('')
  const [appliedSearch, setAppliedSearch] = useState('')
  const [activeFilter, setActiveFilter] = useState('true')
  const [typeFilter, setTypeFilter] = useState('')
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const [modalOpen, setModalOpen] = useState(false)
  const [editingCustomer, setEditingCustomer] = useState<Customer | null>(null)
  const [form, setForm] = useState<CustomerForm>(emptyForm)
  const [saving, setSaving] = useState(false)

  const [historyCustomer, setHistoryCustomer] = useState<Customer | null>(null)
  const [historyOrders, setHistoryOrders] = useState<CustomerOrder[]>([])
  const [historyPageData, setHistoryPageData] =
    useState<PageData<CustomerOrder> | null>(null)
  const [historyPage, setHistoryPage] = useState(0)
  const [historyLoading, setHistoryLoading] = useState(false)
  const [historyError, setHistoryError] = useState('')

  const [statementCustomer, setStatementCustomer] =
      useState<Customer | null>(null)
  const [statement, setStatement] = useState<CustomerStatement | null>(null)
  const [statementLoading, setStatementLoading] = useState(false)
  const [statementError, setStatementError] = useState('')

  const [paymentInvoice, setPaymentInvoice] =
      useState<StatementInvoice | null>(null)
  const [paymentAmount, setPaymentAmount] = useState('')
  const [paymentMethod, setPaymentMethod] = useState('CASH')
  const [paymentReference, setPaymentReference] = useState('')
  const [paymentSaving, setPaymentSaving] = useState(false)
  const [paymentError, setPaymentError] = useState('')

  const [receipts, setReceipts] = useState<CustomerReceipt[]>([])
  const [receiptsLoading, setReceiptsLoading] = useState(false)
  const [receiptFormOpen, setReceiptFormOpen] = useState(false)
  const [receiptAmount, setReceiptAmount] = useState('')
  const [receiptMethod, setReceiptMethod] = useState('CASH')
  const [receiptReference, setReceiptReference] = useState('')
  const [receiptNote, setReceiptNote] = useState('')
  const [receiptSaving, setReceiptSaving] = useState(false)
  const [receiptError, setReceiptError] = useState('')
  const [receiptIdempotencyKey, setReceiptIdempotencyKey] =
    useState(() => crypto.randomUUID())

  const [selectedReceipt, setSelectedReceipt] =
    useState<CustomerReceipt | null>(null)
  const [receiptAllocations, setReceiptAllocations] =
    useState<PaymentAllocation[]>([])
  const [allocationAmounts, setAllocationAmounts] =
    useState<Record<string, string>>({})
  const [allocationSaving, setAllocationSaving] = useState(false)
  const [allocationError, setAllocationError] = useState('')

  const loadCustomers = useCallback(async () => {
    setLoading(true)
    setError('')

    try {
      const response = await api.get<ApiResponse<PageData<Customer>>>(
        '/customers',
        {
          params: {
            page,
            size: 20,
            search: appliedSearch || undefined,
            active: activeFilter === '' ? undefined : activeFilter,
            customerType: typeFilter || undefined,
          },
        },
      )

      const result = response.data.data
      setCustomers(result.content)
      setTotalPages(result.totalPages)
      setTotalElements(result.totalElements)
    } catch (loadError) {
      setError(getErrorMessage(loadError))
    } finally {
      setLoading(false)
    }
  }, [page, appliedSearch, activeFilter, typeFilter])

  useEffect(() => {
    void Promise.resolve().then(() => loadCustomers())
  }, [loadCustomers])

  function applySearch(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setPage(0)
    setAppliedSearch(search.trim())
  }

  function openCreateModal() {
    setEditingCustomer(null)
    setForm(emptyForm)
    setError('')
    setModalOpen(true)
  }

  function openEditModal(customer: Customer) {
    setEditingCustomer(customer)
    setForm(toForm(customer))
    setError('')
    setModalOpen(true)
  }

  function closeModal() {
    if (!saving) {
      setModalOpen(false)
      setEditingCustomer(null)
    }
  }

  function updateField<K extends keyof CustomerForm>(
    key: K,
    value: CustomerForm[K],
  ) {
    setForm((current) => ({ ...current, [key]: value }))
  }

  async function saveCustomer(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setSaving(true)
    setError('')
    setNotice('')

    try {
      if (editingCustomer) {
        await api.put<ApiResponse<Customer>>(
          `/customers/${editingCustomer.id}`,
          form,
        )
        setNotice('Customer updated.')
      } else {
        await api.post<ApiResponse<Customer>>('/customers', form)
        setNotice('Customer created.')
      }

      setModalOpen(false)
      setEditingCustomer(null)
      await loadCustomers()
    } catch (saveError) {
      setError(getErrorMessage(saveError))
    } finally {
      setSaving(false)
    }
  }

  async function toggleActive(customer: Customer) {
    setError('')
    setNotice('')

    try {
      if (customer.active) {
        await api.delete<ApiResponse<void>>(`/customers/${customer.id}`)
        setNotice('Customer deactivated.')
      } else {
        await api.patch<ApiResponse<Customer>>(
          `/customers/${customer.id}/activate`,
        )
        setNotice('Customer activated.')
      }

      await loadCustomers()
    } catch (actionError) {
      setError(getErrorMessage(actionError))
    }
  }

  async function loadCustomerOrders(
    customer: Customer,
    requestedPage = 0,
  ) {
    setHistoryCustomer(customer)
    setHistoryPage(requestedPage)
    setHistoryLoading(true)
    setHistoryError('')

    try {
      const response = await api.get<ApiResponse<PageData<CustomerOrder>>>(
        '/sales-orders',
        {
          params: {
            customerId: customer.id,
            page: requestedPage,
            size: 10,
          },
        },
      )

      setHistoryPageData(response.data.data)
      setHistoryOrders(response.data.data.content)
    } catch (loadError) {
      setHistoryError(getErrorMessage(loadError))
      setHistoryPageData(null)
      setHistoryOrders([])
    } finally {
      setHistoryLoading(false)
    }
  }

  function closeCustomerHistory() {
    setHistoryCustomer(null)
    setHistoryPageData(null)
    setHistoryOrders([])
    setHistoryError('')
  }

  async function loadCustomerStatement(customer: Customer) {
    setStatementCustomer(customer)
    setStatementLoading(true)
    setStatementError('')
    setPaymentInvoice(null)
    setPaymentError('')

    try {
      const response = await api.get<ApiResponse<CustomerStatement>>(
          `/reports/ar/customers/${customer.id}/statement`,
      )

      setStatement(response.data.data)
      void loadCustomerReceipts(customer.id)
    } catch (loadError) {
      setStatement(null)
      setStatementError(getErrorMessage(loadError))
    } finally {
      setStatementLoading(false)
    }
  }

  async function loadCustomerReceipts(customerId: string) {
    setReceiptsLoading(true)
    setReceiptError('')

    try {
      const response = await api.get<ApiResponse<CustomerReceipt[]>>(
        `/customers/${customerId}/receipts`,
      )
      setReceipts(response.data.data)
    } catch (loadError) {
      setReceiptError(getErrorMessage(loadError))
      setReceipts([])
    } finally {
      setReceiptsLoading(false)
    }
  }

  function closeCustomerStatement() {
    if (paymentSaving || receiptSaving || allocationSaving) return

    setStatementCustomer(null)
    setStatement(null)
    setStatementError('')
    setPaymentInvoice(null)
    setPaymentError('')
    setReceipts([])
    setReceiptFormOpen(false)
    setSelectedReceipt(null)
    setReceiptAllocations([])
    setAllocationAmounts({})
    setAllocationError('')
  }

  function openReceiptForm() {
    setReceiptAmount('')
    setReceiptMethod('CASH')
    setReceiptReference('')
    setReceiptNote('')
    setReceiptError('')
    setReceiptIdempotencyKey(crypto.randomUUID())
    setReceiptFormOpen(true)
  }

  async function recordCustomerReceipt(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!statementCustomer) return

    const amount = Number(receiptAmount)
    if (!Number.isFinite(amount) || amount <= 0 || !Number.isSafeInteger(
      Math.round(amount * 100),
    )) {
      setReceiptError('Enter a valid receipt amount with up to two decimals.')
      return
    }

    setReceiptSaving(true)
    setReceiptError('')
    setNotice('')

    try {
      await api.post<ApiResponse<CustomerReceipt>>(
        `/customers/${statementCustomer.id}/receipts`,
        {
          amount,
          paymentMethod: receiptMethod,
          transactionReference: receiptReference.trim() || null,
          note: receiptNote.trim() || null,
          idempotencyKey: receiptIdempotencyKey,
        },
      )

      setNotice('Customer receipt recorded.')
      setReceiptFormOpen(false)
      setReceiptIdempotencyKey(crypto.randomUUID())
      await loadCustomerReceipts(statementCustomer.id)
    } catch (saveError) {
      // Keep the same key when retrying this submission.
      setReceiptError(getErrorMessage(saveError))
    } finally {
      setReceiptSaving(false)
    }
  }

  async function openReceiptAllocations(receipt: CustomerReceipt) {
    setSelectedReceipt(receipt)
    setAllocationError('')
    setAllocationAmounts({})

    try {
      const response = await api.get<ApiResponse<PaymentAllocation[]>>(
        `/customer-receipts/${receipt.id}/allocations`,
      )
      setReceiptAllocations(response.data.data)
    } catch (loadError) {
      setReceiptAllocations([])
      setAllocationError(getErrorMessage(loadError))
    }
  }

  async function allocateCustomerReceipt(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!selectedReceipt || !statementCustomer || !statement) return

    const existingInvoiceIds = new Set(
      receiptAllocations.map((allocation) => allocation.invoiceId),
    )

    const allocations = statement.invoices
      .filter((invoice) =>
        invoice.outstanding > 0 && !existingInvoiceIds.has(invoice.invoiceId),
      )
      .map((invoice) => ({
        invoiceId: invoice.invoiceId,
        amount: Number(allocationAmounts[invoice.invoiceId] || 0),
      }))
      .filter((line) => Number.isFinite(line.amount) && line.amount > 0)

    if (allocations.length === 0) {
      setAllocationError('Enter an allocation amount for at least one invoice.')
      return
    }

    const total = allocations.reduce((sum, line) => sum + line.amount, 0)
    if (total > selectedReceipt.unallocatedAmount + 0.001) {
      setAllocationError('Total allocation exceeds the receipt balance.')
      return
    }

    setAllocationSaving(true)
    setAllocationError('')

    try {
      await api.post<ApiResponse<PaymentAllocation[]>>(
        `/customer-receipts/${selectedReceipt.id}/allocations`,
        { allocations },
      )

      setNotice('Receipt allocations saved.')
      setSelectedReceipt(null)
      setAllocationAmounts({})
      await loadCustomerStatement(statementCustomer)
      await loadCustomerReceipts(statementCustomer.id)
    } catch (saveError) {
      setAllocationError(getErrorMessage(saveError))
      // Keep the selected receipt and entered amounts for correction.
    } finally {
      setAllocationSaving(false)
    }
  }

  function openPaymentForm(invoice: StatementInvoice) {
    setPaymentInvoice(invoice)
    setPaymentAmount(invoice.outstanding.toFixed(2))
    setPaymentMethod('CASH')
    setPaymentReference('')
    setPaymentError('')
  }

  async function recordCustomerPayment(
      event: FormEvent<HTMLFormElement>,
  ) {
    event.preventDefault()

    if (!paymentInvoice || !statementCustomer) return

    const amount = Number(paymentAmount)

    if (!Number.isFinite(amount) || amount <= 0) {
      setPaymentError('Enter a valid payment amount.')
      return
    }

    if (amount > paymentInvoice.outstanding) {
      setPaymentError('Payment cannot exceed the outstanding balance.')
      return
    }

    setPaymentSaving(true)
    setPaymentError('')
    setError('')
    setNotice('')

    try {
      await api.post<ApiResponse<unknown>>(
          `/invoices/${paymentInvoice.invoiceId}/payments`,
          {
            amount,
            paymentMethod,
            paymentReference: paymentReference.trim() || null,
          },
      )

      setNotice(
          `Payment recorded for invoice ${paymentInvoice.invoiceNumber}.`,
      )

      setPaymentInvoice(null)
      await loadCustomerStatement(statementCustomer)
    } catch (paymentActionError) {
      setPaymentError(getErrorMessage(paymentActionError))
    } finally {
      setPaymentSaving(false)
    }
  }

  function copyBillingToShipping() {
    setForm((current) => ({
      ...current,
      shippingAddressLine1: current.billingAddressLine1,
      shippingAddressLine2: current.billingAddressLine2,
      shippingCity: current.billingCity,
      shippingState: current.billingState,
      shippingStateCode: current.billingStateCode,
      shippingPostalCode: current.billingPostalCode,
    }))
  }

  const canGoBack = page > 0
  const canGoForward = page + 1 < totalPages

  return (
    <div className="customers-page">
      <div className="customers-heading">
        <div>
          <p className="eyebrow">CUSTOMER DIRECTORY</p>
          <h1>Customers</h1>
          <p className="customers-subtitle">
            Manage customer details, GST information and billing addresses.
          </p>
        </div>

        {isAdmin && (
          <button
            className="customers-primary-button"
            type="button"
            onClick={openCreateModal}
          >
            <Plus size={17} />
            Add customer
          </button>
        )}
      </div>

      {notice && (
        <div className="customers-alert success">
          <Check size={17} />
          <span>{notice}</span>
          <button type="button" onClick={() => setNotice('')} aria-label="Dismiss">
            <X size={16} />
          </button>
        </div>
      )}

      {error && !modalOpen && (
        <div className="customers-alert error">
          <span>{error}</span>
          <button type="button" onClick={() => setError('')} aria-label="Dismiss">
            <X size={16} />
          </button>
        </div>
      )}

      <form className="customers-toolbar" onSubmit={applySearch}>
        <label className="customers-search">
          <Search size={17} />
          <input
            value={search}
            onChange={(event) => setSearch(event.target.value)}
            placeholder="Search name, phone, email or GSTIN"
          />
          {search && (
            <button type="button" onClick={() => setSearch('')}>
              Clear
            </button>
          )}
        </label>

        <select
          aria-label="Customer type"
          value={typeFilter}
          onChange={(event) => {
            setPage(0)
            setTypeFilter(event.target.value)
          }}
        >
          <option value="">All types</option>
          <option value="BUSINESS">Business</option>
          <option value="INDIVIDUAL">Individual</option>
        </select>

        <select
          aria-label="Customer status"
          value={activeFilter}
          onChange={(event) => {
            setPage(0)
            setActiveFilter(event.target.value)
          }}
        >
          <option value="true">Active</option>
          <option value="false">Inactive</option>
          <option value="">All statuses</option>
        </select>

        <button className="customers-secondary-button" type="submit">
          Search
        </button>

        <button
          className="customers-icon-button"
          type="button"
          onClick={() => void loadCustomers()}
          disabled={loading}
          title="Refresh"
          aria-label="Refresh customers"
        >
          <RefreshCw size={16} />
        </button>
      </form>

      <section className="customers-table-card">
        <div className="customers-table-header">
          <div>
            <h2>Customer records</h2>
            <p>{totalElements} customer{totalElements === 1 ? '' : 's'} found</p>
          </div>
          <span className="customers-count">{totalElements}</span>
        </div>

        {loading ? (
          <div className="customers-state">Loading customers…</div>
        ) : customers.length === 0 ? (
          <div className="customers-empty">
            <div className="customers-empty-icon">
              <Users size={23} />
            </div>
            <h3>No customers found</h3>
            <p>Try changing the search or status filters.</p>
          </div>
        ) : (
          <div className="customers-table-scroll">
            <table className="customers-table">
              <thead>
                <tr>
                  <th>Customer</th>
                  <th>Type</th>
                  <th>Contact</th>
                  <th>GSTIN</th>
                  <th>Billing location</th>
                  <th>Status</th>
                  <th>Added</th>
                  <th>Account</th>
                  <th>Orders</th>
                  {isAdmin && <th>Actions</th>}
                </tr>
              </thead>
              <tbody>
                {customers.map((customer) => (
                  <tr key={customer.id}>
                    <td>
                      <div className="customers-name-cell">
                        <strong>{customer.name}</strong>
                        <span>{customer.email || 'No email'}</span>
                      </div>
                    </td>
                    <td>
                      <span className="customers-type-chip">
                        {customer.customerType === 'BUSINESS'
                          ? 'Business'
                          : 'Individual'}
                      </span>
                    </td>
                    <td>{customer.phone || '—'}</td>
                    <td>{customer.gstin || '—'}</td>
                    <td>{addressSummary(customer)}</td>
                    <td>
                      <span
                        className={`customers-status ${
                          customer.active ? 'active' : 'inactive'
                        }`}
                      >
                        {customer.active ? 'Active' : 'Inactive'}
                      </span>
                    </td>
                    <td>{formatDate(customer.createdAt)}</td>
                    <td>
                      <button
                          className="customers-secondary-button"
                          type="button"
                          onClick={() => void loadCustomerStatement(customer)}
                      >
                        Account statement
                      </button>
                    </td>

                    <td>
                      <button
                          className="customers-secondary-button"
                          type="button"
                          onClick={() => void loadCustomerOrders(customer)}
                      >
                        <History size={14} />
                        View orders
                      </button>
                    </td>
                    {isAdmin && (
                      <td>
                        <div className="customers-actions">
                          <button
                            className="customers-icon-button"
                            type="button"
                            onClick={() => openEditModal(customer)}
                            title="Edit customer"
                            aria-label={`Edit ${customer.name}`}
                          >
                            <Edit size={15} />
                          </button>
                          <button
                            className={`customers-status-button ${
                              customer.active ? 'deactivate' : 'activate'
                            }`}
                            type="button"
                            onClick={() => void toggleActive(customer)}
                          >
                            {customer.active ? 'Deactivate' : 'Activate'}
                          </button>
                        </div>
                      </td>
                    )}
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}

        <div className="customers-pagination">
          <span>
            Page {totalPages === 0 ? 0 : page + 1} of {totalPages}
          </span>
          <div>
            <button
              className="customers-secondary-button"
              type="button"
              disabled={!canGoBack || loading}
              onClick={() => setPage((current) => Math.max(0, current - 1))}
            >
              <ChevronLeft size={15} />
              Previous
            </button>
            <button
              className="customers-secondary-button"
              type="button"
              disabled={!canGoForward || loading}
              onClick={() => setPage((current) => current + 1)}
            >
              Next
              <ChevronRight size={15} />
            </button>
          </div>
        </div>
      </section>

      {historyCustomer && (
        <div
          className="customers-modal-backdrop"
          onMouseDown={closeCustomerHistory}
        >
          <section
            className="customers-modal customers-history-modal"
            role="dialog"
            aria-modal="true"
            aria-labelledby="customer-history-title"
            onMouseDown={(event) => event.stopPropagation()}
          >
            <div className="customers-modal-header">
              <div>
                <p className="eyebrow">CUSTOMER ACCOUNT</p>
                <h2 id="customer-history-title">
                  Order history — {historyCustomer.name}
                </h2>
                <p className="customers-subtitle">
                  {historyPageData?.totalElements ?? 0} order
                  {(historyPageData?.totalElements ?? 0) === 1 ? '' : 's'} found
                </p>
              </div>
              <button
                className="customers-icon-button"
                type="button"
                onClick={closeCustomerHistory}
                aria-label="Close order history"
              >
                <X size={18} />
              </button>
            </div>

            {historyError && (
              <div className="customers-alert error">
                <span>{historyError}</span>
              </div>
            )}

            {historyLoading ? (
              <div className="customers-state">Loading customer orders…</div>
            ) : historyOrders.length === 0 ? (
              <div className="customers-empty">
                <div className="customers-empty-icon">
                  <History size={23} />
                </div>
                <h3>No sales orders</h3>
                <p>This customer has no sales orders yet.</p>
              </div>
            ) : (
              <div className="customers-table-scroll">
                <table className="customers-table">
                  <thead>
                    <tr>
                      <th>Order number</th>
                      <th>Order date</th>
                      <th>Status</th>
                      <th>Subtotal</th>
                      <th>Tax</th>
                      <th>Total</th>
                    </tr>
                  </thead>
                  <tbody>
                    {historyOrders.map((order) => (
                      <tr key={order.id}>
                        <td><strong>{order.orderNumber}</strong></td>
                        <td>{formatDate(order.orderDate)}</td>
                        <td>
                          <span className="customers-type-chip">
                            {order.status}
                          </span>
                        </td>
                        <td>
                          {Number(order.subtotal).toLocaleString('en-IN', {
                            style: 'currency',
                            currency: 'INR',
                          })}
                        </td>
                        <td>
                          {Number(order.taxTotal).toLocaleString('en-IN', {
                            style: 'currency',
                            currency: 'INR',
                          })}
                        </td>
                        <td>
                          <strong>
                            {Number(order.grandTotal).toLocaleString('en-IN', {
                              style: 'currency',
                              currency: 'INR',
                            })}
                          </strong>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}

            <div className="customers-pagination">
              <span>
                Page {historyPageData?.totalPages ? historyPage + 1 : 0}
                {' '}of {historyPageData?.totalPages ?? 0}
              </span>
              <div>
                <button
                  className="customers-secondary-button"
                  type="button"
                  disabled={historyLoading || historyPage <= 0}
                  onClick={() =>
                    void loadCustomerOrders(historyCustomer, historyPage - 1)
                  }
                >
                  <ChevronLeft size={15} />
                  Previous
                </button>
                <button
                  className="customers-secondary-button"
                  type="button"
                  disabled={
                    historyLoading ||
                    !historyPageData ||
                    historyPage + 1 >= historyPageData.totalPages
                  }
                  onClick={() =>
                    void loadCustomerOrders(historyCustomer, historyPage + 1)
                  }
                >
                  Next
                  <ChevronRight size={15} />
                </button>
              </div>
            </div>
          </section>
        </div>
      )}

      {statementCustomer && (
          <div
              className="customers-modal-backdrop"
              onMouseDown={closeCustomerStatement}
          >
            <section
                className="customers-modal customers-history-modal"
                role="dialog"
                aria-modal="true"
                aria-labelledby="customer-statement-title"
                onMouseDown={(event) => event.stopPropagation()}
            >
              <div className="customers-modal-header">
                <div>
                  <p className="eyebrow">ACCOUNTS RECEIVABLE</p>
                  <h2 id="customer-statement-title">
                    Account statement — {statementCustomer.name}
                  </h2>
                  <p className="customers-subtitle">
                    Invoice balances and recorded customer payments
                  </p>
                </div>

                <button
                    className="customers-icon-button"
                    type="button"
                    onClick={closeCustomerStatement}
                    disabled={paymentSaving}
                    aria-label="Close account statement"
                >
                  <X size={18} />
                </button>
              </div>

              {statementError && (
                  <div className="customers-alert error">
                    <span>{statementError}</span>
                  </div>
              )}

              {statementLoading ? (
                  <div className="customers-state">
                    Loading account statement…
                  </div>
              ) : statement ? (
                  <>
                    <div className="customers-statement-summary">
                      <div>
                        <span>Total invoiced</span>
                        <strong>{formatCurrency(statement.totalInvoiced)}</strong>
                      </div>
                      <div>
                        <span>Total paid</span>
                        <strong>{formatCurrency(statement.totalPaid)}</strong>
                      </div>
                      <div>
                        <span>Credit notes applied</span>
                        <strong>{formatCurrency(statement.totalCredited)}</strong>
                      </div>
                      <div>
                        <span>Outstanding</span>
                        <strong>{formatCurrency(statement.outstanding)}</strong>
                      </div>
                    </div>

                    <section className="customers-receipts-section">
                      <div className="customers-receipts-heading">
                        <div>
                          <h3>Customer receipts</h3>
                          <p className="customers-subtitle">
                            Record money received independently of invoice allocation.
                          </p>
                        </div>
                        <button
                          className="customers-primary-button"
                          type="button"
                          onClick={openReceiptForm}
                        >
                          <Plus size={15} />
                          Record receipt
                        </button>
                      </div>

                      {receiptError && (
                        <div className="customers-alert error">
                          <span>{receiptError}</span>
                        </div>
                      )}

                      {receiptsLoading ? (
                        <div className="customers-state">Loading receipts…</div>
                      ) : receipts.length === 0 ? (
                        <div className="customers-empty">
                          <p>No customer receipts recorded.</p>
                        </div>
                      ) : (
                        <div className="customers-table-scroll">
                          <table className="customers-table">
                            <thead>
                              <tr>
                                <th>Received</th>
                                <th>Method</th>
                                <th>Reference</th>
                                <th>Amount</th>
                                <th>Allocated</th>
                                <th>Unallocated</th>
                                <th>Action</th>
                              </tr>
                            </thead>
                            <tbody>
                              {receipts.map((receipt) => (
                                <tr key={receipt.id}>
                                  <td>{formatDate(receipt.receivedAt)}</td>
                                  <td>{receipt.paymentMethod.replace('_', ' ')}</td>
                                  <td>{receipt.transactionReference || '—'}</td>
                                  <td>{formatCurrency(receipt.amount)}</td>
                                  <td>{formatCurrency(receipt.allocatedAmount)}</td>
                                  <td>
                                    <strong>
                                      {formatCurrency(receipt.unallocatedAmount)}
                                    </strong>
                                  </td>
                                  <td>
                                    <button
                                      className="customers-secondary-button"
                                      type="button"
                                      onClick={() => void openReceiptAllocations(receipt)}
                                    >
                                      <History size={14} />
                                      Allocations
                                    </button>
                                  </td>
                                </tr>
                              ))}
                            </tbody>
                          </table>
                        </div>
                      )}
                    </section>

                    {receiptFormOpen && (
                      <form
                        className="customers-payment-form"
                        onSubmit={recordCustomerReceipt}
                      >
                        <div className="customers-form-section">
                          <h3>Record customer receipt</h3>
                          <p className="customers-subtitle">
                            The receipt is recorded first. You can allocate it to invoices afterward.
                          </p>
                        </div>

                        {receiptError && (
                          <div className="customers-alert error">
                            <span>{receiptError}</span>
                          </div>
                        )}

                        <div className="customers-form-grid">
                          <label>
                            Amount *
                            <input
                              required
                              type="number"
                              min="0.01"
                              step="0.01"
                              value={receiptAmount}
                              onChange={(event) => setReceiptAmount(event.target.value)}
                            />
                          </label>

                          <label>
                            Payment method *
                            <select
                              required
                              value={receiptMethod}
                              onChange={(event) => setReceiptMethod(event.target.value)}
                            >
                              <option value="CASH">Cash</option>
                              <option value="UPI">UPI</option>
                              <option value="BANK_TRANSFER">Bank transfer</option>
                              <option value="CARD">Card</option>
                              <option value="CHEQUE">Cheque</option>
                              <option value="OTHER">Other</option>
                            </select>
                          </label>

                          <label className="wide">
                            Transaction reference
                            <input
                              maxLength={100}
                              value={receiptReference}
                              onChange={(event) => setReceiptReference(event.target.value)}
                              placeholder="UPI transaction ID, cheque number, etc."
                            />
                          </label>

                          <label className="wide">
                            Note
                            <textarea
                              maxLength={2000}
                              rows={2}
                              value={receiptNote}
                              onChange={(event) => setReceiptNote(event.target.value)}
                            />
                          </label>
                        </div>

                        <div className="customers-modal-footer">
                          <button
                            className="customers-secondary-button"
                            type="button"
                            disabled={receiptSaving}
                            onClick={() => setReceiptFormOpen(false)}
                          >
                            Cancel
                          </button>
                          <button
                            className="customers-primary-button"
                            type="submit"
                            disabled={receiptSaving}
                          >
                            {receiptSaving ? 'Recording…' : 'Record receipt'}
                          </button>
                        </div>
                      </form>
                    )}

                    {selectedReceipt && (
                      <form
                        className="customers-payment-form"
                        onSubmit={allocateCustomerReceipt}
                      >
                        <div className="customers-form-section">
                          <h3>Receipt allocations</h3>
                          <p className="customers-subtitle">
                            Receipt: {formatCurrency(selectedReceipt.amount)}
                            {' · '}Unallocated: {formatCurrency(selectedReceipt.unallocatedAmount)}
                          </p>
                        </div>

                        {allocationError && (
                          <div className="customers-alert error">
                            <span>{allocationError}</span>
                          </div>
                        )}

                        <h4>Existing allocations</h4>
                        {receiptAllocations.length === 0 ? (
                          <p className="customers-subtitle">No allocations yet.</p>
                        ) : (
                          <div className="customers-table-scroll">
                            <table className="customers-table">
                              <thead>
                                <tr>
                                  <th>Invoice</th>
                                  <th>Allocated amount</th>
                                  <th>Date</th>
                                </tr>
                              </thead>
                              <tbody>
                                {receiptAllocations.map((allocation) => (
                                  <tr key={allocation.id}>
                                    <td>{allocation.invoiceNumber}</td>
                                    <td>{formatCurrency(allocation.amount)}</td>
                                    <td>{formatDate(allocation.createdAt)}</td>
                                  </tr>
                                ))}
                              </tbody>
                            </table>
                          </div>
                        )}

                        <h4>Allocate to outstanding invoices</h4>
                        <p className="customers-subtitle">
                          Each invoice can appear only once per receipt. Already allocated invoices are excluded.
                        </p>

                        <div className="customers-table-scroll">
                          <table className="customers-table">
                            <thead>
                              <tr>
                                <th>Invoice</th>
                                <th>Outstanding</th>
                                <th>Allocate now</th>
                              </tr>
                            </thead>
                            <tbody>
                              {statement.invoices
                                .filter((invoice) =>
                                  invoice.outstanding > 0 &&
                                  !receiptAllocations.some(
                                    (allocation) => allocation.invoiceId === invoice.invoiceId,
                                  ),
                                )
                                .map((invoice) => (
                                  <tr key={invoice.invoiceId}>
                                    <td>{invoice.invoiceNumber}</td>
                                    <td>{formatCurrency(invoice.outstanding)}</td>
                                    <td>
                                      <input
                                        aria-label={`Allocation for ${invoice.invoiceNumber}`}
                                        className="customers-allocation-input"
                                        type="number"
                                        min="0"
                                        max={Math.min(
                                          invoice.outstanding,
                                          selectedReceipt.unallocatedAmount,
                                        )}
                                        step="0.01"
                                        value={allocationAmounts[invoice.invoiceId] ?? ''}
                                        onChange={(event) =>
                                          setAllocationAmounts((current) => ({
                                            ...current,
                                            [invoice.invoiceId]: event.target.value,
                                          }))
                                        }
                                      />
                                    </td>
                                  </tr>
                                ))}
                            </tbody>
                          </table>
                        </div>

                        <div className="customers-modal-footer">
                          <button
                            className="customers-secondary-button"
                            type="button"
                            disabled={allocationSaving}
                            onClick={() => {
                              setSelectedReceipt(null)
                              setAllocationError('')
                            }}
                          >
                            Close
                          </button>
                          <button
                            className="customers-primary-button"
                            type="submit"
                            disabled={allocationSaving || selectedReceipt.unallocatedAmount <= 0}
                          >
                            {allocationSaving ? 'Allocating…' : 'Save allocations'}
                          </button>
                        </div>
                      </form>
                    )}

                    {statement.invoices.length === 0 ? (
                        <div className="customers-empty">
                          <h3>No issued invoices</h3>
                          <p>This customer has no issued invoices to display.</p>
                        </div>
                    ) : (
                        <div className="customers-table-scroll">
                          <table className="customers-table">
                            <thead>
                            <tr>
                              <th>Invoice</th>
                              <th>Date</th>
                              <th>Due date</th>
                              <th>Total</th>
                              <th>Paid</th>
                              <th>Credited</th>
                              <th>Outstanding</th>
                              <th>Status</th>
                              <th>Payment</th>
                            </tr>
                            </thead>
                            <tbody>
                            {statement.invoices.map((invoice) => (
                                <tr key={invoice.invoiceId}>
                                  <td>
                                    <strong>{invoice.invoiceNumber}</strong>
                                  </td>
                                  <td>{formatDate(invoice.invoiceDate)}</td>
                                  <td>
                                    <div>{formatDueDate(invoice.dueDate)}</div>
                                    {invoice.outstanding > 0 &&
                                      getDaysOverdue(invoice.dueDate) > 0 && (
                                        <small className="customers-overdue">
                                          {getDaysOverdue(invoice.dueDate)} days overdue
                                        </small>
                                      )}
                                  </td>
                                  <td>{formatCurrency(invoice.invoiceTotal)}</td>
                                  <td>{formatCurrency(invoice.amountPaid)}</td>
                                  <td>{formatCurrency(invoice.amountCredited)}</td>
                                  <td>
                                    <strong>
                                      {formatCurrency(invoice.outstanding)}
                                    </strong>
                                  </td>
                                  <td>
                        <span className="customers-type-chip">
                          {invoice.outstanding <= 0
                              ? 'PAID'
                              : invoice.amountPaid + invoice.amountCredited > 0
                                  ? 'PARTIALLY PAID'
                                  : 'UNPAID'}
                        </span>
                                  </td>
                                  <td>
                                    {invoice.outstanding > 0 ? (
                                        <button
                                            className="customers-secondary-button"
                                            type="button"
                                            onClick={() => openPaymentForm(invoice)}
                                        >
                                          Record payment
                                        </button>
                                    ) : (
                                        '—'
                                    )}
                                  </td>
                                </tr>
                            ))}
                            </tbody>
                          </table>
                        </div>
                    )}

                    {paymentInvoice && (
                        <form
                            className="customers-payment-form"
                            onSubmit={recordCustomerPayment}
                        >
                          <div className="customers-form-section">
                            <h3>
                              Record payment — {paymentInvoice.invoiceNumber}
                            </h3>
                            <p className="customers-subtitle">
                              Outstanding: {formatCurrency(paymentInvoice.outstanding)}
                            </p>
                          </div>

                          {paymentError && (
                              <div className="customers-alert error">
                                <span>{paymentError}</span>
                              </div>
                          )}

                          <div className="customers-form-grid">
                            <label>
                              Amount *
                              <input
                                  required
                                  type="number"
                                  min="0.01"
                                  max={paymentInvoice.outstanding}
                                  step="0.01"
                                  value={paymentAmount}
                                  onChange={(event) =>
                                      setPaymentAmount(event.target.value)
                                  }
                              />
                            </label>

                            <label>
                              Payment method *
                              <select
                                  required
                                  value={paymentMethod}
                                  onChange={(event) =>
                                      setPaymentMethod(event.target.value)
                                  }
                              >
                                <option value="CASH">Cash</option>
                                <option value="UPI">UPI</option>
                                <option value="BANK_TRANSFER">Bank transfer</option>
                                <option value="CARD">Card</option>
                                <option value="CHEQUE">Cheque</option>
                                <option value="OTHER">Other</option>
                              </select>
                            </label>

                            <label className="wide">
                              Payment reference
                              <input
                                  maxLength={100}
                                  value={paymentReference}
                                  onChange={(event) =>
                                      setPaymentReference(event.target.value)
                                  }
                                  placeholder="UPI transaction ID, cheque number, etc."
                              />
                            </label>
                          </div>

                          <div className="customers-modal-footer">
                            <button
                                className="customers-secondary-button"
                                type="button"
                                disabled={paymentSaving}
                                onClick={() => {
                                  setPaymentInvoice(null)
                                  setPaymentError('')
                                }}
                            >
                              Cancel
                            </button>

                            <button
                                className="customers-primary-button"
                                type="submit"
                                disabled={paymentSaving}
                            >
                              {paymentSaving ? 'Recording…' : 'Record payment'}
                            </button>
                          </div>
                        </form>
                    )}
                  </>
              ) : null}
            </section>
          </div>
      )}
      {modalOpen && (
        <div className="customers-modal-backdrop" onMouseDown={closeModal}>
          <section
            className="customers-modal"
            role="dialog"
            aria-modal="true"
            aria-labelledby="customer-modal-title"
            onMouseDown={(event) => event.stopPropagation()}
          >
            <div className="customers-modal-header">
              <div>
                <p className="eyebrow">
                  {editingCustomer ? 'CUSTOMER DETAILS' : 'NEW CUSTOMER'}
                </p>
                <h2 id="customer-modal-title">
                  {editingCustomer ? 'Edit customer' : 'Add customer'}
                </h2>
              </div>
              <button
                className="customers-icon-button"
                type="button"
                onClick={closeModal}
                disabled={saving}
                aria-label="Close"
              >
                <X size={18} />
              </button>
            </div>

            {error && (
              <div className="customers-alert error">
                <span>{error}</span>
              </div>
            )}

            <form onSubmit={saveCustomer}>
              <div className="customers-form-grid">
                <label className="wide">
                  Customer name *
                  <input
                    required
                    maxLength={180}
                    value={form.name}
                    onChange={(event) => updateField('name', event.target.value)}
                  />
                </label>

                <label>
                  Customer type *
                  <select
                    required
                    value={form.customerType}
                    onChange={(event) =>
                      updateField(
                        'customerType',
                        event.target.value as CustomerType,
                      )
                    }
                  >
                    <option value="BUSINESS">Business</option>
                    <option value="INDIVIDUAL">Individual</option>
                  </select>
                </label>

                <label>
                  Payment terms
                  <select
                    required
                    value={form.paymentTermsDays}
                    onChange={(event) =>
                      updateField('paymentTermsDays', Number(event.target.value))
                    }
                  >
                    <option value={0}>Immediate (0 days)</option>
                    <option value={7}>7 days</option>
                    <option value={15}>15 days</option>
                    <option value={30}>30 days</option>
                    <option value={45}>45 days</option>
                    <option value={60}>60 days</option>
                  </select>
                </label>

                <label>
                  GSTIN
                  <input
                    maxLength={15}
                    value={form.gstin}
                    onChange={(event) =>
                      updateField('gstin', event.target.value.toUpperCase())
                    }
                    placeholder="15-character GSTIN"
                  />
                </label>

                <label>
                  Contact person
                  <input
                    maxLength={120}
                    value={form.contactPerson}
                    onChange={(event) =>
                      updateField('contactPerson', event.target.value)
                    }
                  />
                </label>

                <label>
                  Phone
                  <input
                    maxLength={20}
                    value={form.phone}
                    onChange={(event) => updateField('phone', event.target.value)}
                  />
                </label>

                <label>
                  Email
                  <input
                    type="email"
                    maxLength={255}
                    value={form.email}
                    onChange={(event) => updateField('email', event.target.value)}
                  />
                </label>

                <div className="customers-form-section wide">
                  <h3>Billing address</h3>
                </div>

                <label className="wide">
                  Address line 1
                  <input
                    maxLength={200}
                    value={form.billingAddressLine1}
                    onChange={(event) =>
                      updateField('billingAddressLine1', event.target.value)
                    }
                  />
                </label>

                <label className="wide">
                  Address line 2
                  <input
                    maxLength={200}
                    value={form.billingAddressLine2}
                    onChange={(event) =>
                      updateField('billingAddressLine2', event.target.value)
                    }
                  />
                </label>

                <label>
                  City
                  <input
                    maxLength={100}
                    value={form.billingCity}
                    onChange={(event) =>
                      updateField('billingCity', event.target.value)
                    }
                  />
                </label>

                <label>
                  State
                  <input
                    maxLength={100}
                    value={form.billingState}
                    onChange={(event) =>
                      updateField('billingState', event.target.value)
                    }
                  />
                </label>

                <label>
                  State code
                  <input
                    maxLength={2}
                    inputMode="numeric"
                    value={form.billingStateCode}
                    onChange={(event) =>
                      updateField('billingStateCode', event.target.value)
                    }
                    placeholder="e.g. 19"
                  />
                </label>

                <label>
                  PIN code
                  <input
                    maxLength={6}
                    inputMode="numeric"
                    value={form.billingPostalCode}
                    onChange={(event) =>
                      updateField('billingPostalCode', event.target.value)
                    }
                  />
                </label>

                <div className="customers-form-section wide customers-shipping-heading">
                  <h3>Shipping address</h3>
                  <button
                    className="customers-secondary-button"
                    type="button"
                    onClick={copyBillingToShipping}
                  >
                    Copy billing address
                  </button>
                </div>

                <label className="wide">
                  Address line 1
                  <input
                    maxLength={200}
                    value={form.shippingAddressLine1}
                    onChange={(event) =>
                      updateField('shippingAddressLine1', event.target.value)
                    }
                  />
                </label>

                <label className="wide">
                  Address line 2
                  <input
                    maxLength={200}
                    value={form.shippingAddressLine2}
                    onChange={(event) =>
                      updateField('shippingAddressLine2', event.target.value)
                    }
                  />
                </label>

                <label>
                  City
                  <input
                    maxLength={100}
                    value={form.shippingCity}
                    onChange={(event) =>
                      updateField('shippingCity', event.target.value)
                    }
                  />
                </label>

                <label>
                  State
                  <input
                    maxLength={100}
                    value={form.shippingState}
                    onChange={(event) =>
                      updateField('shippingState', event.target.value)
                    }
                  />
                </label>

                <label>
                  State code
                  <input
                    maxLength={2}
                    inputMode="numeric"
                    value={form.shippingStateCode}
                    onChange={(event) =>
                      updateField('shippingStateCode', event.target.value)
                    }
                  />
                </label>

                <label>
                  PIN code
                  <input
                    maxLength={6}
                    inputMode="numeric"
                    value={form.shippingPostalCode}
                    onChange={(event) =>
                      updateField('shippingPostalCode', event.target.value)
                    }
                  />
                </label>

                <label className="wide">
                  Notes
                  <textarea
                    rows={3}
                    maxLength={500}
                    value={form.notes}
                    onChange={(event) => updateField('notes', event.target.value)}
                  />
                </label>
              </div>

              <div className="customers-modal-footer">
                <button
                  className="customers-secondary-button"
                  type="button"
                  onClick={closeModal}
                  disabled={saving}
                >
                  Cancel
                </button>
                <button
                  className="customers-primary-button"
                  type="submit"
                  disabled={saving}
                >
                  {saving ? 'Saving…' : editingCustomer ? 'Save changes' : 'Create customer'}
                </button>
              </div>
            </form>
          </section>
        </div>
      )}
    </div>
  )
}
