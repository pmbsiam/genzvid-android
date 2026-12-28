package com.pmbsiam.genzvid

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

private data class ApiServiceSpec(
    val id:String,
    val name:String,
    val purpose:String,
    val note:String
)

private val apiServices=listOf(
    ApiServiceSpec("vps_media","VPS Media Gateway","Upload, download, resumable transfer and video processing","Contract: /v1/media/uploads · /v1/media/downloads · /v1/media/jobs. The server must enforce ownership, size limits and signed URLs."),
    ApiServiceSpec("vps_calls","VPS Calling & Live Gateway","Voice/video calls, group calls, signalling and live streaming","Contract: /v1/calls/sessions · /v1/calls/signals · /v1/live/sessions. WebRTC credentials and provider secrets stay server-side."),
    ApiServiceSpec("telegram_storage","Telegram Storage Gateway","Private Telegram channel storage and file retrieval","Contract: /v1/storage/objects. Keep the Telegram bot token on the VPS only; never paste it into this app."),
    ApiServiceSpec("push_gateway","Push Notification Gateway","Background message, call, mention and account alerts","Contract: /v1/devices/register · /v1/notifications. Remote delivery also requires server-side push credentials."),
    ApiServiceSpec("cdn_media","CDN & Media Processing","Thumbnails, transcoding, adaptive streaming and image delivery","Contract: /v1/media/process · /v1/media/stream/{id}. Configure the CDN origin and signing on the server."),
    ApiServiceSpec("ai_services","AI Services","Optional AI captions, moderation assistance and creator tools","Contract: /v1/ai/captions · /v1/ai/moderation · /v1/ai/assist. Provider keys and usage limits stay server-side."),
    ApiServiceSpec("payments","Payments & Monetization","Subscriptions, creator payouts, marketplace and payment status","Contract: /v1/payments/checkout · /v1/payments/status/{id}. Payment secrets and webhook signing stay server-side."),
    ApiServiceSpec("external","Other Integrations","Email, analytics, maps and optional providers","Contract: /v1/integrations. Add only provider routes that are enabled on your backend.")
)

@Composable
fun ApiConnectionsScreen(modifier:Modifier=Modifier) {
    val context=LocalContext.current
    Column(modifier.fillMaxSize().background(Color(0xFF090B12))) {
        Column(Modifier.padding(horizontal=16.dp,vertical=14.dp),verticalArrangement=Arrangement.spacedBy(7.dp)) {
            Text("API & service connections",fontSize=23.sp,fontWeight=FontWeight.Black,color=Color.White)
            Text("Gateway adapters are prepared for later VPS deployment. Configure an HTTPS base URL and an optional user-scoped client token when your host is ready.",fontSize=12.sp,color=Color(0xFF9AA4B5))
            Surface(color=Color(0xFF17251F),shape=RoundedCornerShape(12.dp)) {
                Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(3.dp)) {
                    Text("Supabase core · configured",color=Color(0xFF8FE0B0),fontWeight=FontWeight.Bold,fontSize=12.sp)
                    Text("GEN Z VID continues to use the website's existing Supabase project and shared data model.",color=Color(0xFFB8C5C0),fontSize=11.sp)
                }
            }
            Surface(color=Color(0xFF2A2020),shape=RoundedCornerShape(12.dp)) {
                Text("Security: never enter Telegram bot tokens, payment secret keys, AI provider keys or webhook secrets here. Those belong in VPS environment variables. This app stores only gateway URL and optional client access token.",Modifier.padding(12.dp),color=Color(0xFFFFC3C3),fontSize=11.sp)
            }
        }
        LazyColumn(contentPadding=PaddingValues(start=12.dp,end=12.dp,bottom=28.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
            items(apiServices,key={it.id}) { service -> ApiServiceCard(service,context) }
        }
    }
}

@Composable
private fun ApiServiceCard(service:ApiServiceSpec,context:Context) {
    var expanded by remember(service.id) { mutableStateOf(false) }
    var endpoint by remember(service.id) { mutableStateOf(GatewayClient.load(context,service.id).baseUrl) }
    var token by remember(service.id) { mutableStateOf(GatewayClient.load(context,service.id).clientToken) }
    var saved by remember(service.id) { mutableStateOf(endpoint.isNotBlank()) }
    var testing by remember(service.id) { mutableStateOf(false) }
    var result by remember(service.id) { mutableStateOf("") }
    val configured=endpoint.isNotBlank()
    val scope= rememberCoroutineScope()
    Surface(color=Color(0xFF171B25),shape=RoundedCornerShape(15.dp),modifier=Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment=Alignment.CenterVertically,modifier=Modifier.fillMaxWidth().clickable { expanded=!expanded }) {
                Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)) {
                    Text(service.name,color=Color.White,fontWeight=FontWeight.Bold,fontSize=14.sp)
                    Text(service.purpose,color=Color(0xFF9AA4B5),fontSize=11.sp)
                }
                Text(if(configured) "CONFIGURED" else "NOT SET",color=if(configured) Color(0xFF8FE0B0) else Color(0xFFFFC46B),fontSize=9.sp,fontWeight=FontWeight.Bold)
                Spacer(Modifier.width(8.dp))
                Text(if(expanded) "−" else "+",color=Color(0xFFFF6684),fontSize=22.sp)
            }
            if(expanded) {
                Text(service.note,color=Color(0xFFB8C1D0),fontSize=11.sp)
                OutlinedTextField(
                    value=endpoint,onValueChange={endpoint=it;saved=false;result=""},
                    modifier=Modifier.fillMaxWidth(),singleLine=true,
                    label={Text("HTTPS gateway base URL")},
                    placeholder={Text("https://api.example.com")},
                    keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Uri)
                )
                OutlinedTextField(
                    value=token,onValueChange={token=it;saved=false;result=""},
                    modifier=Modifier.fillMaxWidth(),singleLine=true,
                    label={Text("Optional client access token")},
                    visualTransformation=PasswordVisualTransformation()
                )
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically) {
                    Button(onClick={
                        runCatching { GatewayClient.save(context,service.id,endpoint,token);saved=true;result="Configuration saved securely on this device." }
                            .onFailure { result=it.message ?: "Configuration could not be saved." }
                    },enabled=endpoint.isNotBlank()) { Text("Save configuration") }
                    TextButton(onClick={
                        runCatching { GatewayClient.clear(context,service.id) }
                        endpoint="";token="";saved=false;result="Configuration cleared."
                    }) { Text("Clear") }
                }
                OutlinedButton(
                    onClick={
                        scope.launch {
                            testing=true;result="Checking HTTPS /health…"
                            try {
                                val response=GatewayClient.healthCheck(context,service.id)
                                result=if(response.successful) "Gateway reachable · HTTP ${response.code}" else "Gateway responded with HTTP ${response.code}. Check its health endpoint."
                            } catch(e:Exception) { result=e.message ?: "Gateway health check failed." }
                            finally { testing=false }
                        }
                    },
                    enabled=!testing && configured && saved,
                    modifier=Modifier.fillMaxWidth()
                ) { Text(if(testing) "Testing…" else "Test gateway connection") }
                if(result.isNotBlank()) Text(result,color=if(result.contains("reachable") || result.contains("saved")) Color(0xFF8FE0B0) else Color(0xFFFFC3C3),fontSize=11.sp)
                Text("Connection test checks only /health. Feature calls remain disabled until the matching backend routes are deployed.",color=Color(0xFF9AA4B5),fontSize=10.sp)
            }
        }
    }
}
