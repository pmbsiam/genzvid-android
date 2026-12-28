package com.pmbsiam.genzvid

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.json.JSONObject

@Composable
internal fun CallLiveStudioScreen(store:SupabaseStore,modifier:Modifier=Modifier) {
    val context=LocalContext.current
    val scope= rememberCoroutineScope()
    var profile by remember { mutableStateOf<ChannelProfile?>(null) }
    var peerId by remember { mutableStateOf("") }
    var title by remember { mutableStateOf("") }
    var visibility by remember { mutableStateOf("public") }
    var callMedia by remember { mutableStateOf("video") }
    var roomType by remember { mutableStateOf("one_to_one") }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf("") }
    var payload by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        runCatching { profile=store.myChannelProfile() }
            .onFailure { result=it.message ?: "Could not load active channel" }
    }
    Column(modifier.fillMaxSize().background(Color(0xFF090B12)).verticalScroll(rememberScrollState()).padding(16.dp),verticalArrangement=Arrangement.spacedBy(11.dp)) {
        Text("Calls & Live Studio",fontSize=24.sp,fontWeight=FontWeight.Black,color=Color.White)
        Text("Native session controls for the VPS calling gateway.",fontSize=12.sp,color=Color(0xFF9AA4B5))
        Surface(color=Color(0xFF171B25),shape=MaterialTheme.shapes.large) {
            Column(Modifier.padding(13.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                Text("Active channel",fontWeight=FontWeight.Bold,color=Color.White)
                Text(profile?.name ?: "Loading…",color=Color(0xFFFF9BAF))
                Text(profile?.id ?: "",color=Color(0xFF9AA4B5),fontSize=10.sp)
            }
        }
        HorizontalDivider(color=Color(0xFF303849))
        Text("Start a call",fontSize=18.sp,fontWeight=FontWeight.Bold,color=Color.White)
        OutlinedTextField(value=peerId,onValueChange={peerId=it},label={Text("Peer channel ID (one-to-one)")},modifier=Modifier.fillMaxWidth(),singleLine=true)
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            listOf("audio" to "Voice","video" to "Video","audio_video" to "Audio + video").forEach { (value,label) ->
                FilterChip(selected=callMedia==value,onClick={callMedia=value},label={Text(label)})
            }
        }
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            listOf("one_to_one" to "One-to-one","group" to "Group").forEach { (value,label) ->
                FilterChip(selected=roomType==value,onClick={roomType=value},label={Text(label)})
            }
        }
        Button(onClick={
            scope.launch {
                busy=true; result="Creating call session…"; payload=""
                try {
                    val created=NativeGatewayFeatures.createCall(context,NativeGatewayFeatures.CallRequest(
                        channelId=profile?.id ?: throw IllegalStateException("Select an active channel first."),
                        peerChannelId=if(roomType=="one_to_one") peerId.trim() else null,
                        media=callMedia,roomType=roomType))
                    payload=created.toString(2)
                    result="Call session created by VPS. RTC media join still depends on a deployed signalling/SFU endpoint."
                } catch(e:Exception) { result=e.message ?: "Call session could not be created" }
                busy=false
            }
        },enabled=!busy && profile!=null && (roomType=="group" || peerId.isNotBlank()),modifier=Modifier.fillMaxWidth()) {
            Text(if(busy) "Please wait…" else "Create call session")
        }
        HorizontalDivider(color=Color(0xFF303849))
        Text("Start a live broadcast",fontSize=18.sp,fontWeight=FontWeight.Bold,color=Color.White)
        OutlinedTextField(value=title,onValueChange={title=it.take(120)},label={Text("Live title")},modifier=Modifier.fillMaxWidth(),singleLine=true)
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            listOf("public","followers","private").forEach { value ->
                FilterChip(selected=visibility==value,onClick={visibility=value},label={Text(value.replaceFirstChar { it.uppercase() })})
            }
        }
        Button(onClick={
            scope.launch {
                busy=true; result="Creating live session…"; payload=""
                try {
                    val created=NativeGatewayFeatures.createLiveSession(context,profile?.id ?: throw IllegalStateException("Select an active channel first."),title,visibility)
                    payload=created.toString(2)
                    result="Live session created by VPS. Video/audio publishing requires the live ingest and media transport to be deployed and returned by the server."
                } catch(e:Exception) { result=e.message ?: "Live session could not be created" }
                busy=false
            }
        },enabled=!busy && profile!=null && title.isNotBlank(),modifier=Modifier.fillMaxWidth()) {
            Text(if(busy) "Please wait…" else "Create live session")
        }
        if(result.isNotBlank()) Text(result,color=if(result.contains("created")) Color(0xFF8FE0B0) else Color(0xFFFFB7C5),fontSize=12.sp)
        if(payload.isNotBlank()) {
            Text("Server response",fontWeight=FontWeight.Bold,color=Color.White)
            Surface(color=Color(0xFF171B25),shape=MaterialTheme.shapes.medium) {
                Text(payload,Modifier.padding(12.dp),color=Color(0xFFB8C5D0),fontSize=10.sp)
            }
        }
        Text("Important: creating a session is not the same as connecting live audio/video. The VPS endpoint, RTC/SFU media transport, authentication and signalling must all be online. This screen reports the real server response and does not fake a connected call or broadcast.",color=Color(0xFFFFC46B),fontSize=11.sp)
    }
}
