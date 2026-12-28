package com.pmbsiam.genzvid

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

@Composable
internal fun AccountSwitcherScreen(
    store:SupabaseStore,
    onSwitched:(ChannelProfile)->Unit,
    modifier:Modifier=Modifier
) {
    val scope= rememberCoroutineScope()
    var channels by remember { mutableStateOf<List<ChannelProfile>>(emptyList()) }
    var active by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Loading channels…") }
    var busy by remember { mutableStateOf(false) }
    fun refresh() {
        scope.launch {
            busy=true
            try {
                channels=store.ownedChannels()
                active=store.myChannelProfile()?.id.orEmpty()
                status=if(channels.isEmpty()) "No channels are linked to this account." else "${channels.size} channel(s) available"
            } catch(e:Exception) { status=e.message ?: "Could not load channels" }
            busy=false
        }
    }
    LaunchedEffect(Unit) { refresh() }
    Column(modifier.fillMaxSize().background(Color(0xFF090B12)).padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
        Text("Switch account / channel",fontSize=24.sp,fontWeight=FontWeight.Black,color=Color.White)
        Text("Choose another channel owned by your signed-in GEN Z VID account. This does not sign into a different email account.",fontSize=12.sp,color=Color(0xFF9AA4B5))
        Text(status,color=Color(0xFFFF9BAF),fontSize=12.sp)
        LazyColumn(verticalArrangement=Arrangement.spacedBy(8.dp)) {
            items(channels,key={it.id}) { channel ->
                Surface(color=Color(0xFF171B25),shape=RoundedCornerShape(14.dp),modifier=Modifier.fillMaxWidth().clickable(enabled=!busy && channel.id!=active) {
                    scope.launch {
                        busy=true
                        try {
                            store.switchActiveChannel(channel.id)
                            active=channel.id
                            status="Active channel changed to ${channel.name}"
                            onSwitched(channel)
                        } catch(e:Exception) { status=e.message ?: "Could not switch channel" }
                        busy=false
                    }
                }) {
                    Row(Modifier.padding(14.dp),verticalAlignment=Alignment.CenterVertically) {
                        Box(Modifier.size(42.dp).background(Color(0xFF303849),CircleShape),Alignment.Center) {
                            Text(channel.name.take(1).uppercase(),color=Color.White,fontWeight=FontWeight.Bold)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(channel.name,color=Color.White,fontWeight=FontWeight.Bold)
                            Text(channel.handle.ifBlank { channel.id },color=Color(0xFF9AA4B5),fontSize=11.sp)
                        }
                        if(channel.id==active) Text("ACTIVE",color=Color(0xFF70D6A0),fontWeight=FontWeight.Bold,fontSize=10.sp)
                        else Text("Switch",color=Color(0xFFFF6684),fontWeight=FontWeight.Bold,fontSize=12.sp)
                    }
                }
            }
        }
        OutlinedButton(onClick={refresh()},enabled=!busy,modifier=Modifier.fillMaxWidth()) { Text("Refresh channels") }
    }
}
