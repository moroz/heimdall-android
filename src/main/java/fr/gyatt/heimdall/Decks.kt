package fr.gyatt.heimdall

import android.app.Application
import android.database.sqlite.SQLiteDatabase
import androidx.compose.runtime.mutableStateListOf
import clojure.java.api.Clojure
import kotlinx.coroutines.*
import org.json.JSONObject

data class Entry(val fields:List<String>){
    val code=fields[0]
    val title=fields[1]
    val faction=fields[2]
    val type=fields[3]
    val cost=fields[4]
    val influence=fields[5].toInt()
    val set=when(fields[7]){
        "core"->"Core"
        "cac"->"Creation and Control"
        else->fields[15]
    }
    val genesis=code.startsWith("02")
    val side=fields[8]
    val keywords=fields[9]
    val points=fields[10].toInt()
    val minimum=fields[11].toInt()
    val budget=fields[12].toInt()
    val limit=fields[13].toInt()
    val label=faction.substringBefore("-").replaceFirstChar{it.uppercase()}.let{
        when(faction){"haas-bioroid"->"HB";"nbn"->"NBN";else->it}
    }
    fun allowed(id:Entry)=side==id.side&&type!="identity"&&
        (type!="agenda"||faction==id.faction||faction=="neutral-corp")&&
        !(id.code=="03002"&&faction=="jinteki")
    fun fee(id:Entry,n:Int):Int=when{
        faction==id.faction->0
        id.code=="03029"&&type=="program"->influence*(n-1).coerceAtLeast(0)
        else->influence*n
    }
}
data class Count(val size:Int,val influence:Int,val points:Int,val id:Entry,val invalid:Int){
    val required=2+2*(size/5)
    val sizeOK=size in id.minimum..100
    val infOK=influence<=id.budget
    val pointsOK=id.side=="runner"||points in required..required+1
    val legal=sizeOK&&infOK&&pointsOK&&invalid==0
    fun problem()=when{
        invalid>0->"Remove incompatible cards marked in red."
        size<id.minimum->"Add ${id.minimum-size} more cards."
        !sizeOK->"Remove ${size-100} cards."
        !infOK->"Free up ${influence-id.budget} influence."
        !pointsOK->"Use $required or ${required+1} agenda points."
        else->"Ready to play"
    }
}
fun JSONObject.quantities()=obj("cards").let{cards->cards.keys().asSequence().associateWith{cards.getInt(it)}}
fun tally(id:Entry,cards:Map<String,Int>):Count{
    var inf=0;var pts=0;var bad=0
    cards.forEach{(key,n)->
        val c=Decks.pool.getValue(key)
        inf+=c.fee(id,n);pts+=c.points*n
        if(!c.allowed(id)||n !in 1..c.limit)bad++
    }
    return Count(cards.values.sum(),inf,pts,id,bad)
}
object Decks {
    val runners=mutableStateListOf<JSONObject>()
    val corps=mutableStateListOf<JSONObject>()
    val pool=linkedMapOf<String,Entry>()
    val titles=mutableMapOf<String,String>()
    const val custom=10000
    private lateinit var db:SQLiteDatabase
    fun load(app:Application,library:String="library.db"){
        if(runners.isNotEmpty())return
        val lists=JSONObject(app.assets.open("input.json").bufferedReader().use{it.readText()})
        app.assets.open("inventory.tsv").bufferedReader().useLines{lines->lines.drop(1).forEach{
            if(it.isNotBlank()){
                val c=Entry(it.split('\t'))
                pool[c.code]=c
                titles[c.code]=c.title
            }
        }}
        for((side,dest) in listOf("runners" to runners,"corps" to corps)){
            lists.items(side).forEachIndexed{i,d->
                if(d.txt("name")=="")d.put("name",listOf("HB · Short agendas","HB · Large agendas","HB · Short / 3 Howlers","HB · Large / 3 Howlers")[i])
                dest.add(d.put("key",i).put("side",side.dropLast(1)))
            }
        }
        // Keep old revisions addressable by the integer keys stored in match histories.
        db=app.openOrCreateDatabase(library,0,null)
        db.execSQL("CREATE TABLE IF NOT EXISTS decks(side TEXT,id INTEGER,data TEXT,hidden INTEGER DEFAULT 0,PRIMARY KEY(side,id))")
        db.execSQL("CREATE TABLE IF NOT EXISTS drafts(id INTEGER PRIMARY KEY,data TEXT)")
        app.filesDir.listFiles()?.filter{it.extension=="deck"}?.forEach{
            val d=runCatching{JSONObject(it.readText()).also{deck->
                require(deck.getInt("key")>=custom && deck.txt("side") in listOf("runner","corp"))
                require(deck.txt("identity") in pool && deck.quantities().keys.all(pool::containsKey))
            }}.getOrElse{android.util.Log.w("Heimdall","Skipped unreadable legacy deck");return@forEach}
            db.execSQL("INSERT OR IGNORE INTO decks(side,id,data) VALUES(?,?,?)",arrayOf<Any>(d.txt("side"),d.getInt("key"),d.toString()))
        }
        db.rawQuery("SELECT data FROM decks WHERE hidden=0 ORDER BY id",null).use{cur->
            while(cur.moveToNext())JSONObject(cur.getString(0)).also{side(it).add(it)}
        }
        readDrafts()
    }
    fun side(d:JSONObject)=if(d.txt("side")=="runner")runners else corps
    fun findVisible(d:JSONObject)=side(d).first{it.getInt("key")==d.getInt("key")}
    fun find(r:Boolean,id:Int):JSONObject{
        if(id<custom)return (if(r)runners else corps)[id]
        return db.rawQuery("SELECT data FROM decks WHERE side=? AND id=?",arrayOf(if(r)"runner" else "corp",id.toString())).use{
            check(it.moveToFirst()){"Saved list missing"};JSONObject(it.getString(0))
        }
    }
    fun arg(r:Boolean,id:Int):Any=if(id<custom)id else find(r,id).toString()
    fun name(d:JSONObject)=(if(d.optInt("key")>=custom)"My · " else "")+d.txt("name")
    fun text(d:JSONObject):String=buildString{
        appendLine(";; title: "+d.txt("name"))
        appendLine(";; identity: "+titles[d.txt("identity")])
        for((code,n) in d.quantities().toSortedMap())appendLine("$n ${titles[code]}")
    }
    val drafts=mutableStateListOf<JSONObject>()
    private fun readDrafts(){
        drafts.clear()
        db.rawQuery("SELECT id,data FROM drafts ORDER BY id DESC",null).use{
            while(it.moveToNext())drafts.add(JSONObject(it.getString(1)).put("draft",it.getLong(0)))
        }
    }
    fun saveDraft(d:JSONObject){
        db.execSQL("INSERT OR REPLACE INTO drafts(id,data) VALUES(?,?)",arrayOf<Any?>(d.optLong("draft").takeIf{it>0},d.toString()))
        readDrafts()
    }
    fun discard(d:JSONObject){
        db.execSQL("DELETE FROM drafts WHERE id=?",arrayOf<Any>(d.optLong("draft")))
        readDrafts()
    }
    fun remove(d:JSONObject){
        require(d.getInt("key")>=custom)
        db.execSQL("UPDATE decks SET hidden=1 WHERE side=? AND id=?",arrayOf<Any>(d.txt("side"),d.getInt("key")))
        side(d).remove(d)
    }
    suspend fun add(app:Application,text:String,replace:Int=-1,draft:Long=0):JSONObject {
        val d=withContext(Dispatchers.IO){
            Rules.init(app)
            JSONObject(Clojure.`var`("arena","import-text").invoke(text) as String)
        }
        val list=side(d)
        val side=d.txt("side")
        val old=list.find{it.getInt("key")==replace&&replace>=custom}
        val same=list.find{it!==old&&it.txt("name").equals(d.txt("name"),true)}
        if(same!=null){
            if(old==null&&draft==0L&&this.text(same)==this.text(d))return same
            error("This name is taken. Choose a different deck name.")
        }
        db.beginTransaction()
        try{
            val id=db.rawQuery("SELECT coalesce(max(id),9999)+1 FROM decks WHERE side=?",arrayOf(side)).use{it.moveToFirst();it.getInt(0)}
            d.put("key",id)
            db.execSQL("INSERT INTO decks(side,id,data) VALUES(?,?,?)",arrayOf<Any>(side,id,d.toString()))
            if(old!=null)db.execSQL("UPDATE decks SET hidden=1 WHERE side=? AND id=?",arrayOf<Any>(side,replace))
            if(draft>0)db.execSQL("DELETE FROM drafts WHERE id=?",arrayOf<Any>(draft))
            db.setTransactionSuccessful()
        } finally {db.endTransaction()}
        if(old!=null)list.remove(old)
        list.add(d)
        if(draft>0)readDrafts()
        return d
    }
}
