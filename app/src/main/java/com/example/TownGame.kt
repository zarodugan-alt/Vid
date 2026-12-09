package com.example

import android.app.Application
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.material.icons.filled.Celebration
import androidx.compose.material.icons.filled.Cottage
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.ElectricBolt
import androidx.compose.material.icons.filled.Forest
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private val Ink = Color(0xFF10232B)
private val Panel = Color(0xFF19323A)
private val Mint = Color(0xFF7CE0B4)
private val Soft = Color(0xFFB9CFCA)

enum class BuildTool(val title: String, val cost: Int, val population: Int, val income: Int) {
    HOME("Home", 280, 8, 0), SHOP("Shop", 620, 0, 38), PARK("Park", 220, 0, 0), ROAD("Road", 90, 0, 0), POWER("Power", 850, 0, 0)
}

data class Building(val x: Int, val z: Int, val type: BuildTool, val height: Float, val tint: Int)
data class TownState(
    val money: Int = 12400,
    val residents: Int = 24,
    val happiness: Int = 76,
    val day: Int = 1,
    val tool: BuildTool = BuildTool.HOME,
    val roads: Set<Long> = initialRoads(),
    val buildings: List<Building> = initialBuildings(),
    val notice: String = "Welcome to Pinehaven! Build a town your citizens love.",
    val paused: Boolean = false,
    val speed: Int = 1,
    val cameraYaw: Float = -0.52f,
    val zoom: Float = 1f,
    val cameraX: Float = 0f,
    val cameraZ: Float = 0f,
)

private fun key(x: Int, z: Int) = (x.toLong() shl 32) xor (z.toLong() and 0xffffffffL)
private fun initialRoads(): Set<Long> = buildSet {
    for (x in -9..9) for (z in -9..9) if (x == -5 || x == 0 || x == 5 || z == -5 || z == 0 || z == 5) add(key(x, z))
}
private fun initialBuildings() = listOf(
    Building(-3, -3, BuildTool.HOME, 1.0f, 0), Building(-2, -3, BuildTool.HOME, 1.2f, 1),
    Building(-3, -2, BuildTool.HOME, 0.9f, 2), Building(2, -3, BuildTool.SHOP, 1.8f, 0),
    Building(2, -2, BuildTool.PARK, 0.15f, 0), Building(-3, 2, BuildTool.HOME, 1.1f, 1)
)

class TownGameViewModel(application: Application) : AndroidViewModel(application) {
    private val prefs = application.getSharedPreferences("pinehaven-save", 0)
    private val _state = MutableStateFlow(load())
    val state = _state.asStateFlow()

    init {
        viewModelScope.launch {
            while (isActive) {
                delay(9000)
                _state.update { s ->
                    if (s.paused) s else {
                        val homes = s.buildings.count { it.type == BuildTool.HOME }
                        val shops = s.buildings.count { it.type == BuildTool.SHOP }
                        val parks = s.buildings.count { it.type == BuildTool.PARK }
                        val power = s.buildings.count { it.type == BuildTool.POWER }
                        val growth = if (power > 0) homes * 2 else homes
                        s.copy(day = s.day + s.speed, residents = (s.residents + growth * s.speed).coerceAtMost(homes * 8 + 24),
                            money = s.money + (shops * 38 + s.residents / 2 - homes * 3) * s.speed,
                            happiness = (s.happiness + (if (parks > 0) 1 else -1) + (if (power > 0) 1 else 0)).coerceIn(25, 99),
                            notice = if (power == 0 && homes >= 5) "⚡ Power station needed for faster growth!" else "Day ${s.day + s.speed}: Pinehaven is thriving.")
                    }
                }
                save(_state.value)
            }
        }
    }

    fun act(action: String, x: Float = 0f, z: Float = 0f, amount: Float = 0f) {
        _state.update { s ->
            when (action) {
                "tool" -> s.copy(tool = BuildTool.entries[x.toInt().coerceIn(BuildTool.entries.indices)], notice = "${BuildTool.entries[x.toInt().coerceIn(BuildTool.entries.indices)].title} selected · tap an empty tile")
                "place" -> place(s, x.toInt(), z.toInt())
                "rotate" -> s.copy(cameraYaw = s.cameraYaw + amount)
                "zoom" -> s.copy(zoom = (s.zoom * amount).coerceIn(0.62f, 1.8f))
                "pan" -> s.copy(cameraX = (s.cameraX - x).coerceIn(-12f, 12f), cameraZ = (s.cameraZ + z).coerceIn(-12f, 12f))
                "pause" -> s.copy(paused = !s.paused, notice = if (s.paused) "Simulation resumed." else "Simulation paused.")
                "speed" -> s.copy(speed = if (s.speed == 1) 2 else 1, notice = "Time speed: ${if (s.speed == 1) "2×" else "1×"}")
                "gift" -> s.copy(money = s.money + 2500, notice = "Town festival! The council granted $2,500.")
                "reset" -> { prefs.edit().clear().apply(); TownState(notice = "A fresh start! Welcome to Pinehaven.") }
                else -> s
            }
        }
        save(_state.value)
    }

    private fun place(s: TownState, x: Int, z: Int): TownState {
        if (x !in -9..9 || z !in -9..9) return s.copy(notice = "That's beyond the town limits.")
        val id = key(x,z)
        if (s.tool == BuildTool.ROAD) {
            if (id in s.roads) return s.copy(notice = "There's already a road on that tile.")
            if (s.money < s.tool.cost) return s.copy(notice = "Not enough coins for a road.")
            return s.copy(money = s.money - s.tool.cost, roads = s.roads + id, notice = "Road laid · connect neighborhoods to grow!")
        }
        if (id in s.roads || s.buildings.any { it.x == x && it.z == z }) return s.copy(notice = "That tile is occupied. Try an empty block.")
        if (s.money < s.tool.cost) return s.copy(notice = "Not enough coins. Let the town earn more first.")
        val newBuilding = Building(x, z, s.tool, when(s.tool) { BuildTool.HOME -> 0.85f + ((x * 3 + z * 5).absoluteValue % 6) * 0.13f; BuildTool.SHOP -> 1.55f; BuildTool.PARK -> .12f; BuildTool.POWER -> 1.85f; else -> .3f }, (x * 7 + z * 5).absoluteValue % 3)
        return s.copy(money = s.money - s.tool.cost, buildings = s.buildings + newBuilding,
            residents = s.residents + if (s.tool == BuildTool.HOME) 3 else 0,
            happiness = (s.happiness + if (s.tool == BuildTool.PARK) 5 else 0).coerceAtMost(99),
            notice = "${s.tool.title} built at $x, $z · nice work, Mayor!")
    }

    private fun save(s: TownState) {
        val encoded = s.buildings.joinToString(";") { "${it.x},${it.z},${it.type.name},${it.height},${it.tint}" }
        prefs.edit().putInt("money",s.money).putInt("residents",s.residents).putInt("happiness",s.happiness).putInt("day",s.day).putString("buildings",encoded).putString("roads",s.roads.joinToString(",")).apply()
    }
    private fun load(): TownState = runCatching {
        val buildings = prefs.getString("buildings", null)?.takeIf { it.isNotEmpty() }?.split(";")?.map { e -> e.split(",").let { Building(it[0].toInt(),it[1].toInt(),BuildTool.valueOf(it[2]),it[3].toFloat(),it[4].toInt()) } } ?: initialBuildings()
        val roads = prefs.getString("roads", null)?.takeIf { it.isNotEmpty() }?.split(",")?.map { it.toLong() }?.toSet() ?: initialRoads()
        TownState(prefs.getInt("money",12400),prefs.getInt("residents",24),prefs.getInt("happiness",76),prefs.getInt("day",1),roads=roads,buildings=buildings)
    }.getOrDefault(TownState())
}

private val Int.absoluteValue: Int get() = kotlin.math.abs(this)

@Composable
fun TownGameScreen(state: TownState, onAction: (String, Float, Float, Float) -> Unit, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().background(Ink)) {
        Canvas(Modifier.fillMaxSize().pointerInput(state.tool, state.cameraYaw, state.zoom, state.cameraX, state.cameraZ) {
            detectTapGestures { pos ->
                if (pos.y > size.height * .11f && pos.y < size.height * .84f) {
                    val tile = screenToTile(pos.x, pos.y, size.width.toFloat(), size.height.toFloat(), state)
                    onAction("place", tile.first.toFloat(), tile.second.toFloat(), 0f)
                }
            }
        }.pointerInput(state.zoom) {
            detectTransformGestures { _, pan, gestureZoom, rotation ->
                val scale = minOf(size.width / 32f, size.height / 30f) * state.zoom
                if (abs(pan.x) + abs(pan.y) > 4f) onAction("pan", pan.x / (scale * .65f), pan.y / (scale * .38f), 0f)
                if (gestureZoom != 1f) onAction("zoom", 0f, 0f, gestureZoom)
                if (abs(rotation) > .015f) onAction("rotate", 0f, 0f, rotation * (PI.toFloat() / 180f))
            }
        }) {
            drawRect(Color(0xFF8CC8B1))
            drawTown(state, size.width, size.height)
        }
        Column(Modifier.fillMaxSize().padding(top = 34.dp, bottom = 28.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Column {
                Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("PINEHAVEN", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
                        Text("TOWN BUILDER  ·  DAY ${state.day}", color = Mint, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.7.sp)
                    }
                    Surface(shape = CircleShape, color = Panel.copy(alpha = .95f)) {
                        Row(Modifier.padding(horizontal=12.dp, vertical=8.dp), verticalAlignment=Alignment.CenterVertically) {
                            Icon(Icons.Filled.Celebration, null, tint=Color(0xFFFFD476), modifier=Modifier.size(17.dp)); Spacer(Modifier.width(6.dp)); Text("${state.happiness}%", color=Color.White, fontWeight=FontWeight.Bold, fontSize=14.sp)
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth().padding(horizontal=14.dp), horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    StatChip("COINS", "¢${state.money}", Color(0xFFFFD476), Modifier.weight(1f))
                    StatChip("PEOPLE", "${state.residents}", Mint, Modifier.weight(1f))
                    StatChip("TOWN", "${state.buildings.size} lots", Color(0xFF94C8FF), Modifier.weight(1f))
                }
            }
            Column {
                Surface(Modifier.fillMaxWidth().padding(horizontal=14.dp), shape=RoundedCornerShape(15.dp), color=Panel.copy(alpha=.95f)) {
                    Row(Modifier.padding(horizontal=12.dp, vertical=9.dp), verticalAlignment=Alignment.CenterVertically) {
                        Box(Modifier.size(7.dp).clip(CircleShape).background(Mint)); Spacer(Modifier.width(8.dp))
                        Text(state.notice, color=Soft, fontSize=11.sp, maxLines=1, overflow=TextOverflow.Ellipsis, modifier=Modifier.weight(1f))
                        TextButton(onClick={onAction("pause",0f,0f,0f)}, contentPadding=androidx.compose.foundation.layout.PaddingValues(horizontal=5.dp, vertical=0.dp)) { Text(if(state.paused) "PLAY" else "PAUSE", color=Mint, fontSize=10.sp, fontWeight=FontWeight.Bold) }
                        TextButton(onClick={onAction("speed",0f,0f,0f)}, contentPadding=androidx.compose.foundation.layout.PaddingValues(horizontal=5.dp, vertical=0.dp)) { Text("${state.speed}×", color=Color.White, fontSize=11.sp, fontWeight=FontWeight.Bold) }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Card(Modifier.fillMaxWidth().padding(horizontal=12.dp), shape=RoundedCornerShape(22.dp), colors=CardDefaults.cardColors(containerColor=Color(0xFF142A31).copy(alpha=.98f)), elevation=CardDefaults.cardElevation(12.dp)) {
                    Column(Modifier.padding(horizontal=12.dp, vertical=10.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment=Alignment.CenterVertically) {
                            Text("BUILD", color=Soft, fontSize=10.sp, fontWeight=FontWeight.Black, letterSpacing=1.5.sp, modifier=Modifier.weight(1f))
                            Text("Drag to orbit  ·  pinch to zoom", color=Color(0xFF809B9A), fontSize=9.sp)
                            IconButton(onClick={onAction("gift",0f,0f,0f)}, modifier=Modifier.size(34.dp)) { Icon(Icons.Filled.Celebration, "Town festival", tint=Color(0xFFFFD476), modifier=Modifier.size(18.dp)) }
                        }
                        Spacer(Modifier.height(5.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                            BuildTool.entries.forEachIndexed { i, tool ->
                                ToolButton(tool, i == BuildTool.entries.indexOf(state.tool), Modifier.weight(1f)) { onAction("tool", i.toFloat(), 0f, 0f) }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.SpaceBetween, verticalAlignment=Alignment.CenterVertically) {
                            Text("${state.tool.title.uppercase()}  ·  ¢${state.tool.cost}  ·  ${if(state.tool == BuildTool.HOME) "+8 homes" else if(state.tool == BuildTool.SHOP) "income" else "town upgrade"}", color=Mint, fontSize=9.sp, fontWeight=FontWeight.Bold)
                            TextButton(onClick={onAction("reset",0f,0f,0f)}, contentPadding=androidx.compose.foundation.layout.PaddingValues(horizontal=4.dp,vertical=0.dp)) { Text("NEW TOWN", color=Color(0xFF8AA4A0), fontSize=9.sp) }
                        }
                    }
                }
            }
        }
    }
}

@Composable private fun StatChip(label: String, value: String, tint: Color, modifier: Modifier = Modifier) {
    Surface(modifier, shape=RoundedCornerShape(13.dp), color=Panel.copy(alpha=.96f)) {
        Column(Modifier.padding(horizontal=11.dp, vertical=8.dp)) { Text(label, color=Color(0xFF91AAA6), fontSize=9.sp, fontWeight=FontWeight.Bold, letterSpacing=1.sp); Text(value, color=tint, fontSize=16.sp, fontWeight=FontWeight.ExtraBold, maxLines=1) }
    }
}

@Composable private fun ToolButton(tool: BuildTool, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val icon = when(tool) { BuildTool.HOME -> Icons.Filled.Cottage; BuildTool.SHOP -> Icons.Filled.Storefront; BuildTool.PARK -> Icons.Filled.Forest; BuildTool.ROAD -> Icons.Filled.DirectionsCar; BuildTool.POWER -> Icons.Filled.ElectricBolt }
    val color = if(selected) Mint else Color(0xFF9AB1AE)
    Surface(onClick=onClick, modifier=modifier.height(54.dp), shape=RoundedCornerShape(13.dp), color=if(selected) Color(0xFF285448) else Color(0xFF203940)) {
        Column(horizontalAlignment=Alignment.CenterHorizontally, verticalArrangement=Arrangement.Center) { Icon(icon, tool.title, tint=color, modifier=Modifier.size(19.dp)); Text(tool.title, color=if(selected) Color.White else Soft, fontSize=9.sp, fontWeight=FontWeight.Bold); Text("¢${tool.cost}", color=if(selected) Mint else Color(0xFF809A96), fontSize=8.sp) }
    }
}

private data class P3(val x: Float, val y: Float, val z: Float)
private const val WORLD = 9

private fun screenToTile(px: Float, py: Float, w: Float, h: Float, s: TownState): Pair<Int,Int> {
    val scale = minOf(w / 32f, h / 30f) * s.zoom
    val cx = w/2f + s.cameraX*scale*.65f
    val cy = h*.53f + s.cameraZ*scale*.38f
    val yaw = s.cameraYaw; val pitch = .64f
    val u = (px-cx)/scale
    val v = -(py-cy)/scale
    val forward = v / -sin(pitch)
    val xx = u*cos(yaw) + forward*sin(yaw)
    val zz = -u*sin(yaw) + forward*cos(yaw)
    return Pair(kotlin.math.floor(xx + .5f).toInt().coerceIn(-WORLD,WORLD),kotlin.math.floor(zz + .5f).toInt().coerceIn(-WORLD,WORLD))
}

private fun DrawScope.drawTown(s: TownState, w: Float, h: Float) {
    val scale = minOf(w/32f,h/30f)*s.zoom
    val cx=w/2f+s.cameraX*scale*.65f; val cy=h*.53f+s.cameraZ*scale*.38f
    val yaw=s.cameraYaw; val pitch=.64f
    fun project(p:P3): Offset { val r=p.x*cos(yaw)-p.z*sin(yaw); val d=p.x*sin(yaw)+p.z*cos(yaw); return Offset(cx+r*scale,cy-d*sin(pitch)*scale-p.y*cos(pitch)*scale) }
    fun poly(points:List<P3>, color:Color, stroke:Color?=null) {
        val path=Path().apply { moveTo(project(points[0]).x,project(points[0]).y); points.drop(1).forEach { val q=project(it); lineTo(q.x,q.y) }; close() }
        drawPath(path,color)
        if(stroke!=null) drawPath(path,stroke,style=Stroke(width=1f))
    }
    fun top(x:Float,z:Float,y:Float=0f)=listOf(P3(x,y,z),P3(x+1,y,z),P3(x+1,y,z+1),P3(x,y,z+1))
    poly(listOf(P3(-10f,-.16f,-10f),P3(10f,-.16f,-10f),P3(10f,-.16f,10f),P3(-10f,-.16f,10f)),Color(0xFF75B494))
    val tileOrder=( -WORLD..WORLD).flatMap { x -> (-WORLD..WORLD).map { z -> x to z } }.sortedBy { it.first*sin(yaw)+it.second*cos(yaw) }
    tileOrder.forEach { (x,z) ->
        val road=key(x,z) in s.roads
        val base=if(road) Color(0xFF63777A) else if((x+z).and(1)==0) Color(0xFF83C49A) else Color(0xFF7BBC92)
        poly(top(x-.5f,z-.5f),base,if(road) Color(0xFF809093) else Color(0xFF77B58B))
        if(road && (x==0 || z==0)) {
            val pts= if(x==0) listOf(P3(-.035f, .012f,z-.5f),P3(.035f,.012f,z-.5f),P3(.035f,.012f,z+.5f),P3(-.035f,.012f,z+.5f)) else listOf(P3(x-.5f,.012f,-.035f),P3(x+.5f,.012f,-.035f),P3(x+.5f,.012f,.035f),P3(x-.5f,.012f,.035f))
            poly(pts,Color(0xFFAFC1B5))
        }
    }
    s.buildings.forEach { b ->
        if(b.type==BuildTool.PARK) {
            val x=b.x.toFloat(); val z=b.z.toFloat()
            poly(top(x-.45f,z-.45f,.045f),Color(0xFF67B67E))
            for(i in 0..3) {
                val tx=x+listOf(-.25f,.18f,-.15f,.27f)[i]; val tz=z+listOf(-.2f,.15f,.27f,-.28f)[i]
                drawTree(tx,tz,1.0f+i%2*.12f,::poly)
            }
            poly(listOf(P3(x-.08f,.05f,z-.45f),P3(x+.08f,.05f,z-.45f),P3(x+.08f,.06f,z+.45f),P3(x-.08f,.06f,z+.45f)),Color(0xFFD8C893))
        } else {
            val x=b.x.toFloat(); val z=b.z.toFloat(); val ht=b.height
            val ww=if(b.type==BuildTool.SHOP || b.type==BuildTool.POWER) .76f else .66f
            val dd=if(b.type==BuildTool.SHOP || b.type==BuildTool.POWER) .72f else .66f
            val x0=x-ww/2; val x1=x+ww/2; val z0=z-dd/2; val z1=z+dd/2
            val base=when(b.type) { BuildTool.HOME -> listOf(Color(0xFFE9B88A),Color(0xFFF1D4A6),Color(0xFFC5D7CE))[b.tint]; BuildTool.SHOP -> Color(0xFF7ABBC0); BuildTool.POWER -> Color(0xFF8B9FB0); else -> Color(0xFFE4B58A) }
            val side=Color(red=base.red*.75f,green=base.green*.76f,blue=base.blue*.8f)
            val roof=when(b.type){BuildTool.HOME->listOf(Color(0xFFB85E4C),Color(0xFF687C90),Color(0xFFCB7952))[b.tint]; BuildTool.SHOP->Color(0xFF547B83); BuildTool.POWER->Color(0xFF526776); else->Color(0xFFB85E4C)}
            poly(listOf(P3(x0,0f,z0),P3(x1,0f,z0),P3(x1,0f,z1),P3(x0,0f,z1)),Color(0xFF547C69))
            poly(listOf(P3(x0,.04f,z0),P3(x1,.04f,z0),P3(x1,ht,z0),P3(x0,ht,z0)),base)
            poly(listOf(P3(x1,.04f,z0),P3(x1,.04f,z1),P3(x1,ht,z1),P3(x1,ht,z0)),side)
            poly(listOf(P3(x0,.04f,z0),P3(x1,.04f,z0),P3(x1,ht,z0),P3(x0,ht,z0)),base)
            if(b.type==BuildTool.HOME) {
                val ridge=ht+.42f
                poly(listOf(P3(x0,ht,z0),P3(x1,ht,z0),P3(x,ridge,z0)),roof)
                poly(listOf(P3(x1,ht,z0),P3(x1,ht,z1),P3(x,ridge,z1),P3(x,ridge,z0)),Color(0xFF9C4D42))
                poly(listOf(P3(x0,ht,z0),P3(x,ridge,z0),P3(x,ridge,z1),P3(x0,ht,z1)),Color(0xFFD37C60))
            } else {
                poly(listOf(P3(x0,ht,z0),P3(x1,ht,z0),P3(x1,ht,z1),P3(x0,ht,z1)),roof)
                if(b.type==BuildTool.POWER) poly(listOf(P3(x-.1f,ht,z0),P3(x+.1f,ht,z0),P3(x+.1f,ht+1.1f,z0),P3(x-.1f,ht+1.1f,z0)),Color(0xFF77858B))
            }
            for(i in 0..1) {
                val wx=x0+.17f+i*.31f; val wy=if(ht>1.4f) .76f else .48f
                poly(listOf(P3(wx,wy,z0-.012f),P3(wx+.16f,wy,z0-.012f),P3(wx+.16f,wy+.2f,z0-.012f),P3(wx,wy+.2f,z0-.012f)),Color(0xFF9ED5D3))
            }
            if(b.type==BuildTool.SHOP) poly(listOf(P3(x0-.02f,.45f,z0-.03f),P3(x1+.02f,.45f,z0-.03f),P3(x1+.02f,.58f,z0-.03f),P3(x0-.02f,.58f,z0-.03f)),Color(0xFFF3BD66))
            poly(listOf(P3(x-.09f,.04f,z0-.02f),P3(x+.09f,.04f,z0-.02f),P3(x+.09f,.35f,z0-.02f),P3(x-.09f,.35f,z0-.02f)),Color(0xFF78594D))
        }
    }
    for(x in -9..9 step 2) for(z in listOf(-8,8)) drawTree(x.toFloat(),z.toFloat(),.85f,::poly)
    for(z in -7..7 step 3) for(x in listOf(-8,8)) drawTree(x.toFloat(),z.toFloat(),.95f,::poly)
    drawCircle(Color(0xFFFFE2A3),radius=11f,center=Offset(w-44f,95f))
    drawCircle(Color(0xFFFFE2A3).copy(alpha=.24f),radius=22f,center=Offset(w-44f,95f),style=Stroke(2f))
}

private fun DrawScope.drawTree(x:Float,z:Float,height:Float,poly:(List<P3>,Color,Color?)->Unit) {
    poly(listOf(P3(x-.07f,0f,z),P3(x+.07f,0f,z),P3(x+.07f,.48f*height,z),P3(x-.07f,.48f*height,z)),Color(0xFF866346),null)
    val greens=listOf(Color(0xFF387E63),Color(0xFF49966A),Color(0xFF69AD70))
    for(layer in 0..2) {
        val y=.32f*height+layer*.27f*height; val r=.34f-layer*.035f
        poly(listOf(P3(x-r,y,z),P3(x,y+.47f*height,z),P3(x+r,y,z)),greens[layer],null)
        poly(listOf(P3(x-r,y,z),P3(x,y+.47f*height,z),P3(x,y,z+r*.8f)),greens[layer].copy(red=(greens[layer].red*.83f)),null)
    }
}
