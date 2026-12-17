package com.example.mas_cake1.data.remote

import okhttp3.MultipartBody
import retrofit2.http.*

/** Routes verified against registerShopRoutes in the backend's shop_handler.go. */
interface ShopApi {
    @GET("api/v1/shop/cakes")
    suspend fun cakes(@Query("limit") limit: Int, @Query("offset") offset: Int): List<CakeDto>
    @GET("api/v1/shop/cakes/{id}")
    suspend fun cake(@Path("id") id: String): CakeDto
    @GET("api/v1/shop/settings")
    suspend fun settings(): SettingsDto
    @GET("api/v1/shop/orders/my")
    suspend fun myOrders(@Query("limit") limit: Int, @Query("offset") offset: Int): List<OrderDto>
    @GET("api/v1/shop/orders/{id}")
    suspend fun myOrder(@Path("id") id: Long): OrderDto
    @POST("api/v1/shop/orders/quote")
    suspend fun quote(@Body request: CheckoutRequest): QuoteDto
    @POST("api/v1/shop/orders")
    suspend fun checkout(@Header("Idempotency-Key") key: String, @Body request: CheckoutRequest): OrderDto

    @GET("api/v1/shop/admin/cakes")
    suspend fun adminCakes(@Query("limit") limit: Int, @Query("offset") offset: Int): List<CakeDto>
    @POST("api/v1/shop/admin/cakes")
    suspend fun createCake(@Header("Idempotency-Key") key: String, @Body request: okhttp3.RequestBody): CakeDto
    @PUT("api/v1/shop/admin/cakes/{id}")
    suspend fun updateCake(@Path("id") id: String, @Body request: CakeRequest): CakeDto
    @PATCH("api/v1/shop/admin/cakes/{id}")
    suspend fun patchCake(@Path("id") id: String, @Body request: CakePatchRequest): CakeDto
    @DELETE("api/v1/shop/admin/cakes/{id}")
    suspend fun deleteCake(@Path("id") id: String)
    @Multipart
    @POST("api/v1/shop/admin/images")
    suspend fun uploadImage(@Part file: MultipartBody.Part): ImageUploadDto
    @PUT("api/v1/shop/admin/settings")
    suspend fun saveSettings(@Body request: SettingsDto): SettingsDto
    @GET("api/v1/shop/admin/orders")
    suspend fun adminOrders(@Query("limit") limit: Int, @Query("offset") offset: Int): List<OrderDto>
    @GET("api/v1/shop/admin/orders/{id}")
    suspend fun adminOrder(@Path("id") id: Long): OrderDto
    @PATCH("api/v1/shop/admin/orders/{id}/status")
    suspend fun changeStatus(@Path("id") id: Long, @Body request: StatusRequest): OrderDto
    @GET("api/v1/shop/admin/customers")
    suspend fun customers(@Query("limit") limit: Int, @Query("offset") offset: Int): List<CustomerDto>
    @GET("api/v1/shop/admin/analytics")
    suspend fun analytics(): AnalyticsDto
}
