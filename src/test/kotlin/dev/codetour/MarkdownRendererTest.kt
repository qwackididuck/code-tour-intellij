package dev.codetour

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownRendererTest {

    @Test
    fun `renders common markdown`() {
        val html = MarkdownRenderer.toHtml("# Title\n\n**bold** and `code`\n\n- a\n- b\n\n```kotlin\nval x = 1\n```")
        assertTrue(html.contains("<h1>Title</h1>"))
        assertTrue(html.contains("<strong>bold</strong>"))
        assertTrue(html.contains("<code>code</code>"))
        assertTrue(html.contains("<li>a</li>"))
        assertTrue(html.contains("<pre><code class=\"language-kotlin\">val x = 1"))
    }

    @Test
    fun `renders gfm tables and strikethrough`() {
        val html = MarkdownRenderer.toHtml("| a | b |\n|---|---|\n| 1 | 2 |\n\n~~gone~~")
        assertTrue(html.contains("<table>"))
        assertTrue(html.contains("<s>gone</s>"))
    }

    @Test
    fun `keeps single line breaks`() {
        assertTrue(MarkdownRenderer.toHtml("one\ntwo").contains("one<br>two"))
    }

    @Test
    fun `raw html is escaped`() {
        val html = MarkdownRenderer.toHtml("<script>alert(1)</script> <b>x</b>")
        assertFalse(html.contains("<script>"))
        assertTrue(html.contains("&lt;script&gt;"))
    }

    @Test
    fun `dangerous link schemes are dropped but relative and http links are kept`() {
        assertFalse(MarkdownRenderer.toHtml("[x](javascript:alert(1))").contains("javascript:"))
        assertTrue(MarkdownRenderer.toHtml("[x](https://example.com)").contains("href=\"https://example.com\""))
        assertTrue(MarkdownRenderer.toHtml("[x](src/Main.kt)").contains("href=\"src/Main.kt\""))
        assertTrue(MarkdownRenderer.toHtml("[step](#2)").contains("href=\"#2\""))
    }

    @Test
    fun `strikethrough uses a tag that Swing can render`() {
        val html = MarkdownRenderer.toHtml("~~old~~ new")
        assertFalse(html.contains("<del>"))
        assertTrue(html.contains("<s>old</s>"))
    }

    @Test
    fun `a literal del tag typed by the author stays escaped text`() {
        val html = MarkdownRenderer.toHtml("<del>x</del>")
        assertFalse(html.contains("<s>"))
        assertTrue(html.contains("&lt;del&gt;"))
    }
}
