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

@Composable
internal fun CreatorAnalyticsScreen(store:SupabaseStore,modifier:Modifier=Modifier) {
    val scope= rememberCoroutineScope()
    var metrics by remember { mutableStateOf<List<ViewerMetric>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("Loading channel analytics…") }

    fun refresh() {
        if(busy) return
        scope.launch {
            busy=true
            message="Loading channel analytics…"
            try {
                metrics=store.creatorUniqueViewerMetrics()
                message=if(metrics.isEmpty()) "No video, short or audio analytics are available yet." else "Loaded \${metrics.size} published item(s)."
            } catch(e:Exception) { message=e.message ?: "Analytics could not load." }
            finally { busy=false }
        }
    }
    LaunchedEffect(Unit) { refresh() }

    Column(modifier.fillMaxSize().background(Color(0xFF090B12))) {
        Column(Modifier.padding(horizontal=16.dp,vertical=12.dp),verticalArrangement=Arrangement.spacedBy(5.dp)) {
            Text("Creator analytics",fontSize=24.sp,fontWeight=FontWeight.Black,color=Color.White)
            Text("Per-video unique viewer records, plays and watch time from your channel data.",fontSize=11.sp,color=Color(0xFF9AA4B5))
            Button(onClick={refresh()},enabled=!busy,modifier=Modifier.fillMaxWidth()) { Text(if(busy) "Refreshing…" else "Refresh analytics") }
            if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            Text(message,color=Color(0xFFFFB7C5),fontSize=11.sp)
        }
        LazyColumn(contentPadding=PaddingValues(horizontal=14.dp,vertical=6.dp),verticalArrangement=Arrangement.spacedBy(9.dp)) {
            items(metrics,key={it.post.id}) { metric ->
                Surface(color=Color(0xFF171B25),shape=RoundedCornerShape(14.dp),modifier=Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(13.dp),verticalArrangement=Arrangement.spacedBy(7.dp)) {
                        Text(metric.post.title.ifBlank { "Untitled \${metric.post.kind}" },color=Color.White,fontWeight=FontWeight.Bold,fontSize=14.sp)
                        Text(metric.post.kind.uppercase(),color=Color(0xFFFF9BAF),fontSize=9.sp,fontWeight=FontWeight.Bold)
                        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                            Column {
                                Text(metric.uniqueViewers.toString(),color=Color.White,fontSize=20.sp,fontWeight=FontWeight.Black)
                                Text("Unique viewer records",color=Color(0xFF9AA4B5),fontSize=10.sp)
                            }
                            Column {
                                Text(metric.plays.toString(),color=Color.White,fontSize=20.sp,fontWeight=FontWeight.Black)
                                Text("Plays",color=Color(0xFF9AA4B5),fontSize=10.sp)
                            }
                            Column {
                                val mins=metric.watchSeconds/60
                                Text(if(mins>=60) "\${mins/60}h \${mins%60}m" else "\${mins}m",color=Color.White,fontSize=20.sp,fontWeight=FontWeight.Black)
                                Text("Watch time",color=Color(0xFF9AA4B5),fontSize=10.sp)
                            }
                        }
                        if(metric.audienceCountries.isNotEmpty() || metric.audienceRegions.isNotEmpty() || metric.audienceContinents.isNotEmpty()) {
                            Text("Audience locations · coarse estimates",color=Color(0xFFFF9BAF),fontSize=10.sp,fontWeight=FontWeight.Bold)
                            if(metric.audienceCountries.isNotEmpty()) Text("Countries: "+metric.audienceCountries.joinToString(" · ") { it.first+" "+it.second },color=Color.White,fontSize=11.sp)
                            if(metric.audienceRegions.isNotEmpty()) Text("Regions: "+metric.audienceRegions.joinToString(" · ") { it.first+" "+it.second },color=Color(0xFFB8C1D0),fontSize=10.sp)
                            if(metric.audienceContinents.isNotEmpty()) Text("Continents: "+metric.audienceContinents.joinToString(" · ") { it.first+" "+it.second },color=Color(0xFFB8C1D0),fontSize=10.sp)
                        }
                    }
                }
            }
            item {
                Text("Unique viewers are distinct signed-in viewer IDs per video. Country, region and continent are coarse server-derived estimates, never GPS or precise location.",color=Color(0xFF9AA4B5),fontSize=10.sp,modifier=Modifier.padding(vertical=8.dp))
            }
        }
    }
}
