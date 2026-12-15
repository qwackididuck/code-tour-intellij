package dev.codetour.model

import com.google.gson.GsonBuilder
import com.google.gson.JsonSyntaxException

/** Reads and writes `.tour` JSON. Pure functions, no platform dependency, easy to unit test. */
object TourJson {
    private val gson = GsonBuilder().setPrettyPrinting().create()

    /** @throws TourParseException when the text is not a valid tour. */
    fun parse(text: String): Tour {
        val tour = try {
            gson.fromJson(text, Tour::class.java)
        } catch (e: JsonSyntaxException) {
            throw TourParseException("Invalid JSON: ${e.message}", e)
        } ?: throw TourParseException("Empty tour file")
        return validated(tour)
    }

    /** Gson bypasses Kotlin null-safety, so a JSON `"steps": null` or `"title": null` can leak through. */
    @Suppress("SENSELESS_COMPARISON")
    private fun validated(tour: Tour): Tour {
        if (tour.steps == null) tour.steps = mutableListOf()
        // A missing title falls back to the "" default of the no-arg constructor; an explicit null leaks through.
        if (tour.title == null || tour.title.isBlank()) throw TourParseException("Missing required field: title")
        return tour
    }

    fun serialize(tour: Tour): String = gson.toJson(tour) + "\n"
}

class TourParseException(message: String, cause: Throwable? = null) : Exception(message, cause)
