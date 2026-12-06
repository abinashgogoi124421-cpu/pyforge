package com.abinashgogoi.pyforge.ui

import android.app.Application
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.abinashgogoi.pyforge.BuildConfig
import com.abinashgogoi.pyforge.PyForgeApp
import com.abinashgogoi.pyforge.core.DocumentStore
import com.abinashgogoi.pyforge.core.FileKind
import com.abinashgogoi.pyforge.core.FileNode
import com.abinashgogoi.pyforge.core.Prefs
import com.abinashgogoi.pyforge.core.Workspace
import com.abinashgogoi.pyforge.core.extensionOf
import com.abinashgogoi.pyforge.core.kindOf
import com.abinashgogoi.pyforge.py.InstallResult
import com.abinashgogoi.pyforge.py.InstalledPackage
import com.abinashgogoi.pyforge.py.ExtrasInfo
import com.abinashgogoi.pyforge.py.LookupResult
import com.abinashgogoi.pyforge.py.PipManager
import com.abinashgogoi.pyforge.py.PlanResult
import com.abinashgogoi.pyforge.py.PyRuntime
import com.abinashgogoi.pyforge.py.RunEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.math.min

class AppViewModel(app: Application) : AndroidViewModel(app) {

    val workspace: Workspace = (app as PyForgeApp).workspace
    private val prefs = Prefs(app)
    private val docs = DocumentStore(app)
    private val pip = PipManager(app, workspace)
    private val mainHandler = Handler(Looper.getMainLooper())

    // ---------------------------------------------------------------- settings
    var theme by mutableStateOf(prefs.theme)
        private set
    var fontSize by mutableIntStateOf(prefs.fontSize)
        private set
    var tabSize by mutableIntStateOf(prefs.tabSize)
        private set
    var wrap by mutableStateOf(prefs.wrap)
        private set
    var lineNumbers by mutableStateOf(prefs.lineNumbers)
        private set
    var autosave by mutableStateOf(prefs.autosave)
        private set
    var softToolbar by mutableStateOf(prefs.softToolbar)
        private set

    fun updateTheme(value: String) {
        theme = value
        prefs.theme = value
    }

    fun updateFontSize(value: Int) {
        fontSize = value.coerceIn(10, 28)
        prefs.fontSize = fontSize
    }

    fun updateTabSize(value: Int) {
        tabSize = value.coerceIn(2, 8)
        prefs.tabSize = tabSize
    }

    fun updateWrap(value: Boolean) {
        wrap = value
        prefs.wrap = value
    }

    fun updateLineNumbers(value: Boolean) {
        lineNumbers = value
        prefs.lineNumbers = value
    }

    fun updateAutosave(value: Boolean) {
        autosave = value
        prefs.autosave = value
    }

    fun updateSoftToolbar(value: Boolean) {
        softToolbar = value
        prefs.softToolbar = value
    }

    // -------------------------------------------------------------- navigation
    var screen by mutableStateOf(Screen.Files)
    var viewer by mutableStateOf<ViewerTarget?>(null)

    // ------------------------------------------------------------------ files
    var browser by mutableStateOf<Browser>(Browser.Workspace(workspace.root))
        private set
    var entries by mutableStateOf<List<FileNode>>(emptyList())
        private set
    var deviceRoots by mutableStateOf<List<FileNode>>(emptyList())
        private set
    var deviceTrail by mutableStateOf<List<FileNode>>(emptyList())
        private set
    var filesLoading by mutableStateOf(false)
        private set
    var filesError by mutableStateOf<String?>(null)
        private set

    private val deviceStack = mutableListOf<DocumentFile>()

    // ----------------------------------------------------------------- editor
    val openFiles = mutableStateListOf<OpenFile>()
    var activeIndex by mutableIntStateOf(-1)
        private set
    var tabVersion by mutableIntStateOf(0)
        private set
    var editorLoadKey by mutableIntStateOf(0)
        private set
    var openingFile by mutableStateOf(false)
        private set

    val activeFile: OpenFile? get() = openFiles.getOrNull(activeIndex)

    private var autosaveJob: Job? = null

    // ---------------------------------------------------------------- console
    val console = mutableStateListOf<ConsoleLine>()
    var consoleVisible by mutableStateOf(false)
    var consoleInputVisible by mutableStateOf(false)
    var running by mutableStateOf(false)
        private set
    var runLabel by mutableStateOf("")
        private set

    private val outPartial = StringBuilder()
    private val errPartial = StringBuilder()

    // ---------------------------------------------------------------- dialogs
    var message by mutableStateOf<String?>(null)
    var messageId by mutableIntStateOf(0)
        private set
    var inputPrompt by mutableStateOf<String?>(null)
    var namePrompt by mutableStateOf<NamePrompt?>(null)
    var deleteTarget by mutableStateOf<FileNode?>(null)
    var runArgsPrompt by mutableStateOf(false)
    var runArgs by mutableStateOf("")

    // --------------------------------------------------------------- packages
    var installed by mutableStateOf<List<InstalledPackage>>(emptyList())
        private set
    var packagesLoading by mutableStateOf(false)
        private set
    var lookupBusy by mutableStateOf(false)
        private set
    var lookupResult by mutableStateOf<LookupResult?>(null)
    var pypiQuery by mutableStateOf("")
    var pendingPlan by mutableStateOf<PlanResult?>(null)
    var pipBusy by mutableStateOf(false)
        private set
    var pipStatus by mutableStateOf("")
        private set
    var installLog by mutableStateOf<List<String>>(emptyList())
        private set
    var extras by mutableStateOf<List<ExtrasInfo>>(emptyList())
        private set
    var extrasBusy by mutableStateOf(false)
        private set
    val deviceAbi: String = Build.SUPPORTED_ABIS.firstOrNull {
        it == "arm64-v8a" || it == "x86_64"
    } ?: "arm64-v8a"

    // ------------------------------------------------------------------- misc
    var pythonVersion by mutableStateOf("Python 3.12")
        private set
    var workspaceFileCount by mutableIntStateOf(0)
        private set
    var workspaceBytes by mutableStateOf(0L)
        private set
    val versionName: String = BuildConfig.VERSION_NAME

    private var renameTarget: FileNode? = null

    init {
        PyRuntime.init(app)
        refreshFiles()
        refreshDeviceRoots()
        refreshInstalled()
        refreshExtras()
        refreshStats()
        viewModelScope.launch(Dispatchers.IO) {
            val version = runCatching { PyRuntime.pythonVersion() }.getOrDefault("Python 3.12")
            withContext(Dispatchers.Main) { pythonVersion = version }
        }
    }

    fun notify(text: String) {
        message = text
        messageId++
    }

    fun consumeMessage() {
        message = null
    }

    // ------------------------------------------------------------------ files
    fun refreshFiles() {
        val snapshot = browser
        filesLoading = true
        filesError = null
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    when (snapshot) {
                        is Browser.Workspace -> workspace.list(snapshot.dir)
                        is Browser.Device -> {
                            val dir = deviceStack.lastOrNull()
                                ?: throw IllegalStateException("Folder permission lost. Pick it again.")
                            docs.list(dir)
                        }
                    }
                }
            }
            filesLoading = false
            result.onSuccess {
                entries = it
                refreshStats()
            }.onFailure {
                entries = emptyList()
                filesError = it.message ?: "Could not read this folder"
            }
        }
    }

    fun refreshDeviceRoots() {
        val uris = prefs.deviceRoots
        viewModelScope.launch {
            val nodes = withContext(Dispatchers.IO) {
                uris.mapNotNull { runCatching { docs.rootNode(Uri.parse(it)) }.getOrNull() }
            }
            deviceRoots = nodes
        }
    }

    fun addDeviceRoot(uri: Uri) {
        runCatching { docs.takePermissions(uri) }
        prefs.addDeviceRoot(uri.toString())
        refreshDeviceRoots()
        val node = runCatching { docs.rootNode(uri) }.getOrNull()
        if (node != null) openDeviceRoot(node)
    }

    fun removeDeviceRoot(node: FileNode) {
        node.uri?.let { prefs.removeDeviceRoot(it) }
        refreshDeviceRoots()
    }

    fun openDeviceRoot(node: FileNode) {
        val uri = node.uri ?: return
        val root = docs.tree(Uri.parse(uri))
        if (root == null) {
            notify("Could not open that folder. Grant access again.")
            return
        }
        deviceStack.clear()
        deviceStack.add(root)
        deviceTrail = listOf(node)
        browser = Browser.Device(uri, node.name)
        screen = Screen.Files
        refreshFiles()
    }

    fun navigate(node: FileNode) {
        if (!node.isDir) {
            openNode(node)
            return
        }
        when (val current = browser) {
            is Browser.Workspace -> {
                if (node.uri != null) {
                    openDeviceRoot(node)
                } else if (workspace.isInsideRoot(File(node.path))) {
                    browser = Browser.Workspace(File(node.path))
                    refreshFiles()
                }
            }
            is Browser.Device -> {
                val parent = deviceStack.lastOrNull()
                val child = parent?.let { docs.child(it, node.name) }
                if (child == null) {
                    notify("Could not open ${node.name}")
                    return
                }
                deviceStack.add(child)
                deviceTrail = deviceTrail + node
                browser = Browser.Device(child.uri.toString(), node.name)
                refreshFiles()
            }
        }
    }

    /** Returns true when the back press was consumed by folder navigation. */
    fun goUp(): Boolean {
        return when (val current = browser) {
            is Browser.Workspace -> {
                if (current.dir.canonicalPath != workspace.root.canonicalPath && workspace.isInsideRoot(current.dir)) {
                    browser = Browser.Workspace(current.dir.parentFile ?: workspace.root)
                    refreshFiles()
                    true
                } else {
                    false
                }
            }
            is Browser.Device -> {
                if (deviceStack.size > 1) {
                    deviceStack.removeAt(deviceStack.lastIndex)
                    deviceTrail = deviceTrail.dropLast(1)
                    val top = deviceStack.last()
                    browser = Browser.Device(top.uri.toString(), top.name ?: "Folder")
                } else {
                    deviceStack.clear()
                    deviceTrail = emptyList()
                    browser = Browser.Workspace(workspace.root)
                }
                refreshFiles()
                true
            }
        }
    }

    fun currentWorkspaceDir(): File? = (browser as? Browser.Workspace)?.dir?.takeIf { workspace.isInsideRoot(it) }

    fun openNode(node: FileNode) {
        if (node.isDir) {
            navigate(node)
            return
        }
        when (node.kind) {
            FileKind.Python, FileKind.Text, FileKind.Json, FileKind.Markdown -> {
                if (node.uri != null) {
                    viewer = ViewerTarget.DeviceFile(node)
                } else {
                    openInEditor(File(node.path))
                }
            }
            else -> viewer = if (node.uri != null) ViewerTarget.DeviceFile(node) else ViewerTarget.WorkspaceFile(node)
        }
    }

    fun openInEditor(file: File) {
        val existing = openFiles.indexOfFirst { it.file.absolutePath == file.absolutePath }
        if (existing >= 0) {
            switchTab(existing)
            return
        }
        if (file.length() > 4L * 1024 * 1024) {
            val node = FileNode(file.name, file.absolutePath, false, file.length(), file.lastModified())
            viewer = ViewerTarget.WorkspaceFile(node)
            notify("Large file opened read-only")
            return
        }
        viewModelScope.launch {
            openingFile = true
            val text = withContext(Dispatchers.IO) { workspace.read(file) }
            val opened = OpenFile(file, text, editorMode(file.name))
            openFiles.add(opened)
            activeIndex = openFiles.lastIndex
            editorLoadKey++
            tabVersion++
            screen = Screen.Editor
            openingFile = false
        }
    }

    fun switchTab(index: Int) {
        if (index !in openFiles.indices) return
        if (index != activeIndex) {
            if (autosave) saveActive(silent = true)
            activeIndex = index
            editorLoadKey++
            tabVersion++
        }
        screen = Screen.Editor
    }

    fun closeTab(index: Int) {
        val file = openFiles.getOrNull(index) ?: return
        if (file.dirty) saveFile(file)
        openFiles.removeAt(index)
        activeIndex = if (openFiles.isEmpty()) -1 else min(index, openFiles.lastIndex)
        editorLoadKey++
        tabVersion++
    }

    fun closeActiveTab() = closeTab(activeIndex)

    fun onEditorChange(text: String) {
        val file = activeFile ?: return
        if (file.text == text) return
        file.text = text
        if (!file.dirty) {
            file.dirty = true
            tabVersion++
        }
        scheduleAutosave(file)
    }

    private fun scheduleAutosave(file: OpenFile) {
        if (!autosave) return
        autosaveJob?.cancel()
        autosaveJob = viewModelScope.launch {
            delay(1000)
            val snapshot = file.text
            val ok = withContext(Dispatchers.IO) { workspace.write(file.file, snapshot) }
            if (ok && file.text == snapshot) {
                file.dirty = false
                tabVersion++
            }
        }
    }

    fun saveActive(silent: Boolean = false) {
        val file = activeFile ?: return
        saveFile(file, silent)
    }

    fun saveFile(file: OpenFile, silent: Boolean = false) {
        val snapshot = file.text
        val ok = workspace.write(file.file, snapshot)
        if (ok) {
            if (file.text == snapshot) file.dirty = false
            tabVersion++
            if (!silent) notify("Saved ${file.name}")
        } else {
            notify("Could not save ${file.name}")
        }
    }

    fun saveAll() {
        openFiles.forEach { saveFile(it, silent = true) }
    }

    fun reloadActive() {
        val file = activeFile ?: return
        file.text = workspace.read(file.file)
        file.dirty = false
        editorLoadKey++
        tabVersion++
        notify("Reloaded ${file.name}")
    }

    // ------------------------------------------------------------- file names
    fun beginNewFile() {
        if (currentWorkspaceDir() == null) {
            notify("Switch to a workspace folder first")
            return
        }
        namePrompt = NamePrompt(NameKind.NewFile)
    }

    fun beginNewFolder() {
        if (currentWorkspaceDir() == null) {
            notify("Switch to a workspace folder first")
            return
        }
        namePrompt = NamePrompt(NameKind.NewFolder)
    }

    fun beginRename(node: FileNode) {
        if (node.uri != null) {
            notify("Device folders are read-only here. Import the file first.")
            return
        }
        renameTarget = node
        namePrompt = NamePrompt(NameKind.Rename, node.name)
    }

    fun submitName(raw: String) {
        val prompt = namePrompt ?: return
        namePrompt = null
        val name = raw.trim()
        if (name.isEmpty()) return

        when (prompt.kind) {
            NameKind.NewFile -> {
                val dir = currentWorkspaceDir() ?: return
                val file = workspace.createFile(dir, name)
                if (file == null) {
                    notify("Could not create that file")
                } else {
                    refreshFiles()
                    openInEditor(file)
                }
            }
            NameKind.NewFolder -> {
                val dir = currentWorkspaceDir() ?: return
                val folder = workspace.createDir(dir, name)
                if (folder == null) {
                    notify("Could not create that folder")
                } else {
                    refreshFiles()
                }
            }
            NameKind.Rename -> {
                val target = renameTarget
                renameTarget = null
                val source = target?.file ?: return
                val renamed = workspace.rename(source, name)
                if (renamed == null) {
                    notify("Rename failed")
                } else {
                    val oldPath = source.absolutePath
                    openFiles.forEach { open ->
                        if (open.file.absolutePath == oldPath) {
                            open.file = renamed
                        } else if (open.file.absolutePath.startsWith(oldPath + File.separator)) {
                            open.file = File(renamed.absolutePath + open.file.absolutePath.removePrefix(oldPath))
                        }
                    }
                    tabVersion++
                    refreshFiles()
                    notify("Renamed")
                }
            }
        }
    }

    fun confirmDelete() {
        val node = deleteTarget ?: return
        deleteTarget = null
        if (node.uri != null) {
            notify("Device files are read-only here. Import them first.")
            return
        }
        val target = File(node.path)
        val ok = workspace.delete(target)
        val prefix = target.absolutePath
        val remaining = openFiles.filterNot {
            it.file.absolutePath == prefix || it.file.absolutePath.startsWith(prefix + File.separator)
        }
        if (remaining.size != openFiles.size) {
            openFiles.clear()
            openFiles.addAll(remaining)
            activeIndex = openFiles.lastIndex
            editorLoadKey++
            tabVersion++
        }
        if (activeIndex >= openFiles.size) activeIndex = openFiles.lastIndex
        refreshFiles()
        notify(if (ok) "Deleted ${node.name}" else "Could not delete ${node.name}")
    }

    fun importDocument(uri: Uri, name: String) {
        // Importing from a device folder always lands in the workspace root.
        val dir = currentWorkspaceDir() ?: workspace.root
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                val stream = getApplication<Application>().contentResolver.openInputStream(uri)
                stream?.let { workspace.importStream(dir, name, it) }
            }
            if (result == null) {
                notify("Import failed")
            } else {
                refreshFiles()
                notify("Imported ${result.name}")
            }
        }
    }

    // -------------------------------------------------------------------- run
    fun requestRun(withArgs: Boolean) {
        if (running) {
            notify("A program is already running")
            return
        }
        if (pipBusy) {
            notify("Wait for the package manager to finish")
            return
        }
        if (activeFile == null) {
            notify("Open a Python file first")
            return
        }
        if (withArgs) {
            runArgsPrompt = true
        } else {
            executeActive(emptyList())
        }
    }

    fun executeActive(args: List<String>) {
        val file = activeFile ?: return
        saveFile(file, silent = true)
        consoleVisible = true
        running = true
        runLabel = file.name
        appendConsole("\n=== ${file.name} ===\n", false)
        val started = PyRuntime.runScript(
            getApplication(),
            file.file,
            args,
            file.file.parentFile ?: workspace.root,
            workspace.siteDir,
            workspace.homeDir,
            workspace.tmpDir,
        ) { event -> handleEvent(event) }
        if (!started) {
            running = false
            notify("Interpreter is busy")
        }
    }

    fun runSnippet(code: String) {
        if (code.isBlank()) return
        if (running) {
            notify("A program is already running")
            return
        }
        if (pipBusy) {
            notify("Wait for the package manager to finish")
            return
        }
        consoleVisible = true
        consoleInputVisible = true
        running = true
        runLabel = "console"
        appendConsole("\n>>> $code\n", false)
        val started = PyRuntime.evalSnippet(
            getApplication(),
            code,
            workspace.root,
            workspace.siteDir,
            workspace.homeDir,
            workspace.tmpDir,
        ) { event -> handleEvent(event) }
        if (!started) {
            running = false
            notify("Interpreter is busy")
        }
    }

    fun stopRun() {
        PyRuntime.stop()
        if (inputPrompt != null) {
            inputPrompt = null
            PyRuntime.submitInput(null)
        }
        appendConsole("\n[stopping...]\n", true)
    }

    fun answerInput(value: String?) {
        inputPrompt = null
        PyRuntime.submitInput(value)
    }

    private fun handleEvent(event: RunEvent) {
        when (event) {
            is RunEvent.Output -> appendConsole(event.text, event.error)
            is RunEvent.InputRequested -> inputPrompt = event.prompt
            is RunEvent.Finished -> {
                flushConsole()
                running = false
                val label = if (event.exitCode == 0) "done" else "exit ${event.exitCode}"
                appendConsole(
                    "\n=== $label in ${String.format(Locale.US, "%.2f", event.seconds)}s ===\n",
                    event.exitCode != 0,
                )
            }
            is RunEvent.Crashed -> {
                flushConsole()
                running = false
                appendConsole("\n[PyForge runtime error]\n${event.message}\n", true)
            }
        }
    }

    private fun appendConsole(text: String, error: Boolean) {
        if (text.isEmpty()) return
        if (console.size > MAX_CONSOLE_LINES) {
            while (console.size > MAX_CONSOLE_LINES) console.removeAt(0)
        }
        val other = if (error) outPartial else errPartial
        if (other.isNotEmpty()) {
            pushPartial(other, !error)
            other.setLength(0)
        }
        val buffer = if (error) errPartial else outPartial
        buffer.append(text)
        var index = indexOfNewline(buffer)
        while (index >= 0) {
            pushLine(buffer.substring(0, index), error)
            buffer.delete(0, index + 1)
            index = indexOfNewline(buffer)
        }
        if (buffer.length > MAX_LINE_LENGTH) {
            pushLine(buffer.toString(), error)
            buffer.setLength(0)
        }
        trimConsole()
    }

    private fun indexOfNewline(buffer: StringBuilder): Int {
        for (i in 0 until buffer.length) if (buffer[i] == '\n') return i
        return -1
    }

    private fun pushPartial(buffer: StringBuilder, error: Boolean) {
        if (buffer.isNotEmpty()) {
            pushLine(buffer.toString(), error)
            buffer.setLength(0)
        }
    }

    private fun pushLine(line: String, error: Boolean) {
        console.add(ConsoleLine(line.take(MAX_LINE_LENGTH), error))
        trimConsole()
    }

    private fun trimConsole() {
        while (console.size > MAX_CONSOLE_LINES) console.removeAt(0)
    }

    private fun flushConsole() {
        pushPartial(outPartial, false)
        pushPartial(errPartial, true)
    }

    fun clearConsole() {
        console.clear()
        outPartial.setLength(0)
        errPartial.setLength(0)
    }

    // ---------------------------------------------------------------- packages
    fun refreshInstalled() {
        packagesLoading = true
        viewModelScope.launch {
            val list = withContext(Dispatchers.IO) { runCatching { pip.installed() }.getOrDefault(emptyList()) }
            installed = list
            packagesLoading = false
        }
    }

    fun lookupPackage(query: String = pypiQuery) {
        val name = query.trim()
        if (name.isEmpty()) return
        if (lookupBusy) return
        pypiQuery = name
        lookupBusy = true
        lookupResult = null
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { pip.lookup(name) }
            lookupBusy = false
            lookupResult = result
            if (!result.ok) notify(result.error ?: "Lookup failed")
        }
    }

    fun lookupPackageVersion(name: String, version: String) {
        if (lookupBusy) return
        lookupBusy = true
        lookupResult = null
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { pip.lookup(name, version) }
            lookupBusy = false
            lookupResult = result
            if (!result.ok) notify(result.error ?: "Lookup failed")
        }
    }

    fun planInstall(result: LookupResult) {
        if (!result.installable) {
            notify(result.note.ifBlank { "No compatible pure-Python wheel" })
            return
        }
        if (running) {
            notify("Stop the running program first")
            return
        }
        lookupBusy = true
        viewModelScope.launch {
            val plan = withContext(Dispatchers.IO) {
                pip.resolve(result.name, result.version.takeIf { it.isNotBlank() })
            }
            lookupBusy = false
            if (plan.ok) {
                pendingPlan = plan
            } else {
                notify(plan.error ?: "Could not resolve dependencies")
            }
        }
    }

    fun confirmInstall() {
        val plan = pendingPlan ?: return
        pendingPlan = null
        pipBusy = true
        pipStatus = "Preparing..."
        installLog = emptyList()
        viewModelScope.launch {
            val result: InstallResult = withContext(Dispatchers.IO) {
                pip.install(plan) { name, done, total ->
                    mainHandler.post { pipStatus = "Downloading $name ($done/$total)" }
                }
            }
            pipBusy = false
            installLog = result.log
            if (result.ok) {
                pipStatus = "Installed ${result.installed.size} package(s)"
                notify(pipStatus)
                refreshInstalled()
            } else {
                pipStatus = result.error ?: "Install failed"
                notify(pipStatus)
            }
        }
    }

    fun uninstallPackage(name: String) {
        if (running) {
            notify("Stop the running program first")
            return
        }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { pip.uninstall(name) }
            notify(if (result.ok) "Removed $name" else result.error ?: "Uninstall failed")
            refreshInstalled()
        }
    }

    // ------------------------------------------------------------ ML extras
    fun refreshExtras() {
        viewModelScope.launch {
            extras = withContext(Dispatchers.IO) {
                runCatching { pip.extras(deviceAbi) }.getOrDefault(emptyList())
            }
        }
    }

    fun installExtras(name: String) {
        if (running) {
            notify("Stop the running program first")
            return
        }
        if (extrasBusy) return
        extrasBusy = true
        installLog = emptyList()
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { pip.installExtras(name, deviceAbi) }
            extrasBusy = false
            installLog = result.log
            if (result.ok) {
                notify("$name installed")
                refreshExtras()
                refreshInstalled()
            } else {
                notify(result.error ?: "Install failed")
            }
        }
    }

    fun removeExtras(name: String) {
        if (running) {
            notify("Stop the running program first")
            return
        }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { pip.removeExtras(name) }
            notify(if (result.ok) "Removed $name" else result.error ?: "Remove failed")
            refreshExtras()
            refreshInstalled()
        }
    }

    fun clearPipCache() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { pip.clearCache() }
            notify("Wheel cache cleared")
        }
    }

    fun dismissInstallLog() {
        installLog = emptyList()
        pipStatus = ""
    }

    // ------------------------------------------------------------------- misc
    fun refreshStats() {
        viewModelScope.launch {
            val stats = withContext(Dispatchers.IO) { workspace.stats() }
            workspaceFileCount = stats.first
            workspaceBytes = stats.second
        }
    }

    fun resetWorkspace() {
        openFiles.clear()
        activeIndex = -1
        workspace.clearWorkspace()
        workspace.seedIfNeeded()
        browser = Browser.Workspace(workspace.root)
        deviceStack.clear()
        deviceTrail = emptyList()
        editorLoadKey++
        tabVersion++
        refreshFiles()
        refreshStats()
        notify("Workspace reset")
    }

    fun closeViewer() {
        viewer = null
    }

    fun openViewer(target: ViewerTarget) {
        viewer = target
    }

    fun fileKindOf(name: String): FileKind = kindOf(name)

    override fun onCleared() {
        saveAll()
        super.onCleared()
    }

    companion object {
        private const val MAX_CONSOLE_LINES = 3000
        private const val MAX_LINE_LENGTH = 4000
    }
}
