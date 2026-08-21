package com.xxx.live.core

import com.xxx.live.api.LiveState
import java.util.concurrent.CopyOnWriteArrayList

/**
 * State machine managing strict transitions and broadcasting state changes.
 */
class LiveStateMachine(initialState: LiveState = LiveState.IDLE) {

    interface StateChangeListener {
        fun onStateChanged(oldState: LiveState, newState: LiveState)
    }

    private var state: LiveState = initialState
    private val listeners = CopyOnWriteArrayList<StateChangeListener>()

    val currentState: LiveState
        @Synchronized get() = state

    fun addListener(listener: StateChangeListener) {
        listeners.add(listener)
    }

    fun removeListener(listener: StateChangeListener) {
        listeners.remove(listener)
    }

    @Synchronized
    fun transitionTo(newState: LiveState): Boolean {
        if (state == newState) return false

        val isValid = when (newState) {
            LiveState.IDLE -> true
            LiveState.INITIALIZING -> true
            LiveState.PREVIEWING -> true
            LiveState.CONNECTING -> state in setOf(LiveState.IDLE, LiveState.PREVIEWING, LiveState.STOPPED, LiveState.ERROR, LiveState.RECONNECTING)
            LiveState.STREAMING -> state in setOf(LiveState.CONNECTING, LiveState.RECONNECTING, LiveState.PREVIEWING, LiveState.STOPPED, LiveState.IDLE)
            LiveState.RECONNECTING -> state in setOf(LiveState.STREAMING, LiveState.CONNECTING)
            LiveState.STOPPED -> true
            LiveState.ERROR -> true
        }

        if (!isValid) {
            return false
        }

        val oldState = state
        state = newState

        for (l in listeners) {
            l.onStateChanged(oldState, newState)
        }
        return true
    }

    @Synchronized
    fun reset() {
        state = LiveState.IDLE
    }
}
