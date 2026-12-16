package dev.codetour.ui

import com.intellij.ide.BrowserUtil
import com.intellij.openapi.Disposable
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.components.service
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.Project
import com.intellij.openapi.project.guessProjectDir
import com.intellij.openapi.ui.ComboBox
import com.intellij.openapi.ui.DialogWrapper
import com.intellij.openapi.ui.InputValidator
import com.intellij.openapi.ui.Messages
import com.intellij.openapi.ui.ValidationInfo
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.util.text.StringUtil
import com.intellij.openapi.vfs.VfsUtilCore
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.openapi.wm.ToolWindow
import com.intellij.openapi.wm.ToolWindowFactory
import com.intellij.ui.ColorUtil
import com.intellij.ui.JBColor
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBScrollPane
import com.intellij.ui.components.JBTextArea
import com.intellij.ui.components.JBTextField
import com.intellij.ui.content.ContentFactory
import com.intellij.ui.dsl.listCellRenderer.textListCellRenderer
import com.intellij.util.ui.FormBuilder
import com.intellij.util.ui.HTMLEditorKitBuilder
import com.intellij.util.ui.JBUI
import dev.codetour.CodeTourBundle
import dev.codetour.LoadedTour
import dev.codetour.MarkdownRenderer
import dev.codetour.StepNavigator
import dev.codetour.TourService
import dev.codetour.model.TourStep
import java.awt.BorderLayout
import java.awt.FlowLayout
import javax.swing.DefaultComboBoxModel
import javax.swing.JButton
import javax.swing.JComponent
import javax.swing.JEditorPane
import javax.swing.JPanel
import javax.swing.event.HyperlinkEvent
import javax.swing.text.html.HTMLEditorKit

class CodeTourToolWindowFactory :
    ToolWindowFactory,
    DumbAware {
    override fun createToolWindowContent(project: Project, toolWindow: ToolWindow) {
        val panel = TourPanel(project, toolWindow.disposable)
        toolWindow.contentManager.addContent(
            ContentFactory.getInstance().createContent(panel, null, false),
        )
        panel.applyTours(project.service<TourService>().tours)
    }
}

private class EditStepDialog(project: Project, step: TourStep) : DialogWrapper(project) {
    private val titleField = JBTextField(step.title.orEmpty())
    private val descArea = JBTextArea(step.description, 8, 50)

    init {
        title = CodeTourBundle.message("edit.dialog.title")
        init()
    }

    val stepTitle: String get() = titleField.text.trim()
    val description: String get() = descArea.text.trim()

    override fun createCenterPanel(): JComponent = FormBuilder.createFormBuilder()
        .addLabeledComponent(CodeTourBundle.message("edit.dialog.step.title.label"), titleField)
        .addLabeledComponentFillVertically(CodeTourBundle.message("dialog.description.label"), JBScrollPane(descArea))
        .panel

    override fun doValidate() = if (description.isEmpty()) {
        ValidationInfo(
            CodeTourBundle.message("dialog.description.required"),
            descArea,
        )
    } else {
        null
    }
}

/** Tour picker + current step description + previous/next buttons. */
private class TourPanel(private val project: Project, parent: Disposable) : JPanel(BorderLayout()) {

    private val tourCombo = ComboBox<LoadedTour>()
    private val counter = JBLabel()
    private val stepView = JEditorPane().apply {
        contentType = "text/html"
        editorKit = HTMLEditorKitBuilder().withWordWrapViewFactory().build()
        isEditable = false
        isOpaque = false
        border = JBUI.Borders.empty(8)
        (editorKit as HTMLEditorKit).styleSheet.apply {
            val codeBackground = ColorUtil.toHtmlColor(JBColor(0xF2F2F2, 0x2B2D30))
            val link = ColorUtil.toHtmlColor(JBUI.CurrentTheme.Link.Foreground.ENABLED)
            addRule("body { font-family: sans-serif; }")
            addRule("pre { background-color: $codeBackground; padding: 6px; margin: 4px 0; }")
            addRule("code { font-family: monospace; }")
            addRule("a { color: $link; }")
            addRule("th { text-align: left; }")
        }
    }
    private val prev = JButton(CodeTourBundle.message("panel.previous"))
    private val next = JButton(CodeTourBundle.message("panel.next"))
    private val renameTourBtn = JButton(CodeTourBundle.message("panel.tour.rename"))
    private val deleteTourBtn = JButton(CodeTourBundle.message("panel.tour.delete"))
    private val editBtn = JButton(CodeTourBundle.message("panel.step.edit"))
    private val deleteBtn = JButton(CodeTourBundle.message("panel.step.delete"))
    private val upBtn = JButton(CodeTourBundle.message("panel.step.up"))
    private val downBtn = JButton(CodeTourBundle.message("panel.step.down"))

    private var stepIndex = 0

    /**
     * Since 2026.1, raw Swing listeners no longer hold the write-intent lock, so reading documents or
     * writing files from them throws. `invokeLater` runs the block with the lock held.
     */
    private fun onEdt(block: () -> Unit) = ApplicationManager.getApplication().invokeLater(block)

    private val current: LoadedTour? get() = (tourCombo.selectedItem as? LoadedTour)?.takeIf { it.tour != null }

    /** Applies [change] to the current tour's steps, persists it, and re-renders. */
    private fun modifySteps(change: (MutableList<TourStep>) -> Unit) {
        val loaded = current ?: return
        val tour = loaded.tour ?: return
        change(tour.steps)
        project.service<TourService>().save(loaded.file, tour)
        stepIndex = stepIndex.coerceIn(0, (tour.steps.size - 1).coerceAtLeast(0))
        render(loaded)
    }

    /** Only the title changes: the file name stays stable so that links and git history keep working. */
    private fun renameTour() {
        val loaded = current ?: return
        val tour = loaded.tour ?: return
        val newTitle = Messages.showInputDialog(
            project,
            CodeTourBundle.message("rename.prompt"),
            CodeTourBundle.message("rename.title"),
            null,
            tour.title,
            object : InputValidator {
                override fun checkInput(input: String?) = !input.isNullOrBlank()
                override fun canClose(input: String?) = checkInput(input)
            },
        )?.trim() ?: return
        if (newTitle == tour.title) return
        tour.title = newTitle
        project.service<TourService>().save(loaded.file, tour)
        tourCombo.repaint()
    }

    private fun deleteTour() {
        val loaded = tourCombo.selectedItem as? LoadedTour ?: return
        val steps = loaded.tour?.steps?.size
        val message = if (steps != null) {
            CodeTourBundle.message("delete.tour.message.steps", loaded.title, loaded.file.name, steps)
        } else {
            CodeTourBundle.message("delete.tour.message", loaded.title, loaded.file.name)
        }
        val answer = Messages.showYesNoDialog(
            project,
            message,
            CodeTourBundle.message("delete.tour.title"),
            Messages.getWarningIcon(),
        )
        if (answer != Messages.YES) return
        stepIndex = 0
        project.service<TourService>().delete(loaded.file)
    }

    private fun editStep() {
        val step = current?.tour?.steps?.getOrNull(stepIndex) ?: return
        val dialog = EditStepDialog(project, step)
        if (dialog.showAndGet()) {
            modifySteps {
                step.title = dialog.stepTitle.ifBlank { null }
                step.description = dialog.description
            }
        }
    }

    private fun deleteStep() {
        val answer = Messages.showYesNoDialog(
            project,
            CodeTourBundle.message("delete.step.message"),
            CodeTourBundle.message("plugin.title"),
            Messages.getQuestionIcon(),
        )
        if (answer != Messages.YES) return
        modifySteps { it.removeAt(stepIndex) }
    }

    private fun moveStep(delta: Int) {
        val target = stepIndex + delta
        modifySteps { steps ->
            if (target in steps.indices) {
                steps.add(target, steps.removeAt(stepIndex))
                stepIndex = target
            }
        }
    }

    init {
        stepView.addHyperlinkListener { e ->
            if (e.eventType == HyperlinkEvent.EventType.ACTIVATED) onEdt { openLink(e.description.orEmpty()) }
        }
        tourCombo.renderer = textListCellRenderer { it?.title.orEmpty() }
        tourCombo.addActionListener { onEdt { showStep(0) } }
        prev.addActionListener { onEdt { showStep(stepIndex - 1) } }
        next.addActionListener { onEdt { showStep(stepIndex + 1) } }

        renameTourBtn.addActionListener { onEdt { renameTour() } }
        deleteTourBtn.addActionListener { onEdt { deleteTour() } }
        editBtn.addActionListener { onEdt { editStep() } }
        deleteBtn.addActionListener { onEdt { deleteStep() } }
        upBtn.addActionListener { onEdt { moveStep(-1) } }
        downBtn.addActionListener { onEdt { moveStep(+1) } }
        add(
            JPanel(BorderLayout()).apply {
                add(tourCombo, BorderLayout.NORTH)
                add(
                    JPanel(BorderLayout()).apply {
                        add(buttonRow(renameTourBtn, deleteTourBtn), BorderLayout.NORTH)
                        add(buttonRow(editBtn, upBtn, downBtn, deleteBtn), BorderLayout.SOUTH)
                    },
                    BorderLayout.SOUTH,
                )
            },
            BorderLayout.NORTH,
        )
        add(JBScrollPane(stepView), BorderLayout.CENTER)
        add(
            JPanel(BorderLayout()).apply {
                border = JBUI.Borders.empty(PADDING)
                add(prev, BorderLayout.WEST)
                add(counter, BorderLayout.CENTER)
                add(next, BorderLayout.EAST)
                counter.horizontalAlignment = javax.swing.SwingConstants.CENTER
            },
            BorderLayout.SOUTH,
        )
        render(null)

        val service = project.service<TourService>()
        service.addListener(parent) { applyTours(it) }
        service.selectionHandler = { file, index -> onEdt { selectStep(file, index) } }
        Disposer.register(parent) { service.selectionHandler = null }
        service.reload()
    }

    fun applyTours(tours: List<LoadedTour>) {
        val selected = (tourCombo.selectedItem as? LoadedTour)?.file
        val keepIndex = if (selected != null && tours.any { it.file == selected }) stepIndex else 0
        tourCombo.model = DefaultComboBoxModel(tours.toTypedArray())
        tours.firstOrNull { it.file == selected }?.let { tourCombo.selectedItem = it }
        showStep(keepIndex)
    }

    private fun selectStep(file: VirtualFile, index: Int) {
        val service = project.service<TourService>()
        val target = service.tours.firstOrNull { it.file == file } ?: return
        tourCombo.selectedItem = target
        showStep(index)
    }

    /**
     * `#N` jumps to step N of the current tour, http(s) opens the browser, anything else is a path
     * relative to the project root (and must stay inside it).
     */
    private fun openLink(href: String) {
        when {
            Regex("#\\d+").matches(href) -> showStep(href.drop(1).toInt() - 1)
            href.startsWith("http://") || href.startsWith("https://") -> BrowserUtil.browse(href)
            else -> {
                val root = project.guessProjectDir() ?: return
                val file = root.findFileByRelativePath(href.substringBefore('#')) ?: return
                if (!file.isDirectory && VfsUtilCore.isAncestor(root, file, true)) {
                    FileEditorManager.getInstance(project).openFile(file, true)
                }
            }
        }
    }

    private fun showStep(index: Int) {
        val loaded = tourCombo.selectedItem as? LoadedTour
        val steps = loaded?.tour?.steps.orEmpty()
        if (steps.isEmpty()) return render(loaded)

        stepIndex = index.coerceIn(0, steps.lastIndex)
        render(loaded)
        StepNavigator.open(project, steps[stepIndex])
    }

    private fun render(loaded: LoadedTour?) {
        val tour = loaded?.tour
        val step = tour?.steps?.getOrNull(stepIndex)
        stepView.text = when {
            loaded == null -> html(CodeTourBundle.message("panel.empty"))
            tour == null -> html(
                CodeTourBundle.message("panel.invalid", StringUtil.escapeXmlEntities(loaded.error.orEmpty())),
            )
            step == null -> html(CodeTourBundle.message("panel.no.steps"))
            else -> html(
                (step.title?.let { "<h3>${StringUtil.escapeXmlEntities(it)}</h3>" } ?: "") +
                    MarkdownRenderer.toHtml(step.description),
            )
        }
        stepView.caretPosition = 0
        val total = tour?.steps?.size ?: 0
        counter.text = if (total == 0) "" else "${stepIndex + 1} / $total"
        prev.isEnabled = stepIndex > 0
        next.isEnabled = stepIndex < total - 1
        renameTourBtn.isEnabled = tour != null
        deleteTourBtn.isEnabled = loaded != null // an invalid tour file can still be removed
        editBtn.isEnabled = step != null
        deleteBtn.isEnabled = step != null
        upBtn.isEnabled = step != null && stepIndex > 0
        downBtn.isEnabled = step != null && stepIndex < total - 1
    }

    private fun buttonRow(vararg buttons: JButton) =
        JPanel(FlowLayout(FlowLayout.LEFT, BUTTON_GAP, ROW_GAP)).apply { buttons.forEach(::add) }

    private fun html(body: String) = "<html><body>$body</body></html>"

    private companion object {
        const val PADDING = 4
        const val BUTTON_GAP = 4
        const val ROW_GAP = 2
    }
}
