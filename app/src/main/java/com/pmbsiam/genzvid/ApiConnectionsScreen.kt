package com.pmbsiam.genzvid

import android.content.SharedPreferences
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
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

private data class ApiServiceSpec(
    val id:String,
    val name:String,
    val purpose:String,
    val fields:String,
    val note:String
)

private val apiServices=listOf(
    ApiServiceSpec("vps_media","VPS Media Gateway","Upload, download, resumable transfer, video processing and media delivery","Base URL · Access token","The server should validate uploads, file ownership, size limits and signed media URLs."),
    ApiServiceSpec("vps_calls","VPS Calling & Live Gateway","Voice calls, video calls, group calls, signalling and live streaming","Base URL · Access token","Use your own VPS media/signalling service. Do not expose provider secrets in public app code."),
    ApiServiceSpec("telegram_storage","Telegram Storage Gateway","Private Telegram channel storage and file retrieval","Gateway URL · Gateway token","Keep the Telegram bot token on the backend only. The Android app should call your authenticated gateway."),
    ApiServiceSpec("push_gateway","Push Notification Gateway","Background message, call, mention, creator and account alerts","Base URL · Server token","Remote delivery needs a running push service and device registration flow."),
    ApiServiceSpec("cdn_media","CDN & Media Processing","Thumbnails, transcoding, adaptive streaming and image delivery","Base URL · API token","Configure only after the CDN and processing endpoints are ready."),
    ApiServiceSpec("ai_services","AI Services","Optional AI captions, moderation assistance and creator tools","Base URL · API key","Choose which AI features are enabled after the provider and usage limits are confirmed."),
    ApiServiceSpec("payments","Payments & Monetization","Subscriptions, creator payouts, marketplace and payment status","Base URL · API key","Payment secrets and webhook signing must remain server-side."),
    ApiServiceSpec("external","Other Integrations","Email, analytics, maps and other optional providers","Base URL · API key","Add only providers that are actually used by the platform.")
)

private fun encryptedApiPrefs(context:android.content.Context):SharedPreferences? = runCatching {
    val master=MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
    EncryptedSharedPreferences.create(
        context,"genzvid_api_connections",master,
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )
}.getOrNull()

@Composable
fun ApiConnectionsScreen(modifier:Modifier=Modifier) {
    val context=LocalContext.current
    val prefs=remember { encryptedApiPrefs(context) }
    Column(modifier.fillMaxSize().background(Color(0xFF090B12))) {
        Column(Modifier.padding(horizontal=16.dp,vertical=14.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
            Text("API & service connections",fontSize=23.sp,fontWeight=FontWeight.Black,color=Color.White)
            Text("Prepare service endpoints and credentials for later integration. Saving a key does not activate a service by itself.",fontSize=12.sp,color=Color(0xFF9AA4B5))
            Surface(color=Color(0xFF17251F),shape=RoundedCornerShape(12.dp)) {
                Column(Modifier.padding(12.dp)) {
                    Text("Supabase core · configured in this build",color=Color(0xFF8FE0B0),fontWeight=FontWeight.Bold,fontSize=12.sp)
                    Text("GEN Z VID uses its existing Supabase project and shared website data model.",color=Color(0xFFB8C5C0),fontSize=11.sp)
                }
            }
            if(prefs==null) Text("Secure credential storage is unavailable on this device. API credentials will not be saved.",color=Color(0xFFFFB7C5),fontSize=12.sp)
        }
        LazyColumn(contentPadding=PaddingValues(start=12.dp,end=12.dp,bottom=28.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
            items(apiServices,key={it.id}) { service ->
                ApiServiceCard(service,prefs)
            }
        }
    }
}

@Composable
private fun ApiServiceCard(service:ApiServiceSpec,prefs:SharedPreferences?) {
    var expanded by remember(service.id) { mutableStateOf(false) }
    var endpoint by remember(service.id) { mutableStateOf(prefs?.getString("${service.id}_endpoint","") ?: "") }
    var secret by remember(service.id) { mutableStateOf(prefs?.getString("${service.id}_secret","") ?: "") }
    var saved by remember(service.id) { mutableStateOf(false) }
    val configured=prefs?.getString("${service.id}_endpoint","").orEmpty().isNotBlank() && prefs?.getString("${service.id}_secret","").orEmpty().isNotBlank()
    Surface(color=Color(0xFF171B25),shape=RoundedCornerShape(15.dp),modifier=Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment=Alignment.CenterVertically,modifier=Modifier.fillMaxWidth().clickable { expanded=!expanded }) {
                Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)) {
                    Text(service.name,color=Color.White,fontWeight=FontWeight.Bold,fontSize=14.sp)
                    Text(service.purpose,color=Color(0xFF9AA4B5),fontSize=11.sp)
                }
                Text(if(configured) "SAVED" else "NOT SET",color=if(configured) Color(0xFF8FE0B0) else Color(0xFFFFC46B),fontSize=9.sp,fontWeight=FontWeight.Bold)
                Spacer(Modifier.width(8.dp))
                Text(if(expanded) "−" else "+",color=Color(0xFFFF6684),fontSize=22.sp)
            }
            if(expanded) {
                Text(service.note,color=Color(0xFFB8C1D0),fontSize=11.sp)
                OutlinedTextField(
                    value=endpoint,onValueChange={endpoint=it;saved=false},
                    modifier=Modifier.fillMaxWidth(),singleLine=true,
                    label={Text("Service base URL")},
                    placeholder={Text("https://api.example.com")},
                    keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Uri)
                )
                OutlinedTextField(
                    value=secret,onValueChange={secret=it;saved=false},
                    modifier=Modifier.fillMaxWidth(),singleLine=true,
                    label={Text("API key / access token")},
                    visualTransformation=PasswordVisualTransformation()
                )
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically) {
                    Button(onClick={
                        if(prefs!=null) {
                            prefs.edit().putString("${service.id}_endpoint",endpoint.trim())
                                .putString("${service.id}_secret",secret).apply()
                            saved=true
                        }
                    },enabled=prefs!=null && (endpoint.isNotBlank() || secret.isNotBlank())) { Text("Save securely") }
                    TextButton(onClick={
                        prefs?.edit()?.remove("${service.id}_endpoint")?.remove("${service.id}_secret")?.apply()
                        endpoint="";secret="";saved=false
                    },enabled=prefs!=null) { Text("Clear") }
                }
                if(saved) Text("Saved in encrypted device storage · connection not yet activated",color=Color(0xFF8FE0B0),fontSize=10.sp)
                else Text("Not connected · waiting for backend integration and a verified endpoint",color=Color(0xFF9AA4B5),fontSize=10.sp)
            }
        }
    }
}
