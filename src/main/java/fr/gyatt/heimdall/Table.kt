package fr.gyatt.heimdall

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import org.json.JSONObject

val ink=Color(0xff0a111d)
val surface=Color(0xff152338)
val lighter=Color(0xff23354c)
val mint=Color(0xff79e6cf)
val lilac=Color(0xffc7b2fc)
val gold=Color(0xffffd990)
val quiet=Color(0xffb7c8db)
val gap=Arrangement.spacedBy(8.dp)
val shape=RoundedCornerShape(14.dp)
val colors=darkColorScheme(primary=mint,onPrimary=ink,surface=surface,background=ink,onSurface=Color.White)

class Table:ComponentActivity(){
    private val match by viewModels<Match>()
    override fun onCreate(savedInstanceState:Bundle?){
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(statusBarStyle=androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        setContent {
            MaterialTheme(colorScheme=colors){
                Surface(color=ink,modifier=Modifier.fillMaxSize()){
                    Box(Modifier.safeDrawingPadding()){
                        val v=match.view
                        if(v==null) Lobby(match) else Board(match,v)
                        if(match.busy.isNotEmpty()){
                            LinearProgressIndicator(Modifier.fillMaxWidth())
                            if(match.busy!="Resolving") Box(Modifier.fillMaxSize().background(ink.copy(.88f)),Alignment.Center){
                                Text(match.busy+"…",color=mint)
                            }
                        }
                        if(match.error.isNotBlank()) AlertDialog(onDismissRequest={match.error=""},title={Text("Couldn’t finish the move")},
                            text={Text(match.error+"\nYour last saved position is unchanged.")},
                            confirmButton={TextButton({match.error=""}){Text("Back to tables")}})
                    }
                }
            }
        }
    }
}

@Composable fun Label(s:String,color:Color=quiet,size:Int=14,bold:Boolean=false){
    Text(s,color=color,fontSize=size.sp,lineHeight=(size+5).sp,fontWeight=if(bold)FontWeight.Bold else FontWeight.Medium)
}
@Composable fun Tile(label:String,modifier:Modifier=Modifier,active:Boolean=false,accent:Color=mint,click:()->Unit){
    Box(modifier.background(if(active)accent else lighter,shape).clickable(onClick=click)
        .heightIn(min=48.dp).padding(horizontal=13.dp,vertical=10.dp),contentAlignment=Alignment.Center){
        Label(label,if(active)ink else Color.White,15,true)
    }
}
@Composable fun Pick(title:String,options:List<String>,index:Int,onChange:(Int)->Unit){
    var open by remember { mutableStateOf(false) }
    Box {
        Row(Modifier.fillMaxWidth().background(surface,shape).clickable{open=true}.padding(16.dp),
            verticalAlignment=Alignment.CenterVertically){
            Column(Modifier.weight(1f),Arrangement.spacedBy(4.dp)){
                Label(title)
                Label(options[index],Color.White,17,true)
            }
            Label("⌄",mint,22)
        }
        DropdownMenu(expanded=open,onDismissRequest={open=false}){
            options.forEachIndexed{i,name->
                DropdownMenuItem(text={Label(name,if(i==index)mint else Color.White,16)},onClick={open=false;onChange(i)})
            }
        }
    }
}
@Composable fun Lobby(m:Match){
    var corp by rememberSaveable {mutableStateOf(false)}
    var r by rememberSaveable {mutableIntStateOf(0)}
    var c by rememberSaveable {mutableIntStateOf(0)}
    val accent=if(corp)lilac else mint
    Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xff1d233d),ink,ink)))
        .verticalScroll(rememberScrollState()).padding(20.dp),Arrangement.spacedBy(12.dp)){
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(14.dp)){
            Image(painterResource(R.drawable.heimdall),null,Modifier.size(76.dp))
            Column { Label("Heimdall",Color.White,31,true);Label("Offline practice",accent,16) }
        }
        if(m.saves.isNotEmpty()){
            val last=m.saves.first()
            if(last.winner.isBlank()) Resume(last,m)
        }
        Spacer(Modifier.height(6.dp))
        Label("Choose your side",Color.White,20,true)
        Row(horizontalArrangement=gap){
            Tile("Runner",Modifier.weight(1f),!corp){corp=false}
            Tile("Corp",Modifier.weight(1f),corp,lilac){corp=true}
        }
        Label(if(corp)"Protect servers and score agendas against the Runner bot." else "Break through ice and steal agendas from the Corp bot.")
        Pick(if(corp)"Computer Runner" else "Your Runner",runners,r){r=it}
        Pick(if(corp)"Your Corp" else "Computer Corp",corps,c){c=it}
        Tile(if(corp)"Play as Corp" else "Play as Runner",Modifier.fillMaxWidth(),true,accent){m.newGame(r,c,corp)}
        val other=m.saves.drop(if(m.saves.firstOrNull()?.winner=="")1 else 0)
        if(other.isNotEmpty()){
            Label("Saved games",Color.White,19,true)
            other.forEach{Resume(it,m)}
        }
        Label("Games save on this phone after every move.",quiet,13)
    }
}
@Composable fun Resume(s:Save,m:Match){
    Column(Modifier.fillMaxWidth().background(surface,shape).clickable{m.play(s)}.padding(14.dp),Arrangement.spacedBy(4.dp)){
        val seat=if(s.asCorp)"Corp" else "Runner"
        Label(if(s.winner.isEmpty())"Resume as $seat   ·   Turn ${s.turn}" else "${s.winner} won   ·   Turn ${s.turn}",if(s.asCorp)lilac else mint,16,true)
        Label(runners[s.runner]+"  /  "+corps[s.corp])
    }
}

fun clean(text:String)=android.text.Html.fromHtml(text.replace("\n","<br>"),0).toString().trim()
    .replace("[Credits]","credits").replace("[Click]","a click").replace("[credit]"," cr").replace("[click]"," ↻ ").replace("[subroutine]","↳ ")
@Composable fun Score(p:JSONObject,isRunner:Boolean,you:Boolean){
    val color=if(isRunner)mint else lilac
    Row(Modifier.fillMaxWidth().padding(horizontal=5.dp,vertical=2.dp),horizontalArrangement=Arrangement.SpaceBetween){
        Label((if(isRunner)"Runner" else "Corp")+(if(you)" · You" else " · Bot"),color,14,true)
        Label("${p.optInt("credit")} cr",gold,14,true)
        Label("${p.optInt("click")} clicks",Color.White,14)
        Label("${p.optInt("agenda-point")} / 7",color,14,true)
    }
}
@Composable fun Face(c:JSONObject,color:Color,show:(JSONObject)->Unit){
    val title=c.txt("title")
    Column(Modifier.width(118.dp).heightIn(min=94.dp).background(surface,shape)
        .clickable{show(c)}.padding(10.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
        Box(Modifier.fillMaxWidth().height(3.dp).background(color,shape))
        Label(c.txt("type").ifEmpty{"Facedown"},color,12,true)
        Label(title.ifEmpty{"Unknown"},Color.White,14,true)
        val adv=c.optInt("advance-counter")
        val numbers=listOfNotNull(c.txt("cost").takeIf{it.isNotBlank()}?.let{"$it cr"},
            c.txt("strength").takeIf{it.isNotBlank()}?.let{"Str $it"},if(adv>0)"$adv adv" else null)
        if(numbers.isNotEmpty()) Label(numbers.joinToString(" · "),gold,12)
    }
}
@Composable fun Cards(title:String,cards:List<JSONObject>,color:Color,show:(JSONObject)->Unit){
    if(cards.isEmpty())return
    Label("$title  ·  ${cards.size}"+if(cards.size>3)"     Swipe for more →" else "",color,15,true)
    Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=gap){cards.forEach{Face(it,color,show)}}
}
@Composable fun Sheet(title:String,close:()->Unit,content:@Composable ColumnScope.()->Unit){
    Dialog(onDismissRequest=close){
        Column(Modifier.background(surface,shape).verticalScroll(rememberScrollState()).padding(16.dp),gap){
            Row(verticalAlignment=Alignment.CenterVertically){
                Text(title,Modifier.weight(1f),fontSize=19.sp,fontWeight=FontWeight.Bold,color=Color.White)
                TextButton(close){Text("Close")}
            }
            content()
        }
    }
}
@Composable fun Board(m:Match,v:JSONObject){
    val corp=v.optBoolean("asCorp")
    val hb=v.obj("hb")
    val me=v.obj("me")
    val you=if(corp)hb else me
    val accent=if(corp)lilac else mint
    val ops=v.items("actions")
    val log=v.lines("log").filterNot{it.contains("no further action")||it.contains("takes priority")}
    val step=v.obj("step")
    val prompt=v.obj("prompt")
    val run=v.obj("run")
    val ice=v.obj("ice")
    val bot=ops.firstOrNull()?.txt("group")=="step"
    val winner=v.txt("winner")
    var inspect by remember {mutableStateOf<JSONObject?>(null)}
    var history by remember {mutableStateOf(false)}
    val scroll=rememberScrollState()
    val serverScroll=rememberScrollState()
    fun act(a:JSONObject){inspect=null;m.move(a)}
    val show:(JSONObject)->Unit={inspect=it}
    BackHandler { m.home() }
    LaunchedEffect(v){
        scroll.scrollTo(0)
        if(run.txt("name").startsWith("Server "))serverScroll.scrollTo(serverScroll.maxValue)
    }
    val config=LocalConfiguration.current
    val landscape=config.screenWidthDp>config.screenHeightDp
    val header: @Composable ()->Unit = {
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){
            TextButton({m.home()}){Text("‹ Games")}
            Label(if(v.optInt("turn")==0)"Opening" else "Turn "+v.optInt("turn"),Color.White,16,true)
            TextButton({m.undo()},enabled=v.optInt("version")>0){Text("Undo")}
            TextButton({history=true}){Text("Log")}
        }
        Score(hb,false,corp)
        Score(me,true,!corp)
        val tags=me.obj("tag").optInt("total")
        if(tags>0||me.optInt("brain-damage")>0)Label("Runner · $tags tags · ${me.optInt("brain-damage")} core damage",gold,13,true)
        Spacer(Modifier.height(6.dp))
    }
    val decision: @Composable ()->Unit = {
            Column(Modifier.fillMaxWidth().background(surface,shape).padding(12.dp),gap){
                val title=when {
                    winner!="" -> "$winner won"
                    bot -> if(corp)"Computer Runner" else "Computer Corp"
                    prompt.txt("msg")!="" -> clean(prompt.txt("msg"))
                    run.txt("name")!="" -> run.txt("name")+" · "+run.txt("phase").replace('-',' ')
                    you.optInt("click")==0 -> "Finish your turn"
                    else -> if(corp)"Your turn · Corp" else "Your turn · Runner"
                }
                Label(title,accent,18,true)
                val details=when{
                    winner!=""->v.txt("reason")
                    step.lines("lines").isNotEmpty()->step.lines("lines").joinToString("\n")
                    step.optBoolean("draw")->"The Corp drew a card."
                    else -> log.lastOrNull().orEmpty()
                }
                if(details.isNotBlank())Label(clean(details),Color.White,14)
                if(ice.txt("title").isNotEmpty()){
                    Label(ice.txt("title")+" · Strength "+ice.txt("current-strength").ifEmpty{ice.txt("strength")},lilac,16,true)
                    ice.items("arrows").forEach{ Label((if(it.optBoolean("broken")||it.optBoolean("fired"))"✓ " else "↳ ")+clean(it.txt("text")),quiet) }
                }
                val accessed=prompt.obj("access")
                if(accessed.txt("title").isNotEmpty()){
                    Label(accessed.txt("title"),gold,16,true)
                    Label(clean(accessed.txt("text")))
                }
                val choices=ops.filter{it.txt("group")!="play"&&it.txt("group")!="run"}
                FlowRow(horizontalArrangement=gap,verticalArrangement=gap){
                    choices.forEach{a->
                        Tile(clean(a.txt("text")),active=a==choices.firstOrNull() && (bot||choices.size==1||a.txt("text")=="Keep"),accent=accent){act(a)}
                    }
                    if(bot&&corp) Tile("Skip to decision"){m.move(ops.first(),true)}
                    if(winner!="") Tile("Back to games",active=true){m.home()}
                }
                if(ops.any{it.txt("group")=="play"})Label("Tap a card in your hand to play or install it.",quiet,13)
            }
            val exposed=v.obj("exposed")
            if(exposed.obj("card").txt("title")!="")Tile("Exposed · "+exposed.obj("card").txt("title")){show(exposed.obj("card"))}
    }
    val field: @Composable ()->Unit = {
            val servers=v.obj("servers")
            Label(if(servers.length()>3)"Servers  ·  ${servers.length()}     Swipe for remotes →" else "Servers",lilac,16,true)
            Row(Modifier.horizontalScroll(serverScroll),horizontalArrangement=gap){
                servers.keys().asSequence().toList().sortedBy{listOf("HQ","R&D","Archives").indexOf(it).let{n->if(n<0)3 else n}}.forEach { name->
                    val server=servers.obj(name)
                    val runOp=ops.find{it.txt("text")==name&&it.txt("group") in listOf("run","choice")}
                    Column(Modifier.width(121.dp).background(Color(0xff211f36),shape).padding(6.dp),gap){
                        Tile((if(runOp?.txt("group")=="run")"Run " else "")+name,Modifier.fillMaxWidth(),runOp!=null,lilac){
                            if(runOp!=null)act(runOp) else history=true
                        }
                        val count=when(name){"HQ"->hb.txt("hand-count");"R&D"->hb.txt("deck-count");"Archives"->hb.items("discard").size.toString();else->""}
                        if(count!="")Label("$count cards",quiet,13)
                        server.items("root").forEach{Face(it,lilac,show)}
                        val barriers=server.items("ice")
                        if(barriers.isEmpty())Label("No ice",quiet,13)
                        barriers.forEachIndexed{i,card->
                            Column(Modifier.fillMaxWidth().background(lighter,shape).clickable{show(card)}.padding(9.dp)){
                                Label("Ice ${i+1}",lilac,12)
                                Label(card.txt("title").ifEmpty{"Unrezzed"},Color.White,14,true)
                            }
                        }
                    }
                }
            }
            Cards("Installed",me.items("rig"),mint,show)
            Cards("Runner score",me.items("scored"),mint,show)
            Cards("Corp score",hb.items("scored"),lilac,show)
            Cards("Archives",hb.items("discard"),lilac,show)
            Cards("Heap",me.items("discard"),mint,show)
            Cards("Identities",listOf(me.obj("identity"),hb.obj("identity")),quiet,show)
            Label("Runner stack · ${me.optInt("deck-count")}    Grip · ${me.optInt("hand-count")}",quiet)
    }
    val hand: @Composable ()->Unit = {
        Column(Modifier.fillMaxWidth().padding(vertical=7.dp),Arrangement.spacedBy(5.dp)){
            Cards(if(corp)"Your HQ" else "Your grip",you.items("hand"),accent,show)
        }
    }
    if(landscape){
        Row(Modifier.fillMaxSize().padding(horizontal=10.dp),horizontalArrangement=Arrangement.spacedBy(14.dp)){
            Column(Modifier.weight(.43f)){
                header()
                Column(Modifier.verticalScroll(scroll),gap){ decision() }
            }
            Column(Modifier.weight(.57f)){
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),gap){field()}
                Box(Modifier.heightIn(max=(config.screenHeightDp*.42f).dp).verticalScroll(rememberScrollState())){hand()}
            }
        }
    }else{
        Column(Modifier.fillMaxSize().padding(horizontal=12.dp)){
            header()
            Column(Modifier.weight(1f).verticalScroll(scroll),gap){
                decision()
                field()
            }
            Box(Modifier.heightIn(max=(config.screenHeightDp*.32f).dp).verticalScroll(rememberScrollState())){hand()}
        }
    }
    if(history)Sheet("Game log",{history=false}){
        log.asReversed().forEach{Label(clean(it),Color.White,15);HorizontalDivider(color=lighter)}
    }
    inspect?.let{card->
        Sheet(card.txt("title").ifEmpty{"Facedown card"},{inspect=null}){
            Label((listOf(card.txt("type"))+card.lines("subtypes")).joinToString(" · "),accent,15,true)
            if(card.txt("cost")!="")Label("Cost ${card.txt("cost")} credits"+if(card.txt("strength")=="")"" else " · Strength ${card.txt("strength")}",gold)
            Label(clean(card.txt("text")),Color.White,16)
            if(card.obj("counter").length()>0) Label("Counters · "+card.obj("counter").toString())
            val available=ops.filter{it.txt("cid").isNotEmpty()&&it.txt("cid")==card.txt("cid")}
            available.forEach{a->Tile(clean(a.txt("text")),Modifier.fillMaxWidth(),true,accent){act(a)}}
            if(available.isEmpty())Label("No actions available for this card right now.")
        }
    }
}
