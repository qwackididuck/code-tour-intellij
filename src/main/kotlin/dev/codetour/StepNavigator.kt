package dev.codetour

import com.intellij.ide.projectView.ProjectView
import com.intellij.openapi.editor.Document
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.fileEditor.OpenFileDescriptor
import com.intellij.openapi.fileEditor.TextEditor
import com.intellij.openapi.project.Project
import com.intellij.openapi.project.guessProjectDir
import com.intellij.openapi.vfs.VirtualFile
import dev.codetour.model.TourStep

/** Opens the code location a [TourStep] points to. Call on the EDT. */
object StepNavigator {

    fun open(project: Project, step: TourStep) {
        val target = resolve(project, step) ?: return
        if (target.isDirectory) {
            ProjectView.getInstance(project).select(null, target, true)
            return
        }

        val document = FileDocumentManager.getInstance().getDocument(target)
        val line = lineFor(step, document)
        // navigate() opens the file and places the caret; unlike FileEditorManager.openTextEditor it is not deprecated.
        OpenFileDescriptor(project, target, line - 1, 0).navigate(true)
        val editor = (FileEditorManager.getInstance(project).getSelectedEditor(target) as? TextEditor)?.editor
            ?: return

        val selection = step.selection
        if (selection != null && document != null) {
            val start = offset(document, selection.start.line, selection.start.character)
            val end = offset(document, selection.end.line, selection.end.character)
            editor.selectionModel.setSelection(start, end)
        }
    }

    fun resolve(project: Project, step: TourStep): VirtualFile? {
        val root = project.guessProjectDir() ?: return null
        val relative = step.file ?: step.directory ?: return null
        return root.findFileByRelativePath(relative)
    }

    /** 1-based line: explicit `line` wins, then first line matching `pattern`, then 1. */
    fun lineFor(step: TourStep, document: Document?): Int {
        step.line?.let { return it.coerceIn(1, maxOf(1, document?.lineCount ?: Int.MAX_VALUE)) }
        val pattern = step.pattern
        if (pattern != null && document != null) {
            val regex = runCatching { Regex(pattern) }.getOrNull()
            if (regex != null) {
                for (i in 0 until document.lineCount) {
                    val text = document.getText(
                        com.intellij.openapi.util.TextRange(
                            document.getLineStartOffset(i),
                            document.getLineEndOffset(i),
                        ),
                    )
                    if (regex.containsMatchIn(text)) return i + 1
                }
            }
        }
        return 1
    }

    private fun offset(document: Document, line: Int, character: Int): Int {
        val lineIndex = (line - 1).coerceIn(0, document.lineCount - 1)
        val start = document.getLineStartOffset(lineIndex)
        return (start + character - 1).coerceIn(start, document.getLineEndOffset(lineIndex))
    }
}
