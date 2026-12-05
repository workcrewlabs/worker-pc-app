package com.workcrew.appblocker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The guarantee these cover: two limited apps are completely separate. Running
 * one's allowance out locks that one and leaves the other alone, with its own
 * remaining time and its own lock.
 */
class BlockerEngineTest {

    private val minute = 60_000L
    private val tick = 5_000L
    private val noon = 12 * 60

    private val youtube = AppLimit.of(
        packageName = "com.google.android.youtube",
        label = "YouTube",
        remindEveryMinutes = 10,
        limitMinutes = 20,
        lockoutMinutes = 45,
        activeStartMinutes = 0,
        activeEndMinutes = 0, // all day
    )

    private val instagram = AppLimit.of(
        packageName = "com.instagram.android",
        label = "Instagram",
        remindEveryMinutes = 5,
        limitMinutes = 10,
        lockoutMinutes = 120,
        activeStartMinutes = 0,
        activeEndMinutes = 0, // all day
    )

    private fun engine(vararg limits: AppLimit) = BlockerEngine(limits.toList())

    /** Polls from [fromMs] to [toMs] with [foreground] on screen; returns the outcomes. */
    private fun run(
        engine: BlockerEngine,
        fromMs: Long,
        toMs: Long,
        foreground: String?,
        minutesOfDay: Int = noon,
    ): List<BlockerEngine.Outcome> {
        val out = mutableListOf<BlockerEngine.Outcome>()
        var t = fromMs
        while (t <= toMs) {
            out += engine.poll(t, minutesOfDay, foreground)
            t += tick
        }
        return out.filterNot { it is BlockerEngine.OffDuty }
    }

    private fun locked(engine: BlockerEngine, limit: AppLimit) =
        engine.sessionFor(limit.packageName)!!.locked

    private fun usedMs(engine: BlockerEngine, limit: AppLimit) =
        engine.sessionFor(limit.packageName)!!.watchedMs

    @Test
    fun runningOutOnYouTubeDoesNotLockInstagram() {
        val engine = engine(youtube, instagram)
        // Twenty minutes of YouTube: its own limit, reached in its own app.
        val events = run(engine, 0, 20 * minute + tick, youtube.packageName)

        assertTrue(locked(engine, youtube))
        assertFalse(locked(engine, instagram))
        // Instagram was never on screen, so it was never charged a second.
        assertEquals(0L, usedMs(engine, instagram))
        // And every event raised belonged to YouTube alone.
        assertTrue(events.all { it.limit == youtube })
    }

    @Test
    fun instagramStaysOpenableWithItsFullAllowanceWhileYouTubeIsLocked() {
        val engine = engine(youtube, instagram)
        run(engine, 0, 20 * minute + tick, youtube.packageName)
        assertTrue(locked(engine, youtube))

        // Open Instagram while YouTube is locked: it is not bounced, and it
        // starts from its own untouched ten minutes.
        val at = 21 * minute
        val events = run(engine, at, at + 9 * minute, instagram.packageName)
        assertTrue(events.none { it is BlockerEngine.SwitchAway })
        assertFalse(locked(engine, instagram))
        assertTrue(usedMs(engine, instagram) >= 8 * minute)
        // YouTube's lock was neither extended nor lifted by any of that.
        assertTrue(locked(engine, youtube))
    }

    @Test
    fun bothCanBeLockedAtOnceAndEachKeepsItsOwnDeadline() {
        val engine = engine(youtube, instagram)
        run(engine, 0, 20 * minute + tick, youtube.packageName)
        val youtubeUntil = engine.sessionFor(youtube.packageName)!!.lockoutUntilMs

        // Now run Instagram out too. Its lock is 120 minutes, not YouTube's 45.
        val at = 21 * minute
        run(engine, at, at + 10 * minute + tick, instagram.packageName)
        assertTrue(locked(engine, instagram))
        // Locking Instagram left YouTube's deadline exactly where it was.
        assertEquals(youtubeUntil, engine.sessionFor(youtube.packageName)!!.lockoutUntilMs)

        // YouTube's 45 minutes expire first; it reopens while Instagram waits on.
        val afterYouTube = youtubeUntil + tick
        run(engine, afterYouTube, afterYouTube + tick, foreground = null)
        assertFalse(locked(engine, youtube))
        assertEquals(0L, usedMs(engine, youtube))
        assertTrue(locked(engine, instagram))
    }

    @Test
    fun timeInOneAppIsNeverChargedToTheOther() {
        val engine = engine(youtube, instagram)
        run(engine, 0, 9 * minute, youtube.packageName)
        run(engine, 10 * minute, 18 * minute, instagram.packageName)

        assertTrue(usedMs(engine, youtube) >= 8 * minute)
        assertTrue(usedMs(engine, youtube) < 10 * minute)
        assertTrue(usedMs(engine, instagram) >= 7 * minute)
        assertTrue(usedMs(engine, instagram) < 9 * minute)
    }

    @Test
    fun anAppOutsideItsOwnHoursDoesNotHoldUpTheOthers() {
        val morningOnly = instagram.copy(activeStartMinutes = 6 * 60, activeEndMinutes = 9 * 60)
        val engine = engine(youtube, morningOnly)
        // Noon: Instagram is off duty, YouTube is on duty all day.
        val outcomes = engine.poll(0, noon, youtube.packageName)
        assertTrue(outcomes.any { it is BlockerEngine.OffDuty && it.limit == morningOnly })

        run(engine, tick, 20 * minute + tick, youtube.packageName)
        assertTrue(locked(engine, youtube))
        assertFalse(locked(engine, morningOnly))
    }

    @Test
    fun onlyTheAppOnScreenAccruesTimeEvenWhenAnotherIsLimited() {
        val engine = engine(youtube, instagram)
        // A third, unlimited app is on screen the whole time.
        run(engine, 0, 30 * minute, "com.example.notlimited")
        assertEquals(0L, usedMs(engine, youtube))
        assertEquals(0L, usedMs(engine, instagram))
        assertFalse(locked(engine, youtube))
        assertFalse(locked(engine, instagram))
    }

    // --- Block now --------------------------------------------------------

    @Test
    fun blockNowStartsABreakForTheAppOnScreenOnly() {
        val engine = engine(youtube, instagram)
        run(engine, 0, 5 * minute, youtube.packageName)

        val target = engine.lockNowTarget(noon, youtube.packageName)
        assertEquals(youtube, target)
        engine.lockNow(target!!, 5 * minute)

        assertTrue(locked(engine, youtube))
        // The whole point: Instagram is untouched.
        assertFalse(locked(engine, instagram))
        assertEquals(0L, usedMs(engine, instagram))
    }

    @Test
    fun blockNowFromTheHomeScreenPicksTheAppJustLeftRatherThanAllOfThem() {
        val engine = engine(youtube, instagram)
        run(engine, 0, 5 * minute, youtube.packageName)
        // They put the phone down on the home screen.
        run(engine, 5 * minute + tick, 6 * minute, "com.android.launcher")

        val target = engine.lockNowTarget(noon, "com.android.launcher")
        assertEquals(youtube, target)
        engine.lockNow(target!!, 6 * minute)
        assertTrue(locked(engine, youtube))
        assertFalse(locked(engine, instagram))
    }

    @Test
    fun blockNowDoesNothingWhenThatAppIsAlreadyLocked() {
        val engine = engine(youtube, instagram)
        run(engine, 0, 20 * minute + tick, youtube.packageName)
        assertTrue(locked(engine, youtube))
        // A stray tap must not reach past the locked app to lock the other.
        assertNull(engine.lockNowTarget(noon, youtube.packageName))
    }

    @Test
    fun blockNowDoesNothingBeforeAnyLimitedAppHasBeenOpened() {
        val engine = engine(youtube, instagram)
        run(engine, 0, minute, "com.android.launcher")
        assertNull(engine.lockNowTarget(noon, "com.android.launcher"))
    }

    @Test
    fun blockNowDoesNothingForAnAppOutsideItsHours() {
        val eveningOnly = youtube.copy(activeStartMinutes = 18 * 60, activeEndMinutes = 22 * 60)
        val engine = engine(eveningOnly)
        assertNull(engine.lockNowTarget(noon, eveningOnly.packageName))
    }

    // --- Redirects --------------------------------------------------------

    @Test
    fun beingPushedOutOfOneLockedAppNeverLandsYouInAnotherLockedApp() {
        val toInstagram = youtube.copy(
            redirectPackage = instagram.packageName, redirectLabel = "Instagram"
        )
        val toYouTube = instagram.copy(
            redirectPackage = youtube.packageName, redirectLabel = "YouTube"
        )
        val engine = engine(toInstagram, toYouTube)

        // While Instagram is still open, YouTube's redirect is honoured.
        run(engine, 0, 20 * minute + tick, toInstagram.packageName)
        assertTrue(locked(engine, toInstagram))
        assertEquals(
            instagram.packageName,
            engine.redirectFor(toInstagram, 21 * minute, noon),
        )

        // Once Instagram is locked too, each one falls back to the home screen
        // instead of bouncing the user between the two for the next two hours.
        val at = 21 * minute
        run(engine, at, at + 10 * minute + tick, toYouTube.packageName)
        assertTrue(locked(engine, toYouTube))
        val now = at + 11 * minute
        assertNull(engine.redirectFor(toInstagram, now, noon))
        assertNull(engine.redirectFor(toYouTube, now, noon))
    }

    @Test
    fun aRedirectToAnUnlimitedAppIsAlwaysHonoured() {
        val toKindle = youtube.copy(
            redirectPackage = "com.amazon.kindle", redirectLabel = "Kindle"
        )
        val engine = engine(toKindle, instagram)
        run(engine, 0, 20 * minute + tick, toKindle.packageName)
        assertEquals("com.amazon.kindle", engine.redirectFor(toKindle, 21 * minute, noon))
    }

    @Test
    fun aRedirectIntoAnAppThatIsOffDutyIsHonouredSinceItIsNotLocked() {
        val morningOnly = instagram.copy(activeStartMinutes = 6 * 60, activeEndMinutes = 9 * 60)
        val toInstagram = youtube.copy(
            redirectPackage = morningOnly.packageName, redirectLabel = "Instagram"
        )
        val engine = engine(toInstagram, morningOnly)
        run(engine, 0, 20 * minute + tick, toInstagram.packageName)
        assertEquals(
            morningOnly.packageName,
            engine.redirectFor(toInstagram, 21 * minute, noon),
        )
    }

    @Test
    fun noRedirectSetMeansTheHomeScreen() {
        val engine = engine(youtube)
        assertNull(engine.redirectFor(youtube, 0, noon))
    }

    // --- "Time left" on opening an app -----------------------------------

    private fun opened(outcomes: List<BlockerEngine.Outcome>) =
        outcomes.filterIsInstance<BlockerEngine.Opened>()

    @Test
    fun openingALimitedAppReportsItsRemainingTime() {
        val engine = engine(youtube, instagram)
        // Arriving from the home screen into YouTube.
        engine.poll(0, noon, "com.android.launcher")
        val outcomes = engine.poll(tick, noon, youtube.packageName)

        val event = opened(outcomes).single()
        assertEquals(youtube, event.limit)
        // Nothing spent yet, so the whole 20 minutes is left.
        assertEquals(20 * minute, event.remainingMs)
    }

    @Test
    fun theRemainingTimeIsThisAppsOwnAllowanceMinusItsOwnSpentTime() {
        val engine = engine(youtube, instagram)
        run(engine, 0, 8 * minute, youtube.packageName)
        // Away for a while, then back — the time already spent is still gone.
        run(engine, 9 * minute, 10 * minute, "com.android.launcher")
        val event = opened(engine.poll(11 * minute, noon, youtube.packageName)).single()
        assertTrue(event.remainingMs <= 12 * minute)
        assertTrue(event.remainingMs >= 12 * minute - 2 * tick)

        // Instagram's own allowance is untouched by any of that. Arriving does
        // charge it for the gap since the last poll, capped, so allow for that
        // rather than demanding an untouched ten minutes to the millisecond.
        val other = opened(engine.poll(12 * minute, noon, instagram.packageName)).single()
        assertEquals(instagram, other.limit)
        assertTrue(other.remainingMs <= 10 * minute)
        assertTrue(other.remainingMs >= 10 * minute - WatchSession.MAX_CREDIT_PER_TICK_MS)
    }

    @Test
    fun stayingInTheAppReportsItOnlyOnceRatherThanEveryPoll() {
        val engine = engine(youtube)
        engine.poll(0, noon, "com.android.launcher")
        assertEquals(1, opened(engine.poll(tick, noon, youtube.packageName)).size)
        // Still there on the next polls: already reported.
        assertTrue(opened(run(engine, 2 * tick, 30 * tick, youtube.packageName)).isEmpty())
    }

    @Test
    fun flickingBetweenTwoAppsDoesNotBecomeAStreamOfOverlays() {
        val engine = engine(youtube, instagram)
        var t = 0L
        val first = mutableListOf<BlockerEngine.Opened>()
        // Back and forth every poll for half a minute.
        while (t < 30 * 1_000L) {
            first += opened(engine.poll(t, noon, youtube.packageName))
            t += tick
            first += opened(engine.poll(t, noon, instagram.packageName))
            t += tick
        }
        // One each, not one per switch.
        assertEquals(1, first.count { it.limit == youtube })
        assertEquals(1, first.count { it.limit == instagram })
    }

    @Test
    fun reopeningAfterTheCooldownReportsItAgain() {
        val engine = engine(youtube)
        engine.poll(0, noon, "com.android.launcher")
        assertEquals(1, opened(engine.poll(tick, noon, youtube.packageName)).size)
        // Away, then back well after the cooldown.
        engine.poll(tick * 2, noon, "com.android.launcher")
        val later = BlockerEngine.OPENED_COOLDOWN_MS + minute
        assertEquals(1, opened(engine.poll(later, noon, youtube.packageName)).size)
    }

    @Test
    fun aLockedAppReportsNoTimeLeftSinceItIsBeingBouncedOut() {
        val engine = engine(youtube)
        run(engine, 0, 20 * minute + tick, youtube.packageName)
        assertTrue(locked(engine, youtube))
        engine.poll(25 * minute, noon, "com.android.launcher")
        val outcomes = engine.poll(25 * minute + tick, noon, youtube.packageName)
        assertTrue(opened(outcomes).isEmpty())
        // It is bounced instead.
        assertTrue(outcomes.any { it is BlockerEngine.SwitchAway })
    }

    @Test
    fun anAppOutsideItsHoursReportsNothingSinceNoLimitIsInForce() {
        val morningOnly = youtube.copy(activeStartMinutes = 6 * 60, activeEndMinutes = 9 * 60)
        val engine = engine(morningOnly)
        engine.poll(0, noon, "com.android.launcher")
        assertTrue(opened(engine.poll(tick, noon, morningOnly.packageName)).isEmpty())
    }

    @Test
    fun theLimitScreenWinsOverTheTimeLeftScreenOnTheSamePoll() {
        val engine = engine(youtube)
        val session = engine.sessionFor(youtube.packageName)!!
        // Spend the allowance down to its last few seconds, reading the session
        // rather than assuming what a fixed number of polls credits.
        var t = 0L
        while (session.watchedMs < 20 * minute - 10_000L && t < 30 * minute) {
            engine.poll(t, noon, youtube.packageName)
            t += tick
        }
        assertFalse(session.locked)

        // Step away, then come back after long enough that returning credits
        // the capped maximum, which spends what was left.
        engine.poll(t, noon, "com.android.launcher")
        t += minute
        val outcomes = engine.poll(t, noon, youtube.packageName)
        assertTrue(outcomes.any { it is BlockerEngine.SwitchAway })
        // Two full-screen overlays at once would fight; the switch is the one
        // that matters.
        assertTrue(opened(outcomes).isEmpty())
    }

    @Test
    fun theReminderWinsOverTheTimeLeftScreenOnTheSamePoll() {
        val engine = engine(youtube)
        val session = engine.sessionFor(youtube.packageName)!!
        // Up to just short of the ten-minute reminder.
        var t = 0L
        while (session.watchedMs < 10 * minute - 10_000L && t < 20 * minute) {
            engine.poll(t, noon, youtube.packageName)
            t += tick
        }
        // Step away and come back after long enough that returning credits the
        // capped maximum, which crosses the reminder threshold on arrival.
        engine.poll(t, noon, "com.android.launcher")
        t += minute
        val outcomes = engine.poll(t, noon, youtube.packageName)

        assertTrue(outcomes.any { it is BlockerEngine.Remind })
        // Not locked, so nothing else is suppressing this: the reminder is
        // already a full-screen interruption naming the same numbers, and two
        // at once would fight over the screen.
        assertFalse(session.locked)
        assertTrue(opened(outcomes).isEmpty())
    }

    @Test
    fun openingAnUnlimitedAppReportsNothing() {
        val engine = engine(youtube, instagram)
        engine.poll(0, noon, "com.android.launcher")
        assertTrue(opened(engine.poll(tick, noon, "com.example.notlimited")).isEmpty())
    }

    @Test
    fun unlockingThePhoneBackIntoTheAppReportsItAgain() {
        val engine = engine(youtube)
        engine.poll(0, noon, "com.android.launcher")
        assertEquals(1, opened(engine.poll(tick, noon, youtube.packageName)).size)
        // Screen off is reported as no foreground app at all.
        val off = BlockerEngine.OPENED_COOLDOWN_MS + minute
        engine.poll(off, noon, null)
        assertEquals(1, opened(engine.poll(off + tick, noon, youtube.packageName)).size)
    }

    // --- Notification ordering -------------------------------------------

    @Test
    fun theNotificationLeadsWithWhateverMattersMost() {
        val engine = engine(youtube, instagram)
        run(engine, 0, 20 * minute + tick, youtube.packageName)
        // Locked beats the app on screen.
        assertEquals(
            youtube,
            engine.byRelevance(noon, instagram.packageName).first(),
        )

        val fresh = engine(youtube, instagram)
        fresh.poll(0, noon, instagram.packageName)
        // Nothing locked, so the app on screen leads.
        assertEquals(instagram, fresh.byRelevance(noon, instagram.packageName).first())
    }
}
