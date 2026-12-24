import { useCallback, useEffect, useState } from 'react'
import { api } from '../api/client'
import type { ApiResponse } from '../api/client'
import './SuppliersPage.css'

interface Supplier {
    id: string
    name: string
    gstin?: string | null
    contactPerson?: string | null
    phone?: string | null
    email?: string | null
    address?: string | null
}

interface SupplierPage {
    content: Supplier[]
    totalPages: number
    totalElements: number
    number: number
    size: number
}

interface StatementTransaction {
    transactionDate: string
    type: 'BILL' | 'PAYMENT' | string
    reference: string
    debit: number
    credit: number
    balance: number
}

interface SupplierStatement {
    supplierId: string
    supplierName: string
    from: string
    to: string
    openingBalance: number
    totalBilled: number
    totalPaid: number
    totalCredited: number
    closingBalance: number
    transactions: StatementTransaction[]
}

function currency(value: number | string | null | undefined): string {
    return new Intl.NumberFormat('en-IN', {
        style: 'currency',
        currency: 'INR',
        maximumFractionDigits: 2,
    }).format(Number(value ?? 0))
}

function getErrorMessage(error: unknown): string {
    if (typeof error === 'object' && error !== null && 'response' in error) {
        const response = error.response as {
            data?: { message?: string }
        }

        if (response.data?.message) {
            return response.data.message
        }
    }

    return error instanceof Error ? error.message : 'An unexpected error occurred'
}

function today(): string {
    return new Date().toISOString().slice(0, 10)
}

function daysAgo(days: number): string {
    const date = new Date()
    date.setDate(date.getDate() - days)
    return date.toISOString().slice(0, 10)
}

export default function SuppliersPage() {
    const [suppliers, setSuppliers] = useState<Supplier[]>([])
    const [page, setPage] = useState(0)
    const [totalPages, setTotalPages] = useState(0)
    const [search, setSearch] = useState('')
    const [loading, setLoading] = useState(false)
    const [error, setError] = useState('')

    const [selectedSupplier, setSelectedSupplier] = useState<Supplier | null>(null)
    const [statement, setStatement] = useState<SupplierStatement | null>(null)
    const [statementFrom, setStatementFrom] = useState(daysAgo(30))
    const [statementTo, setStatementTo] = useState(today())
    const [statementLoading, setStatementLoading] = useState(false)
    const [statementError, setStatementError] = useState('')

    const loadSuppliers = useCallback(async () => {
        setLoading(true)
        setError('')

        try {
            const params = new URLSearchParams({
                page: String(page),
                size: '20',
            })

            if (search.trim()) {
                params.set('search', search.trim())
            }

            const response = await api.get<ApiResponse<SupplierPage>>(
                `/suppliers?${params.toString()}`,
            )

            setSuppliers(response.data.data.content ?? [])
            setTotalPages(response.data.data.totalPages ?? 0)
        } catch (err) {
            setError(getErrorMessage(err))
        } finally {
            setLoading(false)
        }
    }, [page, search])

    useEffect(() => {
        void Promise.resolve().then(() => loadSuppliers())
    }, [loadSuppliers])

    const loadStatement = useCallback(async () => {
        if (!selectedSupplier) return

        if (statementFrom && statementTo && statementFrom > statementTo) {
            setStatementError('From date cannot be after the To date.')
            return
        }

        setStatementLoading(true)
        setStatementError('')
        setStatement(null)

        try {
            const params = new URLSearchParams()

            if (statementFrom) params.set('from', statementFrom)
            if (statementTo) params.set('to', statementTo)

            const query = params.toString()
            const endpoint =
                `/reports/ap/suppliers/${selectedSupplier.id}/statement` +
                (query ? `?${query}` : '')

            const response = await api.get<ApiResponse<SupplierStatement>>(endpoint)
            setStatement(response.data.data)
        } catch (err) {
            setStatementError(getErrorMessage(err))
        } finally {
            setStatementLoading(false)
        }
    }, [selectedSupplier, statementFrom, statementTo])

    const openStatement = (supplier: Supplier) => {
        setSelectedSupplier(supplier)
        setStatement(null)
        setStatementError('')
        setStatementFrom(daysAgo(30))
        setStatementTo(today())
    }

    useEffect(() => {
        if (selectedSupplier) {
            void Promise.resolve().then(() => loadStatement())
        }
    }, [selectedSupplier, loadStatement])

    return (
        <div className="suppliers-page">
            <div className="suppliers-page-header">
                <div>
                    <h1>Suppliers</h1>
                    <p>Manage suppliers and review their account statements.</p>
                </div>

                <button
                    className="suppliers-button secondary"
                    onClick={() => void loadSuppliers()}
                    disabled={loading}
                >
                    Refresh
                </button>
            </div>

            <div className="suppliers-toolbar">
                <input
                    type="search"
                    value={search}
                    placeholder="Search suppliers..."
                    onChange={(event) => {
                        setSearch(event.target.value)
                        setPage(0)
                    }}
                />
            </div>

            {error && <div className="suppliers-error">{error}</div>}

            <div className="suppliers-table-wrapper">
                <table className="suppliers-table">
                    <thead>
                    <tr>
                        <th>Supplier</th>
                        <th>Contact Person</th>
                        <th>Phone</th>
                        <th>Email</th>
                        <th>GSTIN</th>
                        <th>Actions</th>
                    </tr>
                    </thead>

                    <tbody>
                    {loading ? (
                        <tr>
                            <td colSpan={6} className="suppliers-empty">
                                Loading suppliers...
                            </td>
                        </tr>
                    ) : suppliers.length === 0 ? (
                        <tr>
                            <td colSpan={6} className="suppliers-empty">
                                No suppliers found.
                            </td>
                        </tr>
                    ) : (
                        suppliers.map((supplier) => (
                            <tr key={supplier.id}>
                                <td>
                                    <strong>{supplier.name}</strong>
                                    {supplier.address && (
                                        <div className="suppliers-subtext">{supplier.address}</div>
                                    )}
                                </td>
                                <td>{supplier.contactPerson || '—'}</td>
                                <td>{supplier.phone || '—'}</td>
                                <td>{supplier.email || '—'}</td>
                                <td>{supplier.gstin || '—'}</td>
                                <td>
                                    <button
                                        className="suppliers-button"
                                        onClick={() => openStatement(supplier)}
                                    >
                                        Account Statement
                                    </button>
                                </td>
                            </tr>
                        ))
                    )}
                    </tbody>
                </table>
            </div>

            <div className="suppliers-pagination">
        <span>
          Page {page + 1} of {Math.max(totalPages, 1)}
        </span>

                <div>
                    <button
                        className="suppliers-button secondary"
                        disabled={page <= 0 || loading}
                        onClick={() => setPage((current) => current - 1)}
                    >
                        Previous
                    </button>
                    <button
                        className="suppliers-button secondary"
                        disabled={page + 1 >= totalPages || loading}
                        onClick={() => setPage((current) => current + 1)}
                    >
                        Next
                    </button>
                </div>
            </div>

            {selectedSupplier && (
                <div
                    className="supplier-statement-overlay"
                    onClick={() => setSelectedSupplier(null)}
                >
                    <section
                        className="supplier-statement-modal"
                        onClick={(event) => event.stopPropagation()}
                    >
                        <div className="supplier-statement-header">
                            <div>
                                <h2>Account Statement</h2>
                                <p>{selectedSupplier.name}</p>
                            </div>

                            <button
                                className="suppliers-button secondary"
                                onClick={() => setSelectedSupplier(null)}
                            >
                                Close
                            </button>
                        </div>

                        <div className="supplier-statement-filters">
                            <label>
                                From
                                <input
                                    type="date"
                                    value={statementFrom}
                                    max={statementTo || undefined}
                                    onChange={(event) => setStatementFrom(event.target.value)}
                                />
                            </label>

                            <label>
                                To
                                <input
                                    type="date"
                                    value={statementTo}
                                    min={statementFrom || undefined}
                                    onChange={(event) => setStatementTo(event.target.value)}
                                />
                            </label>

                            <button
                                className="suppliers-button"
                                onClick={() => void loadStatement()}
                                disabled={statementLoading}
                            >
                                Apply Dates
                            </button>
                        </div>

                        {statementError && (
                            <div className="suppliers-error">{statementError}</div>
                        )}

                        {statementLoading ? (
                            <div className="suppliers-empty">Loading statement...</div>
                        ) : statement ? (
                            <>
                                <div className="supplier-statement-summary">
                                    <div>
                                        <span>Opening Balance</span>
                                        <strong>{currency(statement.openingBalance)}</strong>
                                    </div>
                                    <div>
                                        <span>Total Billed</span>
                                        <strong>{currency(statement.totalBilled)}</strong>
                                    </div>
                                    <div>
                                        <span>Total Paid</span>
                                        <strong>{currency(statement.totalPaid)}</strong>
                                    </div>
                                    <div>
                                        <span>Total Credited</span>
                                        <strong>{currency(statement.totalCredited)}</strong>
                                    </div>
                                    <div>
                                        <span>Closing Balance</span>
                                        <strong>{currency(statement.closingBalance)}</strong>
                                    </div>
                                </div>

                                <div className="suppliers-table-wrapper">
                                    <table className="suppliers-table statement-table">
                                        <thead>
                                        <tr>
                                            <th>Date</th>
                                            <th>Type</th>
                                            <th>Reference</th>
                                            <th className="numeric">Debit</th>
                                            <th className="numeric">Credit</th>
                                            <th className="numeric">Balance</th>
                                        </tr>
                                        </thead>
                                        <tbody>
                                        {statement.transactions.length === 0 ? (
                                            <tr>
                                                <td colSpan={6} className="suppliers-empty">
                                                    No transactions in this date range.
                                                </td>
                                            </tr>
                                        ) : (
                                            statement.transactions.map((transaction, index) => (
                                                <tr key={`${transaction.type}-${transaction.reference}-${index}`}>
                                                    <td>{transaction.transactionDate}</td>
                                                    <td>{transaction.type}</td>
                                                    <td>{transaction.reference}</td>
                                                    <td className="numeric">
                                                        {currency(transaction.debit)}
                                                    </td>
                                                    <td className="numeric">
                                                        {currency(transaction.credit)}
                                                    </td>
                                                    <td className="numeric">
                                                        {currency(transaction.balance)}
                                                    </td>
                                                </tr>
                                            ))
                                        )}
                                        </tbody>
                                    </table>
                                </div>
                            </>
                        ) : null}
                    </section>
                </div>
            )}
        </div>
    )
}