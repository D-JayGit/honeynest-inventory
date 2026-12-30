package com.example.data.api

data class BackendProduct(
    val id: Long,
    val barcode: String,
    val name: String,
    val description: String = "",
    val category: String = "",
    val currentQuantity: Int = 0,
    val threshold: Int = 5,
    val purchasePrice: Double = 0.0,
    val sellingPrice: Double = 0.0,
    val listPrice: Double = 0.0,
    val discountPercentage: Double = 0.0,
    val productCode: String = "GN",
    val colorCode: String = "NA",
    val colorName: String = "",
    val sizeCode: String = "NA",
    val sku: String? = null,
    val updatedAt: String? = null
)

data class ProductWriteRequest(
    val barcode: String,
    val name: String,
    val description: String,
    val category: String,
    val currentQuantity: Int,
    val threshold: Int,
    val purchasePrice: Double,
    val sellingPrice: Double,
    val listPrice: Double,
    val discountPercentage: Double,
    val productCode: String,
    val colorCode: String,
    val colorName: String,
    val sizeCode: String,
    val sku: String?
)

data class StockChangeRequest(
    val changeQuantity: Int,
    val transactionType: String,
    val note: String = ""
)

data class BackendStockTransaction(
    val id: Long,
    val itemId: Long,
    val barcode: String,
    val itemName: String,
    val changeQuantity: Int,
    val transactionType: String,
    val timestamp: String,
    val note: String = ""
)

data class CreateBillingSessionRequest(val customerName: String)
data class AddBillingLineRequest(val barcodeOrSku: String, val quantity: Int)
data class SetBillingQuantityRequest(val quantity: Int)
data class BillingDiscountRequest(val type: String, val value: Double)

data class BackendBillingLine(
    val itemId: Long,
    val productName: String,
    val barcode: String,
    val sku: String?,
    val colorName: String,
    val sizeCode: String,
    val quantity: Int,
    val unitPrice: Double,
    val unitCost: Double,
    val lineTotal: Double,
    val lineCost: Double
)

data class BackendBillingSession(
    val id: Long,
    val customerName: String,
    val status: String,
    val discountType: String,
    val discountValue: Double,
    val createdAt: String,
    val updatedAt: String,
    val completedAt: String?,
    val items: List<BackendBillingLine> = emptyList(),
    val subtotal: Double,
    val discountAmount: Double,
    val total: Double,
    val grossProfit: Double
)

data class BackendDailySummary(
    val date: String,
    val sales: Double,
    val grossProfit: Double,
    val bills: Int
)

data class BackendDashboard(
    val days: List<BackendDailySummary>,
    val totalSales: Double,
    val totalGrossProfit: Double,
    val completedBills: Int
)

data class PurchaseOrderLineRequest(val productId: Long, val quantity: Int, val unitCost: Double)
data class CreatePurchaseOrderRequest(val supplierName: String, val items: List<PurchaseOrderLineRequest>)
data class BackendPurchaseOrderLine(
    val productId: Long,
    val productName: String,
    val sku: String?,
    val colorName: String,
    val sizeCode: String,
    val availableQuantity: Int,
    val quantity: Int,
    val unitCost: Double,
    val lineTotal: Double
)
data class BackendPurchaseOrder(
    val id: Long,
    val orderNumber: String,
    val supplierName: String,
    val status: String,
    val createdAt: String,
    val receivedAt: String?,
    val items: List<BackendPurchaseOrderLine> = emptyList(),
    val totalUnits: Int,
    val estimatedTotal: Double
)
