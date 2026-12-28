package com.pmbsiam.genzvid

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject

private const val SAVED_PREFS = "genzvid_saved_posts"
private const val SAVED_KEY = "items"

private fun PostItem.toSavedJson() = JSONObject()
    .put("id",id).put("author",author).put("title",title).put("body",body)
    .put("kind",kind).put("avatar",avatar).put("thumbnailUrl",thumbnailUrl)
    .put("mediaUrl",mediaUrl).put("channelId",channelId)
    .put("durationSeconds",durationSeconds).put("mediaType",mediaType)
    .put("category",category).put("visibility",visibility)

private fun JSONObject.toSavedPost() = PostItem(
    id=optString("id"),author=optString("author"),title=optString("title"),
    body=optString("body"),kind=optString("kind"),avatar=optString("avatar"),
    thumbnailUrl=optString("thumbnailUrl"),mediaUrl=optString("mediaUrl"),
    channelId=optString("channelId"),durationSeconds=optLong("durationSeconds"),
    mediaType=optString("mediaType"),category=optString("category"),
    visibility=optString("visibility","public")
)

private fun readSavedPosts(context:Context):List<PostItem> {
    val raw=context.getSharedPreferences(SAVED_PREFS,Context.MODE_PRIVATE).getString(SAVED_KEY,"[]") ?: "[]"
    val array=runCatching { JSONArray(raw) }.getOrElse { JSONArray() }
    return (0 until array.length()).mapNotNull { index ->
        runCatching { array.getJSONObject(index).toSavedPost() }.getOrNull()
    }.distinctBy { it.id }
}

private fun writeSavedPosts(context:Context,posts:List<PostItem>) {
    val array=JSONArray()
    posts.distinctBy { it.id }.forEach { array.put(it.toSavedJson()) }
    context.getSharedPreferences(SAVED_PREFS,Context.MODE_PRIVATE).edit().putString(SAVED_KEY,array.toString()).apply()
}

fun isPostSaved(context:Context,postId:String):Boolean = readSavedPosts(context).any { it.id==postId }

fun toggleSavedPost(context:Context,post:PostItem):Boolean {
    val current=readSavedPosts(context).toMutableList()
    val already=current.any { it.id==post.id }
    if(already) current.removeAll { it.id==post.id } else current.add(0,post)
    writeSavedPosts(context,current)
    return !already
}

@Composable
fun SavePostButton(post:PostItem,modifier:Modifier=Modifier) {
    val context=LocalContext.current
    var saved by remember(post.id) { mutableStateOf(isPostSaved(context,post.id)) }
    OutlinedButton(onClick={ saved=toggleSavedPost(context,post) },modifier=modifier) {
        Icon(if(saved) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,null)
        Spacer(Modifier.width(6.dp))
        Text(if(saved) "Saved" else "Save")
    }
}

@Composable
fun SavedPostsScreen(onOpen:(PostItem)->Unit,modifier:Modifier=Modifier) {
    val context=LocalContext.current
    val saved= remember { mutableStateListOf<PostItem>().apply { addAll(readSavedPosts(context)) } }
    Column(modifier.fillMaxSize().background(Color(0xFF090B12))) {
        Column(Modifier.padding(horizontal=16.dp,vertical=14.dp)) {
            Text("Saved videos & posts",fontSize=24.sp,fontWeight=FontWeight.Black,color=Color.White)
            Text("${saved.size} items · stored privately on this device",fontSize=12.sp,color=Color(0xFF9AA4B5))
        }
        if(saved.isEmpty()) {
            Column(Modifier.fillMaxWidth().padding(28.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.BookmarkBorder,null,tint=Color(0xFFFF6684),modifier=Modifier.size(42.dp))
                Text("Nothing saved yet",color=Color.White,fontWeight=FontWeight.Bold)
                Text("Open any video or post and tap Save to keep it here for later.",color=Color(0xFF9AA4B5),fontSize=12.sp)
            }
        } else {
            LazyColumn(contentPadding=PaddingValues(horizontal=12.dp,vertical=4.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                items(saved,key={it.id}) { post ->
                    Surface(color=Color(0xFF171B25),shape=RoundedCornerShape(14.dp),modifier=Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(13.dp),verticalAlignment=Alignment.CenterVertically) {
                            Column(Modifier.weight(1f).clickable { onOpen(post) },verticalArrangement=Arrangement.spacedBy(4.dp)) {
                                Text(post.title.ifBlank { "Untitled ${post.kind}" },color=Color.White,fontWeight=FontWeight.Bold)
                                Text("${post.author} · ${post.kind}",color=Color(0xFFFF9BAF),fontSize=11.sp)
                                if(post.body.isNotBlank() && post.body!=post.title) Text(post.body,color=Color(0xFF9AA4B5),fontSize=11.sp,maxLines=2)
                            }
                            IconButton(onClick={ saved.removeAll { it.id==post.id }; writeSavedPosts(context,saved) }) {
                                Icon(Icons.Filled.Delete,contentDescription="Remove saved item",tint=Color(0xFFFF6684))
                            }
                        }
                    }
                }
            }
        }
    }
}
