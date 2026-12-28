package com.pmbsiam.genzvid

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.sqrt

private suspend fun decodeImage(context:Context,uri:Uri):Bitmap? = withContext(Dispatchers.IO) {
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
}

private suspend fun saveImageToGallery(context:Context,bitmap:Bitmap,name:String):Uri? = withContext(Dispatchers.IO) {
    val values=ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME,name)
        put(MediaStore.Images.Media.MIME_TYPE,"image/jpeg")
        if(Build.VERSION.SDK_INT>=Build.VERSION_CODES.Q) {
            put(MediaStore.Images.Media.RELATIVE_PATH,"Pictures/GEN Z VID")
            put(MediaStore.Images.Media.IS_PENDING,1)
        }
    }
    val uri=context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,values) ?: return@withContext null
    try {
        context.contentResolver.openOutputStream(uri)?.use { out ->
            if(!bitmap.compress(Bitmap.CompressFormat.JPEG,94,out)) throw IllegalStateException("Image export failed")
        } ?: throw IllegalStateException("Could not open image output")
        if(Build.VERSION.SDK_INT>=Build.VERSION_CODES.Q) {
            val done=ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING,0) }
            context.contentResolver.update(uri,done,null,null)
        }
        uri
    } catch(e:Exception) {
        context.contentResolver.delete(uri,null,null)
        throw e
    }
}

private fun buildCollage(images:List<Bitmap>,gap:Int=14):Bitmap {
    require(images.isNotEmpty() && images.size<=9) { "Choose between 1 and 9 images." }
    val size=1600
    val cols=ceil(sqrt(images.size.toDouble())).toInt()
    val rows=ceil(images.size.toDouble()/cols).toInt()
    val cellW=(size-gap*(cols+1)).toFloat()/cols
    val cellH=(size-gap*(rows+1)).toFloat()/rows
    val result=Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888)
    val canvas=Canvas(result)
    canvas.drawColor(AndroidColor.rgb(16,21,34))
    val paint=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    images.forEachIndexed { index,bmp ->
        val col=index%cols
        val row=index/cols
        val left=gap+col*(cellW+gap)
        val top=gap+row*(cellH+gap)
        val scale=max(cellW/bmp.width,cellH/bmp.height)
        val w=bmp.width*scale
        val h=bmp.height*scale
        val dest=RectF(left+(cellW-w)/2f,top+(cellH-h)/2f,left+(cellW+w)/2f,top+(cellH+h)/2f)
        val save=canvas.save()
        canvas.clipRect(left,top,left+cellW,top+cellH)
        canvas.drawBitmap(bmp,null,dest,paint)
        canvas.restoreToCount(save)
    }
    return result
}

private fun editPhoto(source:Bitmap,rotation:Int,grayscale:Boolean,brightness:Float):Bitmap {
    val matrix=Matrix().apply { postRotate(rotation.toFloat()) }
    val rotated=Bitmap.createBitmap(source,0,0,source.width,source.height,matrix,true)
    val output=Bitmap.createBitmap(rotated.width,rotated.height,Bitmap.Config.ARGB_8888)
    val canvas=Canvas(output)
    val paint=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    val saturation=if(grayscale) 0f else 1f
    val color=ColorMatrix().apply { setSaturation(saturation) }
    val b=brightness
    val bright=ColorMatrix(floatArrayOf(
        b,0f,0f,0f,0f,
        0f,b,0f,0f,0f,
        0f,0f,b,0f,0f,
        0f,0f,0f,1f,0f
    ))
    color.postConcat(bright)
    paint.colorFilter=ColorMatrixColorFilter(color)
    canvas.drawBitmap(rotated,0f,0f,paint)
    if(rotated!==source) rotated.recycle()
    return output
}

@Composable
fun LocalImageToolsScreen(collage:Boolean,modifier:Modifier=Modifier) {
    val context=LocalContext.current
    val scope= rememberCoroutineScope()
    var selected by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var bitmaps by remember { mutableStateOf<List<Bitmap>>(emptyList()) }
    var source by remember { mutableStateOf<Bitmap?>(null) }
    var preview by remember { mutableStateOf<Bitmap?>(null) }
    var rotation by remember { mutableIntStateOf(0) }
    var grayscale by remember { mutableStateOf(false) }
    var brightness by remember { mutableFloatStateOf(1f) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    val multiPicker=rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        val chosen=uris.take(9)
        selected=chosen
        scope.launch {
            busy=true
            try {
                bitmaps=withContext(Dispatchers.IO) { chosen.mapNotNull { decodeImage(context,it) } }
                if(bitmaps.isEmpty()) status="No supported images could be opened."
                else status="${bitmaps.size} images selected. Ready to make your collage."
            } catch(e:Exception) { status=e.message ?: "Images could not be loaded." }
            finally { busy=false }
        }
    }
    val singlePicker=rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if(uri!=null) scope.launch {
            busy=true
            try {
                source=decodeImage(context,uri)
                preview=null;rotation=0;grayscale=false;brightness=1f
                status=if(source==null) "Image could not be opened." else "Image loaded. Adjust and export."
            } catch(e:Exception) { status=e.message ?: "Image could not be opened." }
            finally { busy=false }
        }
    }
    Column(modifier.fillMaxSize().background(Color(0xFF090B12)).padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
        Text(if(collage) "Collage maker" else "Photo editor",fontSize=24.sp,fontWeight=FontWeight.Black,color=Color.White)
        Text(if(collage) "Combine up to 9 images into a square collage. Images stay on your device." else "Rotate, adjust brightness and convert to black & white. Export stays on your device.",fontSize=12.sp,color=Color(0xFF9AA4B5))
        Button(onClick={ if(collage) multiPicker.launch("image/*") else singlePicker.launch("image/*") },enabled=!busy,modifier=Modifier.fillMaxWidth()) {
            Icon(Icons.Filled.AddPhotoAlternate,null);Spacer(Modifier.width(8.dp));Text(if(collage) "Choose up to 9 images" else "Choose an image")
        }
        if(collage && bitmaps.isNotEmpty()) {
            Text("${bitmaps.size} / 9 selected",color=Color.White,fontWeight=FontWeight.SemiBold)
            LazyRow(horizontalArrangement=Arrangement.spacedBy(7.dp)) {
                items(bitmaps.size) { index ->
                    Surface(color=Color(0xFF171B25),shape=RoundedCornerShape(10.dp)) {
                        Column(Modifier.padding(7.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                            Text("Image ${index+1}",color=Color.White,fontSize=10.sp)
                            Text("${bitmaps[index].width}×${bitmaps[index].height}",color=Color(0xFF9AA4B5),fontSize=9.sp)
                        }
                    }
                }
            }
        }
        if(!collage && source!=null) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                Text("Brightness",color=Color.White,modifier=Modifier.width(90.dp))
                Slider(value=brightness,onValueChange={brightness=it},valueRange=.5f..1.5f,modifier=Modifier.weight(1f))
            }
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically) {
                OutlinedButton(onClick={rotation=(rotation+90)%360}) { Icon(Icons.Filled.RotateRight,null);Text("Rotate 90°") }
                FilterChip(selected=grayscale,onClick={grayscale=!grayscale},label={Text("Black & white")})
            }
        }
        if(status.isNotBlank()) Text(status,color=Color(0xFFFFB7C5),fontSize=11.sp)
        preview?.let { bmp ->
            Image(bmp.asImageBitmap(),null,modifier=Modifier.fillMaxWidth().weight(1f),contentScale=ContentScale.Fit)
        } ?: if(!collage && source!=null) {
            Image(source!!.asImageBitmap(),null,modifier=Modifier.fillMaxWidth().weight(1f),contentScale=ContentScale.Fit)
        } else if(collage && bitmaps.isNotEmpty()) {
            Text("A square 1600 × 1600 collage will be exported.",color=Color(0xFF9AA4B5),modifier=Modifier.weight(1f).wrapContentHeight(Alignment.CenterVertically))
        } else {
            Spacer(Modifier.weight(1f))
        }
        Button(
            onClick={
                scope.launch {
                    busy=true
                    try {
                        val output=withContext(Dispatchers.Default) {
                            if(collage) buildCollage(bitmaps) else editPhoto(source ?: error("Choose an image first."),rotation,grayscale,brightness)
                        }
                        preview=output
                        val name=if(collage) "GEN-Z-VID-Collage.jpg" else "GEN-Z-VID-Edited.jpg"
                        val saved=saveImageToGallery(context,output,name)
                        status=if(saved!=null) "Saved to Pictures/GEN Z VID." else "Could not save image."
                    } catch(e:Exception) { status=e.message ?: "Image export failed." }
                    finally { busy=false }
                }
            },
            enabled=!busy && if(collage) bitmaps.isNotEmpty() else source!=null,
            modifier=Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Filled.Save,null);Spacer(Modifier.width(8.dp));Text(if(busy) "Processing…" else "Export to Gallery")
        }
    }
}
