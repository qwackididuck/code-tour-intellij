package dev.codetour

import com.intellij.openapi.editor.Document
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import dev.codetour.model.Position
import dev.codetour.model.Selection
import dev.codetour.model.TourStep

class StepNavigatorTest : BasePlatformTestCase() {
    private val text = "package demo\n\nclass Foo {\n    fun parse() {}\n    fun parseAgain() {}\n}\n"

    private fun document(content: String = text): Document {
        myFixture.configureByText("Foo.kt", content)
        return myFixture.editor.document
    }

    fun testExplicitLineWins() {
        assertEquals(3, StepNavigator.lineFor(TourStep(line = 3, pattern = "parse"), document()))
    }

    fun testLineBeyondTheEndOfFileIsClampedToTheLastLine() {
        val doc = document()
        assertEquals(doc.lineCount, StepNavigator.lineFor(TourStep(line = 999), doc))
    }

    fun testLineBelowOneIsClampedToTheFirstLine() {
        assertEquals(1, StepNavigator.lineFor(TourStep(line = 0), document()))
    }

    fun testPatternMatchesTheFirstMatchingLine() {
        assertEquals(4, StepNavigator.lineFor(TourStep(pattern = "fun parse"), document()))
    }

    fun testPatternIsARegularExpression() {
        assertEquals(5, StepNavigator.lineFor(TourStep(pattern = "fun parse\\w+"), document()))
    }

    fun testPatternThatMatchesNothingFallsBackToTheFirstLine() {
        assertEquals(1, StepNavigator.lineFor(TourStep(pattern = "does not exist"), document()))
    }

    fun testInvalidRegexFallsBackToTheFirstLineInsteadOfThrowing() {
        assertEquals(1, StepNavigator.lineFor(TourStep(pattern = "(unclosed"), document()))
    }

    fun testStepWithoutLineOrPatternPointsAtTheFirstLine() {
        assertEquals(1, StepNavigator.lineFor(TourStep(), document()))
    }

    fun testEmptyDocumentDoesNotCrash() {
        assertEquals(1, StepNavigator.lineFor(TourStep(line = 5), document("")))
    }

    fun testResolveFindsFilesAndDirectoriesRelativeToTheProjectRoot() {
        myFixture.addFileToProject("src/Foo.kt", "")

        assertEquals("Foo.kt", StepNavigator.resolve(project, TourStep(file = "src/Foo.kt"))?.name)
        assertTrue(StepNavigator.resolve(project, TourStep(directory = "src"))?.isDirectory == true)
    }

    fun testResolveReturnsNullForMissingOrUnspecifiedTargets() {
        assertNull(StepNavigator.resolve(project, TourStep(file = "nope/Missing.kt")))
        assertNull(StepNavigator.resolve(project, TourStep(description = "no target")))
    }

    fun testOpenPlacesTheCaretOnTheStepLine() {
        myFixture.addFileToProject("src/Foo.kt", text)

        StepNavigator.open(project, TourStep(file = "src/Foo.kt", line = 4))

        val editor = FileEditorManager.getInstance(project).selectedTextEditor!!
        assertEquals(3, editor.caretModel.logicalPosition.line) // caret is 0-based, tours are 1-based
    }

    fun testOpenAppliesTheSelectionWithAnExclusiveEndColumn() {
        myFixture.addFileToProject("src/Foo.kt", text)
        // Same convention as VS Code CodeTour: 1-based columns, end exclusive. "fun pars" spans columns 5..12.
        val selection = Selection(Position(4, 5), Position(4, 13))

        StepNavigator.open(project, TourStep(file = "src/Foo.kt", line = 4, selection = selection))

        val editor = FileEditorManager.getInstance(project).selectedTextEditor!!
        assertEquals("fun pars", editor.selectionModel.selectedText)
    }

    fun testSelectionEndingPastTheEndOfLineIsClampedToTheLine() {
        myFixture.addFileToProject("src/Foo.kt", text)
        val selection = Selection(Position(4, 5), Position(4, 500))

        StepNavigator.open(project, TourStep(file = "src/Foo.kt", line = 4, selection = selection))

        val editor = FileEditorManager.getInstance(project).selectedTextEditor!!
        assertEquals("fun parse() {}", editor.selectionModel.selectedText)
    }

    fun testOpenOnAMissingFileDoesNothing() {
        StepNavigator.open(project, TourStep(file = "nope/Missing.kt", line = 1))

        assertNull(FileEditorManager.getInstance(project).selectedTextEditor)
    }
}
