package ai.localstudio.litter

import ai.localstudio.kit.Action
import ai.localstudio.kit.Answer
import ai.localstudio.kit.Change
import ai.localstudio.kit.Delivery as Sending
import ai.localstudio.kit.Device
import ai.localstudio.kit.Hit
import ai.localstudio.kit.HostView
import ai.localstudio.kit.InboxRow
import ai.localstudio.kit.InboxSection
import ai.localstudio.kit.Level
import ai.localstudio.kit.LinkState
import ai.localstudio.kit.Model
import ai.localstudio.kit.Offer
import ai.localstudio.kit.Phone
import ai.localstudio.kit.Platform
import ai.localstudio.kit.Project
import ai.localstudio.kit.Prompt
import ai.localstudio.kit.Query
import ai.localstudio.kit.Shown
import ai.localstudio.kit.Start
import ai.localstudio.kit.Waker
import ai.localstudio.kit.readLink
import android.net.ConnectivityManager
import android.net.Network
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Choreographer
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.coroutines.resume
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.suspendCancellableCoroutine

sealed interface Pairing {
    data object Idle : Pairing
    data class Offered(val offer: Offer, val link: String) : Pairing
    data object Working : Pairing
    data class Failed(val message: String, val link: String) : Pairing
}

@Immutable
data class Catalog(val projects: List<Project>, val models: List<Model>)

class Message(val level: Level, val text: String)

private const val FRAME_MS = 16L

class AskFailed(message: String) : Exception(message)

@Stable
class Store(private val app: Litter) : Waker {
    private val main = Handler(Looper.getMainLooper())
    private val frame = Choreographer.FrameCallback { drain() }
    private var drainedAt = 0L
    private val asks = HashMap<String, CancellableContinuation<Result<Answer>>>()
    private val forks = HashSet<String>()
    private val notifications = Notifications(app)
    private var front = false
    private var opened: Pair<String, String>? = null
    private var link = ""
    private var resting = CompletableDeferred(Unit)

    val preferences = Preferences(app)
    val drafts = Drafts(app.noBackupFilesDir.resolve("drafts"))
    val transcript = Transcript(MainScope())
    val navigator = Navigator(::followStack)

    var hosts by mutableStateOf<List<HostView>?>(null)
        private set
    var sections by mutableStateOf<List<InboxSection>?>(null)
        private set
    var shown by mutableStateOf<Shown?>(null)
        private set
    var pairing by mutableStateOf<Pairing>(Pairing.Idle)
        private set
    var starting by mutableStateOf<String?>(null)
        private set
    var working by mutableStateOf<Pair<String, String>?>(null)
        private set
    val messages = mutableStateListOf<Message>()
    val catalogs = mutableStateMapOf<String, Catalog>()

    private val phone = Phone(
        Secrets.folder(app).apply { mkdirs() }.path,
        Secrets.identity(app),
        Device("${Build.MANUFACTURER} ${Build.MODEL}".replaceFirstChar(Char::uppercase), Platform.ANDROID),
        this,
    )

    init {
        watchNetwork()
    }

    override fun wake() {
        main.post {
            if (SystemClock.uptimeMillis() - drainedAt >= FRAME_MS) drain()
            else Choreographer.getInstance().postFrameCallback(frame)
        }
    }

    fun setFront(on: Boolean) {
        if (front == on) return
        front = on
        if (on) {
            resting.complete(Unit)
            notifications.clear(navigator.thread)
        } else {
            resting = CompletableDeferred()
            drafts.save()
        }
        phone.setForeground(on)
        if (!on) {
            drain()
            Delivery.hold(app)
        }
    }

    suspend fun awaitResting() = resting.await()

    fun pair(link: String) {
        this.link = link
        pairing = Pairing.Working
        navigator.push(Screen.Pair)
        phone.pair(link)
    }

    fun offer(link: String) {
        val offer = readLink(link)
        pairing =
            if (offer == null) Pairing.Failed("That link is not a Local Studio pairing link.", link)
            else Pairing.Offered(offer, link)
        navigator.push(Screen.Pair)
    }

    fun clearPairing() {
        if (pairing != Pairing.Working) pairing = Pairing.Idle
    }

    fun forget(host: String) {
        catalogs.remove(host)
        navigator.leave { it is Screen.Thread && it.host == host || it is Screen.Changes && it.host == host }
        phone.forgetHost(host)
    }

    fun loadOlder() = phone.loadOlder()

    fun reconnect() = phone.networkChanged()

    fun send(host: String, thread: String, prompt: Prompt, delivery: Sending) {
        phone.send(host, thread, prompt, delivery)
    }

    fun start(host: String, start: Start) {
        starting = phone.start(host, start)
        drafts.drop(Drafts.NEW)
    }

    fun startAnywhere(project: String?, start: Start) {
        starting = phone.startAnywhere(project, start)
        drafts.drop(Drafts.NEW)
    }

    fun openHit(host: String, hit: Hit, query: String) {
        navigator.open(Screen.Thread(host, hit.thread, hit.title))
        phone.openAt(host, hit.thread, hit.snippet, query)
    }

    fun tell(level: Level, text: String) {
        messages.add(Message(level, text))
    }

    fun git(host: String, title: String, action: Action) {
        working = phone.act(host, action) to title
    }

    fun act(host: String, action: Action) {
        val request = phone.act(host, action)
        if (action is Action.Fork) forks.add(request)
    }

    fun archive(host: String, thread: String) {
        act(host, Action.Archive(thread, true))
        leave(host, thread)
    }

    fun delete(host: String, thread: String) {
        act(host, Action.Delete(thread))
        drafts.drop(Drafts.key(host, thread))
        leave(host, thread)
    }

    private fun leave(host: String, thread: String) = navigator.leave {
        it is Screen.Thread && it.host == host && it.thread == thread ||
            it is Screen.Changes && it.host == host && it.thread == thread
    }

    fun retry(request: String) = phone.retry(request)

    fun discard(request: String) = phone.discard(request)

    suspend fun ask(host: String, query: Query): Result<Answer> = suspendCancellableCoroutine { waiting ->
        val request = phone.ask(host, query)
        asks[request] = waiting
        waiting.invokeOnCancellation { main.post { asks.remove(request) } }
    }

    private fun followStack() {
        val thread = navigator.thread
        val wanted = thread?.let { it.host to it.thread }
        if (wanted == opened) return
        opened = wanted
        if (thread == null) {
            phone.closeThread()
            return
        }
        transcript.show(thread.host, thread.thread)
        notifications.clear(thread)
        phone.open(thread.host, thread.thread)
    }

    fun isOnline(host: String) = hosts.orEmpty().any { it.id == host && it.link is LinkState.Online }

    fun row(host: String, thread: String): InboxRow? =
        sections?.firstNotNullOfOrNull { section -> section.rows.find { it.host == host && it.row.id == thread } }

    private fun drain() {
        drainedAt = SystemClock.uptimeMillis()
        phone.tick().forEach(::apply)
    }

    private fun apply(change: Change) {
        when (change) {
            is Change.Hosts -> showHosts(change.hosts)
            is Change.Inbox -> sections = change.sections
            is Change.Catalog -> catalogs[change.host] = Catalog(change.projects, change.models)
            is Change.Shown -> change.shown?.let { shown = it }
            is Change.Items -> transcript.replace(change)
            is Change.Insert -> transcript.insert(change)
            is Change.Put -> transcript.put(change)
            is Change.Place -> transcript.reach(change)
            is Change.Draft -> drafts.of(Drafts.key(change.host, change.thread)).giveBack(Prompt(change.text, emptyList()))
            is Change.Done -> finished(change.request)
            is Change.Paired -> {
                pairing = Pairing.Idle
                navigator.root(Screen.Inbox)
            }
            is Change.PairFailed -> pairing = Pairing.Failed(change.message, link)
            is Change.Started -> started(change)
            is Change.Unsent -> unsent(change)
            is Change.Answer -> asks.remove(change.request)?.resume(Result.success(change.answer))
            is Change.Failed -> {
                val waiting = asks.remove(change.request)
                forks.remove(change.request)
                finished(change.request)
                if (waiting == null) tell(Level.ERROR, change.message)
                else waiting.resume(Result.failure(AskFailed(change.message)))
            }
            is Change.Alert -> alert(change)
            is Change.Notice -> tell(change.level, change.text)
            Change.Resting -> resting.complete(Unit)
        }
    }

    private fun showHosts(next: List<HostView>) {
        hosts = next
        if (next.isEmpty() && navigator.stack.first() != Screen.Pair) navigator.root(Screen.Pair)
    }

    private fun finished(request: String) {
        if (working?.first == request) working = null
    }

    private fun started(change: Change.Started) {
        val mine = change.request == starting
        if (mine) starting = null
        val wanted = forks.remove(change.request) || mine && navigator.stack.last() == Screen.NewThread
        if (wanted && front) navigator.open(Screen.Thread(change.host, change.thread, ""))
    }

    private fun unsent(change: Change.Unsent) {
        if (change.request == starting) starting = null
        drafts.of(Drafts.NEW).giveBack(change.prompt)
        tell(Level.ERROR, change.message)
    }

    private fun alert(change: Change.Alert) {
        val visible = front && navigator.thread?.let { it.host == change.host && it.thread == change.thread } == true
        if (!visible && preferences.notifications) notifications.show(change)
    }

    private fun watchNetwork() {
        val connectivity = app.getSystemService(ConnectivityManager::class.java)
        var current = connectivity.activeNetwork
        connectivity.registerDefaultNetworkCallback(
            object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    if (network == current) return
                    current = network
                    phone.networkChanged()
                }

                override fun onLost(network: Network) {
                    current = null
                }
            },
            main,
        )
    }
}
