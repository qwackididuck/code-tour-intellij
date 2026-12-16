package dev.codetour

import com.intellij.DynamicBundle
import org.jetbrains.annotations.PropertyKey

private const val BUNDLE = "messages.CodeTourBundle"

/** Access to the translatable UI texts in `messages/CodeTourBundle.properties`. */
object CodeTourBundle : DynamicBundle(CodeTourBundle::class.java, BUNDLE) {
    @JvmStatic
    fun message(@PropertyKey(resourceBundle = BUNDLE) key: String, vararg params: Any): String =
        getMessage(key, *params)
}
