package dev.codetour.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class TourJsonTest {

    @Test
    fun `parses a VS Code CodeTour file`() {
        val tour = TourJson.parse(
            """
            {
              "${'$'}schema": "https://aka.ms/codetour-schema",
              "title": "Onboarding",
              "ref": "main",
              "steps": [
                { "file": "src/Main.kt", "line": 12, "description": "Entry point" },
                { "directory": "src", "description": "Sources" },
                { "file": "a.kt", "pattern": "fun main", "title": "Main", "description": "d",
                  "selection": { "start": {"line": 1, "character": 2}, "end": {"line": 3, "character": 4} } }
              ]
            }
            """.trimIndent(),
        )

        assertEquals("Onboarding", tour.title)
        assertEquals("main", tour.ref)
        assertEquals(3, tour.steps.size)
        assertEquals(12, tour.steps[0].line)
        assertEquals("src", tour.steps[1].directory)
        assertEquals(4, tour.steps[2].selection?.end?.character)
    }

    @Test
    fun `missing steps defaults to empty list`() {
        assertTrue(TourJson.parse("""{ "title": "t" }""").steps.isEmpty())
        assertTrue(TourJson.parse("""{ "title": "t", "steps": null }""").steps.isEmpty())
    }

    @Test
    fun `step without optional fields keeps nulls`() {
        val step = TourJson.parse("""{ "title": "t", "steps": [ { "description": "d" } ] }""").steps.single()
        assertNull(step.file)
        assertNull(step.line)
    }

    @Test(expected = TourParseException::class)
    fun `missing title is rejected`() {
        TourJson.parse("""{ "steps": [] }""")
    }

    @Test(expected = TourParseException::class)
    fun `invalid json is rejected`() {
        TourJson.parse("{ not json")
    }

    @Test
    fun `round trip preserves content and the when key`() {
        val source =
            Tour(
                title = "t",
                whenCondition = "true",
                steps = mutableListOf(TourStep(description = "d", file = "f", line = 3)),
            )
        val back = TourJson.parse(TourJson.serialize(source))
        assertEquals(source, back)
        assertTrue(TourJson.serialize(source).contains("\"when\""))
    }

    @Test
    fun `unknown keys are ignored when reading`() {
        val tour = TourJson.parse(
            """{ "title": "t", "future": { "a": 1 }, "steps": [ { "description": "d", "x": 2 } ] }""",
        )
        assertEquals(1, tour.steps.size)
    }

    @Test
    fun `optional tour and step fields survive a round trip`() {
        val source = Tour(
            title = "t",
            description = "about",
            ref = "main",
            isPrimary = true,
            nextTour = "other",
            stepMarker = "@@",
            steps = mutableListOf(
                TourStep(description = "d", uri = "file:///x", view = "explorer", commands = mutableListOf("a.b")),
            ),
        )
        assertEquals(source, TourJson.parse(TourJson.serialize(source)))
    }

    @Test
    fun `blank title is rejected`() {
        assertThrows(TourParseException::class.java) { TourJson.parse("""{ "title": "   " }""") }
    }

    @Test
    fun `serialized output ends with a newline and is pretty printed`() {
        val json = TourJson.serialize(Tour(title = "t"))
        assertTrue(json.endsWith("}\n"))
        assertTrue(json.contains("\n  \"title\""))
    }
}
