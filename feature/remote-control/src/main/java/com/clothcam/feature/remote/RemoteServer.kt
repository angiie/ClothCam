package com.clothcam.feature.remote

import com.clothcam.feature.camera.CameraFacade
import com.clothcam.feature.camera.CameraState
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.call
import io.ktor.server.cio.CIO
import io.ktor.server.engine.ApplicationEngine
import io.ktor.server.engine.embeddedServer
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.request.receiveText
import io.ktor.server.response.respond
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import io.ktor.server.websocket.WebSockets
import io.ktor.server.websocket.webSocket
import io.ktor.websocket.CloseReason
import io.ktor.websocket.Frame
import io.ktor.websocket.WebSocketServerSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import java.time.Duration
import java.util.Collections
import java.util.concurrent.atomic.AtomicBoolean

class RemoteServer(
    private val cameraFacade: CameraFacade,
    private val cameraStatusProvider: () -> CameraState,
    private val host: String = "0.0.0.0",
    private val port: Int = 8080
) {
    private val serverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json { ignoreUnknownKeys = true }
    private val started = AtomicBoolean(false)
    private val sessions = Collections.synchronizedSet(mutableSetOf<WebSocketServerSession>())
    private val sessionLastSeen = Collections.synchronizedMap(mutableMapOf<WebSocketServerSession, Long>())
    private var cleanupJob: Job? = null
    private var engine: ApplicationEngine? = null

    fun start() {
        if (!started.compareAndSet(false, true)) return
        engine = embeddedServer(CIO, host = host, port = port) {
            installServer()
        }.start(wait = false)
        startSessionCleanupLoop()
    }

    fun stop() {
        if (!started.compareAndSet(true, false)) return
        serverScope.launch {
            synchronized(sessions) {
                sessions.forEach {
                    runCatching {
                        it.close(CloseReason(CloseReason.Codes.NORMAL, "server_stopping"))
                    }
                }
                sessions.clear()
                sessionLastSeen.clear()
            }
        }
        cleanupJob?.cancel()
        cleanupJob = null
        engine?.stop(1000, 3000)
        engine = null
    }

    fun broadcastCaptureDone(uri: String) {
        broadcast(RemoteEvent(type = "capture_done", uri = uri))
    }

    fun broadcastError(message: String, code: ErrorCode = ErrorCode.EXECUTION_FAILED) {
        broadcast(
            RemoteEvent(
                type = "error",
                message = message,
                errorCode = code.name
            )
        )
    }

    fun broadcastStatus() {
        val status = cameraStatusProvider()
        broadcast(
            RemoteEvent(
                type = "camera_state",
                torchOn = status.torchOn,
                zoomRatio = status.zoomRatio,
                shooting = status.isShooting
            )
        )
    }

    private fun Application.installServer() {
        install(ContentNegotiation) {
            json(json)
        }
        install(WebSockets) {
            pingPeriod = Duration.ofSeconds(15)
            timeout = Duration.ofSeconds(15)
            maxFrameSize = Long.MAX_VALUE
            masking = false
        }
        routing {
            get("/health") {
                call.respondText("ok")
            }
            get("/api/status") {
                call.respond(cameraStatusProvider())
            }
            post("/api/capture") {
                val result = cameraFacade.capture()
                result.onSuccess {
                    broadcastCaptureDone(it)
                    call.respond(mapOf("ok" to true, "uri" to it))
                }.onFailure {
                    broadcastError(it.message ?: "capture_failed")
                    call.respond(HttpStatusCode.InternalServerError, mapOf("error" to "capture_failed"))
                }
            }
            post("/api/torch") {
                val body = parseCommand(call.receiveText())
                if (body?.enabled == null) {
                    call.respond(HttpStatusCode.BadRequest, mapOf("error" to "enabled_required"))
                    return@post
                }
                val result = cameraFacade.setTorch(body.enabled)
                result.onSuccess {
                    broadcastStatus()
                    call.respond(mapOf("ok" to true))
                }.onFailure {
                    broadcastError(it.message ?: "torch_failed")
                    call.respond(HttpStatusCode.InternalServerError, mapOf("error" to "torch_failed"))
                }
            }
            post("/api/zoom") {
                val body = parseCommand(call.receiveText())
                if (body?.ratio == null) {
                    call.respond(HttpStatusCode.BadRequest, mapOf("error" to "ratio_required"))
                    return@post
                }
                val result = cameraFacade.setZoomRatio(body.ratio)
                result.onSuccess {
                    broadcastStatus()
                    call.respond(mapOf("ok" to true))
                }.onFailure {
                    broadcastError(it.message ?: "zoom_failed")
                    call.respond(HttpStatusCode.InternalServerError, mapOf("error" to "zoom_failed"))
                }
            }
            post("/api/lens") {
                val body = parseCommand(call.receiveText())
                if (body?.mode.isNullOrBlank()) {
                    call.respond(HttpStatusCode.BadRequest, mapOf("error" to "mode_required"))
                    return@post
                }
                val result = cameraFacade.switchLens(body!!.mode!!)
                result.onSuccess {
                    broadcastStatus()
                    call.respond(mapOf("ok" to true))
                }.onFailure {
                    broadcastError(it.message ?: "lens_failed")
                    call.respond(HttpStatusCode.InternalServerError, mapOf("error" to "lens_failed"))
                }
            }
            webSocket("/ws") {
                sessions.add(this)
                sessionLastSeen[this] = System.currentTimeMillis()
                sendEvent(
                    RemoteEvent(
                        type = "camera_state",
                        torchOn = cameraStatusProvider().torchOn,
                        zoomRatio = cameraStatusProvider().zoomRatio,
                        shooting = cameraStatusProvider().isShooting
                    )
                )
                try {
                    for (frame in incoming) {
                        sessionLastSeen[this] = System.currentTimeMillis()
                        if (frame is Frame.Text) {
                            handleCommand(frame.readText(), this)
                        }
                    }
                } finally {
                    sessions.remove(this)
                    sessionLastSeen.remove(this)
                }
            }
            get("/") {
                call.respondText(
                    """
                    <!doctype html>
                    <html>
                    <body style="font-family: sans-serif;">
                    <h3>ClothCam Remote</h3>
                    <button onclick="send({type:'capture'})">Capture</button>
                    <button onclick="send({type:'torch',enabled:true})">Torch On</button>
                    <button onclick="send({type:'torch',enabled:false})">Torch Off</button>
                    <button onclick="send({type:'lens',mode:'wide'})">Wide</button>
                    <button onclick="send({type:'lens',mode:'tele'})">Tele</button>
                    <input type="range" min="1" max="10" step="0.1" value="1" oninput="send({type:'zoom',ratio:parseFloat(this.value)})" />
                    <pre id="log"></pre>
                    <script>
                        const log=(m)=>{document.getElementById('log').textContent=m+"\n"+document.getElementById('log').textContent}
                        let ws=null
                        let timer=null
                        function connect(){
                            ws=new WebSocket(`ws://${location.host}/ws`)
                            ws.onopen=()=>{
                                log("connected")
                                if(timer){clearInterval(timer)}
                                timer=setInterval(()=>{if(ws&&ws.readyState===1){ws.send(JSON.stringify({type:'heartbeat'}))}},10000)
                            }
                            ws.onmessage=(e)=>log(e.data)
                            ws.onclose=()=>{
                                log("closed")
                                if(timer){clearInterval(timer)}
                                setTimeout(connect,1500)
                            }
                            ws.onerror=()=>{try{ws.close()}catch(e){}}
                        }
                        function send(obj){if(ws&&ws.readyState===1){ws.send(JSON.stringify(obj))}}
                        connect()
                    </script>
                    </body>
                    </html>
                    """.trimIndent(),
                    ContentType.Text.Html
                )
            }
        }
    }

    private suspend fun handleCommand(raw: String, session: WebSocketServerSession) {
        val command = parseCommand(raw)
        if (command == null) {
            session.sendEvent(RemoteEvent(type = "error", message = "invalid_json", errorCode = ErrorCode.PARAM_INVALID.name))
            return
        }
        when (command.type.lowercase()) {
            "heartbeat" -> {
                sessionLastSeen[session] = System.currentTimeMillis()
                session.sendEvent(RemoteEvent(type = "heartbeat_ack"))
            }
            "capture" -> {
                val result = cameraFacade.capture()
                result.onSuccess { broadcastCaptureDone(it) }
                    .onFailure { broadcastError(it.message ?: "capture_failed") }
            }
            "torch" -> {
                val enabled = command.enabled
                if (enabled == null) {
                    session.sendEvent(RemoteEvent(type = "error", message = "enabled_required", errorCode = ErrorCode.PARAM_INVALID.name))
                    return
                }
                val result = cameraFacade.setTorch(enabled)
                result.onSuccess { broadcastStatus() }
                    .onFailure { broadcastError(it.message ?: "torch_failed") }
            }
            "zoom" -> {
                val ratio = command.ratio
                if (ratio == null) {
                    session.sendEvent(RemoteEvent(type = "error", message = "ratio_required", errorCode = ErrorCode.PARAM_INVALID.name))
                    return
                }
                val result = cameraFacade.setZoomRatio(ratio)
                result.onSuccess { broadcastStatus() }
                    .onFailure { broadcastError(it.message ?: "zoom_failed") }
            }
            "lens" -> {
                val mode = command.mode
                if (mode.isNullOrBlank()) {
                    session.sendEvent(RemoteEvent(type = "error", message = "mode_required", errorCode = ErrorCode.PARAM_INVALID.name))
                    return
                }
                val result = cameraFacade.switchLens(mode)
                result.onSuccess { broadcastStatus() }
                    .onFailure { broadcastError(it.message ?: "lens_failed") }
            }
            else -> {
                session.sendEvent(RemoteEvent(type = "error", message = "unknown_command", errorCode = ErrorCode.PARAM_INVALID.name))
            }
        }
    }

    private fun parseCommand(raw: String): RemoteCommand? {
        return runCatching {
            json.decodeFromString(RemoteCommand.serializer(), raw)
        }.getOrNull()
    }

    private fun broadcast(event: RemoteEvent) {
        serverScope.launch {
            val dead = mutableListOf<WebSocketServerSession>()
            synchronized(sessions) {
                sessions.forEach { session ->
                    val success = runCatching { session.sendEvent(event) }.isSuccess
                    if (success) {
                        sessionLastSeen[session] = System.currentTimeMillis()
                    } else {
                        dead += session
                    }
                }
                sessions.removeAll(dead.toSet())
                dead.forEach { sessionLastSeen.remove(it) }
            }
        }
    }

    private fun startSessionCleanupLoop() {
        cleanupJob?.cancel()
        cleanupJob = serverScope.launch {
            while (isActive && started.get()) {
                delay(30000)
                val now = System.currentTimeMillis()
                val stale = mutableListOf<WebSocketServerSession>()
                synchronized(sessions) {
                    sessions.forEach { session ->
                        val lastSeen = sessionLastSeen[session] ?: 0L
                        if (now - lastSeen > 90000) {
                            stale += session
                        }
                    }
                    stale.forEach { session ->
                        runCatching { session.close(CloseReason(CloseReason.Codes.NORMAL, "idle_timeout")) }
                    }
                    sessions.removeAll(stale.toSet())
                    stale.forEach { sessionLastSeen.remove(it) }
                }
            }
        }
    }

    private suspend fun WebSocketServerSession.sendEvent(event: RemoteEvent) {
        send(Frame.Text(json.encodeToString(RemoteEvent.serializer(), event)))
    }
}
