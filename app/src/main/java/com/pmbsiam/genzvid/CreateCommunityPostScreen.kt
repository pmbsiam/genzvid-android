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
import kotlinx.coroutines.launch
import org.json.JSONObject

@Composable
internal fun CreateCommunityPostScreen(store:SupabaseStore,modifier:Modifier=Modifier) {
    val scope= rememberCoroutineScope()
    var text by remember { mutableStateOf("") }
    var queued by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("Write a community post. @mentions notify matching channels.") }

    fun refreshQueue() {
        val rows=store.queuedTextPosts()
        queued=(0 until rows.length()).mapNotNull { rows.optJSONObject(it) }
    }

    fun syncQueue() {
        if(busy) return
        scope.launch {
            busy=true
            try {
                val count=store.syncQueuedTextPosts()
                status=if(count>0) "Published "+count+" queued post(s)." else "No queued posts were ready to publish."
                refreshQueue()
            } catch(e:Exception) { status=e.message ?: "Queued posts could not sync." }
            finally { busy=false }
        }
    }

    LaunchedEffect(Unit) {
        refreshQueue()
        syncQueue()
    }

    Column(modifier.fillMaxSize().background(Color(0xFF090B12)).padding(16.dp),verticalArrangement=Arrangement.spacedBy(11.dp)) {
        Text("Create community post",fontSize=23.sp,fontWeight=FontWeight.Black,color=Color.White)
        Text("Text posts publish to your public channel feed. @handles are resolved to channels and receive mention notifications.",fontSize=11.sp,color=Color(0xFF9AA4B5))
        OutlinedTextField(value=text,onValueChange={text=it.take(20000)},modifier=Modifier.fillMaxWidth().weight(1f,false),minLines=6,
            label={Text("What's happening?")},placeholder={Text("Write your post… use @handle to mention a channel.")})
        Text(text.length.toString()+" / 20,000 characters",color=Color(0xFF9AA4B5),fontSize=10.sp)
        Row(horizontalArrangement=Arrangement.spacedBy(7.dp)) {
            Button(onClick={
                if(busy || text.isBlank()) return@Button
                scope.launch {
                    busy=true
                    try {
                        val id=store.publishTextPost(text)
                        text=""
                        status="Post published successfully · "+id
                    } catch(e:Exception) { status=e.message ?: "Post could not publish. You can queue it for later." }
                    finally { busy=false;refreshQueue() }
                }
            },enabled=!busy && text.isNotBlank(),modifier=Modifier.weight(1f)) { Text("Publish now") }
            OutlinedButton(onClick={
                if(busy || text.isBlank()) return@OutlinedButton
                runCatching { store.queueTextPost(text);text="";status="Post saved to encrypted offline queue.";refreshQueue() }
                    .onFailure { status=it.message ?: "Could not queue post." }
            },enabled=!busy && text.isNotBlank(),modifier=Modifier.weight(1f)) { Text("Queue offline") }
        }
        OutlinedButton(onClick={syncQueue()},enabled=!busy && queued.isNotEmpty(),modifier=Modifier.fillMaxWidth()) {
            Text("Sync queued posts ("+queued.size+")")
        }
        Text(status,color=if(status.contains("could not",true)||status.contains("failed",true)) Color(0xFFFF9BAF) else Color(0xFF8FE0B0),fontSize=11.sp)
        if(queued.isNotEmpty()) {
            Text("Pending posts",color=Color.White,fontWeight=FontWeight.Bold,fontSize=14.sp)
            LazyColumn(Modifier.weight(0.8f),verticalArrangement=Arrangement.spacedBy(7.dp)) {
                items(queued,key={it.optString("id")}) { item ->
                    Surface(color=Color(0xFF171B25),shape=RoundedCornerShape(10.dp),modifier=Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(10.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                            Text(item.optString("text").take(180),color=Color.White,fontSize=12.sp)
                            Text("Waiting for network · "+item.optString("id"),color=Color(0xFF9AA4B5),fontSize=9.sp)
                        }
                    }
                }
            }
        }
    }
}
