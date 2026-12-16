package dev.codetour.actions

import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.application.ModalityState
import com.intellij.openapi.components.service
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.ComboBox
import com.intellij.openapi.ui.DialogWrapper
import com.intellij.openapi.ui.Messages
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.openapi.wm.ToolWindowManager
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBScrollPane
import com.intellij.ui.components.JBTextArea
import com.intellij.ui.components.JBTextField
import com.intellij.ui.dsl.listCellRenderer.textListCellRenderer
import com.intellij.util.ui.FormBuilder
import dev.codetour.CodeTourBundle
import dev.codetour.LoadedTour
import dev.codetour.TourService
import dev.codetour.model.Position
import dev.codetour.model.Selection
import dev.codetour.model.TourStep
import javax.swing.JComponent

/** Editor context-menu action: appends a step pointing at the caret line / selection to a tour. */
class AddToTourAction :
    AnAction(),
    DumbAware {

    override fun getActionUpdateThread() = ActionUpdateThread.BGT

    override fun update(e: AnActionEvent) {
        e.presentation.isEnabledAndVisible =
            e.project != null &&
            e.getData(CommonDataKeys.EDITOR) != null &&
            e.getData(CommonDataKeys.VIRTUAL_FILE) != null
    }

    override fun actionPerformed(e: AnActionEvent) {
        val project = e.project ?: return
        val editor = e.getData(CommonDataKeys.EDITOR) ?: return
        val file = e.getData(CommonDataKeys.VIRTUAL_FILE) ?: return
        val sel = editor.selectionModel
        val range = if (sel.hasSelection()) sel.selectionStart to sel.selectionEnd else null
        AddStepFlow.start(project, editor, file, editor.document.getLineNumber(editor.caretModel.offset), range)
    }
}

/** Shared by the context-menu action and the gutter "add" icon. */
object AddStepFlow {

    /**
     * Asks for the step details and appends it to a tour.
     * @param line 0-based line used when there is no [selection]
     * @param selection start/end offsets of the code to highlight, or null
     */
    fun start(project: Project, editor: Editor, file: VirtualFile, line: Int, selection: Pair<Int, Int>?) {
        val service = project.service<TourService>()
        val path = service.relativePath(file)
            ?: return Messages.showErrorDialog(
                project,
                CodeTourBundle.message("add.outside.project"),
                CodeTourBundle.message("plugin.title"),
            ).let {
            }

        // Capture the location now: the editor state may change while the dialog is open.
        val doc = editor.document
        fun pos(offset: Int): Position {
            val l = doc.getLineNumber(offset)
            return Position(l + 1, offset - doc.getLineStartOffset(l) + 1)
        }
        val stepSelection = selection?.let { Selection(pos(it.first), pos(it.second)) }
        val stepLine = stepSelection?.start?.line ?: (line + 1)

        // Loading reads files: keep it off the EDT.
        ApplicationManager.getApplication().executeOnPooledThread {
            val tours = service.loadAll().filter { it.tour != null }
            ApplicationManager.getApplication().invokeLater({
                val dialog = AddStepDialog(project, tours)
                if (!dialog.showAndGet()) return@invokeLater
                val target =
                    dialog.newTourTitle?.let { service.create(it) } ?: dialog.selectedTour ?: return@invokeLater
                val tour = target.tour ?: return@invokeLater
                tour.steps.add(
                    TourStep(
                        description = dialog.description,
                        title = dialog.stepTitle.ifBlank { null },
                        file = path,
                        line = stepLine,
                        selection = stepSelection,
                    ),
                )
                service.save(target.file, tour)
                ToolWindowManager.getInstance(project).getToolWindow("Code Tour")?.show()
            }, ModalityState.defaultModalityState())
        }
    }
}

private class AddStepDialog(project: Project, private val tours: List<LoadedTour>) : DialogWrapper(project) {
    private val newTourItem = null // sentinel: combo entry meaning "new tour"
    private val combo = ComboBox<LoadedTour?>((tours + newTourItem).toTypedArray())
    private val newTitle = JBTextField()
    private val newTitleLabel = JBLabel(CodeTourBundle.message("add.dialog.new.title.label"))
    private val titleField = JBTextField()
    private val descArea = JBTextArea(6, 50)

    init {
        title = CodeTourBundle.message("add.dialog.title")
        combo.renderer = textListCellRenderer { it?.title ?: CodeTourBundle.message("add.dialog.new.tour") }
        if (tours.isEmpty()) combo.selectedItem = null
        updateNewTourVisibility()
        combo.addActionListener {
            updateNewTourVisibility()
            pack() // the dialog grows or shrinks with the extra row
            if (combo.selectedItem == null) newTitle.requestFocusInWindow()
        }
        init()
    }

    /** The title field only matters when the CodeTourBundle.message("add.dialog.new.tour") entry is selected. */
    private fun updateNewTourVisibility() {
        val isNew = combo.selectedItem == null
        newTitle.isVisible = isNew
        newTitleLabel.isVisible = isNew
    }

    val selectedTour: LoadedTour? get() = combo.selectedItem as? LoadedTour
    val newTourTitle: String? get() = if (combo.selectedItem == null) newTitle.text.trim() else null
    val stepTitle: String get() = titleField.text.trim()
    val description: String get() = descArea.text.trim()

    override fun createCenterPanel(): JComponent = FormBuilder.createFormBuilder()
        .addLabeledComponent(CodeTourBundle.message("add.dialog.tour.label"), combo)
        .addLabeledComponent(newTitleLabel, newTitle)
        .addLabeledComponent(CodeTourBundle.message("add.dialog.step.title.label"), titleField)
        .addLabeledComponentFillVertically(CodeTourBundle.message("dialog.description.label"), JBScrollPane(descArea))
        .panel

    override fun doValidate() = when {
        combo.selectedItem == null && newTitle.text.isBlank() -> com.intellij.openapi.ui.ValidationInfo(
            CodeTourBundle.message("add.dialog.new.title.required"),
            newTitle,
        )
        description.isEmpty() -> com.intellij.openapi.ui.ValidationInfo(
            CodeTourBundle.message("dialog.description.required"),
            descArea,
        )
        else -> null
    }
}
