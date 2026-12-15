package dev.codetour

import com.intellij.openapi.util.IconLoader

/** `_dark` variants in resources/icons are picked automatically in dark themes. */
object CodeTourIcons {
    /** A flag: marks a tour step (gutter, tool window). */
    @JvmField
    val Step = IconLoader.getIcon("/icons/codeTourStep.svg", CodeTourIcons::class.java)

    /** A flag with a green plus: adds a step. */
    @JvmField
    val Add = IconLoader.getIcon("/icons/codeTourAdd.svg", CodeTourIcons::class.java)
}
