package com.pmbsiam.genzvid

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription

data class NativeAccessibilityOptions(
    val highContrast:Boolean=false,
    val reduceMotion:Boolean=false,
    val underlineLinks:Boolean=true,
    val screenReaderAnnouncements:Boolean=true
)

val LocalAccessibilityOptions=staticCompositionLocalOf { NativeAccessibilityOptions() }

@Composable
internal fun AccessibilitySettingsScreen(
    textSize:String,
    onTextSize:(String)->Unit,
    options:NativeAccessibilityOptions,
    onOptions:(NativeAccessibilityOptions)->Unit,
    onSkipToContent:()->Unit,
    modifier:Modifier=Modifier
) {
    Column(modifier.fillMaxSize().background(Color(0xFF090B12)).padding(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
        Text("Accessibility",fontSize=24.sp,fontWeight=FontWeight.Black,color=Color.White)
        Text("Native Android accessibility options. Compose controls expose labels and actions to TalkBack; status changes can be announced politely.",fontSize=11.sp,color=Color(0xFF9AA4B5))
        Surface(color=Color(0xFF171B25),shape=RoundedCornerShape(14.dp),modifier=Modifier.fillMaxWidth()) {
            Column(Modifier.padding(13.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                Text("Text size",color=Color.White,fontWeight=FontWeight.Bold)
                Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                    listOf("Default","Large","Extra large").forEach { value ->
                        FilterChip(selected=textSize==value,onClick={onTextSize(value)},label={Text(value,fontSize=10.sp)})
                    }
                }
                HorizontalDivider(color=Color(0xFF303849))
                AccessibilityToggle("High contrast","Increase contrast for Material controls and link text.",options.highContrast) {
                    onOptions(options.copy(highContrast=it))
                }
                AccessibilityToggle("Reduce motion","Prefer static layouts; the native app avoids decorative motion.",options.reduceMotion) {
                    onOptions(options.copy(reduceMotion=it))
                }
                AccessibilityToggle("Underline links","Keep links distinguishable without relying on color alone.",options.underlineLinks) {
                    onOptions(options.copy(underlineLinks=it))
                }
                AccessibilityToggle("Screen reader announcements","Announce important status changes using polite live regions.",options.screenReaderAnnouncements) {
                    onOptions(options.copy(screenReaderAnnouncements=it))
                }
            }
        }
        Button(onClick=onSkipToContent,modifier=Modifier.fillMaxWidth()) { Text("Skip navigation · Go to main content") }
        Text("For final acceptance, test with Android TalkBack, large system font settings and high-contrast display settings on a physical device.",color=Color(0xFFFFB7C5),fontSize=10.sp)
    }
}

@Composable
private fun AccessibilityToggle(title:String,description:String,checked:Boolean,onChecked:(Boolean)->Unit) {
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)) {
            Text(title,color=Color.White,fontWeight=FontWeight.SemiBold,fontSize=13.sp)
            Text(description,color=Color(0xFF9AA4B5),fontSize=10.sp)
        }
        Switch(checked=checked,onCheckedChange=onChecked,modifier=Modifier.semantics { contentDescription=title })
    }
}

@Composable
internal fun accessibilityLiveRegionModifier():Modifier =
    if(LocalAccessibilityOptions.current.screenReaderAnnouncements)
        Modifier.semantics { liveRegion=LiveRegionMode.Polite }
    else Modifier
