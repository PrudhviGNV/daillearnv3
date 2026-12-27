package com.diallearn.app

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent

/**
 * Hardened Accessibility Watchdog:
 * - Strictly enforces wall-clock re-lock (default 2 mins) regardless of activity.
 * - Parent setup grace timer ONLY skips Android Settings — never delays locking child apps!
 * - Shows optional 10-second gentle heads-up pill before locking.
 * - Silences media audio, fires GLOBAL_ACTION_HOME, and opens interactive LockScreenActivity.
 */
class AppBlockerService : AccessibilityService() {

    private lateinit var prefs: PrefsManager
    private val handler = Handler(Looper.getMainLooper())
    private var currentForegroundPkg: String = ""
    private var lastLockLaunchMs: Long = 0L

    private val settingsPackages = setOf(
        "com.android.settings",
        "com.google.android.packageinstaller",
        "com.android.packageinstaller"
    )

    companion object {
        @Volatile
        var isServiceRunning = false

        @Volatile
        var isLockScreenVisible = false

        @Volatile
        var parentSettingsBypassUntilMs = 0L
    }

    private val timerWatchdog = object : Runnable {
        override fun run() {
            checkAndEnforceLock()
            handler.postDelayed(this, 1000L)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        prefs = PrefsManager(this)
        isServiceRunning = true
        handler.removeCallbacks(timerWatchdog)
        handler.post(timerWatchdog)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg.isBlank()) return

        if (pkg == "com.android.systemui" || pkg.contains("inputmethod") || pkg.contains("keyboard")) {
            return
        }
        currentForegroundPkg = pkg
        checkAndEnforceLock()
    }

    private fun checkAndEnforceLock() {
        if (!prefs.isProtectionEnabled) {
            CountdownOverlayManager.hide(this)
            return
        }
        if (isLockScreenVisible) {
            CountdownOverlayManager.hide(this)
            return
        }
        if (currentForegroundPkg.isBlank() || currentForegroundPkg == packageName) {
            CountdownOverlayManager.hide(this)
            return
        }

        val lockedSet = prefs.lockedPackages
        val isTargetLockedApp = lockedSet.contains(currentForegroundPkg)
        val isProtectedSettings = prefs.protectSettingsApp &&
            settingsPackages.contains(currentForegroundPkg) &&
            System.currentTimeMillis() >= parentSettingsBypassUntilMs

        if (!isTargetLockedApp && !isProtectedSettings) {
            CountdownOverlayManager.hide(this)
            return
        }

        if (isTargetLockedApp && prefs.isCurrentlyUnlocked()) {
            val remSec = prefs.remainingUnlockSeconds()
            if (prefs.countdownPillEnabled && remSec in 1L..10L) {
                CountdownOverlayManager.showOrUpdate(this, remSec)
            } else {
                CountdownOverlayManager.hide(this)
            }
            return
        }

        CountdownOverlayManager.hide(this)

        val now = System.currentTimeMillis()
        if (now - lastLockLaunchMs < 850L) return
        lastLockLaunchMs = now

        val blockedPkg = currentForegroundPkg
        prefs.lastBlockedPackage = if (isTargetLockedApp) blockedPkg else ""

        // 1. Literally cut off blocked app audio
        AudioSilenceManager.silenceBlockedApps(this)

        // 2. Push blocked app out of foreground
        performGlobalAction(GLOBAL_ACTION_HOME)

        // 3. Launch full-screen interactive learning lock screen
        handler.postDelayed({
            val lockIntent = Intent(this, LockScreenActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
                )
                putExtra(LockScreenActivity.EXTRA_BLOCKED_PKG, blockedPkg)
                putExtra(LockScreenActivity.EXTRA_IS_PREVIEW, false)
            }
            startActivity(lockIntent)
        }, 120L)
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        isServiceRunning = false
        handler.removeCallbacks(timerWatchdog)
        CountdownOverlayManager.hide(this)
        AudioSilenceManager.restoreMediaAudio(this)
        super.onDestroy()
    }
}
