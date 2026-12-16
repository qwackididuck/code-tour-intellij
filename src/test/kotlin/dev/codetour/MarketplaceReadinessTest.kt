package dev.codetour

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Document
import org.w3c.dom.Element
import java.io.File
import java.util.Properties
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Encodes the JetBrains Marketplace listing rules (plugin descriptor, logo) and the message-bundle consistency,
 * so a regression is caught by `task test` rather than at upload time.
 * Rules: https://plugins.jetbrains.com/docs/marketplace/best-practices-for-listing.html
 */
class MarketplaceReadinessTest {
    private val descriptor: Document = DocumentBuilderFactory.newInstance().newDocumentBuilder()
        .parse(resource("/META-INF/plugin.xml").openStream())

    private fun resource(path: String) = checkNotNull(javaClass.getResource(path)) { "missing resource $path" }

    private fun text(tag: String): String = descriptor.getElementsByTagName(tag).item(0)?.textContent?.trim().orEmpty()

    private val bundle = Properties().apply {
        resource("/messages/CodeTourBundle.properties").openStream().reader(Charsets.UTF_8).use(::load)
    }

    @Test
    fun `plugin id is stable-looking and does not use reserved words`() {
        val id = text("id")
        assertTrue(id, id.matches(Regex("[A-Za-z0-9._-]+")))
        listOf("intellij", "jetbrains").forEach {
            assertFalse("id must not contain '$it'", id.lowercase().contains(it))
        }
    }

    @Test
    fun `plugin name follows the listing rules`() {
        val name = text("name")
        val words = name.split(" ")
        assertTrue("1 to 4 words: $name", words.size in 1..4)
        assertTrue("at most 60 characters", name.length <= 60)
        assertTrue("Title Case: $name", words.all { it.first().isUpperCase() })
        val forbidden = listOf("plugin", "tool", "tools", "support", "integration", "jetbrains", "intellij")
        assertTrue("forbidden word in '$name'", words.none { it.lowercase() in forbidden })
        assertTrue("Latin characters only", name.all { it.code < 128 })
    }

    @Test
    fun `vendor has a url and a contact email`() {
        val vendor = descriptor.getElementsByTagName("vendor").item(0) as Element
        assertTrue(vendor.getAttribute("url").startsWith("https://"))
        assertTrue(vendor.getAttribute("email").matches(Regex("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")))
    }

    @Test
    fun `description starts with an english summary and is not empty`() {
        val plain = text("description").replace(Regex("<[^>]+>"), " ").replace(Regex("\\s+"), " ").trim()
        assertTrue("description too short", plain.length >= 40)
        assertTrue("first 40 characters must be English text", plain.take(40).all { it.code < 128 })
        assertFalse("no emoji or symbols in the description", plain.any { it.code > 0x2000 })
    }

    @Test
    fun `change notes are present`() {
        assertTrue(text("change-notes").isNotBlank())
    }

    @Test
    fun `plugin logo is a 40x40 svg`() {
        val svg = resource("/META-INF/pluginIcon.svg").readText()
        assertTrue(svg.contains("width=\"40\"") && svg.contains("height=\"40\""))
        assertTrue("logo should stay small (under 3 kB)", svg.length < 3_000)
    }

    @Test
    fun `compatible build range has a lower bound and no upper bound`() {
        // Gradle's patchPluginXml injects <idea-version>; JetBrains recommends not setting until-build.
        val range = descriptor.getElementsByTagName("idea-version").item(0) as Element
        assertTrue("since-build is required", range.getAttribute("since-build").isNotBlank())
        assertEquals("until-build should not be set", "", range.getAttribute("until-build"))
    }

    @Test
    fun `every message key used in the code exists in the bundle`() {
        val used = File("src/main/kotlin").walkTopDown().filter { it.extension == "kt" }
            .flatMap { Regex("""message\(\s*"([^"]+)"""").findAll(it.readText()).map { m -> m.groupValues[1] } }
            .toSet()
        assertTrue("expected to find message keys in the sources", used.isNotEmpty())
        val missing = used.filterNot { bundle.containsKey(it) }
        assertTrue("keys missing from CodeTourBundle.properties: $missing", missing.isEmpty())
    }

    @Test
    fun `the action and tool window texts declared in plugin_xml exist in the bundle`() {
        listOf(
            "action.dev.codetour.AddToTour.text",
            "action.dev.codetour.AddToTour.description",
            "toolwindow.stripe.Code_Tour",
        ).forEach { assertNotNull("missing bundle key $it", bundle.getProperty(it)) }
    }
}
