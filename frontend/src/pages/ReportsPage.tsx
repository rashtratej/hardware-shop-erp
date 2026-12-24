import { useCallback, useEffect, useState } from 'react'
import { AxiosError } from 'axios'
import { RefreshCw, ChartNoAxesCombined } from 'lucide-react'
import { api } from '../api/client'
import type { ApiResponse } from '../api/client'
import './ReportsPage.css'

interface SupplierAging {
  supplierId: string
  supplierName: string
  outstanding: number
  current: number
  days1To30: number
  days31To60: number
  days61To90: number
  over90Days: number
}

interface ApAging {
  totalOutstanding: number
  current: number
  days1To30: number
  days31To60: number
  days61To90: number
  over90Days: number
  suppliers: SupplierAging[]
}

const currency = (value: number) =>
  new Intl.NumberFormat('en-IN', {
    style: 'currency',
    currency: 'INR',
    maximumFractionDigits: 2,
  }).format(value || 0)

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

export default function ReportsPage() {
  const [report, setReport] = useState<ApAging | null>(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')

  const loadReport = useCallback(async () => {
    setLoading(true)
    setError('')

    try {
      const response = await api.get<ApiResponse<ApAging>>(
        '/reports/ap/aging',
      )

      setReport(response.data.data)
    } catch (requestError) {
      setError(getErrorMessage(requestError))
    } finally {
      setLoading(false)
    }
  }, [])

  useEffect(() => {
    void Promise.resolve().then(() => loadReport())
  }, [loadReport])

  return (
    <div className="reports-page">
      <div className="page-heading reports-heading">
        <div>
          <p className="eyebrow">FINANCIAL REPORTS</p>
          <h1>Accounts Payable Aging</h1>
          <p className="page-description">
            Outstanding supplier bills grouped by due date, after recorded cash payments and supplier credit applications.
          </p>
        </div>

        <button
          className="reports-refresh-button"
          type="button"
          onClick={() => void loadReport()}
          disabled={loading}
        >
          <RefreshCw size={16} className={loading ? 'reports-spinning' : ''} />
          Refresh
        </button>
      </div>

      {error && (
        <div className="reports-alert error" role="alert">
          {error}
        </div>
      )}

      {loading && !report ? (
        <div className="reports-state">Loading accounts payable report…</div>
      ) : report ? (
        <>
          <div className="reports-summary-grid">
            <SummaryCard
              label="Total Outstanding"
              value={currency(report.totalOutstanding)}
              emphasis
            />
            <SummaryCard
              label="Current"
              value={currency(report.current)}
            />
            <SummaryCard
              label="1–30 Days Overdue"
              value={currency(report.days1To30)}
            />
            <SummaryCard
              label="31–60 Days Overdue"
              value={currency(report.days31To60)}
            />
            <SummaryCard
              label="61–90 Days Overdue"
              value={currency(report.days61To90)}
            />
            <SummaryCard
              label="Over 90 Days"
              value={currency(report.over90Days)}
            />
          </div>

          <section className="reports-panel">
            <div className="reports-panel-heading">
              <div>
                <h2>Supplier Aging</h2>
                <p>
                  {report.suppliers.length} supplier
                  {report.suppliers.length === 1 ? '' : 's'} with outstanding
                  balances
                </p>
              </div>
              <ChartNoAxesCombined size={20} />
            </div>

            {report.suppliers.length === 0 ? (
              <div className="reports-empty">
                No outstanding supplier bills.
              </div>
            ) : (
              <div className="reports-table-scroll">
                <table className="reports-table">
                  <thead>
                    <tr>
                      <th>Supplier</th>
                      <th className="numeric">Current</th>
                      <th className="numeric">1–30</th>
                      <th className="numeric">31–60</th>
                      <th className="numeric">61–90</th>
                      <th className="numeric">Over 90</th>
                      <th className="numeric">Outstanding</th>
                    </tr>
                  </thead>
                  <tbody>
                    {report.suppliers.map((supplier) => (
                      <tr key={supplier.supplierId}>
                        <td className="reports-supplier-name">
                          {supplier.supplierName}
                        </td>
                        <td className="numeric">
                          {currency(supplier.current)}
                        </td>
                        <td className="numeric">
                          {currency(supplier.days1To30)}
                        </td>
                        <td className="numeric">
                          {currency(supplier.days31To60)}
                        </td>
                        <td className="numeric">
                          {currency(supplier.days61To90)}
                        </td>
                        <td className="numeric reports-overdue">
                          {currency(supplier.over90Days)}
                        </td>
                        <td className="numeric reports-total">
                          {currency(supplier.outstanding)}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                  <tfoot>
                    <tr>
                      <th>Total</th>
                      <th className="numeric">{currency(report.current)}</th>
                      <th className="numeric">
                        {currency(report.days1To30)}
                      </th>
                      <th className="numeric">
                        {currency(report.days31To60)}
                      </th>
                      <th className="numeric">
                        {currency(report.days61To90)}
                      </th>
                      <th className="numeric">
                        {currency(report.over90Days)}
                      </th>
                      <th className="numeric">
                        {currency(report.totalOutstanding)}
                      </th>
                    </tr>
                  </tfoot>
                </table>
              </div>
            )}
          </section>

          <p className="reports-footnote">
            Aging is calculated from supplier bill due dates. “Current” means
            not yet overdue or due today.
          </p>
        </>
      ) : !error ? (
        <div className="reports-state">No report data available.</div>
      ) : null}
    </div>
  )
}

function SummaryCard({
  label,
  value,
  emphasis = false,
}: {
  label: string
  value: string
  emphasis?: boolean
}) {
  return (
    <div className={`reports-summary-card${emphasis ? ' emphasis' : ''}`}>
      <span>{label}</span>
      <strong>{value}</strong>
    </div>
  )
}
