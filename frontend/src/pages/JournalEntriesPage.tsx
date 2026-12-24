import { useCallback, useEffect, useMemo, useState, type FormEvent } from 'react'
import { api, type ApiResponse } from '../api/client'
import { useAuth } from '../auth/AuthContext'
import './JournalEntriesPage.css'

type JournalStatus = 'DRAFT' | 'POSTED'

interface Account {
  id: string
  accountCode: string
  accountName: string
  accountType: string
  active: boolean
}

interface JournalLine {
  id: string
  lineNumber: number
  accountId: string
  accountCode: string
  accountName: string
  description: string | null
  debitAmount: number
  creditAmount: number
}

interface Journal {
  id: string
  journalNumber: string
  journalDate: string
  description: string
  status: JournalStatus
  accountingPeriodId: string
  accountingPeriodName: string
  sourceType: string | null
  sourceId: string | null
  reversalOfId: string | null
  createdByName: string
  postedByName: string | null
  createdAt: string
  postedAt: string | null
  totalDebits: number
  totalCredits: number
  lines: JournalLine[]
}

interface PageData<T> {
  content: T[]
  totalPages: number
  totalElements: number
  number: number
  size: number
}

interface LineForm {
  accountId: string
  debitAmount: string
  creditAmount: string
  description: string
}

const emptyLine: LineForm = {
  accountId: '',
  debitAmount: '',
  creditAmount: '',
  description: '',
}

function today() {
  return new Date().toLocaleDateString('en-CA')
}

function money(value: number) {
  return new Intl.NumberFormat('en-IN', {
    style: 'currency',
    currency: 'INR',
    minimumFractionDigits: 2,
  }).format(value ?? 0)
}

function getErrorMessage(error: unknown): string {
  if (typeof error === 'object' && error !== null && 'response' in error) {
    const response = error.response as {
      data?: { message?: string }
    }
    if (response.data?.message) return response.data.message
  }

  return error instanceof Error ? error.message : 'An unexpected error occurred.'
}

export default function JournalEntriesPage() {
  const { user } = useAuth()
  const isAdmin = user?.role === 'ADMIN'

  const [journals, setJournals] = useState<Journal[]>([])
  const [accounts, setAccounts] = useState<Account[]>([])
  const [page, setPage] = useState(0)
  const [totalPages, setTotalPages] = useState(0)
  const [totalElements, setTotalElements] = useState(0)

  const [statusFilter, setStatusFilter] = useState('')
  const [fromDate, setFromDate] = useState('')
  const [toDate, setToDate] = useState('')

  const [loading, setLoading] = useState(false)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')

  const [createOpen, setCreateOpen] = useState(false)
  const [journalDate, setJournalDate] = useState(today())
  const [journalDescription, setJournalDescription] = useState('')
  const [saving, setSaving] = useState(false)

  const [selected, setSelected] = useState<Journal | null>(null)
  const [detailLoading, setDetailLoading] = useState(false)
  const [lineForm, setLineForm] = useState<LineForm>(emptyLine)
  const [lineSaving, setLineSaving] = useState(false)

  const [reverseOpen, setReverseOpen] = useState(false)
  const [reversalDate, setReversalDate] = useState(today())
  const [reversalDescription, setReversalDescription] = useState('')
  const [reversing, setReversing] = useState(false)

  const loadJournals = useCallback(async () => {
    setLoading(true)
    setError('')

    try {
      const params = new URLSearchParams({
        page: String(page),
        size: '20',
        sort: 'journalDate,desc',
      })

      if (statusFilter) params.set('status', statusFilter)
      if (fromDate) params.set('fromDate', fromDate)
      if (toDate) params.set('toDate', toDate)

      const response = await api.get<ApiResponse<PageData<Journal>>>(
        `/accounting/journals?${params.toString()}`,
      )

      setJournals(response.data.data.content ?? [])
      setTotalPages(response.data.data.totalPages ?? 0)
      setTotalElements(response.data.data.totalElements ?? 0)
    } catch (err) {
      setError(getErrorMessage(err))
    } finally {
      setLoading(false)
    }
  }, [page, statusFilter, fromDate, toDate])

  const loadAccounts = useCallback(async () => {
    try {
      const response = await api.get<ApiResponse<Account[]>>('/accounting/accounts')
      setAccounts((response.data.data ?? []).filter((account) => account.active))
    } catch (err) {
      setError(getErrorMessage(err))
    }
  }, [])

  useEffect(() => {
    void Promise.resolve().then(() => {
      void loadJournals()
      void loadAccounts()
    })
  }, [loadJournals, loadAccounts])

  const activeCount = useMemo(
    () => journals.filter((journal) => journal.status === 'DRAFT').length,
    [journals],
  )

  async function openDetails(journal: Journal) {
    setSelected(journal)
    setLineForm(emptyLine)
    setDetailLoading(true)
    setError('')

    try {
      const response = await api.get<ApiResponse<Journal>>(
        `/accounting/journals/${journal.id}`,
      )
      setSelected(response.data.data)
    } catch (err) {
      setError(getErrorMessage(err))
    } finally {
      setDetailLoading(false)
    }
  }

  async function refreshSelected(journalId: string) {
    const response = await api.get<ApiResponse<Journal>>(
      `/accounting/journals/${journalId}`,
    )
    setSelected(response.data.data)
    await loadJournals()
  }

  async function createDraft(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setError('')

    if (!journalDate || !journalDescription.trim()) {
      setError('Journal date and description are required.')
      return
    }

    setSaving(true)

    try {
      const response = await api.post<ApiResponse<Journal>>('/accounting/journals', {
        journalDate,
        description: journalDescription.trim(),
        sourceType: null,
        sourceId: null,
      })

      const created = response.data.data
      setCreateOpen(false)
      setJournalDescription('')
      setJournalDate(today())
      setNotice(`Draft ${created.journalNumber} created.`)
      await loadJournals()
      await openDetails(created)
    } catch (err) {
      setError(getErrorMessage(err))
    } finally {
      setSaving(false)
    }
  }

  async function addLine(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!selected || selected.status !== 'DRAFT') return

    const debit = Number(lineForm.debitAmount || 0)
    const credit = Number(lineForm.creditAmount || 0)

    if (!lineForm.accountId) {
      setError('Select an account.')
      return
    }

    if ((debit > 0) === (credit > 0)) {
      setError('Enter either a debit amount or a credit amount, not both.')
      return
    }

    if (!Number.isFinite(debit) || !Number.isFinite(credit) || debit < 0 || credit < 0) {
      setError('Enter valid positive amounts.')
      return
    }

    setLineSaving(true)
    setError('')

    try {
      await api.post<ApiResponse<Journal>>(
        `/accounting/journals/${selected.id}/lines`,
        {
          accountId: lineForm.accountId,
          debitAmount: debit,
          creditAmount: credit,
          description: lineForm.description.trim() || null,
        },
      )

      setLineForm(emptyLine)
      await refreshSelected(selected.id)
    } catch (err) {
      setError(getErrorMessage(err))
    } finally {
      setLineSaving(false)
    }
  }

  async function removeLine(line: JournalLine) {
    if (!selected || selected.status !== 'DRAFT') return
    if (!window.confirm(`Remove line ${line.lineNumber} from this journal?`)) return

    setError('')

    try {
      await api.delete<ApiResponse<Journal>>(
        `/accounting/journals/${selected.id}/lines/${line.id}`,
      )
      await refreshSelected(selected.id)
    } catch (err) {
      setError(getErrorMessage(err))
    }
  }

  async function postJournal() {
    if (!selected || !isAdmin) return

    if (selected.lines.length < 2 ||
        Number(selected.totalDebits) <= 0 ||
        Number(selected.totalDebits) !== Number(selected.totalCredits)) {
      setError('The journal must have at least two lines and equal, positive debit and credit totals.')
      return
    }

    if (!window.confirm(`Post journal ${selected.journalNumber}? Posted journals cannot be edited.`)) {
      return
    }

    setError('')

    try {
      await api.post<ApiResponse<Journal>>(
        `/accounting/journals/${selected.id}/post`,
      )
      setNotice(`${selected.journalNumber} posted successfully.`)
      await refreshSelected(selected.id)
    } catch (err) {
      setError(getErrorMessage(err))
    }
  }

  async function reverseJournal(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!selected || !isAdmin) return

    setReversing(true)
    setError('')

    try {
      const response = await api.post<ApiResponse<Journal>>(
        `/accounting/journals/${selected.id}/reverse`,
        {
          reversalDate,
          description: reversalDescription.trim() || null,
        },
      )

      setReverseOpen(false)
      setReversalDescription('')
      setNotice(`Reversal draft ${response.data.data.journalNumber} created.`)
      await loadJournals()
      await openDetails(response.data.data)
    } catch (err) {
      setError(getErrorMessage(err))
    } finally {
      setReversing(false)
    }
  }

  const difference = Number(selected?.totalDebits ?? 0) -
    Number(selected?.totalCredits ?? 0)

  const balanced = selected !== null &&
    selected.lines.length >= 2 &&
    Number(selected.totalDebits) > 0 &&
    Math.abs(difference) < 0.001

  return (
    <div className="journal-page">
      <header className="journal-header">
        <div>
          <p className="journal-eyebrow">ACCOUNTING</p>
          <h1>Journal Entries</h1>
          <p>Record, review and post double-entry accounting journals.</p>
        </div>
        <div className="journal-header-actions">
          <button className="journal-button secondary" onClick={() => void loadJournals()} disabled={loading}>
            Refresh
          </button>
          <button className="journal-button primary" onClick={() => {
            setError('')
            setCreateOpen(true)
          }}>
            + New Journal
          </button>
        </div>
      </header>

      {notice && <div className="journal-notice">{notice}</div>}
      {error && <div className="journal-error">{error}</div>}

      <section className="journal-summary">
        <div>
          <span>Total journal entries</span>
          <strong>{totalElements}</strong>
        </div>
        <div>
          <span>Drafts on this page</span>
          <strong>{activeCount}</strong>
        </div>
        <div>
          <span>Posted on this page</span>
          <strong>{journals.filter((item) => item.status === 'POSTED').length}</strong>
        </div>
      </section>

      <section className="journal-toolbar">
        <select
          value={statusFilter}
          onChange={(event) => {
            setStatusFilter(event.target.value)
            setPage(0)
          }}
          aria-label="Filter by status"
        >
          <option value="">All statuses</option>
          <option value="DRAFT">Draft</option>
          <option value="POSTED">Posted</option>
        </select>

        <label>
          From
          <input type="date" value={fromDate} onChange={(event) => {
            setFromDate(event.target.value)
            setPage(0)
          }} />
        </label>

        <label>
          To
          <input type="date" value={toDate} onChange={(event) => {
            setToDate(event.target.value)
            setPage(0)
          }} />
        </label>

        <button className="journal-button secondary small" onClick={() => {
          setStatusFilter('')
          setFromDate('')
          setToDate('')
          setPage(0)
        }}>
          Clear filters
        </button>
      </section>

      <div className="journal-table-wrapper">
        <table className="journal-table">
          <thead>
            <tr>
              <th>Journal number</th>
              <th>Date</th>
              <th>Description</th>
              <th>Debits</th>
              <th>Credits</th>
              <th>Status</th>
              <th></th>
            </tr>
          </thead>
          <tbody>
            {loading ? (
              <tr><td colSpan={7} className="journal-empty">Loading journal entries...</td></tr>
            ) : journals.length === 0 ? (
              <tr><td colSpan={7} className="journal-empty">No journal entries found.</td></tr>
            ) : journals.map((journal) => (
              <tr key={journal.id}>
                <td><strong>{journal.journalNumber}</strong></td>
                <td>{journal.journalDate}</td>
                <td className="journal-description-cell">{journal.description}</td>
                <td>{money(Number(journal.totalDebits))}</td>
                <td>{money(Number(journal.totalCredits))}</td>
                <td>
                  <span className={`journal-status ${journal.status.toLowerCase()}`}>
                    {journal.status}
                  </span>
                </td>
                <td>
                  <button className="journal-button secondary small" onClick={() => void openDetails(journal)}>
                    View
                  </button>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>

      <footer className="journal-pagination">
        <span>{totalElements} journal entries · Page {totalPages ? page + 1 : 0} of {totalPages}</span>
        <div>
          <button className="journal-button secondary small" disabled={page <= 0 || loading} onClick={() => setPage((value) => Math.max(0, value - 1))}>
            Previous
          </button>
          <button className="journal-button secondary small" disabled={page + 1 >= totalPages || loading} onClick={() => setPage((value) => value + 1)}>
            Next
          </button>
        </div>
      </footer>

      {createOpen && (
        <div className="journal-overlay">
          <section className="journal-modal">
            <div className="journal-modal-header">
              <div>
                <h2>Create journal draft</h2>
                <p>A draft is created first. You can then add its accounting lines.</p>
              </div>
              <button className="journal-close" onClick={() => setCreateOpen(false)}>×</button>
            </div>

            <form className="journal-form" onSubmit={createDraft}>
              <label>
                Journal date
                <input type="date" value={journalDate} required onChange={(event) => setJournalDate(event.target.value)} />
              </label>
              <label>
                Description
                <textarea value={journalDescription} required maxLength={500} rows={3} onChange={(event) => setJournalDescription(event.target.value)} />
              </label>
              <div className="journal-form-actions">
                <button type="button" className="journal-button secondary" onClick={() => setCreateOpen(false)} disabled={saving}>Cancel</button>
                <button type="submit" className="journal-button primary" disabled={saving}>{saving ? 'Creating...' : 'Create draft'}</button>
              </div>
            </form>
          </section>
        </div>
      )}

      {selected && (
        <div className="journal-overlay">
          <section className="journal-modal journal-detail-modal">
            <div className="journal-modal-header">
              <div>
                <p className="journal-eyebrow">JOURNAL DETAILS</p>
                <h2>{selected.journalNumber}</h2>
                <p>{selected.description}</p>
              </div>
              <button className="journal-close" onClick={() => setSelected(null)}>×</button>
            </div>

            {detailLoading ? (
              <p>Loading journal details...</p>
            ) : (
              <>
                <div className="journal-detail-meta">
                  <div><span>Date</span><strong>{selected.journalDate}</strong></div>
                  <div><span>Accounting period</span><strong>{selected.accountingPeriodName}</strong></div>
                  <div><span>Status</span><strong>{selected.status}</strong></div>
                  <div><span>Created by</span><strong>{selected.createdByName}</strong></div>
                  {selected.postedByName && <div><span>Posted by</span><strong>{selected.postedByName}</strong></div>}
                  {selected.reversalOfId && <div><span>Reversal of</span><strong>{selected.reversalOfId}</strong></div>}
                </div>

                <div className="journal-table-wrapper">
                  <table className="journal-table">
                    <thead>
                      <tr>
                        <th>Line</th>
                        <th>Account</th>
                        <th>Description</th>
                        <th>Debit</th>
                        <th>Credit</th>
                        {selected.status === 'DRAFT' && <th></th>}
                      </tr>
                    </thead>
                    <tbody>
                      {selected.lines.map((line) => (
                        <tr key={line.id}>
                          <td>{line.lineNumber}</td>
                          <td><strong>{line.accountCode}</strong><div className="journal-muted">{line.accountName}</div></td>
                          <td>{line.description || '—'}</td>
                          <td>{Number(line.debitAmount) > 0 ? money(Number(line.debitAmount)) : '—'}</td>
                          <td>{Number(line.creditAmount) > 0 ? money(Number(line.creditAmount)) : '—'}</td>
                          {selected.status === 'DRAFT' && (
                            <td>
                              <button className="journal-button danger small" onClick={() => void removeLine(line)}>
                                Remove
                              </button>
                            </td>
                          )}
                        </tr>
                      ))}
                      {selected.lines.length === 0 && (
                        <tr><td colSpan={selected.status === 'DRAFT' ? 6 : 5} className="journal-empty">No lines added yet.</td></tr>
                      )}
                    </tbody>
                    <tfoot>
                      <tr>
                        <th colSpan={3}>Totals</th>
                        <th>{money(Number(selected.totalDebits))}</th>
                        <th>{money(Number(selected.totalCredits))}</th>
                        {selected.status === 'DRAFT' && <th></th>}
                      </tr>
                    </tfoot>
                  </table>
                </div>

                <div className={`journal-balance ${balanced ? 'balanced' : 'unbalanced'}`}>
                  <div><span>Difference</span><strong>{money(Math.abs(difference))}</strong></div>
                  <strong>{balanced ? 'Balanced' : 'Not ready to post'}</strong>
                </div>

                {selected.status === 'DRAFT' && (
                  <form className="journal-line-form" onSubmit={addLine}>
                    <h3>Add journal line</h3>
                    <div className="journal-line-grid">
                      <label>
                        Account
                        <select value={lineForm.accountId} required onChange={(event) => setLineForm((current) => ({ ...current, accountId: event.target.value }))}>
                          <option value="">Select account</option>
                          {accounts.map((account) => (
                            <option key={account.id} value={account.id}>
                              {account.accountCode} — {account.accountName}
                            </option>
                          ))}
                        </select>
                      </label>
                      <label>
                        Debit
                        <input type="number" min="0" step="0.01" value={lineForm.debitAmount} onChange={(event) => setLineForm((current) => ({ ...current, debitAmount: event.target.value, creditAmount: event.target.value ? '' : current.creditAmount }))} />
                      </label>
                      <label>
                        Credit
                        <input type="number" min="0" step="0.01" value={lineForm.creditAmount} onChange={(event) => setLineForm((current) => ({ ...current, creditAmount: event.target.value, debitAmount: event.target.value ? '' : current.debitAmount }))} />
                      </label>
                      <label>
                        Line description
                        <input maxLength={300} value={lineForm.description} onChange={(event) => setLineForm((current) => ({ ...current, description: event.target.value }))} />
                      </label>
                    </div>
                    <button type="submit" className="journal-button primary" disabled={lineSaving}>
                      {lineSaving ? 'Adding...' : 'Add line'}
                    </button>
                  </form>
                )}

                <div className="journal-detail-actions">
                  {isAdmin && selected.status === 'DRAFT' && (
                    <button className="journal-button primary" disabled={!balanced} onClick={() => void postJournal()}>
                      Post journal
                    </button>
                  )}
                  {isAdmin && selected.status === 'POSTED' && (
                    <button className="journal-button danger" onClick={() => {
                      setReversalDate(today())
                      setReversalDescription('')
                      setReverseOpen(true)
                    }}>
                      Reverse journal
                    </button>
                  )}
                  <button className="journal-button secondary" onClick={() => setSelected(null)}>Close</button>
                </div>
              </>
            )}
          </section>
        </div>
      )}

      {reverseOpen && selected && (
        <div className="journal-overlay">
          <section className="journal-modal">
            <div className="journal-modal-header">
              <div>
                <h2>Reverse {selected.journalNumber}</h2>
                <p>This creates a new draft with debit and credit lines reversed.</p>
              </div>
              <button className="journal-close" onClick={() => setReverseOpen(false)}>×</button>
            </div>

            <form className="journal-form" onSubmit={reverseJournal}>
              <label>
                Reversal date
                <input type="date" required value={reversalDate} onChange={(event) => setReversalDate(event.target.value)} />
              </label>
              <label>
                Reason / description
                <textarea rows={3} maxLength={500} value={reversalDescription} onChange={(event) => setReversalDescription(event.target.value)} placeholder={`Reversal of ${selected.journalNumber}`} />
              </label>
              <div className="journal-form-actions">
                <button type="button" className="journal-button secondary" onClick={() => setReverseOpen(false)} disabled={reversing}>Cancel</button>
                <button type="submit" className="journal-button danger" disabled={reversing}>{reversing ? 'Creating...' : 'Create reversal draft'}</button>
              </div>
            </form>
          </section>
        </div>
      )}
    </div>
  )
}
