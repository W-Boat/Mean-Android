package dev.mean.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.*
import androidx.compose.ui.unit.*
import androidx.core.view.WindowCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.*
import java.time.LocalDate

class MainActivity: ComponentActivity(){
    override fun onCreate(savedInstanceState:Bundle?){
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent{
            val store:MeanStore=viewModel()
            MeanTheme(store.prefs){
                val p=meanPalette();val view=LocalView.current
                SideEffect{WindowCompat.getInsetsController(window,view).apply{isAppearanceLightStatusBars=!p.dark;isAppearanceLightNavigationBars=!p.dark}}
                Box(Modifier.fillMaxSize().paperLight(p).windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))){
                    if(store.ready) MeanHome(store)
                    else Column(Modifier.align(Alignment.Center),horizontalAlignment=Alignment.CenterHorizontally){
                        SleepingCat();Text(store.error?:"正在翻开手记…",fontFamily=song());if(store.error!=null)MeanButton("重试",store::retry)
                    }
                }
            }
        }
    }
}

@Composable private fun MeanHome(store: MeanStore){
    var tab by rememberSaveable{mutableIntStateOf(0)}
    var quick by remember{mutableStateOf(false)}
    var selectedDay by rememberSaveable{mutableLongStateOf(LocalDate.now().toEpochDay())}
    var route by rememberSaveable{mutableStateOf("")}
    var parent by rememberSaveable{mutableStateOf("")}
    var noteId by rememberSaveable{mutableLongStateOf(-1)}
    var fresh by rememberSaveable{mutableStateOf(false)}
    var exportId by rememberSaveable{mutableLongStateOf(-1)}
    val state=rememberSaveableStateHolder();val ctx=LocalContext.current
    val host=remember{SnackbarHostState()};val scope=rememberCoroutineScope();val motion=motionEnabled()
    val note=store.notes.firstOrNull{it.id==noteId} ?: if(noteId<0) sampleNotes.find{it.id==noteId} else null
    fun tell(text:String){scope.launch{host.currentSnackbarData?.dismiss();host.showSnackbar(text)}}
    val export=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/markdown")){uri->
        val draft=store.notes.firstOrNull{it.id==exportId}
        if(uri!=null&&draft!=null)scope.launch{
            val result=withContext(Dispatchers.IO){runCatching{requireNotNull(ctx.contentResolver.openOutputStream(uri,"wt")).bufferedWriter().use{
                if(draft.title.isNotBlank())it.write("# ${draft.title}\n\n");it.write(draft.body)
            }}}
            tell(if(result.isSuccess)"已导出 Markdown" else "未能导出，请更换保存位置")
        }
    }
    fun select(i:Int){quick=false;tab=i}
    fun agent(){quick=false;route="agent"}
    fun edit(draft:Note?){
        quick=false
        parent=if(route=="read")"read" else ""
        fresh=draft==null
        noteId=when {
            draft==null -> store.create()
            draft.id<0 -> store.create(draft.title,draft.body).also { tell("已复制到我的文稿") }
            else -> draft.id
        }
        route="write"
    }
    fun read(draft:Note){quick=false;noteId=draft.id;store.view(LocalDate.now());route="read"}
    fun close(){
        if(route=="write"&&fresh&&note!=null&&!note.starred&&note.title.isEmpty()&&note.body.isEmpty())store.remove(note.id)
        fresh=false
        route=if(route=="write")parent else "";parent=""
    }
    BackHandler(quick||route.isNotEmpty()||tab!=0){when{quick->quick=false;route.isNotEmpty()->close();else->select(0)}}
    Box(Modifier.fillMaxSize()){
        if(route.isEmpty()){
            AnimatedContent(tab,modifier=Modifier.fillMaxSize().dockFrost(),transitionSpec={if(motion)(fadeIn(tween(200))+slideInHorizontally(tween(230)){if(targetState>initialState)it/16 else -it/16}) togetherWith fadeOut(tween(130)) else EnterTransition.None togetherWith ExitTransition.None},label="space") { index->
                Box(Modifier.fillMaxSize(),contentAlignment=Alignment.TopCenter){
                    state.SaveableStateProvider(index){
                        val frame=Modifier.widthIn(max=680.dp).fillMaxSize()
                        when(index){
                            0->DayPage(LocalDate.ofEpochDay(selectedDay),{selectedDay=it.toEpochDay()},store.tasks,store.notes,store::putTask,store::removeTask,::edit,::read,::agent,frame,onGallery={select(1)})
                            1->GalleryPage(store.notes,::read,store::star,{edit(null)},frame)
                            2->DeskPage(store.notes,::edit,::read,::agent,{select(1)},frame)
                            3->ProfilePage(store.prefs,store::setPrefs,store.tasks,store.views,{selectedDay=it.toEpochDay();select(0)},{route="lab"},frame)
                        }
                    }
                }
            }
            if(quick){
                Box(Modifier.fillMaxSize().background(Color.Black.copy(.11f)).clickable(interactionSource=null,indication=null){quick=false})
                QuickBubble({edit(null)},{select(1)},::agent,Modifier.align(Alignment.BottomCenter).padding(bottom=95.dp))
            }
            JellyDock(tab,::select,{quick=!quick},quick,Modifier.align(Alignment.BottomCenter).padding(bottom=26.dp))
        }else Box(Modifier.widthIn(max=780.dp).fillMaxSize().align(Alignment.TopCenter)){
            when(route){
                "lab"->NativeLab(::close)
                "agent"->LocalAssistant(store.views,::close){text->store.create("提纲 · ${LocalDate.now()}",text);tell("已加入文稿库")}
                else->if(note==null)LaunchedEffect(noteId){route=""} else key(note.id){
                    if(route=="read")ReadingPaper(note,store.prefs.fontSize,{store.star(note.id)},{edit(note)},::close,Modifier.fillMaxSize())
                    else WritingPad(note.title,note.body,
                        {title->store.update(note.id,title,store.notes.firstOrNull{it.id==note.id}?.body?:note.body)},
                        {body->store.update(note.id,store.notes.firstOrNull{it.id==note.id}?.title?:note.title,body)},
                        store.prefs.fontSize,store.saved,{store.star(note.id)},note.starred,{
                            exportId=note.id;export.launch(note.displayTitle.take(80).replace('/','_')+".md")
                        },::close,Modifier.fillMaxSize(),onLibrary={close();route="";select(1)})
                }
            }
        }
        SnackbarHost(host,Modifier.align(Alignment.BottomCenter).padding(bottom=if(route.isEmpty())98.dp else 15.dp).imePadding())
        store.error?.let{message->ConfirmLayer("还没有保存",message,"重试",store::retry,store::clearError)}
    }
}

@Composable private fun LocalAssistant(views: Map<LocalDate,Int>,back:()->Unit,save:(String)->Unit){
    val p=meanPalette();var draft by rememberSaveable{mutableStateOf("")};var run by rememberSaveable{mutableStateOf("")};var serial by rememberSaveable{mutableIntStateOf(0)}
    val scroll=rememberScrollState();val focus=LocalFocusManager.current
    val scopeForMenu=rememberCoroutineScope()
    val compact=LocalConfiguration.current.screenHeightDp<720
    fun send(text:String){if(text.isBlank())return;run=text.trim();draft="";serial++;focus.clearFocus()}
    LaunchedEffect(serial){scroll.scrollTo(0)}
    val choices=listOf("整理访谈提纲" to "核对原文", "看本周阅读数据" to "对比图表", "打开交互示例" to "排版预览", "安排阅读日程" to "检查冲突", "复习访谈摘录" to "随堂练习")
    fun home(){focus.clearFocus();run="";serial++}
    BackHandler(run.isNotEmpty()){home()}
    Column(Modifier.fillMaxSize().imePadding().padding(horizontal=18.dp)){
        Row(Modifier.fillMaxWidth().heightIn(min=56.dp),verticalAlignment=Alignment.CenterVertically){
            IconAction("back","返回",{if(run.isBlank())back() else home()})
            IconAction("lines","问题目录",{if(run.isBlank())scopeForMenu.launch{scroll.scrollTo(scroll.maxValue)} else home()})
            Spacer(Modifier.weight(1f))
            Text("Mean",fontSize=26.sp,fontFamily=mathFont());Text("  ·  Agent",fontSize=12.sp)
            Spacer(Modifier.weight(1f))
            IconAction("flask","交互示例",{send(choices[2].first)})
            IconAction("plus","新练习",{home();draft=""},Modifier.clip(CircleShape).background(p.wash).border(1.dp,p.hair,CircleShape))
        }
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).padding(vertical=if(compact)4.dp else 14.dp),verticalArrangement=Arrangement.Center){
            if(run.isBlank()){
                SleepingCat(Modifier.align(Alignment.CenterHorizontally).size(if(compact)132.dp else 168.dp,if(compact)68.dp else 88.dp),ribbon=true)
                Text("从哪里读起？",Modifier.align(Alignment.CenterHorizontally).padding(top=if(compact)4.dp else 10.dp),fontSize=if(compact)29.sp else 33.sp,lineHeight=if(compact)38.sp else 46.sp,fontFamily=song())
                Text("写下问题，或从下面挑一项。",color=p.muted,fontFamily=song(),fontSize=15.sp,modifier=Modifier.align(Alignment.CenterHorizontally).padding(top=5.dp,bottom=if(compact)12.dp else 26.dp))
                choices.forEachIndexed{i,(title,hint)->
                    HorizontalDivider(color=p.hair)
                    Row(Modifier.fillMaxWidth().heightIn(min=if(compact)46.dp else 55.dp).gelPress().clickable{send(title)}.padding(horizontal=6.dp),verticalAlignment=Alignment.CenterVertically){
                        Text("0${i+1}",color=p.sun,fontSize=13.sp,fontFamily=mathFont())
                        Text(title,Modifier.weight(1f).padding(horizontal=13.dp),fontSize=17.sp,fontFamily=song())
                        Text(hint,color=p.muted,fontSize=12.sp);MeanIcon("arrow",null,Modifier.padding(start=6.dp).size(16.dp),p.muted)
                    }
                }
                HorizontalDivider(color=p.hair)
            }else key(serial){
                when(choices.indexOfFirst{it.first==run}){
                    1->{
                        val today=LocalDate.now()
                        Text("近七天阅读",fontFamily=song(),fontSize=24.sp,modifier=Modifier.padding(bottom=18.dp))
                        ReadingChart(List(7){views[today.minusDays(6L-it)]?:0})
                    }
                    2->SafeLayoutSample()
                    3->ReadingPlanSample()
                    4->StudySample()
                    else->AgentRun(run,save,Modifier.fillMaxWidth())
                }
            }
        }
        PromptComposer(draft,{draft=it},{send(draft)},Modifier.fillMaxWidth());Text("本地演示 · 新提问将替换本轮练习",Modifier.align(Alignment.CenterHorizontally).padding(vertical=6.dp),fontSize=12.sp,color=p.muted)
    }
}
