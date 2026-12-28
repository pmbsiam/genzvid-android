package com.pmbsiam.genzvid

import android.content.Context
import android.media.projection.MediaProjection
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.SurfaceView
import io.agora.rtc2.ChannelMediaOptions
import io.agora.rtc2.Constants
import io.agora.rtc2.IRtcEngineEventHandler
import io.agora.rtc2.RtcEngine
import io.agora.rtc2.RtcEngineConfig
import io.agora.rtc2.video.ScreenCaptureParameters
import io.agora.rtc2.video.VideoCanvas

internal class AgoraRtcController(
    context:Context,
    private val onStatus:(String)->Unit,
    private val onRemoteUsers:(Set<Int>)->Unit,
    private val onConnectionState:(Int)->Unit
) {
    private val appContext=context.applicationContext
    private val mainHandler=Handler(Looper.getMainLooper())
    private fun postStatus(value:String) { mainHandler.post { onStatus(value) } }
    private fun postUsers(values:Set<Int>) { mainHandler.post { onRemoteUsers(values) } }
    private fun postConnection(value:Int) { mainHandler.post { onConnectionState(value) } }
    private var engine:RtcEngine?=null
    private var roomMode:String="live_video"
    private var isPublisher=true
    private var cameraEnabled=true
    private var micEnabled=true
    private var screenSharing=false
    private var currentChannel:String=""
    private var currentUid:Int=0

    fun join(credentials:org.json.JSONObject,mode:String,publisher:Boolean) {
        val appId=credentials.optString("appId")
        val token=credentials.optString("token")
        val channel=credentials.optString("channel")
        val uid=credentials.optInt("uid",0)
        require(appId.matches(Regex("^[a-fA-F0-9]{32}$"))) { "Agora App ID is not configured." }
        require(token.isNotBlank() && channel.isNotBlank() && uid>0) { "RTC token response is incomplete." }
        leave()
        roomMode=mode
        isPublisher=publisher
        currentChannel=channel
        currentUid=uid
        val handler=object:IRtcEngineEventHandler() {
            override fun onJoinChannelSuccess(channel:String?,uid:Int,elapsed:Int) {
                postStatus("Connected to $channel · UID $uid")
            }
            override fun onUserJoined(uid:Int,elapsed:Int) {
                remoteUsers=remoteUsers+uid
                postUsers(remoteUsers)
            }
            override fun onUserOffline(uid:Int,reason:Int) {
                remoteUsers=remoteUsers-uid
                postUsers(remoteUsers)
            }
            override fun onPermissionError(permission:Int) {
                postStatus(if(permission==2) "Android screen-capture permission is required." else "Agora device permission error: $permission")
            }
            override fun onConnectionStateChanged(state:Int,reason:Int) {
                postConnection(state)
                val text=when(state) {
                    Constants.CONNECTION_STATE_CONNECTED -> "Media connection connected"
                    Constants.CONNECTION_STATE_RECONNECTING -> "Connection interrupted · reconnecting…"
                    Constants.CONNECTION_STATE_FAILED -> "Media connection failed · reason $reason"
                    else -> "Media connection state $state · reason $reason"
                }
                postStatus(text)
            }
            override fun onTokenPrivilegeWillExpire(token:String?) {
                postStatus("RTC token is expiring; renewing secure session…")
            }
            override fun onError(error:Int) {
                postStatus("Agora RTC error $error")
            }
        }
        val config=RtcEngineConfig().apply {
            mContext=appContext
            mAppId=appId
            mEventHandler=handler
        }
        val rtc=RtcEngine.create(config)
        engine=rtc
        rtc.enableAudio()
        val videoMode=mode.endsWith("_video")
        if(videoMode && publisher) {
            rtc.enableVideo()
            rtc.startPreview()
        }
        val liveMode=mode.startsWith("live_")
        val options=ChannelMediaOptions().apply {
            channelProfile=if(liveMode) Constants.CHANNEL_PROFILE_LIVE_BROADCASTING else Constants.CHANNEL_PROFILE_COMMUNICATION
            clientRoleType=if(publisher) Constants.CLIENT_ROLE_BROADCASTER else Constants.CLIENT_ROLE_AUDIENCE
            audienceLatencyLevel=Constants.AUDIENCE_LATENCY_LEVEL_ULTRA_LOW_LATENCY
            autoSubscribeAudio=true
            autoSubscribeVideo=true
            enableAudioRecordingOrPlayout=true
            publishMicrophoneTrack=publisher && (mode.endsWith("_audio") || mode.endsWith("_video"))
            publishCameraTrack=publisher && videoMode
            publishScreenCaptureVideo=false
            publishScreenCaptureAudio=false
        }
        val result=rtc.joinChannel(token,channel,uid,options)
        if(result!=0) {
            engine=null
            RtcEngine.destroy()
            throw IllegalStateException("Agora joinChannel failed with code $result")
        }
        onStatus("Connecting to secure media channel…")
    }

    private var remoteUsers:Set<Int> = emptySet()
    fun setupLocalVideo(view:SurfaceView) {
        engine?.setupLocalVideo(VideoCanvas(view,VideoCanvas.RENDER_MODE_HIDDEN,0))
    }

    fun setupRemoteVideo(uid:Int,view:SurfaceView) {
        view.setZOrderMediaOverlay(true)
        engine?.setupRemoteVideo(VideoCanvas(view,VideoCanvas.RENDER_MODE_HIDDEN,uid))
    }

    fun muteMicrophone(muted:Boolean) {
        micEnabled=!muted
        engine?.muteLocalAudioStream(muted)
    }

    fun muteCamera(muted:Boolean) {
        cameraEnabled=!muted
        engine?.muteLocalVideoStream(muted)
    }

    fun switchCamera() {
        engine?.switchCamera()
    }

    fun renewToken(token:String) {
        if(token.isNotBlank()) engine?.renewToken(token)
    }

    fun startScreenShare(projection:MediaProjection?):String {
        val rtc=engine ?: return "Join a room before sharing your screen."
        if(!isPublisher) return "Only hosts and approved speakers can share their screen."
        if(!roomMode.endsWith("_video")) return "Screen sharing requires a video room."
        if(projection==null) return "Android did not return screen-capture permission."
        return try {
            val params=ScreenCaptureParameters().apply {
                captureVideo=true
                captureAudio=false
                videoCaptureParameters.width=720
                videoCaptureParameters.height=1280
                videoCaptureParameters.framerate=15
            }
            rtc.setScreenCaptureScenario(Constants.SCREEN_SCENARIO_DOCUMENT)
            val captureResult=rtc.startScreenCapture(params)
            if(captureResult!=0) "Screen capture could not start (code $captureResult)."
            else {
                val projectionResult=rtc.setExternalMediaProjection(projection)
                if(projectionResult!=0) {
                    rtc.stopScreenCapture()
                    "Android media projection could not attach (code $projectionResult)."
                } else {
                    val publishResult=rtc.updateChannelMediaOptions(ChannelMediaOptions().apply {
                        clientRoleType=Constants.CLIENT_ROLE_BROADCASTER
                        enableAudioRecordingOrPlayout=true
                        publishMicrophoneTrack=micEnabled
                        publishCameraTrack=false
                        publishScreenCaptureVideo=true
                        publishScreenCaptureAudio=false
                        autoSubscribeAudio=true
                        autoSubscribeVideo=true
                    })
                    if(publishResult!=0) {
                        rtc.stopScreenCapture()
                        "Screen sharing publish setup failed (code $publishResult)."
                    } else {
                        screenSharing=true
                        "Screen sharing started. Android's foreground notification remains visible while sharing."
                    }
                }
            }
        } catch(e:Exception) { e.message ?: "Screen sharing could not start." }
    }

    fun stopScreenShare():String {
        val rtc=engine ?: return "No active media session."
        return runCatching {
            rtc.stopScreenCapture()
            screenSharing=false
            rtc.updateChannelMediaOptions(ChannelMediaOptions().apply {
                clientRoleType=Constants.CLIENT_ROLE_BROADCASTER
                enableAudioRecordingOrPlayout=true
                publishMicrophoneTrack=micEnabled
                publishCameraTrack=cameraEnabled && roomMode.endsWith("_video")
                publishScreenCaptureVideo=false
                publishScreenCaptureAudio=false
                autoSubscribeAudio=true
                autoSubscribeVideo=true
                enableAudioRecordingOrPlayout=true
            })
            "Screen sharing stopped."
        }.getOrElse { it.message ?: "Could not stop screen sharing." }
    }

    fun leave() {
        runCatching { if(screenSharing) engine?.stopScreenCapture() }
        screenSharing=false
        runCatching { engine?.leaveChannel() }
        engine=null
        remoteUsers=emptySet()
        postUsers(emptySet())
        currentChannel=""
        currentUid=0
        postConnection(Constants.CONNECTION_STATE_DISCONNECTED)
        runCatching { RtcEngine.destroy() }
    }

    fun release() = leave()
}
