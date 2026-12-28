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
internal fun ModerationScreen(store:SupabaseStore,modifier:Modifier=Modifier) {
    val scope= rememberCoroutineScope()
    var reports by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var notes by remember { mutableStateOf<Map<String,String>>(emptyMap()) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("Loading report queue…") }

    fun refresh() {
        if(busy) return
        scope.launch {
            busy=true
            try {
                val result=store.moderationReports()
                reports=(0 until result.length()).mapNotNull { result.optJSONObject(it) }
                status=if(reports.isEmpty()) "No reports are visible to this account." else "Loaded ${reports.size} report(s). Moderator actions are protected by database RLS."
            } catch(e:Exception) { status=e.message ?: "Report queue unavailable. Moderator role and MFA may be required." }
            finally { busy=false }
        }
    }

    fun act(id:String,next:String) {
        if(busy) return
        scope.launch {
            busy=true
            try {
                store.moderateReport(id,next,notes[id].orEmpty())
                status="Report ${next}."
                val result=store.moderationReports()
                reports=(0 until result.length()).mapNotNull { result.optJSONObject(it) }
            } catch(e:Exception) { status=e.message ?: "Moderation action was rejected by access policy." }
            finally { busy=false }
        }
    }

    LaunchedEffect(Unit) { refresh() }

    Column(modifier.fillMaxSize().background(Color(0xFF090B12))) {
        Column(Modifier.padding(horizontal=16.dp,vertical=12.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
            Text("Human moderation",fontSize=24.sp,fontWeight=FontWeight.Black,color=Color.White)
            Text("Review user-submitted reports. Only accounts granted the moderator role by the backend can change report status.",fontSize=11.sp,color=Color(0xFF9AA4B5))
            Text(status,color=Color(0xFFFFB7C5),fontSize=11.sp)
            Button(onClick={refresh()},enabled=!busy,modifier=Modifier.fillMaxWidth()) { Text("Refresh queue") }
            if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        LazyColumn(contentPadding=PaddingValues(horizontal=14.dp,vertical=6.dp),verticalArrangement=Arrangement.spacedBy(9.dp)) {
            items(reports,key={it.optString("id")}) { report ->
                val id=report.optString("id")
                Surface(color=Color(0xFF171B25),shape=RoundedCornerShape(14.dp),modifier=Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(13.dp),verticalArrangement=Arrangement.spacedBy(7.dp)) {
                        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                            Text(report.optString("reason"),color=Color(0xFFFF9BAF),fontWeight=FontWeight.Bold,fontSize=12.sp)
                            Text(report.optString("status").uppercase(),color=Color.White,fontSize=9.sp,fontWeight=FontWeight.Bold)
                        }
                        Text("Content ID: "+report.optString("content_id"),color=Color.White,fontSize=11.sp)
                        Text(report.optString("details"),color=Color(0xFFB8C1D0),fontSize=12.sp)
                        OutlinedTextField(value=notes[id] ?: report.optString("moderator_note"),onValueChange={value->notes=notes+(id to value.take(2000))},modifier=Modifier.fillMaxWidth(),minLines=2,label={Text("Moderator note")})
                        Row(horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                            OutlinedButton(onClick={act(id,"reviewing")},enabled=!busy) { Text("Review") }
                            Button(onClick={act(id,"resolved")},enabled=!busy) { Text("Resolve") }
                            OutlinedButton(onClick={act(id,"dismissed")},enabled=!busy) { Text("Dismiss") }
                        }
                    }
                }
            }
        }
    }
}
