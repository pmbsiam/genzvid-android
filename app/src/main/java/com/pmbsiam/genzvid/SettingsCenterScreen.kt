package com.pmbsiam.genzvid

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject

private data class SettingEntry(val title: String, val subtitle: String, val icon: androidx.compose.ui.graphics.vector.ImageVector, val detail: String)

private val settingsGroups = listOf(
    "Account" to listOf(
        SettingEntry("Account & security", "Sign-in, password and account protection", Icons.Filled.AccountCircle, "Account & security"),
        SettingEntry("Your channel", "Channel profile and creator account", Icons.Filled.VideoLibrary, "Your channel"),
        SettingEntry("Privacy", "Visibility and audience preferences", Icons.Filled.Lock, "Privacy")
    ),
    "Preferences" to listOf(
        SettingEntry("Notifications", "Notification categories and device alerts", Icons.Filled.Notifications, "Notifications"),
        SettingEntry("Appearance", "Theme, accent and display preferences", Icons.Filled.Palette, "Appearance"),
        SettingEntry("Playback", "Autoplay, captions, speed and player controls", Icons.Filled.PlayCircle, "Playback"),
        SettingEntry("Accessibility", "Text size, contrast and motion preferences", Icons.Filled.Accessibility, "Accessibility"),
        SettingEntry("Language", "App language and content language", Icons.Filled.Language, "Language")
    ),
    "App & device" to listOf(
        SettingEntry("Downloads & storage", "Local downloads, cache and storage", Icons.Filled.Download, "Downloads & storage"),
        SettingEntry("Media tools", "Picture-in-Picture and media behaviour", Icons.Filled.Headphones, "Media tools"),
        SettingEntry("Permissions", "Camera, microphone, photos and notifications", Icons.Filled.Security, "Permissions"),
        SettingEntry("Connected services", "External services and integrations", Icons.Filled.Link, "Connected services")
    ),
    "Help & safety" to listOf(
        SettingEntry("Help center", "Guides and common questions", Icons.Filled.Help, "Help center"),
        SettingEntry("Send feedback", "Share ideas and report app issues", Icons.Filled.Feedback, "Send feedback"),
        SettingEntry("Safety & reporting", "Community safety and reporting", Icons.Filled.Report, "Safety & reporting")
    )
)

private val legalEntries = listOf(
    "Terms of Service" to "terms-of-service",
    "Privacy Policy" to "privacy-policy",
    "Community Guidelines" to "community-guidelines",
    "Copyright Policy" to "copyright-policy",
    "About GEN Z VID" to "about",
    "How to use GEN Z VID" to "how-to-use"
)

@Composable
internal fun SettingsCenterScreen(
    detail: String,
    onOpenDetail: (String) -> Unit,
    onBack: () -> Unit,
    onSignOut: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    store: SupabaseStore,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("genzvid_settings", Context.MODE_PRIVATE) }
    val switches = remember {
        mutableStateMapOf<String, Boolean>().apply {
            listOf("push_messages", "push_activity", "push_creator", "push_product", "autoplay_next", "captions", "pip", "data_saver", "reduce_motion", "high_contrast")
                .forEach { put(it, prefs.getBoolean(it, when(it) { "push_messages", "push_activity", "push_creator", "push_product", "autoplay_next", "captions", "pip" -> true; else -> false })) }
        }
    }
    fun update(key: String, value: Boolean) {
        switches[key] = value
        prefs.edit().putBoolean(key, value).apply()
        if(key == "search_history" && !value) {
            context.getSharedPreferences("genzvid_search", Context.MODE_PRIVATE).edit().remove("history").apply()
        }
    }

    Column(modifier.fillMaxSize().background(Color(0xFF090B12))) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick=onBack) { Text("‹ Back", color=Color(0xFFFF6684)) }
            val heading=when(detail) { "legal:terms-of-service" -> "Terms & Conditions"; "legal:privacy-policy" -> "Privacy Policy"; "legal:community-guidelines" -> "Community Guidelines"; "legal:copyright-policy" -> "Copyright Policy"; "legal:about" -> "About GEN Z VID"; "legal:how-to-use" -> "How to use GEN Z VID"; else -> detail }
            Text(if(detail.isBlank()) "Settings" else heading, fontSize=22.sp, fontWeight=FontWeight.Black, color=Color.White)
        }
        when {
            detail.isBlank() -> LazyColumn(
                contentPadding=PaddingValues(start=14.dp,end=14.dp,bottom=28.dp),
                verticalArrangement=Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Surface(color=Color(0xFF171B25),shape=RoundedCornerShape(16.dp),modifier=Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp)) {
                            Text("GEN Z VID settings",fontSize=17.sp,fontWeight=FontWeight.Bold,color=Color.White)
                            Text("Organised settings, privacy controls and app preferences.",fontSize=12.sp,color=Color(0xFF9AA4B5))
                        }
                    }
                }
                settingsGroups.forEach { (group, entries) ->
                    item { Text(group.uppercase(),color=Color(0xFFFF9BAF),fontSize=11.sp,fontWeight=FontWeight.Bold) }
                    items(entries) { entry ->
                        SettingsRow(entry.title,entry.subtitle,entry.icon) { onOpenDetail(entry.detail) }
                    }
                }
                item {
                    OutlinedButton(onClick=onSignOut,modifier=Modifier.fillMaxWidth()) {
                        Icon(Icons.Filled.Logout,null); Spacer(Modifier.width(8.dp)); Text("Sign out")
                    }
                }
                item { Text("LEGAL & INFORMATION",color=Color(0xFFFF9BAF),fontSize=11.sp,fontWeight=FontWeight.Bold) }
                items(legalEntries) { (title,id) ->
                    SettingsRow(title,"Read $title inside the app",Icons.Filled.Description) { onOpenDetail("legal:$id") }
                }
            }
            detail.startsWith("legal:") -> LegalInfoScreen(detail.removePrefix("legal:"))
            detail == "API connections" -> ApiConnectionsScreen(Modifier.weight(1f))
            detail == "Support center" -> SupportCenterScreen(store, { onOpenDetail("") }, Modifier.weight(1f))
            detail == "Notifications" -> LazyColumn(contentPadding=PaddingValues(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                item { SettingsIntro("Notification preferences","Choose which alerts this device is allowed to show. Server push delivery still depends on the website notification service being connected.") }
                item { SettingsSwitch("Messages","New direct messages","push_messages",switches,::update) }
                item { SettingsSwitch("Account activity","Sign-in and account activity alerts","push_activity",switches,::update) }
                item { SettingsSwitch("Creator updates","Updates from channels you follow","push_creator",switches,::update) }
                item { SettingsSwitch("Product updates","GEN Z VID announcements and tips","push_product",switches,::update) }
                item {
                    Button(onClick=onRequestNotificationPermission,modifier=Modifier.fillMaxWidth()) {
                        Icon(Icons.Filled.NotificationsActive,null); Spacer(Modifier.width(8.dp)); Text("Allow Android notifications")
                    }
                }
                item { Text("Android notification channels are prepared by the app. Remote notifications require the website/server push integration.",color=Color(0xFF9AA4B5),fontSize=12.sp) }
            }
            detail == "Appearance" -> LazyColumn(contentPadding=PaddingValues(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                item { SettingsIntro("Appearance","These preferences are stored on this device.") }
                item { SettingsSwitch("High contrast","Increase contrast in supported screens","high_contrast",switches,::update) }
                item { SettingsSwitch("Reduce motion","Prefer reduced animation where supported","reduce_motion",switches,::update) }
                item { SettingsChoice("Theme",listOf("System","Dark","Light"),prefs.getString("theme","Dark") ?: "Dark") { prefs.edit().putString("theme",it).apply() } }
                item { SettingsChoice("Accent colour",listOf("Rose","Blue","Green","Violet","Gold"),prefs.getString("accent","Rose") ?: "Rose") { prefs.edit().putString("accent",it).apply() } }
            }
            detail == "Playback" || detail == "Media tools" -> LazyColumn(contentPadding=PaddingValues(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                item { SettingsIntro("Playback & media","Native playback controls are provided by Android Media3. Availability of individual controls depends on the media format and device.") }
                item { SettingsSwitch("Autoplay next","Automatically start the next item when supported","autoplay_next",switches,::update) }
                item { SettingsSwitch("Captions by default","Enable captions when a track is available","captions",switches,::update) }
                item { SettingsSwitch("Picture-in-Picture","Allow the player to continue in a floating window","pip",switches,::update) }
                item { SettingsSwitch("Data saver","Prefer lower data use when the source offers alternatives","data_saver",switches,::update) }
                item { Text("Open a video and use the PiP control in the player. Android may require Picture-in-Picture permission in system app settings.",color=Color(0xFF9AA4B5),fontSize=12.sp) }
            }
            detail == "Privacy" -> LazyColumn(contentPadding=PaddingValues(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                item { SettingsIntro("Privacy","Device-side privacy preferences. Account-wide visibility changes must be saved through the GEN Z VID account service.") }
                item { SettingsChoice("Default audience",listOf("Everyone","Followers","Friends","Only me"),prefs.getString("audience","Everyone") ?: "Everyone") { prefs.edit().putString("audience",it).apply() } }
                item { SettingsSwitch("Personalised recommendations","Use activity to tailor local feed suggestions","recommendations",switches,::update) }
                item { SettingsSwitch("Save search history on this device","Remember recent searches locally","search_history",switches,::update) }
            }
            else -> LazyColumn(contentPadding=PaddingValues(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                item { SettingsIntro(detail,"Native settings page. Options that require account APIs or an external service are clearly identified rather than simulated.") }
                when(detail) {
                    "Permissions" -> item { Text("Camera and microphone are requested when you use recording or calling. Photo/file access is requested through the Android system picker. Notification permission can be enabled in Notification settings.",color=Color.White) }
                    "Downloads & storage" -> item { SettingsSwitch("Data saver","Reduce data usage where supported","data_saver",switches,::update) }
                    "Accessibility" -> {
                        item { SettingsSwitch("High contrast","Increase contrast","high_contrast",switches,::update) }
                        item { SettingsSwitch("Reduce motion","Reduce animations","reduce_motion",switches,::update) }
                        item { SettingsChoice("Text size",listOf("Default","Large","Extra large"),prefs.getString("text_size","Default") ?: "Default") { prefs.edit().putString("text_size",it).apply() } }
                    }
                    "Language" -> item { SettingsChoice("App language",listOf("System default","English","বাংলা"),prefs.getString("language","System default") ?: "System default") { prefs.edit().putString("language",it).apply() } }
                    "Help center" -> {
                        item { Text("Browse the in-app user guide and contact support without leaving GEN Z VID.",color=Color.White) }
                        item { Button(onClick={onOpenDetail("legal:how-to-use")},modifier=Modifier.fillMaxWidth()) { Text("Read how to use GEN Z VID") } }
                        item { OutlinedButton(onClick={onOpenDetail("Support center")},modifier=Modifier.fillMaxWidth()) { Text("Open Support Center") } }
                    }
                    "Safety & reporting" -> {
                        item { Text("Review the platform rules or send a private safety report to the support team.",color=Color.White) }
                        item { Button(onClick={onOpenDetail("legal:community-guidelines")},modifier=Modifier.fillMaxWidth()) { Text("Community Guidelines") } }
                        item { OutlinedButton(onClick={onOpenDetail("Support center")},modifier=Modifier.fillMaxWidth()) { Text("Submit a safety request") } }
                    }
                    "Send feedback" -> {
                        item { Text("Send product feedback, report a bug or request a feature. Your request is saved privately to your account.",color=Color.White) }
                        item { Button(onClick={onOpenDetail("Support center")},modifier=Modifier.fillMaxWidth()) { Text("Open feedback and support form") } }
                    }
                    "Account & security" -> item { Text("Your GEN Z VID account uses the shared Supabase session. Password recovery, session management and account deletion require the account service.",color=Color.White) }
                    "Your channel" -> item { Text("Open the Channel tab to view your channel. Creator management tools will be connected in a later native implementation phase.",color=Color.White) }
                    "Connected services" -> {
                        item { Text("Configure the VPS, Telegram storage gateway, push delivery, media processing, AI and payment service endpoints. Credentials are stored encrypted on this device; services remain inactive until their backend integration is implemented.",color=Color.White) }
                        item { Button(onClick={onOpenDetail("API connections")},modifier=Modifier.fillMaxWidth()) { Icon(Icons.Filled.Link,null); Spacer(Modifier.width(8.dp)); Text("Open API & service connections") } }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsRow(title:String,subtitle:String,icon:androidx.compose.ui.graphics.vector.ImageVector,onClick:()->Unit) {
    Surface(color=Color(0xFF171B25),shape=RoundedCornerShape(14.dp),modifier=Modifier.fillMaxWidth().clickable(onClick=onClick)) {
        Row(Modifier.padding(14.dp),verticalAlignment=Alignment.CenterVertically) {
            Icon(icon,null,tint=Color(0xFFFF6684),modifier=Modifier.size(22.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) { Text(title,color=Color.White,fontWeight=FontWeight.SemiBold); Text(subtitle,color=Color(0xFF9AA4B5),fontSize=11.sp) }
            Icon(Icons.Filled.ChevronRight,null,tint=Color(0xFF9AA4B5))
        }
    }
}
@Composable
private fun SettingsIntro(title:String,subtitle:String) {
    Column(verticalArrangement=Arrangement.spacedBy(5.dp)) {
        Text(title,fontSize=19.sp,fontWeight=FontWeight.Bold,color=Color.White)
        Text(subtitle,fontSize=12.sp,color=Color(0xFF9AA4B5))
    }
}
@Composable
private fun SettingsSwitch(title:String,subtitle:String,key:String,values:Map<String,Boolean>,onChange:(String,Boolean)->Unit) {
    Surface(color=Color(0xFF171B25),shape=RoundedCornerShape(14.dp),modifier=Modifier.fillMaxWidth()) {
        Row(Modifier.padding(14.dp),verticalAlignment=Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Text(title,color=Color.White,fontWeight=FontWeight.SemiBold); Text(subtitle,color=Color(0xFF9AA4B5),fontSize=11.sp) }
            Switch(checked=values[key] ?: false,onCheckedChange={onChange(key,it)})
        }
    }
}
@Composable
private fun SettingsChoice(title:String,options:List<String>,initial:String,onChange:(String)->Unit) {
    var selected by remember(title) { mutableStateOf(initial) }
    Surface(color=Color(0xFF171B25),shape=RoundedCornerShape(14.dp),modifier=Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Text(title,color=Color.White,fontWeight=FontWeight.SemiBold)
            options.forEach { option ->
                Row(Modifier.fillMaxWidth().clickable { selected=option;onChange(option) }.padding(vertical=4.dp),verticalAlignment=Alignment.CenterVertically) {
                    RadioButton(selected==option,onClick={selected=option;onChange(option)})
                    Text(option,color=Color.White,fontSize=13.sp)
                }
            }
        }
    }
}

@Composable
fun LegalInfoScreen(pageId:String,modifier:Modifier=Modifier) {
    val context=LocalContext.current
    val page=remember(pageId) {
        runCatching {
            val root=JSONObject(context.assets.open("legal_pages.json").bufferedReader().use { it.readText() })
            val pages=root.getJSONArray("pages")
            (0 until pages.length()).map { pages.getJSONObject(it) }.firstOrNull { it.optString("id")==pageId }
        }.getOrNull()
    }
    Column(modifier.fillMaxSize().background(Color(0xFF090B12)).padding(horizontal=18.dp,vertical=12.dp)) {
        if(page==null) {
            Text("Page content unavailable",color=Color.White,fontWeight=FontWeight.Bold)
            Text("This document could not be loaded from the app bundle.",color=Color(0xFF9AA4B5))
        } else {
            Text(page.optString("title"),fontSize=22.sp,fontWeight=FontWeight.Black,color=Color.White)
            Spacer(Modifier.height(8.dp))
            androidx.compose.foundation.lazy.LazyColumn(verticalArrangement=Arrangement.spacedBy(9.dp),contentPadding=PaddingValues(bottom=28.dp)) {
                val paragraphs=page.optString("body").split(Regex("\\n\\s*\\n")).filter { it.isNotBlank() }
                items(paragraphs) { paragraph ->
                    Text(paragraph.trim(),color=Color(0xFFD5DAE4),fontSize=13.sp,lineHeight=19.sp)
                }
            }
        }
    }
}

fun createGenZVidNotificationChannels(context:Context) {
    if(Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val manager=context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channels=listOf(
            NotificationChannel("genzvid_messages","Messages",NotificationManager.IMPORTANCE_HIGH).apply { description="Direct message alerts" },
            NotificationChannel("genzvid_activity","Account activity",NotificationManager.IMPORTANCE_DEFAULT).apply { description="Account and security alerts" },
            NotificationChannel("genzvid_creator","Creator updates",NotificationManager.IMPORTANCE_DEFAULT).apply { description="Updates from followed creators" },
            NotificationChannel("genzvid_product","GEN Z VID updates",NotificationManager.IMPORTANCE_LOW).apply { description="Product announcements and tips" }
        )
        channels.forEach(manager::createNotificationChannel)
    }
}
