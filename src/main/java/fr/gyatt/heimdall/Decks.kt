package fr.gyatt.heimdall

import android.app.Application
import android.content.Context
import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import clojure.java.api.Clojure
import kotlinx.coroutines.*
import org.json.JSONObject
import java.io.File

object Decks {
    val runners=mutableStateListOf<JSONObject>()
    val corps=mutableStateListOf<JSONObject>()
    val titles=mutableMapOf<String,String>()
    const val custom=10000
    fun load(app:Application){
        if(runners.isNotEmpty())return
        val lists=JSONObject(app.assets.open("input.json").bufferedReader().use{it.readText()})
        app.assets.open("inventory.tsv").bufferedReader().useLines{lines->lines.drop(1).forEach{
            val cells=it.split('\t')
            if(cells.size>=2)titles[cells[0]]=cells[1]
        }}
        for((side,dest) in listOf("runners" to runners,"corps" to corps)){
            lists.items(side).forEachIndexed{i,d->
                if(d.txt("name")=="")d.put("name",listOf("HB · Short agendas","HB · Large agendas","HB · Short / 3 Howlers","HB · Large / 3 Howlers")[i])
                dest.add(d.put("key",i))
            }
        }
        app.filesDir.listFiles()?.filter{it.extension=="deck"}?.sortedBy{it.name}?.forEach{
            val deck=JSONObject(it.readText())
            side(deck).add(deck)
        }
    }
    fun side(d:JSONObject)=if(d.txt("side")=="runner")runners else corps
    fun find(r:Boolean,id:Int)=(if(r)runners else corps).first{it.optInt("key")==id}
    fun arg(r:Boolean,id:Int):Any=if(id<custom)id else find(r,id).toString()
    fun name(d:JSONObject)=(if(d.optInt("key")>=custom)"My · " else "")+d.txt("name")
    fun text(d:JSONObject):String=buildString{
        appendLine(";; title: "+d.txt("name"))
        appendLine(";; identity: "+titles[d.txt("identity")])
        val cards=d.obj("cards")
        for(code in cards.keys().asSequence().sorted())appendLine("${cards.optInt(code)} ${titles[code]}")
    }
    suspend fun add(app:Application,text:String):JSONObject {
        val d=withContext(Dispatchers.IO){
            Rules.init(app)
            JSONObject(Clojure.`var`("arena","import-text").invoke(text) as String)
        }
        val list=side(d)
        list.firstOrNull{this.text(it)==this.text(d)}?.let{return it}
        d.put("key",maxOf(custom,list.maxOf{it.optInt("key")}+1))
        val file=File(app.filesDir,d.txt("side")+d.optInt("key")+".deck")
        val temp=File(app.filesDir,"import.tmp")
        temp.writeText(d.toString())
        check(temp.renameTo(file))
        list.add(d)
        return d
    }
}

@Composable fun DeckManager(r:Int,c:Int,done:(JSONObject?)->Unit){
    val app=LocalContext.current.applicationContext as Application
    val scope=rememberCoroutineScope()
    var mode by rememberSaveable{mutableIntStateOf(0)}
    var raw by rememberSaveable{mutableStateOf("")}
    var error by remember{mutableStateOf("")}
    var busy by remember{mutableStateOf(false)}
    Sheet("Decks",{done(null)}){
        Row(horizontalArrangement=gap){
            listOf("Import","Runner","Corp").forEachIndexed{i,s->
                Tile(s,Modifier.weight(1f),i==mode){mode=i;error=""}
            }
        }
        if(mode==0){
            Label("Paste a Jinteki list with an identity and quantities. Core + Creation and Control.")
            OutlinedTextField(raw,{raw=it.take(12001)},Modifier.fillMaxWidth(),placeholder={Text(";; identity: Haas-Bioroid: Engineering the Future\n3 Hedge Fund\n3x Enigma")},minLines=5,maxLines=10)
            if(error!="")Label(error,gold)
            Button(enabled=!busy&&raw.isNotBlank(),onClick={
                busy=true
                scope.launch{
                    try{done(Decks.add(app,raw))}
                    catch(t:Exception){error=t.message?:"Check deck text."}
                    finally{busy=false}
                }
            }){Text(if(busy)"Checking deck…" else "Validate and save")}
        }else{
            val list=Decks.text(if(mode==1)Decks.runners[r] else Decks.corps[c])
            Tile(if(error=="")"Copy list" else "Copied ✓"){
                app.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Deck",list))
                error="Copied"
            }
            SelectionContainer{Label(list)}
        }
    }
}
