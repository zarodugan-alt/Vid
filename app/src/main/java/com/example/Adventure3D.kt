package com.example

import android.content.Context
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.view.MotionEvent
import android.opengl.Matrix
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Games
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

private val Night = Color(0xFF0A1C27.toInt())
private val Glass = Color(0xD9172D3A.toInt())
private val Aqua = Color(0xFF7CE3D2.toInt())
private val Gold = Color(0xFFFFD274.toInt())
private val Pale = Color(0xFFEAF4EE.toInt())

private enum class PlayMode(val title: String, val sub: String, val tint: Color) {
    HOME("WORLD GAMES", "Choose an adventure", Aqua),
    ADVENTURE("THE LOST CONSTELLATION", "Explore the wilds · gather the fallen star shards", Gold),
    RACE("SKYBRIDGE SPRINT", "Fly through every gate before the sun sets", Color(0xFF69D7FF.toInt())),
    RELICS("RELIC RALLY", "Seek the old-world treasures hidden across the island", Color(0xFFEF9BFF.toInt())),
    ARCHERY("WILDFIRE ARCHERY", "Aim, loose, and strike five targets in the forest", Color(0xFFFF9074.toInt()));

    val playable get() = this != HOME
}

private data class HudState(
    val mode: PlayMode,
    val objective: String,
    val progress: String,
    val timer: String,
    val message: String,
    val completed: Boolean,
    val best: String,
)

private class GameSession(context: Context) {
    private val prefs = context.getSharedPreferences("aetherwild-progress", Context.MODE_PRIVATE)
    @Volatile var mode: PlayMode = PlayMode.HOME
        private set
    @Volatile var playerX = 0f
        private set
    @Volatile var playerZ = 0f
        private set
    @Volatile var playerY = 0f
        private set
    @Volatile var yaw = 0f
        private set
    @Volatile var stickX = 0f
    @Volatile var stickY = 0f
    @Volatile var message = "The wind is carrying something..."
        private set
    @Volatile var completed = false
        private set
    @Volatile var paused = false
        private set
    private var verticalVelocity = 0f
    private var dashTime = 0f
    private var timeLeft = 0f
    private var elapsed = 0f
    private var gateIndex = 0
    private var score = 0
    private var messageTime = 4f
    private var bestRace = prefs.getFloat("best_race", 0f)
    private var bestArchery = prefs.getInt("best_archery", 0)
    private var bestRelics = prefs.getInt("best_relics", 0)
    private var pingTime = 0f
    private val found = mutableSetOf<Int>()
    private val fire = AtomicBoolean(false)
    private val jump = AtomicBoolean(false)
    private val freshArrow = AtomicBoolean(false)
    private var arrowState: ArrowState? = null

    @Synchronized fun start(newMode: PlayMode) {
        mode = newMode
        playerX = 0f; playerZ = 0f; playerY = 0f; yaw = 0f
        stickX = 0f; stickY = 0f
        elapsed = 0f; gateIndex = 0; score = 0; found.clear()
        completed = false; paused = false; dashTime = 0f; pingTime = 0f; fire.set(false); jump.set(false); arrowState=null; freshArrow.set(false)
        timeLeft = when(newMode) { PlayMode.RACE -> 90f; PlayMode.RELICS -> 100f; PlayMode.ARCHERY -> 90f; else -> 0f }
        message = when(newMode) {
            PlayMode.ADVENTURE -> "A constellation fell apart. Find the eight starlight shards."
            PlayMode.RACE -> "Sprint through the glowing rings. Miss one and go back!"
            PlayMode.RELICS -> "A treasure map is fading. Find five relics before time runs out."
            PlayMode.ARCHERY -> "The forest targets are ready. Land five clean shots."
            else -> "Choose a game."
        }
        messageTime = 8f
    }

    @Synchronized fun openMenu() { mode = PlayMode.HOME; paused = true; stickX = 0f; stickY = 0f }
    fun move(x: Float, y: Float) { stickX = x.coerceIn(-1f,1f); stickY = y.coerceIn(-1f,1f) }
    @Synchronized fun look(delta: Float) { yaw += delta }
    fun requestJump() { jump.set(true) }
    @Synchronized fun requestAction() { if (mode == PlayMode.ARCHERY) fire.set(true) else if (mode == PlayMode.RACE) dashTime = 1.2f else pingTime = 4f }

    @Synchronized fun update(dtRaw: Float) {
        val dt = dtRaw.coerceIn(0f, .04f)
        if (!mode.playable || paused || completed) return
        elapsed += dt
        if (messageTime > 0f) messageTime -= dt
        if (dashTime > 0f) dashTime -= dt
        if (pingTime > 0f) pingTime -= dt
        val forward = stickY
        val strafe = stickX
        val inputLength = sqrt(forward*forward + strafe*strafe).coerceAtMost(1f)
        if (inputLength > .05f) {
            val speed = if (dashTime > 0f) 13f else 7.2f
            val fx = sin(yaw); val fz = cos(yaw)
            val rx = cos(yaw); val rz = -sin(yaw)
            playerX += (fx*forward + rx*strafe) * speed * dt
            playerZ += (fz*forward + rz*strafe) * speed * dt
        }
        if (jump.getAndSet(false) && playerY <= .02f) verticalVelocity = 6f
        if (playerY > 0f || verticalVelocity > 0f) {
            verticalVelocity -= 15f*dt
            playerY = (playerY + verticalVelocity*dt).coerceAtLeast(0f)
            if (playerY == 0f) verticalVelocity = 0f
        }
        val radius = sqrt(playerX*playerX + playerZ*playerZ)
        if (radius > 37f) { playerX *= 37f/radius; playerZ *= 37f/radius }
        when(mode) {
            PlayMode.ADVENTURE -> updateAdventure()
            PlayMode.RACE -> updateRace(dt)
            PlayMode.RELICS -> updateRelics(dt)
            PlayMode.ARCHERY -> updateArchery(dt)
            else -> Unit
        }
    }

    private fun updateAdventure() {
        STAR_POINTS.forEachIndexed { i, p ->
            val pickupRange = if(pingTime>0f) 3.3f else 1.65f
            if (i !in found && distance(playerX,playerZ,p.x,p.y) < pickupRange) {
                found.add(i); notify("Starlight shard found · ${found.size}/${STAR_POINTS.size}")
                if (found.size == STAR_POINTS.size) notify("All eight shards gathered! Find the lighthouse to restore the sky.")
            }
        }
        if (found.size == STAR_POINTS.size && distance(playerX,playerZ,-22f,-14f) < 4f) finish("The lighthouse wakes. A new constellation blooms above Aetherwild!")
    }

    private fun updateRace(dt: Float) {
        timeLeft -= dt
        if (timeLeft <= 0f) { timeLeft = 0f; finish("The light faded. Run it again and chase a faster time!"); return }
        val p = RACE_POINTS[gateIndex]
        if (distance(playerX,playerZ,p.x,p.y) < 2.5f) {
            gateIndex++
            if (gateIndex == RACE_POINTS.size) {
                val raceTime = 90f-timeLeft
                if (bestRace == 0f || raceTime < bestRace) { bestRace=raceTime; prefs.edit().putFloat("best_race",bestRace).apply() }
                finish("Perfect run! You crossed the course in ${raceTime.toInt()} seconds.")
            } else notify("Gate ${gateIndex}/${RACE_POINTS.size} · keep flying!")
        }
    }

    private fun updateRelics(dt: Float) {
        timeLeft -= dt
        if (timeLeft <= 0f) { timeLeft = 0f; finish("Time's up! You found ${found.size} relics."); return }
        RELIC_POINTS.forEachIndexed { i,p ->
            if (i !in found && distance(playerX,playerZ,p.x,p.y)<2.1f) {
                found.add(i); notify("Ancient relic recovered · ${found.size}/${RELIC_POINTS.size}")
                if (found.size==RELIC_POINTS.size) {
                    if (bestRelics < found.size) { bestRelics=found.size; prefs.edit().putInt("best_relics",bestRelics).apply() }
                    finish("Every relic recovered! The island's old map is yours.")
                }
            }
        }
    }

    private fun updateArchery(dt: Float) {
        timeLeft -= dt
        if (timeLeft <= 0f) { timeLeft=0f; finish("Range closed. Final score: $score/5."); return }
        val shot = fire.getAndSet(false)
        if (shot) {
            arrowState=ArrowState(playerX,terrainHeight(playerX,playerZ)+1.2f,playerZ,yaw,0f)
            freshArrow.set(true)
            val dx=sin(yaw); val dz=cos(yaw)
            val candidates=TARGET_POINTS.mapIndexedNotNull { i,p -> if(i in found) null else {
                val vx=p.x-playerX; val vz=p.y-playerZ; val along=vx*dx+vz*dz; val across=abs(vx*dz-vz*dx)
                if(along in 1f..30f && across < 1.8f) i to along else null
            }}.minByOrNull { it.second }
            if (candidates!=null) {
                found.add(candidates.first); score++
                if(score>bestArchery){ bestArchery=score; prefs.edit().putInt("best_archery",bestArchery).apply() }
                notify("Bullseye! Score $score/5")
                if(score>=5) finish("Five bullseyes! Master archer of the Wildwood.")
            } else notify("Arrow loosed · adjust your aim and try again.")
        }
    }

    private fun finish(text: String) { completed=true; stickX=0f; stickY=0f; message=text; messageTime=20f }
    private fun notify(text: String) { message=text; messageTime=4f }
    fun isFound(index: Int) = index in found
    fun currentGate() = gateIndex
    fun takeShot() = freshArrow.getAndSet(false)
    @Synchronized fun setArrow(x:Float,y:Float,z:Float,shotYaw:Float) { arrowState=ArrowState(x,y,z,shotYaw,0f);freshArrow.set(false) }
    @Synchronized fun arrow() = arrowState
    @Synchronized fun advanceArrow(dt:Float) { arrowState=arrowState?.let { if(it.t+dt>1.1f) null else it.copy(t=it.t+dt) } }
    fun time() = timeLeft
    fun elapsed() = elapsed
    fun dash() = dashTime
    fun pinger() = pingTime
    fun best(mode: PlayMode): String = when(mode) {
        PlayMode.RACE -> if(bestRace>0f) "BEST ${bestRace.toInt()}s" else "BEST —"
        PlayMode.RELICS -> "BEST $bestRelics/${RELIC_POINTS.size}"
        PlayMode.ARCHERY -> "BEST $bestArchery/5"
        else -> "ISLAND QUEST"
    }
    @Synchronized fun hud(): HudState {
        val objective = when(mode) {
            PlayMode.ADVENTURE -> if(found.size==STAR_POINTS.size) "Return to the lighthouse" else "Find the fallen star shards"
            PlayMode.RACE -> "Checkpoint ${min(gateIndex+1,RACE_POINTS.size)} of ${RACE_POINTS.size}"
            PlayMode.RELICS -> "Recover all five ancient relics"
            PlayMode.ARCHERY -> "Hit five targets · swipe to aim"
            else -> "Choose a game to play"
        }
        val progress = when(mode) {
            PlayMode.ADVENTURE -> "${found.size}/${STAR_POINTS.size} SHARDS"
            PlayMode.RACE -> "${min(gateIndex,RACE_POINTS.size)}/${RACE_POINTS.size} GATES"
            PlayMode.RELICS -> "${found.size}/${RELIC_POINTS.size} RELICS"
            PlayMode.ARCHERY -> "$score/5 TARGETS"
            else -> "FOUR WAYS TO PLAY"
        }
        val timerText = when(mode) {
            PlayMode.RACE,PlayMode.RELICS,PlayMode.ARCHERY -> "${timeLeft.toInt()}s"
            else -> "${playerX.toInt()}, ${playerZ.toInt()}"
        }
        val shown = if(messageTime>0f) message else "Drag the world to look around · explore with the left stick"
        return HudState(mode,objective,progress,timerText,shown,completed,best(mode))
    }
}

private data class V3(val x: Float, val y: Float, val z: Float)
private data class V2(val x: Float, val y: Float)
private fun distance(x: Float,z: Float, px: Float,pz: Float) = sqrt((x-px)*(x-px)+(z-pz)*(z-pz))
private val STAR_POINTS = listOf(V2(9f,5f),V2(15f,10f),V2(-8f,8f),V2(-14f,2f),V2(3f,-13f),V2(20f,8f),V2(-20f,-8f),V2(-25f,-18f))
private val RACE_POINTS = listOf(V2(4f,7f),V2(13f,13f),V2(21f,6f),V2(17f,-8f),V2(3f,-14f),V2(-12f,-11f),V2(-21f,-4f),V2(-22f,-15f))
private val RELIC_POINTS = listOf(V2(10f,3f),V2(18f,-5f),V2(-8f,10f),V2(-18f,-1f),V2(7f,-19f))
private val TARGET_POINTS = listOf(V2(1f,20f),V2(9f,24f),V2(-8f,23f),V2(17f,18f),V2(-17f,16f))

@Composable
fun AetherwildGame() {
    val context= LocalContext.current
    val session= remember { GameSession(context.applicationContext) }
    var hud by remember { mutableStateOf(session.hud()) }
    var surface by remember { mutableStateOf<GameSurface?>(null) }
    val lifecycleOwner=LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer=LifecycleEventObserver{ _,event ->
            when(event){ Lifecycle.Event.ON_RESUME -> surface?.onResume(); Lifecycle.Event.ON_PAUSE -> surface?.onPause(); else -> Unit }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer);surface?.onPause() }
    }
    LaunchedEffect(session) {
        while(isActive){ hud=session.hud(); delay(120) }
    }
    Box(Modifier.fillMaxSize().background(Night)) {
        AndroidView(
            factory={ context -> GameSurface(context,session).apply { renderMode=GLSurfaceView.RENDERMODE_CONTINUOUSLY;surface=this;onResume() } },
            modifier=Modifier.fillMaxSize(),
            onRelease={ it.onPause();surface=null }
        )
        if(hud.mode==PlayMode.HOME) {
            HomeMenu(hud,session,onStart=session::start)
        } else {
            GameHudOverlay(hud,session)
        }
    }
}

private class GameSurface(context: Context, private val session: GameSession) : GLSurfaceView(context) {
    private val gameRenderer=WorldRenderer(session)
    private var lastTouchX=0f
    init { setEGLContextClientVersion(2); setRenderer(gameRenderer); preserveEGLContextOnPause=true }
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when(event.actionMasked) {
            MotionEvent.ACTION_DOWN -> { lastTouchX=event.x; return true }
            MotionEvent.ACTION_MOVE -> { val dx=event.x-lastTouchX;lastTouchX=event.x;session.look(-dx*.008f);return true }
            MotionEvent.ACTION_UP,MotionEvent.ACTION_CANCEL -> return true
        }
        return true
    }
}

@Composable private fun HomeMenu(hud: HudState,session:GameSession,onStart:(PlayMode)->Unit) {
    Box(Modifier.fillMaxSize().background(Color(0x55101D26.toInt())),contentAlignment=Alignment.CenterStart) {
        Card(Modifier.fillMaxWidth(.57f).padding(start=30.dp,top=18.dp,bottom=18.dp),shape=RoundedCornerShape(28.dp),colors=CardDefaults.cardColors(containerColor=Color(0xEA102631.toInt()))) {
            Column(Modifier.padding(horizontal=24.dp,vertical=18.dp)) {
                Row(verticalAlignment=Alignment.CenterVertically){
                    Icon(Icons.Filled.Explore,null,tint=Aqua,modifier=Modifier.size(19.dp)); Spacer(Modifier.width(8.dp))
                    Text("OPEN-WORLD ADVENTURE",color=Aqua,fontSize=10.sp,fontWeight=FontWeight.Black,letterSpacing=2.sp)
                }
                Spacer(Modifier.height(6.dp))
                Text("AETHERWILD",color=Color.White,fontSize=34.sp,fontWeight=FontWeight.Black,letterSpacing=3.sp)
                Text("One living island. Four ways to play.",color=Color(0xFFC6DAD8.toInt()),fontSize=13.sp)
                Spacer(Modifier.height(14.dp))
                val modes=listOf(PlayMode.ADVENTURE,PlayMode.RACE,PlayMode.RELICS,PlayMode.ARCHERY)
                modes.forEach { mode ->
                    Surface(onClick={onStart(mode)},modifier=Modifier.fillMaxWidth().padding(vertical=3.dp),shape=RoundedCornerShape(15.dp),color=Color(0xFF203A45.toInt())) {
                        Row(Modifier.padding(horizontal=13.dp,vertical=9.dp),verticalAlignment=Alignment.CenterVertically) {
                            Icon(when(mode){PlayMode.ADVENTURE->Icons.Filled.Star;PlayMode.RACE->Icons.Filled.Flag;PlayMode.RELICS->Icons.Filled.GpsFixed;else->Icons.Filled.Bolt},null,tint=mode.tint,modifier=Modifier.size(20.dp))
                            Spacer(Modifier.width(11.dp))
                            Column(Modifier.weight(1f)) {
                                Text(mode.title,color=Color.White,fontSize=11.sp,fontWeight=FontWeight.ExtraBold,letterSpacing=.7.sp)
                                Text(mode.sub,color=Color(0xFFA7BFBD.toInt()),fontSize=9.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
                            }
                            Text(if(mode==PlayMode.ADVENTURE) "PLAY" else session.best(mode),color=mode.tint,fontSize=9.sp,fontWeight=FontWeight.Black)
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text("MOVE  ·  left stick     LOOK  ·  drag     JUMP  ·  right button",color=Color(0xFF8FA8A7.toInt()),fontSize=9.sp)
            }
        }
        Column(Modifier.align(Alignment.BottomEnd).padding(end=24.dp,bottom=18.dp),horizontalAlignment=Alignment.End) {
            Text("AETHERWILD ISLAND",color=Color.White.copy(alpha=.85f),fontSize=10.sp,fontWeight=FontWeight.Black,letterSpacing=2.sp)
            Text("A third-person 3D adventure",color=Color.White.copy(alpha=.63f),fontSize=10.sp)
        }
    }
}

@Composable private fun GameHudOverlay(hud: HudState,session:GameSession) {
    Box(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start=18.dp,end=18.dp,top=14.dp),verticalAlignment=Alignment.Top,horizontalArrangement=Arrangement.SpaceBetween) {
            Column {
                Text("AETHERWILD",color=Color.White,fontSize=16.sp,fontWeight=FontWeight.Black,letterSpacing=2.sp)
                Text(hud.mode.title,color=hud.mode.tint,fontSize=9.sp,fontWeight=FontWeight.Bold,letterSpacing=1.2.sp)
            }
            Surface(shape=RoundedCornerShape(14.dp),color=Glass) {
                Column(Modifier.padding(horizontal=13.dp,vertical=8.dp),horizontalAlignment=Alignment.End) {
                    Text(hud.objective,color=Color.White,fontSize=11.sp,fontWeight=FontWeight.Bold)
                    Text("${hud.progress}     ${hud.timer}",color=hud.mode.tint,fontSize=10.sp,fontWeight=FontWeight.Black)
                }
            }
            Surface(onClick=session::openMenu,shape=RoundedCornerShape(12.dp),color=Glass) {
                Row(Modifier.padding(horizontal=12.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically){ Icon(Icons.Filled.Games,null,tint=Color.White,modifier=Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text("GAMES",color=Color.White,fontSize=9.sp,fontWeight=FontWeight.Bold) }
            }
        }
        Surface(Modifier.align(Alignment.BottomCenter).fillMaxWidth(.49f).padding(bottom=17.dp),shape=RoundedCornerShape(15.dp),color=Glass) {
            Text(hud.message,color=Color.White,fontSize=11.sp,textAlign=TextAlign.Center,maxLines=2,overflow=TextOverflow.Ellipsis,modifier=Modifier.padding(horizontal=14.dp,vertical=9.dp))
        }
        Joystick(session::move,Modifier.align(Alignment.BottomStart).padding(start=20.dp,bottom=18.dp))
        Column(Modifier.align(Alignment.BottomEnd).padding(end=24.dp,bottom=18.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(9.dp)) {
            RoundAction(if(hud.mode==PlayMode.ARCHERY) "FIRE" else if(hud.mode==PlayMode.RACE) "DASH" else "PING",hud.mode.tint,session::requestAction)
            RoundAction("JUMP",Color(0xFFE8F1E8.toInt()),session::requestJump)
        }
        if(hud.completed) {
            Surface(Modifier.align(Alignment.Center),shape=RoundedCornerShape(22.dp),color=Color(0xEE102631.toInt())) {
                Column(Modifier.padding(horizontal=24.dp,vertical=17.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                    Text("ADVENTURE COMPLETE",color=Gold,fontSize=11.sp,fontWeight=FontWeight.Black,letterSpacing=1.5.sp)
                    Spacer(Modifier.height(5.dp)); Text(hud.message,color=Color.White,fontSize=13.sp,fontWeight=FontWeight.Bold,textAlign=TextAlign.Center)
                    TextButton(onClick=session::openMenu){ Text("RETURN TO GAME ISLAND",color=Aqua,fontWeight=FontWeight.Black) }
                }
            }
        }
    }
}

@Composable private fun RoundAction(label:String,tint:Color,onClick:()->Unit) {
    Surface(onClick=onClick,shape=CircleShape,color=Color(0xB919333D.toInt()),border=androidx.compose.foundation.BorderStroke(1.dp,tint.copy(alpha=.7f)),modifier=Modifier.size(68.dp)) {
        Column(horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
            Icon(if(label=="JUMP") Icons.Filled.KeyboardArrowUp else if(label=="PING") Icons.Filled.MyLocation else Icons.Filled.Bolt,null,tint=tint,modifier=Modifier.size(22.dp))
            Text(label,color=tint,fontSize=9.sp,fontWeight=FontWeight.Black,letterSpacing=.5.sp)
        }
    }
}

@Composable private fun Joystick(onMove:(Float,Float)->Unit,modifier:Modifier=Modifier) {
    var knob by remember { mutableStateOf(Offset.Zero) }
    Canvas(modifier.size(124.dp).pointerInput(Unit) {
        fun update(p:Offset) {
            val r=min(size.width,size.height).toFloat()*.34f
            val dx=p.x-size.width/2f; val dy=p.y-size.height/2f
            val m=sqrt(dx*dx+dy*dy).coerceAtLeast(1f)
            val f=min(1f,r/m)
            knob=Offset(dx*f,dy*f)
            onMove((knob.x/r).coerceIn(-1f,1f),(-knob.y/r).coerceIn(-1f,1f))
        }
        detectDragGestures(onDragStart=::update,onDragEnd={knob=Offset.Zero;onMove(0f,0f)},onDragCancel={knob=Offset.Zero;onMove(0f,0f)}) { c,_->update(c.position);c.consume() }
    }) {
        drawCircle(Color(0x663D6870.toInt()),radius=size.minDimension*.48f)
        drawCircle(Color(0xB516303A.toInt()),radius=size.minDimension*.39f)
        drawCircle(Aqua.copy(alpha=.34f),radius=size.minDimension*.38f,style=Stroke(width=2.dp.toPx()))
        drawCircle(Color(0xD94D7780.toInt()),radius=size.minDimension*.19f,center=Offset(size.width/2f+knob.x,size.height/2f+knob.y))
        drawCircle(Aqua.copy(alpha=.85f),radius=size.minDimension*.19f,center=Offset(size.width/2f+knob.x,size.height/2f+knob.y),style=Stroke(width=2.dp.toPx()))
    }
}

// -- Lightweight GLES 2.0 renderer: true perspective, a lit terrain mesh,
// procedural vegetation, full 3D props, a third-person avatar and 3D game objects.
private class MeshBuilder {
    private val out=ArrayList<Float>(131072)
    private var count=0
    fun triangle(a:V3,b:V3,c:V3,color:Int) {
        val ux=b.x-a.x; val uy=b.y-a.y; val uz=b.z-a.z; val vx=c.x-a.x; val vy=c.y-a.y; val vz=c.z-a.z
        val n=normal(uy*vz-uz*vy,uz*vx-ux*vz,ux*vy-uy*vx)
        vertex(a,n,color);vertex(b,n,color);vertex(c,n,color)
    }
    fun smooth(a:V3,na:V3,b:V3,nb:V3,c:V3,nc:V3,color:Int) {vertex(a,na,color);vertex(b,nb,color);vertex(c,nc,color)}
    fun quad(a:V3,b:V3,c:V3,d:V3,color:Int) {triangle(a,b,c,color);triangle(a,c,d,color)}
    private fun vertex(p:V3,n:V3,color:Int) {
        out.add(p.x);out.add(p.y);out.add(p.z);out.add(n.x);out.add(n.y);out.add(n.z)
        out.add(((color shr 16) and 255)/255f);out.add(((color shr 8) and 255)/255f);out.add((color and 255)/255f);out.add(((color ushr 24) and 255)/255f)
        count++
    }
    fun ellipsoid(cx:Float,cy:Float,cz:Float,rx:Float,ry:Float,rz:Float,color:Int,segments:Int=12,rings:Int=8) {
        for(j in 0 until rings) {
            val p0=-PI/2+PI*j/rings;val p1=-PI/2+PI*(j+1)/rings
            for(i in 0 until segments) {
                val t0=2*PI*i/segments;val t1=2*PI*(i+1)/segments
                val a=sphere(cx,cy,cz,rx,ry,rz,p0,t0);val b=sphere(cx,cy,cz,rx,ry,rz,p1,t0);val c=sphere(cx,cy,cz,rx,ry,rz,p1,t1);val d=sphere(cx,cy,cz,rx,ry,rz,p0,t1)
                val na=sphereNormal(p0,t0,rx,ry,rz);val nb=sphereNormal(p1,t0,rx,ry,rz);val nc=sphereNormal(p1,t1,rx,ry,rz);val nd=sphereNormal(p0,t1,rx,ry,rz)
                smooth(a,na,b,nb,c,nc,color);smooth(a,na,c,nc,d,nd,color)
            }
        }
    }
    fun cylinder(cx:Float,cy:Float,cz:Float,r:Float,h:Float,color:Int,segments:Int=12,topR:Float=r) {
        for(i in 0 until segments) {
            val a=2*PI*i/segments;val b=2*PI*(i+1)/segments
            val p0=V3(cx+r*cos(a).toFloat(),cy,cz+r*sin(a).toFloat());val p1=V3(cx+r*cos(b).toFloat(),cy,cz+r*sin(b).toFloat())
            val p2=V3(cx+topR*cos(b).toFloat(),cy+h,cz+topR*sin(b).toFloat());val p3=V3(cx+topR*cos(a).toFloat(),cy+h,cz+topR*sin(a).toFloat())
            val n0=normal(cos(a).toFloat(),(r-topR)/h,sin(a).toFloat());val n1=normal(cos(b).toFloat(),(r-topR)/h,sin(b).toFloat())
            smooth(p0,n0,p1,n1,p2,n1,color);smooth(p0,n0,p2,n1,p3,n0,color)
            triangle(V3(cx,cy,cz),p1,p0,color);triangle(V3(cx,cy+h,cz),p3,p2,color)
        }
    }
    fun torus(cx:Float,cy:Float,cz:Float,r:Float,tube:Float,color:Int,segments:Int=28,sides:Int=7) {
        for(i in 0 until segments) for(j in 0 until sides) {
            val u0=2*PI*i/segments;val u1=2*PI*(i+1)/segments;val v0=2*PI*j/sides;val v1=2*PI*(j+1)/sides
            fun point(u:Double,v:Double):V3=V3(cx+(r+tube*cos(v).toFloat())*cos(u).toFloat(),cy+(r+tube*cos(v).toFloat())*sin(u).toFloat(),cz+tube*sin(v).toFloat())
            fun norm(u:Double,v:Double):V3=normal(cos(v).toFloat()*cos(u).toFloat(),cos(v).toFloat()*sin(u).toFloat(),sin(v).toFloat())
            val a=point(u0,v0);val b=point(u1,v0);val c=point(u1,v1);val d=point(u0,v1)
            smooth(a,norm(u0,v0),b,norm(u1,v0),c,norm(u1,v1),color);smooth(a,norm(u0,v0),c,norm(u1,v1),d,norm(u0,v1),color)
        }
    }
    fun box(x:Float,y:Float,z:Float,w:Float,h:Float,d:Float,color:Int) {
        val x0=x-w/2;val x1=x+w/2;val y0=y;val y1=y+h;val z0=z-d/2;val z1=z+d/2
        quad(V3(x0,y0,z1),V3(x1,y0,z1),V3(x1,y1,z1),V3(x0,y1,z1),color)
        quad(V3(x1,y0,z0),V3(x0,y0,z0),V3(x0,y1,z0),V3(x1,y1,z0),shade(color,.72f))
        quad(V3(x0,y0,z0),V3(x0,y0,z1),V3(x0,y1,z1),V3(x0,y1,z0),shade(color,.84f))
        quad(V3(x1,y0,z1),V3(x1,y0,z0),V3(x1,y1,z0),V3(x1,y1,z1),shade(color,.78f))
        quad(V3(x0,y1,z1),V3(x1,y1,z1),V3(x1,y1,z0),V3(x0,y1,z0),shade(color,1.16f))
    }
    fun data()=FloatArray(out.size){out[it]}
    fun vertices()=count
}
private fun sphere(cx:Float,cy:Float,cz:Float,rx:Float,ry:Float,rz:Float,p:Double,t:Double)=V3(cx+rx*cos(p).toFloat()*cos(t).toFloat(),cy+ry*sin(p).toFloat(),cz+rz*cos(p).toFloat()*sin(t).toFloat())
private fun sphereNormal(p:Double,t:Double,rx:Float,ry:Float,rz:Float)=normal(cos(p).toFloat()*cos(t).toFloat()/rx,sin(p).toFloat()/ry,cos(p).toFloat()*sin(t).toFloat()/rz)
private fun normal(x:Float,y:Float,z:Float):V3 {val d=sqrt(x*x+y*y+z*z).coerceAtLeast(.00001f);return V3(x/d,y/d,z/d)}
private fun shade(rgb:Int,f:Float):Int {val r=(((rgb shr 16)and 255)*f).toInt().coerceIn(0,255);val g=(((rgb shr 8)and 255)*f).toInt().coerceIn(0,255);val b=((rgb and 255)*f).toInt().coerceIn(0,255);return (0xff shl 24) or (r shl 16) or (g shl 8) or b}
private data class GpuMesh(val buffer:Int,val vertices:Int)

private class WorldRenderer(private val session:GameSession):GLSurfaceView.Renderer {
    private var program=0;private var positionAttr=0;private var normalAttr=0;private var colorAttr=0;private var mvpUniform=0;private var modelUniform=0;private var lightUniform=0;private var cameraUniform=0;private var timeUniform=0;private var waterUniform=0
    private var world:GpuMesh?=null;private var water:GpuMesh?=null;private var playerCore:GpuMesh?=null;private var arm:GpuMesh?=null;private var leg:GpuMesh?=null;private var crystal:GpuMesh?=null;private var ring:GpuMesh?=null;private var relic:GpuMesh?=null;private var target:GpuMesh?=null;private var arrow:GpuMesh?=null
    private val projection=FloatArray(16);private val view=FloatArray(16);private val vp=FloatArray(16);private val model=FloatArray(16);private val mvp=FloatArray(16)
    private var width=1;private var height=1;private var last=System.nanoTime();private var phase=0f
    private val shaderV="""
        uniform mat4 uMVP; uniform mat4 uModel; uniform vec3 uLight; uniform vec3 uCamera; uniform float uTime; uniform float uWater;
        attribute vec3 aPosition; attribute vec3 aNormal; attribute vec4 aColor;
        varying vec3 vNormal; varying vec4 vColor; varying float vDistance;
        void main(){ vec4 p=vec4(aPosition,1.0); if(uWater>0.5){p.y+=sin(aPosition.x*.14+uTime)*.08+cos(aPosition.z*.19+uTime*1.3)*.06;} vec4 world=uModel*p; gl_Position=uMVP*p; vNormal=mat3(uModel)*aNormal; vColor=aColor; vDistance=length(world.xyz-uCamera); }
    """.trimIndent()
    private val shaderF="""
        precision mediump float; uniform vec3 uLight; varying vec3 vNormal; varying vec4 vColor; varying float vDistance;
        void main(){ vec3 n=normalize(vNormal); float d=max(dot(n,normalize(-uLight)),0.0); float l=0.42+0.66*d; vec3 c=vColor.rgb*l; float fog=smoothstep(42.0,105.0,vDistance); vec3 sky=vec3(0.51,0.78,0.91); gl_FragColor=vec4(mix(c,sky,fog),vColor.a); }
    """.trimIndent()

    override fun onSurfaceCreated(gl:GL10?,config:EGLConfig?) {
        GLES20.glClearColor(.49f,.76f,.9f,1f);GLES20.glEnable(GLES20.GL_DEPTH_TEST);GLES20.glEnable(GLES20.GL_CULL_FACE);GLES20.glCullFace(GLES20.GL_BACK);GLES20.glEnable(GLES20.GL_BLEND);GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA,GLES20.GL_ONE_MINUS_SRC_ALPHA)
        program=linkProgram(shaderV,shaderF);positionAttr=GLES20.glGetAttribLocation(program,"aPosition");normalAttr=GLES20.glGetAttribLocation(program,"aNormal");colorAttr=GLES20.glGetAttribLocation(program,"aColor");mvpUniform=GLES20.glGetUniformLocation(program,"uMVP");modelUniform=GLES20.glGetUniformLocation(program,"uModel");lightUniform=GLES20.glGetUniformLocation(program,"uLight");cameraUniform=GLES20.glGetUniformLocation(program,"uCamera");timeUniform=GLES20.glGetUniformLocation(program,"uTime");waterUniform=GLES20.glGetUniformLocation(program,"uWater")
        world=upload(buildWorld());water=upload(buildWater());playerCore=upload(buildPlayerCore());arm=upload(buildLimb(0xffd8a16e.toInt()));leg=upload(buildLimb(0xff31506a.toInt()));crystal=upload(buildCrystal());ring=upload(buildRing());relic=upload(buildRelic());target=upload(buildTarget());arrow=upload(buildArrow())
        last=System.nanoTime()
    }
    override fun onSurfaceChanged(gl:GL10?,w:Int,h:Int){width=w;height=h.coerceAtLeast(1);GLES20.glViewport(0,0,w,height);Matrix.perspectiveM(projection,0,62f,w.toFloat()/height,.1f,180f)}
    override fun onDrawFrame(gl:GL10?) {
        val now=System.nanoTime();val dt=((now-last)/1_000_000_000f).coerceIn(0f,.05f);last=now;phase+=dt;session.update(dt)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        val px=session.playerX;val pz=session.playerZ;val yaw=session.yaw
        val camX=px-sin(yaw)*9.3f;val camZ=pz-cos(yaw)*9.3f;val camY=terrainHeight(px,pz)+4.8f+session.playerY*.55f
        Matrix.setLookAtM(view,0,camX,camY,camZ,px,terrainHeight(px,pz)+1.1f+session.playerY*.35f,pz,0f,1f,0f)
        Matrix.multiplyMM(vp,0,projection,0,view,0)
        GLES20.glUseProgram(program);GLES20.glUniform3f(lightUniform,-.45f,-1f,-.32f);GLES20.glUniform3f(cameraUniform,camX,camY,camZ)
        draw(water,0f,0f,0f,0f,true);draw(world,0f,0f,0f,0f)
        drawWorldProps()
        drawPlayer(px,terrainHeight(px,pz)+session.playerY,pz,yaw)
        if(session.mode==PlayMode.ARCHERY) drawArcheryTargets()
        drawGameObjects()
    }
    private fun draw(mesh:GpuMesh?,x:Float,y:Float,z:Float,ry:Float,waves:Boolean=false) {
        if(mesh==null)return
        Matrix.setIdentityM(model,0);Matrix.translateM(model,0,x,y,z);Matrix.rotateM(model,0,ry*180f/PI.toFloat(),0f,1f,0f)
        Matrix.multiplyMM(mvp,0,vp,0,model,0);GLES20.glUniformMatrix4fv(mvpUniform,1,false,mvp,0);GLES20.glUniformMatrix4fv(modelUniform,1,false,model,0);GLES20.glUniform1f(timeUniform,phase);GLES20.glUniform1f(waterUniform,if(waves)1f else 0f)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER,mesh.buffer)
        val stride=10*4
        GLES20.glEnableVertexAttribArray(positionAttr);GLES20.glVertexAttribPointer(positionAttr,3,GLES20.GL_FLOAT,false,stride,0)
        GLES20.glEnableVertexAttribArray(normalAttr);GLES20.glVertexAttribPointer(normalAttr,3,GLES20.GL_FLOAT,false,stride,12)
        GLES20.glEnableVertexAttribArray(colorAttr);GLES20.glVertexAttribPointer(colorAttr,4,GLES20.GL_FLOAT,false,stride,24)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES,0,mesh.vertices);GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER,0)
    }
    private fun drawPlayer(x:Float,y:Float,z:Float,yaw:Float) {
        val bob=if(abs(session.stickX)+abs(session.stickY)>.1f) abs(sin(phase*10f))*.08f else 0f
        draw(playerCore,x,y+bob,z,yaw)
        val walk=if(abs(session.stickX)+abs(session.stickY)>.1f) sin(phase*10f)*.38f else 0f
        drawLimb(arm,x,y+bob,z,yaw,-.34f,1.44f,walk)
        drawLimb(arm,x,y+bob,z,yaw,.34f,1.44f,-walk)
        drawLimb(leg,x,y+bob,z,yaw,-.16f,.65f,-walk)
        drawLimb(leg,x,y+bob,z,yaw,.16f,.65f,walk)
    }
    private fun drawLimb(mesh:GpuMesh?,x:Float,y:Float,z:Float,yaw:Float,ox:Float,oy:Float,angle:Float) {
        if(mesh==null)return
        Matrix.setIdentityM(model,0);Matrix.translateM(model,0,x,y,z);Matrix.rotateM(model,0,yaw*180f/PI.toFloat(),0f,1f,0f);Matrix.translateM(model,0,ox,oy,0f);Matrix.rotateM(model,0,angle*180f/PI.toFloat(),1f,0f,0f);Matrix.translateM(model,0,0f,-.25f,0f)
        Matrix.multiplyMM(mvp,0,vp,0,model,0);GLES20.glUniformMatrix4fv(mvpUniform,1,false,mvp,0);GLES20.glUniformMatrix4fv(modelUniform,1,false,model,0)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER,mesh!!.buffer);val stride=40
        GLES20.glEnableVertexAttribArray(positionAttr);GLES20.glVertexAttribPointer(positionAttr,3,GLES20.GL_FLOAT,false,stride,0)
        GLES20.glEnableVertexAttribArray(normalAttr);GLES20.glVertexAttribPointer(normalAttr,3,GLES20.GL_FLOAT,false,stride,12)
        GLES20.glEnableVertexAttribArray(colorAttr);GLES20.glVertexAttribPointer(colorAttr,4,GLES20.GL_FLOAT,false,stride,24)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES,0,mesh.vertices);GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER,0)
    }
    private fun drawArrow(mesh:GpuMesh?,x:Float,y:Float,z:Float,yaw:Float) {
        if(mesh==null)return
        Matrix.setIdentityM(model,0);Matrix.translateM(model,0,x,y,z);Matrix.rotateM(model,0,yaw*180f/PI.toFloat(),0f,1f,0f);Matrix.rotateM(model,0,90f,1f,0f,0f)
        Matrix.multiplyMM(mvp,0,vp,0,model,0);GLES20.glUniformMatrix4fv(mvpUniform,1,false,mvp,0);GLES20.glUniformMatrix4fv(modelUniform,1,false,model,0)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER,mesh.buffer);val stride=40
        GLES20.glEnableVertexAttribArray(positionAttr);GLES20.glVertexAttribPointer(positionAttr,3,GLES20.GL_FLOAT,false,stride,0)
        GLES20.glEnableVertexAttribArray(normalAttr);GLES20.glVertexAttribPointer(normalAttr,3,GLES20.GL_FLOAT,false,stride,12)
        GLES20.glEnableVertexAttribArray(colorAttr);GLES20.glVertexAttribPointer(colorAttr,4,GLES20.GL_FLOAT,false,stride,24)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES,0,mesh.vertices);GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER,0)
    }
    private fun drawWorldProps() {
        // Towering grove clusters, village lights and tiny drifting fireflies.
        for(i in 0 until 7) {
            val x=floatArrayOf(-23f,-19f,23f,26f,-27f,16f,5f)[i];val z=floatArrayOf(19f,-25f,-18f,10f,5f,-27f,27f)[i]
            draw(ring,x,terrainHeight(x,z)+3.7f+sin(phase*1.6f+i)*.2f,z,phase*.12f)
        }
    }
    private fun drawGameObjects() {
        when(session.mode) {
            PlayMode.ADVENTURE -> {
                STAR_POINTS.forEachIndexed{ i,p->if(!session.isFound(i)) draw(crystal,p.x,terrainHeight(p.x,p.y)+1.2f+sin(phase*2.4f+i)*.18f,p.y,phase*.9f+i) }
                if(session.pinger()>0f) STAR_POINTS.filterIndexed{ i,_->!session.isFound(i) }.minByOrNull{distance(session.playerX,session.playerZ,it.x,it.y)}?.let { draw(ring,it.x,terrainHeight(it.x,it.y)+.22f,it.y,0f) }
            }
            PlayMode.RACE -> RACE_POINTS.forEachIndexed{ i,p-> if(i>=session.currentGate()) draw(ring,p.x,terrainHeight(p.x,p.y)+2.5f,p.y,if(i%2==0) 0f else .35f) }
            PlayMode.RELICS -> {
                RELIC_POINTS.forEachIndexed{ i,p->if(!session.isFound(i))draw(relic,p.x,terrainHeight(p.x,p.y)+.45f,p.y,phase*.5f) }
                if(session.pinger()>0f) RELIC_POINTS.filterIndexed{ i,_->!session.isFound(i) }.minByOrNull{distance(session.playerX,session.playerZ,it.x,it.y)}?.let { draw(ring,it.x,terrainHeight(it.x,it.y)+.22f,it.y,0f) }
            }
            else -> Unit
        }
        if(session.mode==PlayMode.ARCHERY) {
            session.takeShot()
            val arrowState=session.arrow()
            if(arrowState!=null) {
                val travelled=arrowState.t*24f
                drawArrow(arrow,arrowState.x+sin(arrowState.yaw)*travelled,arrowState.y,arrowState.z+cos(arrowState.yaw)*travelled,arrowState.yaw)
                session.advanceArrow(.016f)
            }
        }
    }
    private fun drawArcheryTargets() {
        TARGET_POINTS.forEachIndexed{ i,p->if(!session.isFound(i)) {
            val h=terrainHeight(p.x,p.y)
            draw(target,p.x,h+1.9f,p.y,0f)
        }}
    }
    private fun upload(builder:MeshBuilder):GpuMesh {
        val data=builder.data();val buf=ByteBuffer.allocateDirect(data.size*4).order(ByteOrder.nativeOrder()).asFloatBuffer();buf.put(data).position(0)
        val ids=IntArray(1);GLES20.glGenBuffers(1,ids,0);GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER,ids[0]);GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER,data.size*4,buf,GLES20.GL_STATIC_DRAW);GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER,0)
        return GpuMesh(ids[0],builder.vertices())
    }
    private fun buildWorld():MeshBuilder {
        val b=MeshBuilder();val step=1.15f;val lo=-40;val count=70
        for(ix in 0 until count)for(iz in 0 until count) {
            val x=lo+ix*step;val z=lo+iz*step
            val p00=V3(x,terrainHeight(x,z),z);val p10=V3(x+step,terrainHeight(x+step,z),z);val p11=V3(x+step,terrainHeight(x+step,z+step),z+step);val p01=V3(x,terrainHeight(x,z+step),z+step)
            val c00=groundColor(x,z,p00.y);val c10=groundColor(x+step,z,p10.y);val c11=groundColor(x+step,z+step,p11.y);val c01=groundColor(x,z+step,p01.y)
            fun slopeNormal(px:Float,pz:Float)=normal(terrainHeight(px-.35f,pz)-terrainHeight(px+.35f,pz),.7f,terrainHeight(px,pz-.35f)-terrainHeight(px,pz+.35f))
            b.smooth(p00,slopeNormal(x,z),p01,slopeNormal(x,z+step),p11,slopeNormal(x+step,z+step),c00)
            b.smooth(p00,slopeNormal(x,z),p11,slopeNormal(x+step,z+step),p10,slopeNormal(x+step,z),c11)
        }
        addTrail(b,listOf(V2(0f,1f),V2(2f,5f),V2(7f,9f),V2(14f,10f),V2(19f,6f)),1.7f,0xffbdad83.toInt())
        addTrail(b,listOf(V2(0f,0f),V2(-5f,4f),V2(-10f,8f),V2(-16f,7f),V2(-21f,1f)),1.55f,0xffc3b58d.toInt())
        addTrail(b,listOf(V2(0f,0f),V2(-5f,-3f),V2(-11f,-8f),V2(-17f,-13f),V2(-23f,-17f)),1.6f,0xffc9b88f.toInt())
        addTrail(b,listOf(V2(1f,-1f),V2(2f,-7f),V2(1f,-14f),V2(3f,-21f)),1.55f,0xffc5b48d.toInt())
        val random=java.util.Random(8721)
        for(i in 0 until 105) {
            val angle=random.nextFloat()*2f*PI.toFloat();val radius=10f+random.nextFloat()*18f
            var x=cos(angle)*radius;var z=sin(angle)*radius
            if(distance(x,z,0f,0f)<7f || onPath(x,z)) {x+=6f;z-=4f}
            addTree(b,x,terrainHeight(x,z),z,.8f+random.nextFloat()*1.1f,random.nextInt(3))
        }
        for(i in 0 until 18) {
            val angle=2f*PI.toFloat()*i/18f;val x=30f*cos(angle);val z=30f*sin(angle)
            addTree(b,x,terrainHeight(x,z),z,1.2f+(i%3)*.35f,i%3)
        }
        addCottage(b,6f,terrainHeight(6f,4f),4f,0xffd7ad7c.toInt(),0xff695451.toInt(),1.2f)
        addCottage(b,9f,terrainHeight(9f,7f),7f,0xffd4c299.toInt(),0xff8b5547.toInt(),1f)
        addCottage(b,-7f,terrainHeight(-7f,8f),8f,0xffd7c7aa.toInt(),0xff607984.toInt(),1.12f)
        addCottage(b,-11f,terrainHeight(-11f,6f),6f,0xffbd9c7c.toInt(),0xff765a50.toInt(),.9f)
        addCottage(b,16f,terrainHeight(16f,-6f),-6f,0xffd9c198.toInt(),0xffa45c46.toInt(),1.1f)
        addLighthouse(b,-22f,terrainHeight(-22f,-14f),-14f)
        addDock(b,0f,terrainHeight(0f,29f),29f)
        addMountain(b,-22f,terrainHeight(-22f,11f),11f,8f,14f,0xff637b83.toInt())
        addMountain(b,22f,terrainHeight(22f,-12f),-12f,9f,17f,0xff6b8387.toInt())
        addMountain(b,8f,terrainHeight(8f,24f),24f,8f,13f,0xff758d88.toInt())
        addBridge(b,0f,terrainHeight(0f,28f),28f)
        return b
    }
    private fun buildWater():MeshBuilder { val b=MeshBuilder();val y=-4.2f;val c=0xff397e9b.toInt();b.quad(V3(-180f,y,-180f),V3(-180f,y,180f),V3(180f,y,180f),V3(180f,y,-180f),c);return b }
    private fun buildPlayerCore():MeshBuilder {
        val b=MeshBuilder()
        b.ellipsoid(0f,1.1f,0f,.35f,.53f,.24f,0xff38a8a0.toInt(),14,10)
        b.ellipsoid(0f,1.83f,.025f,.245f,.29f,.24f,0xffd9a778.toInt(),14,10)
        b.ellipsoid(0f,2.04f,-.005f,.25f,.13f,.25f,0xff573e36.toInt(),14,8)
        b.ellipsoid(0f,1.31f,-.21f,.28f,.34f,.14f,0xffbd704a.toInt(),12,8)
        b.ellipsoid(-.084f,1.85f,.232f,.026f,.035f,.015f,0xff26353b.toInt(),8,6);b.ellipsoid(.084f,1.85f,.232f,.026f,.035f,.015f,0xff26353b.toInt(),8,6)
        b.ellipsoid(0f,1.77f,.244f,.035f,.026f,.02f,0xfff3c79f.toInt(),8,6)
        b.ellipsoid(-.41f,1.15f,0f,.12f,.12f,.13f,0xffd9a778.toInt(),10,6);b.ellipsoid(.41f,1.15f,0f,.12f,.12f,.13f,0xffd9a778.toInt(),10,6)
        b.ellipsoid(-.16f,.1f,.05f,.17f,.13f,.28f,0xffeee7d4.toInt(),10,6);b.ellipsoid(.16f,.1f,.05f,.17f,.13f,.28f,0xffeee7d4.toInt(),10,6)
        return b
    }
    private fun buildLimb(color:Int):MeshBuilder { val b=MeshBuilder();b.cylinder(0f,-.48f,0f,.115f,.5f,color,10);b.ellipsoid(0f,-.03f,0f,.13f,.12f,.13f,color,9,6);return b }
    private fun buildCrystal():MeshBuilder { val b=MeshBuilder();val c=0xff80fff1.toInt();val dark=0xff33aab5.toInt();val top=V3(0f,.6f,0f);val bot=V3(0f,-.6f,0f);val ring=(0 until 6).map{ i->val a=2*PI*i/6;V3(cos(a).toFloat()*.32f,0f,sin(a).toFloat()*.32f)};for(i in ring.indices){val n=(i+1)%ring.size;b.triangle(top,ring[i],ring[n],c);b.triangle(bot,ring[n],ring[i],dark)};b.ellipsoid(0f,0f,0f,.12f,.18f,.12f,0xffffe991.toInt(),8,6);return b }
    private fun buildRing():MeshBuilder { val b=MeshBuilder();b.torus(0f,0f,0f,1f,.09f,0xff8bf7ee.toInt(),32,8);return b }
    private fun buildRelic():MeshBuilder { val b=MeshBuilder();b.cylinder(0f,0f,0f,.38f,.1f,0xffa47848.toInt(),12);b.ellipsoid(0f,.24f,0f,.22f,.26f,.22f,0xfff4c96a.toInt(),10,8);b.cylinder(0f,.5f,0f,.13f,.42f,0xffc0863e.toInt(),8,0f);return b }
    private fun buildTarget():MeshBuilder { val b=MeshBuilder();b.cylinder(0f,0f,0f,.85f,.14f,0xff7b472c.toInt(),24);b.torus(0f,.87f,.08f,.58f,.1f,0xfff0e8ce.toInt(),32,8);b.torus(0f,.87f,.11f,.38f,.1f,0xffd9503e.toInt(),32,8);b.torus(0f,.87f,.14f,.17f,.09f,0xffffd36f.toInt(),32,8);b.cylinder(0f,-1f,-.05f,.09f,1f,0xff765039.toInt(),10);return b }
    private fun buildArrow():MeshBuilder { val b=MeshBuilder();b.cylinder(0f,0f,-.42f,.035f,.85f,0xffd9c6a1.toInt(),8);b.cylinder(0f,0f,.42f,.13f,.25f,0xffba553e.toInt(),8,0f);return b }
    private fun addTrail(b:MeshBuilder,points:List<V2>,width:Float,color:Int) {
        for(i in 0 until points.size-1) {
            val a=points[i];val c=points[i+1];val dx=c.x-a.x;val dz=c.y-a.y;val d=sqrt(dx*dx+dz*dz).coerceAtLeast(.01f);val ox=-dz/d*width*.5f;val oz=dx/d*width*.5f
            val p0=V3(a.x+ox,terrainHeight(a.x+ox,a.y+oz)+.035f,a.y+oz);val p1=V3(a.x-ox,terrainHeight(a.x-ox,a.y-oz)+.035f,a.y-oz);val p2=V3(c.x-ox,terrainHeight(c.x-ox,c.y-oz)+.035f,c.y-oz);val p3=V3(c.x+ox,terrainHeight(c.x+ox,c.y+oz)+.035f,c.y+oz)
            b.quad(p0,p3,p2,p1,color);b.ellipsoid(a.x,terrainHeight(a.x,a.y)+.04f,a.y,width*.55f,.03f,width*.55f,color,8,4)
        }
    }
    private fun onPath(x:Float,z:Float)=distance(x,z,0f,0f)<5f || distance(x,z,11f,8f)<4f || distance(x,z,-14f,6f)<3.5f || distance(x,z,-20f,-13f)<3.5f || distance(x,z,1f,-14f)<3f
    private fun addTree(b:MeshBuilder,x:Float,y:Float,z:Float,scale:Float,variant:Int) {
        val trunk=when(variant){0->0xff74523b.toInt();1->0xff826044.toInt();else->0xff684d3a.toInt()};val green=when(variant){0->0xff387a58.toInt();1->0xff528e5d.toInt();else->0xff397765.toInt()}
        b.cylinder(x,y,z,.12f*scale,1.3f*scale,trunk,9,.065f*scale)
        b.ellipsoid(x,y+1.45f*scale,z,.72f*scale,.8f*scale,.68f*scale,green,10,7)
        b.ellipsoid(x-.34f*scale,y+1.72f*scale,z+.08f*scale,.48f*scale,.55f*scale,.48f*scale,shade(green,1.12f),9,6)
        b.ellipsoid(x+.36f*scale,y+1.65f*scale,z-.08f*scale,.48f*scale,.5f*scale,.49f*scale,shade(green,.88f),9,6)
    }
    private fun addCottage(b:MeshBuilder,x:Float,y:Float,z:Float,wall:Int,roof:Int,scale:Float) {
        val w=2.6f*scale;val d=2.2f*scale;val h=2.5f*scale;val x0=x-w/2;val x1=x+w/2;val z0=z-d/2;val z1=z+d/2
        b.box(x,y,z,w,.12f*scale,d,0xff7a6652.toInt());b.box(x,y+.12f*scale,z,w,h,d,wall)
        // Pitched gable roof: two deep, shaded roof planes and triangular ends.
        val ridge=V3(x,y+.12f*scale+h+.85f*scale,z);val e0=V3(x0,y+.12f*scale+h,z0);val e1=V3(x1,y+.12f*scale+h,z0);val e2=V3(x1,y+.12f*scale+h,z1);val e3=V3(x0,y+.12f*scale+h,z1)
        b.quad(e3,V3(x,y+.12f*scale+h+.85f*scale,z1),ridge,e0,roof);b.quad(V3(x,y+.12f*scale+h+.85f*scale,z1),e2,e1,ridge,shade(roof,.76f))
        b.triangle(e0,ridge,e1,shade(wall,.88f));b.triangle(e2,V3(x,y+.12f*scale+h+.85f*scale,z1),e3,shade(wall,.78f))
        b.box(x,y+.14f*scale,z0-.045f,w*.28f,1.18f*scale,.12f*scale,0xff62463b.toInt())
        for(side in listOf(-1f,1f))for(floor in 0..1) {
            val wx=x+side*.68f*scale;val wy=y+.72f*scale+floor*.86f*scale
            b.box(wx,wy,z0-.08f,.48f*scale,.42f*scale,.1f,0xff84c9c5.toInt())
            b.box(wx-.035f*scale,wy,z0-.14f,.06f*scale,.42f*scale,.06f,0xffe0cfaa.toInt())
            b.box(wx,wy+.18f*scale,z0-.14f,.48f*scale,.055f*scale,.06f,0xffe0cfaa.toInt())
        }
        b.box(x,y+.18f*scale,z1+.08f,w*.82f,.14f*scale,.32f*scale,0xff725943.toInt())
    }
    private fun addLighthouse(b:MeshBuilder,x:Float,y:Float,z:Float) {
        b.cylinder(x,y,z,1.15f,8f,0xfff0e7d1.toInt(),18, .7f)
        for(k in 0..3) b.cylinder(x,y+k*1.8f,z,1.16f-k*.1f,1.05f,if(k%2==0)0xffd45749.toInt() else 0xfff0e7d1.toInt(),18,1.02f-k*.1f)
        b.cylinder(x,y+8f,z,.95f,.45f,0xff334e58.toInt(),16)
        b.cylinder(x,y+8.45f,z,.72f,.32f,0xffffdd85.toInt(),16,.12f)
        for(i in 0..7){val a=2f*PI.toFloat()*i/8f;b.cylinder(x+cos(a)*.78f,y+6.5f,z+sin(a)*.78f,.09f,1.45f,0xff4b5960.toInt(),7)}
    }
    private fun addDock(b:MeshBuilder,x:Float,y:Float,z:Float) {
        for(i in 0..5) b.box(x,y-.2f,z+i*.85f,3.2f,.22f,.72f,0xff946b48.toInt())
        for(side in listOf(-1f,1f))for(i in listOf(0f,2f,4f))b.cylinder(x+side*1.3f,y-.8f,z+i,.13f,1.2f,0xff644d3c.toInt(),8,.1f)
        for(i in 0..5) b.box(x,y+.12f,z+i*.85f,3.45f,.11f,.12f,0xffc29564.toInt())
    }
    private fun addBridge(b:MeshBuilder,x:Float,y:Float,z:Float) {
        for(i in -2..2) {
            val px=x+i*.52f;b.box(px,y+.06f,z, .45f,.24f,3.1f,0xffa77c54.toInt())
            b.cylinder(px,y+.32f,z-1.35f,.07f,.7f,0xff67513b.toInt(),7);b.cylinder(px,y+.32f,z+1.35f,.07f,.7f,0xff67513b.toInt(),7)
        }
        for(side in listOf(-1f,1f)) b.cylinder(x+side*1.35f,y+.7f,z-1.35f,.08f,2.7f,0xff704d35.toInt(),8,.08f)
    }
    private fun addMountain(b:MeshBuilder,x:Float,y:Float,z:Float,r:Float,h:Float,color:Int) {
        val rings=8;val slices=22
        for(j in 0 until rings) {
            val low=j.toFloat()/rings;val high=(j+1f)/rings
            val r0=r*(1f-low);val r1=r*(1f-high)
            for(i in 0 until slices) {
                val a=2*PI*i/slices;val n=2*PI*(i+1)/slices
                fun point(rad:Float,ang:Double,t:Float):V3 {
                    val jag=1f+.09f*sin(ang*5+1.3).toFloat()+.06f*cos(ang*8).toFloat()
                    return V3(x+rad*jag*cos(ang).toFloat(),y+h*t+.16f*sin(ang*3).toFloat()*t,z+rad*jag*sin(ang).toFloat())
                }
                val p0=point(r0,a,low);val p1=point(r0,n,low);val p2=point(r1,n,high);val p3=point(r1,a,high)
                val tint=if(high>.72f) shade(color,1.22f) else shade(color,.88f+(i%4)*.07f)
                b.triangle(p0,p1,p2,tint);b.triangle(p0,p2,p3,tint)
            }
        }
        b.ellipsoid(x,y+h*.72f,z,r*.2f,h*.12f,r*.2f,0xffd6dfd5.toInt(),10,5)
    }
    private fun linkProgram(v:String,f:String):Int {
        fun compile(type:Int,source:String):Int { val s=GLES20.glCreateShader(type);GLES20.glShaderSource(s,source);GLES20.glCompileShader(s);val status=IntArray(1);GLES20.glGetShaderiv(s,GLES20.GL_COMPILE_STATUS,status,0);if(status[0]==0)throw IllegalStateException(GLES20.glGetShaderInfoLog(s));return s }
        val vs=compile(GLES20.GL_VERTEX_SHADER,v);val fs=compile(GLES20.GL_FRAGMENT_SHADER,f);val p=GLES20.glCreateProgram();GLES20.glAttachShader(p,vs);GLES20.glAttachShader(p,fs);GLES20.glLinkProgram(p);val status=IntArray(1);GLES20.glGetProgramiv(p,GLES20.GL_LINK_STATUS,status,0);if(status[0]==0)throw IllegalStateException(GLES20.glGetProgramInfoLog(p));return p
    }
}

private data class ArrowState(val x:Float,val y:Float,val z:Float,val yaw:Float,val t:Float)
private fun terrainHeight(x:Float,z:Float):Float {
    val r=sqrt(x*x+z*z)
    val hills=7f*exp(-((x+18f)*(x+18f)+(z-12f)*(z-12f))/135f)+6f*exp(-((x-21f)*(x-21f)+(z+13f)*(z+13f))/155f)+4.5f*exp(-((x-7f)*(x-7f)+(z-25f)*(z-25f))/95f)
    val undulation=sin(x*.19f)*cos(z*.16f)*.55f+sin((x+z)*.31f)*.22f
    val cliff=max(0f,r-30f)*1.9f
    return .45f+undulation+hills-cliff
}
private fun groundColor(x:Float,z:Float,h:Float):Int {
    val r=sqrt(x*x+z*z)
    return when {
        r>29f -> 0xffc9b38c.toInt()
        h>6.4f -> 0xff72877c.toInt()
        h>3.6f -> 0xff66896f.toInt()
        (x.toInt()+z.toInt())%7==0 -> 0xff70a875.toInt()
        else -> 0xff75ae78.toInt()
    }
}
