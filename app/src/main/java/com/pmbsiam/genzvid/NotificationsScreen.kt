package com.pmbsiam.genzvid

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun NotificationsScreen(
    notices:List<NoticeItem>,
    status:String,
    onBack:()->Unit,
    onRefresh:()->Unit,
    modifier:Modifier=Modifier
) {
    val context=LocalContext.current
    val prefs=remember { context.getSharedPreferences("genzvid_notice_read",Context.MODE_PRIVATE) }
    var filter by remember { mutableStateOf("All") }
    var unreadOnly by remember { mutableStateOf(false) }
    var revision by remember { mutableIntStateOf(0) }
    val categories=listOf("All","video","short","audio","image","community","status","mention")
    val visible=remember(notices,filter,unreadOnly,revision) {
        notices.filter { notice ->
            (filter=="All" || notice.kind.equals(filter,true)) &&
            (!unreadOnly || !prefs.getBoolean(notice.kind+":"+notice.id,false))
        }
    }
    Column(modifier.fillMaxSize().background(Color(0xFF090B12))) {
        Row(Modifier.fillMaxWidth().padding(horizontal=12.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically) {
            TextButton(onClick=onBack) { Text("‹ Back",color=Color(0xFFFF6684)) }
            Text("Notifications",fontSize=22.sp,fontWeight=FontWeight.Black,color=Color.White)
            Spacer(Modifier.weight(1f))
            IconButton(onClick=onRefresh) { Icon(Icons.Filled.Refresh,"Refresh notifications",tint=Color.White) }
        }
        if(status.isNotBlank()) Text(status,color=Color(0xFF9AA4B5),fontSize=11.sp,modifier=Modifier.padding(horizontal=16.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal=12.dp),verticalAlignment=Alignment.CenterVertically) {
            Text("${visible.size} updates",color=Color(0xFF9AA4B5),fontSize=12.sp)
            Spacer(Modifier.weight(1f))
            TextButton(onClick={
                prefs.edit().apply { notices.forEach { putBoolean(it.kind+":"+it.id,true) } }.apply()
                revision++
            },enabled=notices.isNotEmpty()) { Text("Mark all read",fontSize=10.sp) }
            Row(verticalAlignment=Alignment.CenterVertically) {
                Text("Unread only",color=Color.White,fontSize=12.sp)
                Switch(checked=unreadOnly,onCheckedChange={unreadOnly=it})
            }
        }
        androidx.compose.foundation.lazy.LazyRow(
            contentPadding=PaddingValues(horizontal=12.dp),
            horizontalArrangement=Arrangement.spacedBy(6.dp)
        ) {
            items(categories) { option ->
                FilterChip(selected=filter==option,onClick={filter=option},label={Text(option.replaceFirstChar { it.uppercase() },fontSize=11.sp)})
            }
        }
        if(notices.isEmpty()) {
            Column(Modifier.fillMaxWidth().weight(1f).padding(24.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
                Icon(Icons.Filled.Notifications,null,tint=Color(0xFFFF6684),modifier=Modifier.size(42.dp))
                Text("No subscription updates",color=Color.White,fontWeight=FontWeight.Bold)
                Text("Followed-channel posts and mentions will appear here when available.",color=Color(0xFF9AA4B5),fontSize=12.sp)
                OutlinedButton(onClick=onRefresh) { Text("Refresh") }
            }
        } else {
            LazyColumn(
                modifier=Modifier.weight(1f),
                contentPadding=PaddingValues(start=12.dp,end=12.dp,bottom=24.dp,top=8.dp),
                verticalArrangement=Arrangement.spacedBy(8.dp)
            ) {
                items(visible,key={it.kind+":"+it.id}) { notice ->
                    val key=notice.kind+":"+notice.id
                    val read=prefs.getBoolean(key,false)
                    Surface(color=Color(0xFF171B25),shape=RoundedCornerShape(14.dp),modifier=Modifier.fillMaxWidth().clickable {
                        prefs.edit().putBoolean(key,true).apply();revision++
                    }) {
                        Row(Modifier.padding(14.dp),verticalAlignment=Alignment.CenterVertically) {
                            Box(Modifier.size(9.dp).background(if(read) Color(0xFF555D6B) else Color(0xFFFF315B),RoundedCornerShape(50)))
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                                Text(notice.title,color=Color.White,fontWeight=if(read) FontWeight.Normal else FontWeight.Bold,fontSize=14.sp)
                                Text(notice.subtitle,color=Color(0xFF9AA4B5),fontSize=11.sp)
                                Text(notice.kind.uppercase(),color=Color(0xFFFF9BAF),fontSize=9.sp,fontWeight=FontWeight.Bold)
                            }
                            TextButton(onClick={prefs.edit().putBoolean(key,!read).apply();revision++}) {
                                Text(if(read) "Unread" else "Read",fontSize=10.sp)
                            }
                        }
                    }
                }
                if(visible.isEmpty()) item { Text("No updates match this filter.",color=Color(0xFF9AA4B5),modifier=Modifier.padding(18.dp)) }
            }
        }
    }
}
