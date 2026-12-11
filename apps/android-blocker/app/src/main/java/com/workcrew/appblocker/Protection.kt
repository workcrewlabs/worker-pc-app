package com.workcrew.appblocker

/**
 * What the Protection button on the setup screen does when it is pressed.
 *
 * Protection makes App Blocker a device administrator, which is what stops
 * Android letting it be uninstalled or force-stopped. Turning it on is always
 * allowed; turning it off is held until the blocker has been stopped, so it
 * goes through the same wait as everything else rather than being a shortcut
 * around it.
 *
 * Kept free of Android imports so the rule is unit-testable on the JVM.
 */
object Protection {

    enum class Action {
        /** Not an administrator yet: open the system screen that grants it. */
        TURN_ON,

        /** An administrator and the blocker is off: removing it is allowed. */
        TURN_OFF,

        /** An administrator while the blocker is on: removal is held. */
        TURN_OFF_LOCKED,
    }

    /**
     * [blockerRunning] is whether the service is up right now; [blockerEnabled]
     * is the saved intent to block, which outlasts the service. Both hold
     * removal, because either alone leaves a gap: the service can be briefly
     * down while blocking is still meant to be on — killed by the phone, or
     * still starting as the app opens — and that window must not be a way to
     * strip protection without waiting.
     */
    fun actionFor(
        adminActive: Boolean,
        blockerRunning: Boolean,
        blockerEnabled: Boolean,
    ): Action = when {
        !adminActive -> Action.TURN_ON
        blockerRunning || blockerEnabled -> Action.TURN_OFF_LOCKED
        else -> Action.TURN_OFF
    }
}
