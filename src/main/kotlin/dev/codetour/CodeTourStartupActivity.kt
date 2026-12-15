package dev.codetour

import com.intellij.openapi.components.service
import com.intellij.openapi.project.Project
import com.intellij.openapi.startup.ProjectActivity

/** Loads tours at project open so gutter icons work before the tool window is ever shown. */
class CodeTourStartupActivity : ProjectActivity {
    override suspend fun execute(project: Project) {
        project.service<StepMarkers>() // registers its listeners
        project.service<TourService>().reload()
    }
}
