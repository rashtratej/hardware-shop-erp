import { useCallback, useEffect, useState } from 'react'
import type { FormEvent } from 'react'
import { AxiosError } from 'axios'
import {
  AlertCircle,
  Check,
  ChevronLeft,
  ChevronRight,
  LoaderCircle,
  Pencil,
  Plus,
  RefreshCw,
  Search,
  X,
} from 'lucide-react'
import { api } from '../api/client'
import type { ApiResponse } from '../api/client'
import { useAuth } from '../auth/AuthContext'
import './ProductsPage.css'

interface Product {
  id: string
  sku: string
  name: string
  description: string | null
  hsnCode: string
  categoryId: string | null
  categoryName: string | null
  uomId: string
  uomCode: string
  uomDisplayName: string
  gstRateId: string
  gstCode: string
  gstRate: number
  reorderLevel: number
  defaultSalePrice: number
  active: boolean
  createdAt: string
  updatedAt: string
}

interface ProductPage {
  content: Product[]
  page: number
  size: number
  totalElements: number
  totalPages: number
  first: boolean
  last: boolean
  hasNext: boolean
  hasPrevious: boolean
}

interface Category {
  id: string
  name: string
  active: boolean
}

interface Uom {
  id: string
  code: string
  displayName: string
  quantityScale: number
}

interface GstRate {
  id: string
  code: string
  description: string
  gstRate: number
  effectiveFrom: string
  effectiveTo: string | null
}

interface ProductForm {
  sku: string
  name: string
  description: string
  hsnCode: string
  categoryId: string
  uomId: string
  gstRateId: string
  reorderLevel: string
  defaultSalePrice: string
}

const emptyForm: ProductForm = {
  sku: '',
  name: '',
  description: '',
  hsnCode: '',
  categoryId: '',
  uomId: '',
  gstRateId: '',
  reorderLevel: '0',
  defaultSalePrice: '0',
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

  return error instanceof Error ? error.message : 'An unexpected error occurred.'
}

function formatMoney(value: number) {
  return new Intl.NumberFormat('en-IN', {
    style: 'currency',
    currency: 'INR',
    maximumFractionDigits: 2,
  }).format(value)
}

function toForm(product: Product): ProductForm {
  return {
    sku: product.sku,
    name: product.name,
    description: product.description ?? '',
    hsnCode: product.hsnCode,
    categoryId: product.categoryId ?? '',
    uomId: product.uomId,
    gstRateId: product.gstRateId,
    reorderLevel: String(product.reorderLevel),
    defaultSalePrice: String(product.defaultSalePrice),
  }
}

export default function ProductsPage() {
  const { user } = useAuth()
  const isAdmin = user?.role === 'ADMIN'

  const [products, setProducts] = useState<Product[]>([])
  const [categories, setCategories] = useState<Category[]>([])
  const [uoms, setUoms] = useState<Uom[]>([])
  const [gstRates, setGstRates] = useState<GstRate[]>([])
  const [pageData, setPageData] = useState<ProductPage | null>(null)

  const [searchInput, setSearchInput] = useState('')
  const [search, setSearch] = useState('')
  const [categoryId, setCategoryId] = useState('')
  const [uomId, setUomId] = useState('')
  const [active, setActive] = useState(true)
  const [page, setPage] = useState(0)

  const [loading, setLoading] = useState(true)
  const [lookupsLoading, setLookupsLoading] = useState(true)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')

  const [modalOpen, setModalOpen] = useState(false)
  const [editingProduct, setEditingProduct] = useState<Product | null>(null)
  const [form, setForm] = useState<ProductForm>(emptyForm)
  const [saving, setSaving] = useState(false)
  const [formError, setFormError] = useState('')

  const loadProducts = useCallback(async () => {
    setLoading(true)
    setError('')

    try {
      const response = await api.get<ApiResponse<ProductPage>>('/products', {
        params: {
          page,
          size: 20,
          search: search || undefined,
          categoryId: categoryId || undefined,
          uomId: uomId || undefined,
          active,
          sortBy: 'name',
          direction: 'asc',
        },
      })

      setPageData(response.data.data)
      setProducts(response.data.data.content)
    } catch (requestError) {
      setError(getErrorMessage(requestError))
    } finally {
      setLoading(false)
    }
  }, [page, search, categoryId, uomId, active])

  const loadLookups = useCallback(async () => {
    setLookupsLoading(true)

    try {
      const [categoryResponse, uomResponse, gstResponse] = await Promise.all([
        api.get<ApiResponse<Category[]>>('/categories'),
        api.get<ApiResponse<Uom[]>>('/uoms'),
        api.get<ApiResponse<GstRate[]>>('/gst-rates'),
      ])

      setCategories(categoryResponse.data.data)
      setUoms(uomResponse.data.data)
      setGstRates(gstResponse.data.data)
    } catch (requestError) {
      setError(getErrorMessage(requestError))
    } finally {
      setLookupsLoading(false)
    }
  }, [])

  useEffect(() => {
    void Promise.resolve().then(() => loadProducts())
  }, [loadProducts])

  useEffect(() => {
    void Promise.resolve().then(() => loadLookups())
  }, [loadLookups])

  function applySearch(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setPage(0)
    setSearch(searchInput.trim())
  }

  function openCreateModal() {
    setEditingProduct(null)
    setForm({
      ...emptyForm,
      uomId: uoms[0]?.id ?? '',
      gstRateId: gstRates[0]?.id ?? '',
    })
    setFormError('')
    setModalOpen(true)
  }

  function openEditModal(product: Product) {
    setEditingProduct(product)
    setForm(toForm(product))
    setFormError('')
    setModalOpen(true)
  }

  function closeModal() {
    if (saving) return
    setModalOpen(false)
    setEditingProduct(null)
    setFormError('')
  }

  function updateForm<K extends keyof ProductForm>(
    field: K,
    value: ProductForm[K],
  ) {
    setForm((current) => ({ ...current, [field]: value }))
  }

  async function saveProduct(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setSaving(true)
    setFormError('')

    const payload = {
      sku: form.sku.trim(),
      name: form.name.trim(),
      description: form.description.trim() || null,
      hsnCode: form.hsnCode.trim(),
      categoryId: form.categoryId || null,
      uomId: form.uomId,
      gstRateId: form.gstRateId,
      reorderLevel: Number(form.reorderLevel),
      defaultSalePrice: Number(form.defaultSalePrice),
    }

    try {
      if (editingProduct) {
        await api.put(`/products/${editingProduct.id}`, payload)
        setNotice('Product updated.')
      } else {
        await api.post('/products', payload)
        setNotice('Product created.')
      }

      setModalOpen(false)
      setEditingProduct(null)
      await loadProducts()
    } catch (requestError) {
      setFormError(getErrorMessage(requestError))
    } finally {
      setSaving(false)
    }
  }

  async function toggleStatus(product: Product) {
    const nextStatus = !product.active
    const action = nextStatus ? 'activate' : 'deactivate'

    if (!window.confirm(`Are you sure you want to ${action} "${product.name}"?`)) {
      return
    }

    setNotice('')
    setError('')

    try {
      await api.patch(`/products/${product.id}/status`, {
        active: nextStatus,
      })
      setNotice(`Product ${nextStatus ? 'activated' : 'deactivated'}.`)
      await loadProducts()
    } catch (requestError) {
      setError(getErrorMessage(requestError))
    }
  }

  function changeFilter(
    setter: (value: string) => void,
    value: string,
  ) {
    setter(value)
    setPage(0)
  }

  return (
    <section className="products-page">
      <div className="page-heading products-heading">
        <div>
          <p className="eyebrow">CATALOGUE</p>
          <h1>Products</h1>
          <p className="page-description">
            Maintain product details, pricing, GST and reorder levels.
          </p>
        </div>

        {isAdmin && (
          <button
            className="products-primary-button"
            onClick={openCreateModal}
            disabled={lookupsLoading}
          >
            <Plus size={17} />
            Add product
          </button>
        )}
      </div>

      {notice && (
        <div className="products-alert success">
          <Check size={17} />
          <span>{notice}</span>
          <button aria-label="Dismiss notification" onClick={() => setNotice('')}>
            <X size={16} />
          </button>
        </div>
      )}

      {error && (
        <div className="products-alert error">
          <AlertCircle size={17} />
          <span>{error}</span>
          <button aria-label="Dismiss error" onClick={() => setError('')}>
            <X size={16} />
          </button>
        </div>
      )}

      <div className="products-toolbar">
        <form className="products-search" onSubmit={applySearch}>
          <Search size={18} />
          <input
            value={searchInput}
            onChange={(event) => setSearchInput(event.target.value)}
            placeholder="Search SKU, product name or HSN..."
            aria-label="Search products"
          />
          <button type="submit">Search</button>
        </form>

        <select
          value={categoryId}
          onChange={(event) => changeFilter(setCategoryId, event.target.value)}
          aria-label="Filter by category"
        >
          <option value="">All categories</option>
          {categories.map((category) => (
            <option key={category.id} value={category.id}>
              {category.name}
            </option>
          ))}
        </select>

        <select
          value={uomId}
          onChange={(event) => changeFilter(setUomId, event.target.value)}
          aria-label="Filter by unit"
        >
          <option value="">All units</option>
          {uoms.map((uom) => (
            <option key={uom.id} value={uom.id}>
              {uom.displayName} ({uom.code})
            </option>
          ))}
        </select>

        <select
          value={active ? 'true' : 'false'}
          onChange={(event) => {
            setActive(event.target.value === 'true')
            setPage(0)
          }}
          aria-label="Product status"
        >
          <option value="true">Active products</option>
          <option value="false">Inactive products</option>
        </select>

        <button
          className="products-icon-button"
          onClick={() => {
            void loadProducts()
            void loadLookups()
          }}
          aria-label="Refresh products"
          title="Refresh"
        >
          <RefreshCw size={17} />
        </button>
      </div>

      <div className="products-table-card">
        <div className="products-table-header">
          <div>
            <h2>Product catalogue</h2>
            <p>
              {pageData
                ? `${pageData.totalElements} product${pageData.totalElements === 1 ? '' : 's'}`
                : 'Loading product count…'}
            </p>
          </div>
          <span className="products-status-label">
            {active ? 'Active' : 'Inactive'} records
          </span>
        </div>

        <div className="products-table-wrap">
          <table className="products-table">
            <thead>
              <tr>
                <th>Product</th>
                <th>Category</th>
                <th>Unit</th>
                <th>GST</th>
                <th className="numeric">Sale price</th>
                <th className="numeric">Reorder level</th>
                {isAdmin && <th>Actions</th>}
              </tr>
            </thead>
            <tbody>
              {loading ? (
                <tr>
                  <td colSpan={isAdmin ? 7 : 6} className="products-table-state">
                    <LoaderCircle className="spin" size={22} />
                    Loading products…
                  </td>
                </tr>
              ) : products.length === 0 ? (
                <tr>
                  <td colSpan={isAdmin ? 7 : 6} className="products-table-state">
                    No products found. Change your filters or add a product.
                  </td>
                </tr>
              ) : (
                products.map((product) => (
                  <tr key={product.id}>
                    <td>
                      <div className="product-name-cell">
                        <strong>{product.name}</strong>
                        <span>{product.sku} · HSN {product.hsnCode}</span>
                      </div>
                    </td>
                    <td>{product.categoryName || 'Uncategorised'}</td>
                    <td>{product.uomCode}</td>
                    <td>
                      <span className="products-gst-chip">
                        {product.gstCode} · {product.gstRate}%
                      </span>
                    </td>
                    <td className="numeric price-cell">
                      {formatMoney(product.defaultSalePrice)}
                    </td>
                    <td className="numeric">
                      {product.reorderLevel} {product.uomCode}
                    </td>
                    {isAdmin && (
                      <td>
                        <div className="products-row-actions">
                          <button
                            className="products-icon-button"
                            title="Edit product"
                            aria-label={`Edit ${product.name}`}
                            onClick={() => openEditModal(product)}
                          >
                            <Pencil size={16} />
                          </button>
                          <button
                            className={`products-status-button ${product.active ? 'is-active' : 'is-inactive'}`}
                            onClick={() => void toggleStatus(product)}
                          >
                            {product.active ? 'Deactivate' : 'Activate'}
                          </button>
                        </div>
                      </td>
                    )}
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>

        <div className="products-pagination">
          <span>
            Page {pageData ? pageData.page + 1 : page + 1}
            {pageData?.totalPages ? ` of ${pageData.totalPages}` : ''}
          </span>
          <div>
            <button
              className="products-page-button"
              disabled={loading || !pageData?.hasPrevious}
              onClick={() => setPage((current) => Math.max(0, current - 1))}
            >
              <ChevronLeft size={17} />
              Previous
            </button>
            <button
              className="products-page-button"
              disabled={loading || !pageData?.hasNext}
              onClick={() => setPage((current) => current + 1)}
            >
              Next
              <ChevronRight size={17} />
            </button>
          </div>
        </div>
      </div>

      {modalOpen && (
        <div className="products-modal-backdrop" role="presentation">
          <section
            className="products-modal"
            role="dialog"
            aria-modal="true"
            aria-labelledby="product-modal-title"
          >
            <div className="products-modal-header">
              <div>
                <p className="eyebrow">{editingProduct ? 'EDIT RECORD' : 'NEW RECORD'}</p>
                <h2 id="product-modal-title">
                  {editingProduct ? 'Edit product' : 'Add product'}
                </h2>
              </div>
              <button
                className="products-icon-button"
                aria-label="Close form"
                onClick={closeModal}
                disabled={saving}
              >
                <X size={18} />
              </button>
            </div>

            {formError && (
              <div className="products-alert error">
                <AlertCircle size={17} />
                <span>{formError}</span>
              </div>
            )}

            <form className="products-form" onSubmit={saveProduct}>
              <label>
                SKU <span>*</span>
                <input
                  required
                  maxLength={255}
                  value={form.sku}
                  onChange={(event) => updateForm('sku', event.target.value)}
                />
              </label>

              <label>
                Product name <span>*</span>
                <input
                  required
                  maxLength={180}
                  value={form.name}
                  onChange={(event) => updateForm('name', event.target.value)}
                />
              </label>

              <label>
                HSN code <span>*</span>
                <input
                  required
                  maxLength={12}
                  value={form.hsnCode}
                  onChange={(event) => updateForm('hsnCode', event.target.value)}
                />
              </label>

              <label>
                Category
                <select
                  value={form.categoryId}
                  onChange={(event) => updateForm('categoryId', event.target.value)}
                >
                  <option value="">No category</option>
                  {categories.map((category) => (
                    <option key={category.id} value={category.id}>
                      {category.name}
                    </option>
                  ))}
                </select>
              </label>

              <label>
                Unit of measure <span>*</span>
                <select
                  required
                  value={form.uomId}
                  onChange={(event) => updateForm('uomId', event.target.value)}
                >
                  <option value="">Select unit</option>
                  {uoms.map((uom) => (
                    <option key={uom.id} value={uom.id}>
                      {uom.displayName} ({uom.code})
                    </option>
                  ))}
                </select>
              </label>

              <label>
                GST rate <span>*</span>
                <select
                  required
                  value={form.gstRateId}
                  onChange={(event) => updateForm('gstRateId', event.target.value)}
                >
                  <option value="">Select GST rate</option>
                  {gstRates.map((rate) => (
                    <option key={rate.id} value={rate.id}>
                      {rate.code} · {rate.gstRate}%
                    </option>
                  ))}
                </select>
              </label>

              <label>
                Default sale price (₹) <span>*</span>
                <input
                  required
                  type="number"
                  min="0"
                  step="0.01"
                  value={form.defaultSalePrice}
                  onChange={(event) =>
                    updateForm('defaultSalePrice', event.target.value)
                  }
                />
              </label>

              <label>
                Reorder level <span>*</span>
                <input
                  required
                  type="number"
                  min="0"
                  step="0.001"
                  value={form.reorderLevel}
                  onChange={(event) =>
                    updateForm('reorderLevel', event.target.value)
                  }
                />
              </label>

              <label className="products-form-full">
                Description
                <textarea
                  rows={3}
                  value={form.description}
                  onChange={(event) =>
                    updateForm('description', event.target.value)
                  }
                />
              </label>

              <div className="products-form-actions">
                <button
                  type="button"
                  className="products-secondary-button"
                  onClick={closeModal}
                  disabled={saving}
                >
                  Cancel
                </button>
                <button
                  type="submit"
                  className="products-primary-button"
                  disabled={saving || lookupsLoading}
                >
                  {saving ? (
                    <>
                      <LoaderCircle className="spin" size={17} />
                      Saving…
                    </>
                  ) : (
                    <>
                      <Check size={17} />
                      {editingProduct ? 'Save changes' : 'Create product'}
                    </>
                  )}
                </button>
              </div>
            </form>
          </section>
        </div>
      )}
    </section>
  )
}
