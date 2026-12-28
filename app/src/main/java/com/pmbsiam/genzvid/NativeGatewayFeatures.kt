package com.pmbsiam.genzvid

import android.content.Context
import android.net.Uri
import org.json.JSONObject

/**
 * Typed, validated entry points for native features backed by the GEN Z VID VPS.
 *
 * These methods deliberately do not pretend a gateway is deployed: every call
 * still receives the configured endpoint's real HTTP response and surfaces a
 * clear unavailable/error result to the caller.
 */
object NativeGatewayFeatures {
    data class UploadRequest(
        val channelId: String,
        val fileName: String,
        val mimeType: String,
        val sizeBytes: Long,
        val visibility: String = "public",
        val uploadMode: String = "resumable"
    )

    data class CallRequest(
        val channelId: String,
        val peerChannelId: String? = null,
        val media: String = "audio_video",
        val roomType: String = "one_to_one"
    )

    data class DeviceRegistration(
        val installationId: String,
        val pushToken: String,
        val appVersion: String
    )

    private suspend fun call(
        context: Context,
        service: String,
        method: String,
        route: String,
        body: JSONObject? = null
    ): JSONObject {
        val response = GatewayClient.request(context, service, method, route, body)
        if (!response.successful) {
            val message = runCatching {
                JSONObject(response.body).optJSONObject("error")?.optString("message")
            }.getOrNull().orEmpty()
            throw IllegalStateException(
                message.ifBlank { "$service gateway returned HTTP ${response.code}." }
            )
        }
        if (response.body.isBlank()) return JSONObject()
        return runCatching { JSONObject(response.body) }
            .getOrElse { throw IllegalStateException("$service gateway returned invalid JSON.") }
    }

    suspend fun createUpload(context: Context, request: UploadRequest): JSONObject {
        require(request.channelId.isNotBlank()) { "Choose a channel before uploading." }
        require(request.fileName.isNotBlank() && request.fileName.length <= 255) { "Invalid file name." }
        require(request.mimeType.contains("/") && request.mimeType.length <= 120) { "Invalid media type." }
        require(request.sizeBytes > 0L) { "The selected file is empty." }
        require(request.visibility in setOf("public", "followers", "private", "members")) {
            "Unsupported upload visibility."
        }
        require(request.uploadMode in setOf("resumable", "single")) { "Unsupported upload mode." }
        return call(context, "vps_media", "POST", "/v1/media/uploads",
            JSONObject()
                .put("channel_id", request.channelId)
                .put("file_name", request.fileName)
                .put("mime_type", request.mimeType)
                .put("size_bytes", request.sizeBytes)
                .put("visibility", request.visibility)
                .put("upload_mode", request.uploadMode))
    }

    suspend fun uploadStatus(context: Context, uploadId: String): JSONObject {
        require(uploadId.isNotBlank() && uploadId.length <= 180) { "Invalid upload ID." }
        return call(context, "vps_media", "GET", "/v1/media/uploads/${Uri.encode(uploadId)}")
    }

    suspend fun enqueueMediaJob(context: Context, payload: JSONObject): JSONObject {
        require(payload.length() > 0) { "Media processing options are required." }
        return call(context, "vps_media", "POST", "/v1/media/jobs", payload)
    }

    suspend fun createCall(context: Context, request: CallRequest): JSONObject {
        require(request.channelId.isNotBlank()) { "A caller channel is required." }
        require(request.media in setOf("audio", "video", "audio_video")) { "Unsupported call media." }
        require(request.roomType in setOf("one_to_one", "group")) { "Unsupported call type." }
        if (request.roomType == "one_to_one") {
            require(!request.peerChannelId.isNullOrBlank()) { "Choose who to call." }
        }
        return call(context, "vps_calls", "POST", "/v1/calls/sessions",
            JSONObject()
                .put("channel_id", request.channelId)
                .put("peer_channel_id", request.peerChannelId ?: JSONObject.NULL)
                .put("media", request.media)
                .put("room_type", request.roomType))
    }

    suspend fun sendCallSignal(context: Context, signal: JSONObject): JSONObject {
        require(signal.length() > 0) { "Call signalling data is required." }
        return call(context, "vps_calls", "POST", "/v1/calls/signals", signal)
    }

    suspend fun createLiveSession(context: Context, channelId: String, title: String, visibility: String): JSONObject {
        require(channelId.isNotBlank()) { "A channel is required to go live." }
        require(title.trim().length in 1..120) { "Live title must be 1–120 characters." }
        require(visibility in setOf("public", "followers", "private")) { "Unsupported live visibility." }
        return call(context, "vps_calls", "POST", "/v1/live/sessions",
            JSONObject().put("channel_id", channelId).put("title", title.trim()).put("visibility", visibility))
    }

    suspend fun resolveStoredObject(context: Context, objectId: String): JSONObject {
        require(objectId.isNotBlank() && objectId.length <= 180) { "Invalid storage object ID." }
        return call(context, "telegram_storage", "GET", "/v1/storage/objects/${Uri.encode(objectId)}")
    }

    suspend fun registerDevice(context: Context, device: DeviceRegistration): JSONObject {
        require(device.installationId.isNotBlank()) { "Installation ID is required." }
        require(device.pushToken.isNotBlank()) { "Push token is required." }
        require(device.appVersion.isNotBlank()) { "App version is required." }
        return call(context, "push_gateway", "POST", "/v1/devices/register",
            JSONObject()
                .put("installation_id", device.installationId)
                .put("platform", "android")
                .put("push_token", device.pushToken)
                .put("app_version", device.appVersion))
    }

    suspend fun resolveMediaStream(context: Context, mediaId: String): JSONObject {
        require(mediaId.isNotBlank() && mediaId.length <= 180) { "Invalid media ID." }
        return call(context, "cdn_media", "GET", "/v1/media/stream/${Uri.encode(mediaId)}")
    }
 
    suspend fun createDownload(context: Context, objectId: String, purpose: String = "playback"): JSONObject {
        require(objectId.isNotBlank() && objectId.length <= 180) { "Invalid media object ID." }
        require(purpose in setOf("playback", "download", "thumbnail")) { "Unsupported download purpose." }
        return call(context, "vps_media", "POST", "/v1/media/downloads",
            JSONObject().put("object_id", objectId).put("purpose", purpose))
    }

    suspend fun processMedia(context: Context, mediaId: String, profile: String): JSONObject {
        require(mediaId.isNotBlank() && mediaId.length <= 180) { "Invalid media ID." }
        require(profile in setOf("thumbnail", "adaptive_video", "audio", "image", "shorts")) {
            "Unsupported media processing profile."
        }
        return call(context, "cdn_media", "POST", "/v1/media/process",
            JSONObject().put("media_id", mediaId).put("profile", profile))
    }

    suspend fun requestAiCaption(context: Context, mediaId: String, language: String): JSONObject {
        require(mediaId.isNotBlank() && mediaId.length <= 180) { "Invalid media ID." }
        require(language.isNotBlank() && language.length <= 40) { "Invalid language code." }
        return call(context, "ai_services", "POST", "/v1/ai/captions",
            JSONObject().put("media_id", mediaId).put("language", language))
    }

    suspend fun requestModeration(context: Context, contentId: String, contentType: String): JSONObject {
        require(contentId.isNotBlank() && contentId.length <= 180) { "Invalid content ID." }
        require(contentType in setOf("post", "comment", "message", "live")) { "Unsupported content type." }
        return call(context, "ai_services", "POST", "/v1/ai/moderation",
            JSONObject().put("content_id", contentId).put("content_type", contentType))
    }

    suspend fun requestCreatorAssist(context: Context, task: String, input: String): JSONObject {
        require(task in setOf("title", "description", "hashtags", "outline")) { "Unsupported creator task." }
        require(input.isNotBlank() && input.length <= 12000) { "Creator input must be 1–12,000 characters." }
        return call(context, "ai_services", "POST", "/v1/ai/assist",
            JSONObject().put("task", task).put("input", input))
    }

    suspend fun createPaymentCheckout(context: Context, productId: String, returnUrl: String): JSONObject {
        require(productId.isNotBlank() && productId.length <= 180) { "Invalid product ID." }
        val uri = Uri.parse(returnUrl)
        require(uri.scheme == "https" && !uri.host.isNullOrBlank()) { "Checkout return URL must use HTTPS." }
        return call(context, "payments", "POST", "/v1/payments/checkout",
            JSONObject().put("product_id", productId).put("return_url", returnUrl))
    }

    suspend fun paymentStatus(context: Context, paymentId: String): JSONObject {
        require(paymentId.isNotBlank() && paymentId.length <= 180) { "Invalid payment ID." }
        return call(context, "payments", "GET", "/v1/payments/status/${Uri.encode(paymentId)}")
    }

    suspend fun notifications(context: Context): JSONObject =
        call(context, "push_gateway", "GET", "/v1/notifications")

    suspend fun integrations(context: Context): JSONObject =
        call(context, "external", "GET", "/v1/integrations")

}
