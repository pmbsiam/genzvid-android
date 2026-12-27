package com.pmbsiam.genzvid

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Native Jetpack Compose app entry point; this module never embeds the website in a WebView.
private val Ink = Color(0xFF090B12)
private val Panel = Color(0xFF171B25)
private val Accent = Color(0xFFFF315B)
private val Muted = Color(0xFF9AA4B5)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.rgb(9, 11, 18)
        window.navigationBarColor = android.graphics.Color.rgb(9, 11, 18)
        setContent { GenzVidApp() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GenzVidApp() {
    var page by remember { mutableStateOf("Home") }
    var showMenu by remember { mutableStateOf(false) }
    val primaryTabs = listOf("Home", "Shorts", "Create", "Inbox", "You")
    val pages = listOf(
        "Home", "Explore", "Subscriptions", "Shorts", "Community", "Status",
        "Inbox", "Friends", "Audio calls", "Video calls", "Group calls",
        "Live", "Upload", "Create post", "Creator Studio", "Analytics",
        "Your channel", "History", "Watch later", "Liked videos", "Playlists",
        "Downloads", "Settings", "Permissions"
    )
    MaterialTheme(
        colorScheme = darkColorScheme(
            background = Ink, surface = Panel, primary = Accent,
            onBackground = Color.White, onSurface = Color.White,
            secondary = Color(0xFF8B7CFF)
        )
    ) {
        Scaffold(
            containerColor = Ink,
            topBar = {
                TopAppBar(
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(30.dp).background(Accent, RoundedCornerShape(9.dp)), Alignment.Center) {
                                Icon(Icons.Filled.PlayArrow, null, tint = Color.White)
                            }
                            Spacer(Modifier.width(9.dp))
                            Text("GEN Z", fontWeight = FontWeight.Black, letterSpacing = 1.sp)
                            Text(" VID", color = Accent, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
                        }
                    },
                    actions = {
                        IconButton(onClick = { page = "Search" }) { Icon(Icons.Filled.Search, "Search") }
                        IconButton(onClick = { page = "Notifications" }) { Icon(Icons.Filled.NotificationsNone, "Notifications") }
                        IconButton(onClick = { showMenu = true }) { Icon(Icons.Filled.Menu, "All sections") }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Ink, titleContentColor = Color.White)
                )
            },
            bottomBar = {
                NavigationBar(containerColor = Color(0xFF10141D), contentColor = Color.White) {
                    primaryTabs.forEach { tab ->
                        val icon = when (tab) {
                            "Home" -> Icons.Filled.Home
                            "Shorts" -> Icons.Filled.Bolt
                            "Create" -> Icons.Filled.AddCircle
                            "Inbox" -> Icons.Filled.ChatBubbleOutline
                            else -> Icons.Filled.AccountCircle
                        }
                        NavigationBarItem(
                            selected = page == tab,
                            onClick = { page = tab },
                            icon = { Icon(icon, contentDescription = tab) },
                            label = { Text(tab, fontSize = 10.sp) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = Accent, indicatorColor = Color(0xFF38202B),
                                selectedTextColor = Color.White, unselectedTextColor = Muted
                            )
                        )
                    }
                }
            }
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) {
                NativePage(page = page, onNavigate = { page = it })
            }
        }
        if (showMenu) {
            ModalBottomSheet(onDismissRequest = { showMenu = false }, containerColor = Panel) {
                Text("GEN Z VID", fontSize = 22.sp, fontWeight = FontWeight.Black, modifier = Modifier.padding(horizontal = 20.dp))
                Text("All features", color = Muted, modifier = Modifier.padding(start = 20.dp, bottom = 12.dp))
                LazyColumn(Modifier.heightIn(max = 560.dp)) {
                    items(pages) { item ->
                        ListItem(
                            headlineContent = { Text(item) },
                            leadingContent = { Icon(pageIcon(item), null, tint = if (page == item) Accent else Muted) },
                            modifier = Modifier.clickable { page = item; showMenu = false },
                            colors = ListItemDefaults.colors(containerColor = Panel)
                        )
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun NativePage(page: String, onNavigate: (String) -> Unit) {
    when (page) {
        "Permissions" -> PermissionCenter()
        "Settings" -> SettingsPage(onNavigate)
        "Create", "Upload" -> CreatePage(onNavigate)
        "Live" -> FeatureLanding("Live Studio", "Start a broadcast, schedule a live, or manage an active stream.", listOf("Go live", "Schedule live", "Live control room"), onNavigate)
        "Audio calls", "Video calls", "Group calls", "Friends", "Inbox" ->
            FeatureLanding(page, "Private conversations, calls and group spaces.", listOf("Recent conversations", "Contacts", "Call history", "Start a new conversation"), onNavigate)
        "Creator Studio", "Analytics" -> FeatureLanding(page, "Manage your channel and published content.", listOf("Content library", "Comments", "Audience", "Analytics", "Live control room"), onNavigate)
        "You", "Your channel" -> FeatureLanding("Your channel", "Your profile, uploads, playlists and channel settings.", listOf("Your videos", "Playlists", "History", "Watch later", "Liked videos", "Creator Studio", "Settings"), onNavigate)
        "History", "Watch later", "Liked videos", "Playlists", "Downloads" -> FeatureLanding(page, "Your personal library.", listOf("Videos", "Shorts", "Posts"), onNavigate)
        "Search" -> FeatureLanding("Search GEN Z VID", "Find videos, channels, posts and creators.", listOf("Videos", "Channels", "Shorts", "Community posts"), onNavigate)
        "Notifications" -> FeatureLanding("Notifications", "Your updates and activity will appear here after account connection.", listOf("Subscriptions", "Mentions", "Replies", "Live alerts"), onNavigate)
        "Explore" -> FeatureLanding("Explore", "Discover what's happening across GEN Z VID.", listOf("Trending", "Music", "Gaming", "News", "Education", "Entertainment"), onNavigate)
        "Subscriptions" -> FeatureLanding("Subscriptions", "Latest posts from channels you follow.", listOf("All", "Videos", "Shorts", "Live"), onNavigate)
        "Shorts" -> FeatureLanding("Shorts", "Vertical short-form video experience.", listOf("For you", "Following", "Upload a Short"), onNavigate)
        "Community" -> FeatureLanding("Community", "Posts, polls and conversations.", listOf("For you", "Following", "Create post"), onNavigate)
        "Status" -> FeatureLanding("Status", "Temporary updates from your connections.", listOf("Recent status", "Your status", "Privacy"), onNavigate)
        else -> HomePage(onNavigate)
    }
}

@Composable
private fun HomePage(onNavigate: (String) -> Unit) {
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item {
            Column {
                Text("Your world. Your stage.", fontSize = 27.sp, fontWeight = FontWeight.Black)
                Text("Watch, create and connect.", color = Muted)
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("For you", "Following", "Music", "Gaming").forEach {
                    Surface(color = if (it == "For you") Accent else Panel, shape = CircleShape) {
                        Text(it, modifier = Modifier.clickable { }.padding(horizontal = 15.dp, vertical = 9.dp), fontSize = 12.sp)
                    }
                }
            }
        }
        item { EmptyState("Your feed is ready", "Connect the native app to your GEN Z VID account to load real posts and recommendations.", Icons.Filled.PlayCircle) }
        item { QuickActions(onNavigate) }
    }
}

@Composable
private fun QuickActions(onNavigate: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Create & connect", fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ActionTile("Upload", Icons.Filled.Upload, Modifier.weight(1f)) { onNavigate("Upload") }
            ActionTile("Go live", Icons.Filled.Podcasts, Modifier.weight(1f)) { onNavigate("Live") }
            ActionTile("Call", Icons.Filled.VideoCall, Modifier.weight(1f)) { onNavigate("Video calls") }
        }
    }
}

@Composable
private fun CreatePage(onNavigate: (String) -> Unit) {
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text("Create", fontSize = 28.sp, fontWeight = FontWeight.Black) }
        item { Text("Choose what you want to publish.", color = Muted) }
        item { ActionTile("Upload video or image", Icons.Filled.Upload, Modifier.fillMaxWidth()) { onNavigate("Permissions") } }
        item { ActionTile("Create a Short", Icons.Filled.Bolt, Modifier.fillMaxWidth()) { onNavigate("Shorts") } }
        item { ActionTile("Write a community post", Icons.Filled.EditNote, Modifier.fillMaxWidth()) { onNavigate("Community") } }
        item { ActionTile("Start a live stream", Icons.Filled.Podcasts, Modifier.fillMaxWidth()) { onNavigate("Live") } }
    }
}

@Composable
private fun SettingsPage(onNavigate: (String) -> Unit) {
    LazyColumn(contentPadding = PaddingValues(16.dp)) {
        item { Text("Settings", fontSize = 28.sp, fontWeight = FontWeight.Black) }
        item { Text("Account, privacy, playback and device access.", color = Muted, modifier = Modifier.padding(bottom = 12.dp)) }
        items(listOf("Account", "Privacy", "Notifications", "Playback", "Downloads", "Connection & permissions", "About GEN Z VID")) { item ->
            ListItem(
                headlineContent = { Text(item) },
                supportingContent = { Text(if (item == "Connection & permissions") "Camera, microphone, location, contacts and more" else "Manage $item") },
                leadingContent = { Icon(if (item.contains("permission")) Icons.Filled.Security else Icons.Filled.Settings, null, tint = Accent) },
                modifier = Modifier.clickable { onNavigate(if (item == "Connection & permissions") "Permissions" else item) },
                colors = ListItemDefaults.colors(containerColor = Ink)
            )
            HorizontalDivider(color = Panel)
        }
    }
}

@Composable
private fun PermissionCenter() {
    val context = androidx.compose.ui.platform.LocalContext.current
    var lastResult by remember { mutableStateOf("Permissions are requested only when you start the related feature.") }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        val granted = result.filterValues { it }.keys.size
        val denied = result.size - granted
        lastResult = "$granted permission(s) granted · $denied denied"
    }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        lastResult = if (uri != null) "Media selected. The app receives access only to the item you chose." else "No media selected."
    }
    val documentPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        lastResult = if (uri != null) "File selected." else "No file selected."
    }
    fun request(vararg permissions: String) {
        val needed = permissions.filter { p ->
            Build.VERSION.SDK_INT >= 23 && androidx.core.content.ContextCompat.checkSelfPermission(context, p) != android.content.pm.PackageManager.PERMISSION_GRANTED
        }
        if (needed.isEmpty()) lastResult = "Already granted or not required on this Android version."
        else permissionLauncher.launch(needed.toTypedArray())
    }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text("Device permissions", fontSize = 27.sp, fontWeight = FontWeight.Black)
            Text("GEN Z VID asks only when a feature needs access. You can deny any optional permission.", color = Muted)
        }
        item { Text(lastResult, color = Color(0xFF9FE3B0), fontSize = 13.sp) }
        item { PermissionRow("Camera", "Record videos, take photos and video calls") { request(Manifest.permission.CAMERA) } }
        item { PermissionRow("Microphone", "Voice messages, audio/video calls and live streaming") { request(Manifest.permission.RECORD_AUDIO) } }
        item { PermissionRow("Location", "Add location to a post when you choose") { request(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION) } }
        item { PermissionRow("Notifications", "Messages, replies, live and account alerts") {
            if (Build.VERSION.SDK_INT >= 33) request(Manifest.permission.POST_NOTIFICATIONS) else lastResult = "Notification runtime permission is not required on this Android version."
        } }
        item { PermissionRow("Bluetooth", "Connect supported audio and nearby devices") {
            if (Build.VERSION.SDK_INT >= 31) request(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
            else lastResult = "Legacy Bluetooth does not use the Android 12 runtime permission dialog."
        } }
        item { PermissionRow("Contacts", "Find friends only when you choose to sync contacts") { request(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS) } }
        item { PermissionRow("Calendar", "Add an event for a scheduled live stream") { request(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR) } }
        item { PermissionRow("Media library access", "Optional access to images, videos and audio already on this device") {\n            if (Build.VERSION.SDK_INT >= 34) request(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.READ_MEDIA_AUDIO, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)\n            else if (Build.VERSION.SDK_INT >= 33) request(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.READ_MEDIA_AUDIO)\n            else request(Manifest.permission.READ_EXTERNAL_STORAGE)\n        } }\n        item { PermissionRow("Full file access", "Optional advanced file-manager access. Android opens a special settings screen.") {\n            if (Build.VERSION.SDK_INT >= 30) context.startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:" + context.packageName)))\n            else request(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE)\n        } }\n        item { PermissionRow("Choose photos or videos", "Android system picker; no broad media-library permission needed") {
            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
        } }
        item { PermissionRow("Choose audio or a file", "Select only the file you want to upload") { documentPicker.launch(arrayOf("audio/*", "video/*", "image/*", "application/*")) } }
        item { PermissionRow("Background service & call alerts", "Android manages ongoing uploads, playback, calls and live notifications with system-visible services.") {\n            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + context.packageName)))\n            lastResult = "Background service capabilities are declared; individual services must be implemented before they can run."\n        } }\n        item { PermissionRow("NFC settings", "NFC is available only on supported devices; Android handles the permission") {
            context.startActivity(Intent(Settings.ACTION_NFC_SETTINGS))
        } }
        item { PermissionRow("App permission settings", "Review or revoke GEN Z VID access at any time") {
            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + context.packageName)))
        } }
        item {
            Text("Privacy note", fontWeight = FontWeight.Bold)
            Text("SMS inbox, call logs, overlay drawing and silent screen capture are not requested because they are not needed for GEN Z VID social features. Full file access is optional and must be enabled manually in Android Settings. Screen sharing must use Android’s system capture confirmation.", color = Muted, fontSize = 12.sp)
        }
    }
}

@Composable
private fun PermissionRow(title: String, description: String, onClick: () -> Unit) {
    Surface(color = Panel, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.clickable(onClick = onClick).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.SemiBold)
                Text(description, color = Muted, fontSize = 12.sp)
            }
            Icon(Icons.Filled.ChevronRight, null, tint = Accent)
        }
    }
}

@Composable
private fun FeatureLanding(title: String, description: String, actions: List<String>, onNavigate: (String) -> Unit) {
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text(title, fontSize = 27.sp, fontWeight = FontWeight.Black) }
        item { Text(description, color = Muted) }
        item { EmptyState("$title", "This native screen is in the app shell. Its live data and actions will be connected to the existing GEN Z VID services in the integration phase.", pageIcon(title)) }
        items(actions) { action ->
            ListItem(
                headlineContent = { Text(action) },
                leadingContent = { Icon(Icons.Filled.ChevronRight, null, tint = Accent) },
                modifier = Modifier.clickable {
                    when (action.lowercase()) {
                        "settings", "privacy" -> onNavigate("Settings")
                        "creator studio", "live control room" -> onNavigate("Creator Studio")
                        "upload video or image", "upload" -> onNavigate("Upload")
                        else -> onNavigate(action)
                    }
                },
                colors = ListItemDefaults.colors(containerColor = Panel)
            )
        }
    }
}

@Composable
private fun EmptyState(title: String, message: String, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Surface(color = Panel, shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(22.dp), horizontalAlignment = Alignment.Start) {
            Icon(icon, null, tint = Accent, modifier = Modifier.size(34.dp))
            Spacer(Modifier.height(12.dp))
            Text(title, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(5.dp))
            Text(message, color = Muted, fontSize = 13.sp)
        }
    }
}

@Composable
private fun ActionTile(title: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(color = Panel, shape = RoundedCornerShape(16.dp), modifier = modifier.clickable(onClick = onClick)) {
        Column(Modifier.padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, null, tint = Accent, modifier = Modifier.size(25.dp))
            Spacer(Modifier.height(7.dp))
            Text(title, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

private fun pageIcon(page: String) = when (page) {
    "Home" -> Icons.Filled.Home
    "Explore" -> Icons.Filled.Explore
    "Subscriptions" -> Icons.Filled.Subscriptions
    "Shorts" -> Icons.Filled.Bolt
    "Community" -> Icons.Filled.Groups
    "Status" -> Icons.Filled.Circle
    "Inbox" -> Icons.Filled.Chat
    "Friends" -> Icons.Filled.People
    "Live" -> Icons.Filled.Podcasts
    "Upload", "Create" -> Icons.Filled.Upload
    "Creator Studio", "Analytics" -> Icons.Filled.BarChart
    "Settings", "Permissions" -> Icons.Filled.Settings
    else -> Icons.Filled.VideoLibrary
}
