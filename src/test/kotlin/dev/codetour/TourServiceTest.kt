package dev.codetour

import com.intellij.openapi.components.service
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import dev.codetour.model.Tour
import dev.codetour.model.TourJson
import dev.codetour.model.TourStep

class TourServiceTest : BasePlatformTestCase() {
    private val service get() = project.service<TourService>()

    private fun tourJson(title: String) =
        """{ "title": "$title", "steps": [ { "description": "d", "file": "a.kt" } ] }"""

    fun testLoadsToursFromBothDirectoriesSortedByFileName() {
        myFixture.addFileToProject(".tours/b.tour", tourJson("B"))
        myFixture.addFileToProject(".vscode/tours/a.tour", tourJson("A"))

        assertEquals(listOf("A", "B"), service.loadAll().map { it.title })
    }

    fun testIgnoresFilesThatAreNotTours() {
        myFixture.addFileToProject(".tours/notes.md", "# not a tour")
        myFixture.addFileToProject(".tours/real.tour", tourJson("Real"))

        assertEquals(listOf("Real"), service.loadAll().map { it.title })
    }

    fun testInvalidTourIsReportedWithItsErrorInsteadOfDropped() {
        myFixture.addFileToProject(".tours/broken.tour", "{ not json")

        val loaded = service.loadAll().single()
        assertNull(loaded.tour)
        assertNotNull(loaded.error)
        assertEquals("broken", loaded.title) // falls back to the file name so it can still be listed and deleted
    }

    fun testNoToursDirectoryMeansNoTours() {
        assertTrue(service.loadAll().isEmpty())
    }

    fun testCreateWritesAnEmptyTourInDotTours() {
        val created = service.create("My First Tour")

        assertEquals(".tours", created.file.parent.name)
        assertEquals("my-first-tour.tour", created.file.name)
        val onDisk = TourJson.parse(String(created.file.contentsToByteArray()))
        assertEquals("My First Tour", onDisk.title)
        assertTrue(onDisk.steps.isEmpty())
    }

    fun testCreateNeverOverwritesAnExistingTour() {
        val first = service.create("Same Title")
        val second = service.create("Same Title")
        val third = service.create("Same Title")

        assertEquals(
            listOf("same-title.tour", "same-title-2.tour", "same-title-3.tour"),
            listOf(first, second, third).map { it.file.name },
        )
    }

    fun testCreateFallsBackToAGenericFileNameWhenTheTitleHasNoUsableCharacters() {
        assertEquals("tour.tour", service.create("!!!").file.name)
    }

    fun testSavePersistsChanges() {
        val created = service.create("T")
        val tour =
            Tour(title = "Renamed", steps = mutableListOf(TourStep(description = "step", file = "a.kt", line = 2)))

        service.save(created.file, tour)

        assertEquals(tour, TourJson.parse(String(created.file.contentsToByteArray())))
    }

    fun testDeleteRemovesTheFileFromDisk() {
        val created = service.create("Doomed")

        service.delete(created.file)

        assertFalse(created.file.isValid)
        assertTrue(service.loadAll().isEmpty())
    }

    fun testRelativePathIsRelativeToTheProjectRootWithForwardSlashes() {
        val file = myFixture.addFileToProject("src/main/Foo.kt", "").virtualFile

        assertEquals("src/main/Foo.kt", service.relativePath(file))
    }
}
