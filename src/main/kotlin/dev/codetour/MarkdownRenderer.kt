package dev.codetour

import org.commonmark.ext.gfm.strikethrough.StrikethroughExtension
import org.commonmark.ext.gfm.tables.TablesExtension
import org.commonmark.parser.Parser
import org.commonmark.renderer.html.HtmlRenderer

/**
 * Markdown (CommonMark + GFM tables/strikethrough) to the HTML subset Swing's `JEditorPane` understands.
 *
 * Tours come from the repository, so they are untrusted: raw HTML is escaped (not interpreted) and
 * link URLs are sanitized (no `javascript:` etc.).
 */
object MarkdownRenderer {
    private val extensions = listOf(TablesExtension.create(), StrikethroughExtension.create())
    private val parser = Parser.builder().extensions(extensions).build()
    private val renderer = HtmlRenderer.builder()
        .extensions(extensions)
        .escapeHtml(true)
        .sanitizeUrls(true)
        .softbreak("<br>") // tour descriptions are written like chat messages: keep line breaks
        .build()

    fun toHtml(markdown: String): String = renderer.render(parser.parse(markdown))
}
