package com.pmbsiam.genzvid

import android.content.Intent
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.InputStream
import java.security.MessageDigest
import kotlin.math.min

private const val TELEGRAM_UPLOAD_CHUNK_BYTES=19_922_944L
private const val TELEGRAM_UPLOAD_MAX_BYTES=2_147_483_648L

private suspend fun fingerprintUploadFile(context:android.content.Context,uri:Uri):Pair<String,Long> = withContext(Dispatchers.IO) {
    val digest=MessageDigest.getInstance("SHA-256")
    val input=context.contentResolver.openInputStream(uri) ?: throw IllegalStateException("Cannot open the selected file.")
    var size=0L
    input.use { stream ->
        val buffer=ByteArray(1024*1024)
        while(true) {
            val count=stream.read(buffer)
            if(count<0) break
            if(count==0) continue
            size+=count
            if(size>TELEGRAM_UPLOAD_MAX_BYTES) throw IllegalArgumentException("Maximum supported file size is 2 GB.")
            digest.update(buffer,0,count)
        }
    }
    digest.digest().joinToString("") { "%02x".format(it) } to size
}

private suspend fun skipUploadBytes(input:InputStream,count:Long)=withContext(Dispatchers.IO) {
    var remaining=count
    while(remaining>0) {
        val skipped=input.skip(remaining)
        if(skipped>0) remaining-=skipped
        else {
            if(input.read()<0) throw IllegalStateException("The selected file ended unexpectedly.")
            remaining--
        }
    }
}

private suspend fun readUploadPart(input:InputStream,count:Int):ByteArray=withContext(Dispatchers.IO) {
    val bytes=ByteArray(count)
    var offset=0
    while(offset<count) {
        val read=input.read(bytes,offset,count-offset)
        if(read<0) throw IllegalStateException("The selected file ended unexpectedly.")
        if(read>0) offset+=read
    }
    bytes
}

private fun sha256UploadPart(bytes:ByteArray):String =
    MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

@Composable
internal fun ResumableUploadScreen(store:SupabaseStore,modifier:Modifier=Modifier) {
    val context=LocalContext.current
    val scope= rememberCoroutineScope()
    var fileUri by remember { mutableStateOf<Uri?>(null) }
    var fileName by remember { mutableStateOf("") }
    var mime by remember { mutableStateOf("") }
    var fileBytes by remember { mutableLongStateOf(0L) }
    var fingerprint by remember { mutableStateOf("") }
    var uploadId by remember { mutableStateOf("") }
    var totalChunks by remember { mutableIntStateOf(0) }
    var completedChunks by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var paused by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("Choose a video or audio file to upload.") }
    var resultUrl by remember { mutableStateOf("") }
    var uploadJob by remember { mutableStateOf<Job?>(null) }

    val picker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if(uri!=null) {
            runCatching { context.contentResolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            scope.launch {
                busy=true
                try {
                    val details=context.contentResolver.query(uri,null,null,null,null)?.use { cursor ->
                        if(cursor.moveToFirst()) {
                            val nameIndex=cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            val sizeIndex=cursor.getColumnIndex(OpenableColumns.SIZE)
                            (if(nameIndex>=0) cursor.getString(nameIndex) else null) to
                                (if(sizeIndex>=0 && !cursor.isNull(sizeIndex)) cursor.getLong(sizeIndex) else 0L)
                        } else null
                    }
                    val name=details?.first?.takeIf { !it.isNullOrBlank() } ?: "upload"
                    val rawMime=context.contentResolver.getType(uri).orEmpty().lowercase()
                    val normalized=when(rawMime) {
                        "audio/x-wav" -> "audio/wav"
                        "audio/mp3" -> "audio/mpeg"
                        else -> rawMime
                    }
                    if(normalized !in setOf("video/mp4","video/webm","video/quicktime","audio/mpeg","audio/mp4","audio/ogg","audio/wav","audio/webm")) {
                        throw IllegalArgumentException("Supported formats: MP4, WebM, MOV, MP3, M4A, OGG and WAV.")
                    }
                    val (hash,actualBytes)=fingerprintUploadFile(context,uri)
                    if(actualBytes !in 1..TELEGRAM_UPLOAD_MAX_BYTES) throw IllegalArgumentException("File must be between 1 byte and 2 GB.")
                    fileUri=uri;fileName=name.take(120);mime=normalized;fileBytes=actualBytes;fingerprint=hash;resultUrl=""
                    val saved=store.resumableUploadState()
                    if(saved.optString("fingerprint")==hash && saved.optLong("bytes")==actualBytes) {
                        uploadId=saved.optString("id")
                        status="Same file recognized. Server-confirmed parts can be resumed."
                    } else {
                        uploadId=""
                        completedChunks=0;totalChunks=0
                        status="File ready. Start upload to create a resumable server session."
                    }
                } catch(e:Exception) { status=e.message ?: "Could not read selected file." }
                finally { busy=false }
            }
        }
    }

    fun startOrResume() {
        val uri=fileUri ?: return
        if(busy) return
        paused=false
        busy=true
        uploadJob=scope.launch {
            try {
                var session:JSONObject
                if(uploadId.isBlank()) {
                    session=store.beginResumableUpload(fileName,mime,fileBytes,fingerprint)
                    uploadId=session.optString("id")
                    if(uploadId.isBlank()) throw IllegalStateException("Upload service did not return an upload ID.")
                    store.saveResumableUploadState(uploadId,fingerprint,fileName,mime,fileBytes)
                }
                session=if(uploadId.isNotBlank()) runCatching { store.resumableUploadStatus(uploadId) }.getOrElse {
                    val fresh=store.beginResumableUpload(fileName,mime,fileBytes,fingerprint)
                    uploadId=fresh.optString("id")
                    if(uploadId.isBlank()) throw IllegalStateException("Could not restart the expired upload session.")
                    store.saveResumableUploadState(uploadId,fingerprint,fileName,mime,fileBytes)
                    fresh
                } else store.beginResumableUpload(fileName,mime,fileBytes,fingerprint)
                val chunkSize=session.optLong("chunkSize",TELEGRAM_UPLOAD_CHUNK_BYTES).coerceIn(1,TELEGRAM_UPLOAD_CHUNK_BYTES)
                val chunks=session.optInt("totalChunks",0)
                if(chunks !in 1..108) throw IllegalStateException("Invalid server chunk count.")
                totalChunks=chunks
                val parts=session.optJSONArray("parts")
                val completed=(0 until (parts?.length() ?: 0)).mapNotNull { i ->
                    parts?.optJSONObject(i)?.optInt("index")?.takeIf { it>=0 }
                }.toMutableSet()
                completedChunks=completed.size
                val input=context.contentResolver.openInputStream(uri) ?: throw IllegalStateException("Cannot reopen the selected file.")
                input.use { stream ->
                    for(index in 0 until chunks) {
                        val partBytes=min(chunkSize,fileBytes-index.toLong()*chunkSize).toInt()
                        if(index in completed) {
                            skipUploadBytes(stream,partBytes.toLong())
                            continue
                        }
                        while(paused) delay(250)
                        val part=readUploadPart(stream,partBytes)
                        val digest=sha256UploadPart(part)
                        var attempt=0
                        while(true) {
                            try {
                                store.uploadResumablePart(uploadId,index,digest,part)
                                break
                            } catch(e:Exception) {
                                attempt++
                                if(attempt>=5) throw e
                                status="Part "+(index+1)+"/"+chunks+" is retrying ("+attempt+"/5)…"
                                delay((attempt*1500L).coerceAtMost(6000L))
                            }
                        }
                        completed.add(index)
                        completedChunks=completed.size
                        status="Uploaded part "+(index+1)+" of "+chunks+". You can pause between parts."
                    }
                }
                status="All parts uploaded. Verifying manifest with Telegram…"
                val final=store.finalizeResumableUpload(uploadId)
                resultUrl=final.optString("url")
                if(resultUrl.isBlank()) throw IllegalStateException("Upload completed without a media URL.")
                status="Upload complete · original quality preserved."
                store.clearResumableUploadState()
                uploadId=""
            } catch(e:Exception) {
                status=(e.message ?: "Upload failed.")+" Select Retry to resume from server-confirmed parts."
            } finally {
                busy=false
                paused=false
                uploadJob=null
            }
        }
    }

    Column(modifier.fillMaxSize().background(Color(0xFF090B12)).padding(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
        Text("Resumable media upload",fontSize=23.sp,fontWeight=FontWeight.Black,color=Color.White)
        Text("Direct to the GEN Z VID Telegram storage channel in 19 MiB parts. Same-file retry resumes only missing parts.",fontSize=11.sp,color=Color(0xFF9AA4B5))
        Surface(color=Color(0xFF171B25),shape=RoundedCornerShape(14.dp),modifier=Modifier.fillMaxWidth()) {
            Column(Modifier.padding(13.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                Text(if(fileName.isBlank()) "No file selected" else fileName,color=Color.White,fontWeight=FontWeight.Bold)
                if(fileBytes>0) Text((fileBytes/1024/1024).toString()+" MiB · "+mime,color=Color(0xFF9AA4B5),fontSize=11.sp)
                OutlinedButton(onClick={picker.launch(arrayOf("video/mp4","video/webm","video/quicktime","audio/mpeg","audio/mp4","audio/ogg","audio/wav","audio/webm"))},enabled=!busy,modifier=Modifier.fillMaxWidth()) { Text("Choose video or audio") }
            }
        }
        if(totalChunks>0) {
            LinearProgressIndicator(progress=completedChunks.toFloat()/totalChunks.toFloat(),modifier=Modifier.fillMaxWidth())
            Text(completedChunks.toString()+" / "+totalChunks+" parts confirmed by server",color=Color(0xFFFF9BAF),fontSize=11.sp)
        }
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            Button(onClick={startOrResume()},enabled=!busy && fileUri!=null && fingerprint.isNotBlank(),modifier=Modifier.weight(1f)) {
                Text(if(uploadId.isNotBlank()) "Retry / Resume" else "Start upload")
            }
            if(busy) OutlinedButton(onClick={paused=!paused},modifier=Modifier.weight(1f)) {
                Text(if(paused) "Resume" else "Pause")
            }
        }
        if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        Text(status,color=if(status.contains("failed",true)||status.contains("could not",true)||status.contains("error",true)) Color(0xFFFF9BAF) else Color(0xFF8FE0B0),fontSize=12.sp)
        if(resultUrl.isNotBlank()) {
            Surface(color=Color(0xFF171B25),shape=RoundedCornerShape(12.dp),modifier=Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                    Text("Uploaded media URL",color=Color.White,fontWeight=FontWeight.Bold)
                    Text(resultUrl,color=Color(0xFF9AA4B5),fontSize=10.sp)
                    OutlinedButton(onClick={
                        val clipboard=context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                        clipboard.setPrimaryClip(android.content.ClipData.newPlainText("GEN Z VID media URL",resultUrl))
                        status="Media URL copied."
                    },modifier=Modifier.fillMaxWidth()) { Text("Copy media URL") }
                }
            }
        }
        Text("Pause takes effect after the current part finishes. If the app closes or a transfer fails, select the exact same file again and press Retry / Resume; the server verifies the file fingerprint and completed part hashes.",color=Color(0xFF9AA4B5),fontSize=10.sp)
    }
}
