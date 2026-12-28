package com.pmbsiam.genzvid

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

private data class NativeProbeResult(val label:String,val endpoint:String,val status:String,val latencyMs:Long?,val ok:Boolean)

@Composable
internal fun ServiceStatusScreen(modifier:Modifier=Modifier) {
    var results by remember { mutableStateOf<List<NativeProbeResult>>(emptyList()) }
    var checking by remember { mutableStateOf(false) }
    var checkedAt by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    val scope= rememberCoroutineScope()

    suspend fun probe(label:String,endpoint:String):NativeProbeResult = withContext(Dispatchers.IO) {
        val start=System.nanoTime()
        var connection:HttpURLConnection?=null
        try {
            connection=(URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod="GET"
                connectTimeout=8000
                readTimeout=8000
                instanceFollowRedirects=true
                setRequestProperty("Origin","https://gen-z-vid-supabase.mirpurentertainmentn.chatgpt.site")
            }
            val code=connection.responseCode
            val body=runCatching {
                (if(code>=400) connection.errorStream else connection.inputStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            }.getOrDefault("")
            val json=runCatching { org.json.JSONObject(body) }.getOrNull()
            val configured=when {
                json?.has("configured")==true -> json.optBoolean("configured")
                json?.has("ready")==true -> json.optBoolean("ready")
                else -> null
            }
            val detail=when(configured) { true -> " · Configured"; false -> " · Not configured"; else -> "" }
            val elapsed=(System.nanoTime()-start)/1_000_000
            NativeProbeResult(label,endpoint,"HTTP $code$detail",elapsed,code in 200..399 && configured!=false)
        } catch(e:Exception) {
            NativeProbeResult(label,endpoint,e.message?.take(100) ?: "Unavailable",null,false)
        } finally { connection?.disconnect() }
    }

    fun refresh() {
        if(checking) return
        scope.launch {
            checking=true
            error=""
            try {
                results=listOf(
                    probe("GEN Z VID website","https://gen-z-vid-supabase.mirpurentertainmentn.chatgpt.site/"),
                    probe("Supabase Auth","https://qudvzcpdxxsmazcultpg.supabase.co/auth/v1/health"),
                    probe("Legacy Zego media gateway (optional)","https://qudvzcpdxxsmazcultpg.supabase.co/functions/v1/gen-media/health"),
                    probe("Cloudinary processing (optional)","https://qudvzcpdxxsmazcultpg.supabase.co/functions/v1/gen-media/cloudinary-health"),
                    probe("Telegram upload gateway","https://qudvzcpdxxsmazcultpg.supabase.co/functions/v1/gen-upload/health"),
                    probe("Agora live gateway","https://qudvzcpdxxsmazcultpg.supabase.co/functions/v1/gen-agora/health")
                )
                checkedAt=java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss",java.util.Locale.getDefault()).format(java.util.Date())
            } catch(e:Exception) { error=e.message ?: "Status check failed" }
            finally { checking=false }
        }
    }
    LaunchedEffect(Unit) { refresh() }

    Column(modifier.fillMaxSize().background(Color(0xFF090B12))) {
        LazyColumn(contentPadding=PaddingValues(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
            item {
                Text("Service status",fontSize=25.sp,fontWeight=FontWeight.Black,color=Color.White)
                Text("Live reachability checks from this Android device. A successful HTTP response confirms reachability, not full application health.",fontSize=12.sp,color=Color(0xFF9AA4B5))
            }
            item {
                Button(onClick={refresh()},enabled=!checking,modifier=Modifier.fillMaxWidth()) {
                    Text(if(checking) "Checking…" else "Refresh status")
                }
            }
            if(results.isEmpty() && checking) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            items(results.size) { index ->
                val item=results[index]
                Surface(color=Color(0xFF171B25),shape=RoundedCornerShape(14.dp),modifier=Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(5.dp)) {
                        Row(horizontalArrangement=Arrangement.SpaceBetween,modifier=Modifier.fillMaxWidth()) {
                            Text(item.label,color=Color.White,fontWeight=FontWeight.Bold)
                            Text(if(item.ok) "Reachable" else "Unavailable",color=if(item.ok) Color(0xFF8FE0B0) else Color(0xFFFF9BAF),fontSize=11.sp,fontWeight=FontWeight.Bold)
                        }
                        Text(item.status,color=Color(0xFFB8C1D0),fontSize=12.sp)
                        Text(item.endpoint,color=Color(0xFF9AA4B5),fontSize=10.sp)
                        item.latencyMs?.let { Text("Response time · ${it} ms",color=Color(0xFF9AA4B5),fontSize=11.sp) }
                    }
                }
            }
            if(error.isNotBlank()) item { Text(error,color=Color(0xFFFF9BAF),fontSize=12.sp) }
            if(checkedAt.isNotBlank()) item { Text("Last checked · $checkedAt",color=Color(0xFF9AA4B5),fontSize=11.sp) }
            item { Text("Agora RTC is the active native calls/live transport. Legacy Zego and Cloudinary probes are optional; HTTP health does not verify an actual device-to-device media session.",color=Color(0xFF9AA4B5),fontSize=11.sp) }
        }
    }
}
