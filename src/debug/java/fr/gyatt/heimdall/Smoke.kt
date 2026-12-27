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
                Decks.load(application)
                check(clojure.java.api.Clojure.`var`("arena","check-presets").invoke()==true)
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
                for(i in 0..31){
                    val s=Save(0,(i%16)%14,i%16,i>=16,10+i,JSONArray(),0,"")
                    var v=Rules.start(s)
                    var n=0
                    val limit=if(i in setOf(0,10,12,16,24,27))65 else 3
                    while(v.optInt("turn")<limit && v.txt("winner")==""){
                        check(n++<1500){"Stalled game $i"}
                        val ops=v.items("actions")
                        if(n%125==0)Log.i("Heimdall","Progress $i $n "+ops.take(2))
                        val action=listOf("Keep","Next","End turn","Gain 1 credit","Done","Pass","No action","HQ","Resolve remaining arrows")
                            .firstNotNullOfOrNull { label -> ops.find{it.txt("text")==label} }?:ops.first()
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
