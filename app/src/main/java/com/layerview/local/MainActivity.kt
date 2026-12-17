// Copyright 2026 YiJin (易劲)
// SPDX-License-Identifier: Apache-2.0
package com.layerview.local

import android.app.Application
import androidx.core.content.edit
import android.net.Uri
import android.os.Bundle
import android.content.Intent
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.*
import kotlinx.coroutines.*
import java.io.File
import java.text.NumberFormat
import java.util.zip.ZipFile
import kotlin.math.*

class MainActivity: AppCompatActivity() {
    private val workshop by viewModels<WorkshopState>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if(savedInstanceState==null) intent.incomingFile()?.let(workshop::receive)
        setContent { Workshop(workshop) }
    }

    override fun onNewIntent(intent:Intent) {
        super.onNewIntent(intent)
        intent.incomingFile()?.let(workshop::receive)
    }
}

internal data class Recent(val item:SavedFile,val uri:Uri?=null,val download:File?=null)

internal class WorkshopState(private val app: Application): AndroidViewModel(app) {
    val updates = UpdateCheck(app,viewModelScope)
    private val preferences = app.getSharedPreferences("viewer",0)
    var printer by mutableStateOf(printers.find { it.name == preferences.getString("printer",null) })
        private set
    var showTravel by mutableStateOf(preferences.getBoolean("travel",false))
        private set
    fun choosePrinter(value: Printer?) {
        printer = value
        preferences.edit { putString("printer",value?.name) }
    }
    fun toggleTravel(value: Boolean) {
        showTravel = value
        preferences.edit { putBoolean("travel",value) }
    }
    var current by mutableStateOf<Document?>(null)
        private set
    var busy by mutableStateOf(false)
        private set
    var message by mutableStateOf<Int?>(null)
    var retryLink by mutableStateOf<GitHubPrint?>(null)
        private set
    private var retryApi=false
    fun retryOnline() {
        val link=retryLink ?: return
        val api=retryApi
        dismissMessage()
        openOnline(link,api)
    }
    fun dismissMessage() {
        message=null
        retryLink=null
    }
    var status by mutableIntStateOf(R.string.loading)
        private set
    var reading by mutableStateOf<SliceReadProgress?>(null)
        private set
    var loadingName by mutableStateOf<String?>(null)
        private set
    var tab by mutableStateOf(Tab.Home)
        private set
    private var previewOrigin=Tab.Home
    fun navigate(target:Tab) {
        if(target==Tab.Preview && tab!=Tab.Preview) {
            previewOrigin=if(tab==Tab.Files || tab==Tab.Library) tab else Tab.Home
        }
        tab=target
    }

    fun back() {
        if(busy) return
        when {
            tab==Tab.Preview -> navigate(previewOrigin)
            tab==Tab.Files && showFavorites -> showFavorites=false
            else -> navigate(Tab.Home)
        }
    }
    val reselected=kotlinx.coroutines.flow.MutableSharedFlow<Unit>(extraBufferCapacity=1)
    var previewId by mutableIntStateOf(0)
        private set
    var showFavorites by mutableStateOf(false)
    var onlineLibrary by mutableStateOf(false)
    var recent by mutableStateOf<List<Recent>>(emptyList())
        private set
    val homeFiles get()=recent.take(8)
    var index by mutableStateOf(ShelfIndex())
        private set
    private var shelf: LocalShelf? = null
    private var active by mutableStateOf<Recent?>(null)
    val previewBytes get()=active?.item?.size

    private fun sampleDocument()=app.assets.open("3dbenchy-preview.gcode").use { input ->
        val bytes=input.available()
        Document("3DBenchy",readTrace(input),builtIn=true,sampleBytes=bytes)
    }
    internal var bundled: String? = null
        private set
    private var pending: IncomingFile? = null
    var comparison by mutableStateOf<Comparison?>(null)
        private set

    fun beginCompare(fromPreview:Boolean) {
        val a=current?.takeIf { fromPreview && it.preview is Trace }?.let { CompareSlot(it,active,bundled) }
        comparison=Comparison(a)
    }
    fun closeCompare() { if(!busy) comparison=null }
    fun swapCompare() { if(!busy) comparison=comparison?.let { Comparison(it.b,it.a) } }
    fun useCurrent(right:Boolean) {
        val doc=current?.takeIf { it.preview is Trace } ?: return
        setSlot(right,CompareSlot(doc,active,bundled))
    }
    fun setSlot(right:Boolean,slot:CompareSlot) {
        comparison=comparison?.let { if(right) it.copy(b=slot) else it.copy(a=slot) }
    }

    fun compareSamplePlates() = task(R.string.loading) {
        comparison=withContext(Dispatchers.IO) {
            val sample="two-plates.gcode.3mf"
            withCopy(null,sample) { file ->
                val source=Recent(identify(file,sample))
                fun plate(i:Int)=CompareSlot(readDocument(file,sample,i,sliceOnly=true),source,sample)
                Comparison(plate(0),plate(1))
            }
        }
    }

    // Comparison never mutates the active preview, recent history or saved copies.
    fun compareFile(right:Boolean, uri:Uri?=null, entry:Recent?=null, sample:String?=null, plate:Int=0) =
        task(R.string.loading) { setSlot(right,readSlot(uri,entry,sample,plate)) }

    fun compareRecent(first:Recent,second:Recent) = task(R.string.loading) {
        // Publish only a complete pair. A failed or cancelled read leaves the selection intact.
        val a=readSlot(entry=first)
        val b=readSlot(entry=second)
        comparison=Comparison(a,b)
    }

    private suspend fun readSlot(uri:Uri?=null,entry:Recent?=null,sample:String?=null,plate:Int=0):CompareSlot =
        try {
            withContext(Dispatchers.IO) {
                if(uri==null && entry==null && sample==null) {
                    val doc=sampleDocument()
                    return@withContext CompareSlot(doc,null,null)
                }
                val name=entry?.item?.name ?: sample ?: app.contentResolver.printName(requireNotNull(uri))
                validate(isSliceName(name),R.string.compare_format)
                fun parse(file:File):CompareSlot {
                    val item=identify(file,name)
                    validate(entry==null || item.id==entry.item.id,R.string.err_changed)
                    val doc=readWithProgress(file,name,plate,sliceOnly=true)
                    return CompareSlot(doc,Recent(item,uri ?: entry?.uri,entry?.download),sample)
                }
                val local=entry?.let(::localCopy)
                if(local!=null && local.isFile) parse(local)
                else if(uri==null && entry?.uri==null && sample==null) fail(R.string.err_missing_copy)
                else withCopy(uri ?: entry?.uri,sample,::parse)
            }
        } catch(e:CancellationException) {throw e}
        catch(e:PreviewException) {throw e}
        catch(_:Exception) {fail(R.string.err_preview)}

    var finished by mutableStateOf<FinishedModel?>(null)
        private set
    val activeFavorite get() = index.favorites.find { it.id==active?.item?.id }
    val canFavorite get() = current?.preview is Mesh && active!=null && shelf!=null

    init {
        task {
            shelf = withContext(Dispatchers.IO) {
                // Clean up interrupted temporary imports left after process death.
                app.cacheDir.listFiles()?.filter {
                    it.isFile && it.name.startsWith("preview-") && it.name.endsWith(".tmp")
                }?.forEach { it.delete() }
                LocalShelf(File(app.noBackupFilesDir,"library"))
            }
            recent = store.state.recent.map { Recent(it) }
        }
    }

    private val store get() = shelf ?: fail(R.string.err_storage)
    private fun localCopy(entry:Recent)=entry.download?.takeIf { it.isFile } ?: shelf?.data(entry.item.id)
    fun receive(file:IncomingFile) {
        // Wait for shelf preferences at startup. Coalesce requests received during an import.
        if(busy) { pending=file; return }
        val uri=file.uri
        if(uri==null) { message=R.string.err_incoming; return }
        open(uri=uri,incomingMime=file.mime)
    }

    // Twelve 288 × 216 thumbnails use under 3 MiB. Keep grid returns free of placeholder flashes.
    private val favoriteImages=android.util.LruCache<String,ImageBitmap>(12)
    fun cachedFavorite(item:SavedFile)=favoriteImages.get(item.id)
    suspend fun favoriteImage(item:SavedFile):ImageBitmap? {
        val image=withContext(Dispatchers.IO) {
            android.graphics.BitmapFactory.decodeFile(store.image(item.id).path)?.asImageBitmap()
        } ?: return null
        if(index.favorites.any { it.id==item.id }) favoriteImages.put(item.id,image)
        return image
    }

    // Only bundled assets enter this cache. Keep the small images, never their parsed scenes.
    private val sampleImages=java.util.concurrent.ConcurrentHashMap<String,ImageBitmap>()
    fun cachedSample(name:String)=sampleImages[name]
    @OptIn(ExperimentalCoroutinesApi::class)
    private val sampleWorker=Dispatchers.IO.limitedParallelism(1)
    suspend fun sampleImage(name:String):ImageBitmap = withContext(sampleWorker) {
        sampleImages.getOrPut(name) {
            withCopy(null,name) { file ->
                when(val scene=readDocument(file,name).preview) {
                    is Mesh -> android.graphics.Bitmap.createBitmap(scene.thumbnailPixels(),THUMB_WIDTH,
                        THUMB_HEIGHT,android.graphics.Bitmap.Config.ARGB_8888).asImageBitmap()
                    is Trace -> FrameRequest(IntSize(THUMB_WIDTH,THUMB_HEIGHT),-.64,.42,1.14f,0f,0f,
                        scene.heights.lastIndex,false,0,false,false,null,false,true).render(scene,PlaybackCache())
                }
            }
        }
    }
    private fun task(label:Int=R.string.updating_files, block: suspend ()->Unit) {
        if (busy) return
        status=label
        reading=null
        busy=true
        dismissMessage()
        viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                message = (e as? PreviewException)?.reason ?: R.string.err_storage
            } finally {
                shelf?.let { index=it.state }
                reading=null
                loadingName=null
                busy=false
                if(isActive) pending?.let {
                    pending=null
                    receive(it)
                }
            }
        }
    }

    fun setRetention(enabled: Boolean) = task {
        withContext(Dispatchers.IO) { store.setRetention(enabled) }
        if (!enabled) recent=emptyList()
        detachRemovedSource()
    }

    fun clearRecent() = task {
        withContext(Dispatchers.IO) { store.clearRecent() }
        recent=emptyList()
        detachRemovedSource()
    }

    fun remove(item: SavedFile, favorite: Boolean) = task {
        withContext(Dispatchers.IO) {
            if (favorite) store.removeFavorite(item.id) else store.removeRecent(item.id)
        }
        if (favorite) favoriteImages.remove(item.id)
        else recent=recent.filterNot { it.item.id==item.id }
        detachRemovedSource()
    }

    // A locally reopened document may lose its last backing copy after a confirmed deletion.
    private fun detachRemovedSource() {
        val source=active ?: return
        if (source.uri!=null || source.download!=null || bundled!=null) return
        if ((store.state.recent+store.state.favorites).none { it.id==source.item.id }) {
            active=null
            current=null
            finished=null
            previewId++
        }
    }

    fun saveCurrent() {
        val mesh=current?.preview as? Mesh ?: return
        val source=active ?: return
        val sample=bundled
        task {
            withContext(Dispatchers.IO) {
                val item=source.item.copy(recordedAt=System.currentTimeMillis(),modelOnly=true)
                val local=localCopy(source)
                if (local!=null && local.isFile) store.favorite(local,item,thumbnail=mesh::writeThumbnail)
                else withCopy(source.uri,sample) { tmp ->
                    validate(identify(tmp,item.name).id==item.id,R.string.err_changed)
                    store.favorite(tmp,item,thumbnail=mesh::writeThumbnail)
                }
            }
        }
    }

    fun plate(index: Int) {
        val source=active ?: return
        val doc=current ?: return
        if(index==doc.selected || index !in doc.plates.indices) return
        task(R.string.loading) {
            // Check the content hash before restoring per-plate playback state.
            // A plate switch is not a new import and must not rewrite recent files.
            val slot=readSlot(entry=source,sample=bundled,plate=index)
            finished=null
            current=slot.doc
        }
    }

    // Keep at most one completed model. A late result must never replace another plate.
    suspend fun prepareFinished(doc: Document) {
        if (finished!=null || current!==doc) return
        val trace=doc.preview as? Trace ?: return
        val source=active
        val sample=bundled
        val result=withContext(Dispatchers.Default) {
            if (doc.builtIn) {
                if (app.supportsPreviewDetail()) {
                    try { return@withContext app.assets.open(BENCH_ASSET).use(::detailedBenchy) }
                    catch (e: CancellationException) { throw e }
                    catch (_: Exception) { /* Fall back to the compact sample. */ }
                }
                return@withContext app.assets.open("3dbenchy-model.bin").use(::benchyModel)
            }
            val detailed=app.supportsPreviewDetail()
            if (source==null) return@withContext reconstruct(trace,detailed) { ensureActive() }
            if (doc.plates.size==1) {
                val embedded = withContext(Dispatchers.IO) {
                    try {
                        fun inspect(file: File) = if (identify(file,source.item.name).id==source.item.id)
                            ZipFile(file).use { embeddedModel(doc,it) } else null
                        val local=localCopy(source)
                        if (local!=null && local.isFile) inspect(local)
                        else withCopy(source.uri,sample,::inspect)
                    } catch (e: CancellationException) { throw e }
                    catch (_: Exception) { null }
                }
                if (embedded!=null) return@withContext embedded
            }
            reconstruct(trace,detailed) { ensureActive() }
        }
        if (current===doc) finished=result
    }

    fun reopen(entry: Recent) {
        if(isPreview(entry)) navigate(Tab.Preview) else open(uri=entry.uri,saved=entry.item)
    }

    fun isPreview(entry:Recent)=current!=null && active?.item?.matchesPreview(entry.item)==true

    fun isCurrentSample(file:String?)=if(file==null) current?.builtIn==true else bundled==file

    fun openSample(file:String?=null) {
        if(isCurrentSample(file)) navigate(Tab.Preview) else open(sample=file)
    }

    private inline fun <T> withCopy(uri: Uri?, sample: String?, action: (File)->T): T {
        val tmp = File.createTempFile("preview-",".tmp",app.cacheDir)
        try {
            val stream = if (sample!=null) app.assets.open(sample)
                else app.contentResolver.openInputStream(requireNotNull(uri)) ?: fail(R.string.err_read)
            stream.use { input -> tmp.outputStream().use { input.copyBounded(it,MAX_FILE) } }
            return action(tmp)
        } finally { tmp.delete() }
    }

    private fun readWithProgress(file:File,name:String,plate:Int,sliceOnly:Boolean=false):Document {
        loadingName=name
        reading=null
        val progress=SliceReadProgress(name)
        return readDocument(file,name,plate,sliceOnly) {
            progress.update(it)
            if(reading==null) reading=progress
        }
    }

    private fun load(uri: Uri?, sample: String?, type: Import, saved: SavedFile?,
                     incomingMime:String?): Pair<Document,Recent?> {
        if(uri==null && sample==null && saved==null) {
            loadingName="3DBenchy"
            return sampleDocument() to null
        }
        val name = sample ?: saved?.name ?: app.contentResolver.printName(requireNotNull(uri),incomingMime)
        if(!type.accepts(name)) fail(when(type) {
            Import.Code -> R.string.choose_code
            Import.Model,Import.Favorite -> R.string.choose_model
            else -> R.string.err_format
        })

        fun parse(file: File, local: SavedFile?): Pair<Document,Recent> {
            val doc=readWithProgress(file,name,0)
            val item=(local ?: identify(file,name)).copy(recordedAt=System.currentTimeMillis(),modelOnly=doc.preview is Mesh)
            val mesh=doc.preview as? Mesh
            if(mesh?.hiddenHelpers==true && shelf?.state?.favorites?.any { it.id==item.id }==true) {
                try {
                    store.refreshThumbnail(item.id,mesh::writeThumbnail)
                    favoriteImages.remove(item.id)
                } catch (_:java.io.IOException) { /* A stale thumbnail must not block a preview. */ }
            }
            try {
                if (type==Import.Favorite) {
                    if(mesh==null) fail(R.string.err_favorite_format)
                    store.favorite(file,item,addRecent=true,thumbnail=mesh::writeThumbnail)
                } else if (sample==null && shelf?.state?.retain==true) {
                    store.remember(file,item)
                }
            } catch (_: java.io.IOException) { fail(R.string.err_storage) }
            return doc to Recent(item,uri)
        }
        if (saved!=null && sample==null) {
            val local=shelf?.data(saved.id)
            if(local!=null && local.isFile) return parse(local,saved)
            if(uri==null) fail(R.string.err_missing_copy)
        }
        return withCopy(uri,sample) { parse(it,null) }
    }

    fun open(uri: Uri? = null, sample: String? = null,
             type: Import = Import.Any, saved: SavedFile? = null, incomingMime:String?=null) = task(R.string.loading) {
        val loaded = try {
            withContext(Dispatchers.IO) { load(uri,sample,type,saved,incomingMime) }
        } catch (e: CancellationException) { throw e }
        catch (e: PreviewException) { throw e }
        catch (_: SecurityException) { fail(R.string.err_access) }
        catch (_: Exception) { fail(R.string.err_preview) }
        publish(loaded.first,loaded.second,sample)
    }

    fun savedModel(model:FeaturedModel)=
        (index.favorites+index.recent).firstOrNull { it.id==model.hash }

    fun viewing(model:FeaturedModel)=active?.item?.id==model.hash

    fun openOnline(link:GitHubPrint,useApi:Boolean=true) {
        val model=featuredModels.find { it.link.path==link.path }
        if(model!=null) {
            if(viewing(model)) return navigate(Tab.Preview)
            savedModel(model)?.let { return reopen(Recent(it)) }
        }
        task(R.string.web_downloading) {
            val ready=CompletableDeferred<SavedFile>()
            val progress=SliceReadProgress(link.name,download=true) { ready.cancel() }
            loadingName=link.name
            reading=progress
            val tmp=File.createTempFile("preview-",".tmp",app.cacheDir)
            var keep=false
            try {
                // Let Back release the UI even if the platform is waiting for DNS or a TLS read.
                // The worker never publishes a document. Only this task owns the preview.
                viewModelScope.launch(Dispatchers.IO) {
                    try { ready.complete(link.fetch(tmp,progress,model,useApi)) }
                    catch(e:Exception) { ready.completeExceptionally(e) }
                    finally { if(progress.cancelled) tmp.delete() }
                }
                val file=ready.await()
                status=R.string.loading
                val (doc,entry)=withContext(Dispatchers.IO) {
                    val parsed=try { readWithProgress(tmp,link.name,0) }
                        catch(e:CancellationException) { throw e }
                        catch(e:PreviewException) { throw e }
                        catch(_:Exception) { fail(R.string.err_preview) }
                    val item=file.copy(recordedAt=System.currentTimeMillis(),modelOnly=parsed.preview is Mesh)
                    ensureActive()
                    if(store.state.retain) store.remember(tmp,item)
                    parsed to Recent(item,download=if(store.state.retain) null else tmp)
                }
                publish(doc,entry,null)
                keep=entry.download!=null
            } catch(e:PreviewException) {
                if(e.reason==R.string.web_timeout || e.reason==R.string.web_failed) {
                    retryApi=!useApi
                    retryLink=link
                }
                throw e
            } finally {
                if(!ready.isCompleted) progress.cancel()
                if(!keep) tmp.delete()
            }
        }
    }

    override fun onCleared() {
        reading?.cancel()
        active?.download?.delete()
        super.onCleared()
    }

    private fun publish(doc:Document,entry:Recent?,sample:String?) {
        val uri=entry?.uri
        active?.download?.delete()
        comparison=null
        active=entry
        bundled=sample
        finished=null
        previewId++
        current=doc
        if (entry!=null && sample==null && (uri!=null || index.retain)) {
            val stored=shelf?.state?.recent.orEmpty()
            val refs=recent.filter { it.uri!=null && it.uri!=uri && it.item.id!=entry.item.id }
            recent=(listOf(entry)+stored.map { Recent(it) }+refs).distinctBy { it.item.id }.take(RECENT_LIMIT)
        }
        navigate(Tab.Preview)
    }
}

internal val green = Color(0xff215841)
internal val ink = Color(0xff152b24)
internal val muted = Color(0xff465f55)
internal val paper = Color(0xfff1f5f1)
internal val round = RoundedCornerShape(18.dp)
@Composable
internal fun LanguageMenu() {
    var expanded by remember { mutableStateOf(false) }
    Box {
        val locale=AppCompatDelegate.getApplicationLocales()[0]
        Row(Modifier.fillMaxWidth().heightIn(min=51.dp).clickable { expanded=true },verticalAlignment=Alignment.CenterVertically,
            horizontalArrangement=Arrangement.spacedBy(11.dp)) {
            PanelIcon(R.drawable.ic_language)
            Text(stringResource(R.string.language),Modifier.weight(1f),fontSize=15.sp,fontWeight=FontWeight.Medium)
            Text(locale?.getDisplayName(locale) ?: stringResource(R.string.system_language),color=muted,fontSize=12.sp,
                maxLines=1,overflow=TextOverflow.Ellipsis,modifier=Modifier.widthIn(max=138.dp))
            Icon(painterResource(R.drawable.ic_arrow),null,Modifier.size(17.dp),tint=muted)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            val current = AppCompatDelegate.getApplicationLocales()
            val choices = listOf(
                "" to stringResource(R.string.system_language),
                "en" to "English",
                "zh-Hans" to "简体中文",
                "zh-Hant" to "繁體中文"
            )
            choices.forEach { (tag, label) ->
                val selected = current.toLanguageTags() == tag
                DropdownMenuItem(
                    text = { Text(label, color = if (selected) green else ink) },
                    trailingIcon = { if (selected) Text("✓", color = green) },
                    onClick = {
                        expanded = false
                        if (!selected) AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag))
                    }
                )
            }
        }
    }
}

@Composable
internal fun Workshop(vm: WorkshopState) {
    MaterialTheme(colorScheme=lightColorScheme(primary=green,background=paper,onBackground=ink,
        surface=Color.White,onSurface=ink,surfaceContainerHigh=Color.White,surfaceContainer=paper,
        surfaceContainerLow=paper,surfaceVariant=tint,outline=muted,onSurfaceVariant=muted,secondaryContainer=Color(0xffd8ebdf),onSecondaryContainer=green)) {
        Surface(Modifier.fillMaxSize(),color=paper) {
            val pick=rememberPrintPicker { type,uri -> vm.open(uri,type=type) }
            WorkshopPages(vm,pick)
            LoadingOverlay(vm)
            UpdatePrompt(vm)
            vm.message?.let { msg ->
                AlertDialog(onDismissRequest=vm::dismissMessage,title={Text(stringResource(if(msg==R.string.err_storage || msg==R.string.err_changed || msg==R.string.animation_failed)
                    R.string.operation_failed else R.string.open_failed))},
                    text={Text(stringResource(msg))},confirmButton={TextButton(vm::dismissMessage){Text(stringResource(R.string.dismiss))}},
                    dismissButton={
                        val retry=vm.retryLink
                        if(retry!=null) {
                            TextButton(vm::retryOnline) { Text(stringResource(R.string.solid_retry)) }
                        } else if(msg==R.string.err_access || msg==R.string.err_incoming || msg==R.string.err_format ||
                            msg==R.string.err_name || msg==R.string.err_read || msg==R.string.web_missing) {
                            TextButton({
                                vm.dismissMessage()
                                pick(Import.Any)
                            }) { Text(stringResource(R.string.import_file)) }
                        }
                    })
            }
        }
    }
}

@Composable
internal fun PreviewPanel(vm: WorkshopState, doc: Document, mode:PreviewMode, setMode:(PreviewMode)->Unit,
                          fullscreen: Boolean, toggle: ()->Unit, wide:Boolean,compact:Boolean,overlay:Boolean,
                          favorite: @Composable ()->Unit) {
    val locale = LocalConfiguration.current.locales[0]
    val number = remember(locale) {
        NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = 3 }
    }
    val p = doc.preview
    val trace = p as? Trace
    val paths = trace?.let { rememberPlayer(it) }
    val growth = trace?.let { rememberPlayer(it,animation=true) }
    val player = if(mode==PreviewMode.Animation) growth else paths
    val printPose=rememberSaveable(saver=ModelPose.saver) { ModelPose() }
    var jump by rememberSaveable { mutableStateOf(false) }
    var mask by rememberSaveable { mutableIntStateOf(0) }
    val pose=rememberSaveable(saver=ModelPose.saver) {
        ModelPose(homeZoom=if(trace!=null && doc.builtIn) 1.25f else 1f)
    }
    if (jump && player!=null) LayerDialog(player.trace,player.layer,{jump=false}) { player.selectLayer(it); jump=false }
    val viewingResult=trace!=null && mode==PreviewMode.Finished
    val result=if(viewingResult) vm.finished else null
    var failed by remember(doc) { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    val pathPose=rememberSaveable(saver=PathPose.saver(doc.builtIn)) { PathPose(doc.builtIn) }
    LaunchedEffect(doc,viewingResult,retry) {
        if (viewingResult && result==null) {
            failed=false
            try { vm.prepareFinished(doc) }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { failed=true }
        }
    }
    val scroll = rememberTabScroll(vm)
    var selection by rememberSaveable { mutableIntStateOf(-1) }
    var showPrinter by rememberSaveable { mutableStateOf(false) }
    val side=wide && !fullscreen
    val focusTitle:@Composable ()->Unit={
        Column(Modifier.fillMaxWidth().headerEntrance(mode).padding(horizontal=2.dp).padding(top=6.dp,bottom=14.dp)) {
            Text(stringResource(if(trace==null) R.string.model else mode.label),fontWeight=FontWeight.Bold,
                fontSize=16.sp,lineHeight=20.sp)
            Text(doc.displayName(vm.bundled),
                color=muted,fontSize=12.sp,lineHeight=16.sp,maxLines=1,overflow=TextOverflow.MiddleEllipsis)
        }
    }
    val plates:@Composable ()->Unit={
        PlatePicker(doc,side) { player?.pause();vm.plate(it) }
    }
    val modes:@Composable ()->Unit={
        if(trace!=null) SliceModes(compact,mode) {
            if(it!=mode) {
                player?.pause()
                setMode(it)
            }
        }
    }
    val details:@Composable ()->Unit={
        if(trace!=null && player!=null) {
            PathTypes(trace,player.visibleLayer,number,mask) { mask=it }
            if(!side || mode==PreviewMode.Paths) PrintProfile(trace.settings,number,trace.bounds)
            PrinterCheck(trace,vm)
            SliceStats(trace,number,vm)
            if(doc.builtIn) CompareEntry { vm.beginCompare(true) }
        }
    }
    val lower:@Composable (Dp,Boolean)->Unit={ inspectorHeight,compactMotion ->
        when(p) {
            is Trace -> {
                val playback=requireNotNull(player)
                when(mode) {
                    PreviewMode.Paths -> {
                        Panel { PlaybackControls(playback,number,showMotion=true,compactMotion=compactMotion) }
                        PrintLayerCard(playback,number) { playback.pause();jump=true }
                    }
                    PreviewMode.Animation -> Panel { PlaybackControls(playback,number) }
                    PreviewMode.Finished -> if(result!=null) {
                        ModelInspector(result.mesh,number,selection,Modifier.fillMaxWidth().heightIn(max=360.dp),
                            {selection=it},result.source)
                    }
                }
                if(side && mode!=PreviewMode.Paths) PrintProfile(p.settings,number,p.bounds)
                if(mode==PreviewMode.Animation) AnimationDetails(playback,number) { playback.pause();jump=true }
                if(!side) details()
            }
            is Mesh -> {
                ModelInspector(p,number,selection,Modifier.fillMaxWidth().heightIn(max=inspectorHeight),{selection=it})
                doc.project?.let { PrintProfile(it,number) }
            }
        }
    }
    // Keep one composition slot for the viewport across full-screen and rotation changes.
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val focusWidth=if(fullscreen && player!=null && !viewingResult) focusPanelWidth(maxWidth,maxHeight) else 0.dp
        val focusSide=focusWidth>0.dp
        val panelWidth=if(side) previewSidebarWidth(maxWidth) else focusWidth
        val stacked=!fullscreen && !side
        var titleSize by remember { mutableIntStateOf(0) }
        val headerHeight=if(titleSize>0) with(LocalDensity.current) { titleSize.toDp() }
            else if(compact) 40.dp else 72.dp
        val sideTitle=side && compact && maxHeight<315.dp
        val tight=stacked && maxHeight<710.dp
        val top=if(sideTitle || tight) 4.dp else if(side) headerHeight+22.dp else if(stacked) 8.dp else 0.dp
        var stackedHeader by remember { mutableIntStateOf(0) }
        val density=LocalDensity.current
        val dock=if(overlay) dockSpace else 12.dp
        fun titleSpace()=with(density) { stackedHeader.toDp() }+top+12.dp
        fun portraitHeight()=previewFrameHeight(maxHeight,mode,titleSpace(),dock,trace!=null && !viewingResult)
        val compactStatus=stacked && mode==PreviewMode.Paths && inlineMotion(maxHeight-titleSpace()-dock)
        val showViewTitle=!fullscreen && !compact && !tight
        val inspectorHeight=if(stacked && p is Mesh) (maxHeight-portraitHeight()-24.dp).coerceIn(210.dp,480.dp)
            else (maxHeight-68.dp).coerceAtLeast(184.dp)
        val sidebarScroll=key(mode) { rememberTabScroll(vm) }
        val focusScroll=rememberScrollState()
        val showDetailsBelow=side && trace!=null
        val pageScroll=rememberTabScroll(vm)
        // On short split-screen windows keep a usable canvas and let controls scroll below it.
        val minimum=if(fullscreen && !focusSide && player!=null && !viewingResult) {
            if(player.animation) 470.dp else 560.dp
        } else 0.dp
        val height=maxOf(maxHeight,minimum)
        Column(Modifier.fillMaxSize().then(when {
            showDetailsBelow -> Modifier.verticalScroll(pageScroll)
            maxHeight<minimum -> Modifier.verticalScroll(focusScroll)
            else -> Modifier
        }),
            verticalArrangement=Arrangement.spacedBy(12.dp)) {
            Box(Modifier.fillMaxWidth().height(height)) {
                if(side && !sideTitle) Box(Modifier.fillMaxWidth().padding(top=10.dp).onSizeChanged { titleSize=it.height }) {
                    PreviewHeader(vm,doc,compact,favorite)
                }
                Column(Modifier.fillMaxSize().padding(end=if(side || focusSide) panelWidth+16.dp else 0.dp,top=if(side) top else 0.dp)
                    .then(if(stacked) Modifier.verticalScroll(scroll).padding(top=if(stacked) top else 0.dp,bottom=if(overlay) dockSpace else 12.dp) else Modifier),
                    verticalArrangement=Arrangement.spacedBy(if(fullscreen) 0.dp else 12.dp)) {
                    if(fullscreen && !focusSide) focusTitle()
                    if(stacked) Column(Modifier.fillMaxWidth().onSizeChanged { stackedHeader=it.height },
                        verticalArrangement=Arrangement.spacedBy(if(tight) 6.dp else 12.dp)) {
                        PreviewHeader(vm,doc,compact || tight,favorite)
                        plates()
                        modes()
                    }
                    // Column measures the header first. Read its height in the same layout pass
                    // so the viewport and its controls never render at a guessed size.
                    val frame=if(stacked) Modifier.layout { measurable,constraints ->
                        val h=constraints.constrainHeight(portraitHeight().roundToPx())
                        val child=measurable.measure(constraints.copy(minHeight=h,maxHeight=h))
                        layout(child.width,child.height) { child.placeRelative(0,0) }
                    } else Modifier.weight(1f)
                    ViewportFrame(frame.fillMaxWidth(),fullscreen) {
                        when (val visible=if(viewingResult) result?.mesh else p) {
                            null -> Box(Modifier.fillMaxSize().clip(round).background(Color(0xff102a23)),contentAlignment=Alignment.Center) {
                                Column(Modifier.padding(22.dp),horizontalAlignment=Alignment.CenterHorizontally,
                                    verticalArrangement=Arrangement.spacedBy(14.dp)) {
                                    if(!failed) CircularProgressIndicator(color=Color(0xffabe8be))
                                    Text(stringResource(if(failed) R.string.solid_unavailable else R.string.solid_building),
                                        color=Color.White,fontSize=14.sp)
                                    if(failed) Button({retry++}) { Text(stringResource(R.string.solid_retry)) }
                                }
                            }
                            is Trace -> if (mode==PreviewMode.Animation && player!=null) {
                                DepositionView(player,printPose,fullscreen,toggle,doc.builtIn,showViewTitle,wide && !compact) {
                                    player.pause()
                                    setMode(PreviewMode.Paths)
                                    vm.message=R.string.animation_failed
                                }
                            } else if (player!=null) {
                                TraceView(visible,player.layer,player.single,mask,Modifier.fillMaxSize(),
                                    player.cursor,fullscreen,toggle,vm.showTravel,doc.builtIn,pathPose,side || focusSide,
                                    player.scrubbing) { player.displayed=it }
                            }
                            is Mesh -> {
                                Surface(Modifier.fillMaxSize(),shape=round,border=BorderStroke(1.dp,line)) {
                                    Column(Modifier.padding(horizontal=if(wide && !compact) 8.dp else 0.dp,
                                        vertical=0.dp).padding(top=if(showViewTitle) 0.dp else 8.dp)) {
                                        if(showViewTitle) ViewTitle(pose)
                                        key(visible) {
                                            MeshView(visible,pose,Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(12.dp)),selection) { index ->
                                                selection=index
                                                if(index>=0) showPrinter=false
                                            }
                                        }
                                        ModelControls(pose)
                                    }
                                }
                                ExpandButton(fullscreen,Modifier.align(Alignment.TopEnd).padding(end=if(wide) 16.dp else 8.dp,
                                    top=if(showViewTitle) 48.dp else 16.dp),toggle)
                                visible.instances.getOrNull(selection)?.let { part ->
                                    TextButton({selection=-1},Modifier.align(Alignment.TopStart)
                                        .padding(start=10.dp,top=if(showViewTitle) 48.dp else 16.dp,end=72.dp),
                                        colors=ButtonDefaults.textButtonColors(containerColor=Color(0xe6223933),
                                            contentColor=Color(0xffffdc8b))) {
                                        Text(stringResource(R.string.selected_part,instanceName(part,selection)),
                                            maxLines=1,overflow=TextOverflow.Ellipsis,fontSize=13.sp)
                                        Text("  ×",fontSize=17.sp)
                                    }
                                }
                            }
                        }
                    }
                    if (fullscreen && !focusSide && player!=null && !viewingResult) {
                        Box(Modifier.fillMaxWidth().sectionEntrance(mode,105)) {
                            if(player.animation) AnimationFocus(player,number) { player.pause(); jump=true }
                            else FocusControls(player,number) { player.pause(); jump=true }
                        }
                    }
                    if(stacked) lower(inspectorHeight,compactStatus)
                }
                if(focusSide && player!=null) {
                    Column(Modifier.align(Alignment.TopEnd).width(panelWidth).fillMaxHeight().sectionEntrance(mode,90)
                        .verticalScroll(focusScroll).padding(end=4.dp,bottom=6.dp),
                        verticalArrangement=Arrangement.spacedBy(7.dp)) {
                        focusTitle()
                        if (!player.animation) {
                            Surface(shape=round,border=BorderStroke(1.dp,line)) { PathViewControls(pathPose) }
                        }
                        FocusSidebar(player,number) { player.pause(); jump=true }
                    }
                } else if(side && p is Mesh) {
                    Column(Modifier.align(Alignment.TopEnd).width(panelWidth).fillMaxHeight().padding(top=top),
                        verticalArrangement=Arrangement.spacedBy(6.dp)) {
                        if(sideTitle) PreviewHeader(vm,doc,true,favorite)
                        val profile=doc.project
                        if(profile!=null) {
                            PreviewSwitch(listOf(R.string.parts_tab,R.string.device_tab),if(showPrinter) 1 else 0) {
                                showPrinter=it==1
                            }
                        }
                        if(showPrinter && profile!=null) {
                            Column(Modifier.weight(1f).verticalScroll(sidebarScroll).sectionEntrance(true),
                                verticalArrangement=Arrangement.spacedBy(10.dp)) {
                                PrintProfile(profile,number)
                            }
                        } else {
                            ModelInspector(p,number,selection,Modifier.fillMaxWidth().weight(1f).sectionEntrance(false),
                                { selection=it })
                        }
                    }
                } else if(side) {
                    val spacing=Arrangement.spacedBy(if(compact) 8.dp else 10.dp)
                    Column(Modifier.align(Alignment.TopEnd).width(panelWidth).fillMaxHeight()
                        .padding(top=top),verticalArrangement=spacing) {
                        if(!sideTitle) modes()
                        Column(Modifier.weight(1f).verticalScroll(sidebarScroll).padding(bottom=10.dp),
                            verticalArrangement=spacing) {
                            if(sideTitle) {
                                PreviewHeader(vm,doc,true,favorite)
                                modes()
                            }
                            plates()
                            if(trace!=null && mode==PreviewMode.Paths) {
                                Surface(shape=round,border=BorderStroke(1.dp,line)) { PathViewControls(pathPose) }
                            }
                            lower(inspectorHeight,compact)
                        }
                    }
                }
            }
            if(showDetailsBelow) details()
        }
    }
}

@Composable
internal fun SmallAction(label:String,modifier:Modifier=Modifier,click:()->Unit) {
    TextButton(click,modifier,shape=RoundedCornerShape(12.dp),contentPadding=PaddingValues(horizontal=8.dp),
        colors=ButtonDefaults.textButtonColors(containerColor=tint,contentColor=green)) {
        Text(label,fontSize=12.sp,lineHeight=16.sp)
    }
}
