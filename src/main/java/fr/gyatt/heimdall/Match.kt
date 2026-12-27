package fr.gyatt.heimdall

import android.app.Application
import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import clojure.java.api.Clojure
import java.io.File
import kotlinx.coroutines.*
import org.json.*
import kotlin.random.Random

fun JSONObject.obj(k:String)=optJSONObject(k)?:JSONObject()
fun JSONObject.txt(k:String)=if(isNull(k)) "" else optString(k)
fun JSONObject.items(k:String):List<JSONObject>{
    val a=optJSONArray(k)?:return emptyList()
    return List(a.length()){a.getJSONObject(it)}
}
fun JSONObject.lines(k:String):List<String>{
    val a=optJSONArray(k)?:return emptyList()
    return List(a.length()){a.getString(it)}
}
data class Save(val id:Long,val runner:Int,val corp:Int,val asCorp:Boolean,val seed:Int,val moves:JSONArray,val turn:Int,val winner:String,val rules:Int=1)
class Archive(private val app:Application,name:String="tables.db"):SQLiteOpenHelper(app,name,null,2){
    override fun onCreate(db:SQLiteDatabase){
        db.execSQL("CREATE TABLE matches(id INTEGER PRIMARY KEY, runner INTEGER, corp INTEGER, seat INTEGER, seed INTEGER, moves TEXT, turn INTEGER, winner TEXT, updated INTEGER,rules INTEGER NOT NULL DEFAULT 1)")
    }
    override fun onUpgrade(db:SQLiteDatabase,old:Int,new:Int){
        db.execSQL("ALTER TABLE matches ADD COLUMN rules INTEGER NOT NULL DEFAULT 1")
        // Before v0.3, NEXT Design was only available via a .deck import.
        app.filesDir.listFiles()?.forEach { file ->
            val id=Regex("corp([0-9]+)[.]deck").matchEntire(file.name)?.groupValues?.get(1)
            // Both 0.2 and 0.3 can reference this same imported deck.
            // Neither wrote a version. Never silently guess for these matches.
            if(id!=null && runCatching{JSONObject(file.readText()).txt("identity")=="03003"}.getOrDefault(false))
                db.execSQL("UPDATE matches SET rules=-1 WHERE corp=?",arrayOf(id))
        }
    }
    fun list()=readableDatabase.rawQuery("SELECT * FROM matches ORDER BY updated DESC",null).use { c ->
        buildList { while(c.moveToNext()) add(Save(c.getLong(0),c.getInt(1),c.getInt(2),c.getInt(3)==1,c.getInt(4),JSONArray(c.getString(5)),c.getInt(6),c.getString(7),c.getInt(9))) }
    }
    fun write(s:Save, v:JSONObject):Save {
        val record=s.copy(turn=v.optInt("turn"),winner=v.txt("winner"))
        val data=ContentValues().apply {
            put("rules",s.rules); put("runner",s.runner); put("corp",s.corp); put("seat",s.asCorp)
            put("seed",s.seed); put("moves",s.moves.toString()); put("turn",record.turn)
            put("winner",record.winner); put("updated",System.currentTimeMillis())
        }
        if(s.id==0L)return record.copy(id=writableDatabase.insertOrThrow("matches",null,data))
        check(writableDatabase.update("matches",data,"id=?",arrayOf(s.id.toString()))==1)
        return record
    }
}
object Rules {
    private val begin by lazy { Clojure.`var`("arena","begin") }
    private val act by lazy { Clojure.`var`("arena","act") }
    private var ready=false
    @Synchronized fun init(app:Application){
        if(ready)return
        for(name in listOf("inventory.tsv","input.json","data.edn")){
            app.assets.open(name).use { input -> File(app.filesDir,name).outputStream().use { input.copyTo(it) } }
        }
        System.setProperty("heimdall.root",app.filesDir.path)
        System.setProperty("heimdall.inventory",File(app.filesDir,"inventory.tsv").path)
        System.setProperty("heimdall.data",File(app.filesDir,"data.edn").path)
        Clojure.`var`("clojure.core","require").invoke(Clojure.read("arena"))
        ready=true
    }
    fun start(s:Save):JSONObject{
        require(s.rules in 0..1){"Choose NEXT setup before restoring."}
        return JSONObject(begin.invoke(s.asCorp,Decks.arg(true,s.runner),Decks.arg(false,s.corp),s.seed,s.rules==0) as String)
    }
    fun act(id:Int)=JSONObject(act.invoke(id) as String)
    fun restore(s:Save):JSONObject {
        var view=start(s)
        for(i in 0 until s.moves.length()){
            val op=s.moves.getJSONObject(i)
            val index=op.getInt("id")
            check(view.items("actions").any{it.getInt("id")==index && it.txt("text")==op.txt("text")}){"Move ${i+1} changed. Saved game preserved."}
            view=act(index)
        }
        return view
    }
}

class Match(app:Application):AndroidViewModel(app) {
    private val db=Archive(app)
    private var current:Save?=null
    var view by mutableStateOf<JSONObject?>(null)
    var saves by mutableStateOf(emptyList<Save>())
    var busy by mutableStateOf("")
    var error by mutableStateOf("")
    private val worker=Dispatchers.IO.limitedParallelism(1)
    init { viewModelScope.launch { saves=withContext(worker){db.list()} } }
    private fun job(label:String,work:()->Unit){
        if(busy.isNotEmpty())return
        busy=label
        viewModelScope.launch {
            try { withContext(worker) { work() } }
            catch(t:Throwable){
                android.util.Log.e("Heimdall","Table action",t)
                error=t.message?:t.toString()
                view=null
                saves=withContext(worker){db.list()}
            } finally {busy=""}
        }
    }
    fun home()=job("Opening tables"){ saves=db.list(); view=null; current=null }
    fun play(s:Save)=job(if(s.id==0L)"Dealing cards" else "Restoring turn ${s.turn}"){
        Rules.init(getApplication())
        val result=Rules.restore(s)
        current=db.write(s,result)
        view=result
    }
    fun newGame(r:Int,c:Int,side:Boolean)=play(Save(0,r,c,side,Random.nextInt(2000000000),JSONArray(),0,""))
    fun undo() {
        val s=current?:return
        if(s.moves.length()==0)return
        val moves=JSONArray(s.moves.toString())
        moves.remove(moves.length()-1)
        play(s.copy(moves=moves))
    }
    fun move(op:JSONObject,skip:Boolean=false)=job("Resolving"){
        var action=op
        repeat(40){
            val s=checkNotNull(current)
            val id=action.getInt("id")
            val result=Rules.act(id)
            val moves=JSONArray(s.moves.toString()).put(JSONObject().put("id",id).put("text",action.txt("text")))
            current=db.write(s.copy(moves=moves),result)
            view=result
            if(!skip)return@job
            action=result.items("actions").firstOrNull{it.optInt("id")==-1}?:return@job
        }
    }
}
