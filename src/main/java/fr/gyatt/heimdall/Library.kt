package fr.gyatt.heimdall

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch
import org.json.JSONObject

@Composable private fun Bar(title:String,back:()->Unit,extra:@Composable ()->Unit={}){
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
        TextButton(back,contentPadding=PaddingValues(5.dp)){Text("‹ Back")}
        Box(Modifier.weight(1f).padding(start=6.dp)){Label(title,Color.White,19,true)}
        extra()
    }
}
@Composable private fun Chip(label:String,chosen:Boolean,click:()->Unit){
    FilterChip(selected=chosen,onClick=click,label={Text(label)},colors=FilterChipDefaults.filterChipColors(
        selectedContainerColor=mint,selectedLabelColor=ink,labelColor=quiet))
}
@Composable fun DeckManager(r:Int,c:Int,asCorp:Boolean,done:(JSONObject?)->Unit){
    val app=LocalContext.current.applicationContext as Application
    val scope=rememberCoroutineScope()
    var side by rememberSaveable{mutableStateOf(if(asCorp)"corp" else "runner")}
    var mode by rememberSaveable{mutableStateOf("library")}
    var raw by rememberSaveable{mutableStateOf("")}
    var err by rememberSaveable{mutableStateOf("")}
    var saving by remember{mutableStateOf(false)}
    var search by rememberSaveable{mutableStateOf("")}
    var mine by rememberSaveable{mutableStateOf(false)}
    var source by rememberSaveable{mutableStateOf("")}
    var pending by rememberSaveable{mutableStateOf("")}
    var info by rememberSaveable{mutableStateOf("")}
    val libraryScroll=rememberLazyListState()
    LaunchedEffect(search,side,mine){libraryScroll.scrollToItem(0)}
    fun navigate(page:String){err="";mode=page}
    fun back(){
        if(saving)return
        when(mode){
            "library"->done(null)
            "build"->pending="leave"
            else->navigate("library")
        }
    }
    fun build(d:JSONObject){
        source=d.toString()
        navigate("build")
    }
    fun save(text:String,key:Int=-1,draft:Long=0){
        if(saving)return
        saving=true;err=""
        scope.launch{
            try{done(Decks.add(app,text,key,draft))}
            catch(t:kotlinx.coroutines.CancellationException){throw t}
            catch(t:Exception){err=t.message?:"Check deck text."}
            finally{saving=false}
        }
    }
    val runner=side=="runner"
    val active=if(runner)Decks.runners.getOrNull(r) else Decks.corps.getOrNull(c)
    val tint=if(runner)mint else lilac
    Dialog(onDismissRequest={back()},properties=DialogProperties(usePlatformDefaultWidth=false)){
        Surface(color=ink,modifier=Modifier.fillMaxSize()){
            Column(Modifier.safeDrawingPadding().imePadding().padding(horizontal=14.dp)){
                when(mode){
                    "library"->{
                        Bar("My decks",::back){TextButton({navigate("import")}){Text("Import")}}
                        Row(horizontalArrangement=gap){
                            Tile("Runner",Modifier.weight(1f),runner){side="runner"}
                            Tile("Corp",Modifier.weight(1f),!runner,lilac){side="corp"}
                            Tile("+ New",Modifier.weight(.85f)){navigate("new")}
                        }
                        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=gap){
                            OutlinedTextField(search,{search=it},Modifier.weight(1f).padding(vertical=6.dp),placeholder={Text("Find a deck or identity")},singleLine=true)
                            Chip("Mine",mine){mine=!mine}
                        }
                        val all=if(runner)Decks.runners else Decks.corps
                        val decks=(Decks.drafts.filter{it.txt("side")==side}+all.sortedByDescending{it.getInt("key")>=Decks.custom})
                            .filter{(!mine||it.has("draft")||it.optInt("key")>=Decks.custom)&&
                                (it.txt("name")+" "+Decks.titles[it.txt("identity")]).contains(search.trim(),true)}

                        LazyColumn(Modifier.weight(1f),state=libraryScroll,verticalArrangement=gap,contentPadding=PaddingValues(bottom=16.dp)){
                            if(decks.isEmpty())item{Label("No matching decks. Tap + New to build one or Import to paste a list.")}
                            items(decks){d->
                                val draft=d.has("draft")
                                val id=Decks.pool.getValue(d.txt("identity"))
                                val stats=tally(id,d.quantities())
                                val selected=d===active
                                Row(Modifier.fillMaxWidth().clip(shape).background(surface).clickable{
                                    if(draft)build(d) else {source=d.toString();navigate("details")}
                                }.padding(12.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=gap){
                                    Box(Modifier.size(45.dp,60.dp).clip(RoundedCornerShape(6.dp)).background(lighter),Alignment.Center){
                                        Label(id.title.substringBefore(":").split(" ").take(2).joinToString(""){it.trim('“','"').take(1)},tint,15,true)
                                        Art(id.code,Modifier.fillMaxSize())
                                    }
                                    Column(Modifier.weight(1f)){
                                        Label(d.txt("name").ifBlank{"Untitled"},Color.White,16,true)
                                        val status=when{draft->"Draft";selected->"Selected";d.optInt("key")>=Decks.custom->"Custom";else->id.label}
                                        Label("$status · ${stats.size} cards · ${stats.influence}/${id.budget} inf",if(draft)gold else tint,13)
                                    }
                                    Label("›",quiet,22)
                                }
                            }
                        }
                    }
                    "new"->{
                        Bar("Choose an identity",::back)
                        LazyColumn(verticalArrangement=gap,contentPadding=PaddingValues(bottom=16.dp)){
                            items(Decks.pool.values.filter{it.side==side&&it.type=="identity"}){id->
                                Column(Modifier.fillMaxWidth().clip(shape).background(surface).clickable{
                                    build(JSONObject().put("side",side).put("identity",id.code).put("name","").put("cards",JSONObject()))
                                }.padding(14.dp)){
                                    Label(id.title,Color.White,16,true)
                                    Label("${id.label} · ${id.minimum}+ cards · ${id.budget} influence",tint)
                                }
                            }
                        }
                    }
                    "import"->{
                        Bar("Import a deck",::back)
                        Column(Modifier.verticalScroll(rememberScrollState()),gap){
                            Label("Paste Jinteki text with one identity and quantities. Core, Genesis and Creation and Control.")
                            OutlinedTextField(raw,{raw=it.take(12001);err=""},Modifier.fillMaxWidth(),placeholder={Text(";; identity: Haas-Bioroid: Engineering the Future\n3 Hedge Fund\n3x Enigma")},minLines=4,maxLines=9)
                            if(err!="")Label(err,gold)
                            Tile(if(saving)"Checking…" else "Validate and use",Modifier.fillMaxWidth(),true){save(raw)}
                        }
                    }
                    "details"->{
                        val d=remember(source){JSONObject(source)}
                        val id=Decks.pool.getValue(d.txt("identity"))
                        val custom=d.getInt("key")>=Decks.custom
                        val cards=d.quantities()
                        val count=tally(id,cards)
                        var copied by remember{mutableStateOf(false)}
                        Bar("Deck list",::back){
                            TextButton({
                                app.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Deck",Decks.text(d)))
                                copied=true
                            }){Text(if(copied)"Copied ✓" else "Copy text")}
                        }
                        LazyColumn(Modifier.weight(1f),verticalArrangement=gap){
                            item{
                                Label(d.txt("name"),Color.White,20,true)
                                TextButton({info=id.code},contentPadding=PaddingValues(0.dp)){Text(id.title)}
                                Label("${count.size} cards · ${count.influence}/${id.budget} influence"+if(runner)"" else " · ${count.points} points",tint)
                                if(d.txt("plan")!="")Label(d.txt("plan"))
                            }
                            cards.keys.map{Decks.pool.getValue(it)}.groupBy{it.type}.toSortedMap().forEach{(kind,entries)->
                                item{Label(kind.replaceFirstChar{it.uppercase()}+" · "+entries.sumOf{cards.getValue(it.code)},tint,16,true)}
                                items(entries.sortedBy{it.title}){card->
                                    Row(Modifier.fillMaxWidth().clip(shape).background(surface).clickable{info=card.code}.padding(13.dp),horizontalArrangement=gap){
                                        Label("×${cards[card.code]}",tint,15,true)
                                        Box(Modifier.weight(1f)){Label(card.title,Color.White,15)}
                                        val fee=card.fee(id,cards.getValue(card.code))
                                        if(fee>0)Label("$fee inf",gold)
                                        Label("›")
                                    }
                                }
                            }
                        }
                        Row(Modifier.padding(vertical=8.dp),horizontalArrangement=gap,verticalAlignment=Alignment.CenterVertically){
                            Tile("Use",Modifier.weight(1f),true,tint){done((if(runner)Decks.runners else Decks.corps).first{it.optInt("key")==d.optInt("key")})}
                            Tile(if(custom)"Clone" else "Build a copy",Modifier.weight(if(custom)1f else 1.6f)){
                                build(JSONObject(source).apply{remove("key");put("name",d.txt("name")+" copy")})
                            }
                            if(custom){
                                Tile("Edit",Modifier.weight(1f)){build(d)}
                                TextButton({pending="remove"}){Text("Delete",color=gold)}
                            }
                        }
                    }
                    "build"->Builder(source,err,saving,::back,{info=it},{text,key,draft->save(text,key,draft)},
                        {pending="drop"},pending=="leave",{pending=""},{search="";mine=false;navigate("library");scope.launch{libraryScroll.scrollToItem(0)}})
                }
                if(info!="") Guide(info){info=""}
                if(pending=="remove"||pending=="drop"){
                    val d=JSONObject(source)
                    AlertDialog(onDismissRequest={pending=""},title={Text("Remove "+d.txt("name")+"?")},
                        text={Text(if(pending=="drop")"This removes the draft." else "Saved games will keep this version.")},
                        confirmButton={TextButton({
                            if(pending=="drop")Decks.discard(d) else Decks.remove(Decks.findVisible(d))
                            pending="";navigate("library")
                        }){Text("Remove")}},dismissButton={TextButton({pending=""}){Text("Cancel")}})
                }
            }
        }
    }
}

private val warning=Color(0xffff9a88)
@Composable private fun ColumnScope.Builder(source:String,error:String,busy:Boolean,back:()->Unit,
    inspect:(String)->Unit,save:(String,Int,Long)->Unit,remove:()->Unit,leaving:Boolean,
    dismiss:()->Unit,exit:()->Unit){
    val original=remember(source){JSONObject(source)}
    var raw by rememberSaveable(source){mutableStateOf(source)}
    val deck=remember(raw){JSONObject(raw)}
    val id=Decks.pool.getValue(deck.txt("identity"))
    val cards=deck.quantities()
    val stats=tally(id,cards)
    val color=if(id.side=="runner")mint else lilac
    var query by rememberSaveable{mutableStateOf("")}
    var filter by rememberSaveable{mutableStateOf("All")}
    var inDeck by rememberSaveable{mutableStateOf(false)}
    var setup by rememberSaveable{mutableStateOf(false)}
    var details by rememberSaveable{mutableStateOf(false)}
    val scroll=rememberLazyListState()
    fun update(c:Entry,n:Int){
        val next=JSONObject(raw)
        if(n==0)next.obj("cards").remove(c.code) else next.obj("cards").put(c.code,n)
        raw=next.toString()
    }
    fun draft(){
        Decks.saveDraft(deck)
        dismiss()
        exit()
    }
    fun finish(){
        if(!stats.legal||deck.txt("name").isBlank()){details=true;return}
        save(Decks.text(deck),deck.optInt("key",-1),deck.optLong("draft"))
    }
    val pool=Decks.pool.values.filter{it.allowed(id)||it.code in cards}
    val kinds=pool.map{it.type}.distinct().sorted()
    val filters=listOf("All","Genesis","In faction","Splash")+kinds+pool.map{it.label}.distinct().sorted()+pool.map{it.set}.distinct()
    val entries=pool.filter{c->
        (!inDeck||c.code in cards)&&
        (filter=="All"||filter=="Genesis"&&c.genesis||filter==c.set||filter==c.type||filter==c.label||filter=="In faction"&&c.faction==id.faction||
            filter=="Splash"&&c.faction!=id.faction&&c.influence>0)&&
        (c.title+" "+c.keywords+" "+c.label+" "+c.set+" "+c.code).contains(query.trim(),true)
    }.sortedWith(compareBy<Entry>({it.allowed(id)},{it.title}))
    val wide=LocalConfiguration.current.screenWidthDp>=680
    val summary:@Composable ColumnScope.()->Unit={
        Bar("Builder",back){
            TextButton({draft()},enabled=!busy){Text("Draft")}
            Button({finish()},enabled=!busy,contentPadding=PaddingValues(horizontal=14.dp)){
                Text(if(busy)"Checking…" else "Save")
            }
        }
        Row(Modifier.fillMaxWidth().clip(shape).background(surface).clickable(enabled=!busy){setup=true}.padding(11.dp,6.dp),
            verticalAlignment=Alignment.CenterVertically){
            Column(Modifier.weight(1f)){
                Text(deck.txt("name").ifBlank{"Name your deck"},maxLines=1,overflow=TextOverflow.Ellipsis,color=Color.White)
                Text(id.title,maxLines=1,overflow=TextOverflow.Ellipsis,color=color,style=MaterialTheme.typography.bodySmall)
            }
            Label("Edit ›",mint,15,true)
        }
        Row(Modifier.fillMaxWidth().heightIn(min=48.dp).clickable{details=true},
            verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween){
            Label("${stats.size}/${id.minimum} cards",if(stats.sizeOK)mint else gold,14,true)
            Label("${stats.influence}/${id.budget} inf",if(stats.infOK)mint else warning,14,true)
            if(id.side=="corp")Label("${stats.points}/${stats.required}–${stats.required+1} pts",if(stats.pointsOK)mint else gold,14,true)
            Label(if(stats.legal)"✓" else "Check ›",if(stats.legal)mint else gold,14,true)
        }
        if(error!="")Label(error,warning)
        if(wide){
            Row(horizontalArrangement=gap){
                Tile("Check list",Modifier.weight(1f)){details=true}
                Tile(if(inDeck)"All cards" else "In deck",Modifier.weight(1f),inDeck){inDeck=!inDeck}
            }
            Spacer(Modifier.height(6.dp))
            if(!stats.legal) Label(stats.problem(),gold)
        }
    }
    val catalog:@Composable ColumnScope.()->Unit={
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=gap){
            OutlinedTextField(query,{query=it},Modifier.weight(1f),singleLine=true,placeholder={Text("Name, faction, subtype")},
                trailingIcon=if(query!=""){{TextButton({query=""}){Text("Clear")}}}else null)
            if(!wide)Chip("In deck",inDeck){inDeck=!inDeck}
        }
        Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=gap){
            filters.forEach{s->Chip(s.replaceFirstChar{it.uppercase()},filter==s){filter=s}}
        }
        LaunchedEffect(query,inDeck,filter){scroll.scrollToItem(0)}
        LazyColumn(Modifier.weight(1f),state=scroll,verticalArrangement=Arrangement.spacedBy(5.dp),contentPadding=PaddingValues(bottom=12.dp)){
            if(entries.isEmpty())item{Label("No cards here. Clear the filters or turn off In deck.")}
            items(entries,key={it.code}){c->
                val n=cards[c.code]?:0
                val allowed=c.allowed(id)
                val extra=c.fee(id,n+1)-c.fee(id,n)
                Row(Modifier.fillMaxWidth().clip(shape).background(if(n>0)surface else lighter.copy(alpha=.45f))
                    .padding(start=8.dp,end=3.dp),verticalAlignment=Alignment.CenterVertically){
                    Row(Modifier.weight(1f).clickable{inspect(c.code)}.padding(vertical=9.dp),
                        horizontalArrangement=gap,verticalAlignment=Alignment.CenterVertically){
                        Box(Modifier.size(34.dp,48.dp).clip(RoundedCornerShape(5.dp)).background(lighter),Alignment.Center){
                            Label(if(c.type=="agenda")"${c.points}p" else c.cost,if(c.type=="agenda")lilac else gold,14,true)
                            Art(c.code,Modifier.fillMaxSize())
                        }
                        Column(Modifier.weight(1f)){
                            Label(c.title,if(allowed)Color.White else warning,15,true)
                            val fee=when{
                                !allowed->"Remove"
                                c.fee(id,n)>0->"${c.fee(id,n)} inf"
                                extra>0&&n<c.limit->"+$extra inf"
                                else->""
                            }
                            Label(listOf(c.label,c.type,fee).filter{it!=""}.joinToString(" · "),if(!allowed)warning else if(fee!="")gold else quiet,12)
                        }
                    }
                    IconButton({update(c,n-1)},enabled=!busy&&n>0){Label("−",if(n>0)Color.White else quiet.copy(.38f),24)}
                    Label(n.toString(),if(n>0)color else quiet,17,true)
                    IconButton({update(c,n+1)},enabled=!busy&&allowed&&n<c.limit&&stats.size<100){
                        Label("+",if(allowed&&n<c.limit&&stats.size<100)mint else quiet.copy(.35f),24)
                    }
                }
            }
        }
    }
    if(wide){
        Row(Modifier.fillMaxSize(),horizontalArrangement=Arrangement.spacedBy(14.dp)){
            Column(Modifier.weight(.43f).verticalScroll(rememberScrollState())){summary()}
            Column(Modifier.weight(.57f)){catalog()}
        }
    }else{
        summary()
        catalog()
    }
    if(setup){
        var name by rememberSaveable{mutableStateOf(deck.txt("name"))}
        var identity by rememberSaveable{mutableStateOf(id.code)}
        val ids=Decks.pool.values.filter{it.side==id.side&&it.type=="identity"}
        Sheet("Deck settings",{setup=false}){
            OutlinedTextField(name,{name=it.take(70)},singleLine=true,label={Text("Deck name")})
            Pick("Identity",ids.map{it.title},ids.indexOfFirst{it.code==identity}){identity=ids[it].code}
            TextButton({inspect(identity)}){Text("Read identity")}
            Tile("Apply",Modifier.fillMaxWidth(),true){
                raw=JSONObject(raw).put("identity",identity).put("name",name.trim()).toString()
                setup=false
            }
            if(original.has("draft"))TextButton({setup=false;remove()}){Text("Delete draft",color=warning)}
        }
    }
    if(details)Sheet("Deck check",{details=false}){
        Label(stats.problem(),if(stats.legal)mint else gold,17,true)
        if(deck.txt("name").isBlank())Tile("Name your deck",Modifier.fillMaxWidth(),true){details=false;setup=true}
        Label("Cards · ${stats.size}  (minimum ${id.minimum})")
        Label("Influence · ${stats.influence} of ${id.budget}")
        if(id.side=="corp")Label("Agendas · ${stats.points} points, need ${stats.required} or ${stats.required+1}")
        cards.keys.map{Decks.pool.getValue(it)}.groupBy{it.type}.forEach{(kind,group)->
            Label(kind.replaceFirstChar{it.uppercase()}+" · "+group.sumOf{cards.getValue(it.code)},Color.White)
        }
        cards.forEach{(code,n)->
            val c=Decks.pool.getValue(code)
            if(!c.allowed(id))Tile("Remove "+c.title){update(c,0)}
            else if(c.fee(id,n)>0)Label("$n × ${c.title} · ${c.fee(id,n)} influence",gold)
        }
        Label("Tap a card name to read it. The limit follows the card’s deck limit, independent of box quantities.")
        Tile("Back to builder",Modifier.fillMaxWidth()){details=false}
    }
    if(leaving){
        if(raw==source)LaunchedEffect(Unit){dismiss();exit()}
        else AlertDialog(onDismissRequest=dismiss,title={Text("Keep these changes?")},
            confirmButton={TextButton({draft()}){Text("Save draft")}},
            dismissButton={TextButton({dismiss();exit()}){Text("Discard changes")}})
    }
}
