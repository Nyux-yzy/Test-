package com.example.ui.screens.space

import android.content.Context
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.graphics.drawable.toBitmap
import com.example.data.model.GameProfile
import kotlin.math.roundToInt

data class GraphicsPlan(val enabled: Boolean = false, val detail: Int = 0,
    val sharp: Boolean = false, val steps: Boolean = false, val scale: Int = 100) {
    fun save(c: Context, pkg: String) {
        c.getSharedPreferences("graphics-v1", 0).edit()
            .putString(pkg, listOf(enabled,detail,sharp,steps,scale).joinToString(",")).apply()
    }
    companion object {
        fun read(c: Context, pkg: String): GraphicsPlan {
            val fields = c.getSharedPreferences("graphics-v1", 0).getString(pkg,null)?.split(",")
                ?: return GraphicsPlan()
            return runCatching { GraphicsPlan(fields[0].toBoolean(), fields[1].toInt().coerceIn(0,4),
                fields[2].toBoolean(), fields[3].toBoolean(), fields[4].toInt().coerceIn(30,100)) }
                .getOrDefault(GraphicsPlan())
        }
    }
}

private val sky = Color(0xFF80DBFF)
private val panel = Color(0xFF151D26)
private val muted = Color(0xFFAAC0CE)
private val corners = RoundedCornerShape(15.dp)

@Composable private fun Choice(label: String, selected: Boolean, modifier: Modifier, action: () -> Unit) {
    Box(modifier.clip(RoundedCornerShape(11.dp)).background(if (selected) sky else panel)
        .clickable(onClick = action).heightIn(min = 38.dp).padding(4.dp), contentAlignment = Alignment.Center) {
        Text(label, color = if (selected) Color(0xFF071B29) else Color.White,
            fontWeight = FontWeight.Bold, fontSize = 12.sp, lineHeight = 15.sp,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

@Composable private fun Setting(label: String, checked: Boolean, modifier: Modifier, change: (Boolean)->Unit) {
    Row(modifier.clip(corners).background(panel).clickable { change(!checked) }.padding(horizontal=9.dp),
        verticalAlignment=Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), fontSize=12.sp, lineHeight=15.sp, color=Color.White)
        Switch(checked, change, colors=SwitchDefaults.colors(checkedTrackColor=sky,checkedThumbColor=Color.Black))
    }
}

@Composable private fun Sample(plan: GraphicsPlan, split: Float, modifier: Modifier) {
    Box(modifier.clip(corners).background(Color(0xFF262E30))) {
        Canvas(Modifier.fillMaxSize()) {
            val w=size.width
            val h=size.height
            val cut=w*split
            for(after in listOf(false,true)) {
                clipRect(left=if(after) cut else 0f, right=if(after) w else cut) {
                    val p=if(after) plan else GraphicsPlan()
                    val grain=1 + p.detail*2 + (100-p.scale)/10
                    val bw=w/6f
                    val bh=h/8f
                    for(row in 0..7) for(col in -1..6) {
                        val x=col*bw+(row%2)*bw/2
                        val y=row*bh
                        val seed=(row*37+col*17+51)%35
                        val base=Color(105+seed,79+seed,60+seed)
                        drawRect(base,Offset(x+1,y+1),Size(bw-2,bh-2))
                        val cells=(14/grain).coerceAtLeast(2)
                        for(i in 0 until cells) for(j in 0 until cells/2) {
                            val v=(i*41+j*17+i*j*23+seed)%19
                            val alpha=(if(p.sharp) .025f else .012f)/(if(p.steps && row<4) 2 else 1)
                            drawRect((if(v<9) Color.Black else Color.White).copy(alpha=alpha*kotlin.math.abs(v-9)),
                                Offset(x+i*bw/cells,y+j*bh/(cells/2)),Size(bw/cells,bh/(cells/2)))
                        }
                    }
                }
            }
            drawLine(Color.White,Offset(cut,0f),Offset(cut,h),2.dp.toPx())
        }
        for ((label,align) in listOf("ANTES" to Alignment.TopStart,"DEPOIS" to Alignment.TopEnd)) {
            Text(label,Modifier.align(align).padding(8.dp).background(Color.Black.copy(alpha=.65f),corners)
                .padding(horizontal=10.dp,vertical=3.dp),color=Color.White,fontSize=10.sp,letterSpacing=1.sp)
        }
        Text("Prévia ilustrativa",Modifier.align(Alignment.BottomCenter).padding(6.dp)
            .background(Color.Black.copy(alpha=.65f),corners).padding(horizontal=9.dp),color=Color.White,fontSize=10.sp)
    }
}

@Composable fun GraphicsDialog(game: GameProfile, close: () -> Unit) {
    val ctx=LocalContext.current
    val pkg=game.packageName
    var p by remember(pkg) { mutableStateOf(GraphicsPlan.read(ctx,pkg)) }
    var custom by remember { mutableStateOf(false) }
    var light by remember { mutableStateOf(false) }
    var split by remember { mutableFloatStateOf(.5f) }
    val icon=remember(pkg) { runCatching { ctx.packageManager.getApplicationIcon(pkg).toBitmap(96,96).asImageBitmap() }.getOrNull() }
    val presets=listOf(GraphicsPlan(true,1),GraphicsPlan(true,2,true),GraphicsPlan(true,3,true,true))
    val labels=listOf("Original","Leve","Retrô","Blocos","Extremo")
    Dialog(onDismissRequest=close,properties=DialogProperties(usePlatformDefaultWidth=false)) {
        BoxWithConstraints(Modifier.fillMaxWidth(.97f).fillMaxHeight(.94f).clip(RoundedCornerShape(22.dp))
            .background(Color(0xFF090F16)).border(1.dp,Color(0xFF283844),RoundedCornerShape(22.dp)).padding(12.dp)) {
            val wide=maxWidth>=600.dp
            val previewHeight=if(wide) (maxHeight-106.dp).coerceIn(115.dp,290.dp) else 150.dp
            val left: @Composable ()->Unit = {
                Row(horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                    Choice("←",false,Modifier.width(40.dp),close)
                    Choice("Textura",!light,Modifier.weight(1f)){ light=false }
                    Choice("Modo Leve",light,Modifier.weight(1f)){ light=true }
                }
                Box {
                    Sample(p,split,Modifier.fillMaxWidth().height(previewHeight))
                    Slider(split,{split=it},Modifier.align(Alignment.Center),colors=SliderDefaults.colors(
                        thumbColor=Color.White,activeTrackColor=Color.Transparent,inactiveTrackColor=Color.Transparent))
                }
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                    if(icon!=null) Image(icon,null,Modifier.size(38.dp).clip(corners))
                    Setting(game.appName+"\nAtivar nesta partida",p.enabled,Modifier.weight(1f)) {
                        p=if(it && p==GraphicsPlan() && light) p.copy(enabled=true,scale=70) else if(it && p==GraphicsPlan()) presets[0] else p.copy(enabled=it)
                    }
                }
            }
            val right: @Composable ()->Unit = {
                if(!light) {
                    Text("PRESET RÁPIDO",color=muted,fontSize=10.sp,letterSpacing=2.sp)
                    Row(horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                        val selected=if(custom) -1 else presets.indexOf(p.copy(enabled=true,scale=100))
                        listOf("Suave","Retrô","Blocos Total","Personalizado").forEachIndexed { i,title ->
                            Choice(title,if(i==3) selected<0 else selected==i,Modifier.weight(if(i==3) 1.4f else 1f)) {
                                custom=i==3
                                if (!custom) p=presets[i].copy(scale=p.scale)
                            }
                        }
                    }
                    Row { Text("Detalhe da textura",Modifier.weight(1f),color=Color.White)
                        Text(labels[p.detail],color=sky,fontWeight=FontWeight.Bold) }
                    Slider(p.detail.toFloat(),{p=p.copy(enabled=true,detail=it.roundToInt())},
                        valueRange=0f..4f,steps=3,colors=SliderDefaults.colors(thumbColor=sky,activeTrackColor=sky))
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                        labels.forEachIndexed { i,s -> Text(s,Modifier.clickable { p=p.copy(enabled=true,detail=i) },
                            color=if(i==p.detail) sky else muted,fontSize=11.sp) }
                    }
                    Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                        Setting("Pixels nítidos",p.sharp,Modifier.weight(1f)){p=p.copy(enabled=true,sharp=it)}
                        Setting("Distância em degraus",p.steps,Modifier.weight(1f)){p=p.copy(enabled=true,steps=it)}
                    }
                } else {
                    Text("Resolução do jogo  ·  "+p.scale+"%",color=sky,fontWeight=FontWeight.Bold)
                    Slider(p.scale.toFloat(),{ p=p.copy(enabled=true,scale=it.roundToInt()) },
                        valueRange=30f..100f,steps=6,colors=SliderDefaults.colors(thumbColor=sky,activeTrackColor=sky))
                    Row(horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                        listOf(50,70,90,100).forEach { v ->
                            Choice(if(v==100) "Original" else "$v%",p.scale==v,Modifier.weight(1f)) {
                                p=p.copy(enabled=true,scale=v)
                            }
                        }
                    }
                    Text("70% reduz a resolução de renderização só do jogo. A tela do celular mantém a resolução original.",color=muted,fontSize=12.sp)
                }
                Text("Salve e abra pelo Nexora. Ao sair, o ajuste é desligado. Requer Shizuku e suporte do aparelho.",
                    color=muted,fontSize=12.sp,lineHeight=16.sp)
            }
            val actions: @Composable ()->Unit = {
                Row(horizontalArrangement=Arrangement.spacedBy(7.dp)) {
                    Choice("Restaurar original",false,Modifier.weight(1f)){ GraphicsPlan().save(ctx,pkg); close() }
                    Choice("Salvar",true,Modifier.weight(1.25f)){ p.save(ctx,pkg);close() }
                }
            }
            val gap=Arrangement.spacedBy(7.dp)
            if(wide) Row(horizontalArrangement=Arrangement.spacedBy(16.dp)) {
                Column(Modifier.weight(.39f).verticalScroll(rememberScrollState()),verticalArrangement=gap){ left() }
                Column(Modifier.weight(.61f),verticalArrangement=gap) {
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),verticalArrangement=gap){ right() }
                    actions()
                }
            } else Column(verticalArrangement=gap) {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),verticalArrangement=gap){ left();right() }
                actions()
            }
        }
    }
}
