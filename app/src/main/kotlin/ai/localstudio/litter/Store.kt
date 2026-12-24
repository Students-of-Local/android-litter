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
import ai.localstudio.kit.Item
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
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.coroutines.resume
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.channels.consumeEach
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine

sealed interface Pairing {
    data object Idle : Pairing
    data class Offered(val offer: Offer, val link: String) : Pairing
    data class Working(val link: String) : Pairing
    data class Failed(val message: String, val link: String) : Pairing
}

private sealed interface Request {
    data object Start : Request
    data object Fork : Request
    class Git(val title: String) : Request
    class Ask(val answer: CancellableContinuation<Result<Answer>>) : Request
}

@Immutable
data class Catalog(val projects: List<Project>, val models: List<Model>)

class Message(val level: Level, val text: String)

private const val FRAME_MS = 16L

class AskFailed(message: String) : Exception(message)

val InboxRow.key: ThreadKey get() = ThreadKey(host, row.id)

@Stable
class Store(private val app: Litter) : Waker {
    private val scope = MainScope()
    private val rings = Channel<Unit>(Channel.CONFLATED)
    private val resting = MutableStateFlow(true)
    private val requests = mutableStateMapOf<String, Request>()
    private val notifications = Notifications(app)
    private var front = false

    val preferences = Preferences(app)
    val drafts = Drafts(app.noBackupFilesDir.resolve("drafts"))
    val messages = mutableStateListOf<Message>()
    val catalogs = mutableStateMapOf<String, Catalog>()

    var stack by mutableStateOf<List<Screen>>(listOf(Screen.Inbox))
        private set
    var page by mutableStateOf(Page())
        private set
    var hosts by mutableStateOf<List<HostView>?>(null)
        private set
    var sections by mutableStateOf<List<InboxSection>?>(null)
        private set
    var shown by mutableStateOf<Shown?>(null)
        private set
    var pairing by mutableStateOf<Pairing>(Pairing.Idle)
        private set
    val entries: List<Entry> by derivedStateOf { grouped(page.cells) }
    val starting: Boolean by derivedStateOf { requests.containsValue(Request.Start) }
    val working: String? by derivedStateOf { requests.values.firstNotNullOfOrNull { (it as? Request.Git)?.title } }

    private val phone = Phone(
        Secrets.folder(app).apply { mkdirs() }.path,
        Secrets.identity(app),
        Device("${Build.MANUFACTURER} ${Build.MODEL}".replaceFirstChar(Char::uppercase), Platform.ANDROID),
        this,
    )

    init {
        scope.launch {
            rings.consumeEach {
                drain()
                delay(FRAME_MS)
            }
        }
        scope.launch { networks().distinctUntilChanged().drop(1).filterNotNull().collect { phone.networkChanged() } }
    }

    override fun wake() {
        rings.trySend(Unit)
    }

    fun setFront(on: Boolean) {
        if (front == on) return
        front = on
        resting.value = on
        if (on) stack.thread?.let(notifications::clear) else drafts.save()
        phone.setForeground(on)
        if (!on) {
            drain()
            Delivery.hold(app)
        }
    }

    suspend fun awaitResting() {
        resting.first { it }
    }

    fun push(screen: Screen) = go(stack.with(screen))

    fun back() = go(stack.back())

    fun open(thread: Screen.Thread) = go(listOf(Screen.Inbox, thread))

    private fun go(next: List<Screen>) {
        val before = stack.thread
        val thread = next.thread
        stack = next
        when (thread) {
            before -> Unit
            null -> phone.closeThread()
            else -> {
                if (page.key != thread) page = Page(thread)
                notifications.clear(thread)
                phone.open(thread.host, thread.thread)
            }
        }
    }

    private fun leave(gone: (ThreadKey) -> Boolean) = go(stack.without(gone))

    fun pair(link: String) {
        pairing = Pairing.Working(link)
        push(Screen.Pair)
        phone.pair(link)
    }

    fun offer(link: String) {
        pairing = readLink(link)?.let { Pairing.Offered(it, link) }
            ?: Pairing.Failed("That link is not a Local Studio pairing link.", link)
        push(Screen.Pair)
    }

    fun clearPairing() {
        if (pairing !is Pairing.Working) pairing = Pairing.Idle
    }

    fun forget(host: String) {
        catalogs.remove(host)
        leave { it.host == host }
        phone.forgetHost(host)
    }

    fun loadOlder() = phone.loadOlder()

    fun reached() {
        page = page.copy(goal = null)
    }

    fun reconnect() = phone.networkChanged()

    fun send(key: ThreadKey, prompt: Prompt, delivery: Sending) {
        phone.send(key.host, key.thread, prompt, delivery)
    }

    fun start(host: String, start: Start) = started(phone.start(host, start))

    fun startAnywhere(project: String?, start: Start) = started(phone.startAnywhere(project, start))

    private fun started(request: String) {
        requests[request] = Request.Start
        drafts.drop(Drafts.NEW)
    }

    fun openHit(host: String, hit: Hit, query: String) {
        open(Screen.Thread(ThreadKey(host, hit.thread), hit.title))
        phone.openAt(host, hit.thread, hit.snippet, query)
    }

    fun tell(level: Level, text: String) {
        messages.add(Message(level, text))
    }

    fun git(host: String, title: String, action: Action) {
        requests[phone.act(host, action)] = Request.Git(title)
    }

    fun act(host: String, action: Action) {
        val request = phone.act(host, action)
        if (action is Action.Fork) requests[request] = Request.Fork
    }

    fun archive(key: ThreadKey) {
        act(key.host, Action.Archive(key.thread, true))
        leave { it == key }
    }

    fun delete(key: ThreadKey) {
        act(key.host, Action.Delete(key.thread))
        drafts.drop(key.path)
        leave { it == key }
    }

    fun retry(request: String) = phone.retry(request)

    fun discard(request: String) = phone.discard(request)

    suspend fun ask(host: String, query: Query): Result<Answer> =
        suspendCancellableCoroutine { requests[phone.ask(host, query)] = Request.Ask(it) }

    fun isOnline(host: String) = hosts.orEmpty().any { it.id == host && it.link is LinkState.Online }

    fun shown(key: ThreadKey): Shown? = shown?.takeIf { it.host == key.host && it.thread == key.thread }

    fun row(key: ThreadKey): InboxRow? = sections?.firstNotNullOfOrNull { section -> section.rows.find { it.key == key } }

    private fun drain() = phone.tick().forEach(::apply)

    private fun apply(change: Change) {
        when (change) {
            is Change.Hosts -> showHosts(change.hosts)
            is Change.Inbox -> sections = change.sections
            is Change.Catalog -> catalogs[change.host] = Catalog(change.projects, change.models)
            is Change.Shown -> change.shown?.let { shown = it }
            is Change.Items -> turn(change.host, change.thread, change.items) { replace(change) }
            is Change.Insert -> turn(change.host, change.thread, listOf(change.item)) { insert(change) }
            is Change.Put -> turn(change.host, change.thread, listOf(change.item)) { put(change) }
            is Change.Place -> turn(change.host, change.thread, emptyList()) { reach(change) }
            is Change.Draft -> drafts.of(ThreadKey(change.host, change.thread).path).giveBack(Prompt(change.text, emptyList()))
            is Change.Done -> requests.remove(change.request)
            is Change.Paired -> {
                pairing = Pairing.Idle
                go(listOf(Screen.Inbox))
            }
            is Change.PairFailed -> (pairing as? Pairing.Working)?.let { pairing = Pairing.Failed(change.message, it.link) }
            is Change.Started -> arrive(change)
            is Change.Unsent -> {
                requests.remove(change.request)
                drafts.of(Drafts.NEW).giveBack(change.prompt)
                tell(Level.ERROR, change.message)
            }
            is Change.Answer -> answer(change.request, Result.success(change.answer))
            is Change.Failed -> {
                if (!answer(change.request, Result.failure(AskFailed(change.message)))) tell(Level.ERROR, change.message)
            }
            is Change.Alert -> alert(change)
            is Change.Notice -> tell(change.level, change.text)
            Change.Resting -> resting.value = true
        }
    }

    private fun turn(host: String, thread: String, items: List<Item>, next: Page.() -> Page) {
        if (page.key != ThreadKey(host, thread)) return
        page = page.next()
        val texts = items.asReversed().flatMap(Item::finishedTexts)
        if (texts.isNotEmpty()) scope.launch(Dispatchers.Default) { texts.forEach(Markdown.Cache::read) }
    }

    private fun showHosts(next: List<HostView>) {
        hosts = next
        if (next.isEmpty() && stack.first() != Screen.Pair) go(listOf(Screen.Pair))
    }

    private fun answer(request: String, answer: Result<Answer>): Boolean {
        val ask = requests.remove(request) as? Request.Ask
        ask?.answer?.resume(answer)
        return ask != null
    }

    private fun arrive(change: Change.Started) {
        val wanted = when (requests.remove(change.request)) {
            Request.Fork -> true
            Request.Start -> stack.last() == Screen.NewThread
            else -> false
        }
        if (wanted && front) open(Screen.Thread(ThreadKey(change.host, change.thread), ""))
    }

    private fun alert(change: Change.Alert) {
        val visible = front && stack.thread == ThreadKey(change.host, change.thread)
        if (!visible && preferences.notifications) notifications.show(change)
    }

    private fun networks(): Flow<Network?> = callbackFlow {
        val connectivity = app.getSystemService(ConnectivityManager::class.java)
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                trySend(network)
            }

            override fun onLost(network: Network) {
                trySend(null)
            }
        }
        trySend(connectivity.activeNetwork)
        connectivity.registerDefaultNetworkCallback(callback)
        awaitClose { connectivity.unregisterNetworkCallback(callback) }
    }
}
