package com.pmbsiam.genzvid

import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

internal class RealtimeSyncClient(
    private val store:SupabaseStore,
    private val onChange:(String,String,String)->Unit,
    private val onStatus:(String)->Unit
) {
    private val client=OkHttpClient.Builder().pingInterval(25,TimeUnit.SECONDS).build()
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.IO)
    private val main=Handler(Looper.getMainLooper())
    @Volatile private var socket:WebSocket?=null
    @Volatile private var active=false
    private var heartbeatJob:Job?=null
    private var reconnectJob:Job?=null
    private var reconnectAttempt=0
    private var refCounter=2

    private fun status(value:String) { main.post { if(active) onStatus(value) } }
    private fun changed(collection:String,path:String,event:String) {
        main.post { if(active) onChange(collection,path,event) }
    }

    fun start() {
        if(active) return
        active=true
        scope.launch { connect() }
    }

    private suspend fun connect() {
        if(!active) return
        try {
            val token=store.realtimeAccessToken()
            val request=Request.Builder().url(store.realtimeEndpoint())
                .header("apikey",store.realtimeApiKey())
                .header("Authorization","Bearer "+token)
                .build()
            socket=client.newWebSocket(request,object:WebSocketListener() {
                override fun onOpen(webSocket:WebSocket,response:Response) {
                    socket=webSocket
                    val changes=JSONArray().put(JSONObject().put("event","*").put("schema","public").put("table","gen_documents"))
                    val config=JSONObject()
                        .put("broadcast",JSONObject().put("ack",false).put("self",false))
                        .put("presence",JSONObject().put("key",""))
                        .put("postgres_changes",changes)
                        .put("private",false)
                    val payload=JSONObject().put("config",config).put("access_token",token)
                    val join=JSONObject().put("topic","realtime:public:gen_documents")
                        .put("event","phx_join").put("payload",payload).put("ref","1").put("join_ref","1")
                    webSocket.send(join.toString())
                    heartbeatJob?.cancel()
                    heartbeatJob=scope.launch {
                        while(isActive && active) {
                            delay(25_000)
                            val ref=refCounter++.toString()
                            socket?.send(JSONObject().put("topic","phoenix").put("event","heartbeat")
                                .put("payload",JSONObject()).put("ref",ref).toString())
                        }
                    }
                }

                override fun onMessage(webSocket:WebSocket,text:String) {
                    runCatching {
                        val message=JSONObject(text)
                        val event=message.optString("event")
                        val payload=message.optJSONObject("payload") ?: JSONObject()
                        if(event=="phx_reply") {
                            val statusValue=payload.optString("status")
                            if(statusValue=="ok") {
                                reconnectAttempt=0
                                status("Realtime sync connected.")
                            } else if(statusValue=="error") {
                                status("Realtime subscription rejected; reconnecting.")
                                scheduleReconnect()
                            }
                        } else if(event=="postgres_changes") {
                            val data=payload.optJSONObject("data") ?: payload
                            val record=data.optJSONObject("record") ?: data.optJSONObject("new")
                            val old=data.optJSONObject("old")
                            val collection=record?.optString("collection_path").orEmpty()
                                .ifBlank { old?.optString("collection_path").orEmpty() }
                            val path=record?.optString("path").orEmpty()
                                .ifBlank { old?.optString("path").orEmpty() }
                            val type=data.optString("type",message.optString("eventType",event))
                            if(collection.isNotBlank() || path.isNotBlank()) changed(collection,path,type)
                        }
                    }
                }

                override fun onClosing(webSocket:WebSocket,code:Int,reason:String) {
                    webSocket.close(code,reason)
                }

                override fun onClosed(webSocket:WebSocket,code:Int,reason:String) {
                    heartbeatJob?.cancel()
                    if(active) { status("Realtime connection closed; reconnecting…"); scheduleReconnect() }
                }

                override fun onFailure(webSocket:WebSocket,t:Throwable,response:Response?) {
                    heartbeatJob?.cancel()
                    if(active) { status("Realtime disconnected; reconnecting…"); scheduleReconnect() }
                }
            })
        } catch(e:Exception) {
            status("Realtime unavailable: "+(e.message ?: "connection error"))
            scheduleReconnect()
        }
    }

    private fun scheduleReconnect() {
        if(!active || reconnectJob?.isActive==true) return
        reconnectJob=scope.launch {
            val wait=(1000L shl reconnectAttempt.coerceAtMost(5)).coerceAtMost(30_000L)
            reconnectAttempt=(reconnectAttempt+1).coerceAtMost(6)
            delay(wait)
            if(active) connect()
        }
    }

    fun stop() {
        active=false
        heartbeatJob?.cancel()
        reconnectJob?.cancel()
        socket?.close(1000,"App session stopped")
        socket=null
        scope.cancel()
        client.dispatcher.executorService.shutdown()
        client.connectionPool.evictAll()
    }
}
