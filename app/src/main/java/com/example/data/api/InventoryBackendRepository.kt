package com.example.data.api

class InventoryBackendRepository(
    private val service: InventoryBackendService = InventoryBackendClient.service
) {
    suspend fun checkConnection(): Int = service.getProducts().size

    suspend fun products(): List<BackendProduct> = service.getProducts()
    suspend fun stockTransactions(): List<BackendStockTransaction> = service.getStockTransactions()
    suspend fun product(barcodeOrSku: String): BackendProduct = service.lookupProduct(barcodeOrSku)
    suspend fun createProduct(request: ProductWriteRequest): BackendProduct = service.createProduct(request)
    suspend fun updateProduct(id: Long, request: ProductWriteRequest): BackendProduct = service.updateProduct(id, request)
    suspend fun adjustStock(id: Long, request: StockChangeRequest): BackendProduct = service.adjustStock(id, request)
    suspend fun deleteProduct(id: Long) = service.deleteProduct(id)
    suspend fun openBills(): List<BackendBillingSession> = service.getBillingSessions("OPEN")
    suspend fun completedBills(): List<BackendBillingSession> = service.getBillingSessions("COMPLETED")
    suspend fun createBill(customerName: String): BackendBillingSession =
        service.createBillingSession(CreateBillingSessionRequest(customerName))
    suspend fun addLine(sessionId: Long, barcodeOrSku: String, quantity: Int): BackendBillingSession =
        service.addBillingLine(sessionId, AddBillingLineRequest(barcodeOrSku, quantity))
    suspend fun setQuantity(sessionId: Long, itemId: Long, quantity: Int): BackendBillingSession =
        service.setBillingQuantity(sessionId, itemId, SetBillingQuantityRequest(quantity))
    suspend fun setDiscount(sessionId: Long, type: String, value: Double): BackendBillingSession =
        service.setBillingDiscount(sessionId, BillingDiscountRequest(type, value))
    suspend fun completeBill(sessionId: Long): BackendBillingSession = service.completeBillingSession(sessionId)
    suspend fun discardBill(sessionId: Long) = service.discardBillingSession(sessionId)
    suspend fun clearCompletedBills() = service.clearCompletedBillingSessions()
    suspend fun dashboard(from: String, to: String): BackendDashboard = service.getDashboard(from, to)
    suspend fun purchaseOrders(): List<BackendPurchaseOrder> = service.getPurchaseOrders()
    suspend fun createPurchaseOrder(supplier: String, lines: List<PurchaseOrderLineRequest>): BackendPurchaseOrder =
        service.createPurchaseOrder(CreatePurchaseOrderRequest(supplier, lines))
    suspend fun updatePurchaseOrder(id: Long, supplier: String, lines: List<PurchaseOrderLineRequest>): BackendPurchaseOrder =
        service.updatePurchaseOrder(id, CreatePurchaseOrderRequest(supplier, lines))
    suspend fun receivePurchaseOrder(id: Long): BackendPurchaseOrder = service.receivePurchaseOrder(id)
    suspend fun deletePurchaseOrder(id: Long) = service.deletePurchaseOrder(id)
}

sealed interface BackendConnectionState {
    data object Checking : BackendConnectionState
    data class Connected(val productCount: Int) : BackendConnectionState
    data object Unavailable : BackendConnectionState
}

sealed interface BackendAuthState {
    data object SignedOut : BackendAuthState
    data object SigningIn : BackendAuthState
    data object SignedIn : BackendAuthState
    data class SignInFailed(val message: String) : BackendAuthState
}
