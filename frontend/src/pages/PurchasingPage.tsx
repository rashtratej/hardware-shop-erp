import { useState } from 'react'
import { ClipboardList, FileText } from 'lucide-react'
import GoodsReceiptsPage from './GoodsReceiptsPage'
import SupplierBillsPage from './SupplierBillsPage'
import './PurchasingPage.css'

type PurchasingTab = 'receipts' | 'bills'

export default function PurchasingPage() {
  const [activeTab, setActiveTab] = useState<PurchasingTab>('receipts')

  return (
    <main className="purchasing-workspace">
      <nav className="purchasing-tabs" aria-label="Purchasing sections">
        <button
          type="button"
          className={activeTab === 'receipts' ? 'active' : ''}
          onClick={() => setActiveTab('receipts')}
        >
          <ClipboardList size={17} />
          Goods Receipts
        </button>
        <button
          type="button"
          className={activeTab === 'bills' ? 'active' : ''}
          onClick={() => setActiveTab('bills')}
        >
          <FileText size={17} />
          Supplier Bills
        </button>
      </nav>

      {activeTab === 'receipts' ? (
        <GoodsReceiptsPage />
      ) : (
        <SupplierBillsPage />
      )}
    </main>
  )
}
