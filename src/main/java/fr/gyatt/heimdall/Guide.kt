package fr.gyatt.heimdall

import android.app.Application
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import clojure.java.api.Clojure
import kotlinx.coroutines.*
import org.json.JSONObject

@Composable fun Guide(initialCode:String="",close:()->Unit){
    val app=LocalContext.current.applicationContext as Application
    val chapters=remember{app.assets.open("handbook.txt").bufferedReader().use{it.readText()}.trim().split("\n# ").map{it.removePrefix("# ")}}
    var query by rememberSaveable{mutableStateOf("")}
    var page by rememberSaveable{mutableIntStateOf(-1)}
    var code by rememberSaveable{mutableStateOf(initialCode)}
    val index=rememberLazyListState()
    fun back(){when{initialCode!=""->close();code!=""->code="";page>=0->page=-1;else->close()}}
    Dialog(onDismissRequest={back()},properties=DialogProperties(usePlatformDefaultWidth=false)){
        Surface(color=ink,modifier=Modifier.fillMaxSize()){
            Column(Modifier.safeDrawingPadding().padding(horizontal=16.dp)){
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
                    TextButton({back()}){Text(if(initialCode!=""||page<0&&code=="")"‹ Back" else "‹ Contents")}
                    TextButton(close){Text("Close handbook")}
                }
                if(code!=""){
                    var card by remember(code){mutableStateOf<JSONObject?>(null)}
                    LaunchedEffect(code){
                        card=withContext(Dispatchers.IO){
                            Rules.init(app)
                            runCatching {
                                val data=Clojure.`var`("arena","card").invoke(code)
                                val compact=Clojure.`var`("arena","compact").invoke(data)
                                JSONObject(Clojure.`var`("cheshire.core","generate-string").invoke(compact) as String)
                            }.getOrElse{JSONObject().put("text","Card rules unavailable.")}
                        }
                    }
                    LazyColumn(verticalArrangement=gap){
                        item{Label(Decks.titles[code].orEmpty(),mint,22,true);Label(Decks.pool[code]?.set.orEmpty())}
                        card?.let{c->
                            item{Label((listOf(c.txt("type"))+c.lines("subtypes")).joinToString(" · "),gold,16)}
                            item{Label(listOf("cost","strength","agendapoints").mapNotNull{if(c.txt(it)!="")it+" "+c.txt(it) else null}.joinToString("   "))}
                            item{Label(clean(c.txt("text")),Color.White,17)}
                            item{Art(code,Modifier.fillMaxWidth().heightIn(max=450.dp).aspectRatio(.715f),false)}
                        }?:item{LinearProgressIndicator()}
                    }
                } else if(page>=0){
                    key(page){
                        val body=chapters[page].split("\n").filter{it.isNotBlank()}
                        LazyColumn(verticalArrangement=Arrangement.spacedBy(12.dp)){
                            item{Label(body.first(),mint,24,true)}
                            items(body.size-1){i->
                                val line=body[i+1]
                                if(line.startsWith("• "))Label(line.drop(2),gold,18,true)
                                else Label(line,Color.White,17)
                            }
                            if(page+1<chapters.size)item{Tile("Next · "+chapters[page+1].substringBefore("\n"),Modifier.fillMaxWidth()){page++}}
                            item{Spacer(Modifier.height(20.dp))}
                        }
                    }
                }else{
                    Label("Offline handbook",Color.White,22,true)
                    OutlinedTextField(query,{query=it},Modifier.fillMaxWidth(),placeholder={Text("Search rules or cards")},singleLine=true)
                    Spacer(Modifier.height(8.dp))
                    val matches=chapters.indices.filter{chapters[it].contains(query.trim(),true)}
                    val cards=Decks.titles.entries.filter{it.value.contains(query.trim(),true)||it.key==query}.sortedBy{it.value}
                    LazyColumn(state=index,verticalArrangement=gap){
                        item{Label("Rules & strategy · ${matches.size}",mint,16,true)}
                        items(matches.size){i->
                            val n=matches[i]
                            Tile(chapters[n].substringBefore("\n"),Modifier.fillMaxWidth()){page=n}
                        }
                        item{Label("Card reference · ${cards.size}",lilac,16,true)}
                        items(cards.size){i->Tile(cards[i].value,Modifier.fillMaxWidth()){code=cards[i].key}}
                    }
                    LaunchedEffect(query){index.scrollToItem(0)}
                }
            }
        }
    }
}
