package com.pmbsiam.genzvid

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.json.JSONObject

@Composable
internal fun AccountLifecycleScreen(store:SupabaseStore,modifier:Modifier=Modifier) {
    val scope= rememberCoroutineScope()
    var current by remember { mutableStateOf(JSONObject().put("status","Loading…")) }
    var confirmation by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    fun refresh() {
        scope.launch {
            busy=true
            try { current=store.accountLifecycleStatus() }
            catch(e:Exception) { message=e.message ?: "Could not load account status." }
            finally { busy=false }
        }
    }
    fun perform(action:String,phrase:String="") {
        scope.launch {
            busy=true
            message=""
            try {
                val response=store.accountLifecycleAction(action,phrase)
                message=response.optString("message").ifBlank { "Account request completed." }
                current=store.accountLifecycleStatus()
                confirmation=""
            } catch(e:Exception) { message=e.message ?: "Account request failed." }
            finally { busy=false }
        }
    }
    LaunchedEffect(Unit) { refresh() }

    Column(modifier.fillMaxSize().background(Color(0xFF090B12)).padding(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
        Text("Account status & deletion",fontSize=23.sp,fontWeight=FontWeight.Black,color=Color.White)
        Text("Manage account access, reactivate your account or request permanent deletion.",fontSize=12.sp,color=Color(0xFF9AA4B5))
        Surface(color=Color(0xFF171B25),shape=RoundedCornerShape(14.dp),modifier=Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                Text("CURRENT ACCOUNT STATUS",color=Color(0xFFFF9BAF),fontSize=10.sp,fontWeight=FontWeight.Bold)
                Text(current.optString("status","Unknown").replace('_',' ').uppercase(),color=Color.White,fontSize=19.sp,fontWeight=FontWeight.Bold)
                val scheduled=current.optString("scheduled_deletion_at","")
                if(scheduled.isNotBlank() && scheduled!="null") Text("Scheduled deletion: $scheduled",color=Color(0xFFFFC46B),fontSize=12.sp)
                val requested=current.optString("requested_at","")
                if(requested.isNotBlank() && requested!="null") Text("Requested: $requested",color=Color(0xFF9AA4B5),fontSize=11.sp)
                OutlinedButton(onClick={refresh()},enabled=!busy,modifier=Modifier.fillMaxWidth()) { Text("Refresh account status") }
            }
        }
        Text("Confirmation",color=Color.White,fontWeight=FontWeight.Bold)
        OutlinedTextField(value=confirmation,onValueChange={confirmation=it},modifier=Modifier.fillMaxWidth(),
            label={Text("Type the exact confirmation phrase")},singleLine=true)
        Surface(color=Color(0xFF171B25),shape=RoundedCornerShape(14.dp),modifier=Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                Text("Deactivate account",color=Color.White,fontWeight=FontWeight.Bold)
                Text("Temporarily blocks account access. You can sign in again and reactivate later.",color=Color(0xFF9AA4B5),fontSize=11.sp)
                Button(onClick={perform("deactivate","DEACTIVATE MY ACCOUNT")},
                    enabled=!busy && confirmation=="DEACTIVATE MY ACCOUNT",modifier=Modifier.fillMaxWidth()) {
                    Text("Deactivate account")
                }
                OutlinedButton(onClick={perform("reactivate")},enabled=!busy,modifier=Modifier.fillMaxWidth()) {
                    Text("Reactivate account")
                }
            }
        }
        Surface(color=Color(0xFF24171B),shape=RoundedCornerShape(14.dp),modifier=Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                Text("Permanent account deletion",color=Color.White,fontWeight=FontWeight.Bold)
                Text("A confirmed request has a 30-day grace period. The server worker checks due requests every 10 minutes. You can cancel before the scheduled deletion date. External platform retention limits may mean some assets cannot be removed immediately.",color=Color(0xFFFFC4CC),fontSize=11.sp)
                Button(onClick={perform("request_deletion","DELETE MY ACCOUNT")},
                    enabled=!busy && confirmation=="DELETE MY ACCOUNT",modifier=Modifier.fillMaxWidth(),
                    colors=ButtonDefaults.buttonColors(containerColor=Color(0xFFB52E4C))) {
                    Text("Request permanent deletion")
                }
                OutlinedButton(onClick={perform("cancel_deletion")},enabled=!busy,modifier=Modifier.fillMaxWidth()) {
                    Text("Cancel deletion request")
                }
            }
        }
        if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        if(message.isNotBlank()) Text(message,color=if(message.contains("failed",true)||message.contains("MFA",true)) Color(0xFFFF9BAF) else Color(0xFF8FE0B0),fontSize=12.sp)
        Text("If multi-factor authentication is enabled on your account, verify your second factor before changing account status.",color=Color(0xFF9AA4B5),fontSize=10.sp)
    }
}
