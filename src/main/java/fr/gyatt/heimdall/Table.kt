package fr.gyatt.heimdall

import android.os.Bundle
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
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
    private val prints by viewModels<Prints>()
    private val match by viewModels<Match>()
    override fun onCreate(savedInstanceState:Bundle?){
        super.onCreate(savedInstanceState)
        Decks.load(application)
        val match=this.match
        val prints=this.prints
        enableEdgeToEdge(statusBarStyle=androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        setContent {
            MaterialTheme(colorScheme=colors){
                Surface(color=ink,modifier=Modifier.fillMaxSize()){
                    Box(Modifier.safeDrawingPadding()){
                        val v=match.view
                        if(v==null) Lobby(match,prints) else Board(match,v)
                        if(match.busy.isNotEmpty() && match.busy!="Resolving"){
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
    Box(modifier.clip(shape).background(if(active)accent else lighter).clickable(role=Role.Button,onClick=click)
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
@Composable fun Lobby(m:Match,p:Prints){
    var library by rememberSaveable {mutableStateOf(false)}
    var corp by rememberSaveable {mutableStateOf(false)}
    var rk by rememberSaveable {mutableIntStateOf(0)}
    var ck by rememberSaveable {mutableIntStateOf(0)}
    var decks by rememberSaveable {mutableStateOf(false)}
    var guide by rememberSaveable {mutableStateOf(false)}
    val r=Decks.runners.indexOfFirst{it.getInt("key")==rk}.coerceAtLeast(0)
    val c=Decks.corps.indexOfFirst{it.getInt("key")==ck}.coerceAtLeast(0)
    val runners=Decks.runners.map(Decks::name)
    val corps=Decks.corps.map(Decks::name)
    val accent=if(corp)lilac else mint
    Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xff1d233d),ink,ink)))
        .verticalScroll(rememberScrollState()).padding(20.dp),Arrangement.spacedBy(12.dp)){
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(14.dp)){
            Image(painterResource(R.drawable.heimdall),null,Modifier.size(76.dp))
            Column { Label("Heimdall",Color.White,31,true);Label("Offline practice",accent,16) }
        }
        Row(Modifier.fillMaxWidth().clip(shape).background(surface).clickable{library=true}.padding(14.dp),verticalAlignment=Alignment.CenterVertically){
            Column(Modifier.weight(1f)){
                Label("Card scans",Color.White,16,true)
                Label(if(p.running)p.status else "${p.saved} of ${p.codes.size} saved offline",quiet,13)
            }
            Label(if(p.running)"Progress  ›" else if(p.saved<p.codes.size)"Download  ↓" else "Ready  ✓",mint,15,true)
        }
        if(library)Sheet("Card scans",{library=false}){PrintSettings(p,r,c)}
        if(decks)DeckManager(r,c,corp){d->
            decks=false
            if(d!=null){
                if(d.txt("side")=="runner")rk=d.getInt("key") else ck=d.getInt("key")
            }
        }
        if(guide)Guide{guide=false}
        Row(horizontalArrangement=gap){
            Tile("Deck builder",Modifier.weight(1f)){decks=true}
            Tile("How to play",Modifier.weight(1f)){guide=true}
        }
        if(m.saves.isNotEmpty()){
            val last=m.saves.first()
            if(last.winner.isBlank()) Resume(last,m)
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment=Alignment.CenterVertically){
            Box(Modifier.weight(1f)){Label("Choose your side",Color.White,19,true)}
            TextButton({rk=Decks.runners.random().getInt("key");ck=Decks.corps.random().getInt("key");corp=kotlin.random.Random.nextBoolean()}){Text("Shuffle matchup")}
        }
        Row(horizontalArrangement=gap){
            Tile("Runner",Modifier.weight(1f),!corp){corp=false}
            Tile("Corp",Modifier.weight(1f),corp,lilac){corp=true}
        }
        Label(if(corp)"Protect servers and score agendas against the Runner bot." else "Break through ice and steal agendas from the Corp bot.")
        Pick(if(corp)"Computer Runner" else "Your Runner",runners,r){rk=Decks.runners[it].getInt("key")}
        Pick(if(corp)"Your Corp" else "Computer Corp",corps,c){ck=Decks.corps[it].getInt("key")}
        Tile(if(corp)"Play as Corp" else "Play as Runner",Modifier.fillMaxWidth(),true,accent){m.newGame(Decks.runners[r].getInt("key"),Decks.corps[c].getInt("key"),corp)}
        val other=m.saves.drop(if(m.saves.firstOrNull()?.winner=="")1 else 0)
        if(other.isNotEmpty()){
            Label("Saved games",Color.White,19,true)
            other.forEach{Resume(it,m)}
        }
        Label("Games save on this phone after every move.",quiet,13)
    }
}
@Composable fun Resume(s:Save,m:Match){
    var ask by rememberSaveable(s.id){mutableStateOf(false)}
    if(ask)AlertDialog(onDismissRequest={ask=false},
        title={Text("Which NEXT Design setup did you use?")},
        text={Text("This older save uses an imported deck. Version 0.2 required a manual HQ refill. Version 0.3 refilled automatically. Your choice is saved after a successful replay.")},
        confirmButton={TextButton({ask=false;m.play(s.copy(rules=1))}){Text("0.3 · Automatic")}},
        dismissButton={TextButton({ask=false;m.play(s.copy(rules=0))}){Text("0.2 · Manual")}})
    Column(Modifier.fillMaxWidth().background(surface,shape).clickable{if(s.rules<0)ask=true else m.play(s)}.padding(14.dp),Arrangement.spacedBy(4.dp)){
        val seat=if(s.asCorp)"Corp" else "Runner"
        Label(if(s.winner.isEmpty())"Resume as $seat   ·   Turn ${s.turn}" else "${s.winner} won   ·   Turn ${s.turn}",if(s.asCorp)lilac else mint,16,true)
        Label(Decks.name(Decks.find(true,s.runner))+"  /  "+Decks.name(Decks.find(false,s.corp)))
    }
}

fun clean(text:String)=android.text.Html.fromHtml(text.replace("\n","<br>"),0).toString().trim()
    .replace("[Credits]","credits").replace("[Click]","a click").replace("[credit]"," cr").replace("[click]"," ↻ ").replace("[subroutine]","↳ ")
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
