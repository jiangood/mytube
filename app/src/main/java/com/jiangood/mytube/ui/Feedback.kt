package com.jiangood.mytube.ui

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch

/**
 * One-shot user feedback rendered by the app-level snackbar host in
 * [MyTubeRoot]. Kept process-wide so an undo action still runs when the
 * component that triggered it has already left the composition (for example a
 * blocked video card being removed from the feed).
 */
object Feedback {

    data class Event(
        val message: String,
        val actionLabel: String? = null,
        val onAction: (suspend () -> Unit)? = null,
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _events = MutableSharedFlow<Event>(extraBufferCapacity = 4)
    val events: SharedFlow<Event> = _events

    fun show(
        message: String,
        actionLabel: String? = null,
        onAction: (suspend () -> Unit)? = null,
    ) {
        _events.tryEmit(Event(message, actionLabel, onAction))
    }

    /** Runs work that must survive the triggering composable, e.g. blocking. */
    fun run(action: suspend () -> Unit) {
        scope.launch { action() }
    }
}
