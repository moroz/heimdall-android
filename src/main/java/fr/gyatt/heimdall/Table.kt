package fr.gyatt.heimdall
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.*
import androidx.compose.runtime.*
import java.io.File
import clojure.java.api.Clojure
class Table: ComponentActivity(){
 override fun onCreate(savedInstanceState:Bundle?){
  super.onCreate(savedInstanceState)
  var msg by mutableStateOf("Loading…")
  setContent { MaterialTheme { Text(msg) } }
  Thread {
   try {
    for(name in listOf("inventory.tsv","input.json","data.edn")){
     assets.open(name).use { input -> File(filesDir,name).outputStream().use { input.copyTo(it) } }
    }
    System.setProperty("heimdall.root",filesDir.path)
    System.setProperty("heimdall.inventory",File(filesDir,"inventory.tsv").path)
    System.setProperty("heimdall.data",File(filesDir,"data.edn").path)
    Clojure.`var`("clojure.core","require").invoke(Clojure.read("arena"))
    val s=Clojure.`var`("arena","begin").invoke(false,0,0,123)
    msg="Ready "+s.toString().take(200)
    android.util.Log.i("Heimdall",msg)
   }catch(t:Throwable){android.util.Log.e("Heimdall","Failed",t);msg=t.toString()}
  }.start()
 }
}
