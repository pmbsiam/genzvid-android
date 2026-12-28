package com.pmbsiam.genzvid

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.util.Patterns
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Build
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.net.URI
import java.util.Locale

private data class CreatorTool(val name:String,val hint:String)
private val creatorTools = listOf(
    CreatorTool("Title length checker","Check title length against a 100-character guide."),
    CreatorTool("Description length checker","Check description length against a 5,000-character guide."),
    CreatorTool("Tag formatter","Turn comma/newline separated words into clean, unique tags."),
    CreatorTool("Hashtag generator","Generate hashtags from keywords."),
    CreatorTool("Hashtag cleaner","Remove punctuation and duplicate hashtags."),
    CreatorTool("Remove duplicate lines","Keep the first occurrence of each line."),
    CreatorTool("Clean blank lines","Trim whitespace and collapse repeated blank lines."),
    CreatorTool("Title Case converter","Capitalize the first letter of each word."),
    CreatorTool("UPPERCASE converter","Convert all text to uppercase."),
    CreatorTool("lowercase converter","Convert all text to lowercase."),
    CreatorTool("Sentence case converter","Capitalize the first character of each sentence."),
    CreatorTool("SEO slug generator","Create a simple URL-safe slug."),
    CreatorTool("Word counter","Count words in your text."),
    CreatorTool("Character counter","Count characters with and without spaces."),
    CreatorTool("Line counter","Count total and non-empty lines."),
    CreatorTool("URL checker","Check whether the input is a valid HTTP/HTTPS URL."),
    CreatorTool("Duration formatter","Convert a duration in seconds to HH:MM:SS."),
    CreatorTool("Video size estimator","Input seconds,bitrate-Mbps to estimate file size."),
    CreatorTool("Aspect ratio calculator","Input width x height to calculate the aspect ratio."),
    CreatorTool("Caption line splitter","Wrap captions into readable lines of about 42 characters.")
)

private fun creatorGcd(a:Int,b:Int):Int = if(b==0) a else creatorGcd(b,a%b)

private fun runCreatorTool(index:Int,raw:String):String {
    val value=raw.trim()
    return when(index) {
        0 -> "Title: ${raw.length}/100 characters\n${if(raw.length<=100) "Within the guide." else "Over the 100-character guide by ${raw.length-100} characters."}"
        1 -> "Description: ${raw.length}/5,000 characters\n${if(raw.length<=5000) "Within the guide." else "Over the 5,000-character guide by ${raw.length-5000} characters."}"
        2 -> value.split(Regex("[,;\\n]+")).map { it.trim().removePrefix("#") }.filter { it.isNotBlank() }.distinctBy { it.lowercase(Locale.ROOT) }.joinToString(", ")
        3 -> value.split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotBlank() }.distinctBy { it.lowercase(Locale.ROOT) }.joinToString(" ") { "#" + it.lowercase(Locale.ROOT) }
        4 -> Regex("#?[\\p{L}\\p{N}_]+").findAll(raw).map { it.value.removePrefix("#") }.filter { it.isNotBlank() }.distinctBy { it.lowercase(Locale.ROOT) }.joinToString(" ") { "#" + it }
        5 -> raw.lines().distinct().joinToString("\n")
        6 -> raw.lines().map { it.trim() }.fold(mutableListOf<String>()) { acc,line ->
            if(line.isEmpty()) { if(acc.isNotEmpty() && acc.last().isNotEmpty()) acc.add("") }
            else acc.add(line)
            acc
        }.joinToString("\n").trim()
        7 -> value.lowercase(Locale.getDefault()).split(Regex("\\s+")).filter { it.isNotBlank() }.joinToString(" ") {
            it.replaceFirstChar { ch -> ch.titlecase(Locale.getDefault()) }
        }
        8 -> raw.uppercase(Locale.getDefault())
        9 -> raw.lowercase(Locale.getDefault())
        10 -> Regex("(^|[.!?]\\s+)([\\p{L}])").replace(value.lowercase(Locale.getDefault())) { m ->
            m.groupValues[1] + m.groupValues[2].uppercase(Locale.getDefault())
        }
        11 -> value.lowercase(Locale.ROOT).replace(Regex("[^\\p{L}\\p{N}]+"),"-").trim('-')
        12 -> "Words: ${Regex("\\S+").findAll(raw).count()}"
        13 -> "Characters (including spaces): ${raw.length}\nCharacters (excluding whitespace): ${raw.count { !it.isWhitespace() }}"
        14 -> "Total lines: ${if(raw.isEmpty()) 0 else raw.lines().size}\nNon-empty lines: ${raw.lines().count { it.isNotBlank() }}"
        15 -> {
            val uri=runCatching { URI(value) }.getOrNull()
            if(uri!=null && (uri.scheme=="https" || uri.scheme=="http") && !uri.host.isNullOrBlank() && Patterns.WEB_URL.matcher(value).matches())
                "Valid web URL\nHost: ${uri.host}\nScheme: ${uri.scheme}"
            else "Not a valid HTTP/HTTPS URL. Include a complete address such as https://example.com"
        }
        16 -> {
            val seconds=value.toLongOrNull()
            if(seconds==null || seconds<0) "Enter a non-negative number of seconds."
            else {
                val h=seconds/3600; val m=(seconds%3600)/60; val s=seconds%60
                "HH:MM:SS  ${String.format(Locale.ROOT,"%02d:%02d:%02d",h,m,s)}\nMM:SS  ${String.format(Locale.ROOT,"%02d:%02d",seconds/60,s)}"
            }
        }
        17 -> {
            val parts=value.split(",").map { it.trim() }
            val seconds=parts.getOrNull(0)?.toDoubleOrNull()
            val mbps=parts.getOrNull(1)?.toDoubleOrNull()
            if(seconds==null || mbps==null || seconds<0 || mbps<=0) "Enter: duration-seconds,bitrate-Mbps\nExample: 600,8"
            else {
                val mb=seconds*mbps*1_000_000.0/8.0/1024.0/1024.0
                "Estimated video size: ${String.format(Locale.ROOT,"%.2f",mb)} MiB\nAssumes constant video bitrate; audio/container overhead is not included."
            }
        }
        18 -> {
            val parts=value.lowercase(Locale.ROOT).split(Regex("[x×, ]+")).filter { it.isNotBlank() }
            val w=parts.getOrNull(0)?.toIntOrNull(); val h=parts.getOrNull(1)?.toIntOrNull()
            if(w==null || h==null || w<=0 || h<=0) "Enter width x height, for example 1920x1080."
            else {
                val d=creatorGcd(w,h)
                "Aspect ratio: ${w/d}:${h/d}\nDecimal ratio: ${String.format(Locale.ROOT,"%.4f",w.toDouble()/h)}\nCommon preset: ${when { w.toDouble()/h>1.7 -> "16:9 landscape"; w.toDouble()/h in 0.62..0.66 -> "9:16 vertical"; w==h -> "1:1 square"; else -> "Custom" }}"
            }
        }
        19 -> {
            if(value.isBlank()) ""
            else {
                val max=42
                val lines=mutableListOf<String>()
                var current=""
                value.split(Regex("\\s+")).filter { it.isNotBlank() }.forEach { word ->
                    if(current.isEmpty()) current=word
                    else if(current.length+1+word.length<=max) current += " "+word
                    else { lines.add(current); current=word }
                }
                if(current.isNotEmpty()) lines.add(current)
                lines.joinToString("\n")
            }
        }
        else -> raw
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreatorToolkitScreen(modifier:Modifier=Modifier) {
    val context=LocalContext.current
    var selected by remember { mutableIntStateOf(0) }
    var expanded by remember { mutableStateOf(false) }
    var input by remember { mutableStateOf("") }
    var copied by remember { mutableStateOf(false) }
    val output=remember(selected,input) { runCreatorTool(selected,input) }
    Column(modifier.fillMaxSize().background(Color(0xFF090B12))) {
        Column(Modifier.padding(horizontal=16.dp,vertical=12.dp),verticalArrangement=Arrangement.spacedBy(5.dp)) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                Icon(Icons.Filled.Build,null,tint=Color(0xFFFF6684))
                Spacer(Modifier.width(8.dp))
                Text("Creator Toolkit",fontSize=24.sp,fontWeight=FontWeight.Black,color=Color.White)
            }
            Text("20 native tools for preparing GEN Z VID uploads and creator content.",fontSize=12.sp,color=Color(0xFF9AA4B5))
        }
        LazyColumn(contentPadding=PaddingValues(horizontal=14.dp,vertical=6.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
            item {
                ExposedDropdownMenuBox(expanded=expanded,onExpandedChange={expanded=it}) {
                    OutlinedTextField(
                        value=creatorTools[selected].name,onValueChange={},readOnly=true,
                        label={Text("Choose a tool")},trailingIcon={ExposedDropdownMenuDefaults.TrailingIcon(expanded)},
                        modifier=Modifier.menuAnchor().fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded=expanded,onDismissRequest={expanded=false}) {
                        creatorTools.forEachIndexed { index,tool ->
                            DropdownMenuItem(text={Text("${index+1}. ${tool.name}")},onClick={selected=index;expanded=false;copied=false})
                        }
                    }
                }
            }
            item {
                Surface(color=Color(0xFF171B25),shape=RoundedCornerShape(16.dp)) {
                    Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                        Text(creatorTools[selected].hint,color=Color(0xFF9AA4B5),fontSize=12.sp)
                        OutlinedTextField(
                            value=input,onValueChange={input=it;copied=false},
                            modifier=Modifier.fillMaxWidth(),minLines=4,
                            label={Text(when(selected){16->"Seconds";17->"Seconds, bitrate Mbps";18->"Width x height";else->"Enter text"})},
                            placeholder={Text(when(selected){2->"music, new song, official video";3->"music new song official video";17->"600,8";18->"1920x1080";else->"Type or paste here..."})}
                        )
                        if(selected==17 || selected==18) Text("Use the example format shown in the input hint.",color=Color(0xFFFFC46B),fontSize=11.sp)
                        Text("RESULT",color=Color(0xFFFF9BAF),fontSize=11.sp,fontWeight=FontWeight.Bold)
                        Surface(color=Color(0xFF0E121A),shape=RoundedCornerShape(10.dp),modifier=Modifier.fillMaxWidth()) {
                            Text(output.ifBlank { "Your result will appear here." },color=Color.White,fontSize=13.sp,modifier=Modifier.padding(12.dp))
                        }
                        Row(horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically) {
                            Button(onClick={
                                val clipboard=context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("GEN Z VID Creator Toolkit",output))
                                copied=true
                            },enabled=output.isNotBlank()) {
                                Icon(Icons.Filled.ContentCopy,null); Spacer(Modifier.width(6.dp)); Text("Copy result")
                            }
                            OutlinedButton(onClick={input="";copied=false}) { Text("Clear") }
                        }
                        if(copied) Text("Copied to clipboard",color=Color(0xFF70D6A0),fontSize=11.sp)
                    }
                }
            }
            item {
                Text("All 20 tools",color=Color.White,fontWeight=FontWeight.Bold,fontSize=14.sp)
                creatorTools.forEachIndexed { index,tool ->
                    TextButton(onClick={selected=index;copied=false},modifier=Modifier.fillMaxWidth()) {
                        Text("${index+1}. ${tool.name}",color=if(selected==index) Color(0xFFFF6684) else Color.White,modifier=Modifier.weight(1f))
                        Text(if(selected==index) "Selected" else "Open",color=Color(0xFF9AA4B5),fontSize=10.sp)
                    }
                }
            }
        }
    }
}
