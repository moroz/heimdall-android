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
                for(i in 0..19){
                    val s=Save(0,i%8,i%10,i>=10,10+i,JSONArray(),0,"")
                    var v=Rules.start(s)
                    var n=0
                    val limit=if(i==0||i==7||i==10||i==17)65 else 3
                    while(v.optInt("turn")<limit && v.txt("winner")==""){
                        check(n++<1500){"Stalled game $i"}
                        val ops=v.items("actions")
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
