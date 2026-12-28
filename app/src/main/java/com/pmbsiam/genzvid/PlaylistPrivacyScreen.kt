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

private val playlistPrivacyOptions=listOf("public","unlisted","followers","private")

@Composable
internal fun PlaylistPrivacyScreen(store:SupabaseStore,modifier:Modifier=Modifier) {
    val scope= rememberCoroutineScope()
    var playlists by remember { mutableStateOf<List<PlaylistCollection>>(emptyList()) }
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var newVisibility by remember { mutableStateOf("public") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("Loading playlists…") }

    fun refresh() {
        if(busy) return
        scope.launch {
            busy=true
            try {
                playlists=store.myPlaylists()
                message=if(playlists.isEmpty()) "No playlists yet. Create your first playlist below." else "Manage privacy for \${playlists.size} playlist(s)."
            } catch(e:Exception) { message=e.message ?: "Playlists could not load." }
            finally { busy=false }
        }
    }
    LaunchedEffect(Unit) { refresh() }

    Column(modifier.fillMaxSize().background(Color(0xFF090B12))) {
        Column(Modifier.padding(horizontal=16.dp,vertical=12.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
            Text("Playlist privacy",fontSize=24.sp,fontWeight=FontWeight.Black,color=Color.White)
            Text("Control who can open each playlist. Privacy is enforced by Supabase document access rules, not only by the screen.",fontSize=11.sp,color=Color(0xFF9AA4B5))
            Text(message,color=Color(0xFFFFB7C5),fontSize=11.sp)
            Button(onClick={refresh()},enabled=!busy,modifier=Modifier.fillMaxWidth()) { Text("Refresh playlists") }
        }
        LazyColumn(contentPadding=PaddingValues(horizontal=14.dp,vertical=6.dp),verticalArrangement=Arrangement.spacedBy(9.dp)) {
            item {
                Surface(color=Color(0xFF171B25),shape=RoundedCornerShape(14.dp),modifier=Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(13.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                        Text("Create playlist",color=Color.White,fontWeight=FontWeight.Bold,fontSize=16.sp)
                        OutlinedTextField(value=name,onValueChange={name=it.take(100)},modifier=Modifier.fillMaxWidth(),singleLine=true,label={Text("Playlist name")})
                        OutlinedTextField(value=description,onValueChange={description=it.take(1000)},modifier=Modifier.fillMaxWidth(),minLines=2,label={Text("Description (optional)")})
                        Text("Privacy",color=Color(0xFFFF9BAF),fontSize=11.sp,fontWeight=FontWeight.Bold)
                        Row(horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                            playlistPrivacyOptions.forEach { option ->
                                FilterChip(selected=newVisibility==option,onClick={newVisibility=option},label={Text(option.replaceFirstChar { it.uppercase() },fontSize=9.sp)})
                            }
                        }
                        Button(onClick={
                            scope.launch {
                                busy=true
                                try {
                                    store.createPlaylist(name,description,newVisibility)
                                    name="";description=""
                                    playlists=store.myPlaylists()
                                    message="Playlist created with \${newVisibility} privacy."
                                } catch(e:Exception) { message=e.message ?: "Playlist could not be created." }
                                finally { busy=false }
                            }
                        },enabled=!busy && name.isNotBlank(),modifier=Modifier.fillMaxWidth()) { Text("Create playlist") }
                    }
                }
            }
            items(playlists,key={it.id}) { playlist ->
                Surface(color=Color(0xFF171B25),shape=RoundedCornerShape(14.dp),modifier=Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(13.dp),verticalArrangement=Arrangement.spacedBy(7.dp)) {
                        Text(playlist.name,color=Color.White,fontWeight=FontWeight.Bold,fontSize=14.sp)
                        if(playlist.description.isNotBlank()) Text(playlist.description,color=Color(0xFF9AA4B5),fontSize=11.sp)
                        Text("\${playlist.itemCount} item(s) · Current privacy: \${playlist.visibility}",color=Color(0xFFFF9BAF),fontSize=10.sp)
                        Row(horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                            playlistPrivacyOptions.forEach { option ->
                                FilterChip(selected=playlist.visibility==option,onClick={
                                    if(!busy && playlist.visibility!=option) scope.launch {
                                        busy=true
                                        try {
                                            store.updatePlaylistPrivacy(playlist.id,option)
                                            playlists=store.myPlaylists()
                                            message="Privacy changed to \${option}."
                                        } catch(e:Exception) { message=e.message ?: "Privacy update failed." }
                                        finally { busy=false }
                                    }
                                },enabled=!busy,label={Text(option.replaceFirstChar { it.uppercase() },fontSize=9.sp)})
                            }
                        }
                    }
                }
            }
            item {
                Text("Public: discoverable to viewers allowed by the channel's own visibility. Unlisted: direct link access where the channel is visible. Followers: only the channel owner/editors and followers. Private: only the owner/editors.",color=Color(0xFF9AA4B5),fontSize=10.sp,modifier=Modifier.padding(vertical=8.dp))
            }
        }
    }
}
