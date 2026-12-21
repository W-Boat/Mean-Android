package dev.mean.app

import android.provider.Settings
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*
import kotlin.math.*

@Immutable
data class MeanPalette(
    val bg: Color, val ink: Color, val muted: Color, val paper: Color, val wash: Color,
    val hair: Color, val sun: Color, val green: Color, val blue: Color, val milk: Color, val dark: Boolean
)
private val Day = MeanPalette(Color(0xfff6f5f1), Color(0xff242521), Color(0xff706e64),Color(0xfffffdf8),Color(0x8effffff),Color(0x20584831),Color(0xffb44e28),Color(0xff45755f),Color(0xff527ba3),Color(0xfffffefa),false)
private val Night = MeanPalette(Color(0xff181916),Color(0xfffffff8),Color(0xffbfbdb2),Color(0xff282925),Color(0x8e393b35),Color(0x25ffffff),Color(0xffefa47c),Color(0xff92c5a9),Color(0xff9ebee3),Color(0xff1d1f1b),true)
private val Colors = staticCompositionLocalOf { Day }
private val Animate = compositionLocalOf { true }
private val Han = FontFamily(Font(R.font.han_serif))
private val Stix = FontFamily(Font(R.font.stix_math))
@Composable fun meanPalette() = Colors.current
@Composable fun motionEnabled() = Animate.current
@Composable fun song() = Han
@Composable fun mathFont() = Stix

@Composable fun MeanTheme(prefs: Prefs, content:@Composable ()->Unit) {
    val night=when(prefs.theme){1->false;2->true;else->isSystemInDarkTheme()}
    val p=if(night) Night else Day
    val color=(if(night) darkColorScheme() else lightColorScheme()).copy(
        primary=p.ink,onPrimary=p.milk,primaryContainer=p.wash,onPrimaryContainer=p.ink,
        background=p.bg,onBackground=p.ink,surface=p.paper,onSurface=p.ink,surfaceTint=Color.Transparent,
        outline=p.muted,outlineVariant=p.hair,surfaceVariant=p.wash,onSurfaceVariant=p.muted,
        secondary=p.green,secondaryContainer=p.wash,onSecondaryContainer=p.ink,error=p.sun)
    val resolver=LocalContext.current.contentResolver
    val enabled=!prefs.reduce && Settings.Global.getFloat(resolver,Settings.Global.ANIMATOR_DURATION_SCALE,1f)>0f
    MaterialTheme(colorScheme=color){
        CompositionLocalProvider(Colors provides p, Animate provides enabled, LocalContentColor provides p.ink,
            LocalTextSelectionColors provides TextSelectionColors(p.ink,p.ink.copy(alpha=.25f))){content()}
    }
}

fun Modifier.paperLight(p: MeanPalette):Modifier = background(p.bg).drawWithCache {
    val warm=if(p.dark)Color(0xffaf7441).copy(.13f) else Color(0xffffce91).copy(.30f)
    val cool=if(p.dark)Color(0xff4e907f).copy(.14f) else Color(0xff8cd2c6).copy(.28f)
    val left=Brush.radialGradient(listOf(warm,warm.copy(alpha=0f)),Offset(size.width*.04f,20.dp.toPx()),size.width.coerceIn(350.dp.toPx(),600.dp.toPx())*.91f)
    val right=Brush.radialGradient(listOf(cool,cool.copy(alpha=0f)),Offset(size.width,36.dp.toPx()),size.width.coerceIn(350.dp.toPx(),650.dp.toPx())*.78f)
    onDrawBehind {drawRect(left);drawRect(right)}
}

// Visual pressure never captures the pointer. Scrollable parents may still cancel a tap.
fun Modifier.gelPress():Modifier=composed {
    if(!motionEnabled())return@composed this
    val depth=remember {Animatable(0f)}
    this.graphicsLayer{scaleX=1f-depth.value*.026f;scaleY=1f-depth.value*.083f}
        .pointerInput(Unit){coroutineScope {
            val scope=this
            awaitEachGesture {
                val d=awaitFirstDown(false, PointerEventPass.Initial)
                val squeeze=scope.launch{depth.animateTo(1f,spring(.86f,1550f))}
                do {
                    val ev=awaitPointerEvent(PointerEventPass.Final)
                    val c=ev.changes.firstOrNull{it.id==d.id}?:break
                    if(!c.pressed||c.isConsumed||(c.position-d.position).getDistance()>viewConfiguration.touchSlop)break
                }while(true)
                scope.launch{delay(52);squeeze.cancel();depth.animateTo(0f,spring(.61f,370f))}
            }
        }}
}

@Composable fun Glass(modifier:Modifier=Modifier,radius:Dp=26.dp,content:@Composable ColumnScope.()->Unit){
    val p=meanPalette();val shape=RoundedCornerShape(radius);val motion=motionEnabled()
    var contact by remember{mutableStateOf(Offset.Zero)};var down by remember{mutableStateOf(false)}
    val amount=animateFloatAsState(if(down)1f else 0f,if(!motion)snap() else spring(if(down).92f else .62f,if(down)1450f else 320f),label="pressure")
    val fill=Brush.linearGradient(if(p.dark)listOf(Color(0xff40413b).copy(.90f),p.paper.copy(.67f),p.bg.copy(.49f))
        else listOf(Color.White.copy(.56f),p.paper.copy(.24f),Color.White.copy(.41f)))
    val rim=Brush.linearGradient(listOf(Color.White.copy(alpha=if(p.dark).22f else .97f),p.hair.copy(alpha=.06f),Color.White.copy(alpha=if(p.dark).08f else .62f)))
    Column(modifier.shadow(9.dp,shape,false,Color.Black.copy(alpha=.09f),Color(0x242f2216)).clip(shape).background(fill).border(1.dp,rim,shape)
        .pointerInput(motion){if(motion)awaitEachGesture {
            val start=awaitFirstDown(false, PointerEventPass.Initial);down=true;contact=start.position
            try{while(true){val change=awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull{it.id==start.id}?:break
                if(!change.pressed||(change.position-start.position).getDistance()>viewConfiguration.touchSlop*3)break
                contact=change.position}}
            finally{down=false}
        }}.drawBehind {
            val a=amount.value.coerceIn(0f,1f)
            if(a>0.001f)drawCircle(Brush.radialGradient(0f to p.ink.copy(alpha=.09f*a),.62f to Color.Transparent,.8f to Color.White.copy(alpha=.22f*a),1f to Color.Transparent,center=contact,radius=42.dp.toPx()),42.dp.toPx(),contact)
        },content=content)
}

@Composable fun MeanIcon(name:String,description:String?,modifier:Modifier=Modifier,tint:Color=meanPalette().ink){
    val commands=when(name){
        "day","home"->"M3,11 Q3,9 5,8 L10,4 Q12,2 14,4 L20,9 Q21,10 21,12 L20,18 Q20,21 17,21 H7 Q4,21 4,18 Z M9,16 Q12,19 15,16"
        "bookmark"->"M5,7 Q5,3 9,3 H15 Q19,3 19,7 V20 Q19,22 17,21 L12,18 L7,21 Q5,22 5,20 Z"
        "book"->"M12,6 Q8,3 2,5 V19 Q8,17 12,20 Q16,17 22,19 V5 Q16,3 12,6 V20"
        "person"->"M16,7 A4,4 0,1 1,8 7 A4,4 0,1 1,16 7 Z M4,19 C5,12 19,12 20,19 Q20,21 18,21 H6 Q4,21 4,19"
        "plus"->"M4,12 H20 M12,4 V20";"minus"->"M4,12 H20";"close"->"M5,5 L19,19 M5,19 L19,5"
        "check"->"M4,12 L9,17 L20,6";"prev"->"M15,5 L8,12 L15,19";"next"->"M9,5 L16,12 L9,19"
        "pen"->"M4,15 L16,3 Q18,1 21,4 Q23,6 21,8 L9,20 L3,21 Z M14,5 L19,10"
        "search"->"M17,10 A7,7 0,1 1,3 10 A7,7 0,1 1,17 10 Z M15,15 L21,21"
        "flask"->"M8,3 H16 M10,3 V9 L4,18 Q2,21 6,21 H18 Q22,21 20,18 L14,9 V3 M7,14 Q10,12 12,14 Q14,16 17,14"
        "lines"->"M3,5 H21 M3,12 H14 M3,19 H19"
        "back"->"M21,12 H3 M10,5 L3,12 L10,19";"arrow"->"M3,12 H21 M14,5 L21,12 L14,19"
        "settings"->"M3,6 H21 M3,12 H21 M3,18 H21 M8,4 V8 M16,10 V14 M10,16 V20"
        "download"->"M12,3 V16 M7,11 L12,16 L17,11 M3,16 V21 H21 V16"
        "share"->"M12,15 V3 M7,8 L12,3 L17,8 M7,11 H4 V21 H20 V11 H17"
        "moon"->"M21,15 A10,10 0,0 1,9 3 A9,9 0,0 0,21 15 Z"
        "trash"->"M3,6 H21 M6,6 L7,20 H17 L18,6 M9,5 V3 H15 V5 M10,9 V17 M14,9 V17"
        "folder"->"M2,7 Q2,4 5,4 H9 L12,7 H19 Q22,7 22,10 V17 Q22,20 19,20 H5 Q2,20 2,17 Z"
        "undo"->"M4,10 H14 A5,5 0,0 1,14 20 H11 M9,5 L4,10 L9,15"
        "redo"->"M20,10 H10 A5,5 0,0 0,10 20 H13 M15,5 L20,10 L15,15"
        "expand"->"M4,10 V4 H10 M14,4 H20 V10 M4,14 V20 H10 M14,20 H20 V14"
        else->"M5,12 h0.1 M12,12 h0.1 M19,12 h0.1"
    }
    val path=remember(commands){androidx.compose.ui.graphics.vector.PathParser().parsePathString(commands).toPath()}
    Canvas(modifier.size(22.dp).semantics{if(description!=null)contentDescription=description}){
        scale(size.width/24f,size.height/24f,Offset.Zero){drawPath(path,tint,style=Stroke(if(name=="more")3.1f else 1.8f,cap=StrokeCap.Round,join=StrokeJoin.Round))}
    }
}

@Composable fun MeanButton(text:String,onClick:()->Unit,modifier:Modifier=Modifier,primary:Boolean=true,enabled:Boolean=true){
    val p=meanPalette()
    Box(modifier.heightIn(min=44.dp).alpha(if(enabled)1f else .42f).then(if(enabled)Modifier.gelPress() else Modifier).clip(CircleShape)
        .background(if(primary)p.ink else p.wash).border(1.dp,p.hair,CircleShape)
        .clickable(enabled=enabled,role=Role.Button,onClick=onClick).padding(horizontal=17.dp,vertical=9.dp),contentAlignment=Alignment.Center){
        Text(text,color=if(primary)p.milk else p.ink,fontSize=14.sp,fontWeight=FontWeight.Medium,maxLines=2)
    }
}
@Composable fun IconAction(name:String,label:String,onClick:()->Unit,modifier:Modifier=Modifier){
    Box(modifier.sizeIn(minWidth=44.dp,minHeight=44.dp).gelPress().clip(CircleShape).clickable(role=Role.Button,onClick=onClick),contentAlignment=Alignment.Center){MeanIcon(name,label)}
}
@Composable fun Segment(labels:List<String>,selected:Int,onSelect:(Int)->Unit,modifier:Modifier=Modifier){
    if(labels.isEmpty())return
    val p=meanPalette();val motion=motionEnabled();val latest by rememberUpdatedState(onSelect)
    var moving by remember{mutableStateOf<Float?>(null)}
    val pos by animateFloatAsState(moving?:selected.toFloat(),if(!motion||moving!=null)snap() else spring(.74f,510f),label="segment")
    BoxWithConstraints(modifier.clip(CircleShape).background(p.hair).padding(4.dp).selectableGroup()
        .pointerInput(labels.size){detectHorizontalDragGestures(onDragEnd={moving?.let{latest(it.roundToInt())};moving=null},onDragCancel={moving=null}){e,_->
            e.consume();moving=(e.position.x/size.width.coerceAtLeast(1)*labels.size-.5f).coerceIn(0f,labels.lastIndex.toFloat())
        }}){
        val slot=maxWidth/labels.size
        Box(Modifier.offset(x=slot*pos).width(slot).height(38.dp).graphicsLayer{scaleY=if(moving!=null&&motion).89f else 1f}.background(p.ink,CircleShape))
        Row(Modifier.fillMaxWidth()){labels.forEachIndexed{i,title->
            Box(Modifier.weight(1f).height(38.dp).clip(CircleShape).selectable(i==selected,role=Role.RadioButton){onSelect(i)},contentAlignment=Alignment.Center){
                Text(title,color=if(i==pos.roundToInt())p.milk else p.ink,fontSize=13.sp,maxLines=1)
            }
        }}
    }
}
@Composable fun MeanToggle(checked:Boolean,label:String,onChange:(Boolean)->Unit){
    val p=meanPalette();var drag by remember{mutableStateOf<Float?>(null)};val latest by rememberUpdatedState(onChange)
    val x by animateFloatAsState(drag?:if(checked)1f else 0f,if(!motionEnabled()||drag!=null)snap() else spring(.64f,420f),label="switch")
    Row(Modifier.fillMaxWidth().toggleable(value=checked,role=Role.Switch,onValueChange=onChange).padding(vertical=11.dp),verticalAlignment=Alignment.CenterVertically){
        Text(label,Modifier.weight(1f),fontSize=17.sp,fontFamily=song());Box(Modifier.size(49.dp,29.dp).clip(CircleShape).background(lerp(p.sun.copy(.2f),p.green.copy(.28f),x.coerceIn(0f,1f))).border(1.dp,p.hair,CircleShape).pointerInput(checked){
            detectHorizontalDragGestures(onDragEnd={drag?.let{latest(it>if(checked).42f else .58f)};drag=null},onDragCancel={drag=null}){e,_->drag=(e.position.x/size.width).coerceIn(0f,1f);e.consume()}
        }){Box(Modifier.offset(x=3.dp+20.dp*x,y=3.dp).size(23.dp).shadow(3.dp,CircleShape).background(if(checked)p.ink else p.paper,CircleShape))}
    }
}
@Composable fun MeanCheck(checked:Boolean,label:String,onChange:(Boolean)->Unit){
    val p=meanPalette();val a by animateFloatAsState(if(checked)1f else 0f,if(motionEnabled())tween(215)else snap(),label="check")
    Box(Modifier.size(44.dp).gelPress().clip(CircleShape).toggleable(checked,role=Role.Checkbox,onValueChange=onChange).semantics{contentDescription=label},contentAlignment=Alignment.Center){
        Canvas(Modifier.size(24.dp)){
            val r=CornerRadius(7.dp.toPx());drawRoundRect(lerp(p.wash,p.green.copy(.27f),a),cornerRadius=r);drawRoundRect(p.ink.copy(.32f),cornerRadius=r,style=Stroke(1.dp.toPx()))
            val w=size.width;val points=listOf(Offset(.24f*w,.51f*w),Offset(.43f*w,.68f*w),Offset(.77f*w,.31f*w))
            for(i in 0..1){val n=(a*2-i).coerceIn(0f,1f);if(n>0f)drawLine(p.ink,points[i],points[i]+(points[i+1]-points[i])*n,2.dp.toPx(),StrokeCap.Round)}
        }
    }
}
@Composable fun Rolling(value:Int,modifier:Modifier=Modifier){
    val style=TextStyle(fontFamily=mathFont(),fontSize=28.sp,color=meanPalette().ink)
    if(!motionEnabled()){Text(value.toString(),modifier,style=style);return}
    AnimatedContent(value,modifier,transitionSpec={val d=if(targetState>initialState)1 else -1;(slideInVertically(tween(220)){it*d}+fadeIn()) togetherWith (slideOutVertically(tween(190)){-it*d}+fadeOut())},label="roll"){Text(it.toString(),style=style)}
}
@Composable fun SearchBox(query:String,change:(String)->Unit,hint:String="搜索文稿"){
    val p=meanPalette();Row(Modifier.fillMaxWidth().clip(CircleShape).background(p.wash).border(1.dp,p.hair,CircleShape).heightIn(min=48.dp).padding(start=16.dp,end=5.dp),verticalAlignment=Alignment.CenterVertically){
        MeanIcon("search",null,Modifier.size(18.dp),p.muted);Spacer(Modifier.width(9.dp));BasicTextField(query,change,Modifier.weight(1f).semantics{contentDescription=hint},singleLine=true,textStyle=TextStyle(color=p.ink,fontSize=16.sp),cursorBrush=SolidColor(p.ink),decorationBox={inner->if(query.isEmpty())Text(hint,fontSize=15.sp,color=p.muted);inner()});if(query.isNotEmpty())IconAction("close","清空搜索",{change("")})
    }
}
