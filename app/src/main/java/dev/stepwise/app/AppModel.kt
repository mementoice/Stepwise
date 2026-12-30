package dev.stepwise.app

import android.app.Application
import androidx.compose.runtime.*
import androidx.datastore.preferences.core.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

enum class Page { Home, History, Settings, Archive, Editor }
enum class Theme { System, Light, Dark, Black }

class AppModel(app: Application) : AndroidViewModel(app) {
    private val db = Room.databaseBuilder(app, Store::class.java, "tasks.db").build()
    val entries = db.entries()
    private val prefs = app.settings
    private val writes = Mutex()
    private val stack = mutableStateListOf(Page.Home)
    private val previous = mutableListOf<Triple<Tool, Entry, String>>()
    val page get() = stack.last()
    val depth get() = stack.size - 1
    var tool by mutableStateOf(Tool.Tasks)
    var theme by mutableStateOf(Theme.System)
    var dynamic by mutableStateOf(false)
    var haptics by mutableStateOf(true)
        private set
    var amount by mutableStateOf(Amount.Some)
        private set
    var wording by mutableStateOf(Wording.Simple)
        private set
    var config by mutableStateOf(Config())
    var ready by mutableStateOf(false)
    var busy by mutableStateOf(false)
    var working by mutableStateOf<String?>(null)
    var notice by mutableStateOf("")
    var draft by mutableStateOf("")
    var entry by mutableStateOf(Entry(Tool.Tasks.name, ""))
    private var job: Job? = null

    init {
        viewModelScope.launch {
            val p = prefs.data.first()
            fun read(name: String) = p[stringPreferencesKey(name)]
            theme = Theme.valueOf(read("theme") ?: "System")
            dynamic = read("dynamic").toBoolean()
            haptics = read("haptics") != "false"
            amount = Amount.valueOf(read("amount") ?: "Some")
            wording = Wording.valueOf(read("wording") ?: "Simple")
            val provider = Provider.valueOf(read("provider") ?: "OpenAI")
            config = Config(provider, read("url") ?: provider.url, read("model") ?: provider.model, read("key").orEmpty())
            ready = true
        }
    }

    fun setFeedback(enabled: Boolean) {
        haptics = enabled
        viewModelScope.launch { prefs.edit { it[stringPreferencesKey("haptics")] = enabled.toString() } }
    }

    fun appearance(mode: Theme = theme, colors: Boolean = dynamic) {
        theme = mode
        dynamic = colors
        viewModelScope.launch {
            prefs.edit {
                it[stringPreferencesKey("theme")] = mode.name
                it[stringPreferencesKey("dynamic")] = colors.toString()
            }
        }
    }

    fun breakdown(count: Amount = amount, style: Wording = wording) {
        amount = count
        wording = style
        viewModelScope.launch {
            prefs.edit {
                it[stringPreferencesKey("amount")] = count.name
                it[stringPreferencesKey("wording")] = style.name
            }
        }
    }

    fun configure(next: Config, key: String, remove: Boolean = false) = runAction {
        val encrypted = when {
            remove -> ""
            key.isNotBlank() -> withContext(Dispatchers.IO) { Vault.encrypt(key.trim()) }
            next.url == config.url && next.provider == config.provider -> config.encrypted
            else -> ""
        }
        val saved = next.copy(encrypted = encrypted)
        prefs.edit {
            it[stringPreferencesKey("provider")] = saved.provider.name
            it[stringPreferencesKey("url")] = saved.url
            it[stringPreferencesKey("model")] = saved.model
            it[stringPreferencesKey("key")] = encrypted
        }
        config = saved
        notice = if (encrypted.isEmpty()) "Saved without an API key." else "AI settings saved."
    }

    fun go(destination: Page, selected: Tool = tool, item: Entry? = null) {
        cancel()
        if (destination in listOf(Page.Home, Page.History, Page.Settings)) {
            stack.clear()
            previous.clear()
        } else previous.add(Triple(tool, entry, draft))
        stack.add(destination)
        tool = selected
        if (destination == Page.Editor) {
            entry = item ?: Entry(selected.name, "")
            draft = if (selected == Tool.Tasks) "" else entry.input
        }
    }

    fun back() {
        cancel()
        if (stack.size > 1) {
            stack.removeAt(stack.lastIndex)
            val state = previous.removeAt(previous.lastIndex)
            tool = state.first
            entry = state.second
            draft = state.third
        }
    }

    private fun cancel() {
        job?.cancel()
        busy = false
        working = null
        notice = ""
    }

    fun delete(item: Entry?) {
        val name = tool.name
        viewModelScope.launch { writes.withLock {
            if (item == null) entries.clear(name) else entries.delete(item)
        } }
    }

    private fun save(item: Entry) {
        entry = item
        viewModelScope.launch { writes.withLock { entries.save(item) } }
    }

    /** Folding is only a view choice, so it leaves the history date alone. */
    fun fold(id: String) = save(entry.copy(tree = entry.steps()
        .change(id) { it.copy(collapsed = !it.collapsed) }.encode().toString()))

    fun update(steps: List<Step>) {
        if (steps.isEmpty()) {
            delete(entry)
            entry = Entry(tool.name, "")
        } else save(entry.copy(input = steps.first().text, tree = steps.encode().toString(),
            updated = System.currentTimeMillis()))
    }

    fun addList(steps: List<Step>) {
        go(Page.Editor, Tool.Tasks)
        update(steps)
    }

    private fun runAction(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        notice = ""
        job = viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: ProviderError) {
                notice = "Provider error ${e.status}. Check your key, model and quota."
            } catch (_: java.io.IOException) {
                notice = "Connection failed. Check your network and try again."
            } catch (_: java.security.GeneralSecurityException) {
                notice = "Couldn’t access the key. Save it again in Settings."
            } catch (_: Exception) {
                notice = "Couldn't use the response. Check AI settings and retry."
            } finally {
                if (isActive) {
                    busy = false
                    working = null
                }
            }
        }
    }

    fun generate(target: Tool? = tool, step: Step? = null) {
        val settings = config
        if (settings.encrypted.isBlank()) {
            notice = "Add an API key in Settings to use AI."
            return
        }
        val input = step?.text ?: draft.trim()
        val count = amount
        val style = wording
        if (busy) return
        if (target == Tool.Tasks) working = step?.id
        runAction {
            val result = withContext(Dispatchers.IO) {
                Ai.ask(settings, Vault.decrypt(settings.encrypted), target, input.ifBlank { "Test" }, count, style)
            }
            when {
                target == null -> notice = "Connection successful."
                target == Tool.Tasks && step != null -> {
                    val children = parseSteps(result)
                    require(children.isNotEmpty())
                    update(entry.steps().change(step.id) { it.copy(children = children, done = false, collapsed = false) })
                }
                step != null -> {
                    val estimate = Entry(Tool.Estimator.name, input, result)
                    viewModelScope.launch { writes.withLock { entries.save(estimate) } }
                    go(Page.Editor, Tool.Estimator, estimate)
                }
                target == Tool.Compiler -> {
                    val found = parseSteps(result)
                    if (found.isEmpty()) notice = "No tasks found in those notes."
                    else save(Entry(target.name, input, tree = found.encode().toString()))
                }
                else -> save(Entry(target.name, input, result))
            }
        }
    }
}
