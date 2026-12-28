package com.pmbsiam.genzvid

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Shared contract for GEN Z VID's optional VPS gateways.
 * Provider secrets (Telegram bot tokens, payment secrets, AI provider keys,
 * webhook signing keys) must stay on the server. The app stores only a public
 * endpoint and an optional short-lived/user-scoped client access token.
 */
object GatewayClient {
    private val http = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .build()
    private val jsonType = "application/json; charset=utf-8".toMediaType()

    data class GatewayConfig(val baseUrl: String, val clientToken: String)

    data class GatewayResponse(val code: Int, val body: String) {
        val successful: Boolean get() = code in 200..299
    }

    val contracts = mapOf(
        "vps_media" to listOf("/v1/media/uploads", "/v1/media/downloads", "/v1/media/jobs"),
        "vps_calls" to listOf("/v1/calls/sessions", "/v1/calls/signals", "/v1/live/sessions"),
        "telegram_storage" to listOf("/v1/storage/objects", "/v1/storage/objects/{id}"),
        "push_gateway" to listOf("/v1/devices/register", "/v1/notifications"),
        "cdn_media" to listOf("/v1/media/process", "/v1/media/stream/{id}"),
        "ai_services" to listOf("/v1/ai/captions", "/v1/ai/moderation", "/v1/ai/assist"),
        "payments" to listOf("/v1/payments/checkout", "/v1/payments/status/{id}"),
        "external" to listOf("/v1/integrations")
    )

    fun load(context: Context, serviceId: String): GatewayConfig = runCatching {
        val prefs = preferences(context)
        GatewayConfig(
            prefs.getString("${serviceId}_endpoint", "").orEmpty().trim().trimEnd('/'),
            prefs.getString("${serviceId}_client_token", "").orEmpty()
        )
    }.getOrDefault(GatewayConfig("", ""))

    fun save(context: Context, serviceId: String, baseUrl: String, clientToken: String) {
        val normalized = baseUrl.trim().trimEnd('/')
        require(normalized.startsWith("https://", true)) { "Gateway URL must use HTTPS." }
        require(normalized.length <= 500) { "Gateway URL is too long." }
        require(contracts.containsKey(serviceId)) { "Unknown gateway service." }
        preferences(context).edit()
            .putString("${serviceId}_endpoint", normalized)
            .putString("${serviceId}_client_token", clientToken.trim())
            .apply()
    }

    fun clear(context: Context, serviceId: String) {
        preferences(context).edit()
            .remove("${serviceId}_endpoint")
            .remove("${serviceId}_client_token")
            .apply()
    }

    suspend fun request(
        context: Context,
        serviceId: String,
        method: String,
        route: String,
        body: JSONObject? = null
    ): GatewayResponse = withContext(Dispatchers.IO) {
        val config = load(context, serviceId)
        require(config.baseUrl.startsWith("https://", true)) { "Configure an HTTPS gateway URL first." }
        require(route.startsWith("/") && !route.startsWith("//")) { "Gateway route must be an absolute API path." }
        require(!route.contains("..")) { "Invalid gateway route." }
        val builder = Request.Builder().url(config.baseUrl + route)
            .header("Accept", "application/json")
        if (config.clientToken.isNotBlank()) {
            builder.header("Authorization", "Bearer ${config.clientToken}")
        }
        val request = when (method.uppercase()) {
            "GET" -> builder.get().build()
            "POST" -> builder.post((body?.toString() ?: "{}").toRequestBody(jsonType)).build()
            "PUT" -> builder.put((body?.toString() ?: "{}").toRequestBody(jsonType)).build()
            "DELETE" -> builder.delete().build()
            else -> error("Unsupported gateway method.")
        }
        http.newCall(request).execute().use { response ->
            GatewayResponse(response.code, response.body?.string().orEmpty())
        }
    }

    suspend fun healthCheck(context: Context, serviceId: String): GatewayResponse =
        request(context, serviceId, "GET", "/health")

    // Media upload/download gateway
    suspend fun createMediaUpload(context: Context, payload: JSONObject) =
        request(context, "vps_media", "POST", "/v1/media/uploads", payload)
    suspend fun mediaUploadStatus(context: Context, uploadId: String) =
        request(context, "vps_media", "GET", "/v1/media/uploads/${android.net.Uri.encode(uploadId)}")
    suspend fun createMediaJob(context: Context, payload: JSONObject) =
        request(context, "vps_media", "POST", "/v1/media/jobs", payload)

    // Calling and live gateway
    suspend fun createCallSession(context: Context, payload: JSONObject) =
        request(context, "vps_calls", "POST", "/v1/calls/sessions", payload)
    suspend fun sendCallSignal(context: Context, payload: JSONObject) =
        request(context, "vps_calls", "POST", "/v1/calls/signals", payload)
    suspend fun createLiveSession(context: Context, payload: JSONObject) =
        request(context, "vps_calls", "POST", "/v1/live/sessions", payload)

    // Telegram storage, push delivery, AI and payments
    suspend fun getStoredObject(context: Context, objectId: String) =
        request(context, "telegram_storage", "GET", "/v1/storage/objects/${android.net.Uri.encode(objectId)}")
    suspend fun registerPushDevice(context: Context, payload: JSONObject) =
        request(context, "push_gateway", "POST", "/v1/devices/register", payload)
    suspend fun requestAiCaption(context: Context, payload: JSONObject) =
        request(context, "ai_services", "POST", "/v1/ai/captions", payload)
    suspend fun createPaymentCheckout(context: Context, payload: JSONObject) =
        request(context, "payments", "POST", "/v1/payments/checkout", payload)

    private fun preferences(context: Context) =
        EncryptedSharedPreferences.create(
            context,
            "genzvid_api_connections",
            MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
}
