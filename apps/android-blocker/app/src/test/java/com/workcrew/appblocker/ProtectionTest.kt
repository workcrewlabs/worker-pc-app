package com.workcrew.appblocker

import com.workcrew.appblocker.Protection.Action
import org.junit.Assert.assertEquals
import org.junit.Test

class ProtectionTest {

    @Test
    fun withoutTheAdminRoleTheButtonOffersToTurnItOn() {
        assertEquals(
            Action.TURN_ON,
            Protection.actionFor(adminActive = false, blockerRunning = false, blockerEnabled = false),
        )
    }

    @Test
    fun turningItOnIsNeverHeldBackEvenWhileTheBlockerIsRunning() {
        // Adding protection only makes the blocker harder to get round, so it
        // has no reason to wait for anything.
        assertEquals(
            Action.TURN_ON,
            Protection.actionFor(adminActive = false, blockerRunning = true, blockerEnabled = true),
        )
    }

    @Test
    fun theRoleCannotBeRemovedWhileTheBlockerIsRunning() {
        assertEquals(
            Action.TURN_OFF_LOCKED,
            Protection.actionFor(adminActive = true, blockerRunning = true, blockerEnabled = true),
        )
    }

    @Test
    fun theRoleCannotBeRemovedWhileTheServiceIsDownButBlockingIsStillMeantToBeOn() {
        // The phone killed the service, or it is still starting as the app
        // opens. Blocking is still meant to be on, so this must not be a quiet
        // way to strip protection without waiting.
        assertEquals(
            Action.TURN_OFF_LOCKED,
            Protection.actionFor(adminActive = true, blockerRunning = false, blockerEnabled = true),
        )
    }

    @Test
    fun theRoleCannotBeRemovedWhileTheServiceIsUpEvenIfTheIntentFlagIsClear() {
        assertEquals(
            Action.TURN_OFF_LOCKED,
            Protection.actionFor(adminActive = true, blockerRunning = true, blockerEnabled = false),
        )
    }

    @Test
    fun onceTheBlockerHasBeenStoppedTheRoleCanBeRemoved() {
        assertEquals(
            Action.TURN_OFF,
            Protection.actionFor(adminActive = true, blockerRunning = false, blockerEnabled = false),
        )
    }
}
