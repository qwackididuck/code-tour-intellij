package dev.codetour

import com.intellij.openapi.Disposable
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.application.runReadActionBlocking
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.service
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.EditorFactory
import com.intellij.openapi.editor.EditorKind
import com.intellij.openapi.editor.event.EditorFactoryEvent
import com.intellij.openapi.editor.event.EditorFactoryListener
import com.intellij.openapi.editor.event.EditorMouseEvent
import com.intellij.openapi.editor.event.EditorMouseEventArea
import com.intellij.openapi.editor.event.EditorMouseListener
import com.intellij.openapi.editor.event.EditorMouseMotionListener
import com.intellij.openapi.editor.markup.GutterIconRenderer
import com.intellij.openapi.editor.markup.HighlighterLayer
import com.intellij.openapi.editor.markup.RangeHighlighter
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.util.Key
import com.intellij.openapi.util.text.StringUtil
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.openapi.wm.ToolWindowManager
import dev.codetour.actions.AddStepFlow
import javax.swing.Icon

/**
 * Shows a gutter icon on every line that is a step of a tour; clicking it opens that step in the tool window.
 * Done with markup-model highlighters rather than a LineMarkerProvider so it works for every file type.
 */
@Service(Service.Level.PROJECT)
class StepMarkers(private val project: Project) : Disposable {

    private val highlightersKey = Key.create<List<RangeHighlighter>>("dev.codetour.stepMarkers")
    private val hoverKey = Key.create<Hover>("dev.codetour.hover")

    init {
        EditorFactory.getInstance().addEditorFactoryListener(
            object : EditorFactoryListener {
                override fun editorCreated(event: EditorFactoryEvent) = apply(event.editor)
                override fun editorReleased(event: EditorFactoryEvent) {
                    event.editor.getUserData(hoverKey)?.let { Disposer.dispose(it) }
                    event.editor.putUserData(hoverKey, null)
                }
            },
            this,
        )
        project.service<TourService>().addListener(this) { refreshAll() }
    }

    private fun refreshAll() = EditorFactory.getInstance().allEditors.forEach(::apply)

    private fun apply(editor: Editor) {
        if (editor.project != project) return
        if (editor.editorKind == EditorKind.MAIN_EDITOR && editor.getUserData(hoverKey) == null) {
            Hover(editor).also {
                Disposer.register(this, it)
                editor.putUserData(hoverKey, it)
                it.install()
            }
        }
        editor.getUserData(highlightersKey)?.forEach { editor.markupModel.removeHighlighter(it) }
        editor.putUserData(highlightersKey, null)

        val document = editor.document
        if (document.lineCount == 0) return
        val file = FileDocumentManager.getInstance().getFile(document) ?: return
        val service = project.service<TourService>()
        val path = service.relativePath(file) ?: return

        val added = mutableListOf<RangeHighlighter>()
        runReadActionBlocking {
            for (loaded in service.tours) {
                loaded.tour?.steps?.forEachIndexed { index, step ->
                    if (step.file != path) return@forEachIndexed
                    val line = StepNavigator.lineFor(step, document) - 1
                    val highlighter = editor.markupModel.addLineHighlighter(null, line, HighlighterLayer.FIRST)
                    highlighter.gutterIconRenderer = StepGutterIcon(project, loaded, index)
                    added += highlighter
                }
            }
        }
        editor.putUserData(highlightersKey, added)
    }

    override fun dispose() {}

    /**
     * Shows an "add to tour" icon in the gutter of the line under the mouse (like the "+" of the VS Code
     * extension). Clicking it opens the add-step dialog for the hovered line, or for the current selection
     * when the hovered line is inside it.
     */
    private inner class Hover(private val editor: Editor) : Disposable {
        private var highlighter: RangeHighlighter? = null
        private var line = -1

        /** Kept up to date while hovering: a click in the gutter may clear the editor selection first. */
        private var range: Pair<Int, Int>? = null

        fun install() {
            editor.addEditorMouseMotionListener(
                object : EditorMouseMotionListener {
                    override fun mouseMoved(e: EditorMouseEvent) {
                        val inGutter = e.area == EditorMouseEventArea.LINE_MARKERS_AREA
                        val hovered = e.logicalPosition.line
                        // Since 2026.1 mouse handlers don't hold the write-intent lock: hop to the EDT with it.
                        ApplicationManager.getApplication().invokeLater { if (inGutter) show(hovered) else clear() }
                    }
                },
                this,
            )
            editor.addEditorMouseListener(
                object : EditorMouseListener {
                    override fun mouseExited(e: EditorMouseEvent) {
                        ApplicationManager.getApplication().invokeLater { clear() }
                    }
                },
                this,
            )
        }

        private fun show(hovered: Int) {
            range = selectionRangeCovering(hovered)
            if (hovered == line) return
            clear()
            val file = addableFile(hovered) ?: return
            highlighter = editor.markupModel.addLineHighlighter(null, hovered, HighlighterLayer.FIRST).also {
                it.gutterIconRenderer = AddGutterIcon(project, editor, file, hovered) { range }
            }
            line = hovered
        }

        /** The selection offsets when [hovered] lies inside the current selection, else null. */
        private fun selectionRangeCovering(hovered: Int): Pair<Int, Int>? {
            val selection = editor.selectionModel
            if (!selection.hasSelection()) return null
            val lines = editor.document.getLineNumber(
                selection.selectionStart,
            )..editor.document.getLineNumber(selection.selectionEnd)
            return if (hovered in lines) selection.selectionStart to selection.selectionEnd else null
        }

        /** The file when the "add" icon may be shown on [hovered]: a project file line that is not already a step. */
        private fun addableFile(hovered: Int): VirtualFile? {
            val document = editor.document
            if (hovered !in 0 until document.lineCount) return null
            val hasStep = editor.getUserData(highlightersKey).orEmpty()
                .any { document.getLineNumber(it.startOffset) == hovered }
            if (hasStep) return null // lines that already are a step keep their step icon
            return FileDocumentManager.getInstance().getFile(document)
                ?.takeIf { project.service<TourService>().relativePath(it) != null }
        }

        private fun clear() {
            highlighter?.let { if (it.isValid) editor.markupModel.removeHighlighter(it) }
            highlighter = null
            line = -1
        }

        override fun dispose() {
            highlighter = null // the editor (and its markup model) is going away
        }
    }
}

private class AddGutterIcon(
    private val project: Project,
    private val editor: Editor,
    private val file: VirtualFile,
    private val line: Int,
    private val range: () -> Pair<Int, Int>?,
) : GutterIconRenderer(),
    DumbAware {

    override fun getIcon(): Icon = CodeTourIcons.Add

    override fun getTooltipText() = CodeTourBundle.message("gutter.add.tooltip")

    override fun getAlignment(): Alignment = Alignment.LEFT

    override fun getClickAction(): AnAction = object : AnAction(), DumbAware {
        override fun actionPerformed(e: AnActionEvent) = AddStepFlow.start(project, editor, file, line, range())
    }

    override fun equals(other: Any?) = other is AddGutterIcon && other.editor === editor && other.line == line
    override fun hashCode() = 31 * System.identityHashCode(editor) + line
}

private class StepGutterIcon(private val project: Project, private val loaded: LoadedTour, private val index: Int) :
    GutterIconRenderer(),
    DumbAware {

    private val file: VirtualFile get() = loaded.file

    override fun getIcon(): Icon = CodeTourIcons.Step

    override fun getTooltipText(): String {
        val tourTitle = StringUtil.escapeXmlEntities(loaded.title)
        val stepTitle = loaded.tour?.steps?.getOrNull(index)?.title
        return if (stepTitle == null) {
            CodeTourBundle.message("gutter.step.tooltip", tourTitle, index + 1)
        } else {
            CodeTourBundle.message(
                "gutter.step.tooltip.titled",
                tourTitle,
                index + 1,
                StringUtil.escapeXmlEntities(stepTitle),
            )
        }
    }

    override fun getAlignment(): Alignment = Alignment.LEFT

    override fun getClickAction(): AnAction = object : AnAction(), DumbAware {
        override fun actionPerformed(e: AnActionEvent) {
            ToolWindowManager.getInstance(project).getToolWindow("Code Tour")
                ?.show { project.service<TourService>().select(file, index) }
        }
    }

    // Identity of a gutter icon = which tour step it stands for, so the editor can diff renderers.
    override fun equals(other: Any?) = other is StepGutterIcon && other.file == file && other.index == index
    override fun hashCode() = 31 * file.hashCode() + index
}
