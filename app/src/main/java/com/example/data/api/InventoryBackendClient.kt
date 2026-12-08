package com.example.data.api

import com.example.BuildConfig
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.Credentials
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import okhttp3.HttpUrl.Companion.toHttpUrl
import android.content.Context
import java.util.Locale
import java.util.concurrent.TimeUnit

object InventoryBackendClient {
    @Volatile private var credentialStore: BackendCredentialStore? = null

    fun initialize(context: Context, store: BackendCredentialStore) {
        credentialStore = store
    }

    private val moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val client = OkHttpClient.Builder()
        .addInterceptor { chain ->
            val request = chain.request()
            val credentials = credentialStore?.getCredentials()
            val authenticated = if (credentials == null) request else request.newBuilder()
                .header("Authorization", Credentials.basic(credentials.username, credentials.password, Charsets.UTF_8))
                .build()
            chain.proceed(authenticated)
        }
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    val service: InventoryBackendService by lazy {
        val baseUrl = BuildConfig.BACKEND_BASE_URL.let {
            if (it.endsWith('/')) it else "$it/"
        }
        val parsedUrl = baseUrl.toHttpUrl()
        if (parsedUrl.isHttps.not() && !(BuildConfig.DEBUG && parsedUrl.host.isPrivateDevelopmentHost())) {
            throw IllegalStateException("Backend URL must use HTTPS outside local debug development.")
        }
        Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(InventoryBackendService::class.java)
    }

    private fun String.isPrivateDevelopmentHost(): Boolean {
        val normalized = lowercase(Locale.ROOT)
        if (normalized == "localhost" || normalized == "::1" || normalized.startsWith("127.")) return true
        val octets = normalized.split('.').mapNotNull { it.toIntOrNull() }
        if (octets.size != 4 || octets.any { it !in 0..255 }) return false
        return octets[0] == 10 ||
                (octets[0] == 192 && octets[1] == 168) ||
                (octets[0] == 172 && octets[1] in 16..31) ||
                (octets[0] == 169 && octets[1] == 254)
    }
}
