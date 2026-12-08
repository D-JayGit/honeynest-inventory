package com.example.data.api

import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

interface InventoryBackendService {
    @GET("api/products")
    suspend fun getProducts(): List<BackendProduct>

    @GET("api/stock-transactions")
    suspend fun getStockTransactions(): List<BackendStockTransaction>

    @GET("api/products/{id}")
    suspend fun getProduct(@Path("id") id: Long): BackendProduct

    @GET("api/products/lookup/{barcodeOrSku}")
    suspend fun lookupProduct(@Path("barcodeOrSku") barcodeOrSku: String): BackendProduct

    @POST("api/products")
    suspend fun createProduct(@Body request: ProductWriteRequest): BackendProduct

    @PUT("api/products/{id}")
    suspend fun updateProduct(@Path("id") id: Long, @Body request: ProductWriteRequest): BackendProduct

    @POST("api/products/{id}/stock-adjustments")
    suspend fun adjustStock(@Path("id") id: Long, @Body request: StockChangeRequest): BackendProduct

    @DELETE("api/products/{id}")
    suspend fun deleteProduct(@Path("id") id: Long)

    @GET("api/billing/sessions")
    suspend fun getBillingSessions(@Query("status") status: String = "OPEN"): List<BackendBillingSession>

    @POST("api/billing/sessions")
    suspend fun createBillingSession(@Body request: CreateBillingSessionRequest): BackendBillingSession

    @POST("api/billing/sessions/{id}/items")
    suspend fun addBillingLine(@Path("id") id: Long, @Body request: AddBillingLineRequest): BackendBillingSession

    @PUT("api/billing/sessions/{id}/items/{itemId}")
    suspend fun setBillingQuantity(
        @Path("id") id: Long,
        @Path("itemId") itemId: Long,
        @Body request: SetBillingQuantityRequest
    ): BackendBillingSession

    @PUT("api/billing/sessions/{id}/discount")
    suspend fun setBillingDiscount(@Path("id") id: Long, @Body request: BillingDiscountRequest): BackendBillingSession

    @POST("api/billing/sessions/{id}/complete")
    suspend fun completeBillingSession(@Path("id") id: Long): BackendBillingSession

    @DELETE("api/billing/sessions/{id}")
    suspend fun discardBillingSession(@Path("id") id: Long)

    @DELETE("api/billing/sessions/completed")
    suspend fun clearCompletedBillingSessions()

    @GET("api/billing/dashboard")
    suspend fun getDashboard(@Query("from") from: String, @Query("to") to: String): BackendDashboard

    @GET("api/purchase-orders")
    suspend fun getPurchaseOrders(): List<BackendPurchaseOrder>

    @POST("api/purchase-orders")
    suspend fun createPurchaseOrder(@Body request: CreatePurchaseOrderRequest): BackendPurchaseOrder

    @PUT("api/purchase-orders/{id}")
    suspend fun updatePurchaseOrder(@Path("id") id: Long, @Body request: CreatePurchaseOrderRequest): BackendPurchaseOrder

    @POST("api/purchase-orders/{id}/receive")
    suspend fun receivePurchaseOrder(@Path("id") id: Long): BackendPurchaseOrder

    @DELETE("api/purchase-orders/{id}")
    suspend fun deletePurchaseOrder(@Path("id") id: Long)
}
