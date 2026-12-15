package dev.codetour.model

import com.google.gson.annotations.SerializedName

/**
 * In-memory representation of a `.tour` file, compatible with the VS Code CodeTour schema
 * (https://github.com/microsoft/codetour/blob/main/schema.json).
 *
 * All constructor parameters have defaults so that Kotlin generates a no-arg constructor,
 * which Gson needs to keep defaults for fields missing from the JSON.
 * Lines and columns are 1-based, as in the VS Code format.
 */
data class Tour(
    var title: String = "",
    var description: String? = null,
    var ref: String? = null,
    var isPrimary: Boolean? = null,
    var nextTour: String? = null,
    var stepMarker: String? = null,
    @SerializedName("when") var whenCondition: String? = null,
    var steps: MutableList<TourStep> = mutableListOf(),
)

data class TourStep(
    var description: String = "",
    var title: String? = null,
    var file: String? = null,
    var directory: String? = null,
    var uri: String? = null,
    var line: Int? = null,
    var pattern: String? = null,
    var selection: Selection? = null,
    var view: String? = null,
    var commands: MutableList<String>? = null,
)

data class Selection(var start: Position = Position(), var end: Position = Position())

data class Position(var line: Int = 1, var character: Int = 1)
