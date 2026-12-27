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


private val cardShape=RoundedCornerShape(10.dp)
private val peach=Color(0xffffad8b)
private val slate=Color(0xff19293f)
private typealias Card=JSONObject
private fun List<Card>.forCard(c:Card)=filter{it.txt("cid").isNotEmpty()&&it.txt("cid")==c.txt("cid")}
private fun Card.title()=txt("title").ifEmpty{"Facedown"}
private fun Card.color()=when(txt("type")){
    "Event","Operation"->gold
    "Hardware","Upgrade"->peach
    "Program","Asset"->mint
    "ICE","Resource"->lilac
    else->quiet
}
@Composable private fun Small(s:String,color:Color=quiet,max:Int=1,bold:Boolean=false,size:Int=13){
    Text(s,fontSize=size.sp,lineHeight=(size+3).sp,maxLines=max,overflow=TextOverflow.Ellipsis,color=color,
        fontWeight=if(bold)FontWeight.Bold else FontWeight.Medium)
}
@Composable private fun Seal(color:Color,kind:Int,modifier:Modifier){
    Canvas(modifier){
        val w=size.width
        val h=size.height
        val d=minOf(w,h)
        val paint=Stroke(d*.046f)
        if(kind==0){
            drawCircle(color,d*.41f,style=paint)
            drawCircle(color,d*.25f,style=paint)
            drawLine(color,Offset(w*.25f,h*.83f),Offset(w*.74f,h*.16f),d*.055f)
        }else if(kind==1){
            val p=Path().apply{moveTo(w*.28f,h*.32f);lineTo(w*.5f,h*.08f);lineTo(w*.76f,h*.31f);lineTo(w*.76f,h*.68f);lineTo(w*.5f,h*.93f);lineTo(w*.24f,h*.68f)}
            drawPath(p,color,style=Stroke(d*.1f))
            drawLine(color,Offset(w*.27f,h*.31f),Offset(w*.56f,h*.61f),d*.08f)
        }else{
            repeat(3){i->
                val y=h*(.12f+.21f*i)
                val p=Path().apply{moveTo(w*.09f,y+h*.17f);lineTo(w*.5f,y);lineTo(w*.91f,y+h*.17f);lineTo(w*.5f,y+h*.35f);close()}
                drawPath(p,color,style=paint)
            }
        }
    }
}
@Composable private fun Standing(p:Card,runner:Boolean,you:Boolean,inspect:(Card)->Unit){
    val color=if(runner)mint else lilac
    val id=p.obj("identity")
    Row(Modifier.fillMaxWidth().clip(cardShape).background(if(you)color.copy(.10f) else surface)
        .clickable{inspect(id)}.padding(9.dp,5.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=gap){
        Box(Modifier.size(29.dp,34.dp).clip(RoundedCornerShape(4.dp)).background(color.copy(.14f)),Alignment.Center){
            Seal(color,if(runner)0 else 2,Modifier.size(20.dp))
            Art(id.txt("printing"),Modifier.fillMaxSize())
        }
        Column(Modifier.weight(1f)){
            Small((if(runner)"Runner" else "Corp")+(if(you)" · You" else " · Bot"),color,bold=true,size=14)
            val short=id.title().substringBefore(':').replace("Rielle \"Kit\" Peddler","Kit")
            Small(short,quiet,size=12)
        }
        Row(Modifier.width(58.dp),verticalAlignment=Alignment.CenterVertically){
            Seal(gold,1,Modifier.size(21.dp))
            Label(p.txt("credit"),gold,18,true)
        }
        Row(Modifier.width(43.dp),verticalAlignment=Alignment.CenterVertically){
            Seal(mint,0,Modifier.size(20.dp))
            Label(" "+p.txt("click"),Color.White,17,true)
        }
        Column(horizontalAlignment=Alignment.End){
            Small("${p.optInt("agenda-point")} / 7",color,bold=true)
            Row(horizontalArrangement=Arrangement.spacedBy(2.dp)){
                repeat(7){Box(Modifier.size(5.dp,4.dp).background(if(it<p.optInt("agenda-point"))color else Color(0xff526075)))}
            }
        }
    }
}
@Composable private fun StackCard(c:Card,ops:List<Card>,modifier:Modifier,show:(Card)->Unit,act:(Card)->Unit,compact:Boolean=false){
    val applicable=ops.forCard(c)
    val color=c.color()
    val action=if(applicable.size>1)"Options" else when(applicable.firstOrNull()?.txt("group")){
        "play"->if(c.txt("type") in listOf("Event","Operation"))"Play" else "Install"
        "choice"->"Choose"
        "ability"->"Use"
        else->"View"
    }
    val legal=applicable.isNotEmpty()
    Column(modifier.clip(cardShape).background(slate).border(1.dp,if(legal)mint else Color(0xff36445a),cardShape)
        ,horizontalAlignment=Alignment.CenterHorizontally){
        Column(Modifier.fillMaxWidth().clickable(role=Role.Button,onClickLabel="Read "+c.title()){show(c)},horizontalAlignment=Alignment.CenterHorizontally){
        Box(Modifier.fillMaxWidth().height(if(compact)32.dp else 48.dp)
            .background(Brush.linearGradient(listOf(color.copy(.25f),color.copy(.05f)))),Alignment.Center){
            Seal(color.copy(.8f),2,Modifier.size(27.dp))
            Art(c.txt("printing"),Modifier.fillMaxSize())
            if(c.txt("cost").isNotEmpty()){
                Box(Modifier.align(Alignment.TopStart).background(ink.copy(.93f),RoundedCornerShape(bottomEnd=8.dp)).padding(5.dp,2.dp)){
                    Small(c.txt("cost")+" cr",gold,bold=true,size=12)
                }
            }
        }
        Box(Modifier.height(40.dp).padding(horizontal=3.dp),Alignment.Center){
            Text(c.title(),color=Color.White,fontSize=12.sp,lineHeight=14.sp,maxLines=2,overflow=TextOverflow.Ellipsis,fontWeight=FontWeight.Bold,textAlign=TextAlign.Center)
        }
        }
        Box(Modifier.fillMaxWidth().background(if(legal)mint else lighter).height(48.dp)
            .clickable(role=Role.Button,onClickLabel=action+" "+c.title()){
                if(applicable.size==1)act(applicable[0]) else show(c)
            },Alignment.Center){
            Small(action,if(legal)ink else quiet,bold=true,size=12)
        }
    }
}
@Composable private fun Strip(cards:List<Card>,ops:List<Card>,show:(Card)->Unit,act:(Card)->Unit,compact:Boolean=false){
    if(cards.isEmpty())return
    BoxWithConstraints(Modifier.fillMaxWidth()){
        val width=((maxWidth-24.dp)/5).coerceIn(68.dp,96.dp)
        Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){
            cards.forEachIndexed{i,c->key(c.txt("cid"),c.title(),i){StackCard(c,ops,Modifier.width(width),show,act,compact)}}
        }
    }
}
@Composable private fun ServerField(v:Card,ops:List<Card>,show:(Card)->Unit,open:(String)->Unit,act:(Card)->Unit){
    val servers=v.obj("servers")
    val names=servers.keys().asSequence().sortedBy{when(it){"HQ"->0;"R&D"->1;"Archives"->2;else->3+(it.substringAfterLast(" ").toIntOrNull()?:1)}}.toList()
    val active=v.obj("run").txt("name")
    val scroll=rememberScrollState()
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
        Small(if(ops.any{it.txt("group")=="run"})"Run a server" else "Servers",lilac,bold=true,size=15)
        if(names.size>4)Small("Swipe for more →")
    }
    BoxWithConstraints(Modifier.fillMaxWidth()){
        val slots=(maxWidth.value/88).toInt().coerceAtLeast(3).coerceAtMost(names.size)
        val width=if(names.size>slots)((maxWidth+6.dp)/(slots+.35f)-6.dp) else (maxWidth-((slots-1)*6).dp)/slots
        val pixels=with(LocalDensity.current){(width+6.dp).roundToPx()}
        val focus=names.find{name->
            val server=servers.obj(name)
            (server.items("ice")+server.items("root")).any{c->ops.forCard(c).any{it.txt("group")=="choice"}}
        }?:active
        LaunchedEffect(focus){if(focus!="")scroll.scrollTo((names.indexOf(focus)-1).coerceAtLeast(0)*pixels)}
        val hasIce=names.any{servers.obj(it).items("ice").isNotEmpty()}
        Row(Modifier.horizontalScroll(scroll),horizontalArrangement=Arrangement.spacedBy(6.dp)){
            for(name in names){
                val space=servers.obj(name)
                val ice=space.items("ice")
                val root=space.items("root")
                val serverOp=ops.find{it.txt("text")==name&&it.txt("group") in listOf("run","choice")}
                val targets=(ice+root).flatMap{card->ops.forCard(card).filter{it.txt("group")=="choice"}}
                val target=targets.isNotEmpty()
                val tint=if(active==name||target)gold else lilac
                val contents=when(name){
                    "HQ"->v.obj("hb").txt("hand-count")+" cards"
                    "R&D"->v.obj("hb").txt("deck-count")+" cards"
                    "Archives"->v.obj("hb").items("discard").size.toString()+" cards"
                    else->root.firstOrNull()?.let{c->if(c.optInt("advance-counter")>0)"${c.optInt("advance-counter")} adv" else c.title()}?:"Empty"
                }
                Column(Modifier.width(width).clip(cardShape).background(Brush.verticalGradient(listOf(Color(0xff342f50),Color(0xff1a2034))))
                    .border(1.dp,if(target||name==active)tint else Color(0xff464464),cardShape)){
                    Column(Modifier.fillMaxWidth().clickable(role=Role.Button,onClickLabel="Inspect $name"){open(name)}.padding(5.dp,7.dp),horizontalAlignment=Alignment.CenterHorizontally){
                        Small(name,tint,bold=true,size=15)
                        Small(contents+if(root.size>1)" +${root.size-1}" else "",Color.White,size=12)
                        Spacer(Modifier.height(3.dp))
                        Small(if(ice.isEmpty())"No ice" else "${ice.size} ice",if(ice.isEmpty())quiet else gold,bold=true,size=13)
                        if(hasIce)Small(if(ice.isEmpty())" " else ice.first().txt("title").ifEmpty{"Unrezzed"},quiet,size=12)
                    }
                    Box(Modifier.fillMaxWidth().background(if(serverOp!=null)mint else if(target)gold else lighter)
                        .clickable(role=Role.Button){if(serverOp!=null)act(serverOp) else if(targets.size==1)act(targets.first()) else open(name)}.height(48.dp),Alignment.Center){
                        Small(when(serverOp?.txt("group")){"run"->"Run ›";"choice"->"Choose";else->if(target)"Select" else "Inspect"},if(serverOp!=null||target)ink else quiet,bold=true,size=14)
                    }
                }
            }
        }
    }
}
@Composable private fun Decision(v:Card,ops:List<Card>,latest:String,act:(Card)->Unit,skip:()->Unit,
                                  pop:(String)->Unit,show:(Card)->Unit){
    val corp=v.optBoolean("asCorp")
    val step=ops.firstOrNull()?.txt("group")=="step"
    val winner=v.txt("winner")
    val q=v.obj("prompt")
    val r=v.obj("run")
    val ice=v.obj("ice")
    val access=q.obj("access")
    val turn=when{
        winner!=""->"$winner won"
        step->if(corp)"Runner’s move" else "Corp’s move"
        q.txt("msg")!=""->clean(q.txt("msg"))
        ice.txt("title")!=""->ice.title()+" · Str "+ice.txt("current-strength").ifEmpty{ice.txt("strength")}
        r.txt("name")!=""->r.txt("name")+" · "+r.txt("phase").replace('-',' ')
        ops.any{it.txt("text")=="End turn"}->"Out of clicks"
        else->"Your move"
    }
    val choices=ops.filter{it.txt("group") !in listOf("run","play")}
    val encounter=ice.txt("title")!=""&&ops.any{it.txt("group")=="fire"}
    val many=choices.size>4||choices.sumOf{it.txt("text").length}>68||encounter&&choices.size>1
    val immediate=if(many)choices.filter{it.txt("group") in listOf("base","move","leave","step","skip")}.take(2) else choices
    Column(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(Color(0xff183448),surface)),shape)
        .padding(11.dp,9.dp),Arrangement.spacedBy(6.dp)){
        Label(turn,if(step)lilac else Color.White,16,true)
        if(step||winner!="") Label(if(winner!="")v.txt("reason") else latest,Color.White,14)
        if(encounter)Tile(if(many)"Break or resolve ›" else "Resolve unbroken",active=true,accent=if(many)mint else peach){if(many)pop("Actions") else act(choices.first())}
        if(encounter){
            ice.items("arrows").forEach{
                val done=it.optBoolean("broken")||it.optBoolean("fired")
                Small((if(done)"✓ " else "↳ ")+clean(it.txt("text")),if(done)quiet else gold,3)
            }
        }
        
        if(ops.any{it.txt("group")=="choice"&&it.txt("cid").isNotEmpty()}&&many)
            Small("Tap a highlighted card or open the choices.",quiet,2)
        FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp),verticalArrangement=Arrangement.spacedBy(5.dp)){
            if(many&&!encounter)Tile(if(choices.any{it.txt("group")=="choice"})"Choices (${choices.size})" else "Actions (${choices.size})",active=true){pop("Actions")}
            for(op in immediate.filterNot{encounter&&it.txt("group")=="fire"}){
                val label=when(op.txt("text")){
                    "Gain 1 credit"->"+1 credit"
                    "Skip to decision"->"Skip to me"
                    "Resolve remaining arrows"->"Resolve unbroken"
                    else->clean(op.txt("text"))
                }
                Tile(label,active=label in listOf("Keep","Next","End turn","Steal")||immediate.size==1,
                    accent=if(op.txt("group")=="fire")peach else mint){act(op)}
            }
            if(step&&corp)Tile("Skip to me"){skip()}
            if(winner!="")Tile("Games",active=true){pop("Games")}
            if(access.txt("title").isNotEmpty())Tile("Read card"){show(access)}
        }
    }
}

@Composable fun Board(m:Match,v:Card){
    val corp=v.optBoolean("asCorp")
    val hb=v.obj("hb")
    val me=v.obj("me")
    val hand=(if(corp)hb else me).items("hand")
    val ops=v.items("actions")
    val rig=me.items("rig")
    val log=v.lines("log").filterNot{it.contains("no further action")||it.contains("takes priority")}
    val step=v.obj("step")
    val latest=clean(step.lines("lines").joinToString("\n").ifBlank{
        if(step.optBoolean("draw"))"The Corp drew a card." else log.lastOrNull().orEmpty()})
    var inspect by remember { mutableStateOf<Card?>(null) }
    var modal by rememberSaveable {mutableStateOf("")}
    val fieldScroll=rememberScrollState()
    fun act(a:Card){inspect=null;modal="";m.move(a)}
    val show:(Card)->Unit={inspect=it}
    val pop:(String)->Unit={if(it=="Games")m.home() else modal=it}
    val config=LocalConfiguration.current
    val landscape=config.screenWidthDp>config.screenHeightDp
    BackHandler {m.home()}
    val top:@Composable ()->Unit={
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){
            TextButton({m.home()},contentPadding=PaddingValues(5.dp)){Text("‹ Games")}
            Small("Turn "+v.optInt("turn"),Color.White,bold=true,size=15)
            TextButton({m.undo()},enabled=v.optInt("version")>0,contentPadding=PaddingValues(4.dp)){Text("Undo")}
            TextButton({pop("Log")},contentPadding=PaddingValues(4.dp)){Text("Log")}
            TextButton({pop("Guide")},contentPadding=PaddingValues(4.dp)){Text("Help")}
        }
        Standing(hb,false,corp,show)
        Spacer(Modifier.height(3.dp))
        Standing(me,true,!corp,show)
        val tags=me.obj("tag").optInt("total")
        if(tags>0||me.optInt("brain-damage")>0)
            Small("Runner · $tags tags · ${me.optInt("brain-damage")} core damage",peach,bold=true)
        Spacer(Modifier.height(7.dp))
    }
    val cards:@Composable ()->Unit={
        Row(Modifier.fillMaxWidth().height(48.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween){
            Small(if(corp)"HQ · ${hand.size}" else "Grip · ${hand.size}",if(corp)lilac else mint,bold=true,size=16)
            TextButton({pop("Hand")}){Text(if(hand.size>5)"View all ${hand.size} ›" else "View hand ›")}
            TextButton({pop("Table")}){Text("Piles & score")}
        }
        Strip(hand,ops,show,::act,landscape)
        Spacer(Modifier.height(5.dp))
    }
    val panel:@Composable ()->Unit={
        Decision(v,ops,latest,::act,{m.move(ops.first(),true)},pop,show)
    }
    val field:@Composable ()->Unit={
        ServerField(v,ops,show,{modal=it},::act)
        if(rig.isNotEmpty()){
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){
                Small("Runner rig · ${rig.size}",mint,bold=true,size=15)
                TextButton({pop("Rig")}){Text("All installed ›")}
            }
            Strip(rig,ops,show,::act,true)
        }
    }
    val last:@Composable ()->Unit={
        val revealed=v.obj("exposed").obj("card")
        if(revealed.txt("title")!="")Tile("Exposed · "+revealed.title()){show(revealed)}
        if(step.length()==0&&latest.isNotEmpty())Row(Modifier.fillMaxWidth().heightIn(min=48.dp).clip(cardShape)
            .clickable{pop("Log")}.padding(5.dp),verticalAlignment=Alignment.CenterVertically){
            Box(Modifier.weight(1f)){Small(latest,quiet,2)}
            Small("  ›",mint,size=20)
        }
    }
    if(landscape){
        Row(Modifier.fillMaxSize().padding(horizontal=10.dp),horizontalArrangement=Arrangement.spacedBy(14.dp)){
            Column(Modifier.weight(.43f)){
                top()
                key(v.optInt("version")){
                    Column(Modifier.verticalScroll(rememberScrollState()),gap){panel();last()}
                }
            }
            Column(Modifier.weight(.57f)){
                Column(Modifier.weight(1f).verticalScroll(fieldScroll),gap){field()}
                cards()
            }
        }
    }else{
        Column(Modifier.fillMaxSize().padding(horizontal=12.dp)){
            top()
            Box(Modifier.fillMaxWidth().heightIn(max=(config.screenHeightDp*.31f).dp)){
                key(v.optInt("version")){
                    Column(Modifier.verticalScroll(rememberScrollState())){panel()}
                }
            }
            Spacer(Modifier.height(7.dp))
            Column(Modifier.weight(1f).verticalScroll(fieldScroll),gap){
                field()
                last()
            }
            cards()
        }

    }
    fun close(){modal=""}
    if(modal=="Guide")Guide(close=::close)
    else if(modal!="")Sheet(when(modal){"Hand"->"Your hand";"Table"->"Piles & score";else->modal},::close){
        @Composable fun list(title:String,cards:List<Card>){
            if(cards.isEmpty())return
            Label(title,lilac,15,true)
            cards.forEach{c->
                val active=ops.forCard(c)
                val choose=active.singleOrNull()?.takeIf{it.txt("group")=="choice"}
                val hint=if(choose!=null)" · Choose" else if(active.isEmpty())"" else " · Options"
                Tile(c.title()+hint+" ›",Modifier.fillMaxWidth(),active.isNotEmpty()){if(choose!=null)act(choose) else show(c)}
            }
        }
        when(modal){
            "Hand"->list(if(corp)"HQ" else "Grip",hand)
            "Rig"->list("Installed programs, hardware and resources",rig)
            "Log"->log.asReversed().forEach{Label(clean(it),Color.White,15);HorizontalDivider(color=lighter)}
            "Actions"->ops.filter{it.txt("group") !in listOf("run","play")}.forEach{a->
                Tile(clean(a.txt("text")),Modifier.fillMaxWidth(),a.txt("group")=="fire",peach){act(a)}
            }
            "Table"->{
                Label("Stack ${me.optInt("deck-count")} · Grip ${me.optInt("hand-count")} · R&D ${hb.optInt("deck-count")} · HQ ${hb.optInt("hand-count")}")
                list("Runner scored",me.items("scored"));list("Corp scored",hb.items("scored"))
                list("Archives",hb.items("discard"));list("Heap",me.items("discard"))
                list("Runner rig",rig)
            }
            else->{
                val server=v.obj("servers").obj(modal)
                ops.firstOrNull{it.txt("text")==modal}?.let{a->
                    Tile(if(a.txt("group")=="run")"Run $modal" else "Choose $modal",Modifier.fillMaxWidth(),true){act(a)}
                }
                if(server.items("ice").isEmpty())Label("No ice protects this server.")
                list("Ice · outside first",server.items("ice"))
                list("Root",server.items("root"))
                if(modal=="Archives")list("Discard pile",hb.items("discard"))
                if(modal=="HQ"&&corp)list("Your cards",hand)
            }
        }
    }
    inspect?.let{c->
        Sheet(c.title(),{inspect=null}){
            val actions=ops.forCard(c)
            if(actions.isNotEmpty())actions.forEach{op->
                Tile(clean(op.txt("text")),Modifier.fillMaxWidth(),true){act(op)}
            }
            Label((listOf(c.txt("type"))+c.lines("subtypes")).joinToString(" · "),c.color(),15,true)
            val facts=listOf("cost" to "Cost","strength" to "Strength","advance-counter" to "Advancements")
                .mapNotNull{(k,t)->if(c.txt(k)!="")"$t ${c.txt(k)}" else null}
            if(facts.isNotEmpty())Label(facts.joinToString(" · "),gold)
            Label(clean(c.txt("text")),Color.White,16)
            if(c.obj("counter").length()>0)Label("Counters · "+c.obj("counter").toString())
            Art(c.txt("printing"),Modifier.fillMaxWidth().aspectRatio(.715f),false)
        }
    }
}
