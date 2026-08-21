package com.xxx.live.core

import com.xxx.live.api.LiveState
import org.junit.Assert.*
import org.junit.Test

class LiveStateMachineTest {

    @Test
    fun testValidStateTransitions() {
        val sm = LiveStateMachine()
        assertEquals(LiveState.IDLE, sm.currentState)

        assertTrue(sm.transitionTo(LiveState.INITIALIZING))
        assertEquals(LiveState.INITIALIZING, sm.currentState)

        assertTrue(sm.transitionTo(LiveState.PREVIEWING))
        assertEquals(LiveState.PREVIEWING, sm.currentState)

        assertTrue(sm.transitionTo(LiveState.CONNECTING))
        assertEquals(LiveState.CONNECTING, sm.currentState)

        assertTrue(sm.transitionTo(LiveState.STREAMING))
        assertEquals(LiveState.STREAMING, sm.currentState)

        assertTrue(sm.transitionTo(LiveState.STOPPED))
        assertEquals(LiveState.STOPPED, sm.currentState)
    }

    @Test
    fun testSameStateTransitionReturnsFalse() {
        val sm = LiveStateMachine(LiveState.IDLE)
        assertFalse(sm.transitionTo(LiveState.IDLE))
    }
}
