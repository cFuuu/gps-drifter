package io.github.cfuuu.gpsdrifter.service

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.cfuuu.gpsdrifter.simulation.GeoPoint

sealed interface MockLocationStatus {
    data object Stopped : MockLocationStatus
    data class Running(
        val point: GeoPoint,
        val paused: Boolean = false,
        /** Steps already written to Health Connect during this session. */
        val stepsWritten: Long = 0,
    ) : MockLocationStatus

    /** This app is not selected under Developer options > "Select mock location app". */
    data object NeedsMockApp : MockLocationStatus
    data class Failed(val message: String?) : MockLocationStatus
}

/**
 * Process-wide status shared between the service (writer) and the UI (reader).
 * Always written from the main thread; Compose observes it directly.
 */
object MockLocationState {
    var status: MockLocationStatus by mutableStateOf(MockLocationStatus.Stopped)
        internal set
}
