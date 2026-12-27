package fr.gyatt.heimdall

import android.os.Bundle
import android.util.Log
import org.json.JSONArray

/** Run in a separate debug process without writing any games. */
class Smoke:android.app.Activity(){
    override fun onCreate(savedInstanceState:Bundle?){
        super.onCreate(savedInstanceState)
        Thread {
            try {
                Rules.init(application)
                // Disposable v0.2 fixture in the isolated debug package.
                val old=org.json.JSONObject(assets.open("input.json").bufferedReader().use{it.readText()})
                    .items("corps")[10].put("side","corp").put("name","Legacy NEXT").put("key",10000)
                val file=java.io.File(filesDir,"corp10000.deck")
                check(!file.exists() || file.readText()==old.toString())
                file.writeText(old.toString())
                val dbName="upgrade-test.db"
                deleteDatabase(dbName)
                openOrCreateDatabase(dbName,0,null).use { db->
                    db.execSQL("CREATE TABLE matches(id INTEGER PRIMARY KEY, runner INTEGER, corp INTEGER, seat INTEGER, seed INTEGER, moves TEXT, turn INTEGER, winner TEXT, updated INTEGER)")
                    val moves=JSONArray()
                    listOf("Keep","Next","Rototurret · Rototurret","Archives","Enigma · Enigma","Archives","Done").forEach{
                        moves.put(org.json.JSONObject().put("id",if(it=="Next")-1 else 0).put("text",it))
                    }
                    db.execSQL("INSERT INTO matches VALUES(1,0,10000,1,101,?,1,'',0)",arrayOf(moves.toString()))
                    db.execSQL("INSERT INTO matches VALUES(2,0,10000,0,101,?,0,'',0)",arrayOf("""[{"id":0,"text":"Next"}]"""))
                    db.execSQL("INSERT INTO matches SELECT id+2,runner,10,seat,seed,moves,turn,winner,updated FROM matches")
                    db.version=1
                }
                deleteDatabase("check-library.db")
                Decks.load(application,"check-library.db")

                val andromeda=Rules.start(Save(0,14,16,false,12,JSONArray(),0,""))
                check(andromeda.obj("me").items("hand").size==9)
                check(Decks.runners[15].quantities().values.sum()==40)
                check(Decks.pool.size==288)
                Archive(application,dbName).use{archive->
                    val records=archive.list()
                    check(records.filter{it.corp==10000}.all{it.rules<0})
                    check(records.filter{it.corp==10}.all{it.rules==1})
                    val saved=records.single{it.id==1L}.copy(rules=0)
                    val runner=records.single{it.id==2L}.copy(rules=0)
                    for(item in records){
                        val selected=item.copy(rules=1)
                        val v=Rules.restore(selected)
                        if(item.asCorp)check(v.obj("hb").items("hand").size==6)
                        else check(v.items("actions").first().txt("text")=="Keep")
                        archive.write(selected,v)
                    }
                    check(archive.list().all{it.rules==1})
                    archive.write(saved,Rules.restore(saved))
                    check(archive.list().single{it.id==1L}.rules==0)
                    check(Rules.restore(runner).items("actions").first().txt("text")=="Keep")
                    check(Rules.restore(saved).obj("hb").items("hand").size==4)
                    check(Rules.restore(saved.copy(rules=1)).obj("hb").items("hand").size==6)
                    val undo=saved.copy(moves=JSONArray(saved.moves.toString()).apply{remove(6)})
                    check(Rules.restore(undo).items("actions").first().txt("text")=="Done")
                    val revision=kotlinx.coroutines.runBlocking {Decks.add(application,Decks.text(old).replace("Legacy NEXT","New NEXT"),10000)}
                    Decks.remove(revision)
                    check(Rules.restore(saved).obj("hb").items("hand").size==4)
                    Log.i("Heimdall","Legacy NEXT migration, both seats, undo, edit and delete passed")
                }
                check(clojure.java.api.Clojure.`var`("arena","check-presets").invoke()==true)
                file.delete()
                val deck=Decks.runners[6]
                val custom=kotlinx.coroutines.runBlocking { Decks.add(application,Decks.text(deck).replace("Kit · Toolbox","Test deck")) }
                val id=custom.getInt("key")
                check(Rules.start(Save(0,id,7,false,124,JSONArray(),0,"")).obj("me").obj("identity").txt("title").contains("Kit"))
                for(d in Decks.runners+Decks.corps){
                    val stats=tally(Decks.pool.getValue(d.txt("identity")),d.quantities())
                    check(stats.legal){d.txt("name")+stats.problem()}
                }
                check(Decks.runners.size>=14 && Decks.corps.size>=16)
                val orig=Decks.corps[10]
                val first=kotlinx.coroutines.runBlocking {Decks.add(application,Decks.text(orig).replace(orig.txt("name"),"Draft test"))}
                val test=Save(0,0,first.getInt("key"),true,101,JSONArray(),0,"")
                val before=Rules.start(test)
                Decks.saveDraft(first)
                val draft=Decks.drafts.first()
                val edited=kotlinx.coroutines.runBlocking {Decks.add(application,Decks.text(first).replace("Draft test","Edited test"),first.getInt("key"),draft.getLong("draft"))}
                check(Decks.drafts.none{it.getLong("draft")==draft.getLong("draft")})
                Decks.remove(edited)
                check(Rules.restore(test).obj("hb").items("hand").map{it.txt("title")}==before.obj("hb").items("hand").map{it.txt("title")})
                Log.i("Heimdall","Preset checks, draft, edit, delete, original restore passed")
                for(i in 0..35){
                    val s=Save(0,if(i<32)(i%16)%14 else i%2+14,if(i<32)i%16 else i%2+16,i in 16..31||i>=34,10+i,JSONArray(),0,"")
                    var v=Rules.start(s)
                    var n=0
                    val limit=if(i in setOf(0,10,12,16,24,27,32,33,34,35))65 else 3
                    while(v.optInt("turn")<limit && v.txt("winner")==""){
                        check(n++<1500){"Stalled game $i"}
                        val ops=v.items("actions")
                        if(n%125==0)Log.i("Heimdall","Progress $i $n "+ops.take(2))
                        val action=listOf("Keep","Next","End turn","Gain 1 credit","Done","Pass","No action","HQ","Resolve remaining arrows")
                            .firstNotNullOfOrNull { label -> ops.find{it.txt("text")==label} }?:ops.firstOrNull{!it.txt("text").startsWith("✓")}?:ops.first()
                        s.moves.put(action)
                        v=Rules.act(action.getInt("id"))
                    }
                    val replay=Rules.restore(s)
                    check(replay.optInt("turn")==v.optInt("turn")&&replay.txt("winner")==v.txt("winner"))
                    Log.i("Heimdall","Case $i turn ${v.optInt("turn")} actions $n winner ${v.txt("winner")} replayed")
                }
                Log.i("Heimdall","All passed")
            }catch(t:Throwable){Log.e("Heimdall","Test failed",t)}
            finally{finish()}
        }.start()
    }
}
