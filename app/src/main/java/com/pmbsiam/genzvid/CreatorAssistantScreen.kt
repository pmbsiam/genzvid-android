package com.pmbsiam.genzvid

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

private val assistantToolNames = listOf(
    "Video title ideas","Caption ideas","Hashtag suggestions","Comment reply ideas",
    "Smart reply templates","Writing starter","Content summary","Language detector",
    "Grammar and punctuation cleaner","Search query suggestions","Video chapter formatter",
    "SRT subtitle builder","Caption line wrapper","Transcript cleaner","Keyword extractor",
    "Video description builder","Pinned comment builder","Community poll builder",
    "Playlist description builder","Upload checklist generator"
)

private fun assistantTransform(index:Int, raw:String):String {
    val value=raw.trim()
    if(value.isBlank()) return "Enter some text to get a result."
    val words=value.split(Regex("\\s+")).filter { it.isNotBlank() }
    val clean=value.replace(Regex("\\s+")," ").trim()
    val keywords=words.map { it.trim(',', '.', '!', '?', ':', ';', '#', '@', '(', ')') }
        .filter { it.length>2 }.distinctBy { it.lowercase(Locale.ROOT) }.take(12)
    return when(index) {
        0 -> listOf("The Complete Guide to "+clean,"What You Need to Know About "+clean,clean+" | Tips, Highlights & More","I Tried "+clean+" — Here's What Happened","Everything About "+clean+" in One Video").joinToString("\n")
        1 -> listOf("A little update about "+clean+" ✨","Watch till the end and tell me what you think!","What is your favourite part? Let me know below 👇","Thanks for being part of the GEN Z VID community ❤️","New upload is here — enjoy and share!").joinToString("\n")
        2 -> keywords.joinToString(" ") { "#"+it.replace(Regex("[^\\p{L}\\p{N}_]"),"") }+"\n#GENZVID #NewVideo #Creator"
        3 -> listOf("Thanks for sharing your thoughts! ❤️","Appreciate your feedback. More updates coming soon!","That is a great point — thanks for joining the discussion.","Glad you enjoyed it! 🙌","Thanks for watching and supporting the channel!").joinToString("\n")
        4 -> listOf("Yes, absolutely!","Thanks, I appreciate it!","I'll check and get back to you.","Great idea — let's do it!","Thanks for letting me know.").joinToString("\n")
        5 -> "Create a post about: "+clean+"\n\n1. Start with the main idea.\n2. Explain why it matters.\n3. Share one useful example.\n4. End with a question for your audience."
        6 -> {
            val sentences=value.split(Regex("(?<=[.!?])\\s+")).filter { it.isNotBlank() }
            if(sentences.size<=3) sentences.joinToString(" ") else (sentences.take(2)+sentences.last()).joinToString(" ")
        }
        7 -> when {
            Regex("[\\u0980-\\u09FF]").containsMatchIn(value) -> "Likely language: Bengali (বাংলা)"
            Regex("[\\u0600-\\u06FF]").containsMatchIn(value) -> "Likely language: Arabic"
            Regex("[\\u0900-\\u097F]").containsMatchIn(value) -> "Likely language: Devanagari (Hindi/related)"
            Regex("[A-Za-z]").containsMatchIn(value) -> "Likely language: English or another Latin-script language"
            else -> "Language could not be identified from the available script clues."
        }
        8 -> clean.replace(Regex("\\s+([,.!?])"),"$1")
            .replace(Regex("([.!?])(?=[A-Za-z])"),"$1 ")
            .replaceFirstChar { it.titlecase(Locale.getDefault()) }
            .let { if(it.lastOrNull() in listOf('.', '!', '?')) it else it+"." }
        9 -> listOf(clean,clean+" tutorial",clean+" review","how to "+clean,"best tips for "+clean).distinct().joinToString("\n")
        10 -> value.lines().mapIndexedNotNull { i,line ->
            val parts=line.split(Regex("\\s+",limit=2))
            if(parts.size<2) null else {
                val time=parts[0].trim()
                val title=parts[1].trim()
                val normalized=when {
                    Regex("^\\d{1,2}:\\d{2}:\\d{2}$").matches(time) -> time
                    Regex("^\\d{1,2}:\\d{2}$").matches(time) -> "00:"+time
                    else -> null
                }
                normalized?.let { (i+1).toString()+". "+it+" — "+title }
            }
        }.ifEmpty { listOf("Enter one chapter per line, for example:","00:00 Introduction","02:35 Main topic").joinToString("\n") }.joinToString("\n")
        11 -> value.lines().filter { it.isNotBlank() }.mapIndexed { i,line ->
            val start=i*3
            val end=start+3
            fun stamp(seconds:Int)="00:"+String.format(Locale.ROOT,"%02d",seconds/60)+":"+String.format(Locale.ROOT,"%02d",seconds%60)+",000"
            (i+1).toString()+"\n"+stamp(start)+" --> "+stamp(end)+"\n"+line.trim()+"\n"
        }.joinToString("\n").ifBlank { "Enter one subtitle sentence per line. Each line is assigned a 3-second placeholder duration." }
        12 -> {
            val result=mutableListOf<String>(); var current=""
            clean.split(" ").forEach { w ->
                if(current.isEmpty()) current=w
                else if(current.length+1+w.length<=42) current+=" "+w
                else { result.add(current); current=w }
            }
            if(current.isNotEmpty()) result.add(current)
            result.joinToString("\n")
        }
        13 -> value.lines().map { it.trim().replace(Regex("\\s+")," ") }.filter { it.isNotBlank() }.joinToString("\n")
        14 -> keywords.joinToString(", ")
        15 -> clean+"\n\nIn this video, we cover the key points, useful details and practical takeaways.\n\nSubscribe/follow for more updates, and share your thoughts in the comments."
        16 -> "📌 What do you think about this?\n\n"+clean+"\n\nShare your opinion below — your feedback matters!"
        17 -> "POLL: "+clean+"\n\nOption 1: Yes\nOption 2: No\nOption 3: Not sure\nOption 4: Other (comment below)"
        18 -> clean+"\n\nA collection of videos selected for easy watching. Save this playlist and check back for new additions."
        19 -> listOf("☐ Confirm title and description","☐ Add a clear thumbnail","☐ Check visibility and audience settings","☐ Review captions and spelling","☐ Verify video and audio playback","☐ Add relevant tags and playlist","☐ Preview before publishing").joinToString("\n")
        else -> clean
    }
}

@Composable
fun CreatorAssistantScreen(modifier:Modifier=Modifier) {
    val context=LocalContext.current
    var selected by remember { mutableIntStateOf(0) }
    var input by remember { mutableStateOf("") }
    var voiceStatus by remember { mutableStateOf("") }
    var speechResult by remember { mutableStateOf("") }
    var recognizer by remember { mutableStateOf<SpeechRecognizer?>(null) }
    val output=remember(selected,input) { assistantTransform(selected,input) }
    val tts=remember { TextToSpeech(context) {} }
    DisposableEffect(Unit) {
        onDispose { recognizer?.destroy(); tts.stop(); tts.shutdown() }
    }
    val speechPermission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if(!granted) voiceStatus="Microphone permission was not granted."
        else if(!SpeechRecognizer.isRecognitionAvailable(context)) voiceStatus="Speech recognition is not available on this device."
        else runCatching {
            recognizer?.destroy()
            val engine=SpeechRecognizer.createSpeechRecognizer(context)
            recognizer=engine
            engine.setRecognitionListener(object:RecognitionListener {
                override fun onReadyForSpeech(params:android.os.Bundle?) { voiceStatus="Listening…" }
                override fun onBeginningOfSpeech() { voiceStatus="Listening to your voice…" }
                override fun onRmsChanged(rmsdB:Float) {}
                override fun onBufferReceived(buffer:ByteArray?) {}
                override fun onEndOfSpeech() { voiceStatus="Processing speech…" }
                override fun onError(error:Int) { voiceStatus="Speech recognition error: "+error }
                override fun onResults(results:android.os.Bundle?) {
                    val text=results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                    if(text.isNotBlank()) { speechResult=text; input=if(input.isBlank()) text else input+"\n"+text; voiceStatus="Speech added to input." }
                    else voiceStatus="No speech was recognized."
                }
                override fun onPartialResults(partialResults:android.os.Bundle?) {}
                override fun onEvent(eventType:Int,params:android.os.Bundle?) {}
            })
            val intent=Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE,Locale.getDefault())
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS,false)
            }
            engine.startListening(intent)
        }.onFailure { voiceStatus=it.message ?: "Could not start speech recognition." }
    }
    Column(modifier.fillMaxSize().background(Color(0xFF090B12))) {
        Column(Modifier.padding(horizontal=16.dp,vertical=12.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) {
            Text("Creator Assistant · 20 tools",fontSize=23.sp,fontWeight=FontWeight.Black,color=Color.White)
            Text("Offline writing helpers, chapter/subtitle formatting and Android voice tools. Suggestions are templates, not AI-generated advice.",fontSize=11.sp,color=Color(0xFF9AA4B5))
        }
        LazyColumn(contentPadding=PaddingValues(horizontal=14.dp,vertical=8.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
            item {
                Surface(color=Color(0xFF171B25),shape=RoundedCornerShape(14.dp)) {
                    Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                        Text("Choose a tool",color=Color(0xFFFF9BAF),fontWeight=FontWeight.Bold,fontSize=12.sp)
                        assistantToolNames.forEachIndexed { i,name ->
                            TextButton(onClick={selected=i},modifier=Modifier.fillMaxWidth()) {
                                Text((i+1).toString()+". "+name,modifier=Modifier.weight(1f),color=if(selected==i) Color(0xFFFF6684) else Color.White)
                                Text(if(selected==i) "Selected" else "Open",color=Color(0xFF9AA4B5),fontSize=10.sp)
                            }
                        }
                    }
                }
            }
            item {
                Surface(color=Color(0xFF171B25),shape=RoundedCornerShape(14.dp)) {
                    Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(9.dp)) {
                        Text(assistantToolNames[selected],color=Color.White,fontWeight=FontWeight.Bold,fontSize=17.sp)
                        OutlinedTextField(value=input,onValueChange={input=it},modifier=Modifier.fillMaxWidth(),minLines=4,
                            label={Text("Text / keywords / chapter lines")},placeholder={Text("Type or paste content here…")})
                        Text("RESULT",color=Color(0xFFFF9BAF),fontWeight=FontWeight.Bold,fontSize=11.sp)
                        Surface(color=Color(0xFF0E121A),shape=RoundedCornerShape(10.dp),modifier=Modifier.fillMaxWidth()) {
                            Text(output,Modifier.padding(12.dp),color=Color.White,fontSize=13.sp)
                        }
                        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                            Button(onClick={
                                val clip=context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                clip.setPrimaryClip(android.content.ClipData.newPlainText("GEN Z VID Creator Assistant",output))
                                voiceStatus="Result copied."
                            },enabled=output.isNotBlank()) { Text("Copy result") }
                            OutlinedButton(onClick={input="";voiceStatus=""}) { Text("Clear") }
                        }
                    }
                }
            }
            item {
                Surface(color=Color(0xFF171B25),shape=RoundedCornerShape(14.dp)) {
                    Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                        Text("Voice tools",color=Color.White,fontWeight=FontWeight.Bold)
                        OutlinedButton(onClick={speechPermission.launch(Manifest.permission.RECORD_AUDIO)},modifier=Modifier.fillMaxWidth()) {
                            Icon(Icons.Filled.Mic,null); Spacer(Modifier.width(7.dp)); Text("Speech to text")
                        }
                        OutlinedButton(onClick={
                            if(output.isNotBlank()) {
                                tts.language=Locale.getDefault()
                                tts.speak(output,TextToSpeech.QUEUE_FLUSH,null,"genzvid-creator-output")
                                voiceStatus="Speaking result…"
                            }
                        },enabled=output.isNotBlank(),modifier=Modifier.fillMaxWidth()) {
                            Icon(Icons.Filled.VolumeUp,null); Spacer(Modifier.width(7.dp)); Text("Read result aloud")
                        }
                        if(speechResult.isNotBlank()) Text("Recognized: "+speechResult,color=Color(0xFF9AA4B5),fontSize=11.sp)
                        if(voiceStatus.isNotBlank()) Text(voiceStatus,color=Color(0xFFFFB7C5),fontSize=11.sp)
                    }
                }
            }
        }
    }
}
