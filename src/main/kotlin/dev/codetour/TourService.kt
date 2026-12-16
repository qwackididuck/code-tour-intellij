package dev.codetour

import com.intellij.openapi.Disposable
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.application.ModalityState
import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.components.Service
import com.intellij.openapi.project.Project
import com.intellij.openapi.project.guessProjectDir
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.vfs.AsyncFileListener
import com.intellij.openapi.vfs.VfsUtil
import com.intellij.openapi.vfs.VfsUtilCore
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.openapi.vfs.VirtualFileManager
import dev.codetour.model.Tour
import dev.codetour.model.TourJson
import dev.codetour.model.TourParseException
import java.util.concurrent.CopyOnWriteArrayList

/** A tour together with the file it was loaded from (null [tour] means the file is invalid). */
class LoadedTour(val file: VirtualFile, val tour: Tour?, val error: String? = null) {
    val title: String get() = tour?.title ?: file.nameWithoutExtension
}

@Service(Service.Level.PROJECT)
class TourService(private val project: Project) : Disposable {

    /** Last loaded tours; updated on the EDT by [reload]. */
    @Volatile
    var tours: List<LoadedTour> = emptyList()
        private set

    private val listeners = CopyOnWriteArrayList<(List<LoadedTour>) -> Unit>()

    /** Set by the tool window so that other parts (gutter icons) can ask it to show a step. */
    @Volatile
    var selectionHandler: ((VirtualFile, Int) -> Unit)? = null

    init {
        // Reload when any .tour file changes on disk (including our own saves).
        VirtualFileManager.getInstance().addAsyncFileListener(
            AsyncFileListener { events ->
                if (events.none { it.path.endsWith(".tour") }) {
                    null
                } else {
                    object : AsyncFileListener.ChangeApplier {
                        override fun afterVfsChange() = reload()
                    }
                }
            },
            this,
        )
    }

    /** [listener] is called on the EDT after each reload, until [parent] is disposed. */
    fun addListener(parent: Disposable, listener: (List<LoadedTour>) -> Unit) {
        listeners.add(listener)
        Disposer.register(parent) { listeners.remove(listener) }
    }

    fun reload() {
        ApplicationManager.getApplication().executeOnPooledThread {
            val loaded = loadAll()
            ApplicationManager.getApplication().invokeLater({
                tours = loaded
                listeners.forEach { it(loaded) }
            }, ModalityState.any(), project.disposed)
        }
    }

    fun select(file: VirtualFile, stepIndex: Int) {
        selectionHandler?.invoke(file, stepIndex)
    }

    override fun dispose() {}

    /** Same locations as the VS Code extension. */
    private val tourDirs = listOf(".tours", ".vscode/tours")

    /** Must be called off the EDT: reads files from disk. */
    fun loadAll(): List<LoadedTour> {
        val root = project.guessProjectDir() ?: return emptyList()
        return tourDirs
            .mapNotNull { root.findFileByRelativePath(it) }
            .filter { it.isDirectory }
            .flatMap { dir -> dir.children.filter { it.extension == "tour" } }
            .sortedBy { it.name }
            .map(::load)
    }

    /** Path of [file] relative to the project root, with `/` separators, as stored in `.tour` files. */
    fun relativePath(file: VirtualFile): String? {
        val root = project.guessProjectDir() ?: return null
        return VfsUtilCore.getRelativePath(file, root)
    }

    /** Writes [tour] to [file] in a write command (undoable). Call on the EDT. */
    fun save(file: VirtualFile, tour: Tour) {
        WriteCommandAction.runWriteCommandAction(project, CodeTourBundle.message("command.save"), null, {
            VfsUtil.saveText(file, TourJson.serialize(tour))
        })
    }

    /** Deletes the `.tour` file. Call on the EDT. */
    fun delete(file: VirtualFile) {
        WriteCommandAction.runWriteCommandAction(project, CodeTourBundle.message("command.delete"), null, {
            file.delete(this)
        })
    }

    /** Creates `.tours/<slug>.tour` for a new empty tour. Call on the EDT. */
    fun create(title: String): LoadedTour {
        val root = project.guessProjectDir() ?: error("Project has no base directory")
        val tour = Tour(title = title)
        var created: VirtualFile? = null
        WriteCommandAction.runWriteCommandAction(project, CodeTourBundle.message("command.create"), null, {
            val dir = root.findChild(".tours") ?: root.createChildDirectory(this, ".tours")
            val base = slug(title)
            var name = "$base.tour"
            var n = 2
            while (dir.findChild(name) != null) name = "$base-${n++}.tour"
            created = dir.createChildData(this, name).also { VfsUtil.saveText(it, TourJson.serialize(tour)) }
        })
        return LoadedTour(created!!, tour)
    }

    private fun slug(title: String) = title.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').ifEmpty { "tour" }

    private fun load(file: VirtualFile): LoadedTour = try {
        LoadedTour(file, TourJson.parse(VfsUtilCore.loadText(file)))
    } catch (e: TourParseException) {
        LoadedTour(file, null, e.message)
    }
}
