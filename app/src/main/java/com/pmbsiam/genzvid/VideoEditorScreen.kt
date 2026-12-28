package com.pmbsiam.genzvid

import android.content.ContentValues
import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import kotlin.math.max

private data class TrimResult(val output: File, val durationMs: Long)

private suspend fun readVideoDuration(context: Context, uri: Uri): Long = withContext(Dispatchers.IO) {
    val retriever=MediaMetadataRetriever()
    try {
        retriever.setDataSource(context,uri)
        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
    } finally { retriever.release() }
}

private suspend fun trimVideoCopy(context: Context, uri: Uri, startMs: Long, endMs: Long): TrimResult = withContext(Dispatchers.IO) {
    require(endMs > startMs) { "End time must be after start time." }
    val extractor=MediaExtractor()
    val output=File(context.cacheDir,"genzvid-trim-${System.currentTimeMillis()}.mp4")
    var muxer:MediaMuxer?=null
    var muxerStarted=false
    try {
        context.contentResolver.openFileDescriptor(uri,"r")?.use { descriptor -> extractor.setDataSource(descriptor.fileDescriptor) } ?: throw IllegalStateException("Could not open source video.")
        val trackMap=mutableMapOf<Int,Int>()
        var maxInput=1024*1024
        for(i in 0 until extractor.trackCount) {
            val format=extractor.getTrackFormat(i)
            val mime=format.getString(MediaFormat.KEY_MIME) ?: continue
            if(mime.startsWith("video/") || mime.startsWith("audio/")) {
                trackMap[i]=trackMap.size
                if(format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) maxInput=max(maxInput,format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE))
            }
        }
        require(trackMap.isNotEmpty()) { "No supported audio or video tracks were found." }
        muxer=MediaMuxer(output.absolutePath,MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        for((sourceTrack,_) in trackMap) {
            val format=extractor.getTrackFormat(sourceTrack)
            muxer.addTrack(format)
            extractor.selectTrack(sourceTrack)
        }
        val rotation=runCatching {
            val retriever=MediaMetadataRetriever()
            try { retriever.setDataSource(context,uri); retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0 }
            finally { retriever.release() }
        }.getOrDefault(0)
        if(rotation in listOf(0,90,180,270)) muxer.setOrientationHint(rotation)
        muxer.start();muxerStarted=true
        val buffer=ByteBuffer.allocateDirect(maxInput)
        val info=MediaCodec.BufferInfo()
        val startUs=startMs*1000L
        val endUs=endMs*1000L
        extractor.seekTo(startUs,MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
        while(true) {
            buffer.clear()
            val size=extractor.readSampleData(buffer,0)
            if(size<0) break
            val sampleTime=extractor.sampleTime
            if(sampleTime<0L || sampleTime>endUs) break
            val sourceTrack=extractor.sampleTrackIndex
            val outputTrack=trackMap[sourceTrack]
            if(outputTrack!=null && sampleTime>=startUs) {
                info.set(0,size, sampleTime-startUs, extractor.sampleFlags)
                muxer.writeSampleData(outputTrack,buffer,info)
            }
            if(!extractor.advance()) break
        }
        TrimResult(output,endMs-startMs)
    } catch(e:Exception) {
        output.delete()
        throw e
    } finally {
        if(muxerStarted) runCatching { muxer?.stop() }
        runCatching { muxer?.release() }
        extractor.release()
    }
}

private suspend fun saveTrimmedVideo(context:Context,file:File):Uri?=withContext(Dispatchers.IO) {
    val name="GENZVID_EDIT_${System.currentTimeMillis()}.mp4"
    val values=ContentValues().apply {
        put(MediaStore.Video.Media.DISPLAY_NAME,name)
        put(MediaStore.Video.Media.MIME_TYPE,"video/mp4")
        if(Build.VERSION.SDK_INT>=Build.VERSION_CODES.Q) {
            put(MediaStore.Video.Media.RELATIVE_PATH,"Movies/GEN Z VID")
            put(MediaStore.Video.Media.IS_PENDING,1)
        }
    }
    val uri=context.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI,values) ?: return@withContext null
    try {
        context.contentResolver.openOutputStream(uri)?.use { out -> FileInputStream(file).use { input -> input.copyTo(out) } }
            ?: throw IllegalStateException("Could not open video export destination.")
        if(Build.VERSION.SDK_INT>=Build.VERSION_CODES.Q) {
            val done=ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING,0) }
            context.contentResolver.update(uri,done,null,null)
        }
        uri
    } catch(e:Exception) {
        context.contentResolver.delete(uri,null,null)
        throw e
    }
}

@Composable
fun VideoEditorScreen(modifier:Modifier=Modifier) {
    val context=LocalContext.current
    val scope= rememberCoroutineScope()
    var uri by remember { mutableStateOf<Uri?>(null) }
    var duration by remember { mutableLongStateOf(0L) }
    var startMs by remember { mutableLongStateOf(0L) }
    var endMs by remember { mutableLongStateOf(0L) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { selected ->
        if(selected!=null) scope.launch {
            busy=true;message=""
            try {
                val length=readVideoDuration(context,selected)
                require(length>0L) { "This video could not be read." }
                uri=selected;duration=length;startMs=0L;endMs=length
                message="Video loaded. Choose the section you want to export."
            } catch(e:Exception) { message=e.message ?: "Could not open video." }
            finally { busy=false }
        }
    }
    Column(modifier.fillMaxSize().background(Color(0xFF090B12)).padding(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
        Text("Video editor",fontSize=24.sp,fontWeight=FontWeight.Black,color=Color.White)
        Text("Trim and export a video locally on this device. No API or upload is required.",fontSize=12.sp,color=Color(0xFF9AA4B5))
        Button(onClick={picker.launch("video/*")},enabled=!busy,modifier=Modifier.fillMaxWidth()) {
            Icon(Icons.Filled.VideoLibrary,null);Spacer(Modifier.width(8.dp));Text("Choose video")
        }
        if(uri!=null) {
            Surface(color=Color(0xFF171B25),shape=RoundedCornerShape(14.dp),modifier=Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                    Text("Source video",color=Color.White,fontWeight=FontWeight.Bold)
                    Text(uri.toString(),color=Color(0xFF9AA4B5),fontSize=10.sp,maxLines=2)
                    Text("Start · ${startMs/1000}s",color=Color.White,fontSize=12.sp)
                    Slider(value=startMs.toFloat(),onValueChange={startMs=it.toLong().coerceIn(0L,(endMs-1000L).coerceAtLeast(0L))},valueRange=0f..duration.toFloat())
                    Text("End · ${endMs/1000}s",color=Color.White,fontSize=12.sp)
                    Slider(value=endMs.toFloat(),onValueChange={endMs=it.toLong().coerceIn((startMs+1000L).coerceAtMost(duration),duration)},valueRange=0f..duration.toFloat())
                    Text("Selected length: ${((endMs-startMs).coerceAtLeast(0L))/1000}s · Original: ${duration/1000}s",color=Color(0xFF9AA4B5),fontSize=11.sp)
                    Button(onClick={
                        val source=uri ?: return@Button
                        scope.launch {
                            busy=true;message="Preparing video export…"
                            var temp:File?=null
                            try {
                                val result=trimVideoCopy(context,source,startMs,endMs)
                                temp=result.output
                                val saved=saveTrimmedVideo(context,result.output)
                                require(saved!=null) { "Video was processed but could not be saved to the gallery." }
                                message="Export complete · saved to Movies/GEN Z VID."
                            } catch(e:Exception) { message=e.message ?: "Video export failed." }
                            finally { temp?.delete();busy=false }
                        }
                    },enabled=!busy && endMs>startMs,modifier=Modifier.fillMaxWidth()) {
                        Icon(Icons.Filled.ContentCut,null);Spacer(Modifier.width(8.dp));Text(if(busy)"Processing…" else "Trim and export MP4")
                    }
                }
            }
        } else {
            Surface(color=Color(0xFF171B25),shape=RoundedCornerShape(14.dp),modifier=Modifier.fillMaxWidth()) {
                Text("Select a video to set the start and end points.",Modifier.padding(16.dp),color=Color(0xFF9AA4B5),fontSize=12.sp)
            }
        }
        if(message.isNotBlank()) Text(message,color=if(message.contains("complete")) Color(0xFF8FE0B0) else Color(0xFFFFC3C3),fontSize=12.sp)
        Text("Note: this is a lossless stream-copy trim. The exact cut may align to nearby keyframes; advanced transitions, effects, music mixing and re-encoding are separate editor capabilities.",color=Color(0xFF9AA4B5),fontSize=10.sp)
    }
}
