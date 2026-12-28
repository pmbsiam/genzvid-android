package com.pmbsiam.genzvid

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private data class HubTool(val name:String,val group:String,val detail:String,val destination:String)

@Composable
fun AppHubScreen(onOpen:(String)->Unit, modifier:Modifier=Modifier) {
    val tools=listOf(
        HubTool("Home","Watch & discover","Personalized video and community feed","Home"),
        HubTool("Shorts","Watch & discover","Swipe through short videos","Shorts"),
        HubTool("Search","Watch & discover","Videos, people, chapters and collections","Search"),
        HubTool("Watch live","Watch & discover","Watch video live or listen to a podcast live","Live"),
        HubTool("Calls & Live Studio","Create & manage","Create VPS call and live broadcast sessions","Live"),
        HubTool("Status","Watch & discover","Open active video statuses","Status"),
        HubTool("Community","Watch & discover","Posts from creators","Community"),
        HubTool("Create / Upload","Create & manage","Upload from your gallery or create a post","Upload"),
        HubTool("Resumable upload","Create & manage","Pause, resume and retry Telegram media uploads","Resumable upload"),
        HubTool("Create community post","Create & manage","Publish text posts, mention channels and queue offline","Create community post"),
        HubTool("Creator Studio","Create & manage","Manage content, analytics and channel customization","Studio"),
        HubTool("Analytics","Create & manage","Recorded creator performance","Analytics"),
        HubTool("Go live","Create & manage","Camera or streaming software","Live"),
        HubTool("Podcast live","Create & manage","Audio-only live broadcast","Live"),
        HubTool("Collage maker","Create & manage","Arrange gallery images","Collage maker"),
        HubTool("Photo editor","Create & manage","Edit an image on this device","Photo editor"),
        HubTool("Video editor","Create & manage","Trim, split, text, audio and export","Video editor"),
        HubTool("Creator Toolkit · 20 tools","Create & manage","Titles, tags, captions, video size, aspect ratio and text utilities","Creator toolkit"),
        HubTool("Creator Assistant · 20 tools","Create & manage","Writing helpers, chapters, subtitles, speech-to-text and text-to-speech","Creator assistant"),
        HubTool("Inbox","People & conversations","Messages, emoji, stickers and calls","Inbox"),
        HubTool("Friends & requests","People & conversations","Find people and manage friendships","Friends"),
        HubTool("Close Friends","People & conversations","Choose mutual connections for close-friends content","Close friends"),
        HubTool("Following","People & conversations","Channels your current channel follows","Following"),
        HubTool("Starred messages","People & conversations","Private message bookmarks","Starred messages"),
        HubTool("Events","People & conversations","Events, invitations and RSVPs","Events"),
        HubTool("Library","Your library","History, playlists and saved videos","Library"),
        HubTool("Your channel","Your library","Open your selected channel","Channel"),
        HubTool("Switch account / channel","Your library","Switch between channels owned by your signed-in account","Account switcher"),
        HubTool("Collections","Your library","Playlists, shows, courses and podcasts","Collections"),
        HubTool("Playlist privacy","Your library","Create playlists and control public, unlisted, followers or private access","Playlist privacy"),
        HubTool("Downloaded Videos","Your library","Videos stored on this device","Downloads"),
        HubTool("Saved videos & posts","Your library","Bookmark videos and posts for later on this device","Saved"),
        HubTool("Settings","Settings & help","Account, themes, device and accessibility","Settings"),
        HubTool("Accessibility","Settings & help","Text scale, contrast, reduced motion, link styling and screen-reader announcements","Accessibility"),
        HubTool("Account status & deletion","Settings & help","Deactivate, reactivate or request account deletion","Account lifecycle"),
        HubTool("Content preferences","Settings & help","Muted channels, keywords and favorite creators","Preferences"),
        HubTool("Calling settings","Settings & help","Calling service and permissions","Calling settings"),
        HubTool("API connections","Settings & help","Prepare VPS, storage, push and provider credentials","API connections"),
        HubTool("Upload settings","Settings & help","Gallery uploads and transfer limits","Upload settings"),
        HubTool("Notification settings","Settings & help","Categories, previews and quiet hours","Notification settings"),
        HubTool("Notifications","Settings & help","In-app notifications","Notifications"),
        HubTool("Help & support","Settings & help","Private tickets, bugs, feedback and appeals","Support"),
        HubTool("Moderation queue","Settings & help","Review user reports with moderator-only controls","Moderation"),
        HubTool("Group invite links","Settings & help","Create expiring group invites with use limits and revocation","Group invite links"),
        HubTool("How to use","Settings & help","Step-by-step user manual","How to use"),
        HubTool("Service status","Settings & help","Live website and Supabase Auth reachability","Service status"),
        HubTool("All features · 929","Settings & help","Every documented feature and its current status","Features"),
    )
    val groups=tools.groupBy { it.group }
    Column(modifier.fillMaxSize().background(Color(0xFF090B12))) {
        Column(Modifier.padding(horizontal=16.dp,vertical=12.dp)) {
            Text("App hub",fontSize=26.sp,fontWeight=FontWeight.Black,color=Color.White)
            Text("${tools.size} website tools and pages · native Android shortcuts",fontSize=12.sp,color=Color(0xFF9AA4B5))
        }
        LazyColumn(contentPadding=PaddingValues(start=12.dp,end=12.dp,bottom=20.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
            groups.forEach { (group,entries) ->
                item(key="heading-$group") { Text(group,color=Color(0xFFFF9BAF),fontWeight=FontWeight.Bold,fontSize=13.sp,modifier=Modifier.padding(start=4.dp,top=6.dp)) }
                items(entries,key={it.name}) { tool ->
                    Surface(color=Color(0xFF171B25),shape=RoundedCornerShape(14.dp),modifier=Modifier.fillMaxWidth().clickable { onOpen(tool.destination) }) {
                        Row(Modifier.padding(14.dp),verticalAlignment=Alignment.CenterVertically) {
                            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)) {
                                Text(tool.name,color=Color.White,fontWeight=FontWeight.Bold,fontSize=14.sp)
                                Text(tool.detail,color=Color(0xFF9AA4B5),fontSize=11.sp)
                            }
                            Text("›",color=Color(0xFFFF315B),fontSize=25.sp)
                        }
                    }
                }
            }
        }
    }
}
