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
import androidx.compose.ui.graphics.Brush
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
    val note=store.notes.firstOrNull{it.id==noteId}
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
    fun edit(draft:Note?){quick=false;parent=if(route=="read")"read" else "";fresh=draft==null;noteId=draft?.id?:store.create();route="write"}
    fun read(draft:Note){quick=false;noteId=draft.id;store.view(LocalDate.now());route="read"}
    fun close(){
        if(route=="write"&&fresh&&note!=null&&!note.starred&&note.title.isEmpty()&&note.body.isEmpty())store.remove(note.id)
        fresh=false
        route=if(route=="write")parent else "";parent=""
    }
    BackHandler(quick||route.isNotEmpty()||tab!=0){when{quick->quick=false;route.isNotEmpty()->close();else->select(0)}}
    Box(Modifier.fillMaxSize()){
        if(route.isEmpty()){
            AnimatedContent(tab,transitionSpec={if(motion)(fadeIn(tween(200))+slideInHorizontally(tween(230)){if(targetState>initialState)it/16 else -it/16}) togetherWith fadeOut(tween(130)) else EnterTransition.None togetherWith ExitTransition.None},label="space") { index->
                Box(Modifier.fillMaxSize(),contentAlignment=Alignment.TopCenter){
                    state.SaveableStateProvider(index){
                        val frame=Modifier.widthIn(max=680.dp).fillMaxSize()
                        when(index){
                            0->DayPage(LocalDate.ofEpochDay(selectedDay),{selectedDay=it.toEpochDay()},store.tasks,store.notes,store::putTask,store::removeTask,::edit,::read,::agent,frame)
                            1->LibraryPage(store.notes,::read,store::star,{edit(null)},frame)
                            2->DeskPage(store.notes,::edit,::read,::agent,{select(1)},frame)
                            3->ProfilePage(store.prefs,store::setPrefs,store.tasks,store.views,{selectedDay=it.toEpochDay();select(0)},{route="lab"},frame)
                        }
                    }
                }
            }
            val paper=meanPalette().bg
            Spacer(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(116.dp).background(
                Brush.verticalGradient(0f to Color.Transparent,.36f to paper.copy(.77f),1f to paper)))
            if(quick){
                Box(Modifier.fillMaxSize().background(Color.Black.copy(.11f)).clickable(interactionSource=null,indication=null){quick=false})
                QuickBubble({edit(null)},{select(1)},::agent,Modifier.align(Alignment.BottomCenter).padding(bottom=95.dp))
            }
            JellyDock(tab,::select,{quick=!quick},quick,Modifier.align(Alignment.BottomCenter).padding(bottom=26.dp))
        }else Box(Modifier.widthIn(max=780.dp).fillMaxSize().align(Alignment.TopCenter)){
            when(route){
                "lab"->NativeLab(::close)
                "agent"->LocalAssistant(::close){text->store.create("提纲 · ${LocalDate.now()}",text);tell("已加入文稿库")}
                else->if(note==null)LaunchedEffect(noteId){route=""} else key(note.id){
                    if(route=="read")ReadingPaper(note,store.prefs.fontSize,{store.star(note.id)},{edit(note)},::close,Modifier.fillMaxSize())
                    else WritingPad(note.title,note.body,
                        {title->store.update(note.id,title,store.notes.firstOrNull{it.id==note.id}?.body?:note.body)},
                        {body->store.update(note.id,store.notes.firstOrNull{it.id==note.id}?.title?:note.title,body)},
                        store.prefs.fontSize,store.saved,{store.star(note.id)},note.starred,{
                            exportId=note.id;export.launch(note.displayTitle.take(80).replace('/','_')+".md")
                        },::close,Modifier.fillMaxSize())
                }
            }
        }
        SnackbarHost(host,Modifier.align(Alignment.BottomCenter).padding(bottom=if(route.isEmpty())98.dp else 15.dp).imePadding())
        store.error?.let{message->ConfirmLayer("还没有保存",message,"重试",store::retry,store::clearError)}
    }
}

@Composable private fun LibraryPage(notes:List<Note>,open:(Note)->Unit,star:(Long)->Unit,add:()->Unit,modifier:Modifier){
    val p=meanPalette();var q by rememberSaveable{mutableStateOf("")};var only by rememberSaveable{mutableStateOf(false)}
    val matches=remember(q,only,notes){notes.matching(q,only)}
    LazyColumn(modifier.imePadding(),contentPadding=PaddingValues(start=20.dp,end=20.dp,top=24.dp,bottom=132.dp),verticalArrangement=Arrangement.spacedBy(17.dp)){
        item{Row(verticalAlignment=Alignment.CenterVertically){Text("收藏",fontFamily=song(),fontSize=40.sp,modifier=Modifier.weight(1f));IconAction("pen","新建文稿",add)}}
        item{SearchBox(q,{q=it},"搜标题或正文")}
        item{Segment(listOf("全部文稿  ${notes.size}","已收藏  ${notes.count{it.starred}}"),if(only)1 else 0,{only=it==1},Modifier.fillMaxWidth())}
        item{NoteShelf(matches,open,{star(it.id)})}
        if(matches.isEmpty())item{Column(Modifier.fillMaxWidth(),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(12.dp)){
            Text(when{q.isNotBlank()->"换个词再找找";only->"在阅读时轻点书签，就能留在这里。";else->"记下今天想留下的一句话。"},color=p.muted,fontFamily=song())
            MeanButton(if(q.isNotEmpty()||only)"查看全部" else "写一篇",{if(q.isNotEmpty()||only){q="";only=false}else add()})
        }}
    }
}

@Composable private fun LocalAssistant(back:()->Unit,save:(String)->Unit){
    val p=meanPalette();var draft by rememberSaveable{mutableStateOf("")};var run by rememberSaveable{mutableStateOf("")};var serial by rememberSaveable{mutableIntStateOf(0)}
    val scroll=rememberScrollState();val focus=LocalFocusManager.current
    fun send(text:String){if(text.isBlank())return;run=text.trim();draft="";serial++;focus.clearFocus()}
    LaunchedEffect(serial){scroll.scrollTo(0)}
    Column(Modifier.fillMaxSize().imePadding().padding(horizontal=16.dp)){
        Row(Modifier.fillMaxWidth().heightIn(min=54.dp),verticalAlignment=Alignment.CenterVertically){
            IconAction("back","返回",back);Spacer(Modifier.weight(1f));Text("Mean · Agent",fontSize=23.sp,fontFamily=song());Spacer(Modifier.weight(1f));IconAction("plus","新练习",{run="";serial++})
        }
        Column(Modifier.weight(1f).verticalScroll(scroll).padding(vertical=20.dp),verticalArrangement=Arrangement.spacedBy(14.dp)){
            if(run.isBlank()){
                SleepingCat(Modifier.align(Alignment.CenterHorizontally).padding(top=32.dp));Text("从哪里读起？",Modifier.align(Alignment.CenterHorizontally),fontSize=32.sp,fontFamily=song())
                Text("使用内置资料演练整理过程，不会上传你的文字。",color=p.muted,fontSize=14.sp,modifier=Modifier.align(Alignment.CenterHorizontally))
                Spacer(Modifier.height(14.dp))
                listOf("整理访谈提纲","做一份阅读笔记").forEachIndexed{i,t->HorizontalDivider(color=p.hair);Row(Modifier.fillMaxWidth().gelPress().clickable{send(t)}.padding(10.dp),verticalAlignment=Alignment.CenterVertically){Text("0${i+1}",color=p.sun,fontFamily=mathFont());Text(t,Modifier.weight(1f).padding(horizontal=16.dp),fontSize=18.sp,fontFamily=song());MeanIcon("arrow",null)}}
            }else key(serial){AgentRun(run,save,Modifier.fillMaxWidth())}
        }
        PromptComposer(draft,{draft=it},{send(draft)},Modifier.fillMaxWidth());Text("本地演示 · 新提问将替换本轮练习",Modifier.align(Alignment.CenterHorizontally).padding(vertical=6.dp),fontSize=12.sp,color=p.muted)
    }
}
