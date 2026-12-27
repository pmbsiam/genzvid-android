package com.pmbsiam.genzvid

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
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
import org.json.JSONObject

private data class CatalogFeature(
    val id: String,
    val code: String,
    val title: String,
    val category: String,
    val status: String,
    val description: String,
    val notes: String,
    val source: String
)

@Composable
fun FeatureCatalogScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val entries = remember {
        runCatching {
            val source = context.assets.open("feature_catalog.json").bufferedReader().use { it.readText() }
            val root = JSONObject(source)
            val array = root.getJSONArray("features")
            (0 until array.length()).map { i ->
                val row = array.getJSONObject(i)
                val title = row.optString("title")
                val split = title.split(" · ", limit = 2)
                CatalogFeature(
                    id = row.optString("id"),
                    code = split.firstOrNull().orEmpty(),
                    title = split.getOrNull(1) ?: title,
                    category = row.optString("category"),
                    status = row.optString("status"),
                    description = row.optString("description"),
                    notes = row.optString("notes"),
                    source = row.optString("source","Website addition")
                )
            }
        }.getOrElse { emptyList() }
    }
    var search by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("All categories") }
    var status by remember { mutableStateOf("All") }
    val categories = remember(entries) { listOf("All categories") + entries.map { it.category }.distinct() }
    val filtered = remember(entries, search, category, status) {
        entries.filter { feature ->
            (category == "All categories" || feature.category == category) &&
            (status == "All" || feature.status == status) &&
            (search.isBlank() || listOf(feature.code, feature.title, feature.category, feature.description, feature.notes)
                .any { it.contains(search.trim(), ignoreCase = true) })
        }
    }
    Column(modifier.fillMaxSize().background(Color(0xFF090B12))) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onBack) { Text("‹ Back") }
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text("All features", fontSize = 22.sp, fontWeight = FontWeight.Black, color = Color.White)
                Text("GEN.txt master + latest website additions · ${entries.size} entries", fontSize = 11.sp, color = Color(0xFF9AA4B5))
            }
        }
        Surface(color=Color(0xFF2A2020),shape=RoundedCornerShape(10.dp),modifier=Modifier.fillMaxWidth().padding(horizontal=14.dp)) {
            Text(
                "Important: status labels below are copied from GEN.txt and the website catalogue. They describe the source inventory, not verified Android implementation status.",
                Modifier.padding(10.dp),color=Color(0xFFFFD0D0),fontSize=10.sp
            )
        }
        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp),
            singleLine = true,
            label = { Text("Search all features") },
            placeholder = { Text("Captions, downloads, inbox…") },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                focusedBorderColor = Color(0xFFFF315B), unfocusedBorderColor = Color(0xFF343B49),
                focusedLabelColor = Color(0xFFFF315B), unfocusedLabelColor = Color(0xFF9AA4B5)
            )
        )
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("All", "Implemented", "In Progress", "Not Started").forEach { option ->
                FilterChip(
                    selected = status == option,
                    onClick = { status = option },
                    label = { Text(option, fontSize = 10.sp) }
                )
            }
        }
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(categories) { option ->
                FilterChip(
                    selected = category == option,
                    onClick = { category = option },
                    label = { Text(option, fontSize = 10.sp, maxLines = 1) }
                )
            }
        }
        Text(
            "${filtered.size} of ${entries.size} features",
            color = Color(0xFF9AA4B5), fontSize = 11.sp,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
        )
        if (entries.isEmpty()) {
            Text("Feature catalogue could not be loaded. Rebuild the app with feature_catalog.json included.", color = Color(0xFFFFB7C5), modifier = Modifier.padding(18.dp))
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 22.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filtered, key = { it.id }) { feature ->
                    Surface(color = Color(0xFF171B25), shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(feature.code, color = Color(0xFFFF6684), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.weight(1f))
                                val stateColor = when (feature.status) {
                                    "Implemented" -> Color(0xFF70D6A0)
                                    "In Progress" -> Color(0xFFFFC46B)
                                    else -> Color(0xFF9AA4B5)
                                }
                                Text("Source: "+feature.status, color = stateColor, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Text(feature.title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            Text(feature.category + " · " + feature.source, color = Color(0xFFFF9BAF), fontSize = 10.sp)
                            if (feature.description.isNotBlank()) Text(feature.description, color = Color(0xFFD5DAE4), fontSize = 12.sp)
                            if (feature.notes.isNotBlank()) Text(feature.notes, color = Color(0xFF9AA4B5), fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    }
}
