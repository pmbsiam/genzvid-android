package com.pmbsiam.genzvid

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import java.io.File

fun queueGenZVidDownload(context:Context,url:String,title:String):Long {
    val uri=Uri.parse(url)
    require(uri.scheme=="https" && !uri.host.isNullOrBlank()) { "Only secure HTTPS media links can be downloaded." }
    val safeTitle=title.lowercase().replace(Regex("[^a-z0-9._-]+"),"_").trim('_').take(60).ifBlank { "genzvid_media" }
    val extension=uri.lastPathSegment?.substringAfterLast('.', "")?.takeIf { it.matches(Regex("[A-Za-z0-9]{2,5}")) } ?: "mp4"
    val fileName="$safeTitle.$extension"
    val request=DownloadManager.Request(uri)
        .setTitle(title.ifBlank { "GEN Z VID media" })
        .setDescription("Downloading to GEN Z VID app storage")
        .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
        .setAllowedOverMetered(true)
        .setAllowedOverRoaming(false)
        .setDestinationInExternalFilesDir(context,Environment.DIRECTORY_DOWNLOADS,fileName)
    val manager=context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
    return manager.enqueue(request)
}

@Composable
fun SearchScreen(posts:List<PostItem>,onOpen:(PostItem)->Unit,modifier:Modifier=Modifier) {
    val context=LocalContext.current
    val prefs=remember { context.getSharedPreferences("genzvid_search",Context.MODE_PRIVATE) }
    val settingsPrefs=remember { context.getSharedPreferences("genzvid_settings",Context.MODE_PRIVATE) }
    var query by remember { mutableStateOf("") }
    val history= remember { mutableStateListOf<String>().apply {
        addAll(prefs.getStringSet("history", emptySet()).orEmpty().toList().take(12))
    } }
    fun saveSearch(value:String) {
        val clean=value.trim()
        if(clean.isBlank() || !settingsPrefs.getBoolean("search_history",false)) return
        history.remove(clean)
        history.add(0,clean)
        while(history.size>12) history.removeAt(history.lastIndex)
        prefs.edit().putStringSet("history",history.toSet()).apply()
    }
    val filtered=remember(posts,query) {
        if(query.isBlank()) posts else posts.filter {
            "${it.title} ${it.body} ${it.author} ${it.kind} ${it.category}".contains(query.trim(),true)
        }
    }
    Column(modifier.fillMaxSize().background(Color(0xFF090B12))) {
        Text("Search GEN Z VID",fontSize=24.sp,fontWeight=FontWeight.Black,color=Color.White,modifier=Modifier.padding(horizontal=16.dp,vertical=12.dp))
        OutlinedTextField(
            value=query,onValueChange={query=it},singleLine=true,
            modifier=Modifier.fillMaxWidth().padding(horizontal=14.dp),
            leadingIcon={Icon(Icons.Filled.Search,null)},
            label={Text("Search videos, creators and posts")},
            keyboardOptions=KeyboardOptions(imeAction=ImeAction.Search),
            keyboardActions=KeyboardActions(onSearch={saveSearch(query)})
        )
        if(!settingsPrefs.getBoolean("search_history",false)) {
            Text("Search history is off. Enable it in Settings → Privacy to save recent searches on this device.",color=Color(0xFF9AA4B5),fontSize=10.sp,modifier=Modifier.padding(horizontal=16.dp,vertical=6.dp))
        }
        if(settingsPrefs.getBoolean("search_history",false) && history.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().padding(start=14.dp,end=8.dp,top=8.dp),verticalAlignment=Alignment.CenterVertically) {
                Text("Recent searches",color=Color(0xFF9AA4B5),fontSize=11.sp,modifier=Modifier.weight(1f))
                TextButton(onClick={history.clear();prefs.edit().remove("history").apply()}) { Text("Clear history",fontSize=10.sp) }
            }
            androidx.compose.foundation.lazy.LazyRow(
                contentPadding=PaddingValues(horizontal=12.dp),
                horizontalArrangement=Arrangement.spacedBy(6.dp)
            ) {
                items(history) { item ->
                    FilterChip(selected=query==item,onClick={query=item},label={Text(item,maxLines=1,fontSize=10.sp)})
                }
            }
        }
        Text("${filtered.size} results from loaded feed",color=Color(0xFF9AA4B5),fontSize=11.sp,modifier=Modifier.padding(16.dp))
        if(filtered.isEmpty()) {
            Text(if(posts.isEmpty()) "Load the feed after signing in to search your content." else "No matching results.",color=Color.White,modifier=Modifier.padding(18.dp))
        } else {
            LazyColumn(contentPadding=PaddingValues(horizontal=12.dp,vertical=4.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                items(filtered,key={it.id}) { post ->
                    Surface(color=Color(0xFF171B25),shape=RoundedCornerShape(14.dp),modifier=Modifier.fillMaxWidth().clickable {
                        saveSearch(query);onOpen(post)
                    }) {
                        Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                            Text(post.title.ifBlank { "Untitled ${post.kind}" },color=Color.White,fontWeight=FontWeight.Bold,fontSize=14.sp)
                            Text(post.author+" · "+post.kind,color=Color(0xFFFF9BAF),fontSize=11.sp)
                            if(post.body.isNotBlank() && post.body!=post.title) PostRichText(post.body,color=Color(0xFF9AA4B5),fontSize=12.sp,maxLines=2)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DownloadsScreen(modifier:Modifier=Modifier) {
    val context=LocalContext.current
    var url by remember { mutableStateOf("") }
    var title by remember { mutableStateOf("GEN Z VID media") }
    var status by remember { mutableStateOf("") }
    var files by remember { mutableStateOf(emptyList<File>()) }
    fun refreshFiles() {
        files=context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)?.listFiles()?.filter { it.isFile }?.sortedByDescending { it.lastModified() } ?: emptyList()
    }
    LaunchedEffect(Unit) { refreshFiles() }
    Column(modifier.fillMaxSize().background(Color(0xFF090B12)).padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
        Text("Downloads",fontSize=25.sp,fontWeight=FontWeight.Black,color=Color.White)
        Text("Save an HTTPS media URL to this app's private Downloads folder.",fontSize=12.sp,color=Color(0xFF9AA4B5))
        OutlinedTextField(value=title,onValueChange={title=it},label={Text("File name")},singleLine=true,modifier=Modifier.fillMaxWidth())
        OutlinedTextField(value=url,onValueChange={url=it},label={Text("Media URL (HTTPS)")},modifier=Modifier.fillMaxWidth(),minLines=2)
        Button(onClick={
            try {
                val id=queueGenZVidDownload(context,url.trim(),title.trim())
                status="Download queued · ID $id"
                url=""
            } catch(e:Exception) { status=e.message ?: "Download could not start" }
        },enabled=url.startsWith("https://"),modifier=Modifier.fillMaxWidth()) {
            Icon(Icons.Filled.Download,null);Spacer(Modifier.width(8.dp));Text("Download media")
        }
        Row(verticalAlignment=Alignment.CenterVertically) {
            Text("Saved files · ${files.size}",color=Color.White,fontWeight=FontWeight.Bold,modifier=Modifier.weight(1f))
            TextButton(onClick={refreshFiles()}) { Text("Refresh") }
        }
        if(status.isNotBlank()) Text(status,color=Color(0xFFFFB7C5),fontSize=11.sp)
        LazyColumn(verticalArrangement=Arrangement.spacedBy(7.dp)) {
            items(files,key={it.absolutePath}) { file ->
                Surface(color=Color(0xFF171B25),shape=RoundedCornerShape(12.dp),modifier=Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text(file.name,color=Color.White,fontWeight=FontWeight.SemiBold,fontSize=13.sp)
                        Text("${file.length()/1024} KB",color=Color(0xFF9AA4B5),fontSize=11.sp)
                    }
                }
            }
        }
    }
}
