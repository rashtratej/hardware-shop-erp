package com.hardwarestore.erp.payables.entity;

import com.hardwarestore.erp.catalogue.entity.Product;
import com.hardwarestore.erp.purchase.entity.GoodsReceiptItem;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "supplier_bill_items")
public class SupplierBillItem {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "supplier_bill_id", nullable = false)
    private SupplierBill supplierBill;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "goods_receipt_item_id", nullable = false)
    private GoodsReceiptItem goodsReceiptItem;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    @Column(name = "product_name_snapshot", nullable = false, length = 180)
    private String productNameSnapshot;

    @Column(name = "sku_snapshot", nullable = false, length = 100)
    private String skuSnapshot;

    @Column(name = "billed_quantity", nullable = false, precision = 14, scale = 3)
    private BigDecimal billedQuantity;

    @Column(name = "unit_cost", nullable = false, precision = 14, scale = 2)
    private BigDecimal unitCost;

    @Column(name = "gst_rate", nullable = false, precision = 5, scale = 2)
    private BigDecimal gstRate;

    @Column(name = "taxable_amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal taxableAmount;

    @Column(name = "tax_amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal taxAmount;

    @Column(name = "line_total", nullable = false, precision = 14, scale = 2)
    private BigDecimal lineTotal;

    protected SupplierBillItem() {
    }

    public static SupplierBillItem create(
            SupplierBill bill,
            GoodsReceiptItem receiptItem,
            BigDecimal billedQuantity,
            BigDecimal unitCost,
            BigDecimal gstRate,
            BigDecimal taxableAmount,
            BigDecimal taxAmount,
            BigDecimal lineTotal) {
        Product product = receiptItem.getProduct();

        SupplierBillItem item = new SupplierBillItem();
        item.supplierBill = bill;
        item.goodsReceiptItem = receiptItem;
        item.product = product;
        item.productNameSnapshot = product.getName();
        item.skuSnapshot = product.getSku();
        item.billedQuantity = billedQuantity;
        item.unitCost = unitCost;
        item.gstRate = gstRate;
        item.taxableAmount = taxableAmount;
        item.taxAmount = taxAmount;
        item.lineTotal = lineTotal;
        return item;
    }

    public UUID getId() { return id; }
    public SupplierBill getSupplierBill() { return supplierBill; }
    public GoodsReceiptItem getGoodsReceiptItem() { return goodsReceiptItem; }
    public Product getProduct() { return product; }
    public String getProductNameSnapshot() { return productNameSnapshot; }
    public String getSkuSnapshot() { return skuSnapshot; }
    public BigDecimal getBilledQuantity() { return billedQuantity; }
    public BigDecimal getUnitCost() { return unitCost; }
    public BigDecimal getGstRate() { return gstRate; }
    public BigDecimal getTaxableAmount() { return taxableAmount; }
    public BigDecimal getTaxAmount() { return taxAmount; }
    public BigDecimal getLineTotal() { return lineTotal; }
}
