import { useCallback, useEffect, useState, type FormEvent } from 'react'
import { api } from '../api/client'
import type { ApiResponse } from '../api/client'
import { useAuth } from '../auth/AuthContext'
import './ChartOfAccountsPage.css'

type AccountType = 'ASSET' | 'LIABILITY' | 'EQUITY' | 'INCOME' | 'EXPENSE'
type NormalBalance = 'DEBIT' | 'CREDIT'

interface Account {
  id: string
  accountCode: string
  accountName: string
  accountType: AccountType
  normalBalance: NormalBalance
  parentAccountId: string | null
  parentAccountCode: string | null
  parentAccountName: string | null
  systemAccount: boolean
  active: boolean
  description: string | null
  createdAt: string
  updatedAt: string
}

interface AccountForm {
  accountCode: string
  accountName: string
  accountType: AccountType
  normalBalance: NormalBalance
  parentAccountId: string
  description: string
}

const initialForm: AccountForm = {
  accountCode: '',
  accountName: '',
  accountType: 'ASSET',
  normalBalance: 'DEBIT',
  parentAccountId: '',
  description: '',
}

const accountTypes: AccountType[] = [
  'ASSET',
  'LIABILITY',
  'EQUITY',
  'INCOME',
  'EXPENSE',
]

function getErrorMessage(error: unknown): string {
  if (typeof error === 'object' && error !== null && 'response' in error) {
    const response = error.response as {
      data?: { message?: string }
    }

    if (response.data?.message) return response.data.message
  }

  return error instanceof Error
    ? error.message
    : 'An unexpected error occurred.'
}

export default function ChartOfAccountsPage() {
  const { user } = useAuth()
  const isAdmin = user?.role === 'ADMIN'

  const [accounts, setAccounts] = useState<Account[]>([])
  const [typeFilter, setTypeFilter] = useState('')
  const [search, setSearch] = useState('')
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')

  const [modalOpen, setModalOpen] = useState(false)
  const [editingAccount, setEditingAccount] = useState<Account | null>(null)
  const [form, setForm] = useState<AccountForm>(initialForm)
  const [saving, setSaving] = useState(false)
  const [formError, setFormError] = useState('')

  const loadAccounts = useCallback(async () => {
    setLoading(true)
    setError('')

    try {
      const params = new URLSearchParams()

      if (typeFilter) params.set('accountType', typeFilter)

      const query = params.toString()
      const response = await api.get<ApiResponse<Account[]>>(
        `/accounting/accounts${query ? `?${query}` : ''}`,
      )

      setAccounts(response.data.data ?? [])
    } catch (err) {
      setError(getErrorMessage(err))
    } finally {
      setLoading(false)
    }
  }, [typeFilter])

  useEffect(() => {
    void Promise.resolve().then(() => loadAccounts())
  }, [loadAccounts])

  const filteredAccounts = accounts.filter((account) => {
    const term = search.trim().toLowerCase()

    if (!term) return true

    return (
      account.accountCode.toLowerCase().includes(term) ||
      account.accountName.toLowerCase().includes(term) ||
      account.accountType.toLowerCase().includes(term) ||
      (account.parentAccountName ?? '').toLowerCase().includes(term)
    )
  })

  function openCreateModal() {
    setEditingAccount(null)
    setForm(initialForm)
    setFormError('')
    setNotice('')
    setModalOpen(true)
  }

  function openEditModal(account: Account) {
    if (account.systemAccount) return

    setEditingAccount(account)
    setForm({
      accountCode: account.accountCode,
      accountName: account.accountName,
      accountType: account.accountType,
      normalBalance: account.normalBalance,
      parentAccountId: account.parentAccountId ?? '',
      description: account.description ?? '',
    })
    setFormError('')
    setNotice('')
    setModalOpen(true)
  }

  function closeModal() {
    if (saving) return
    setModalOpen(false)
    setEditingAccount(null)
  }

  function updateForm<K extends keyof AccountForm>(
    field: K,
    value: AccountForm[K],
  ) {
    setForm((current) => ({ ...current, [field]: value }))
  }

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setFormError('')

    if (!form.accountName.trim()) {
      setFormError('Account name is required.')
      return
    }

    if (!editingAccount && !form.accountCode.trim()) {
      setFormError('Account code is required.')
      return
    }

    setSaving(true)

    try {
      if (editingAccount) {
        await api.put<ApiResponse<Account>>(
          `/accounting/accounts/${editingAccount.id}`,
          {
            accountName: form.accountName.trim(),
            parentAccountId: form.parentAccountId || null,
            description: form.description.trim() || null,
          },
        )
        setNotice('Account updated successfully.')
      } else {
        await api.post<ApiResponse<Account>>('/accounting/accounts', {
          accountCode: form.accountCode.trim(),
          accountName: form.accountName.trim(),
          accountType: form.accountType,
          normalBalance: form.normalBalance,
          parentAccountId: form.parentAccountId || null,
          description: form.description.trim() || null,
        })
        setNotice('Account created successfully.')
      }

      setModalOpen(false)
      setEditingAccount(null)
      await loadAccounts()
    } catch (err) {
      setFormError(getErrorMessage(err))
    } finally {
      setSaving(false)
    }
  }

  async function toggleStatus(account: Account) {
    if (account.systemAccount) return

    const action = account.active ? 'deactivate' : 'activate'

    if (!window.confirm(`Are you sure you want to ${action} "${account.accountName}"?`)) {
      return
    }

    setError('')
    setNotice('')

    try {
      await api.patch<ApiResponse<Account>>(
        `/accounting/accounts/${account.id}/status`,
        { active: !account.active },
      )
      setNotice(`Account ${action}d successfully.`)
      await loadAccounts()
    } catch (err) {
      setError(getErrorMessage(err))
    }
  }

  const activeCount = accounts.filter((account) => account.active).length

  return (
    <div className="chart-accounts-page">
      <div className="chart-accounts-header">
        <div>
          <p className="eyebrow">ACCOUNTING</p>
          <h1>Chart of Accounts</h1>
          <p>Manage the accounts used to classify and record financial transactions.</p>
        </div>

        <div className="chart-accounts-header-actions">
          <button
            className="chart-button secondary"
            onClick={() => void loadAccounts()}
            disabled={loading}
          >
            Refresh
          </button>

          {isAdmin && (
            <button className="chart-button primary" onClick={openCreateModal}>
              + New Account
            </button>
          )}
        </div>
      </div>

      {notice && <div className="chart-notice">{notice}</div>}
      {error && <div className="chart-error">{error}</div>}

      <div className="chart-summary">
        <div>
          <span>Total Accounts</span>
          <strong>{accounts.length}</strong>
        </div>
        <div>
          <span>Active Accounts</span>
          <strong>{activeCount}</strong>
        </div>
        <div>
          <span>Inactive Accounts</span>
          <strong>{accounts.length - activeCount}</strong>
        </div>
      </div>

      <div className="chart-toolbar">
        <input
          type="search"
          placeholder="Search code, name or parent account..."
          value={search}
          onChange={(event) => setSearch(event.target.value)}
        />

        <select
          value={typeFilter}
          onChange={(event) => setTypeFilter(event.target.value)}
        >
          <option value="">All account types</option>
          {accountTypes.map((type) => (
            <option key={type} value={type}>{type}</option>
          ))}
        </select>
      </div>

      <div className="chart-table-wrapper">
        <table className="chart-table">
          <thead>
            <tr>
              <th>Account Code</th>
              <th>Account Name</th>
              <th>Type</th>
              <th>Normal Balance</th>
              <th>Parent Account</th>
              <th>Classification</th>
              <th>Status</th>
              {isAdmin && <th>Actions</th>}
            </tr>
          </thead>
          <tbody>
            {loading ? (
              <tr>
                <td colSpan={isAdmin ? 8 : 7} className="chart-empty">
                  Loading accounts...
                </td>
              </tr>
            ) : filteredAccounts.length === 0 ? (
              <tr>
                <td colSpan={isAdmin ? 8 : 7} className="chart-empty">
                  No accounts found.
                </td>
              </tr>
            ) : (
              filteredAccounts.map((account) => (
                <tr key={account.id}>
                  <td><strong>{account.accountCode}</strong></td>
                  <td>
                    <strong>{account.accountName}</strong>
                    {account.description && (
                      <div className="chart-subtext">{account.description}</div>
                    )}
                  </td>
                  <td>{account.accountType}</td>
                  <td>{account.normalBalance}</td>
                  <td>
                    {account.parentAccountCode
                      ? `${account.parentAccountCode} - ${account.parentAccountName}`
                      : '—'}
                  </td>
                  <td>
                    <span className={account.systemAccount ? 'chart-tag system' : 'chart-tag'}>
                      {account.systemAccount ? 'System' : 'Custom'}
                    </span>
                  </td>
                  <td>
                    <span className={account.active ? 'chart-status active' : 'chart-status inactive'}>
                      {account.active ? 'Active' : 'Inactive'}
                    </span>
                  </td>
                  {isAdmin && (
                    <td>
                      <div className="chart-row-actions">
                        {!account.systemAccount && (
                          <>
                            <button
                              className="chart-button small secondary"
                              onClick={() => openEditModal(account)}
                            >
                              Edit
                            </button>
                            <button
                              className="chart-button small secondary"
                              onClick={() => void toggleStatus(account)}
                            >
                              {account.active ? 'Deactivate' : 'Activate'}
                            </button>
                          </>
                        )}
                        {account.systemAccount && (
                          <span className="chart-locked">Protected</span>
                        )}
                      </div>
                    </td>
                  )}
                </tr>
              ))
            )}
          </tbody>
        </table>
      </div>

      <div className="chart-table-footer">
        Showing {filteredAccounts.length} of {accounts.length} accounts
      </div>

      {modalOpen && (
        <div className="chart-modal-overlay" onClick={closeModal}>
          <section
            className="chart-modal"
            onClick={(event) => event.stopPropagation()}
          >
            <div className="chart-modal-header">
              <div>
                <h2>{editingAccount ? 'Edit Account' : 'Create Account'}</h2>
                <p>
                  {editingAccount
                    ? 'Update the account name, parent and description.'
                    : 'Add a new account to your chart of accounts.'}
                </p>
              </div>
              <button
                className="chart-button secondary"
                onClick={closeModal}
                disabled={saving}
              >
                Close
              </button>
            </div>

            <form className="chart-form" onSubmit={(event) => void handleSubmit(event)}>
              <label>
                Account Code
                <input
                  required
                  maxLength={30}
                  value={form.accountCode}
                  disabled={Boolean(editingAccount)}
                  onChange={(event) => updateForm('accountCode', event.target.value)}
                />
              </label>

              <label>
                Account Name
                <input
                  required
                  maxLength={120}
                  value={form.accountName}
                  onChange={(event) => updateForm('accountName', event.target.value)}
                />
              </label>

              <div className="chart-form-grid">
                <label>
                  Account Type
                  <select
                    value={form.accountType}
                    disabled={Boolean(editingAccount)}
                    onChange={(event) => updateForm('accountType', event.target.value as AccountType)}
                  >
                    {accountTypes.map((type) => (
                      <option key={type} value={type}>{type}</option>
                    ))}
                  </select>
                </label>

                <label>
                  Normal Balance
                  <select
                    value={form.normalBalance}
                    disabled={Boolean(editingAccount)}
                    onChange={(event) => updateForm('normalBalance', event.target.value as NormalBalance)}
                  >
                    <option value="DEBIT">DEBIT</option>
                    <option value="CREDIT">CREDIT</option>
                  </select>
                </label>
              </div>

              <label>
                Parent Account
                <select
                  value={form.parentAccountId}
                  onChange={(event) => updateForm('parentAccountId', event.target.value)}
                >
                  <option value="">No parent account</option>
                  {accounts
                    .filter((account) =>
                      account.active && account.id !== editingAccount?.id
                    )
                    .map((account) => (
                      <option key={account.id} value={account.id}>
                        {account.accountCode} - {account.accountName}
                      </option>
                    ))}
                </select>
              </label>

              <label>
                Description
                <textarea
                  maxLength={500}
                  rows={3}
                  value={form.description}
                  onChange={(event) => updateForm('description', event.target.value)}
                />
              </label>

              {formError && <div className="chart-error">{formError}</div>}

              <div className="chart-form-actions">
                <button
                  type="button"
                  className="chart-button secondary"
                  onClick={closeModal}
                  disabled={saving}
                >
                  Cancel
                </button>
                <button
                  type="submit"
                  className="chart-button primary"
                  disabled={saving}
                >
                  {saving ? 'Saving...' : editingAccount ? 'Save Changes' : 'Create Account'}
                </button>
              </div>
            </form>
          </section>
        </div>
      )}
    </div>
  )
}
