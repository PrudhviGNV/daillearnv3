package com.diallearn.app

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.animation.TranslateAnimation
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.diallearn.app.databinding.ActivityLockScreenBinding
import kotlin.concurrent.thread
import kotlin.math.abs
import kotlin.math.sqrt

class LockScreenActivity : AppCompatActivity(), SensorEventListener {

    companion object {
        const val EXTRA_BLOCKED_PKG = "extra_blocked_pkg"
        const val EXTRA_IS_PREVIEW = "extra_is_preview"
        const val EXTRA_FORCE_SKILL = "extra_force_skill"
    }

    private lateinit var binding: ActivityLockScreenBinding
    private lateinit var prefs: PrefsManager
    private lateinit var voice: VoiceCoach

    private val handler = Handler(Looper.getMainLooper())
    private var activeSkill: SkillType = SkillType.PHONE_NUMBER
    private lateinit var currentCard: PhoneCard

    private val enteredDigits = StringBuilder()
    private val slotViews = mutableListOf<TextView>()
    private val keyViews = mutableMapOf<Char, TextView>()

    private var blockedPackage: String = ""
    private var isPreview: Boolean = false
    private var usedHintThisRound: Boolean = false
    private var hintRevealUntilIndex: Int = -1
    private var isUnlocked: Boolean = false
    private var lastKeyTapElapsed: Long = 0L

    // Accelerometer for Shake-to-Wake Puppy
    private var sensorManager: SensorManager? = null
    private var shakeCount = 0
    private var lastShakeTimeMs = 0L
    private var puppyImageView: ImageView? = null
    private var puppyProgressBar: ProgressBar? = null

    // Mic amplitude listener for Blow-the-Candles (never records or saves audio!)
    @Volatile
    private var micBlowActive = false
    private var candlesRemaining = 3
    private val candleViews = mutableListOf<TextView>()

    private val autoNudgeRunnable = Runnable {
        if (!isFinishing && !isUnlocked && activeSkill == SkillType.PHONE_NUMBER) {
            val idx = enteredDigits.length
            val target = currentCard.number
            if (idx < target.length) {
                val expected = target[idx]
                keyViews[expected]?.let { kv ->
                    kv.setBackgroundResource(R.drawable.bg_key_glow)
                    kv.animate().scaleX(1.08f).scaleY(1.08f).setDuration(140).withEndAction {
                        kv.animate().scaleX(1f).scaleY(1f).setDuration(140).start()
                    }.start()
                }
                voice.speakDigit(expected)
            }
        }
    }

    private val parentLongPressRunnable = Runnable {
        ParentGateHelper.authenticate(
            activity = this,
            title = "Parent Unlock",
            subtitle = "Skip this lock screen",
            onSuccess = {
                AppBlockerService.parentSettingsBypassUntilMs = System.currentTimeMillis() + 30_000L
                AudioSilenceManager.restoreMediaAudio(this)
                isUnlocked = true
                finish()
            }
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityLockScreenBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Edge-to-edge safe insets so notches & gesture bars never clip keypad
        ViewCompat.setOnApplyWindowInsetsListener(binding.lockMainContent) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(dp(16), bars.top + dp(12), dp(16), bars.bottom + dp(14))
            insets
        }

        prefs = PrefsManager(this)
        blockedPackage = intent.getStringExtra(EXTRA_BLOCKED_PKG) ?: prefs.lastBlockedPackage
        isPreview = intent.getBooleanExtra(EXTRA_IS_PREVIEW, false)

        if (!isPreview) {
            AudioSilenceManager.silenceBlockedApps(this)
        }

        // Setup Interactive Full-Screen Wallpaper
        val theme = WallpaperTheme.fromKey(prefs.wallpaperThemeKey)
        binding.interactiveWallpaper.configure(theme, prefs.customWallpaperPath)
        binding.interactiveWallpaper.onMagicTap = {
            if (prefs.musicalNotesEnabled) MusicalTonePlayer.playPopSparkle()
            vibrateShort(15)
        }
        binding.tvMascotRunner.text = theme.mascotEmoji

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (isPreview) finish()
                else speakCurrentPrompt()
            }
        })

        // Determine active skill
        val forced = intent.getStringExtra(EXTRA_FORCE_SKILL)
        activeSkill = if (!forced.isNullOrBlank()) {
            try { SkillType.valueOf(forced) } catch (_: Exception) { SkillType.PHONE_NUMBER }
        } else {
            prefs.pickNextSkillForLock()
        }

        currentCard = prefs.pickNextPhoneCard()
        setupParentLongPress()

        voice = VoiceCoach(this) {
            handler.postDelayed({
                if (!isFinishing && !isUnlocked) speakCurrentPrompt()
            }, 260L)
        }

        when (activeSkill) {
            SkillType.PHONE_NUMBER -> initPhoneNumberModule()
            SkillType.COUNT_MATH -> initCountMathModule()
            SkillType.PATTERN -> initPatternModule()
            SkillType.TRACING -> initTracingModule()
            SkillType.NAME_SAFETY -> initNameOrSafetyModule()
            SkillType.PHONICS -> initPhonicsModule()
            SkillType.EYE_REST -> initEyeRestModule()
            SkillType.SHAKE_PUPPY -> initShakePuppyModule()
            SkillType.BLOW_CANDLES -> initBlowCandlesModule()
            SkillType.BEDTIME_SLEEP -> initBedtimeSleepModule()
        }
    }

    override fun onResume() {
        super.onResume()
        AppBlockerService.isLockScreenVisible = true
        if (!isPreview && !isUnlocked) {
            AudioSilenceManager.silenceBlockedApps(this)
        }
    }

    override fun onPause() {
        super.onPause()
        AppBlockerService.isLockScreenVisible = false
        stopSensorsAndMic()
    }

    private fun stopSensorsAndMic() {
        micBlowActive = false
        sensorManager?.unregisterListener(this)
    }

    private var currentVoicePromptAction: () -> Unit = {}

    private fun speakCurrentPrompt() {
        currentVoicePromptAction()
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupParentLongPress() {
        binding.btnParentLongPress.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    handler.postDelayed(parentLongPressRunnable, 2800L)
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    handler.removeCallbacks(parentLongPressRunnable)
                    true
                }
                else -> false
            }
        }
    }

    // =========================================================================
    // MODULE 1: PHONE NUMBER & EMERGENCY STORIES (Auto-Ladder, Chunks, Musical, Call Finale)
    // =========================================================================
    private fun initPhoneNumberModule() {
        binding.panelPhoneMode.visibility = View.VISIBLE
        binding.panelSkillArena.visibility = View.GONE
        binding.btnSingRhythm.visibility = View.VISIBLE

        ImageUtils.loadCardAvatar(binding.ivCardPhoto, currentCard)
        binding.tvCardTitle.text = currentCard.displayTitle()
        binding.tvCardMeaning.text = if (prefs.voiceMode == PrefsManager.VOICE_ENGLISH) {
            currentCard.meaningEn.ifBlank { "Type ${currentCard.labelEn}'s number!" }
        } else {
            currentCard.meaningTe.ifBlank { "${currentCard.labelTe} ఫోన్ నంబర్ కొట్టు!" }
        }

        // Auto-Ladder backward chaining pre-fill!
        val isAutoLadder = prefs.learningMode == PrefsManager.MODE_LADDER
        val prefix = LearningEngine.prefilledPrefix(currentCard.number, isAutoLadder, prefs.ladderCleanWins)
        enteredDigits.clear()
        enteredDigits.append(prefix)

        binding.pbDigitJourney.max = currentCard.number.length
        binding.tvFeedback.text = if (prefs.voiceMode == PrefsManager.VOICE_ENGLISH) {
            "Tap sky for magic ✨ · Type the number"
        } else {
            "నంబర్ కొట్టు · ఆకాశం నొక్కితే మ్యాజిక్ ✨"
        }
        binding.btnHint.visibility = if (prefs.learningMode == PrefsManager.MODE_HINT || isAutoLadder) {
            View.VISIBLE
        } else View.GONE
        binding.btnHint.setOnClickListener { triggerPhoneHint() }

        binding.btnSingRhythm.setOnClickListener {
            vibrateShort(25)
            voice.speakRhythmChant(currentCard)
        }

        currentVoicePromptAction = { voice.speakPhonePrompt(currentCard) }

        buildDigitSlots()
        setupKeypad()
        refreshDigitUi()
        scheduleAutoNudge()
    }

    private fun scheduleAutoNudge() {
        handler.removeCallbacks(autoNudgeRunnable)
        if (prefs.learningMode != PrefsManager.MODE_MEMORY) {
            handler.postDelayed(autoNudgeRunnable, 5000L)
        }
    }

    private fun buildDigitSlots() {
        binding.digitRowsContainer.removeAllViews()
        slotViews.clear()

        val totalLen = currentCard.number.length
        val rows: List<List<Int>> = when {
            totalLen <= 5 -> listOf((0 until totalLen).toList())
            prefs.groupingMode == PrefsManager.GROUP_5_5 ->
                listOf((0 until 5).toList(), (5 until totalLen).toList())
            else ->
                listOf((0 until 6).toList(), (6 until totalLen).toList())
        }

        val boxWidthDp = if (totalLen <= 4) 64 else if (rows.first().size == 6) 44 else 52
        val boxHeightDp = if (totalLen <= 4) 68 else 52
        val textSp = if (totalLen <= 4) 32f else 25f

        for ((rowIdx, indices) in rows.withIndex()) {
            val rowLayout = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    if (rowIdx > 0) topMargin = dp(8)
                }
            }

            for (pos in indices) {
                if (prefs.groupingMode == PrefsManager.GROUP_3_3_4 && rowIdx == 0 && pos == 3) {
                    val dash = TextView(this).apply {
                        text = "-"
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
                        setTextColor(Color.WHITE)
                        setPadding(dp(3), 0, dp(3), 0)
                    }
                    rowLayout.addView(dash)
                }
                val tv = TextView(this).apply {
                    gravity = Gravity.CENTER
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, textSp)
                    setTypeface(typeface, Typeface.BOLD)
                    layoutParams = LinearLayout.LayoutParams(dp(boxWidthDp), dp(boxHeightDp)).apply {
                        marginStart = dp(4)
                        marginEnd = dp(4)
                    }
                }
                slotViews.add(tv)
                rowLayout.addView(tv)
            }
            binding.digitRowsContainer.addView(rowLayout)
        }
    }

    private fun setupKeypad() {
        val pairs = listOf(
            '0' to binding.key0, '1' to binding.key1, '2' to binding.key2,
            '3' to binding.key3, '4' to binding.key4, '5' to binding.key5,
            '6' to binding.key6, '7' to binding.key7, '8' to binding.key8, '9' to binding.key9
        )
        for ((digit, view) in pairs) {
            keyViews[digit] = view
            view.setOnClickListener { onDigitPressed(digit, view) }
        }

        binding.keyBack.setOnClickListener {
            vibrateShort(20)
            val minLen = LearningEngine.prefilledPrefix(
                currentCard.number,
                prefs.learningMode == PrefsManager.MODE_LADDER,
                prefs.ladderCleanWins
            ).length
            if (enteredDigits.length > minLen) {
                enteredDigits.deleteCharAt(enteredDigits.length - 1)
                refreshDigitUi()
                scheduleAutoNudge()
            }
        }

        binding.keySpeak.setOnClickListener {
            vibrateShort(25)
            voice.speakPhonePrompt(currentCard)
        }
    }

    private fun onDigitPressed(digit: Char, keyView: View) {
        if (isUnlocked) return
        // Anti-mash 300ms toddler debounce prevents accidental double entries
        val now = SystemClock.elapsedRealtime()
        if (now - lastKeyTapElapsed < 300L) return
        lastKeyTapElapsed = now

        val target = currentCard.number
        if (enteredDigits.length >= target.length) return

        keyView.animate().scaleX(0.91f).scaleY(0.91f).setDuration(55).withEndAction {
            keyView.animate().scaleX(1f).scaleY(1f).setDuration(75).start()
        }.start()
        vibrateShort(22)

        val idx = enteredDigits.length
        val expected = target[idx]

        if (prefs.toddlerFriendlyErrors && digit != expected) {
            if (!currentCard.isEmergency) prefs.recordDigitOutcome(idx, false)
            voice.speakTryAgain()
            flashSlotError(idx)
            binding.tvFeedback.text = if (prefs.voiceMode == PrefsManager.VOICE_ENGLISH) {
                "Oops! Try again"
            } else "పర్వాలేదు! మళ్ళీ కొట్టు!"
            scheduleAutoNudge()
            return
        }

        // Musical xylophone note + English-only digit voice + wallpaper sparkle!
        if (prefs.musicalNotesEnabled) MusicalTonePlayer.playDigitNote(digit)
        voice.speakDigit(digit)
        if (!currentCard.isEmergency) prefs.recordDigitOutcome(idx, digit == expected)

        enteredDigits.append(digit)
        refreshDigitUi()

        if (enteredDigits.length == target.length) {
            handler.removeCallbacks(autoNudgeRunnable)
            if (enteredDigits.toString() == target) {
                if (prefs.greenCallFinaleEnabled) {
                    showGreenCallFinale()
                } else {
                    completeUnlock(wasPhone = true, customTitle = null, customSub = null)
                }
            } else {
                voice.speakTryAgain()
                shakeView(binding.digitRowsContainer)
                handler.postDelayed({
                    enteredDigits.clear()
                    refreshDigitUi()
                    scheduleAutoNudge()
                }, 650L)
            }
        } else {
            scheduleAutoNudge()
        }
    }

    private fun showGreenCallFinale() {
        binding.keypadContainer.visibility = View.GONE
        binding.callFinaleContainer.visibility = View.VISIBLE
        binding.tvCallFinalePrompt.text = if (prefs.voiceMode == PrefsManager.VOICE_ENGLISH) {
            "Press the GREEN Call button!"
        } else "ఇప్పుడు గ్రీన్ కాల్ బటన్ నొక్కు!"
        voice.speakGreenCallPrompt()

        // Gentle breathing animation on Green Call button
        binding.btnGreenCall.animate().scaleX(1.06f).scaleY(1.06f).setDuration(350).withEndAction {
            binding.btnGreenCall.animate().scaleX(1f).scaleY(1f).setDuration(350).start()
        }.start()

        binding.btnGreenCall.setOnClickListener {
            vibrateShort(40)
            MusicalTonePlayer.playRingRing()
            binding.interactiveWallpaper.spawnCelebrationBurst()
            completeUnlock(wasPhone = true, customTitle = null, customSub = null)
        }
    }

    private fun triggerPhoneHint() {
        usedHintThisRound = true
        val start = enteredDigits.length
        val target = currentCard.number
        if (start >= target.length) return
        val end = (start + 3).coerceAtMost(target.length)
        hintRevealUntilIndex = end - 1
        voice.speakHintChunk(target.substring(start, end))
        refreshDigitUi()
        handler.postDelayed({
            hintRevealUntilIndex = -1
            refreshDigitUi()
        }, 2800L)
    }

    private fun chunkDrawableForPosition(pos: Int, totalLen: Int): Int {
        if (totalLen <= 5) return R.drawable.bg_digit_chunk_a
        return if (prefs.groupingMode == PrefsManager.GROUP_5_5) {
            if (pos < 5) R.drawable.bg_digit_chunk_a else R.drawable.bg_digit_chunk_b
        } else {
            when {
                pos < 3 -> R.drawable.bg_digit_chunk_a
                pos < 6 -> R.drawable.bg_digit_chunk_b
                else -> R.drawable.bg_digit_chunk_c
            }
        }
    }

    private fun refreshDigitUi() {
        val target = currentCard.number
        val nextIdx = enteredDigits.length
        val isGuided = prefs.learningMode == PrefsManager.MODE_GUIDED
        binding.pbDigitJourney.progress = nextIdx

        for (i in slotViews.indices) {
            val tv = slotViews[i]
            when {
                i < nextIdx -> {
                    tv.text = enteredDigits[i].toString()
                    tv.setTextColor(ContextCompat.getColor(this, R.color.success_green))
                    tv.setBackgroundResource(R.drawable.bg_digit_filled)
                }
                i == nextIdx -> {
                    tv.setBackgroundResource(R.drawable.bg_digit_active)
                    if (isGuided || i <= hintRevealUntilIndex) {
                        tv.text = target[i].toString()
                        tv.setTextColor(ContextCompat.getColor(this, R.color.kid_text_ghost))
                    } else tv.text = ""
                }
                else -> {
                    tv.setBackgroundResource(chunkDrawableForPosition(i, target.length))
                    if (isGuided || i <= hintRevealUntilIndex) {
                        tv.text = target[i].toString()
                        tv.setTextColor(ContextCompat.getColor(this, R.color.kid_text_ghost))
                    } else tv.text = ""
                }
            }
        }

        val glowChar = if (isGuided && nextIdx < target.length) target[nextIdx] else null
        for ((ch, kv) in keyViews) {
            kv.setBackgroundResource(if (ch == glowChar) R.drawable.bg_key_glow else R.drawable.bg_key_glass)
        }
    }

    private fun flashSlotError(index: Int) {
        if (index !in slotViews.indices) return
        val tv = slotViews[index]
        tv.setBackgroundResource(R.drawable.bg_digit_error)
        shakeView(tv)
        vibrateShort(65)
        handler.postDelayed({ refreshDigitUi() }, 420L)
    }

    // =========================================================================
    // SHARED ARENA SETUP HELPER
    // =========================================================================
    private fun openArena(avatarRes: Int, title: String, subtitle: String, prompt: String) {
        binding.panelPhoneMode.visibility = View.GONE
        binding.panelSkillArena.visibility = View.VISIBLE
        binding.btnSingRhythm.visibility = View.GONE
        binding.tracingCanvas.visibility = View.GONE
        binding.arenaStageContainer.visibility = View.VISIBLE
        binding.arenaStageContainer.removeAllViews()
        binding.arenaChoicesContainer.removeAllViews()

        binding.ivCardPhoto.setImageResource(avatarRes)
        binding.tvCardTitle.text = title
        binding.tvCardMeaning.text = subtitle
        binding.tvArenaPrompt.text = prompt
    }

    private fun makeBigChoiceButton(label: String, onClick: (TextView) -> Unit): TextView {
        return TextView(this).apply {
            text = label
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(ContextCompat.getColor(this@LockScreenActivity, R.color.kid_text_primary))
            setBackgroundResource(R.drawable.bg_key_glass)
            setPadding(dp(10), dp(16), dp(10), dp(16))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(5)
                marginEnd = dp(5)
            }
            setOnClickListener { onClick(this) }
        }
    }

    // =========================================================================
    // MODULE 2: POP-TO-COUNT & FEED-THE-PUPPY VISUAL MATH
    // =========================================================================
    private fun initCountMathModule() {
        val ch = LearningEngine.generateCountOrMath()
        val prompt = if (prefs.voiceMode == PrefsManager.VOICE_ENGLISH) ch.promptEn else ch.promptTe
        openArena(
            avatarRes = if (ch.isAddition) R.drawable.art_puppy_awake else R.drawable.art_mango,
            title = if (ch.isAddition) "🐶 Puppy Math" else "🥭 Pop & Count",
            subtitle = prompt,
            prompt = prompt
        )
        currentVoicePromptAction = { voice.speakBilingual(ch.promptTe, ch.promptEn) }

        var poppedCount = 0
        val countDisplay = TextView(this).apply {
            text = "Tap to count: 0"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(ContextCompat.getColor(this@LockScreenActivity, R.color.accent_indigo))
        }
        binding.arenaStageContainer.addView(countDisplay)

        // Two neat rows of tappable items
        val totalItems = ch.answer
        val row1 = LinearLayout(this).apply { gravity = Gravity.CENTER; orientation = LinearLayout.HORIZONTAL }
        val row2 = LinearLayout(this).apply { gravity = Gravity.CENTER; orientation = LinearLayout.HORIZONTAL }

        for (i in 0 until totalItems) {
            val itemView = TextView(this).apply {
                text = ch.itemEmoji
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 42f)
                setPadding(dp(8), dp(6), dp(8), dp(6))
                var popped = false
                setOnClickListener {
                    if (!popped) {
                        popped = true
                        poppedCount++
                        alpha = 0.45f
                        animate().scaleX(1.28f).scaleY(1.28f).setDuration(90).withEndAction {
                            animate().scaleX(0.95f).scaleY(0.95f).setDuration(90).start()
                        }.start()
                        if (prefs.musicalNotesEnabled) MusicalTonePlayer.playPopSparkle()
                        voice.speakNumberEnglish(poppedCount)
                        countDisplay.text = "Counted: $poppedCount"
                        vibrateShort(20)
                    }
                }
            }
            if (i < 4) row1.addView(itemView) else row2.addView(itemView)
        }
        binding.arenaStageContainer.addView(row1)
        if (totalItems > 4) binding.arenaStageContainer.addView(row2)

        for (opt in ch.choices) {
            binding.arenaChoicesContainer.addView(makeBigChoiceButton(opt.toString()) { btn ->
                vibrateShort(25)
                voice.speakNumberEnglish(opt)
                if (opt == ch.answer) {
                    btn.setBackgroundResource(R.drawable.bg_digit_filled)
                    completeUnlock(false, null, "${ch.answer} ${ch.itemEmoji}")
                } else {
                    btn.setBackgroundResource(R.drawable.bg_digit_error)
                    shakeView(btn)
                    voice.speakTryAgain()
                    handler.postDelayed({ btn.setBackgroundResource(R.drawable.bg_key_glass) }, 450L)
                }
            })
        }
    }

    // =========================================================================
    // MODULE 3: PATTERN DETECTIVE (ABAB / AAB Train)
    // =========================================================================
    private fun initPatternModule() {
        val pat = LearningEngine.generatePattern()
        val prompt = if (prefs.voiceMode == PrefsManager.VOICE_ENGLISH) pat.promptEn else pat.promptTe
        openArena(R.drawable.art_rocket, "🚂 Pattern Train", prompt, prompt)
        currentVoicePromptAction = { voice.speakBilingual(pat.promptTe, pat.promptEn) }

        val seqRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(6), dp(14), dp(6), dp(14))
        }
        for (item in pat.sequence) {
            seqRow.addView(TextView(this).apply {
                text = item
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 36f)
                setPadding(dp(6), 0, dp(6), 0)
            })
        }
        seqRow.addView(TextView(this).apply {
            text = "❓"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 36f)
            setBackgroundResource(R.drawable.bg_digit_active)
            setPadding(dp(8), dp(4), dp(8), dp(4))
        })
        binding.arenaStageContainer.addView(seqRow)

        for (opt in pat.choices) {
            binding.arenaChoicesContainer.addView(makeBigChoiceButton(opt) { btn ->
                vibrateShort(25)
                if (opt == pat.answer) {
                    btn.setBackgroundResource(R.drawable.bg_digit_filled)
                    completeUnlock(false, null, "Pattern Complete! $opt")
                } else {
                    btn.setBackgroundResource(R.drawable.bg_digit_error)
                    shakeView(btn)
                    voice.speakTryAgain()
                    handler.postDelayed({ btn.setBackgroundResource(R.drawable.bg_key_glass) }, 450L)
                }
            })
        }
    }

    // =========================================================================
    // MODULE 4: FINGER-TRACING CANVAS (A-Z, 0-9, Shapes)
    // =========================================================================
    private fun initTracingModule() {
        val target = LearningEngine.generateTracingTarget()
        val prompt = if (prefs.voiceMode == PrefsManager.VOICE_ENGLISH) target.promptEn else target.promptTe
        openArena(R.drawable.art_star, "✏️ Finger Trace", prompt, prompt)
        binding.arenaStageContainer.visibility = View.GONE
        binding.tracingCanvas.visibility = View.VISIBLE
        binding.tracingCanvas.setSymbol(target.symbol)

        currentVoicePromptAction = {
            voice.speakBilingual(target.promptTe, target.promptEn)
        }

        binding.tracingCanvas.onTraceComplete = {
            vibrateShort(45)
            binding.interactiveWallpaper.spawnCelebrationBurst()
            completeUnlock(false, null, "Great Tracing: ${target.symbol}!")
        }

        binding.arenaChoicesContainer.addView(makeBigChoiceButton("🔄 Clear") {
            binding.tracingCanvas.resetTracing()
        })
    }

    // =========================================================================
    // MODULE 5: NAME BUILDER + HOME CITY & STREET SAFETY
    // =========================================================================
    private fun initNameOrSafetyModule() {
        val doName = kotlin.random.Random.nextBoolean()
        if (doName) {
            val (targetName, pool) = LearningEngine.buildShuffledNameLetters(prefs.childName)
            val prompt = if (prefs.voiceMode == PrefsManager.VOICE_ENGLISH) {
                "Spell your name: $targetName"
            } else "నీ పేరు అక్షరాలు నొక్కు: $targetName"
            openArena(R.drawable.art_star, "🏷️ My Name", prompt, targetName)
            currentVoicePromptAction = {
                voice.speakBilingual("నీ పేరు అక్షరాలు నొక్కు!", "Tap the letters of your name!")
            }

            val typed = StringBuilder()
            val slotsRow = LinearLayout(this).apply { gravity = Gravity.CENTER; orientation = LinearLayout.HORIZONTAL }
            val letterSlots = mutableListOf<TextView>()
            for (ch in targetName) {
                val tv = TextView(this).apply {
                    text = ch.toString()
                    setTextColor(ContextCompat.getColor(this@LockScreenActivity, R.color.kid_text_ghost))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
                    setTypeface(typeface, Typeface.BOLD)
                    gravity = Gravity.CENTER
                    setBackgroundResource(R.drawable.bg_digit_empty)
                    layoutParams = LinearLayout.LayoutParams(dp(42), dp(50)).apply {
                        marginStart = dp(3); marginEnd = dp(3)
                    }
                }
                letterSlots.add(tv)
                slotsRow.addView(tv)
            }
            binding.arenaStageContainer.addView(slotsRow)

            // 2 rows of speaking letter tiles
            val r1 = LinearLayout(this).apply { gravity = Gravity.CENTER; orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(14), 0, dp(6)) }
            val r2 = LinearLayout(this).apply { gravity = Gravity.CENTER; orientation = LinearLayout.HORIZONTAL }
            pool.forEachIndexed { idx, letter ->
                val tile = TextView(this).apply {
                    text = letter.toString()
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
                    setTypeface(typeface, Typeface.BOLD)
                    setTextColor(ContextCompat.getColor(this@LockScreenActivity, R.color.kid_text_primary))
                    gravity = Gravity.CENTER
                    setBackgroundResource(R.drawable.bg_key_glass)
                    layoutParams = LinearLayout.LayoutParams(dp(56), dp(56)).apply {
                        marginStart = dp(4); marginEnd = dp(4)
                    }
                    setOnClickListener {
                        vibrateShort(22)
                        val expected = targetName[typed.length]
                        if (letter == expected) {
                            if (prefs.musicalNotesEnabled) MusicalTonePlayer.playPopSparkle()
                            voice.speakLetterEnglish(letter)
                            val slot = letterSlots[typed.length]
                            slot.setTextColor(ContextCompat.getColor(this@LockScreenActivity, R.color.success_green))
                            slot.setBackgroundResource(R.drawable.bg_digit_filled)
                            typed.append(letter)
                            alpha = 0.35f
                            isEnabled = false
                            if (typed.length == targetName.length) {
                                completeUnlock(false, null, "⭐ $targetName ⭐")
                            }
                        } else {
                            shakeView(this)
                            voice.speakTryAgain()
                        }
                    }
                }
                if (idx < (pool.size + 1) / 2) r1.addView(tile) else r2.addView(tile)
            }
            binding.arenaStageContainer.addView(r1)
            binding.arenaStageContainer.addView(r2)
        } else {
            val q = LearningEngine.generateSafetyOrCity(prefs.homeCity)
            initChoiceQuiz(q, R.drawable.art_police)
        }
    }

    // =========================================================================
    // MODULE 6: PHONICS & OPPOSITES ("I SPY")
    // =========================================================================
    private fun initPhonicsModule() {
        val q = LearningEngine.generatePhonicsOrOpposites()
        initChoiceQuiz(q, R.drawable.art_owl)
    }

    private fun initChoiceQuiz(q: ChoiceQuizChallenge, avatarRes: Int) {
        val title = if (prefs.voiceMode == PrefsManager.VOICE_ENGLISH) q.titleEn else q.titleTe
        val prompt = if (prefs.voiceMode == PrefsManager.VOICE_ENGLISH) q.spokenEn else q.spokenTe
        openArena(avatarRes, title, prompt, prompt)
        currentVoicePromptAction = {
            if (q.isEnglishSpoken) voice.speakText(q.spokenEn, flush = true, forceEnglish = true)
            else voice.speakBilingual(q.spokenTe, q.spokenEn)
        }

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        for (choice in q.choices) {
            val btn = TextView(this).apply {
                text = choice
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(ContextCompat.getColor(this@LockScreenActivity, R.color.kid_text_primary))
                setBackgroundResource(R.drawable.bg_key_glass)
                setPadding(dp(16), dp(18), dp(16), dp(18))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(10) }
                setOnClickListener {
                    vibrateShort(25)
                    if (choice == q.correctChoice) {
                        setBackgroundResource(R.drawable.bg_digit_filled)
                        completeUnlock(false, null, choice)
                    } else {
                        setBackgroundResource(R.drawable.bg_digit_error)
                        shakeView(this)
                        voice.speakTryAgain()
                        handler.postDelayed({ setBackgroundResource(R.drawable.bg_key_glass) }, 450L)
                    }
                }
            }
            col.addView(btn)
        }
        binding.arenaStageContainer.addView(col)
    }

    // =========================================================================
    // MODULE 7: EYE-REST OWL (10-Second Gentle Eye Break)
    // =========================================================================
    private fun initEyeRestModule() {
        val promptTe = "కళ్ళు 5 సార్లు ఆర్పు, కిటికీ బయట దూరంగా చూడు!"
        val promptEn = "Blink your eyes 5 times and look far away!"
        openArena(
            R.drawable.art_owl,
            "🦉 Eye-Rest Owl",
            "10-second healthy eye break",
            if (prefs.voiceMode == PrefsManager.VOICE_ENGLISH) promptEn else promptTe
        )
        currentVoicePromptAction = { voice.speakBilingual(promptTe, promptEn) }

        val owlImg = ImageView(this).apply {
            setImageResource(R.drawable.art_owl)
            layoutParams = LinearLayout.LayoutParams(dp(140), dp(140))
        }
        val timerText = TextView(this).apply {
            text = "10"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 48f)
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(ContextCompat.getColor(this@LockScreenActivity, R.color.success_green))
            setPadding(0, dp(12), 0, 0)
        }
        binding.arenaStageContainer.addView(owlImg)
        binding.arenaStageContainer.addView(timerText)

        var secLeft = 10
        val ticker = object : Runnable {
            override fun run() {
                if (isFinishing || isUnlocked) return
                timerText.text = secLeft.toString()
                // Gentle owl blink
                owlImg.animate().scaleY(0.88f).setDuration(150).withEndAction {
                    owlImg.animate().scaleY(1f).setDuration(150).start()
                }.start()
                if (secLeft <= 0) {
                    completeUnlock(false, null, "Happy Healthy Eyes! 🦉")
                } else {
                    secLeft--
                    handler.postDelayed(this, 1000L)
                }
            }
        }
        handler.postDelayed(ticker, 900L)
    }

    // =========================================================================
    // MODULE 8: SHAKE TO WAKE THE PUPPY (Accelerometer + Tap Fallback!)
    // =========================================================================
    private fun initShakePuppyModule() {
        val promptTe = "కుక్కపిల్ల నిద్రపోతోంది! ఫోన్ ని 5 సార్లు ఊపు!"
        val promptEn = "Puppy is sleeping! Shake the phone 5 times to wake it!"
        openArena(
            R.drawable.art_puppy_sleep,
            "🐶 Wake the Puppy",
            "Shake phone (or tap puppy)",
            if (prefs.voiceMode == PrefsManager.VOICE_ENGLISH) promptEn else promptTe
        )
        currentVoicePromptAction = { voice.speakBilingual(promptTe, promptEn) }

        shakeCount = 0
        val img = ImageView(this).apply {
            setImageResource(R.drawable.art_puppy_sleep)
            layoutParams = LinearLayout.LayoutParams(dp(160), dp(160))
            setOnClickListener { registerPuppyWakeStep() }
        }
        val pb = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 5
            progress = 0
            layoutParams = LinearLayout.LayoutParams(dp(220), dp(18)).apply { topMargin = dp(16) }
        }
        puppyImageView = img
        puppyProgressBar = pb
        binding.arenaStageContainer.addView(img)
        binding.arenaStageContainer.addView(pb)

        sensorManager = getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let { accel ->
            sensorManager?.registerListener(this, accel, SensorManager.SENSOR_DELAY_UI)
        }
    }

    private fun registerPuppyWakeStep() {
        if (isUnlocked || activeSkill != SkillType.SHAKE_PUPPY) return
        shakeCount++
        puppyProgressBar?.progress = shakeCount.coerceAtMost(5)
        puppyImageView?.let { shakeView(it) }
        if (prefs.musicalNotesEnabled) MusicalTonePlayer.playPopSparkle()
        voice.speakNumberEnglish(shakeCount)
        vibrateShort(30)

        if (shakeCount >= 5) {
            sensorManager?.unregisterListener(this)
            puppyImageView?.setImageResource(R.drawable.art_puppy_awake)
            completeUnlock(false, null, "Woof! Puppy is Awake! 🐶")
        }
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event?.sensor?.type != Sensor.TYPE_ACCELEROMETER || activeSkill != SkillType.SHAKE_PUPPY) return
        val gForce = sqrt(
            event.values[0] * event.values[0] +
                event.values[1] * event.values[1] +
                event.values[2] * event.values[2]
        ) / SensorManager.GRAVITY_EARTH
        val now = System.currentTimeMillis()
        if (gForce > 1.75f && now - lastShakeTimeMs > 420L) {
            lastShakeTimeMs = now
            registerPuppyWakeStep()
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    // =========================================================================
    // MODULE 9: BLOW OUT THE CANDLES (Live Mic Level + Tap-to-Puff!)
    // =========================================================================
    private fun initBlowCandlesModule() {
        val promptTe = "క్యాండిల్స్ మీద గాలి ఊదు లేదా నొక్కు!"
        val promptEn = "Blow on the candles (or tap them) to puff them out!"
        openArena(
            R.drawable.art_star,
            "🎂 Blow the Candles",
            "Blow air or tap each flame",
            if (prefs.voiceMode == PrefsManager.VOICE_ENGLISH) promptEn else promptTe
        )
        currentVoicePromptAction = { voice.speakBilingual(promptTe, promptEn) }

        candlesRemaining = 3
        candleViews.clear()
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        for (i in 0 until 3) {
            val candle = TextView(this).apply {
                text = "🕯️"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 62f)
                setPadding(dp(12), dp(12), dp(12), dp(12))
                setOnClickListener { puffOutNextCandle() }
            }
            candleViews.add(candle)
            row.addView(candle)
        }
        binding.arenaStageContainer.addView(row)

        startMicBlowDetectorIfPermitted()
    }

    private fun puffOutNextCandle() {
        if (isUnlocked || candlesRemaining <= 0) return
        val idx = 3 - candlesRemaining
        if (idx in candleViews.indices) {
            candleViews[idx].text = "💨"
            candleViews[idx].alpha = 0.5f
        }
        candlesRemaining--
        if (prefs.musicalNotesEnabled) MusicalTonePlayer.playPopSparkle()
        vibrateShort(25)
        binding.interactiveWallpaper.spawnCelebrationBurst()
        if (candlesRemaining <= 0) {
            micBlowActive = false
            completeUnlock(false, null, "Yay! Candles Blown Out! 🎂")
        }
    }

    @SuppressLint("MissingPermission")
    private fun startMicBlowDetectorIfPermitted() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            return
        }
        micBlowActive = true
        thread(start = true, isDaemon = true) {
            val minBuf = AudioRecord.getMinBufferSize(
                16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
            )
            if (minBuf <= 0) return@thread
            var recorder: AudioRecord? = null
            try {
                recorder = AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    16000,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuf
                )
                val buf = ShortArray(minBuf)
                recorder.startRecording()
                var lastPuffMs = 0L
                while (micBlowActive && !isFinishing && !isUnlocked) {
                    val read = recorder.read(buf, 0, buf.size)
                    if (read > 0) {
                        var peak = 0
                        for (i in 0 until read) {
                            val v = abs(buf[i].toInt())
                            if (v > peak) peak = v
                        }
                        val now = System.currentTimeMillis()
                        if (peak > 12000 && now - lastPuffMs > 650L) {
                            lastPuffMs = now
                            handler.post { puffOutNextCandle() }
                        }
                    }
                    Thread.sleep(60)
                }
            } catch (_: Exception) {
            } finally {
                try {
                    recorder?.stop()
                    recorder?.release()
                } catch (_: Exception) {
                }
            }
        }
    }

    // =========================================================================
    // MODULE 10: BEDTIME / DAILY CAP ("PHONE IS SLEEPY" MOON)
    // =========================================================================
    private fun initBedtimeSleepModule() {
        val promptTe = "ఫోన్ పడుకుంది! రేపు చూద్దాం గుడ్ నైట్!"
        val promptEn = "The phone went to sleep! Good night, see you tomorrow!"
        openArena(
            R.drawable.art_moon_sleep,
            "🌙 Phone Is Sleepy",
            "Hold ⚙ 3s for parent override",
            if (prefs.voiceMode == PrefsManager.VOICE_ENGLISH) promptEn else promptTe
        )
        currentVoicePromptAction = { voice.speakBilingual(promptTe, promptEn) }

        val moon = ImageView(this).apply {
            setImageResource(R.drawable.art_moon_sleep)
            layoutParams = LinearLayout.LayoutParams(dp(170), dp(170))
        }
        binding.arenaStageContainer.addView(moon)
    }

    // =========================================================================
    // SHARED UNLOCK CELEBRATION & RELAUNCH
    // =========================================================================
    private fun completeUnlock(wasPhone: Boolean, customTitle: String?, customSub: String?) {
        if (isUnlocked) return
        isUnlocked = true
        stopSensorsAndMic()
        handler.removeCallbacks(autoNudgeRunnable)

        prefs.recordUnlockSuccess(usedHintThisRound, wasPhone)
        if (!isPreview) prefs.startUnlockWindow()

        MusicalTonePlayer.playHappyArpeggio()
        if (wasPhone) {
            voice.speakPhoneSuccess(currentCard)
            ImageUtils.loadCardAvatar(binding.ivCelebratePhoto, currentCard)
        } else {
            voice.speakGeneralSuccess()
            binding.ivCelebratePhoto.setImageResource(R.drawable.art_star)
        }

        binding.tvCelebrateTitle.text = customTitle ?: if (prefs.voiceMode == PrefsManager.VOICE_ENGLISH) {
            "Great Job!"
        } else "శభాష్!"

        binding.tvCelebrateSubtitle.text = customSub ?: if (wasPhone) {
            val formatted = LearningEngine.formatNumber(currentCard.number, prefs.groupingMode == PrefsManager.GROUP_5_5)
            if (prefs.voiceMode == PrefsManager.VOICE_ENGLISH) {
                "$formatted\n${currentCard.labelEn}'s Number"
            } else {
                "$formatted\nఇది ${currentCard.labelTe} ఫోన్ నంబర్!"
            }
        } else ""

        binding.celebrationOverlay.alpha = 0f
        binding.celebrationOverlay.visibility = View.VISIBLE
        binding.celebrationOverlay.animate().alpha(1f).setDuration(220).start()

        handler.postDelayed({
            if (!isPreview) {
                AudioSilenceManager.restoreMediaAudio(this)
                if (blockedPackage.isNotBlank() && blockedPackage != packageName) {
                    try {
                        packageManager.getLaunchIntentForPackage(blockedPackage)?.let { relaunch ->
                            relaunch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            startActivity(relaunch)
                        }
                    } catch (_: Exception) {
                    }
                }
            } else {
                Toast.makeText(this, "Preview completed!", Toast.LENGTH_SHORT).show()
            }
            finish()
        }, 1750L)
    }

    private fun shakeView(v: View) {
        v.startAnimation(TranslateAnimation(-12f, 12f, 0f, 0f).apply {
            duration = 55
            repeatCount = 4
            repeatMode = TranslateAnimation.REVERSE
        })
    }

    private fun vibrateShort(ms: Long) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator?.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                val vib = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vib?.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    @Suppress("DEPRECATION")
                    vib?.vibrate(ms)
                }
            }
        } catch (_: Exception) {
        }
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics).toInt()

    override fun onDestroy() {
        stopSensorsAndMic()
        handler.removeCallbacksAndMessages(null)
        voice.shutdown()
        super.onDestroy()
    }
}
