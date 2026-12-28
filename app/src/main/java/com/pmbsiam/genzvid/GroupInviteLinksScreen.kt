package com.pmbsiam.genzvid

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

@Composable
internal fun GroupInviteLinksScreen(store:SupabaseStore,modifier:Modifier=Modifier,initialInviteToken:String="") {
    val context=LocalContext.current
    val scope= rememberCoroutineScope()
    var groups by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var roomId by remember { mutableStateOf("") }
    var invites by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var expiresSeconds by remember { mutableIntStateOf(86400) }
    var maxUses by remember { mutableIntStateOf(1) }
    var joinToken by remember { mutableStateOf("") }
    var createdLink by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("Loading group chats…") }

    fun loadInvites(id:String) {
        if(id.isBlank()) return
        scope.launch {
            busy=true
            try {
                val rows=store.listGroupInvites(id)
                invites=(0 until rows.length()).mapNotNull { rows.optJSONObject(it) }
                status="Loaded "+invites.size+" invite record(s)."
            } catch(e:Exception) { status=e.message ?: "Only the group owner can manage invite links." }
            finally { busy=false }
        }
    }

    fun acceptToken(token:String) {
        val normalized=token.trim().lowercase()
        if(normalized.isBlank() || busy) return
        scope.launch {
            busy=true
            try {
                val result=store.acceptGroupInvite(normalized)
                status=if(result.optBoolean("already_member")) "This channel is already a member of the group." else "Successfully joined the group chat."
                joinToken=""
            } catch(e:Exception) { status=e.message ?: "Invite could not be accepted." }
            finally { busy=false }
        }
    }

    LaunchedEffect(Unit) {
        try {
            val rows=store.rtcGroupChats()
            groups=(0 until rows.length()).mapNotNull { rows.optJSONObject(it) }
            status=if(groups.isEmpty()) "No group chats available to this channel." else "Select a group chat you own to create or manage invite links."
        } catch(e:Exception) { status=e.message ?: "Group chats could not load." }
    }
    LaunchedEffect(initialInviteToken) {
        if(initialInviteToken.matches(Regex("^[0-9a-fA-F]{64}$"))) {
            joinToken=initialInviteToken
            delay(350)
            acceptToken(initialInviteToken)
        }
    }

    Column(modifier.fillMaxSize().background(Color(0xFF090B12))) {
        Column(Modifier.padding(horizontal=16.dp,vertical=12.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
            Text("Group invite links",fontSize=24.sp,fontWeight=FontWeight.Black,color=Color.White)
            Text("One-time 32-byte tokens with server-enforced expiry, use limits, revocation and transactional membership creation.",fontSize=11.sp,color=Color(0xFF9AA4B5))
            Text(status,color=Color(0xFFFFB7C5),fontSize=11.sp)
            if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        LazyColumn(contentPadding=PaddingValues(horizontal=14.dp,vertical=6.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
            item {
                Surface(color=Color(0xFF171B25),shape=RoundedCornerShape(14.dp),modifier=Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(13.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                        Text("Choose group chat",color=Color.White,fontWeight=FontWeight.Bold)
                        groups.take(20).forEach { group ->
                            FilterChip(selected=roomId==group.optString("id"),onClick={
                                roomId=group.optString("id")
                                loadInvites(roomId)
                            },label={Text(group.optString("name","Group chat"),fontSize=10.sp)})
                        }
                        OutlinedTextField(value=roomId,onValueChange={roomId=it.trim()},modifier=Modifier.fillMaxWidth(),singleLine=true,label={Text("Group chat ID")})
                        Text("Link expiry",color=Color(0xFFFF9BAF),fontSize=11.sp,fontWeight=FontWeight.Bold)
                        Row(horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                            listOf(3600 to "1 hour",86400 to "1 day",604800 to "7 days",2592000 to "30 days").forEach { (seconds,label) ->
                                FilterChip(selected=expiresSeconds==seconds,onClick={expiresSeconds=seconds},label={Text(label,fontSize=9.sp)})
                            }
                        }
                        Text("Maximum uses",color=Color(0xFFFF9BAF),fontSize=11.sp,fontWeight=FontWeight.Bold)
                        Row(horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                            listOf(1,5,20,100).forEach { count ->
                                FilterChip(selected=maxUses==count,onClick={maxUses=count},label={Text(count.toString(),fontSize=9.sp)})
                            }
                        }
                        Button(onClick={
                            scope.launch {
                                busy=true
                                try {
                                    val result=store.createGroupInvite(roomId,expiresSeconds,maxUses)
                                    val token=result.optString("token")
                                    createdLink="genzvid://invite/"+token
                                    joinToken=token
                                    status="Invite link created. Share it before it expires or reaches its use limit."
                                    val rows=store.listGroupInvites(roomId)
                                    invites=(0 until rows.length()).mapNotNull { rows.optJSONObject(it) }
                                } catch(e:Exception) { status=e.message ?: "Only the group owner can create an invite." }
                                finally { busy=false }
                            }
                        },enabled=!busy && roomId.isNotBlank(),modifier=Modifier.fillMaxWidth()) { Text("Create invite link") }
                        if(createdLink.isNotBlank()) {
                            OutlinedTextField(value=createdLink,onValueChange={},readOnly=true,modifier=Modifier.fillMaxWidth(),label={Text("Shareable invite link")})
                            Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                                OutlinedButton(onClick={
                                    val clipboard=context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    clipboard.setPrimaryClip(ClipData.newPlainText("GEN Z VID group invite",createdLink))
                                    status="Invite link copied."
                                },modifier=Modifier.weight(1f)) { Text("Copy link") }
                                Button(onClick={
                                    val send=Intent(Intent.ACTION_SEND).apply { type="text/plain";putExtra(Intent.EXTRA_TEXT,createdLink) }
                                    context.startActivity(Intent.createChooser(send,"Share group invite"))
                                },modifier=Modifier.weight(1f)) { Text("Share") }
                            }
                        }
                    }
                }
            }
            item {
                Surface(color=Color(0xFF171B25),shape=RoundedCornerShape(14.dp),modifier=Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(13.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                        Text("Join with invite code",color=Color.White,fontWeight=FontWeight.Bold)
                        OutlinedTextField(value=joinToken,onValueChange={joinToken=it.trim().lowercase()},modifier=Modifier.fillMaxWidth(),singleLine=true,label={Text("64-character invite token")})
                        Button(onClick={acceptToken(joinToken)},enabled=!busy && joinToken.length==64,modifier=Modifier.fillMaxWidth()) { Text("Join group") }
                    }
                }
            }
            if(invites.isNotEmpty()) {
                item { Text("Existing invite links",color=Color.White,fontWeight=FontWeight.Bold,fontSize=16.sp) }
                items(invites,key={it.optString("token_hash")}) { invite ->
                    Surface(color=Color(0xFF171B25),shape=RoundedCornerShape(12.dp),modifier=Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(11.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)) {
                                Text(invite.optInt("uses").toString()+" / "+invite.optInt("max_uses")+" uses",color=Color.White,fontWeight=FontWeight.Bold,fontSize=12.sp)
                                Text("Expires: "+invite.optString("expires_at"),color=Color(0xFF9AA4B5),fontSize=9.sp)
                                Text(if(invite.optBoolean("revoked")) "Revoked" else "Active",color=if(invite.optBoolean("revoked")) Color(0xFFFF9BAF) else Color(0xFF8FE0B0),fontSize=10.sp)
                            }
                            OutlinedButton(onClick={
                                scope.launch {
                                    busy=true
                                    try {
                                        store.revokeGroupInvite(invite.optString("token_hash"))
                                        loadInvites(roomId)
                                        status="Invite link revoked."
                                    } catch(e:Exception) { status=e.message ?: "Could not revoke invite." }
                                    finally { busy=false }
                                }
                            },enabled=!busy && !invite.optBoolean("revoked")) { Text("Revoke") }
                        }
                    }
                }
            }
        }
    }
}
