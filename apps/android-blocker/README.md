# App Blocker (Android)

A tiny, fully local Android app that limits how long you spend in the apps you
choose. Add as many as you like — each one carries its own complete set of
rules, so YouTube can get 20 minutes between 08:00 and 20:00 with a 45 minute
lock while Instagram gets 10 minutes all day with a 2 hour one. Nothing is
shared between apps: time spent in one never counts against another, and one
being locked says nothing about the rest. Run YouTube's allowance out and
YouTube locks — Instagram still opens, still has its own full allowance, and
when it runs out later it serves its own lock on its own clock while YouTube
is already free again.

Per app, you set:

- **Active hours** — the limit only applies inside that app's own daily window
  (default 08:00–20:00). Outside it the limit stands down completely for that
  app, and its progress is cleared so each day's window starts fresh. Windows
  that cross midnight (e.g. 22:00–06:00) work; setting both times the same
  means all day.
- **Time left, always on screen** — while a limited app is open, a small badge
  floats in the bottom-right corner counting down what is left of its
  allowance: *"YouTube — 12:30 remaining"*. It appears each time you open the
  app and goes when you leave it. It is click-through — every tap lands on the
  app underneath — so it is something to look at, never something in the way.
  It is hidden while the app is locked (you are being bounced out and there is
  no allowance to report) and outside the app's hours (no limit is in force),
  and it disappears the moment the limit is reached or you tap **Block now**.
  Each app shows its own time, never another's.
- **Reminder** — after every 10 minutes in the app (configurable), a
  full-screen overlay interrupts whatever you were watching: *"You've been on
  YouTube for 10 minutes"*, with **Keep watching** and **Take a break** buttons.
- **One budget for the whole window** — the limit is a running total for that
  app, not a per-sitting allowance. Breaks never refund time: five minutes now
  and five minutes an hour later still add up to ten. The total is kept across
  a service restart, a reboot, or a stop and start, so nothing hands back time
  you already spent. It resets only when you serve that app's full lock or its
  window ends.
- **Hard switch, then lock** — once you hit an app's total limit (default 20
  minutes), it shows a "Time's up" screen and launches the app you picked for
  it (or the home screen). From then on *that* app stays locked: every attempt
  to open it bounces you straight back out, until its lock period (default 45
  minutes) has passed — which is also when its allowance comes back. The
  countdown runs to a fixed deadline, so opening the locked app by reflex gets
  you bounced but does *not* start the wait over — you are thrown out in under
  a second, and that shouldn't cost you 45 more. If you point an app at
  another limited app and that one happens to be locked too, you land on the
  home screen instead: being thrown from one locked app into another would
  only bounce you back, and two pointing at each other would ping-pong you
  between them until both locks expired.
- **A wait before that app's limit can be cancelled** — default 5 minutes. See
  *Stopping* below.

Across all of them:

- **Block now** — the ongoing notification carries a **Block now** button.
  Tap it when you've finished watching (or finished eating) early and want the
  break to start right away instead of leaving unspent minutes tempting you.
  It spends the rest of the budget and starts the lock there and then, so it
  can't be used to bank minutes for later. It only ever affects **one** app:
  the limited app you're in, or — pressed from the home screen — the one you
  were in last, which is what "I've just finished with that" means. It does
  nothing if that app is off duty or already locked, so a stray tap can't
  restart a part-served wait or reach past a locked app to another one.
- **Status at a glance** — the ongoing notification shows the app that matters
  most right now (something locked beats the app you're in, which beats one
  that has started accruing time). Expand it for a line per limited app.
- **Stopping** — Stop doesn't take effect immediately. It starts a countdown
  during which every limit keeps being enforced; the service performs the stop
  itself, so closing the app doesn't shortcut it. Because Stop stops every
  limit at once, the wait is the **longest** cancel wait among your apps —
  otherwise a lenient app's short wait would be a back door to cancelling a
  strict one early. The list of apps is locked while the blocker runs, so you
  can't weaken or delete a limit without going through that wait first. Set
  every app's wait to 0 to stop right away.
- **Blocking comes back by itself** — set *Turn blocking back on after* and a
  stop becomes a pause: once that long has passed, blocking switches itself on
  again with all your apps, so you can't forget to turn it back on. The setup
  screen counts down to it, and Start brings it back early. The return is
  pinned to a clock instant the moment the stop takes effect, so time with the
  phone off or the app killed still counts, a reboot doesn't lose it, and
  changing the setting afterwards can't push away a return already counting
  down — the new value applies to the next stop. Leave it at 0 for the old
  behaviour, where a stop is final until you press Start.
- **Protection (device administrator)** — turn it on and App Blocker becomes a
  device administrator, the way Stay Focused is, which makes Android refuse to
  uninstall it or force-stop it. Without it, the app can be stopped with a tap
  from Settings → Apps, or from the *Check background activity* list in
  Recents, and it then stays off until you open it again — which defeats a
  limit made to survive a weak moment. Turning protection **on** is always
  allowed. Turning it **off** from inside the app is held until the blocker has
  been stopped, so it goes through the same wait as everything else; that rule
  looks at the saved intent to block as well as at whether the service is up,
  because a killed or still-starting service must not be a way to strip
  protection without waiting. Android always lets the owner deactivate an
  administrator in Settings, so this adds a deliberate detour rather than a
  wall — see *Limitations*.

Everything runs on-device: no accounts, no network calls, no data collection.

## How it works

A foreground service polls Android's `UsageStatsManager` every 5 seconds to see
which app is on screen (screen-off time doesn't count) and hands that to
`BlockerEngine` (unit-tested), which owns the whole multi-app picture: one
`WatchSession` per limited app, built from that app's own timings. Each
session (also unit-tested) accumulates time, fires a reminder every N minutes,
fires the switch at the limit, and then holds the lock until the break has been
served. Only the app actually on screen accrues time, so at most one of them
can interrupt the screen in a given poll.

Keeping that coordination in an Android-free class is what makes the separation
testable rather than merely intended: the suite asserts that running YouTube
out leaves Instagram unlocked with its budget untouched, that each lock keeps
its own deadline when both are serving one, that time in one app is never
charged to the other, that Block now reaches exactly one app, and that no
redirect ever lands you in an app that is itself locked.

The engine also answers what the badge should say: whichever limited app is in
front, unlocked and on duty, with its own remaining allowance — or nothing. It
is a plain state rather than an event, so there is nothing to detect or
debounce. The tests pin each rule by removing it and checking something fails:
the badge hides when locked and off duty, shows the right app's time, and
returns every time the app is reopened. `TimeLeftBadge` draws it as a
non-focusable, non-touchable overlay window. The service polls every five
seconds, so between polls the badge counts down by itself on a monotonic clock
and each poll re-syncs it to the real remaining time, so it ticks every second
without drifting. `Countdown` formats every clock the app shows.

## Build

Requires the Android SDK (via [Android Studio](https://developer.android.com/studio)
or command-line tools). Open `apps/android-blocker` in Android Studio and press
Run, or from the CLI:

```bash
cd apps/android-blocker
./gradlew :app:assembleDebug
adb install app/build/outputs/apk/debug/app-debug.apk
```

If the `gradlew` wrapper is missing its jar on your machine, run
`gradle wrapper --gradle-version 8.14.3` once (or let Android Studio repair it).

## Phone setup (one time)

1. Open **App Blocker** on the phone.
2. Grant **Usage access** (button opens the system settings page — find App
   Blocker in the list and enable it). This is how it knows which app is on
   screen.
3. Grant **Display over other apps** (second button). This is what lets
   reminders interrupt the screen and lets the app switch you away.
4. Allow notifications when prompted (Android 13+), so the ongoing
   "X of Y min used" status notification shows.
5. Under **Protection**, tap **Turn on protection** and confirm **Activate** on
   the system screen. This is optional but it is what stops the app being
   force-stopped or uninstalled.
6. Under **Stopping**, set *Turn blocking back on after* if you want a stop to
   be temporary — blocking switches itself back on once that long has passed.
   0 means a stop is final.
7. Set it up. **Limited apps** starts with one rule for YouTube; tap **Edit**
   to change its hours, allowance, reminder interval, lock length, where to be
   switched, and how long cancelling it has to wait. Tap **Add an app** for
   each further app you want limited and fill in its own values —
   **Remove** drops one.
8. Tap **Start blocking**. The list greys out — to change it, Stop first and
   wait out the longest cancel wait you set.

**Important:** grant the **Unrestricted battery** row on the setup screen (or
Settings → Apps → App Blocker → Battery → Unrestricted). Phone makers put idle
apps to sleep overnight, and that is the main thing that can stop the blocker.

On Samsung (One UI), there is a second place to check, because its battery
manager can sleep an app even when Android says it is unrestricted:
Settings → Battery → **Background usage limits** → make sure App Blocker is not
listed under **Sleeping apps** or **Deep sleeping apps**, and turn off
**Put unused apps to sleep**.

## Staying on

Blocking is meant to survive everything short of uninstalling the app, because a
blocker that quietly switches off overnight is worse than none. The intent to
block is stored on disk, and it is re-asserted from four places:

- `START_STICKY`, for an ordinary low-memory kill.
- `BootReceiver`, for a reboot or an app update — without it, a restart leaves
  the phone unguarded until someone notices.
- A repeating watchdog alarm (~15 min, allowed to fire in Doze), which covers
  the case `START_STICKY` does not: an OEM battery manager force-sleeping the
  app while the phone is idle.
- Opening the setup screen, which restarts the service immediately if needed.

Only a stop the user waits out clears the stored intent; a restart never
cancels a stop that is already counting down.

If *Turn blocking back on after* is set, that stop also stores the instant
blocking is due back and arms a one-shot Doze-permitted alarm for it. Because
the deadline is on disk rather than being a running timer, it survives a
reboot — `ensureRunning` re-arms the alarm on every check — and the wait is
served by the clock, not by the app staying alive. A force-stop does clear the
alarm, as it clears the watchdog's; blocking then comes back the next time
anything calls `ensureRunning`, which includes simply opening the app.

## Limitations

- Polling is every 5 seconds, so timings are accurate to within a few seconds.
- This is a self-control tool, not a parental control. The cancel waits and
  locked list add real friction, but the phone's owner can still revoke its
  permissions or take it apart from system settings.
- Protection does not make the app impossible to remove. Android never lets an
  app prevent its own deactivation, so Settings → Security and privacy → More
  security settings → **Device admin apps** → App Blocker → **Deactivate**
  always works, and after that it can be uninstalled. What protection removes is
  the *one-tap* routes: the Stop button, Force stop and Uninstall. Stay Focused
  goes further with a "strict mode" that also guards the Settings screens; this
  app does not, since that needs an accessibility service watching the screen.
- To remove the app on purpose: stop the blocker and wait out the Stop delay,
  tap **Turn off protection**, then uninstall as usual. (Or deactivate the
  administrator in Settings as above.)
- Picture-in-picture playback may not always register as "on screen" since
  another app holds the foreground.
