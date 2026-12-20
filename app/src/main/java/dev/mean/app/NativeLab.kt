package dev.mean.app

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.unit.*
import java.time.LocalDate

private val labGroups=listOf("基础与触感","导航与日尺","浮层与反馈","阅读与纸片","书写与输入","数字与品牌","Agent 执行","交互卡片")
private val labDetails=listOf("果冻按钮、分段、开关与选中","底栏、周轴、日尺与空间导航","气泡、选择、时间与交互状态","书架、批注、翻卡与图片手势","文稿、引用、附件与长文输入","热力图、黑白球与墨水瓶","执行记录、干预、回答与来源","日程、图表、练习与权限")

@Composable fun NativeLab(onBack:()->Unit){
    var group by rememberSaveable{mutableIntStateOf(-1)}
    val palette=meanPalette()
    fun back(){if(group<0)onBack() else group=-1}
    BackHandler{back()}
    Column(Modifier.fillMaxSize().imePadding()){
        Row(Modifier.fillMaxWidth().padding(horizontal=12.dp,vertical=6.dp),verticalAlignment=Alignment.CenterVertically){
            IconAction("back","返回",::back)
            Text(if(group<0)"控件实验室" else labGroups[group],fontFamily=song(),fontSize=24.sp,modifier=Modifier.weight(1f))
            Text("原生",color=palette.green,fontSize=13.sp,modifier=Modifier.padding(12.dp))
        }
        key(group){
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal=18.dp,vertical=10.dp),verticalArrangement=Arrangement.spacedBy(16.dp)){
                when(group){
                    0->Basics()
                    1->NavigationLab()
                    2->FeedbackSamples()
                    3->ReaderSamples()
                    4->EditorSamples()
                    5->IdentitySamples()
                    6->RunSamples()
                    7->CardSamples()
                    else->{
                        Row(verticalAlignment=Alignment.CenterVertically){Text("动手试一试",fontSize=27.sp,fontFamily=song(),modifier=Modifier.weight(1f));SleepingCat(Modifier.width(114.dp).height(74.dp))}
                        labGroups.forEachIndexed{i,name->
                            Glass(Modifier.fillMaxWidth().gelPress().clickable{group=i},22.dp){
                                Row(Modifier.padding(horizontal=19.dp,vertical=17.dp),verticalAlignment=Alignment.CenterVertically){
                                    Text("0${i+1}",fontSize=19.sp,color=palette.sun,fontFamily=mathFont(),modifier=Modifier.width(40.dp))
                                    Column(Modifier.weight(1f)){Text(name,fontSize=19.sp,fontFamily=song());Text(labDetails[i],fontSize=13.sp,color=palette.muted)}
                                    MeanIcon("next",null)
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(36.dp))
            }
        }
    }
}
@Composable private fun Basics(){
    var i by remember{mutableIntStateOf(0)};var liked by remember{mutableStateOf(false)};var quiet by remember{mutableStateOf(true)}
    var amount by remember{mutableFloatStateOf(65f)};var checked by remember{mutableStateOf(false)}
    Glass(Modifier.fillMaxWidth()){
        Column(Modifier.padding(20.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
            Text("在山里住一天",fontFamily=song(),fontSize=25.sp)
            MeanButton(if(liked)"已收藏" else "加入收藏",{liked=!liked},primary=!liked)
            Segment(listOf("今天","本周","本月"),i,{i=it},Modifier.fillMaxWidth())
            MeanToggle(quiet,"安静模式",{quiet=it});Row(verticalAlignment=Alignment.CenterVertically){MeanCheck(checked,"完成阅读",{checked=it});Text("完成阅读")}
            Row(verticalAlignment=Alignment.CenterVertically){Text("纸面浓度",Modifier.weight(1f));Rolling(amount.toInt());Text(" %")}
            Box(Modifier.fillMaxWidth().height(80.dp).clip(RoundedCornerShape(18.dp)).background(Brush.horizontalGradient(listOf(meanPalette().sun.copy(.3f),meanPalette().green.copy(.3f)))).padding(8.dp).background(meanPalette().paper.copy(alpha=amount/100),RoundedCornerShape(14.dp)),contentAlignment=Alignment.Center){Text("从一行字开始。",fontFamily=song(),fontSize=17.sp)}
            Slider(amount,{amount=it},valueRange=0f..100f)
        }
    }
}
@Composable private fun NavigationLab(){
    var selected by remember{mutableIntStateOf(0)};var open by remember{mutableStateOf(false)}
    var day by remember{mutableStateOf(LocalDate.now())};var minute by remember{mutableIntStateOf(580)}
    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(14.dp)){
        if(open)QuickBubble({selected=2;open=false},{selected=1;open=false},{selected=3;open=false})
        JellyDock(selected,{selected=it},{open=!open},open)
        val items=listOf(Task(1,day,minute,"山中小记",false));WeekRuler(day,items,{day=it});DayRuler(items,720,{minute=it});Text("长按日尺移到 ${clockTime(minute)}",color=meanPalette().muted)
        NavigationSamples()
    }
}
