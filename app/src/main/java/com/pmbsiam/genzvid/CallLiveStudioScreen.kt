package com.pmbsiam.genzvid

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.app.Activity
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.view.SurfaceView
import io.agora.rtc2.Constants
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

@Composable
internal fun CallLiveStudioScreen(store:SupabaseStore,modifier:Modifier=Modifier,initialRoomId:String="",initialRoomType:String="live") {
    val context=LocalContext.current
    val scope= rememberCoroutineScope()
    var profile by remember { mutableStateOf<ChannelProfile?>(null) }
    var roomMode by remember { mutableStateOf("live_video") }
    var roomTitle by remember { mutableStateOf("") }
    var chatId by remember { mutableStateOf("") }
    var inviteChannels by remember { mutableStateOf("") }
    var cohostHandle by remember { mutableStateOf("") }
    var targetChannel by remember { mutableStateOf("") }
    var rooms by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var groupChats by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var incoming by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var activeRoom by remember { mutableStateOf<JSONObject?>(null) }
    var credentials by remember { mutableStateOf<JSONObject?>(null) }
    var roomId by remember { mutableStateOf("") }
    var isAudience by remember { mutableStateOf(false) }
    var isPublicWatcher by remember { mutableStateOf(false) }
    var isOwner by remember { mutableStateOf(false) }
    var micMuted by remember { mutableStateOf(false) }
    var cameraMuted by remember { mutableStateOf(false) }
    var screenSharing by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("Loading channel and live rooms…") }
    var streamServer by remember { mutableStateOf("") }
    var streamKey by remember { mutableStateOf("") }
    var connectionState by remember { mutableIntStateOf(Constants.CONNECTION_STATE_DISCONNECTED) }
    val remoteUids= remember { mutableStateListOf<Int>() }
    val controller= remember(context) {
        AgoraRtcController(context,
            onStatus={ value -> status=value },
            onRemoteUsers={ values -> remoteUids.clear(); remoteUids.addAll(values) },
            onConnectionState={ value -> connectionState=value })
    }
    val projectionManager=remember(context) { context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager }
    val screenCaptureLauncher=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val data=result.data
        if(result.resultCode==Activity.RESULT_OK && data!=null) {
            val serviceIntent=Intent(context,AgoraMediaProjectionService::class.java)
            runCatching {
                if(Build.VERSION.SDK_INT>=Build.VERSION_CODES.O) ContextCompat.startForegroundService(context,serviceIntent)
                else context.startService(serviceIntent)
                scope.launch {
                    delay(350)
                    try {
                        val projection=projectionManager.getMediaProjection(result.resultCode,data)
                        val message=controller.startScreenShare(projection)
                        status=message
                        screenSharing=message.contains("started",true)
                        if(!screenSharing) context.stopService(serviceIntent)
                    } catch(e:Exception) {
                        context.stopService(serviceIntent)
                        status=e.message ?: "Android screen sharing could not start."
                    }
                }
            }.onFailure { status=it.message ?: "Could not start screen sharing service." }
        } else status="Screen-capture permission was denied."
    }

    fun jsonList(array:JSONArray):List<JSONObject> =
        (0 until array.length()).mapNotNull { array.optJSONObject(it) }

    fun refresh() {
        if(busy) return
        scope.launch {
            busy=true
            try {
                profile=store.myChannelProfile()
                rooms=jsonList(store.rtcRoomList())
                groupChats=jsonList(store.rtcGroupChats())
                incoming=jsonList(store.rtcIncomingRooms())
                status="Live rooms and group chats refreshed."
            } catch(e:Exception) { status=e.message ?: "Live services could not load." }
            finally { busy=false }
        }
    }

    fun connect(response:JSONObject,mode:String,audience:Boolean,publicWatcher:Boolean=false) {
        val cred=response.optJSONObject("credentials") ?: throw IllegalStateException("The live gateway did not return RTC credentials.")
        val actualAudience=audience || cred.optString("role")=="audience"
        val publisher=!actualAudience
        controller.join(cred,mode,publisher)
        activeRoom=response
        credentials=cred
        roomId=response.optString("id")
        roomMode=mode
        isAudience=actualAudience
        isPublicWatcher=publicWatcher
        isOwner=response.optBoolean("owner")
        micMuted=false
        cameraMuted=false
        screenSharing=false
        streamServer=""
        streamKey=""
    }

    fun createRoom() {
        scope.launch {
            busy=true
            try {
                val invites=inviteChannels.split(",").map { it.trim() }.filter { it.isNotBlank() }.distinct().take(5)
                if(roomMode.startsWith("group_") && chatId.isBlank() && invites.isEmpty()) {
                    throw IllegalArgumentException("Choose a group chat or enter 1–5 mutual channel IDs.")
                }
                val created=store.rtcCreateRoom(roomMode,roomTitle,chatId,invites)
                connect(created,roomMode,false)
                status="Room created. Connecting to Agora media…"
                rooms=jsonList(store.rtcRoomList())
            } catch(e:Exception) { status=e.message ?: "Room could not be created." }
            finally { busy=false }
        }
    }

    fun joinGroup(id:String) {
        scope.launch {
            busy=true
            try {
                val joined=store.rtcRoomAction("join",id)
                connect(joined,joined.optString("mode","group_video"),false)
                status="Joined room. Connecting media…"
            } catch(e:Exception) { status=e.message ?: "Could not join room." }
            finally { busy=false }
        }
    }

    fun watchLive(id:String) {
        scope.launch {
            busy=true
            var last:Exception?=null
            try {
                for(attempt in 0..2) {
                    try {
                        val watched=store.rtcWatchRoom(id)
                        connect(watched,watched.optString("mode","live_video"),true,true)
                        status="Joined live broadcast as audience."
                        last=null
                        break
                    } catch(e:Exception) {
                        last=e
                        if(attempt<2) delay(1000L*(attempt+1))
                    }
                }
                if(last!=null) throw last
            } catch(e:Exception) { status=e.message ?: "Live broadcast is unavailable." }
            finally { busy=false }
        }
    }

    fun roomAction(action:String,target:String="") {
        val id=roomId
        if(id.isBlank()) return
        scope.launch {
            busy=true
            try {
                val invites=if(action=="invite") inviteChannels.split(",").map { it.trim() }.filter { it.isNotBlank() }.distinct().take(5) else emptyList()
                val response=store.rtcRoomAction(action,id,target=target,inviteChannels=invites)
                if(action=="join_speaker") {
                    connect(response,roomMode,false)
                    status="You joined the live stage as a speaker."
                } else {
                    activeRoom=response
                    status=when(action) {
                        "request" -> "Your request to speak was sent."
                        "invite" -> "Invitations sent to the selected mutual channels."
                        "promote" -> "Member promoted to co-host."
                        "demote" -> "Member returned to audience."
                        "kick" -> "Member removed from the room."
                        "mute" -> "Member muted."
                        "unmute" -> "Member unmuted."
                        "end" -> "Broadcast ended."
                        else -> "Room updated."
                    }
                    if(action=="end") {
                        controller.leave(); context.stopService(Intent(context,AgoraMediaProjectionService::class.java)); activeRoom=null; credentials=null; roomId=""; isOwner=false; isAudience=false; isPublicWatcher=false; screenSharing=false
                    }
                }
            } catch(e:Exception) { status=e.message ?: "Room action failed." }
            finally { busy=false }
        }
    }

    fun leaveRoom() {
        val id=roomId
        if(id.isBlank()) return
        scope.launch {
            busy=true
            try { store.rtcRoomAction("leave",id); status="You left the room." }
            catch(e:Exception) { status=e.message ?: "Leave request failed." }
            finally {
                controller.leave()
                context.stopService(Intent(context,AgoraMediaProjectionService::class.java))
                activeRoom=null;credentials=null;roomId="";isOwner=false;isAudience=false;isPublicWatcher=false;screenSharing=false
                remoteUids.clear();busy=false
            }
        }
    }

    LaunchedEffect(Unit) { refresh() }
    LaunchedEffect(initialRoomId,initialRoomType) {
        if(initialRoomId.isNotBlank()) {
            delay(600)
            if(initialRoomType=="group") joinGroup(initialRoomId) else watchLive(initialRoomId)
        }
    }

    LaunchedEffect(roomId,isPublicWatcher) {
        if(roomId.isNotBlank()) {
            while(true) {
                delay(45_000)
                val id=roomId
                val viewerId=credentials?.optInt("uid") ?: 0
                runCatching {
                    val response=if(isPublicWatcher) store.rtcWatchRoom(id,viewerId.takeIf { it>0 })
                        else store.rtcRoomAction("token",id)
                    val token=response.optJSONObject("credentials")?.optString("token").orEmpty()
                    if(token.isBlank()) throw IllegalStateException("Token renewal response was empty.")
                    controller.renewToken(token)
                    status="Secure RTC token renewed."
                }.onFailure { status="RTC reconnect/token renewal issue: "+(it.message ?: "unknown error") }
            }
        }
    }

    LaunchedEffect(roomId,connectionState,isPublicWatcher) {
        val trackedRoom=roomId
        if(trackedRoom.isNotBlank() && connectionState==Constants.CONNECTION_STATE_RECONNECTING) {
            delay(10_000)
            if(roomId==trackedRoom && connectionState==Constants.CONNECTION_STATE_RECONNECTING) {
                status="Reconnecting timed out at 10 seconds. Renewing RTC credentials…"
                runCatching {
                    val viewerId=credentials?.optInt("uid") ?: 0
                    val renewed=if(isPublicWatcher) store.rtcWatchRoom(trackedRoom,viewerId.takeIf { it>0 })
                        else store.rtcRoomAction("token",trackedRoom)
                    val token=renewed.optJSONObject("credentials")?.optString("token").orEmpty()
                    if(token.isBlank()) throw IllegalStateException("No renewed RTC token was returned.")
                    controller.renewToken(token)
                    status="New RTC token issued; allowing 5 seconds for recovery."
                }.onFailure { status="RTC token renewal failed: "+(it.message ?: "unknown error") }
                delay(5_000)
                if(roomId==trackedRoom && connectionState==Constants.CONNECTION_STATE_RECONNECTING) {
                    status="Media connection did not recover. Leaving the room safely."
                    leaveRoom()
                }
            }
        } else if(trackedRoom.isNotBlank() && connectionState==Constants.CONNECTION_STATE_FAILED) {
            delay(1_000)
            if(roomId==trackedRoom && connectionState==Constants.CONNECTION_STATE_FAILED) {
                status="Media connection failed. Leaving the room safely."
                leaveRoom()
            }
        }
    }

    DisposableEffect(controller) {
        onDispose { controller.release(); context.stopService(Intent(context,AgoraMediaProjectionService::class.java)) }
    }

    Column(modifier.fillMaxSize().background(Color(0xFF090B12)).verticalScroll(rememberScrollState()).padding(14.dp),verticalArrangement=Arrangement.spacedBy(11.dp)) {
        Text("Calls & Live Studio",fontSize=24.sp,fontWeight=FontWeight.Black,color=Color.White)
        Text("Agora RTC 4.7.1 · real-time voice, video, interactive live, screen sharing and RTMP stream keys.",fontSize=11.sp,color=Color(0xFF9AA4B5))
        Surface(color=Color(0xFF171B25),shape=RoundedCornerShape(14.dp),modifier=Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                Text("ACTIVE CHANNEL",color=Color(0xFFFF9BAF),fontSize=10.sp,fontWeight=FontWeight.Bold)
                Text(profile?.name ?: "Loading…",color=Color.White,fontWeight=FontWeight.Bold)
                Text(profile?.id ?: "",color=Color(0xFF9AA4B5),fontSize=10.sp)
                OutlinedButton(onClick={refresh()},enabled=!busy,modifier=Modifier.fillMaxWidth()) { Text("Refresh live services") }
            }
        }

        if(roomId.isBlank()) {
            Text("Start a real media room",fontSize=18.sp,fontWeight=FontWeight.Bold,color=Color.White)
            OutlinedTextField(value=roomTitle,onValueChange={roomTitle=it.take(140)},modifier=Modifier.fillMaxWidth(),singleLine=true,label={Text("Room or broadcast title")})
            Row(horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                listOf("group_audio" to "Group voice","group_video" to "Group video").forEach { (value,label) ->
                    FilterChip(selected=roomMode==value,onClick={roomMode=value},label={Text(label,fontSize=10.sp)})
                }
            }
            Row(horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                listOf("live_audio" to "Audio live","live_video" to "Video live").forEach { (value,label) ->
                    FilterChip(selected=roomMode==value,onClick={roomMode=value},label={Text(label,fontSize=10.sp)})
                }
            }
            if(roomMode.startsWith("group_")) {
                Text("Choose a group chat (optional if you invite mutual channels)",color=Color(0xFFFF9BAF),fontSize=11.sp,fontWeight=FontWeight.Bold)
                groupChats.take(20).forEach { chat ->
                    FilterChip(selected=chatId==chat.optString("id"),onClick={chatId=chat.optString("id")},label={Text(chat.optString("name","Group chat"),fontSize=10.sp)})
                }
                OutlinedTextField(value=chatId,onValueChange={chatId=it.trim()},modifier=Modifier.fillMaxWidth(),singleLine=true,label={Text("Group chat ID")})
                OutlinedTextField(value=inviteChannels,onValueChange={inviteChannels=it},modifier=Modifier.fillMaxWidth(),minLines=2,label={Text("Mutual channel IDs (comma separated, up to 5)")})
            }
            Button(onClick={createRoom()},enabled=!busy && profile!=null && roomTitle.isNotBlank(),modifier=Modifier.fillMaxWidth()) {
                Text(if(busy) "Please wait…" else if(roomMode.startsWith("group_")) "Create group call" else "Go live now")
            }

            HorizontalDivider(color=Color(0xFF303849))
            Text("Incoming room invitations",fontSize=16.sp,fontWeight=FontWeight.Bold,color=Color.White)
            if(incoming.isEmpty()) Text("No incoming invitations.",color=Color(0xFF9AA4B5),fontSize=11.sp)
            incoming.forEach { room ->
                Surface(color=Color(0xFF171B25),shape=RoundedCornerShape(12.dp),modifier=Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(10.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(room.optString("title","Call invitation"),color=Color.White,fontWeight=FontWeight.Bold)
                            Text(room.optString("mode"),color=Color(0xFF9AA4B5),fontSize=10.sp)
                        }
                        Button(onClick={joinGroup(room.optString("id"))},enabled=!busy) { Text("Join") }
                    }
                }
            }

            HorizontalDivider(color=Color(0xFF303849))
            Text("Live now",fontSize=16.sp,fontWeight=FontWeight.Bold,color=Color.White)
            val liveRooms=rooms.filter { it.optString("mode").startsWith("live_") }
            if(liveRooms.isEmpty()) Text("No public live broadcasts right now.",color=Color(0xFF9AA4B5),fontSize=11.sp)
            liveRooms.forEach { room ->
                Surface(color=Color(0xFF171B25),shape=RoundedCornerShape(12.dp),modifier=Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(10.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(room.optString("title","Live broadcast"),color=Color.White,fontWeight=FontWeight.Bold)
                            Text(room.optString("mode")+" · "+room.optString("channel_id"),color=Color(0xFF9AA4B5),fontSize=9.sp)
                        }
                        Button(onClick={watchLive(room.optString("id"))},enabled=!busy) { Text("Watch") }
                    }
                }
            }
            val groupRooms=rooms.filter { it.optString("mode").startsWith("group_") }
            if(groupRooms.isNotEmpty()) {
                HorizontalDivider(color=Color(0xFF303849))
                Text("Available group calls",fontSize=16.sp,fontWeight=FontWeight.Bold,color=Color.White)
                groupRooms.forEach { room ->
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(room.optString("title","Group call"),color=Color.White,fontWeight=FontWeight.Bold)
                            Text(room.optString("mode"),color=Color(0xFF9AA4B5),fontSize=10.sp)
                        }
                        Button(onClick={joinGroup(room.optString("id"))},enabled=!busy) { Text("Join") }
                    }
                }
            }
        } else {
            val live=roomMode.startsWith("live_")
            val video=roomMode.endsWith("_video")
            Surface(color=Color(0xFF171B25),shape=RoundedCornerShape(14.dp),modifier=Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                    Text(if(live) "LIVE SESSION" else "GROUP CALL",color=Color(0xFFFF6684),fontWeight=FontWeight.Black,fontSize=11.sp)
                    Text(activeRoom?.optString("title","Active room") ?: "Active room",color=Color.White,fontWeight=FontWeight.Bold,fontSize=18.sp)
                    Text("Room ID: $roomId",color=Color(0xFF9AA4B5),fontSize=9.sp)
                    Text(if(isOwner) "Host" else if(isAudience) "Audience" else "Participant",color=Color(0xFF8FE0B0),fontSize=11.sp)
                    OutlinedButton(onClick={
                        val link=(if(live) "genzvid://live/" else "genzvid://room/")+roomId
                        val send=Intent(Intent.ACTION_SEND).apply { type="text/plain"; putExtra(Intent.EXTRA_TEXT,link) }
                        runCatching { context.startActivity(Intent.createChooser(send,"Share GEN Z VID room")) }
                            .onFailure { val clipboard=context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager;clipboard.setPrimaryClip(ClipData.newPlainText("GEN Z VID room link",link));status="Room link copied." }
                    },modifier=Modifier.fillMaxWidth()) { Text("Share room link") }
                }
            }
            if(video && !isAudience) {
                Text("Your camera",color=Color.White,fontWeight=FontWeight.Bold,fontSize=12.sp)
                AndroidView(factory={ctx -> SurfaceView(ctx).also { controller.setupLocalVideo(it) }},modifier=Modifier.fillMaxWidth().height(210.dp).semantics { contentDescription="Local camera preview" })
            }
            if(remoteUids.isNotEmpty()) {
                Text("Participants · ${remoteUids.size}",color=Color.White,fontWeight=FontWeight.Bold,fontSize=12.sp)
                Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                    remoteUids.forEach { uid ->
                        Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                            AndroidView(factory={ctx -> SurfaceView(ctx).also { controller.setupRemoteVideo(uid,it) }},modifier=Modifier.fillMaxWidth().height(170.dp).semantics { contentDescription="Remote participant video for UID $uid" })
                            Text("Participant $uid",color=Color(0xFF9AA4B5),fontSize=10.sp)
                        }
                    }
                }
            }
            Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                OutlinedButton(onClick={micMuted=!micMuted;controller.muteMicrophone(micMuted)},enabled=!isAudience) { Text(if(micMuted) "Unmute mic" else "Mute mic") }
                if(video && !isAudience) OutlinedButton(onClick={cameraMuted=!cameraMuted;controller.muteCamera(cameraMuted)}) { Text(if(cameraMuted) "Camera on" else "Camera off") }
                if(video && !isAudience) OutlinedButton(onClick={controller::switchCamera}) { Text("Flip") }
            }
            if(video && !isAudience) {
                OutlinedButton(onClick={
                    if(screenSharing) {
                        status=controller.stopScreenShare()
                        screenSharing=false
                        context.stopService(Intent(context,AgoraMediaProjectionService::class.java))
                    } else screenCaptureLauncher.launch(projectionManager.createScreenCaptureIntent())
                },modifier=Modifier.fillMaxWidth()) { Text(if(screenSharing) "Stop screen sharing" else "Share screen") }
            }
            if(live && isAudience) {
                Button(onClick={roomAction("request")},enabled=!busy,modifier=Modifier.fillMaxWidth()) { Text("Request to speak") }
                Button(onClick={roomAction("join_speaker")},enabled=!busy,modifier=Modifier.fillMaxWidth()) { Text("Join stage (if approved)") }
            }
            if(live && isOwner) {
                HorizontalDivider(color=Color(0xFF303849))
                Text("Host & co-host controls",color=Color.White,fontWeight=FontWeight.Bold)
                OutlinedTextField(value=cohostHandle,onValueChange={cohostHandle=it},modifier=Modifier.fillMaxWidth(),singleLine=true,label={Text("Co-host channel handle")})
                Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                    Button(onClick={
                        scope.launch { busy=true; try { val r=store.rtcRoomAction("allow_speaker",roomId,handle=cohostHandle);status="Co-host access saved: "+r.optString("saved") } catch(e:Exception){status=e.message ?: "Could not allow co-host"};busy=false }
                    },enabled=!busy && cohostHandle.isNotBlank(),modifier=Modifier.weight(1f)) { Text("Allow co-host") }
                    OutlinedButton(onClick={
                        scope.launch { busy=true; try { store.rtcRoomAction("revoke_speaker",roomId,handle=cohostHandle);status="Co-host access revoked." } catch(e:Exception){status=e.message ?: "Could not revoke co-host"};busy=false }
                    },enabled=!busy && cohostHandle.isNotBlank(),modifier=Modifier.weight(1f)) { Text("Revoke") }
                }
                OutlinedTextField(value=inviteChannels,onValueChange={inviteChannels=it},modifier=Modifier.fillMaxWidth(),minLines=2,label={Text("Invite mutual channel IDs (comma separated, up to 5)")})
                OutlinedButton(onClick={roomAction("invite")},enabled=!busy && inviteChannels.isNotBlank(),modifier=Modifier.fillMaxWidth()) { Text("Invite mutual channels") }
                OutlinedTextField(value=targetChannel,onValueChange={targetChannel=it},modifier=Modifier.fillMaxWidth(),singleLine=true,label={Text("Participant channel ID for moderation")})
                Row(horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                    listOf("promote","demote","mute","unmute","kick").forEach { action ->
                        TextButton(onClick={roomAction(action,targetChannel)},enabled=!busy && targetChannel.isNotBlank()) { Text(action.replaceFirstChar { it.uppercase() },fontSize=9.sp) }
                    }
                }
                HorizontalDivider(color=Color(0xFF303849))
                Text("RTMP / OBS ingest",color=Color.White,fontWeight=FontWeight.Bold)
                OutlinedButton(onClick={
                    scope.launch {
                        busy=true
                        try {
                            val key=store.rtcStreamKey("create",roomId)
                            streamServer=key.optString("server")
                            streamKey=key.optString("streamKey")
                            status="RTMP stream key created. Keep it private."
                        } catch(e:Exception) { status=e.message ?: "Could not create RTMP stream key." }
                        finally { busy=false }
                    }
                },enabled=!busy,modifier=Modifier.fillMaxWidth()) { Text("Create RTMP stream key") }
                if(streamKey.isNotBlank()) {
                    OutlinedTextField(value=streamServer,onValueChange={},readOnly=true,modifier=Modifier.fillMaxWidth(),label={Text("RTMP server")})
                    OutlinedTextField(value=streamKey,onValueChange={},readOnly=true,modifier=Modifier.fillMaxWidth(),label={Text("Private stream key")})
                    Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick={
                            val clipboard=context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(ClipData.newPlainText("RTMP stream key",streamKey))
                            status="Stream key copied."
                        }) { Text("Copy key") }
                        OutlinedButton(onClick={
                            scope.launch { busy=true; try { store.rtcStreamKey("revoke",roomId);streamKey="";streamServer="";status="RTMP stream key revoked." } catch(e:Exception){status=e.message ?: "Could not revoke stream key"};busy=false }
                        },enabled=!busy) { Text("Revoke key") }
                    }
                }
                Button(onClick={roomAction("end")},enabled=!busy,modifier=Modifier.fillMaxWidth(),colors=ButtonDefaults.buttonColors(containerColor=Color(0xFFB52E4C))) { Text("End live broadcast") }
            }
            OutlinedButton(onClick={leaveRoom()},enabled=!busy,modifier=Modifier.fillMaxWidth()) { Text("Leave room") }
        }

        if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        Text(status,color=if(status.contains("failed",true)||status.contains("could not",true)||status.contains("error",true)) Color(0xFFFF9BAF) else Color(0xFF8FE0B0),fontSize=11.sp)
        Text("Live rooms use channel visibility for public discovery. Group calls allow up to six active participants; live rooms support host, audience, approved speakers, co-host moderation and RTMP key controls. Actual media connection is handled by Agora RTC, not by a placeholder session record.",color=Color(0xFF9AA4B5),fontSize=10.sp)
    }
}
