package fr.gyatt.heimdall

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.util.LruCache
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import org.json.JSONObject
import java.io.*
import java.net.URL
import java.util.zip.ZipInputStream
import javax.net.ssl.HttpsURLConnection

private val codePattern=Regex("[0-9]{5}")
private val memory=object:LruCache<String,Bitmap>(16*1024*1024){
    override fun sizeOf(key:String,value:Bitmap)=value.byteCount
}
private fun directory(c:Context)=File(c.filesDir,"prints")
private fun scan(c:Context,code:String)=File(directory(c),code)
private const val maxBytes=3*1024*1024
private fun readImage(input:InputStream):ByteArray {
    val bytes=ByteArrayOutputStream()
    val block=ByteArray(16384)
    while(true){
        val n=input.read(block)
        if(n<0)break
        require(bytes.size()+n<=maxBytes){"Image exceeds 3 MB"}
        bytes.write(block,0,n)
    }
    return bytes.toByteArray()
}

class Prints(private val app:Application):AndroidViewModel(app){
    private fun ids(deck:JSONObject)=deck.obj("cards").keys().asSequence().toSet()+deck.getString("identity")
    fun pair(r:Int,c:Int)=(ids(Decks.runners[r])+ids(Decks.corps[c])).sorted()
    val codes get()=(Decks.runners+Decks.corps).flatMap(::ids).distinct().sorted()
    private var present by mutableStateOf(codes.filter{scan(app,it).isFile}.toSet())
    val saved get()=present.size
    fun count(list:List<String>)=list.count{it in present}
    var status by mutableStateOf("")
    var running by mutableStateOf(false)
    var progress by mutableIntStateOf(0)
    private var task:Job?=null
    private fun store(code:String,bytes:ByteArray){
        val options=BitmapFactory.Options().apply{inJustDecodeBounds=true}
        BitmapFactory.decodeByteArray(bytes,0,bytes.size,options)
        require(options.outWidth in 64..3000 && options.outHeight in 80..4096 &&
            options.outWidth*options.outHeight<=8000000){"Invalid card image"}
        requireNotNull(BitmapFactory.decodeByteArray(bytes,0,bytes.size,BitmapFactory.Options().apply{inSampleSize=4})).recycle()
        directory(app).mkdirs()
        val tmp=scan(app,"$code.part")
        tmp.writeBytes(bytes)
        check(tmp.renameTo(scan(app,code))){"Unable to save scan"}
        memory.remove(code)
        memory.remove("$code-small")
    }
    private fun wifi():android.net.Network {
        val manager=app.getSystemService(ConnectivityManager::class.java)
        val network=manager.activeNetwork
        check(network!=null && manager.getNetworkCapabilities(network)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)==true){"Connect to Wi-Fi to continue. No mobile data used."}
        return network
    }
    fun stop(){task?.cancel()}
    private fun runTask(selection:List<String> = codes,local:Boolean=false,work:suspend ()->Unit){
        if(running)return
        running=true
        progress=0
        status="Preparing cards…"
        task=viewModelScope.launch {
            try{
                withContext(Dispatchers.IO){work()}
                status=if(local)"Import complete. $saved cards stored." else if(count(selection)==selection.size)"Selected cards ready offline." else "${selection.size-count(selection)} missing. Retry to pick up where you left off."
            }catch(t:CancellationException){status="Paused. Your saved cards are still available."}
            catch(t:Exception){status=t.message?:"Could not read scans."}
            finally{running=false}
        }
    }
    private fun refresh(){present=codes.filter{scan(app,it).isFile}.toSet()}
    fun download(selection:List<String>)=runTask(selection) {
        wifi()
        var failures=0
        for((i,code) in selection.withIndex()){
            currentCoroutineContext().ensureActive()
            progress=i+1
            if(scan(app,code).isFile)continue
            val network=wifi()
            status="Saving card $progress of ${selection.size}…"
            val conn=network.openConnection(URL(BuildConfig.PRINT_SOURCE.replace("{code}",code))) as HttpsURLConnection
            try {
                conn.connectTimeout=6000
                conn.readTimeout=8000
                conn.instanceFollowRedirects=false
                if(conn.responseCode==429)throw IllegalStateException("Card service is busy. Please retry later.")
                if(conn.responseCode!=200)throw IOException("Image unavailable")
                store(code,conn.inputStream.use(::readImage))
                refresh()
                failures=0
            }catch(t:IOException){
                if(++failures>=4)throw IOException("Couldn’t reach the card service. Retry on Wi-Fi.")
            }catch(_:IllegalArgumentException){ /* Leave unavailable prints for retry. */ }
            finally{conn.disconnect()}
            delay(180)
        }
    }
    fun importZip(uri:Uri)=runTask(local=true){
        status="Checking local scans…"
        ZipInputStream(requireNotNull(app.contentResolver.openInputStream(uri)).buffered()).use{zip->
            var entries=0
            var total=0L
            while(true){
                currentCoroutineContext().ensureActive()
                val entry=zip.nextEntry?:break
                require(++entries<=1200){"Too many files in archive"}
                if(entry.isDirectory)continue
                val code=entry.name.substringAfterLast('/').substringBeforeLast('.')
                val data=readImage(zip)
                total+=data.size
                require(total<=300L*1024*1024){"Archive too large"}
                if(code !in codes)continue
                store(code,data)
                refresh()
                progress=saved
            }
        }
    }
}

@Composable fun Art(code:String,modifier:Modifier,small:Boolean=true){
    if(!codePattern.matches(code))return
    val c=LocalContext.current
    val key=if(small)"$code-small" else code
    val bmp by produceState(memory.get(key),key){
        value=memory.get(key)?:withContext(Dispatchers.IO){
            val file=scan(c,code)
            if(!file.isFile)return@withContext null
            val opts=BitmapFactory.Options().apply{inJustDecodeBounds=true}
            BitmapFactory.decodeFile(file.path,opts)
            opts.inJustDecodeBounds=false
            val target=if(small)250 else 950
            opts.inSampleSize=1
            while(opts.outWidth/opts.inSampleSize>target*1.5)opts.inSampleSize*=2
            BitmapFactory.decodeFile(file.path,opts)?.also{memory.put(key,it)}
        }
    }
    bmp?.let{Image(it.asImageBitmap(),null,modifier,contentScale=if(small)ContentScale.Crop else ContentScale.Fit)}
}

@Composable fun PrintSettings(p:Prints,r:Int,c:Int){
    val pair=remember(r,c){p.pair(r,c)}
    val have=p.count(pair)
    val launch=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->uri?.let{p.importZip(it)}}
    val view=LocalView.current
    DisposableEffect(p.running){
        view.keepScreenOn=p.running
        onDispose{view.keepScreenOn=false}
    }
    Label("${p.saved} / ${p.codes.size} saved on this phone",mint,16,true)
    LinearProgressIndicator(progress={p.saved.toFloat()/p.codes.size},modifier=Modifier.fillMaxWidth())
    Label("Card images are optional. The table always works offline. Download over Wi-Fi from the same NetrunnerDB image service as the web table.")
    if(p.status.isNotEmpty())Label(p.status,gold)
    if(p.running)Tile("Pause download"){p.stop()} else{
        Label("${Decks.name(Decks.runners[r])} + ${Decks.name(Decks.corps[c])}",Color.White,15,true)
        if(p.saved<p.codes.size)Tile("All decks · ${p.codes.size-p.saved} left",Modifier.fillMaxWidth(),true){p.download(p.codes)}
        if(have<pair.size)Tile("These decks · ${pair.size-have} left",Modifier.fillMaxWidth()){p.download(pair)}
        else Label("Both decks ready offline",mint)
        Tile("Import ZIP",Modifier.fillMaxWidth()){launch.launch(arrayOf("application/zip","application/x-zip-compressed"))}
        Label("For your own scans, use filenames like 03028.jpg inside a ZIP.",quiet,13)
    }
}
