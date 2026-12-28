package com.pmbsiam.genzvid

import androidx.compose.foundation.background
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
internal fun CloseFriendsScreen(store:SupabaseStore,modifier:Modifier=Modifier) {
    val scope= rememberCoroutineScope()
    var entries by remember { mutableStateOf<List<CloseFriendEntry>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("Loading mutual connections…") }

    fun refresh() {
        if(busy) return
        scope.launch {
            busy=true
            try {
                entries=store.closeFriendCandidates()
                message=if(entries.isEmpty()) "No mutual connections found. Both channels must follow each other first." else "Select which mutual connections belong on your Close Friends list."
            } catch(e:Exception) { message=e.message ?: "Close Friends could not load." }
            finally { busy=false }
        }
    }
    LaunchedEffect(Unit) { refresh() }

    Column(modifier.fillMaxSize().background(Color(0xFF090B12))) {
        Column(Modifier.padding(horizontal=16.dp,vertical=12.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
            Text("Close Friends",fontSize=24.sp,fontWeight=FontWeight.Black,color=Color.White)
            Text("Only mutual connections can be added. Database access rules validate ownership and mutual-follow status on every change.",fontSize=11.sp,color=Color(0xFF9AA4B5))
            Button(onClick={refresh()},enabled=!busy,modifier=Modifier.fillMaxWidth()) { Text(if(busy) "Refreshing…" else "Refresh mutual connections") }
            if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            Text(message,color=Color(0xFFFFB7C5),fontSize=11.sp)
        }
        LazyColumn(contentPadding=PaddingValues(horizontal=14.dp,vertical=6.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            items(entries,key={it.channel.id}) { entry ->
                Surface(color=Color(0xFF171B25),shape=RoundedCornerShape(14.dp),modifier=Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(13.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                        Surface(color=Color(0xFF303849),shape=CircleShape,modifier=Modifier.size(42.dp)) {
                            Box(contentAlignment=Alignment.Center) {
                                Text(entry.channel.name.take(1).uppercase(),color=Color.White,fontWeight=FontWeight.Bold)
                            }
                        }
                        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)) {
                            Text(entry.channel.name,color=Color.White,fontWeight=FontWeight.Bold)
                            Text(entry.channel.handle.ifBlank { entry.channel.id },color=Color(0xFF9AA4B5),fontSize=10.sp)
                        }
                        Column(horizontalAlignment=Alignment.End) {
                            Text(if(entry.selected) "CLOSE FRIEND" else "ADD",color=if(entry.selected) Color(0xFF8FE0B0) else Color(0xFFFF9BAF),fontSize=9.sp,fontWeight=FontWeight.Bold)
                            Switch(checked=entry.selected,onCheckedChange={enabled ->
                                scope.launch {
                                    busy=true
                                    try {
                                        store.setCloseFriend(entry.channel.id,enabled)
                                        entries=entries.map { if(it.channel.id==entry.channel.id) it.copy(selected=enabled) else it }
                                        message=if(enabled) "Added \${entry.channel.name} to Close Friends." else "Removed \${entry.channel.name} from Close Friends."
                                    } catch(e:Exception) { message=e.message ?: "Close Friends update failed." }
                                    finally { busy=false }
                                }
                            },enabled=!busy)
                        }
                    }
                }
            }
        }
    }
}
