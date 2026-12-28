package com.pmbsiam.genzvid

import android.Manifest
import android.content.Intent
import android.app.PictureInPictureParams
import android.util.Rational
import android.os.Build
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.core.content.ContextCompat
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.TimeUnit

private const val SB_URL = "https://qudvzcpdxxsmazcultpg.supabase.co"
private const val SB_KEY = "sb_publishable_J4vs-cWLwZwcF_3i-NwndA_DnC7bNKH"
private const val REDIRECT = "genzvid://login-callback"
private val Ink = Color(0xFF090B12)
private val Panel = Color(0xFF171B25)
private val Accent = Color(0xFFFF315B)
private val Muted = Color(0xFF9AA4B5)
private val http = OkHttpClient.Builder().connectTimeout(20, TimeUnit.SECONDS).readTimeout(30, TimeUnit.SECONDS).build()
private val jsonType = "application/json; charset=utf-8".toMediaType()

data class PostItem(val id:String,val author:String,val title:String,val body:String,val kind:String,val avatar:String,val thumbnailUrl:String="",val mediaUrl:String="",val channelId:String="",val durationSeconds:Long=0L,val mediaType:String="",val category:String="",val visibility:String="public")
internal data class ThreadItem(val id:String,val title:String,val preview:String,val time:String,val unread:Int=0,val channelId:String="",val avatar:String="",val myChannelId:String="")
internal data class ChatMessage(val sender:String,val text:String,val time:String)
internal data class ChannelProfile(val id:String,val name:String,val handle:String,val description:String,val logo:String,val banner:String)
data class NoticeItem(val id:String,val title:String,val subtitle:String,val kind:String,val created:Long=0L)
internal data class SupportTicket(val id:String,val category:String,val subject:String,val body:String,val status:String,val createdAt:String)
internal data class SupportReply(val id:String,val authorUid:String,val body:String,val createdAt:String)
internal data class ViewerMetric(val post:PostItem,val uniqueViewers:Int,val plays:Long,val watchSeconds:Long,val audienceCountries:List<Pair<String,Int>>,val audienceRegions:List<Pair<String,Int>>,val audienceContinents:List<Pair<String,Int>>)
internal data class CloseFriendEntry(val channel:ChannelProfile,val selected:Boolean)
internal data class PlaylistCollection(val id:String,val name:String,val description:String,val visibility:String,val itemCount:Int)

internal class SupabaseStore(private val activity: ComponentActivity) {
    private val prefs by lazy {
        val key = MasterKey.Builder(activity).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
        EncryptedSharedPreferences.create(activity,"genzvid_session",key,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM)
    }
    private var access = prefs.getString("access",null)
    private var refresh = prefs.getString("refresh",null)
    private var expires = prefs.getLong("expires",0L)
    private var verifier: String? = prefs.getString("pkce_verifier",null)
    val userId: String? get() = prefs.getString("user_id",null)
    val email: String? get() = prefs.getString("email",null)
    val signedIn: Boolean get() = !access.isNullOrBlank() && !userId.isNullOrBlank()

    private fun saveSession(o:JSONObject) {
        access=o.optString("access_token",null)
        refresh=o.optString("refresh_token",refresh)
        expires=System.currentTimeMillis()/1000 + o.optLong("expires_in",3600)
        val user=o.optJSONObject("user") ?: JSONObject()
        val accountId=user.optString("id",userId).orEmpty()
        val accountEmail=user.optString("email",email).orEmpty()
        val accounts=runCatching { JSONArray(prefs.getString("saved_accounts","[]") ?: "[]") }.getOrElse { JSONArray() }
        val updated=JSONArray()
        for(i in 0 until accounts.length()) {
            val item=accounts.optJSONObject(i) ?: continue
            if(item.optString("user_id")!=accountId) updated.put(item)
        }
        if(accountId.isNotBlank() && !access.isNullOrBlank()) {
            updated.put(JSONObject().put("user_id",accountId).put("email",accountEmail)
                .put("access",access).put("refresh",refresh).put("expires",expires))
        }
        prefs.edit().putString("access",access).putString("refresh",refresh)
            .putLong("expires",expires).putString("user_id",accountId)
            .putString("email",accountEmail).putString("saved_accounts",updated.toString()).apply()
    }

    data class SavedAccount(val userId:String,val email:String)

    fun savedAccounts():List<SavedAccount> {
        val array=runCatching { JSONArray(prefs.getString("saved_accounts","[]") ?: "[]") }.getOrElse { JSONArray() }
        val currentId=userId.orEmpty()
        if(currentId.isNotBlank() && !access.isNullOrBlank() &&
            (0 until array.length()).none { array.optJSONObject(it)?.optString("user_id")==currentId }) {
            array.put(JSONObject().put("user_id",currentId).put("email",email.orEmpty())
                .put("access",access).put("refresh",refresh).put("expires",expires))
            prefs.edit().putString("saved_accounts",array.toString()).apply()
        }
        return (0 until array.length()).mapNotNull { i ->
            val row=array.optJSONObject(i) ?: return@mapNotNull null
            val id=row.optString("user_id")
            if(id.isBlank()) null else SavedAccount(id,row.optString("email"))
        }
    }

    suspend fun switchSavedAccount(accountId:String):String {
        val array=runCatching { JSONArray(prefs.getString("saved_accounts","[]") ?: "[]") }.getOrElse { JSONArray() }
        val row=(0 until array.length()).mapNotNull { array.optJSONObject(it) }.firstOrNull { it.optString("user_id")==accountId }
            ?: throw IllegalArgumentException("Saved account not found on this device.")
        access=row.optString("access").takeIf { it.isNotBlank() }
        refresh=row.optString("refresh").takeIf { it.isNotBlank() }
        expires=row.optLong("expires",0L)
        prefs.edit().putString("access",access).putString("refresh",refresh).putLong("expires",expires)
            .putString("user_id",accountId).putString("email",row.optString("email")).apply()
        ensureToken()
        return row.optString("email")
    }
    fun realtimeEndpoint():String = SB_URL.replaceFirst("https://","wss://")+"/realtime/v1/websocket?apikey="+Uri.encode(SB_KEY)+"&vsn=1.0.0"
    fun realtimeApiKey():String = SB_KEY
    suspend fun realtimeAccessToken():String { ensureToken(); return access ?: throw IllegalStateException("Realtime requires an active session.") }

    private suspend fun request(method:String,path:String,body:JSONObject?=null,auth:Boolean=true,prefer:String?=null):String = withContext(Dispatchers.IO) {
        val b=Request.Builder().url("$SB_URL$path").header("apikey",SB_KEY)
            .header("Accept","application/json")
        if(path.startsWith("/functions/v1/")) b.header("Origin","https://gen-z-vid-supabase.mirpurentertainmentn.chatgpt.site")
        if(auth && !access.isNullOrBlank()) b.header("Authorization","Bearer $access")
        else b.header("Authorization","Bearer $SB_KEY")
        if(!prefer.isNullOrBlank()) b.header("Prefer",prefer)
        if(body!=null) b.header("Content-Type","application/json").method(method,body.toString().toRequestBody(jsonType))
        else b.method(method, if(method=="GET") null else ByteArray(0).toRequestBody(null))
        http.newCall(b.build()).execute().use { response ->
            val result=response.body?.string().orEmpty()
            if(!response.isSuccessful) throw IllegalStateException(JSONObject(result).optString("message", "Supabase request failed (${response.code})"))
            result
        }
    }
    suspend fun passwordLogin(email:String,password:String) {
        val result=request("POST","/auth/v1/token?grant_type=password",JSONObject().put("email",email).put("password",password),false)
        saveSession(JSONObject(result))
    }
    suspend fun registerWithEmail(email:String,password:String,username:String):JSONObject {
        require(email.contains("@") && email.length<=254) { "Enter a valid email address." }
        require(password.length>=8) { "Password must contain at least 8 characters." }
        require(username.trim().length in 3..30 && username.matches(Regex("^[A-Za-z0-9_.]{3,30}$"))) { "Username must be 3–30 letters, numbers, dots or underscores." }
        val result=JSONObject(request("POST","/auth/v1/signup",
            JSONObject().put("email",email.trim()).put("password",password)
                .put("data",JSONObject().put("username",username.trim())),false))
        if(!result.optString("access_token").isNullOrBlank()) saveSession(result)
        return result
    }
    suspend fun verifyEmailOtp(email:String,token:String) {
        require(email.contains("@")) { "Enter the email address used for registration." }
        require(token.matches(Regex("^[0-9]{6,8}$"))) { "Enter the verification code from your email." }
        val result=request("POST","/auth/v1/verify?type=email",
            JSONObject().put("email",email.trim()).put("token",token),false)
        saveSession(JSONObject(result))
    }
    suspend fun resendEmailOtp(email:String) {
        require(email.contains("@")) { "Enter a valid email address." }
        request("POST","/auth/v1/resend",JSONObject().put("type","signup").put("email",email.trim()),false)
    }
    suspend fun sendPasswordRecovery(email:String) {
        require(email.contains("@")) { "Enter a valid email address." }
        request("POST","/auth/v1/recover",JSONObject().put("email",email.trim()).put("redirect_to",REDIRECT),false)
    }
    suspend fun updatePassword(newPassword:String) {
        require(newPassword.length>=8) { "Password must contain at least 8 characters." }
        ensureToken()
        request("PUT","/auth/v1/user",JSONObject().put("password",newPassword),true)
    }
    fun googleLogin() {
        val bytes=ByteArray(48); SecureRandom().nextBytes(bytes)
        verifier=Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
        prefs.edit().putString("pkce_verifier",verifier).apply()
        val challenge=Base64.getUrlEncoder().withoutPadding().encodeToString(
            MessageDigest.getInstance("SHA-256").digest(verifier!!.toByteArray()))
        val url="$SB_URL/auth/v1/authorize?provider=google&redirect_to="+Uri.encode(REDIRECT)+
            "&code_challenge=$challenge&code_challenge_method=s256"
        activity.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(url)))
    }
    suspend fun handleDeepLink(uri:Uri?) {
        val code=uri?.getQueryParameter("code") ?: return
        val v=verifier ?: throw IllegalStateException("Login verification expired. Please try again.")
        val result=request("POST","/auth/v1/token?grant_type=pkce",
            JSONObject().put("auth_code",code).put("code_verifier",v),false)
        saveSession(JSONObject(result))
        prefs.edit().remove("pkce_verifier").apply(); verifier=null
    }
    private suspend fun ensureToken() {
        if(access.isNullOrBlank()) return
        if(expires > System.currentTimeMillis()/1000 + 90) return
        val token=refresh ?: throw IllegalStateException("Please sign in again.")
        val result=request("POST","/auth/v1/token?grant_type=refresh_token",JSONObject().put("refresh_token",token),false)
        saveSession(JSONObject(result))
    }
    private fun assetUrl(value:Any?):String {
        return when(value) {
            is String -> value
            is JSONObject -> value.optString("url").ifBlank { value.optString("src") }
            else -> ""
        }
    }
    private suspend fun channelLogo(channelId:String):String {
        if(channelId.isBlank()) return ""
        return try {
            val result=request("POST","/rest/v1/rpc/gen_get",JSONObject().put("document_path","channels/$channelId"))
            val data=JSONObject(result).optJSONObject("data") ?: return ""
            data.optString("logo")
        } catch (_:Exception) { "" }
    }
    private fun timestampMillis(value:Any?):Long = when(value) {
        is Number -> value.toLong().let { if(it < 100000000000L) it * 1000L else it }
        is JSONObject -> value.optLong("__timestamp",0L).let { if(it < 100000000000L) it * 1000L else it }
        is String -> runCatching { java.time.Instant.parse(value).toEpochMilli() }.getOrDefault(0L)
        else -> 0L
    }
    private fun mapPost(id:String,data:JSONObject):PostItem {
        val title=data.optString("title").ifBlank { data.optString("description") }
        return PostItem(
            id=id,
            author=data.optString("channel_name").ifBlank { "GEN Z VID creator" },
            title=title,
            body=data.optString("description"),
            kind=data.optString("kind").ifBlank { data.optString("type","post") },
            avatar=assetUrl(data.opt("channel_avatar")),
            thumbnailUrl=assetUrl(data.opt("thumbnail")),
            mediaUrl=assetUrl(data.opt("media_url")),
            channelId=data.optString("channel_id"),
            durationSeconds=data.optLong("duration_seconds",data.optLong("duration",0L)),
            mediaType=data.optString("media_type"),
            category=data.optString("category","other"),
            visibility=data.optString("visibility","public")
        )
    }
    var offlineFeedUsed:Boolean = false
        private set

    private fun cachePublicFeed(items:List<PostItem>) {
        val json=JSONArray()
        items.asSequence().filter { it.visibility=="public" }.take(100).forEach { post ->
            json.put(JSONObject()
                .put("id",post.id).put("author",post.author).put("title",post.title)
                .put("body",post.body).put("kind",post.kind).put("avatar",post.avatar)
                .put("thumbnail_url",post.thumbnailUrl).put("media_url",post.mediaUrl)
                .put("channel_id",post.channelId).put("duration_seconds",post.durationSeconds)
                .put("media_type",post.mediaType).put("category",post.category)
                .put("visibility","public"))
        }
        prefs.edit().putString("public_feed_cache",json.toString())
            .putLong("public_feed_cache_at",System.currentTimeMillis()).apply()
    }

    private fun cachedPublicFeed():List<PostItem> {
        val raw=prefs.getString("public_feed_cache","[]") ?: "[]"
        val json=runCatching { JSONArray(raw) }.getOrElse { JSONArray() }
        return (0 until json.length()).mapNotNull { index ->
            val row=json.optJSONObject(index) ?: return@mapNotNull null
            val id=row.optString("id")
            if(id.isBlank()) return@mapNotNull null
            PostItem(id,row.optString("author"),row.optString("title"),row.optString("body"),
                row.optString("kind"),row.optString("avatar"),row.optString("thumbnail_url"),
                row.optString("media_url"),row.optString("channel_id"),row.optLong("duration_seconds"),
                row.optString("media_type"),row.optString("category"),"public")
        }
    }

    private fun filterFeedItems(items:List<PostItem>,section:String):List<PostItem> =
        items.distinctBy { it.id }.filter { post ->
            val kind=post.kind.lowercase()
            val media=post.mediaType.lowercase()
            val category=post.category.lowercase()
            val searchable=post.title+" "+post.body+" "+post.kind+" "+post.category
            when(section.lowercase()) {
                "for you","all","" -> true
                "status" -> kind=="status"
                "videos" -> kind=="video"
                "shorts" -> kind=="short"
                "audio" -> media=="audio" || kind=="audio"
                "images" -> media=="image" || kind=="image"
                "community" -> kind=="community"
                "text" -> kind=="community" && post.mediaUrl.isBlank()
                "playlists" -> kind=="playlist"
                "podcasts" -> kind=="podcast"
                "shows" -> kind=="show"
                "courses" -> kind=="course"
                "members only" -> post.visibility=="members"
                "broadcast series" -> kind=="broadcast"
                "music" -> category=="music" || searchable.contains("music",true)
                "entertainment" -> category=="entertainment"
                "education" -> category=="education"
                "news" -> category=="news"
                "gaming" -> category=="gaming" || searchable.contains("game",true)
                "sports" -> category=="sports"
                "technology" -> category=="technology"
                "travel" -> category=="travel"
                "lifestyle" -> category=="lifestyle"
                "comedy" -> category=="comedy"
                "film" -> category=="film"
                "science" -> category=="science"
                "how-to" -> category=="howto"
                "people & blogs" -> category=="people"
                "other" -> category=="other"
                else -> true
            }
        }

    suspend fun feed(section:String):List<PostItem> {
        try { ensureToken() }
        catch(e:Exception) {
            val cached=filterFeedItems(cachedPublicFeed(),section)
            if(cached.isNotEmpty()) { offlineFeedUsed=true; return cached }
            throw e
        }
        val mapped=mutableListOf<PostItem>()
        var fetchFailure:Exception?=null
        runCatching {
            val response=request("POST","/rest/v1/rpc/gen_public_feed_page",
                JSONObject().put("after_id","").put("page_size",36).put("kind_hint","all"))
            val items=JSONObject(response).optJSONArray("items") ?: JSONArray()
            for(index in 0 until items.length()) {
                val row=items.optJSONObject(index) ?: continue
                val data=row.optJSONObject("data") ?: continue
                mapped.add(mapPost(row.optString("id"),data))
            }
        }.onFailure { fetchFailure=it as? Exception ?: IllegalStateException("Feed request failed.") }

        if(mapped.isEmpty()) {
            runCatching {
                val catalog=genQuery("catalog",JSONArray().put(JSONObject().put("kind","limit").put("value",100)))
                for(index in 0 until catalog.length()) {
                    val row=catalog.optJSONObject(index) ?: continue
                    val id=row.optString("path").substringAfterLast("/")
                    if(id.isBlank()) continue
                    val data=genGet("content/$id") ?: row.optJSONObject("data") ?: continue
                    val publishAt=timestampMillis(data.opt("publish_at"))
                    val expires=timestampMillis(data.opt("expires"))
                    val now=System.currentTimeMillis()
                    if(publishAt>0L && publishAt>now) continue
                    if(expires>0L && expires<=now) continue
                    mapped.add(mapPost(id,data))
                }
            }.onFailure { if(fetchFailure==null) fetchFailure=it as? Exception ?: IllegalStateException("Catalog request failed.") }
        }
        if(mapped.isEmpty()) {
            val cached=filterFeedItems(cachedPublicFeed(),section)
            if(cached.isNotEmpty()) { offlineFeedUsed=true; return cached }
            if(fetchFailure!=null) throw fetchFailure!!
        }
        val result=filterFeedItems(mapped,section)
        if(result.any { it.visibility=="public" }) cachePublicFeed(result)
        offlineFeedUsed=false
        return result
    }
    private suspend fun genGet(path:String):JSONObject? {
        val result=request("POST","/rest/v1/rpc/gen_get",JSONObject().put("document_path",path))
        return JSONObject(result).optJSONObject("data")
    }
    private suspend fun genQuery(path:String,constraints:JSONArray):JSONArray {
        val result=request("POST","/rest/v1/rpc/gen_query",JSONObject().put("collection_path",path).put("constraints",constraints))
        return JSONArray(result)
    }
    private suspend fun activeChannel():String {
        val uid=userId ?: return ""
        val saved=genGet("users/$uid")?.optString("active_channel").orEmpty()
        if(saved.isNotBlank()) { prefs.edit().putString("active_channel_id",saved).apply(); return saved }
        // Match the website's sessionChannelReady behaviour: if no active channel
        // was saved yet, use the first channel owned by this authenticated account.
        val owned=genQuery("channels",JSONArray()
            .put(JSONObject().put("kind","where").put("field","owner_uid").put("op","==").put("value",uid))
            .put(JSONObject().put("kind","limit").put("value",50)))
        val first=owned.optJSONObject(0) ?: return ""
        val path=first.optString("path")
        val channelId=path.substringAfterLast("/")
        if(channelId.isNotBlank()) prefs.edit().putString("active_channel_id",channelId).apply()
        return channelId
    }
    private fun messageTime(data:JSONObject):String {
        val value=data.opt("created_at")
        return when(value) {
            is JSONObject -> value.optLong("__timestamp",0L).let { if(it>0) java.text.SimpleDateFormat("HH:mm",java.util.Locale.getDefault()).format(java.util.Date(it)) else "" }
            is String -> value.take(16).replace("T"," ")
            else -> ""
        }
    }
    suspend fun myChannelProfile():ChannelProfile? {
        ensureToken()
        val id=activeChannel()
        if(id.isBlank()) return null
        val data=genGet("channels/$id") ?: return null
        return ChannelProfile(id,data.optString("name","GEN Z VID channel"),data.optString("handle"),
            data.optString("description"),assetUrl(data.opt("logo")),assetUrl(data.opt("banner")))
    }

    suspend fun ownedChannels():List<ChannelProfile> {
        ensureToken()
        val uid=userId ?: throw IllegalStateException("Sign in to switch channels.")
        val rows=genQuery("channels",JSONArray()
            .put(JSONObject().put("kind","where").put("field","owner_uid").put("op","==").put("value",uid))
            .put(JSONObject().put("kind","limit").put("value",100)))
        return (0 until rows.length()).mapNotNull { index ->
            val row=rows.optJSONObject(index) ?: return@mapNotNull null
            val id=row.optString("path").substringAfterLast("/")
            val data=row.optJSONObject("data") ?: genGet("channels/$id") ?: return@mapNotNull null
            if(id.isBlank()) return@mapNotNull null
            ChannelProfile(id,data.optString("name","GEN Z VID channel"),data.optString("handle"),
                data.optString("description"),assetUrl(data.opt("logo")),assetUrl(data.opt("banner")))
        }
    }

    suspend fun switchActiveChannel(channelId:String) {
        ensureToken()
        require(channelId.isNotBlank()) { "Choose a channel." }
        val uid=userId ?: throw IllegalStateException("Sign in to switch channels.")
        val owned=ownedChannels()
        require(owned.any { it.id==channelId }) { "This channel does not belong to the signed-in account." }
        val operation=JSONObject().put("path","users/$uid").put("op","set")
            .put("data",JSONObject().put("active_channel",channelId))
        request("POST","/rest/v1/rpc/gen_commit",JSONObject()
            .put("operations",JSONArray().put(operation)).put("preconditions",JSONArray()))
        prefs.edit().putString("active_channel_id",channelId).apply()
    }
    suspend fun channelFeed(channelId:String,mode:String):List<PostItem> {
        ensureToken()
        if(channelId.isBlank()) return emptyList()
        val body=JSONObject().put("cid",channelId).put("mode",mode)
            .put("cursor_value",JSONObject.NULL).put("page_size",36).put("summary",false)
        val response=request("POST","/rest/v1/rpc/gen_channel_page",body)
        val items=JSONObject(response).optJSONArray("items") ?: JSONArray()
        return (0 until items.length()).mapNotNull { index ->
            val row=items.optJSONObject(index) ?: return@mapNotNull null
            val data=row.optJSONObject("data") ?: return@mapNotNull null
            mapPost(row.optString("id"),data)
        }
    }
    suspend fun threads():List<ThreadItem> {
        ensureToken()
        val mine=activeChannel()
        if(mine.isBlank()) return emptyList()
        val constraints=JSONArray()
            .put(JSONObject().put("kind","where").put("field","follower").put("op","==").put("value",mine))
            .put(JSONObject().put("kind","limit").put("value",100))
        val links=genQuery("links",constraints)
        val result=mutableListOf<ThreadItem>()
        for(i in 0 until links.length()) {
            val link=links.optJSONObject(i)?.optJSONObject("data") ?: continue
            val target=link.optString("target")
            if(target.isBlank() || target==mine) continue
            val reciprocal=genGet("links/${target}__${mine}") ?: continue
            val channel=genGet("channels/$target") ?: continue
            val pair=listOf(mine,target).sorted().joinToString("__")
            val latest=genQuery("chats/$pair/messages",JSONArray()
                .put(JSONObject().put("kind","order").put("field","created_at").put("direction","desc"))
                .put(JSONObject().put("kind","limit").put("value",1))).optJSONObject(0)?.optJSONObject("data")
            result.add(ThreadItem(
                id=pair,
                title=channel.optString("name").ifBlank { channel.optString("handle").ifBlank { "GEN Z VID member" } },
                preview=latest?.optString("text") ?: "Start a conversation",
                time=latest?.let { messageTime(it) } ?: "",
                channelId=target,
                avatar=channel.optString("logo"),
                myChannelId=mine
            ))
        }
        return result.sortedByDescending { it.time }
    }
    suspend fun messages(threadId:String):List<ChatMessage> {
        ensureToken()
        val mine=activeChannel()
        if(mine.isBlank()) return emptyList()
        val arr=genQuery("chats/$threadId/messages",JSONArray()
            .put(JSONObject().put("kind","order").put("field","created_at").put("direction","asc"))
            .put(JSONObject().put("kind","limit").put("value",200)))
        return (0 until arr.length()).mapNotNull { i ->
            val data=arr.optJSONObject(i)?.optJSONObject("data") ?: return@mapNotNull null
            ChatMessage(data.optString("sender"),data.optString("text"),messageTime(data))
        }
    }
    suspend fun publishTextPost(text:String,postId:String=java.util.UUID.randomUUID().toString().replace("-",""),channelOverride:String=""):String {
        ensureToken()
        val uid=userId ?: throw IllegalStateException("Sign in to publish a post.")
        val channelId=channelOverride.ifBlank { activeChannel() }
        if(channelId.isBlank()) throw IllegalStateException("Choose a channel before publishing.")
        val clean=text.trim()
        require(clean.isNotBlank() && clean.length<=20000) { "Post text must be between 1 and 20,000 characters." }
        val title=clean.lineSequence().firstOrNull().orEmpty().take(120).ifBlank { "Community post" }
        val data=JSONObject()
            .put("channel_id",channelId).put("owner_uid",uid)
            .put("kind","community").put("visibility","public")
            .put("title",title).put("description",clean)
            .put("publish_at",System.currentTimeMillis()).put("expires",0)
            .put("draft",false).put("chapter_search",true).put("remix_allowed",true)
            .put("poll",JSONArray()).put("media_url","").put("thumbnail","")
            .put("media_gallery",JSONArray()).put("category","other")
            .put("created_at",JSONObject().put("__op","serverTimestamp"))
        val operation=JSONObject().put("path","content/$postId").put("op","set").put("data",data)
        request("POST","/rest/v1/rpc/gen_commit",JSONObject().put("operations",JSONArray().put(operation)).put("preconditions",JSONArray()))
        val handles=Regex("@([A-Za-z0-9_.]{2,30})").findAll(clean).map { it.groupValues[1] }.distinct()
        for(handle in handles) {
            runCatching {
                val matches=genQuery("channels",JSONArray()
                    .put(JSONObject().put("kind","where").put("field","handle").put("op","==").put("value",handle))
                    .put(JSONObject().put("kind","limit").put("value",5)))
                for(i in 0 until matches.length()) {
                    val row=matches.optJSONObject(i) ?: continue
                    val target=row.optString("path").substringAfterLast("/")
                    if(target.isBlank() || target==channelId) continue
                    request("POST","/rest/v1/genzvid_mentions",
                        JSONObject().put("content_id",postId).put("actor_channel_id",channelId).put("mentioned_channel_id",target),
                        true,"return=minimal")
                }
            }
        }
        return postId
    }

    fun queueTextPost(text:String):String {
        val uid=userId ?: throw IllegalStateException("Sign in before queueing a post.")
        val clean=text.trim()
        require(clean.isNotBlank() && clean.length<=20000) { "Post text must be between 1 and 20,000 characters." }
        val id=java.util.UUID.randomUUID().toString().replace("-","")
        val rows=runCatching { JSONArray(prefs.getString("offline_queued_posts","[]")) }.getOrDefault(JSONArray())
        rows.put(JSONObject().put("id",id).put("text",clean).put("owner_uid",uid)
            .put("channel_id",prefs.getString("active_channel_id","").orEmpty())
            .put("queued_at",System.currentTimeMillis()))
        prefs.edit().putString("offline_queued_posts",rows.toString()).apply()
        return id
    }

    fun queuedTextPosts():JSONArray = runCatching { JSONArray(prefs.getString("offline_queued_posts","[]")) }.getOrDefault(JSONArray())

    suspend fun syncQueuedTextPosts():Int {
        ensureToken()
        val uid=userId ?: return 0
        val current=queuedTextPosts()
        val remaining=JSONArray()
        var synced=0
        for(i in 0 until current.length()) {
            val row=current.optJSONObject(i) ?: continue
            if(row.optString("owner_uid")!=uid) { remaining.put(row); continue }
            try {
                publishTextPost(row.optString("text"),row.optString("id"),row.optString("channel_id"))
                synced++
            } catch(e:Exception) { remaining.put(row) }
        }
        prefs.edit().putString("offline_queued_posts",remaining.toString()).apply()
        return synced
    }

    suspend fun sendMessage(threadId:String,text:String) {
        ensureToken()
        val mine=activeChannel()
        if(mine.isBlank()) throw IllegalStateException("Choose your GEN Z VID channel before messaging.")
        val messageId=java.util.UUID.randomUUID().toString().replace("-","")
        val operation=JSONObject().put("path","chats/$threadId/messages/$messageId")
            .put("op","set").put("data",JSONObject()
                .put("sender",mine).put("text",text)
                .put("created_at",JSONObject().put("__op","serverTimestamp")))
        request("POST","/rest/v1/rpc/gen_commit",JSONObject().put("operations",JSONArray().put(operation)).put("preconditions",JSONArray()))
        // Resolve @handles against real channel records and create mention notifications.
        val handles=Regex("@([A-Za-z0-9_.]{2,30})").findAll(text).map { it.groupValues[1] }.distinct()
        for(handle in handles) {
            runCatching {
                val matches=genQuery("channels",JSONArray()
                    .put(JSONObject().put("kind","where").put("field","handle").put("op","==").put("value",handle))
                    .put(JSONObject().put("kind","limit").put("value",5)))
                for(i in 0 until matches.length()) {
                    val row=matches.optJSONObject(i) ?: continue
                    val target=row.optString("path").substringAfterLast("/")
                    if(target.isBlank() || target==mine) continue
                    request("POST","/rest/v1/genzvid_mentions",
                        JSONObject().put("content_id",messageId).put("actor_channel_id",mine)
                            .put("mentioned_channel_id",target),
                        true,"return=minimal")
                }
            }
        }
    }

    suspend fun updateTyping(threadId:String,isTyping:Boolean) {
        ensureToken()
        val mine=activeChannel()
        if(mine.isBlank() || threadId.isBlank()) return
        val operation=JSONObject().put("path","chats/$threadId/typing/$mine").put("op","set")
            .put("data",JSONObject().put("channel_id",mine).put("is_typing",isTyping)
                .put("expires_at",System.currentTimeMillis()+8000L)
                .put("updated_at",JSONObject().put("__op","serverTimestamp")))
        request("POST","/rest/v1/rpc/gen_commit",JSONObject()
            .put("operations",JSONArray().put(operation)).put("preconditions",JSONArray()))
    }

    suspend fun otherParticipantTyping(threadId:String):Boolean {
        ensureToken()
        val mine=activeChannel()
        if(mine.isBlank() || threadId.isBlank()) return false
        val rows=genQuery("chats/$threadId/typing",JSONArray()
            .put(JSONObject().put("kind","limit").put("value",30)))
        val now=System.currentTimeMillis()
        for(i in 0 until rows.length()) {
            val data=rows.optJSONObject(i)?.optJSONObject("data") ?: continue
            if(data.optString("channel_id")!=mine && data.optBoolean("is_typing") && data.optLong("expires_at")>now) return true
        }
        return false
    }
    suspend fun subscriptionUpdates():List<NoticeItem> {
        ensureToken()
        val mine=activeChannel()
        if(mine.isBlank()) return emptyList()
        val links=genQuery("links",JSONArray()
            .put(JSONObject().put("kind","where").put("field","follower").put("op","==").put("value",mine))
            .put(JSONObject().put("kind","limit").put("value",50)))
        val notices=mutableListOf<NoticeItem>()
        val allowed=setOf("video","short","audio","image","community","status")
        for(i in 0 until links.length()) {
            val link=links.optJSONObject(i)?.optJSONObject("data") ?: continue
            if(link.optString("mode")=="off") continue
            val target=link.optString("target")
            if(target.isBlank()) continue
            runCatching { channelFeed(target,"home") }.getOrDefault(emptyList()).forEach { post ->
                val kind=post.kind.lowercase()
                if(kind in allowed) notices.add(NoticeItem(post.id,post.title.ifBlank { "New $kind update" },post.author+" · "+kind,kind))
            }
        }
        // The website's notification center also includes direct mention rows.
        runCatching {
            val rows=JSONArray(request("GET","/rest/v1/genzvid_mentions?select=content_id,actor_channel_id,created_at&mentioned_channel_id=eq.$mine&order=created_at.desc&limit=50"))
            for(i in 0 until rows.length()) {
                val row=rows.optJSONObject(i) ?: continue
                val id=row.optString("content_id")
                if(id.isBlank()) continue
                val content=genGet("content/$id") ?: continue
                val actor=genGet("channels/"+row.optString("actor_channel_id"))
                val created=runCatching { java.time.Instant.parse(row.optString("created_at")).toEpochMilli() }.getOrDefault(0L)
                notices.add(NoticeItem(id,content.optString("title").ifBlank { "Mentioned you in a post" },(actor?.optString("name") ?: "Creator")+" · mention","mention",created))
            }
        }
        return notices.distinctBy { it.kind+":"+it.id }.sortedByDescending { it.created }.take(120)
    }
    suspend fun supportTickets():List<SupportTicket> {
        ensureToken()
        if(!signedIn) throw IllegalStateException("Sign in to open Support Center.")
        val raw=request("GET","/rest/v1/support_tickets?select=id,category,subject,body,status,created_at&order=created_at.desc&limit=100")
        val rows=JSONArray(raw)
        return (0 until rows.length()).mapNotNull { i ->
            val row=rows.optJSONObject(i) ?: return@mapNotNull null
            SupportTicket(row.optString("id"),row.optString("category"),row.optString("subject"),
                row.optString("body"),row.optString("status"),row.optString("created_at"))
        }
    }
    suspend fun createSupportTicket(category:String,subject:String,body:String):SupportTicket {
        ensureToken()
        if(!signedIn) throw IllegalStateException("Sign in to send a support request.")
        require(category in setOf("bug","feedback","feature_request","appeal","deletion_request","safety"))
        require(subject.trim().length in 1..140 && body.trim().length in 1..5000)
        val payload=JSONObject().put("owner_uid",userId).put("category",category)
            .put("subject",subject.trim()).put("body",body.trim()).put("status","open")
        val raw=request("POST","/rest/v1/support_tickets?select=id,category,subject,body,status,created_at",payload,true,"return=representation")
        val row=JSONArray(raw).optJSONObject(0) ?: throw IllegalStateException("Support request was not saved.")
        return SupportTicket(row.optString("id"),row.optString("category"),row.optString("subject"),
            row.optString("body"),row.optString("status"),row.optString("created_at"))
    }
    suspend fun supportReplies(ticketId:String):List<SupportReply> {
        ensureToken()
        require(ticketId.matches(Regex("^[0-9a-fA-F-]{36}$")))
        val raw=request("GET","/rest/v1/support_replies?select=id,author_uid,body,created_at&ticket_id=eq.$ticketId&order=created_at.asc&limit=200")
        val rows=JSONArray(raw)
        return (0 until rows.length()).mapNotNull { i ->
            val row=rows.optJSONObject(i) ?: return@mapNotNull null
            SupportReply(row.optString("id"),row.optString("author_uid"),row.optString("body"),row.optString("created_at"))
        }
    }
    suspend fun replyToSupportTicket(ticketId:String,body:String) {
        ensureToken()
        require(ticketId.matches(Regex("^[0-9a-fA-F-]{36}$")))
        require(body.trim().length in 1..5000)
        val payload=JSONObject().put("ticket_id",ticketId).put("author_uid",userId).put("body",body.trim())
        request("POST","/rest/v1/support_replies",payload,true,"return=minimal")
    }
    private fun rtcSessionId():String {
        val existing=prefs.getString("agora_rtc_session_id",null)
        if(!existing.isNullOrBlank()) return existing
        val created=java.util.UUID.randomUUID().toString()
        prefs.edit().putString("agora_rtc_session_id",created).apply()
        return created
    }

    private suspend fun rtcArgs():JSONObject {
        ensureToken()
        val channel=myChannelProfile() ?: throw IllegalStateException("Select your channel first.")
        return JSONObject().put("channelId",channel.id).put("sessionId",rtcSessionId())
    }

    suspend fun rtcCreateRoom(mode:String,title:String,chatId:String="",inviteChannels:List<String> = emptyList()):JSONObject {
        require(mode in setOf("group_audio","group_video","live_audio","live_video")) { "Unsupported room mode." }
        require(title.trim().length in 1..140) { "Enter a room title between 1 and 140 characters." }
        val args=rtcArgs().put("mode",mode).put("title",title.trim())
        if(chatId.isNotBlank()) args.put("chatId",chatId.trim())
        if(inviteChannels.isNotEmpty()) args.put("inviteChannels",JSONArray(inviteChannels))
        return JSONObject(request("POST","/functions/v1/gen-agora/rooms/create",args,true))
    }

    suspend fun rtcRoomAction(action:String,id:String,target:String="",handle:String="",inviteChannels:List<String> = emptyList()):JSONObject {
        require(action in setOf("join","state","token","leave","end","invite","request","join_speaker","allow_speaker","revoke_speaker","promote","demote","kick","mute","unmute")) { "Unsupported room action." }
        require(id.matches(Regex("^[0-9a-fA-F-]{36}$"))) { "Invalid room ID." }
        val args=rtcArgs().put("id",id)
        if(target.isNotBlank()) args.put("target",target)
        if(handle.isNotBlank()) args.put("handle",handle)
        if(inviteChannels.isNotEmpty()) args.put("inviteChannels",JSONArray(inviteChannels))
        return JSONObject(request("POST","/functions/v1/gen-agora/rooms/$action",args,true))
    }

    suspend fun rtcWatchRoom(id:String,viewerId:Int?=null):JSONObject {
        require(id.matches(Regex("^[0-9a-fA-F-]{36}$"))) { "Invalid room ID." }
        val body=JSONObject().put("id",id)
        if(viewerId!=null) body.put("viewerId",viewerId)
        return JSONObject(request("POST","/functions/v1/gen-agora/watch",body,false))
    }

    suspend fun rtcRoomList():JSONArray {
        val args=rtcArgs()
        return JSONArray(request("POST","/functions/v1/gen-agora/rooms/list",args,true))
    }

    suspend fun rtcIncomingRooms():JSONArray {
        val args=rtcArgs()
        return JSONArray(request("POST","/functions/v1/gen-agora/rooms/incoming",args,true))
    }

    suspend fun rtcGroupChats():JSONArray {
        val args=rtcArgs()
        return JSONArray(request("POST","/functions/v1/gen-agora/rooms/groups",args,true))
    }

    suspend fun createGroupInvite(roomId:String,expiresSeconds:Int,maxUses:Int):JSONObject {
        ensureToken()
        require(roomId.matches(Regex("^room_[A-Za-z0-9_-]{20,80}$"))) { "Invalid group chat ID." }
        require(expiresSeconds in 300..2592000 && maxUses in 1..100) { "Invalid invite expiry or use limit." }
        return JSONObject(request("POST","/rest/v1/rpc/gen_create_group_invite",
            JSONObject().put("p_room_id",roomId).put("p_expires_seconds",expiresSeconds).put("p_max_uses",maxUses),true))
    }

    suspend fun acceptGroupInvite(token:String):JSONObject {
        ensureToken()
        require(token.matches(Regex("^[0-9a-f]{64}$"))) { "Invalid invite code." }
        return JSONObject(request("POST","/rest/v1/rpc/gen_accept_group_invite",JSONObject().put("p_token",token),true))
    }

    suspend fun listGroupInvites(roomId:String):JSONArray {
        ensureToken()
        return JSONArray(request("POST","/rest/v1/rpc/gen_list_group_invites",JSONObject().put("p_room_id",roomId),true))
    }

    suspend fun revokeGroupInvite(tokenHash:String):JSONObject {
        ensureToken()
        require(tokenHash.matches(Regex("^[0-9a-f]{64}$"))) { "Invalid invite reference." }
        return JSONObject(request("POST","/rest/v1/rpc/gen_revoke_group_invite",JSONObject().put("p_token_hash",tokenHash),true))
    }

    suspend fun moderationReports():JSONArray {
        ensureToken()
        return JSONArray(request("GET","/rest/v1/content_reports?select=id,content_id,reason,details,status,moderator_note,created_at&order=created_at.desc&limit=100",null,true))
    }

    suspend fun moderateReport(id:String,status:String,note:String) {
        ensureToken()
        require(id.matches(Regex("^[0-9a-fA-F-]{36}$"))) { "Invalid report ID." }
        require(status in setOf("reviewing","resolved","dismissed")) { "Invalid moderation status." }
        require(note.length<=2000) { "Moderator note is too long." }
        request("PATCH","/rest/v1/content_reports?id=eq.${Uri.encode(id)}",
            JSONObject().put("status",status).put("moderator_note",note),true,"return=minimal")
    }

    suspend fun beginResumableUpload(name:String,mime:String,bytes:Long,fingerprint:String):JSONObject {
        ensureToken()
        val channel=myChannelProfile() ?: throw IllegalStateException("Select your channel first.")
        require(bytes in 1..2147483648L) { "File must be between 1 byte and 2 GB." }
        require(fingerprint.matches(Regex("^[a-f0-9]{64}$"))) { "Invalid file fingerprint." }
        val body=JSONObject().put("name",name.take(120)).put("mime",mime).put("bytes",bytes).put("fingerprint",fingerprint)
        return JSONObject(request("POST","/functions/v1/gen-upload/begin?channel=${Uri.encode(channel.id)}",body,true))
    }

    suspend fun resumableUploadStatus(id:String):JSONObject {
        ensureToken()
        val channel=myChannelProfile() ?: throw IllegalStateException("Select your channel first.")
        require(id.matches(Regex("^[0-9a-fA-F-]{36}$"))) { "Invalid upload ID." }
        return JSONObject(request("POST","/functions/v1/gen-upload/status?channel=${Uri.encode(channel.id)}",JSONObject().put("id",id),true))
    }

    suspend fun uploadResumablePart(id:String,index:Int,sha256:String,bytes:ByteArray):JSONObject = withContext(Dispatchers.IO) {
        ensureToken()
        val channel=myChannelProfile() ?: throw IllegalStateException("Select your channel first.")
        require(id.matches(Regex("^[0-9a-fA-F-]{36}$")) && index in 0..107 && sha256.matches(Regex("^[a-f0-9]{64}$"))) { "Invalid upload part." }
        val path="/functions/v1/gen-upload/chunk?channel=${Uri.encode(channel.id)}&id=${Uri.encode(id)}&index=$index&sha256=$sha256"
        val request=Request.Builder().url("$SB_URL$path").header("apikey",SB_KEY)
            .header("Authorization","Bearer ${access ?: throw IllegalStateException("Sign in again.")}")
            .header("Origin","https://gen-z-vid-supabase.mirpurentertainmentn.chatgpt.site")
            .header("Accept","application/json")
            .post(bytes.toRequestBody("application/octet-stream".toMediaType())).build()
        http.newCall(request).execute().use { response ->
            val raw=response.body?.string().orEmpty()
            if(!response.isSuccessful) throw IllegalStateException(runCatching { JSONObject(raw).optString("error") }.getOrDefault("Upload part failed (${response.code})."))
            JSONObject(raw)
        }
    }

    suspend fun finalizeResumableUpload(id:String):JSONObject {
        ensureToken()
        val channel=myChannelProfile() ?: throw IllegalStateException("Select your channel first.")
        return JSONObject(request("POST","/functions/v1/gen-upload/finalize?channel=${Uri.encode(channel.id)}",JSONObject().put("id",id),true))
    }

    fun saveResumableUploadState(id:String,fingerprint:String,name:String,mime:String,bytes:Long) {
        prefs.edit().putString("resume_upload_id",id).putString("resume_upload_fingerprint",fingerprint)
            .putString("resume_upload_name",name).putString("resume_upload_mime",mime)
            .putLong("resume_upload_bytes",bytes).apply()
    }

    fun resumableUploadState():JSONObject = JSONObject()
        .put("id",prefs.getString("resume_upload_id","").orEmpty())
        .put("fingerprint",prefs.getString("resume_upload_fingerprint","").orEmpty())
        .put("name",prefs.getString("resume_upload_name","").orEmpty())
        .put("mime",prefs.getString("resume_upload_mime","").orEmpty())
        .put("bytes",prefs.getLong("resume_upload_bytes",0L))

    fun clearResumableUploadState() {
        prefs.edit().remove("resume_upload_id").remove("resume_upload_fingerprint")
            .remove("resume_upload_name").remove("resume_upload_mime").remove("resume_upload_bytes").apply()
    }

    suspend fun rtcStreamKey(action:String,id:String):JSONObject {
        require(action in setOf("create","revoke")) { "Unsupported stream-key action." }
        val args=rtcArgs().put("id",id)
        return JSONObject(request("POST","/functions/v1/gen-agora/stream-key/$action",args,true))
    }

    suspend fun myPlaylists():List<PlaylistCollection> {
        ensureToken()
        val channel=myChannelProfile() ?: throw IllegalStateException("Select your channel first.")
        val rows=genQuery("collections",JSONArray()
            .put(JSONObject().put("kind","where").put("field","channel_id").put("op","==").put("value",channel.id))
            .put(JSONObject().put("kind","limit").put("value",100)))
        return (0 until rows.length()).mapNotNull { index ->
            val row=rows.optJSONObject(index) ?: return@mapNotNull null
            val data=row.optJSONObject("data") ?: return@mapNotNull null
            if(data.optString("kind")!="playlist") return@mapNotNull null
            val id=row.optString("path").substringAfterLast("/")
            if(id.isBlank()) return@mapNotNull null
            PlaylistCollection(id,data.optString("name","Untitled playlist"),data.optString("description"),
                data.optString("visibility","public"),data.optJSONArray("items")?.length() ?: 0)
        }.sortedBy { it.name.lowercase() }
    }

    suspend fun createPlaylist(name:String,description:String,visibility:String) {
        ensureToken()
        val channel=myChannelProfile() ?: throw IllegalStateException("Select your channel first.")
        require(name.trim().length in 1..100) { "Playlist name must be 1–100 characters." }
        require(description.length<=1000) { "Playlist description is too long." }
        require(visibility in setOf("public","followers","private")) { "Invalid playlist privacy." }
        val id=java.util.UUID.randomUUID().toString().replace("-","")
        val data=JSONObject().put("channel_id",channel.id).put("owner_uid",userId)
            .put("kind","playlist").put("name",name.trim()).put("description",description.trim())
            .put("visibility",visibility).put("items",JSONArray())
        val operation=JSONObject().put("path","collections/$id").put("op","set").put("data",data)
        request("POST","/rest/v1/rpc/gen_commit",JSONObject()
            .put("operations",JSONArray().put(operation)).put("preconditions",JSONArray()))
    }

    suspend fun updatePlaylistPrivacy(playlistId:String,visibility:String) {
        ensureToken()
        require(playlistId.matches(Regex("^[A-Za-z0-9_-]{8,100}$"))) { "Invalid playlist ID." }
        require(visibility in setOf("public","followers","private")) { "Invalid playlist privacy." }
        val current=genGet("collections/$playlistId") ?: throw IllegalArgumentException("Playlist not found.")
        require(current.optString("kind")=="playlist" && current.optString("channel_id")==activeChannel()) {
            "You can only edit playlists owned by your active channel."
        }
        val operation=JSONObject().put("path","collections/$playlistId").put("op","merge")
            .put("data",JSONObject().put("visibility",visibility))
        request("POST","/rest/v1/rpc/gen_commit",JSONObject()
            .put("operations",JSONArray().put(operation)).put("preconditions",JSONArray()))
    }

    suspend fun closeFriendCandidates():List<CloseFriendEntry> {
        ensureToken()
        val owner=myChannelProfile() ?: throw IllegalStateException("Select your channel first.")
        val outgoing=genQuery("links",JSONArray()
            .put(JSONObject().put("kind","where").put("field","follower").put("op","==").put("value",owner.id))
            .put(JSONObject().put("kind","limit").put("value",100)))
        val incoming=genQuery("links",JSONArray()
            .put(JSONObject().put("kind","where").put("field","target").put("op","==").put("value",owner.id))
            .put(JSONObject().put("kind","limit").put("value",100)))
        val targets=(0 until outgoing.length()).mapNotNull { outgoing.optJSONObject(it)?.optJSONObject("data")?.optString("target")?.takeIf { it.isNotBlank() } }.toSet()
        val followers=(0 until incoming.length()).mapNotNull { incoming.optJSONObject(it)?.optJSONObject("data")?.optString("follower")?.takeIf { it.isNotBlank() } }.toSet()
        val mutual=targets.intersect(followers)
        val raw=request("GET","/rest/v1/genzvid_close_friends?select=friend_channel_id&owner_channel_id=eq.${Uri.encode(owner.id)}")
        val selectedRows=JSONArray(raw)
        val selected=(0 until selectedRows.length()).mapNotNull { selectedRows.optJSONObject(it)?.optString("friend_channel_id") }.toSet()
        return mutual.sorted().mapNotNull { friendId ->
            val data=runCatching { genGet("channels/$friendId") }.getOrNull() ?: return@mapNotNull null
            CloseFriendEntry(ChannelProfile(friendId,data.optString("name","GEN Z VID channel"),
                data.optString("handle"),data.optString("description"),assetUrl(data.opt("logo")),assetUrl(data.opt("banner"))),
                friendId in selected)
        }
    }

    suspend fun setCloseFriend(friendChannelId:String,enabled:Boolean) {
        ensureToken()
        val owner=myChannelProfile() ?: throw IllegalStateException("Select your channel first.")
        require(friendChannelId.isNotBlank() && friendChannelId!=owner.id) { "Choose a different channel." }
        if(enabled) {
            request("POST","/rest/v1/genzvid_close_friends",
                JSONObject().put("owner_channel_id",owner.id).put("friend_channel_id",friendChannelId),
                true,"return=minimal")
        } else {
            request("DELETE","/rest/v1/genzvid_close_friends?owner_channel_id=eq.${Uri.encode(owner.id)}&friend_channel_id=eq.${Uri.encode(friendChannelId)}")
        }
    }

    suspend fun creatorUniqueViewerMetrics():List<ViewerMetric> {
        ensureToken()
        val channel=myChannelProfile() ?: throw IllegalStateException("Select a channel before opening analytics.")
        val content=channelFeed(channel.id,"home")
            .filter { it.kind.lowercase() in setOf("video","short","audio") }
            .take(80)
        val engagementRows=runCatching {
            genQuery("engagement_sessions",JSONArray()
                .put(JSONObject().put("kind","where").put("field","channel_id").put("op","==").put("value",channel.id))
                .put(JSONObject().put("kind","limit").put("value",1000)))
        }.getOrDefault(JSONArray())
        val viewersByContent=mutableMapOf<String,MutableSet<String>>()
        val countriesByContent=mutableMapOf<String,MutableMap<String,Int>>()
        val regionsByContent=mutableMapOf<String,MutableMap<String,Int>>()
        val continentsByContent=mutableMapOf<String,MutableMap<String,Int>>()
        for(index in 0 until engagementRows.length()) {
            val data=engagementRows.optJSONObject(index)?.optJSONObject("data") ?: continue
            val contentId=data.optString("content_id")
            val viewerId=data.optString("uid")
            if(contentId.isBlank() || viewerId.isBlank()) continue
            viewersByContent.getOrPut(contentId) { mutableSetOf() }.add(viewerId)
            val country=data.optString("country").uppercase().takeIf { it.matches(Regex("^[A-Z]{2}$")) }
            if(country!=null) {
                val counts=countriesByContent.getOrPut(contentId) { mutableMapOf() }
                counts[country]=(counts[country] ?: 0)+1
            }
            val region=data.optString("region").trim().takeIf { it.isNotBlank() && it.length<=80 && !it.equals("unknown",true) }
            if(region!=null) {
                val counts=regionsByContent.getOrPut(contentId) { mutableMapOf() }
                counts[region]=(counts[region] ?: 0)+1
            }
            val continent=data.optString("continent").trim().takeIf { it.isNotBlank() && it.length<=10 && !it.equals("unknown",true) }
            if(continent!=null) {
                val counts=continentsByContent.getOrPut(contentId) { mutableMapOf() }
                counts[continent]=(counts[continent] ?: 0)+1
            }
        }
        return content.map { post ->
            val views=runCatching {
                genQuery("content/${post.id}/views",JSONArray().put(JSONObject().put("kind","limit").put("value",1000)))
            }.getOrDefault(JSONArray())
            val viewIds=mutableSetOf<String>()
            for(index in 0 until views.length()) {
                val row=views.optJSONObject(index) ?: continue
                val data=row.optJSONObject("data") ?: continue
                if(data.optBoolean("counted",true)) {
                    val id=row.optString("path").substringAfterLast("/")
                    if(id.isNotBlank()) viewIds.add(id)
                }
            }
            val totals=runCatching {
                genQuery("content/${post.id}/watch_totals",JSONArray().put(JSONObject().put("kind","limit").put("value",1)))
            }.getOrDefault(JSONArray())
            val total=totals.optJSONObject(0)?.optJSONObject("data") ?: JSONObject()
            val audience=viewersByContent[post.id]?.size?.takeIf { it>0 } ?: viewIds.size
            val countries=countriesByContent[post.id].orEmpty().entries
                .sortedByDescending { it.value }.take(5).map { it.key to it.value }
            val regions=regionsByContent[post.id].orEmpty().entries.sortedByDescending { it.value }.take(5).map { it.key to it.value }
            val continents=continentsByContent[post.id].orEmpty().entries.sortedByDescending { it.value }.take(5).map { it.key to it.value }
            ViewerMetric(post,audience,total.optLong("plays"),total.optLong("seconds"),countries,regions,continents)
        }.sortedByDescending { it.uniqueViewers }
    }

    suspend fun accountLifecycleStatus():JSONObject {
        ensureToken()
        val uid=userId ?: throw IllegalStateException("Sign in to manage account status.")
        val raw=request("GET","/rest/v1/genzvid_account_lifecycle?select=status,requested_at,scheduled_deletion_at,updated_at&user_id=eq.${Uri.encode(uid)}&limit=1")
        return JSONArray(raw).optJSONObject(0) ?: JSONObject().put("status","active")
    }
    suspend fun accountLifecycleAction(action:String,confirmation:String=""):JSONObject {
        ensureToken()
        require(action in setOf("deactivate","reactivate","request_deletion","cancel_deletion")) { "Unsupported account action." }
        val payload=JSONObject().put("action",action)
        if(confirmation.isNotBlank()) payload.put("confirmation",confirmation)
        return JSONObject(request("POST","/functions/v1/genzvid-account-lifecycle",payload,true))
    }
    suspend fun revokeOtherSessions() { ensureToken(); request("POST","/auth/v1/logout?scope=others",null,true) }
    suspend fun signOut() { request("POST","/auth/v1/logout?scope=local",null,true); clear() }
    private fun clear() { access=null;refresh=null;expires=0;prefs.edit().remove("access").remove("refresh").remove("expires").remove("user_id").remove("email").remove("pkce_verifier").apply() }
}

class MainActivity : ComponentActivity() {
    private lateinit var store: SupabaseStore
    var playerForPip: ExoPlayer? = null
    fun enterPlayerPip() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && playerForPip != null) {
            val params=PictureInPictureParams.Builder().setAspectRatio(Rational(16,9)).build()
            enterPictureInPictureMode(params)
        }
    }
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val enabled=getSharedPreferences("genzvid_settings", MODE_PRIVATE).getBoolean("pip", true)
        if (enabled) enterPlayerPip()
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store=SupabaseStore(this)
        createGenZVidNotificationChannels(this)
        window.statusBarColor=android.graphics.Color.rgb(9,11,18)
        window.navigationBarColor=android.graphics.Color.rgb(9,11,18)
        setContent { GenzVidApp(store, intent?.data) }
    }
    override fun onNewIntent(intent:Intent) {
        super.onNewIntent(intent); setIntent(intent)
        // The composable observes the updated activity intent and completes PKCE exchange.
        setContent { GenzVidApp(store, intent.data) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GenzVidApp(store:SupabaseStore, callback:Uri?) {
    val context= LocalContext.current
    val scope= rememberCoroutineScope()
    val systemDensity=LocalDensity.current
    val settingsPrefs=remember(context) { context.getSharedPreferences("genzvid_settings",android.content.Context.MODE_PRIVATE) }
    var textSize by remember { mutableStateOf(settingsPrefs.getString("text_size","Default") ?: "Default") }
    var accessibilityOptions by remember {
        mutableStateOf(NativeAccessibilityOptions(
            highContrast=settingsPrefs.getBoolean("high_contrast",false),
            reduceMotion=settingsPrefs.getBoolean("reduce_motion",false),
            underlineLinks=settingsPrefs.getBoolean("underline_links",true),
            screenReaderAnnouncements=settingsPrefs.getBoolean("screen_reader_announcements",true)
        ))
    }
    val accessibleFontScale=when(textSize) { "Large" -> 1.15f; "Extra large" -> 1.30f; else -> systemDensity.fontScale }
    var page by remember { mutableStateOf("Home") }
    var section by remember { mutableStateOf("For you") }
    var channelMode by remember { mutableStateOf("home") }
    var channelProfile by remember { mutableStateOf<ChannelProfile?>(null) }
    var channelPosts by remember { mutableStateOf<List<PostItem>>(emptyList()) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var loggedIn by remember { mutableStateOf(store.signedIn) }
    var posts by remember { mutableStateOf<List<PostItem>>(emptyList()) }
    var chats by remember { mutableStateOf<List<ThreadItem>>(emptyList()) }
    var selectedChat by remember { mutableStateOf<ThreadItem?>(null) }
    var selectedPost by remember { mutableStateOf<PostItem?>(null) }
    var messages by remember { mutableStateOf<List<ChatMessage>>(emptyList()) }
    var draft by remember { mutableStateOf("") }
    var otherTyping by remember { mutableStateOf(false) }
    var cameraDenied by remember { mutableStateOf(false) }
    var pendingCameraAction by remember { mutableStateOf("camera") }
    var pendingLiveRoomId by remember { mutableStateOf("") }
    var pendingRoomType by remember { mutableStateOf("live") }
    var pendingInviteToken by remember { mutableStateOf("") }
    var showMenu by remember { mutableStateOf(false) }
    var notificationsEnabled by remember { mutableStateOf(true) }
    var darkThemeEnabled by remember { mutableStateOf(true) }
    var privacyMode by remember { mutableStateOf("Everyone") }
    var settingsDetail by remember { mutableStateOf("") }
    var notices by remember { mutableStateOf<List<NoticeItem>>(emptyList()) }

    LaunchedEffect(page,selectedChat?.id) {
        val threadId=selectedChat?.id
        if(page=="Inbox" && threadId!=null) {
            while(true) {
                otherTyping=runCatching { store.otherParticipantTyping(threadId) }.getOrDefault(false)
                kotlinx.coroutines.delay(1800)
            }
        } else otherTyping=false
    }

    val cameraLauncher= rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if(granted) page="Camera" else { cameraDenied=true; status="Camera permission is needed to record videos or take photos. You can enable it in Android Settings." }
    }
    val videoLauncher= rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { }
    val uploadLauncher= rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri -> if(uri!=null) status="Selected file: $uri" }
    val notificationPermissionLauncher=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> status=if(granted) "Android notifications allowed" else "Notification permission was not granted" }
    val micLauncher= rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if(granted) {
            when(pendingCameraAction) {
                "Video" -> { page="Camera"; videoLauncher.launch(Intent(MediaStore.ACTION_VIDEO_CAPTURE)) }
                "Shorts" -> { page="Camera"; videoLauncher.launch(Intent(MediaStore.ACTION_VIDEO_CAPTURE)) }
                else -> page="Live"
            }
        } else status="Microphone permission is required only for recording or live audio. Camera access remains available."
    }

    LaunchedEffect(callback) {
        if(callback!=null) {
            when {
                callback.scheme=="genzvid" && callback.host=="live" -> {
                    pendingLiveRoomId=callback.lastPathSegment.orEmpty()
                    pendingRoomType="live"
                    page="Live"
                }
                callback.scheme=="genzvid" && callback.host=="room" -> {
                    pendingLiveRoomId=callback.lastPathSegment.orEmpty()
                    pendingRoomType="group"
                    page="Live"
                }
                callback.scheme=="genzvid" && callback.host=="invite" -> {
                    pendingInviteToken=callback.lastPathSegment.orEmpty()
                    page="Group invite links"
                }
                callback.scheme=="genzvid" && callback.host=="login-callback" -> try {
                    store.handleDeepLink(callback); loggedIn=store.signedIn; status="Signed in successfully"; page="Home"
                } catch(e:Exception){ status=e.message ?: "Login could not be completed" }
            }
        }
    }
    val realtimeRefreshJob=remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    DisposableEffect(loggedIn,store) {
        val realtime=if(loggedIn) RealtimeSyncClient(store,
            onChange={ collection,path,event ->
                realtimeRefreshJob.value?.cancel()
                realtimeRefreshJob.value=scope.launch {
                    delay(350)
                    try {
                        when {
                            (collection=="content" || collection=="catalog") && (page=="Home" || page=="Search") ->
                                posts=store.feed(if(page=="Search") "For you" else section)
                            collection.startsWith("chats/") && page=="Inbox" && selectedChat!=null ->
                                messages=store.messages(selectedChat!!.id)
                            collection=="channels" && page=="Channel" && channelProfile!=null ->
                                channelPosts=store.channelFeed(channelProfile!!.id,channelMode)
                        }
                    } catch(e:Exception) { status="Live sync refresh failed: "+(e.message ?: "unknown error") }
                }
            },
            onStatus={ value -> status=value }
        ) else null
        realtime?.start()
        onDispose {
            realtime?.stop()
            realtimeRefreshJob.value?.cancel()
        }
    }

    LaunchedEffect(loggedIn) {
        if(loggedIn) {
            while(true) {
                runCatching { store.syncQueuedTextPosts() }
                delay(60_000)
            }
        }
    }

    LaunchedEffect(loggedIn,section,page,channelMode) {
        if(loggedIn && (page=="Home" || page=="Search")) try { posts=store.feed(if(page=="Search") "For you" else section); if(store.offlineFeedUsed) status="Offline mode · showing saved public posts" } catch(e:Exception){ status=e.message ?: "Feed could not load" }
        if(loggedIn && page=="Inbox") try { chats=store.threads() } catch(e:Exception){ status=e.message ?: "Inbox could not load" }
        if(loggedIn && page=="Notifications") try { notices=store.subscriptionUpdates() } catch(e:Exception) { status=e.message ?: "Notifications could not load" }
        if(loggedIn && page=="Channel") try {
            channelProfile=store.myChannelProfile()
            channelPosts=channelProfile?.let { store.channelFeed(it.id,channelMode) } ?: emptyList()
        } catch(e:Exception){ status=e.message ?: "Channel could not load" }
    }
    LaunchedEffect(selectedChat?.id) {
        selectedChat?.let { try { messages=store.messages(it.id) } catch(e:Exception){ status=e.message ?: "Messages could not load" } }
    }

    CompositionLocalProvider(
        LocalDensity provides Density(systemDensity.density,accessibleFontScale),
        LocalAccessibilityOptions provides accessibilityOptions
    ) {
    val appColors=if(accessibilityOptions.highContrast)
        darkColorScheme(background=Color.Black,surface=Color.Black,primary=Color.Yellow,onPrimary=Color.Black,
            secondary=Color.Yellow,onSecondary=Color.Black,onSurface=Color.White,onBackground=Color.White,outline=Color.White)
    else darkColorScheme(background=Ink,surface=Panel,primary=Accent,onSurface=Color.White,onBackground=Color.White)
    MaterialTheme(colorScheme=appColors) {
        Scaffold(containerColor=Ink,
            topBar={ TopAppBar(title={Row(verticalAlignment=Alignment.CenterVertically){
                Box(Modifier.size(30.dp).background(Accent,RoundedCornerShape(9.dp)),Alignment.Center){ Icon(Icons.Filled.PlayArrow,null,tint=Color.White) }
                Spacer(Modifier.width(8.dp)); Text("GEN Z",fontWeight=FontWeight.Black); Text(" VID",color=Accent,fontWeight=FontWeight.Black)
            }},actions={
                TextButton(onClick={page="Home"},modifier=Modifier.semantics { contentDescription="Skip navigation and go to main content" }) { Text("Skip",color=Muted) }
                TextButton(onClick={page="Hub"}) { Text("Apps",color=Muted) }
                if(loggedIn) TextButton(onClick={page="Channel"}) { Text("Channel",color=Muted) }
                TextButton(onClick={page="Features"}) { Text("All 929",color=Accent) }
                if(loggedIn) TextButton(onClick={ scope.launch { try{store.signOut();loggedIn=false;status="Signed out"}catch(e:Exception){status=e.message.orEmpty()} } }) { Text("Sign out",color=Muted) }
            },colors=TopAppBarDefaults.topAppBarColors(containerColor=Ink,titleContentColor=Color.White)) },
            bottomBar={ NavigationBar(containerColor=Color(0xFF10141D)) {
                listOf("Home","Shorts","+","Inbox","You").forEach { tab ->
                    val icon=when(tab){"Home"->Icons.Filled.Home;"Shorts"->Icons.Filled.Bolt;"+"->Icons.Filled.AddCircle;"Inbox"->Icons.Filled.ChatBubbleOutline;else->Icons.Filled.AccountCircle}
                    NavigationBarItem(selected=page==tab,onClick={
                        if(tab=="+") { page="Resumable upload" }
                        else page=tab
                    },icon={Icon(icon,contentDescription=tab)},label={Text(tab,fontSize=10.sp)},
                        colors=NavigationBarItemDefaults.colors(selectedIconColor=Accent,indicatorColor=Color(0xFF38202B),selectedTextColor=Color.White,unselectedTextColor=Muted))
                }
            } }
        ) { padding ->
            when {
                page=="Features" -> FeatureCatalogScreen({page="Home"},Modifier.padding(padding))
                page=="Hub" -> AppHubScreen({ destination ->
                    when(destination) {
                        "Upload" -> { page="Resumable upload" }
                        "Notification settings" -> { settingsDetail="Notifications"; page="SettingsDetail" }
                        "Terms of Service" -> { settingsDetail="legal:terms-of-service"; page="SettingsDetail" }
                        "Privacy Policy" -> { settingsDetail="legal:privacy-policy"; page="SettingsDetail" }
                        "Community Guidelines" -> { settingsDetail="legal:community-guidelines"; page="SettingsDetail" }
                        "Copyright Policy" -> { settingsDetail="legal:copyright-policy"; page="SettingsDetail" }
                        "About" -> { settingsDetail="legal:about"; page="SettingsDetail" }
                        "How to use" -> { settingsDetail="legal:how-to-use"; page="SettingsDetail" }
                        else -> page=destination
                    }
                },Modifier.padding(padding))
                page=="API connections" -> ApiConnectionsScreen(Modifier.padding(padding))
                page=="Search" -> SearchScreen(posts,{ post -> selectedPost=post; page="Player" },Modifier.padding(padding))
                page=="Downloads" -> DownloadsScreen(Modifier.padding(padding))
                page=="Saved" -> SavedPostsScreen({ post -> selectedPost=post; page="Player" },Modifier.padding(padding))
                page=="Video editor" -> VideoEditorScreen(Modifier.padding(padding))
                page=="Creator toolkit" -> CreatorToolkitScreen(Modifier.padding(padding))
                page=="Resumable upload" -> ResumableUploadScreen(store,Modifier.padding(padding))
                page=="Moderation" -> ModerationScreen(store,Modifier.padding(padding))
                page=="Group invite links" -> GroupInviteLinksScreen(store,Modifier.padding(padding),pendingInviteToken)
                page=="Accessibility" -> AccessibilitySettingsScreen(
                    textSize=textSize,
                    onTextSize={value->textSize=value;settingsPrefs.edit().putString("text_size",value).apply()},
                    options=accessibilityOptions,
                    onOptions={value->
                        accessibilityOptions=value
                        settingsPrefs.edit().putBoolean("high_contrast",value.highContrast)
                            .putBoolean("reduce_motion",value.reduceMotion)
                            .putBoolean("underline_links",value.underlineLinks)
                            .putBoolean("screen_reader_announcements",value.screenReaderAnnouncements).apply()
                    },
                    onSkipToContent={page="Home"},
                    modifier=Modifier.padding(padding)
                )
                page=="Create community post" -> CreateCommunityPostScreen(store,Modifier.padding(padding))
                page=="Creator assistant" -> CreatorAssistantScreen(Modifier.padding(padding))
                page=="Support" -> SupportCenterScreen(store,{ page="Hub" },Modifier.padding(padding))
                page=="Notifications" -> NotificationsScreen(
                    notices,status,{ page="Hub" },
                    { scope.launch { try { notices=store.subscriptionUpdates(); status="Notifications refreshed" } catch(e:Exception) { status=e.message ?: "Notifications could not refresh" } } },
                    Modifier.padding(padding)
                )
                page=="Channel" -> ChannelScreen(channelProfile,channelMode,{ channelMode=it },channelPosts,status,
                    { post -> selectedPost=post; page="Player" },{ page="Home" },Modifier.padding(padding))
                page=="Home" -> HomeScreen(loggedIn,email,{email=it},password,{password=it},status,busy,
                    { busy=true; status=""; scope.launch { try{store.passwordLogin(email,password);loggedIn=true;status="Welcome back"}catch(e:Exception){status=e.message ?: "Sign in failed"};busy=false } },
                    { try{store.googleLogin()}catch(e:Exception){status=e.message.orEmpty()} },
                    section,{section=it},posts,{ post -> selectedPost=post; page="Player" },{ status="This item has no playable video URL yet." },
                    { user,mail,pass -> busy=true; scope.launch { try { val result=store.registerWithEmail(mail,pass,user); status=if(result.optString("access_token").isNotBlank()) "Account created and signed in." else "Account created. Check your email for the verification code."; loggedIn=store.signedIn } catch(e:Exception) { status=e.message ?: "Account registration failed" }; busy=false } },
                    { mail,code -> busy=true; scope.launch { try { store.verifyEmailOtp(mail,code); loggedIn=store.signedIn; status="Email verified. Welcome to GEN Z VID." } catch(e:Exception) { status=e.message ?: "Email verification failed" }; busy=false } },
                    { mail -> busy=true; scope.launch { try { store.resendEmailOtp(mail); status="A new verification code has been sent." } catch(e:Exception) { status=e.message ?: "Could not resend verification code" }; busy=false } },
                    { mail -> busy=true; scope.launch { try { store.sendPasswordRecovery(mail); status="If this email is registered, a password recovery link has been sent." } catch(e:Exception) { status=e.message ?: "Could not send recovery email" }; busy=false } },
                    Modifier.padding(padding))
                page=="Player" && selectedPost!=null -> VideoPlayerScreen(selectedPost!!,{ selectedPost=null; page="Home" },Modifier.padding(padding))
                page=="Inbox" && selectedChat!=null -> ChatScreen(selectedChat!!,messages,draft,{draft=it},status,
                    { val txt=draft.trim(); if(txt.isNotEmpty()) scope.launch { try{store.sendMessage(selectedChat!!.id,txt);store.updateTyping(selectedChat!!.id,false);draft="";messages=store.messages(selectedChat!!.id)}catch(e:Exception){status=e.message.orEmpty()} } },
                    { selectedChat=null;page="Inbox" },
                    otherTyping,
                    { value -> val threadId=selectedChat!!.id; scope.launch { kotlinx.coroutines.delay(350); runCatching { store.updateTyping(threadId,value.isNotBlank()) } } },
                    Modifier.padding(padding))
                page=="Inbox" -> InboxScreen(chats,status,{ selectedChat=it },Modifier.padding(padding))
                page=="Camera" -> CameraScreen(cameraDenied,status,
                    { pendingCameraAction="Video"; micLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                    { pendingCameraAction="Shorts"; micLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                    { pendingCameraAction="Live"; micLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                    { uploadLauncher.launch("*/*") },Modifier.padding(padding))
                page=="Shorts" -> FeatureScreen("Shorts","Short-form video feed from GEN Z VID",Modifier.padding(padding))
                page=="You" -> YouScreen(store.email ?: "",loggedIn,{page="Settings"},{ scope.launch { try { store.signOut(); loggedIn=false; page="Home"; status="Signed out" } catch(e:Exception) { status="Could not sign out. Please try again." } } },Modifier.padding(padding))
                page=="Settings" || page=="SettingsDetail" -> SettingsCenterScreen(
                    detail=if(page=="Settings") "" else settingsDetail,
                    onOpenDetail={ settingsDetail=it; page="SettingsDetail" },
                    onBack={
                        if(page=="SettingsDetail") { settingsDetail=""; page="Settings" }
                        else page="You"
                    },
                    onSignOut={ scope.launch {
                        try { store.signOut(); loggedIn=false; settingsDetail=""; page="Home"; status="Signed out" }
                        catch(e:Exception) { status="Could not sign out. Please try again." }
                    } },
                    onRequestNotificationPermission={
                        if(Build.VERSION.SDK_INT>=33) notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        else status="Android notifications are available on this device."
                    },
                    store=store,
                    modifier=Modifier.padding(padding)
                )
                page=="Analytics" -> CreatorAnalyticsScreen(store,Modifier.padding(padding))
                page=="Close friends" -> CloseFriendsScreen(store,Modifier.padding(padding))
                page=="Playlist privacy" -> PlaylistPrivacyScreen(store,Modifier.padding(padding))
                page=="Service status" -> ServiceStatusScreen(Modifier.padding(padding))
                page=="Account lifecycle" -> AccountLifecycleScreen(store,Modifier.padding(padding))
                page=="Account switcher" -> AccountSwitcherScreen(store,{ channel ->
                    channelProfile=channel
                    scope.launch {
                        try { channelPosts=store.channelFeed(channel.id,"home"); chats=store.threads(); status="Switched to ${channel.name}" }
                        catch(e:Exception) { status=e.message ?: "Channel switched, but data refresh failed" }
                    }
                    page="Home"
                },{ accountEmail ->
                    email=accountEmail
                    loggedIn=true
                    selectedChat=null
                    scope.launch {
                        try {
                            channelProfile=store.myChannelProfile()
                            channelPosts=channelProfile?.let { store.channelFeed(it.id,"home") }.orEmpty()
                            chats=store.threads()
                            status="Signed in as ${accountEmail}"
                        } catch(e:Exception) { status=e.message ?: "Account switched, data refresh failed" }
                    }
                    page="Home"
                },Modifier.padding(padding))
                page=="Live" -> CallLiveStudioScreen(store,Modifier.padding(padding),pendingLiveRoomId,pendingRoomType)
                else -> FeatureScreen(page,"Native GEN Z VID screen",Modifier.padding(padding))
            }
        }
    }
    }
}

@Composable
private fun HomeScreen(logged:Boolean,email:String,onEmail:(String)->Unit,password:String,onPassword:(String)->Unit,status:String,busy:Boolean,onLogin:()->Unit,onGoogle:()->Unit,
                       section:String,onSection:(String)->Unit,posts:List<PostItem>,onOpenPost:(PostItem)->Unit,onUnavailable:()->Unit,
                       onRegister:(String,String,String)->Unit,onVerifyOtp:(String,String)->Unit,onResendOtp:(String)->Unit,onRecover:(String)->Unit,
                       modifier:Modifier=Modifier) {
    var registerMode by remember { mutableStateOf(false) }
    var username by remember { mutableStateOf("") }
    var emailOtp by remember { mutableStateOf("") }
    LazyColumn(modifier.fillMaxSize(),contentPadding=PaddingValues(16.dp),verticalArrangement=Arrangement.spacedBy(14.dp)) {
        item { Text("Your world. Your stage.",fontSize=25.sp,fontWeight=FontWeight.Black); Text("Watch, create and connect.",color=Muted) }
        if(!logged) item {
            Surface(color=Panel,shape=RoundedCornerShape(20.dp)) {
                Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(9.dp)) {
                    Text("Sign in to GEN Z VID",fontSize=19.sp,fontWeight=FontWeight.Bold)
                    OutlinedTextField(email,onEmail,label={Text("Email")},singleLine=true,modifier=Modifier.fillMaxWidth())
                    OutlinedTextField(password,onPassword,label={Text("Password")},singleLine=true,modifier=Modifier.fillMaxWidth())
                    if(registerMode) {
                        OutlinedTextField(username,{username=it},label={Text("Username")},singleLine=true,modifier=Modifier.fillMaxWidth())
                        Button(onClick={onRegister(username,email,password)},enabled=!busy && email.isNotBlank() && password.length>=8 && username.length>=3,modifier=Modifier.fillMaxWidth()) { Text(if(busy) "Creating account…" else "Create account") }
                        OutlinedTextField(emailOtp,{emailOtp=it.filter(Char::isDigit).take(8)},label={Text("Email verification code")},singleLine=true,modifier=Modifier.fillMaxWidth())
                        Button(onClick={onVerifyOtp(email,emailOtp)},enabled=!busy && email.isNotBlank() && emailOtp.length>=6,modifier=Modifier.fillMaxWidth()) { Text("Verify email code") }
                        TextButton(onClick={onResendOtp(email)},enabled=!busy && email.contains("@")) { Text("Resend verification code",color=Accent) }
                        TextButton(onClick={registerMode=false}) { Text("Back to sign in",color=Muted) }
                    } else {
                        Button(onClick=onLogin,enabled=!busy && email.isNotBlank() && password.isNotBlank(),modifier=Modifier.fillMaxWidth()) { Text(if(busy)"Signing in…" else "Sign in") }
                        TextButton(onClick={onRecover(email)},enabled=!busy && email.contains("@")) { Text("Forgot password? Send recovery email",color=Accent) }
                        OutlinedButton(onClick={registerMode=true},modifier=Modifier.fillMaxWidth()) { Text("Create a new account") }
                    }
                    OutlinedButton(onClick=onGoogle,modifier=Modifier.fillMaxWidth()) { Icon(Icons.Filled.AccountCircle,null); Spacer(Modifier.width(8.dp)); Text("Continue with Google") }
                    Text("Use the same account you use on the GEN Z VID website.",color=Muted,fontSize=12.sp)
                }
            }
        }
        if(status.isNotBlank()) item { Text(status,modifier=accessibilityLiveRegionModifier(),color=Color(0xFFFFB7C5),fontSize=12.sp) }
        item {
            val filters=listOf("For you","Status","Videos","Shorts","Audio","Images","Community","Text","Playlists","Podcasts","Shows","Courses","Members only","Broadcast series","Other","Music","Entertainment","Education","News","Gaming","Sports","Technology","Travel","Lifestyle","Comedy","Film","Science","How-to","People & blogs")
            LazyRow(horizontalArrangement=Arrangement.spacedBy(7.dp)) {
                items(filters) { tab ->
                    FilterChip(selected=section==tab,onClick={onSection(tab)},label={Text(tab,fontSize=11.sp)})
                }
            }
        }
        if(posts.isEmpty()) item { EmptyCard(if(logged)"No posts available yet" else "Explore GEN Z VID","Sign in to load your personalised feed. Public posts appear here when available.") }
        items(posts) { p ->
            Surface(color=Panel,shape=RoundedCornerShape(18.dp),modifier=Modifier.fillMaxWidth().clickable { if(p.mediaUrl.isNotBlank()) onOpenPost(p) else onUnavailable() }) {
                Column(Modifier.padding(15.dp),verticalArrangement=Arrangement.spacedBy(7.dp)) {
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Box(Modifier.size(34.dp).background(Accent,CircleShape),Alignment.Center){ Text(p.author.take(1).uppercase(),fontWeight=FontWeight.Bold) }
                        Spacer(Modifier.width(9.dp)); Text(p.author,fontWeight=FontWeight.Bold)
                        Spacer(Modifier.weight(1f)); Text(p.kind,color=Muted,fontSize=11.sp)
                    }
                    if(p.thumbnailUrl.isNotBlank()) {
                        Box(Modifier.fillMaxWidth().height(205.dp)) {
                            AsyncImage(model=p.thumbnailUrl,contentDescription=p.title,contentScale=ContentScale.Crop,modifier=Modifier.fillMaxSize())
                            if(p.durationSeconds>0) Surface(color=Color(0xCC000000),shape=RoundedCornerShape(5.dp),modifier=Modifier.align(Alignment.BottomEnd).padding(8.dp)) {
                                Text(formatDuration(p.durationSeconds),color=Color.White,fontSize=11.sp,modifier=Modifier.padding(horizontal=6.dp,vertical=3.dp))
                            }
                        }
                    }
                    if(p.title.isNotBlank()) Text(p.title,fontSize=17.sp,fontWeight=FontWeight.Bold)
                    if(p.body.isNotBlank() && p.body!=p.title) PostRichText(p.body,color=Muted,fontSize=13.sp)
                }
            }
        }
    }
}

private fun formatDuration(seconds:Long):String {
    val total=seconds.coerceAtLeast(0L)
    return String.format("%d:%02d",total/60,total%60)
}

@Composable
private fun VideoPlayerScreen(post:PostItem,onBack:()->Unit,modifier:Modifier=Modifier) {
    val context=LocalContext.current
    val activity=context as? MainActivity
    var playbackSpeed by remember(post.id) { mutableStateOf(1f) }
    var downloadStatus by remember(post.id) { mutableStateOf("") }
    val mediaType=post.mediaType.lowercase().ifBlank { post.kind.lowercase() }
    val isImage=mediaType=="image" || mediaType=="photo" || post.kind.equals("image",true)
    val player=remember(post.mediaUrl,isImage) {
        if(isImage || post.mediaUrl.isBlank()) null else ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(post.mediaUrl))
            prepare()
            playWhenReady=true
        }
    }
    DisposableEffect(player) {
        activity?.playerForPip=player
        onDispose { activity?.let { if(it.playerForPip===player) it.playerForPip=null }; player?.release() }
    }
    Column(modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().background(Panel),verticalAlignment=Alignment.CenterVertically) {
            IconButton(onClick=onBack) { Icon(Icons.Filled.ArrowBack,null) }
            Text(if(isImage) "Photo viewer" else if(mediaType=="audio" || post.kind.equals("audio",true)) "Audio player" else "GEN Z VID",fontWeight=FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            if(player!=null && Build.VERSION.SDK_INT>=Build.VERSION_CODES.O) {
                TextButton(onClick={ activity?.enterPlayerPip() }) { Text("PiP",color=Accent,fontWeight=FontWeight.Bold) }
            }
        }
        if(isImage) {
            AsyncImage(model=post.mediaUrl,contentDescription=post.title,contentScale=ContentScale.Fit,
                modifier=Modifier.fillMaxWidth().weight(1f).background(Color.Black))
        } else if(player!=null) {
            AndroidView(factory={ ctx -> PlayerView(ctx).apply { this.player=player; useController=true; controllerAutoShow=true } },
                update={ it.player=player },modifier=Modifier.fillMaxWidth().aspectRatio(16f/9f))
            if(mediaType=="audio" || post.kind.equals("audio",true)) {
                Text("Audio playback · Use the player controls for pause, seek and volume.",color=Muted,fontSize=12.sp,modifier=Modifier.padding(16.dp))
            }
        } else {
            EmptyCard("Media unavailable","This post does not contain a playable media URL.")
        }
        Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Text(post.title,fontSize=20.sp,fontWeight=FontWeight.Bold,color=Color.White)
            Row(verticalAlignment=Alignment.CenterVertically) {
                if(post.avatar.isNotBlank()) AsyncImage(model=post.avatar,contentDescription=post.author,modifier=Modifier.size(42.dp).background(Panel,CircleShape),contentScale=ContentScale.Crop)
                else Box(Modifier.size(42.dp).background(Accent,CircleShape),Alignment.Center) { Text(post.author.take(1),fontWeight=FontWeight.Bold) }
                Spacer(Modifier.width(10.dp))
                Column { Text(post.author,fontWeight=FontWeight.Bold,color=Color.White); Text("GEN Z VID channel",color=Muted,fontSize=11.sp) }
            }
            if(post.body.isNotBlank() && post.body!=post.title) PostRichText(post.body,color=Muted)
            Text("Playback speed",color=Muted,fontSize=12.sp,fontWeight=FontWeight.Bold)
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                listOf(0.5f,0.75f,1f,1.25f,1.5f,2f).forEach { speed ->
                    FilterChip(selected=playbackSpeed==speed,onClick={
                        playbackSpeed=speed
                        player?.setPlaybackSpeed(speed)
                    },label={ Text(if(speed==1f) "1×" else "${speed}×",fontSize=10.sp) })
                }
            }
            EmailShareButton(post.title,post.body,post.mediaUrl)
            OutlinedButton(onClick={
                val shareText=listOf(post.title,post.body,post.mediaUrl).filter { it.isNotBlank() }.joinToString("\n\n")
                val send=Intent(Intent.ACTION_SEND).apply { type="text/plain"; putExtra(Intent.EXTRA_SUBJECT,post.title); putExtra(Intent.EXTRA_TEXT,shareText) }
                context.startActivity(Intent.createChooser(send,"Share with"))
            },modifier=Modifier.fillMaxWidth()) { Icon(Icons.Filled.Share,null); Spacer(Modifier.width(5.dp)); Text("Share") }
            OutlinedButton(onClick={
                try {
                    val downloadId=queueGenZVidDownload(context,post.mediaUrl,post.title)
                    downloadStatus="Download queued · ID $downloadId"
                } catch(error:Exception) {
                    downloadStatus=error.message ?: "Download could not start"
                }
            },enabled=post.mediaUrl.startsWith("https://"),modifier=Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.Download,null); Spacer(Modifier.width(7.dp)); Text("Download to device")
            }
            if(downloadStatus.isNotBlank()) Text(downloadStatus,color=Muted,fontSize=11.sp)
            SavePostButton(post,Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun InboxScreen(chats:List<ThreadItem>,status:String,onOpen:(ThreadItem)->Unit,modifier:Modifier=Modifier) {
    Column(modifier.fillMaxSize()) {
        Column(Modifier.padding(horizontal=18.dp,vertical=12.dp)) {
            Text("Chats",fontSize=27.sp,fontWeight=FontWeight.Black)
            Text("Your messages",color=Muted)
            if(status.isNotBlank()) Text(status,modifier=accessibilityLiveRegionModifier(),color=Color(0xFFFFB7C5),fontSize=11.sp)
        }
        if(chats.isEmpty()) EmptyCard("No conversations yet","Your GEN Z VID chats will appear here when you start or receive a message.")
        LazyColumn(contentPadding=PaddingValues(horizontal=12.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) {
            items(chats) { chat ->
                Row(Modifier.fillMaxWidth().clickable{onOpen(chat)}.padding(10.dp),verticalAlignment=Alignment.CenterVertically) {
                    if(chat.avatar.isNotBlank()) AsyncImage(model=chat.avatar,contentDescription=chat.title,modifier=Modifier.size(52.dp).background(Color(0xFF303849),CircleShape),contentScale=ContentScale.Crop) else Box(Modifier.size(52.dp).background(Color(0xFF303849),CircleShape),Alignment.Center){ Icon(Icons.Filled.Person,null,tint=Color.White,modifier=Modifier.size(27.dp)) }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                        Text(chat.title,fontWeight=FontWeight.Bold)
                        Text(chat.preview,color=Muted,maxLines=1,fontSize=13.sp)
                    }
                    Text(chat.time.takeLast(5),color=Muted,fontSize=10.sp)
                }
                HorizontalDivider(color=Panel)
            }
        }
    }
}

@Composable
private fun ChatScreen(chat:ThreadItem,messages:List<ChatMessage>,draft:String,onDraft:(String)->Unit,status:String,onSend:()->Unit,onBack:()->Unit,typing:Boolean,onTyping:(String)->Unit,modifier:Modifier=Modifier) {
    Column(modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().background(Panel).padding(12.dp),verticalAlignment=Alignment.CenterVertically) {
            IconButton(onClick=onBack){Icon(Icons.Filled.ArrowBack,null)}
            Column { Text(chat.title,fontWeight=FontWeight.Bold); Text(if(typing) "typing…" else "GEN Z VID chat",color=if(typing) Accent else Muted,fontSize=11.sp) }
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(),contentPadding=PaddingValues(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            items(messages) { m ->
                Row(Modifier.fillMaxWidth(),horizontalArrangement=if(m.sender==chat.myChannelId) Arrangement.End else Arrangement.Start) {
                    Surface(color=Panel,shape=RoundedCornerShape(16.dp)) { Column(Modifier.padding(11.dp)) {
                        Text(m.text,color=Color.White); Text(m.time,color=Muted,fontSize=9.sp)
                    } }
                }
            }
        }
        if(typing) Text("${chat.title} is typing…",color=Accent,fontSize=11.sp,modifier=Modifier.padding(horizontal=14.dp,vertical=3.dp))
        if(status.isNotBlank()) Text(status,color=Color(0xFFFFB7C5),fontSize=10.sp,modifier=Modifier.padding(horizontal=12.dp).then(accessibilityLiveRegionModifier()))
        Row(Modifier.fillMaxWidth().background(Panel).padding(8.dp),verticalAlignment=Alignment.CenterVertically) {
            OutlinedTextField(draft,{ value -> onDraft(value); onTyping(value) },modifier=Modifier.weight(1f),placeholder={Text("Message")},maxLines=4)
            IconButton(onClick=onSend){Icon(Icons.Filled.Send,null,tint=Accent)}
        }
    }
}

@Composable
private fun CameraScreen(denied:Boolean,status:String,onVideo:()->Unit,onShort:()->Unit,onLive:()->Unit,onUpload:()->Unit,modifier:Modifier=Modifier) {
    Column(modifier.fillMaxSize().padding(18.dp),verticalArrangement=Arrangement.spacedBy(14.dp)) {
        Text("Create",fontSize=28.sp,fontWeight=FontWeight.Black)
        Text("Choose how you want to create.",color=Muted)
        if(denied || status.contains("Camera permission",true)) Text("Camera permission is needed to record video. Enable it in Settings to continue.",color=Color(0xFFFFB7C5))
        listOf(Triple("Live","Broadcast to your audience",Icons.Filled.Podcasts),Triple("Video","Record a video",Icons.Filled.Videocam),Triple("Shorts","Create a short vertical video",Icons.Filled.Bolt),Triple("Upload","Choose an existing file",Icons.Filled.Upload)).forEach { item ->
            Surface(color=Panel,shape=RoundedCornerShape(18.dp),modifier=Modifier.fillMaxWidth().clickable{
                when(item.first){"Live"->onLive();"Video"->onVideo();"Shorts"->onShort();else->onUpload()}
            }) { Row(Modifier.padding(18.dp),verticalAlignment=Alignment.CenterVertically) {
                Icon(item.third,null,tint=Accent,modifier=Modifier.size(30.dp)); Spacer(Modifier.width(15.dp))
                Column { Text(item.first,fontWeight=FontWeight.Bold,fontSize=17.sp); Text(item.second,color=Muted,fontSize=12.sp) }
                Spacer(Modifier.weight(1f)); Icon(Icons.Filled.ChevronRight,null,tint=Muted)
            } }
        }
        Text("Microphone access is requested only when you choose Live.",color=Muted,fontSize=12.sp)
    }
}

@Composable
private fun YouScreen(email:String,logged:Boolean,onSettings:()->Unit,onSignOut:()->Unit,modifier:Modifier=Modifier) {
    Column(modifier.fillMaxSize().padding(20.dp),verticalArrangement=Arrangement.spacedBy(14.dp)) {
        Text("You",fontSize=28.sp,fontWeight=FontWeight.Black)
        Surface(color=Panel,shape=RoundedCornerShape(18.dp),modifier=Modifier.fillMaxWidth()) {
            Row(Modifier.padding(18.dp),verticalAlignment=Alignment.CenterVertically) {
                Box(Modifier.size(56.dp).background(Accent,CircleShape),Alignment.Center) { Icon(Icons.Filled.AccountCircle,null,tint=Color.White,modifier=Modifier.size(38.dp)) }
                Spacer(Modifier.width(12.dp))
                Column { Text(if(logged) email else "Not signed in",fontWeight=FontWeight.Bold); Text("GEN Z VID account",color=Muted,fontSize=12.sp) }
            }
        }
        Button(onClick=onSettings,modifier=Modifier.fillMaxWidth()) { Icon(Icons.Filled.Settings,null); Spacer(Modifier.width(8.dp)); Text("Settings") }
        OutlinedButton(onClick=onSignOut,enabled=logged,modifier=Modifier.fillMaxWidth()) { Icon(Icons.Filled.Logout,null); Spacer(Modifier.width(8.dp)); Text("Sign out") }
    }
}

@Composable
private fun SettingsScreen(notifications:Boolean,onNotifications:(Boolean)->Unit,darkTheme:Boolean,onDarkTheme:(Boolean)->Unit,privacy:String,onPrivacy:(String)->Unit,onSignOut:()->Unit,modifier:Modifier=Modifier) {
    Column(modifier.fillMaxSize().padding(20.dp),verticalArrangement=Arrangement.spacedBy(14.dp)) {
        Text("Settings",fontSize=28.sp,fontWeight=FontWeight.Black)
        Surface(color=Panel,shape=RoundedCornerShape(16.dp),modifier=Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                Text("Account",fontWeight=FontWeight.Bold)
                Text("Your account uses the same Supabase session as the GEN Z VID website.",color=Muted,fontSize=12.sp)
                HorizontalDivider(color=Ink)
                Row(verticalAlignment=Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text("Notifications"); Text("Notification preference",color=Muted,fontSize=12.sp) }; Switch(checked=notifications,onCheckedChange=onNotifications) }
                Row(verticalAlignment=Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text("Dark theme"); Text("Use dark appearance",color=Muted,fontSize=12.sp) }; Switch(checked=darkTheme,onCheckedChange=onDarkTheme) }
                Text("Privacy",fontWeight=FontWeight.Bold)
                Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                    listOf("Everyone","Followers","Private").forEach { option -> FilterChip(selected=privacy==option,onClick={onPrivacy(option)},label={Text(option)}) }
                }
            }
        }
        OutlinedButton(onClick=onSignOut,modifier=Modifier.fillMaxWidth()) { Icon(Icons.Filled.Logout,null); Spacer(Modifier.width(8.dp)); Text("Sign out") }
    }
}

@Composable
private fun ChannelScreen(
    profile:ChannelProfile?,
    mode:String,
    onMode:(String)->Unit,
    posts:List<PostItem>,
    status:String,
    onOpenPost:(PostItem)->Unit,
    onBack:()->Unit,
    modifier:Modifier=Modifier
) {
    val tabs=listOf(
        "home" to "Home","video" to "Videos","short" to "Shorts","audio" to "Audio",
        "image" to "Images","text" to "Posts","community" to "Community","status" to "Status",
        "collections" to "Playlists","show" to "Shows","course" to "Courses",
        "podcast" to "Podcasts","broadcast" to "Broadcasts"
    )
    Column(modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal=12.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically) {
            TextButton(onClick=onBack) { Text("‹ Back") }
            Text("Your channel",fontSize=22.sp,fontWeight=FontWeight.Black,color=Color.White)
        }
        if(profile==null) {
            EmptyCard("No channel selected","Sign in with the same GEN Z VID account and create or select a channel on the website first.")
        } else {
            if(profile.banner.isNotBlank()) AsyncImage(
                model=profile.banner,contentDescription="Channel banner",
                contentScale=ContentScale.Crop,modifier=Modifier.fillMaxWidth().height(130.dp)
            ) else Box(Modifier.fillMaxWidth().height(90.dp).background(Panel),Alignment.Center) {
                Text("GEN Z VID",color=Muted,fontWeight=FontWeight.Black,fontSize=20.sp)
            }
            Row(Modifier.fillMaxWidth().padding(16.dp),verticalAlignment=Alignment.CenterVertically) {
                if(profile.logo.isNotBlank()) AsyncImage(model=profile.logo,contentDescription=profile.name,
                    modifier=Modifier.size(64.dp).background(Panel,CircleShape),contentScale=ContentScale.Crop)
                else Box(Modifier.size(64.dp).background(Accent,CircleShape),Alignment.Center) {
                    Text(profile.name.take(1).uppercase(),fontSize=25.sp,fontWeight=FontWeight.Black,color=Color.White)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)) {
                    Text(profile.name,color=Color.White,fontSize=19.sp,fontWeight=FontWeight.Bold)
                    if(profile.handle.isNotBlank()) Text("@${profile.handle}",color=Muted,fontSize=12.sp)
                }
            }
            if(profile.description.isNotBlank()) Text(profile.description,color=Muted,fontSize=13.sp,modifier=Modifier.padding(horizontal=16.dp))
            LazyRow(contentPadding=PaddingValues(horizontal=10.dp,vertical=8.dp),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                items(tabs) { tab ->
                    FilterChip(selected=mode==tab.first,onClick={onMode(tab.first)},label={Text(tab.second,fontSize=11.sp)})
                }
            }
            if(status.isNotBlank()) Text(status,color=Color(0xFFFFB7C5),fontSize=11.sp,modifier=Modifier.padding(horizontal=16.dp))
            if(posts.isEmpty()) {
                EmptyCard("Nothing published in this section yet","The channel content is loaded from the GEN Z VID website's gen_channel_page service. Try another channel tab or refresh after publishing.")
            } else {
                LazyColumn(contentPadding=PaddingValues(horizontal=12.dp,vertical=6.dp),verticalArrangement=Arrangement.spacedBy(9.dp)) {
                    items(posts,key={it.id}) { post ->
                        Surface(color=Panel,shape=RoundedCornerShape(16.dp),modifier=Modifier.fillMaxWidth().clickable { onOpenPost(post) }) {
                            Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                                if(post.thumbnailUrl.isNotBlank()) AsyncImage(model=post.thumbnailUrl,contentDescription=post.title,
                                    modifier=Modifier.fillMaxWidth().height(185.dp),contentScale=ContentScale.Crop)
                                Text(post.title.ifBlank { "Untitled content" },color=Color.White,fontSize=15.sp,fontWeight=FontWeight.Bold)
                                Text("${post.kind} · ${post.durationSeconds.takeIf { it>0 }?.let { formatDuration(it) } ?: "GEN Z VID"}",
                                    color=Muted,fontSize=11.sp)
                                if(post.body.isNotBlank() && post.body!=post.title) PostRichText(post.body,color=Muted,fontSize=12.sp,maxLines=3)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FeatureScreen(title:String,description:String,modifier:Modifier=Modifier) {
    Column(modifier.fillMaxSize().padding(20.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
        Text(title,fontSize=26.sp,fontWeight=FontWeight.Black); Text(description,color=Muted)
    }
}
@Composable
private fun EmptyCard(title:String,message:String) {
    Surface(color=Panel,shape=RoundedCornerShape(18.dp),modifier=Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp)) { Text(title,fontWeight=FontWeight.Bold,fontSize=17.sp); Spacer(Modifier.height(5.dp)); Text(message,color=Muted,fontSize=13.sp) }
    }
}
