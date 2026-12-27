package com.diallearn.app

import android.Manifest
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.diallearn.app.databinding.ActivityMainBinding
import java.io.File
import java.util.UUID

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var prefs: PrefsManager
    private lateinit var voice: VoiceCoach
    private val handler = Handler(Looper.getMainLooper())

    private var isUpdatingUi = false
    private var activeTab = 0
    private var pendingPhotoCardId: String? = null
    private var pendingVoiceCardId: String? = null
    private var activeRecorder: MediaRecorder? = null

    private val pickCardPhotoLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        val cardId = pendingPhotoCardId ?: return@registerForActivityResult
        pendingPhotoCardId = null
        if (uri == null) return@registerForActivityResult
        val saved = ImageUtils.saveDownscaledImage(this, uri, "card_$cardId.jpg", 320)
        if (saved != null) {
            val cards = prefs.getFamilyCards()
            val updated = cards.map { if (it.id == cardId) it.copy(customPhotoPath = saved) else it }
            prefs.saveFamilyCards(updated)
            renderPhoneCards()
            Toast.makeText(this, "Family photo saved!", Toast.LENGTH_SHORT).show()
        }
    }

    private val pickWallpaperLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri == null) return@registerForActivityResult
        val saved = ImageUtils.saveDownscaledImage(this, uri, "custom_wallpaper.jpg", 1280)
        if (saved != null) {
            prefs.customWallpaperPath = saved
            Toast.makeText(this, "Custom wallpaper applied!", Toast.LENGTH_SHORT).show()
        }
    }

    private val requestMicPermissionLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val cardId = pendingVoiceCardId
        pendingVoiceCardId = null
        if (granted && cardId != null) {
            showVoiceRecorderDialog(cardId)
        } else if (!granted) {
            Toast.makeText(this, "Microphone permission is needed to record voice clips", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        prefs = PrefsManager(this)
        voice = VoiceCoach(this)

        bindNavigation()
        bindControls()

        // Auto-route first-time users directly to Setup tab if Accessibility isn't enabled yet
        if (!isAccessibilityEnabled() && !prefs.hasCompletedFirstSetup) {
            switchTab(3)
        } else {
            switchTab(0)
        }

        if (prefs.isProtectionEnabled && prefs.hasCompletedFirstSetup) {
            binding.root.alpha = 0.05f
            ParentGateHelper.authenticate(
                activity = this,
                title = "Parent Settings",
                subtitle = "Verify to edit DialLearn controls",
                onSuccess = { binding.root.alpha = 1f },
                onCancel = { finish() }
            )
        }
    }

    override fun onResume() {
        super.onResume()
        refreshUi()
    }

    private fun bindNavigation() {
        binding.navHome.setOnClickListener { switchTab(0) }
        binding.navSkills.setOnClickListener { switchTab(1) }
        binding.navThemes.setOnClickListener { switchTab(2) }
        binding.navSetup.setOnClickListener { switchTab(3) }
    }

    private fun switchTab(idx: Int) {
        activeTab = idx
        binding.tabHome.visibility = if (idx == 0) View.VISIBLE else View.GONE
        binding.tabSkills.visibility = if (idx == 1) View.VISIBLE else View.GONE
        binding.tabThemes.visibility = if (idx == 2) View.VISIBLE else View.GONE
        binding.tabSetup.visibility = if (idx == 3) View.VISIBLE else View.GONE

        val navs = listOf(binding.navHome, binding.navSkills, binding.navThemes, binding.navSetup)
        val activeCol = ContextCompat.getColor(this, R.color.accent_cyan)
        val idleCol = ContextCompat.getColor(this, R.color.oled_text_secondary)
        navs.forEachIndexed { i, tv ->
            if (i == idx) {
                tv.setBackgroundResource(R.drawable.bg_nav_active)
                tv.setTextColor(activeCol)
            } else {
                tv.background = null
                tv.setTextColor(idleCol)
            }
        }
    }

    private fun bindControls() {
        binding.switchMaster.setOnCheckedChangeListener { _, isChecked ->
            if (isUpdatingUi) return@setOnCheckedChangeListener
            if (isChecked && !isAccessibilityEnabled()) {
                binding.switchMaster.isChecked = false
                Toast.makeText(this, "First enable Accessibility Service in Setup tab", Toast.LENGTH_LONG).show()
                switchTab(3)
                return@setOnCheckedChangeListener
            }
            if (isChecked && prefs.lockedPackages.isEmpty()) {
                binding.switchMaster.isChecked = false
                Toast.makeText(this, "Select at least 1 app to lock first", Toast.LENGTH_LONG).show()
                startActivity(Intent(this, AppPickerActivity::class.java))
                return@setOnCheckedChangeListener
            }
            prefs.isProtectionEnabled = isChecked
            if (isChecked) {
                prefs.hasCompletedFirstSetup = true
                prefs.forceRelockNow()
            } else {
                CountdownOverlayManager.hide(this)
                AudioSilenceManager.restoreMediaAudio(this)
            }
            QuickToggleWidget.updateAllWidgets(this)
            refreshStatusTexts()
        }

        binding.btnPinWidget.setOnClickListener {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val mgr = getSystemService(AppWidgetManager::class.java)
                val provider = ComponentName(this, QuickToggleWidget::class.java)
                if (mgr.isRequestPinAppWidgetSupported) {
                    mgr.requestPinAppWidget(provider, null, null)
                } else {
                    Toast.makeText(this, "Long-press Home -> Widgets -> DialLearn", Toast.LENGTH_LONG).show()
                }
            } else {
                Toast.makeText(this, "Long-press Home -> Widgets -> DialLearn", Toast.LENGTH_LONG).show()
            }
        }

        binding.btnPreviewLock.setOnClickListener { launchPreview(null) }
        binding.btnTryPhone.setOnClickListener { launchPreview(SkillType.PHONE_NUMBER) }
        binding.btnTryTrace.setOnClickListener { launchPreview(SkillType.TRACING) }
        binding.btnTryGame.setOnClickListener {
            val extras = prefs.getEnabledExtraSkills()
            val pick = if (extras.isNotEmpty()) extras.random() else SkillType.COUNT_MATH
            launchPreview(pick)
        }

        binding.btnChooseApps.setOnClickListener {
            startActivity(Intent(this, AppPickerActivity::class.java))
        }

        // Permissions (Notice: ONLY bypasses Settings, NEVER delays locking target apps!)
        binding.btnPermAccessibility.setOnClickListener {
            AppBlockerService.parentSettingsBypassUntilMs = System.currentTimeMillis() + 60_000L
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        binding.btnPermOverlay.setOnClickListener {
            AppBlockerService.parentSettingsBypassUntilMs = System.currentTimeMillis() + 60_000L
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        }
        binding.btnPermBattery.setOnClickListener {
            AppBlockerService.parentSettingsBypassUntilMs = System.currentTimeMillis() + 60_000L
            try {
                startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
            } catch (_: Exception) {
                startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            }
        }
        binding.btnTestVoice.setOnClickListener {
            voice.speakTestSample()
            if (!voice.isTeluguSupported() && prefs.voiceMode != PrefsManager.VOICE_ENGLISH) {
                Toast.makeText(this, "Telugu voice pack missing. Tap 'TTS Pack' to install.", Toast.LENGTH_LONG).show()
            }
        }
        binding.btnInstallTts.setOnClickListener {
            AppBlockerService.parentSettingsBypassUntilMs = System.currentTimeMillis() + 60_000L
            try {
                startActivity(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA))
            } catch (_: Exception) {
                startActivity(Intent("com.android.settings.TTS_SETTINGS"))
            }
        }

        // Skills & Family
        binding.btnAddNumber.setOnClickListener { showPhoneEditorDialog(null) }
        binding.btnSaveProfile.setOnClickListener {
            prefs.childName = binding.etChildName.text.toString()
            prefs.homeCity = binding.etHomeCity.text.toString()
            Toast.makeText(this, "Child safety profile saved!", Toast.LENGTH_SHORT).show()
        }
        binding.switchEmergencyCards.setOnCheckedChangeListener { _, c -> if (!isUpdatingUi) prefs.emergencyCardsEnabled = c }
        binding.switchRotateNumbers.setOnCheckedChangeListener { _, c -> if (!isUpdatingUi) prefs.rotateFamilyNumbers = c }

        binding.seekPhoneWeight.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                val pct = progress * 10
                binding.tvPhoneWeightLabel.text = "Phone Number Priority: $pct%"
                if (fromUser) prefs.phoneWeightPercent = pct
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })

        binding.swSkillCount.setOnCheckedChangeListener { _, c -> if (!isUpdatingUi) prefs.skillCountEnabled = c }
        binding.swSkillPattern.setOnCheckedChangeListener { _, c -> if (!isUpdatingUi) prefs.skillPatternEnabled = c }
        binding.swSkillTrace.setOnCheckedChangeListener { _, c -> if (!isUpdatingUi) prefs.skillTraceEnabled = c }
        binding.swSkillNameSafety.setOnCheckedChangeListener { _, c -> if (!isUpdatingUi) prefs.skillNameSafetyEnabled = c }
        binding.swSkillPhonics.setOnCheckedChangeListener { _, c -> if (!isUpdatingUi) prefs.skillPhonicsEnabled = c }
        binding.swSkillEyeRest.setOnCheckedChangeListener { _, c -> if (!isUpdatingUi) prefs.skillEyeRestEnabled = c }
        binding.swSkillShakePuppy.setOnCheckedChangeListener { _, c -> if (!isUpdatingUi) prefs.skillShakePuppyEnabled = c }
        binding.swSkillBlowCandles.setOnCheckedChangeListener { _, c -> if (!isUpdatingUi) prefs.skillBlowCandlesEnabled = c }

        // Themes & Learning Curve
        binding.cardThemeSpace.setOnClickListener { selectWallpaperTheme(WallpaperTheme.SPACE) }
        binding.cardThemeMeadow.setOnClickListener { selectWallpaperTheme(WallpaperTheme.MEADOW) }
        binding.cardThemeOcean.setOnClickListener { selectWallpaperTheme(WallpaperTheme.OCEAN) }
        binding.cardThemeSafari.setOnClickListener { selectWallpaperTheme(WallpaperTheme.SAFARI) }

        binding.btnPickCustomWallpaper.setOnClickListener { pickWallpaperLauncher.launch("image/*") }
        binding.btnClearCustomWallpaper.setOnClickListener {
            prefs.customWallpaperPath = ""
            Toast.makeText(this, "Using built-in interactive wallpaper", Toast.LENGTH_SHORT).show()
        }

        binding.rgLearningMode.setOnCheckedChangeListener { _, id ->
            if (isUpdatingUi) return@setOnCheckedChangeListener
            prefs.learningMode = when (id) {
                R.id.rbLadder -> PrefsManager.MODE_LADDER
                R.id.rbGuided -> PrefsManager.MODE_GUIDED
                R.id.rbHint -> PrefsManager.MODE_HINT
                else -> PrefsManager.MODE_MEMORY
            }
            refreshHeatmap()
        }

        binding.switchMusicalNotes.setOnCheckedChangeListener { _, c -> if (!isUpdatingUi) prefs.musicalNotesEnabled = c }
        binding.switchGreenCall.setOnCheckedChangeListener { _, c -> if (!isUpdatingUi) prefs.greenCallFinaleEnabled = c }
        binding.switchCountdownPill.setOnCheckedChangeListener { _, c -> if (!isUpdatingUi) prefs.countdownPillEnabled = c }
        binding.switchToddlerFriendly.setOnCheckedChangeListener { _, c -> if (!isUpdatingUi) prefs.toddlerFriendlyErrors = c }
        binding.switchBedtime.setOnCheckedChangeListener { _, c -> if (!isUpdatingUi) prefs.bedtimeSleepEnabled = c }

        // System Setup
        binding.seekInterval.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                val mins = progress + 1
                binding.tvIntervalLabel.text = "Auto-Lock Every: $mins minute${if (mins == 1) "" else "s"} (strict wall-clock)"
                if (fromUser) {
                    prefs.lockIntervalMinutes = mins
                    refreshStatusTexts()
                }
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })

        binding.rgVoiceMode.setOnCheckedChangeListener { _, id ->
            if (isUpdatingUi) return@setOnCheckedChangeListener
            prefs.voiceMode = if (id == R.id.rbVoiceEnglish) PrefsManager.VOICE_ENGLISH else PrefsManager.VOICE_TELUGU_ENG_DIGITS
        }
        binding.rgWidgetMode.setOnCheckedChangeListener { _, id ->
            if (isUpdatingUi) return@setOnCheckedChangeListener
            prefs.widgetToggleMode = when (id) {
                R.id.rbWidgetCorner -> PrefsManager.WIDGET_SECRET_CORNER
                R.id.rbWidgetBiometric -> PrefsManager.WIDGET_BIOMETRIC
                else -> PrefsManager.WIDGET_DIRECT
            }
            QuickToggleWidget.updateAllWidgets(this)
            refreshWidgetHint()
        }
        binding.rgGrouping.setOnCheckedChangeListener { _, id ->
            if (isUpdatingUi) return@setOnCheckedChangeListener
            prefs.groupingMode = if (id == R.id.rbGroup55) PrefsManager.GROUP_5_5 else PrefsManager.GROUP_3_3_4
        }
        binding.switchProtectSettings.setOnCheckedChangeListener { _, c -> if (!isUpdatingUi) prefs.protectSettingsApp = c }
    }

    private fun launchPreview(skill: SkillType?) {
        val intent = Intent(this, LockScreenActivity::class.java).apply {
            putExtra(LockScreenActivity.EXTRA_IS_PREVIEW, true)
            if (skill != null) putExtra(LockScreenActivity.EXTRA_FORCE_SKILL, skill.name)
        }
        startActivity(intent)
    }

    private fun selectWallpaperTheme(theme: WallpaperTheme) {
        prefs.wallpaperThemeKey = theme.key
        prefs.customWallpaperPath = ""
        refreshThemeCards()
        Toast.makeText(this, "Theme: ${theme.label}", Toast.LENGTH_SHORT).show()
    }

    private fun refreshThemeCards() {
        val cur = WallpaperTheme.fromKey(prefs.wallpaperThemeKey)
        val map = listOf(
            WallpaperTheme.SPACE to binding.cardThemeSpace,
            WallpaperTheme.MEADOW to binding.cardThemeMeadow,
            WallpaperTheme.OCEAN to binding.cardThemeOcean,
            WallpaperTheme.SAFARI to binding.cardThemeSafari
        )
        for ((t, view) in map) {
            view.setBackgroundResource(if (t == cur) R.drawable.bg_theme_selected else R.drawable.bg_oled_chip)
        }
    }

    private fun refreshUi() {
        isUpdatingUi = true

        binding.switchMaster.isChecked = prefs.isProtectionEnabled
        refreshStatusTexts()
        refreshWidgetHint()
        refreshThemeCards()
        refreshHeatmap()

        val accOk = isAccessibilityEnabled()
        val ovOk = Settings.canDrawOverlays(this)
        val batOk = isBatteryUnrestricted()
        binding.btnPermAccessibility.text = if (accOk) "✓ 1. Accessibility Service Active" else "1. Enable Accessibility Service (Required)"
        binding.btnPermOverlay.text = if (ovOk) "✓ 2. Display Over Other Apps Allowed" else "2. Allow Display Over Other Apps (Required)"
        binding.btnPermBattery.text = if (batOk) "✓ 3. Battery Unrestricted" else "3. Disable Battery Optimization (Recommended)"

        val count = prefs.lockedPackages.size
        binding.tvLockedAppsCount.text = if (count == 0) "0 apps selected — tap Select Apps" else "$count app${if (count == 1) "" else "s"} locked"

        binding.etChildName.setText(prefs.childName)
        binding.etHomeCity.setText(prefs.homeCity)
        binding.seekPhoneWeight.progress = prefs.phoneWeightPercent / 10
        binding.tvPhoneWeightLabel.text = "Phone Number Priority: ${prefs.phoneWeightPercent}%"

        binding.swSkillCount.isChecked = prefs.skillCountEnabled
        binding.swSkillPattern.isChecked = prefs.skillPatternEnabled
        binding.swSkillTrace.isChecked = prefs.skillTraceEnabled
        binding.swSkillNameSafety.isChecked = prefs.skillNameSafetyEnabled
        binding.swSkillPhonics.isChecked = prefs.skillPhonicsEnabled
        binding.swSkillEyeRest.isChecked = prefs.skillEyeRestEnabled
        binding.swSkillShakePuppy.isChecked = prefs.skillShakePuppyEnabled
        binding.swSkillBlowCandles.isChecked = prefs.skillBlowCandlesEnabled

        binding.switchEmergencyCards.isChecked = prefs.emergencyCardsEnabled
        binding.switchRotateNumbers.isChecked = prefs.rotateFamilyNumbers
        binding.switchMusicalNotes.isChecked = prefs.musicalNotesEnabled
        binding.switchGreenCall.isChecked = prefs.greenCallFinaleEnabled
        binding.switchCountdownPill.isChecked = prefs.countdownPillEnabled
        binding.switchToddlerFriendly.isChecked = prefs.toddlerFriendlyErrors
        binding.switchBedtime.isChecked = prefs.bedtimeSleepEnabled
        binding.switchProtectSettings.isChecked = prefs.protectSettingsApp

        binding.seekInterval.progress = (prefs.lockIntervalMinutes - 1).coerceIn(0, 14)
        binding.tvIntervalLabel.text = "Auto-Lock Every: ${prefs.lockIntervalMinutes} minute${if (prefs.lockIntervalMinutes == 1) "" else "s"} (strict wall-clock)"

        when (prefs.learningMode) {
            PrefsManager.MODE_LADDER -> binding.rbLadder.isChecked = true
            PrefsManager.MODE_GUIDED -> binding.rbGuided.isChecked = true
            PrefsManager.MODE_HINT -> binding.rbHint.isChecked = true
            else -> binding.rbMemory.isChecked = true
        }
        if (prefs.voiceMode == PrefsManager.VOICE_ENGLISH) binding.rbVoiceEnglish.isChecked = true
        else binding.rbVoiceBilingual.isChecked = true

        when (prefs.widgetToggleMode) {
            PrefsManager.WIDGET_SECRET_CORNER -> binding.rbWidgetCorner.isChecked = true
            PrefsManager.WIDGET_BIOMETRIC -> binding.rbWidgetBiometric.isChecked = true
            else -> binding.rbWidgetDirect.isChecked = true
        }
        if (prefs.groupingMode == PrefsManager.GROUP_5_5) binding.rbGroup55.isChecked = true
        else binding.rbGroup334.isChecked = true

        binding.tvProgressSummary.text = prefs.getProgressSummary()
        renderPhoneCards()

        isUpdatingUi = false
    }

    private fun refreshStatusTexts() {
        val enabled = prefs.isProtectionEnabled
        binding.tvMasterStatus.text = if (enabled) "Child Lock: ON" else "Child Lock: OFF"
        binding.tvMasterHint.text = "Locks selected apps every ${prefs.lockIntervalMinutes} min · Zero audio leak"
        binding.tvTopStatusBadge.text = if (enabled) "ON" else "OFF"
        binding.tvTopStatusBadge.setTextColor(
            ContextCompat.getColor(this, if (enabled) R.color.widget_dot_on else R.color.oled_text_secondary)
        )
    }

    private fun refreshWidgetHint() {
        binding.tvWidgetDesc.text = when (prefs.widgetToggleMode) {
            PrefsManager.WIDGET_SECRET_CORNER -> "Main body dead · 1 tap on top-right corner dot toggles"
            PrefsManager.WIDGET_BIOMETRIC -> "Fingerprint 1-Tap: instant biometric toggle"
            else -> "Stealth 1-Tap: tap anywhere on subtle home badge"
        }
    }

    private fun refreshHeatmap() {
        binding.heatmapContainer.removeAllViews()
        val primary = prefs.getFamilyCards().firstOrNull()?.number ?: "9876543210"
        val levels = prefs.getDigitMasteryLevels()
        val blanks = LearningEngine.blankDigitsForLadder(prefs.ladderCleanWins, primary.length)
        binding.tvLadderStatus.text = "Auto-Ladder: $blanks blank digits · Clean wins: ${prefs.ladderCleanWins}"

        for (i in primary.indices) {
            val lvl = levels.getOrElse(i) { 0 }
            val colorRes = when (lvl) {
                3 -> R.color.success_green
                2 -> R.color.warn_yellow
                1 -> R.color.error_red
                else -> R.color.oled_text_secondary
            }
            val dot = TextView(this).apply {
                text = "${primary[i]}\n●"
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setTextColor(ContextCompat.getColor(this@MainActivity, colorRes))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            binding.heatmapContainer.addView(dot)
        }
    }

    private fun renderPhoneCards() {
        binding.phoneCardsContainer.removeAllViews()
        for (card in prefs.getFamilyCards()) {
            val row = LayoutInflater.from(this).inflate(R.layout.item_phone_card, binding.phoneCardsContainer, false)
            val iv = row.findViewById<ImageView>(R.id.ivRowAvatar)
            ImageUtils.loadCardAvatar(iv, card)
            row.findViewById<TextView>(R.id.tvRowName).text = card.displayTitle()
            val hasClip = card.customPromptAudioPath.isNotBlank() && File(card.customPromptAudioPath).exists()
            val formatted = LearningEngine.formatNumber(card.number, prefs.groupingMode == PrefsManager.GROUP_5_5)
            row.findViewById<TextView>(R.id.tvRowNumber).text = if (hasClip) "$formatted · 🎙️ Voice Saved" else formatted

            row.findViewById<TextView>(R.id.btnRowPhoto).setOnClickListener {
                pendingPhotoCardId = card.id
                pickCardPhotoLauncher.launch("image/*")
            }
            row.findViewById<TextView>(R.id.btnRowVoice).setOnClickListener {
                if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                    showVoiceRecorderDialog(card.id)
                } else {
                    pendingVoiceCardId = card.id
                    requestMicPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            }
            row.findViewById<TextView>(R.id.btnRowEdit).setOnClickListener {
                showPhoneEditorDialog(card)
            }
            binding.phoneCardsContainer.addView(row)
        }
    }

    private fun showVoiceRecorderDialog(cardId: String) {
        val dir = File(filesDir, "custom_media").apply { mkdirs() }
        val outFile = File(dir, "voice_$cardId.m4a")
        var isRecording = false

        val dlg = AlertDialog.Builder(this)
            .setTitle("Record 5-Sec Telugu Prompt")
            .setMessage("Example: 'బాబూ, నాన్న నంబర్ కొట్టు!'\nTap Start, speak clearly, then Stop.")
            .setPositiveButton("Start Recording", null)
            .setNeutralButton("Clear Clip") { _, _ ->
                outFile.delete()
                val updated = prefs.getFamilyCards().map { if (it.id == cardId) it.copy(customPromptAudioPath = "") else it }
                prefs.saveFamilyCards(updated)
                renderPhoneCards()
            }
            .setNegativeButton("Close") { _, _ -> stopRecorderSafe() }
            .create()

        dlg.setOnShowListener {
            val btn = dlg.getButton(AlertDialog.BUTTON_POSITIVE)
            btn.setOnClickListener {
                if (!isRecording) {
                    try {
                        stopRecorderSafe()
                        val rec = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            MediaRecorder(this)
                        } else {
                            @Suppress("DEPRECATION")
                            MediaRecorder()
                        }
                        rec.setAudioSource(MediaRecorder.AudioSource.MIC)
                        rec.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                        rec.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                        rec.setOutputFile(outFile.absolutePath)
                        rec.prepare()
                        rec.start()
                        activeRecorder = rec
                        isRecording = true
                        btn.text = "Stop & Save"
                        handler.postDelayed({
                            if (isRecording && dlg.isShowing) {
                                stopRecorderSafe()
                                isRecording = false
                                saveRecordedClip(cardId, outFile.absolutePath)
                                dlg.dismiss()
                            }
                        }, 5500L)
                    } catch (_: Exception) {
                        Toast.makeText(this, "Could not start recording", Toast.LENGTH_SHORT).show()
                    }
                } else {
                    stopRecorderSafe()
                    isRecording = false
                    saveRecordedClip(cardId, outFile.absolutePath)
                    dlg.dismiss()
                }
            }
        }
        dlg.show()
    }

    private fun saveRecordedClip(cardId: String, path: String) {
        val updated = prefs.getFamilyCards().map { if (it.id == cardId) it.copy(customPromptAudioPath = path) else it }
        prefs.saveFamilyCards(updated)
        renderPhoneCards()
        Toast.makeText(this, "Parent voice saved!", Toast.LENGTH_SHORT).show()
    }

    private fun stopRecorderSafe() {
        try {
            activeRecorder?.stop()
            activeRecorder?.release()
        } catch (_: Exception) {
        }
        activeRecorder = null
    }

    private fun showPhoneEditorDialog(existing: PhoneCard?) {
        val view = LayoutInflater.from(this).inflate(R.layout.dialog_edit_phone, null)
        val etAvatarKey = view.findViewById<EditText>(R.id.etAvatarKey)
        val etNameTe = view.findViewById<EditText>(R.id.etNameTe)
        val etNameEn = view.findViewById<EditText>(R.id.etNameEn)
        val etPhone = view.findViewById<EditText>(R.id.etPhoneNumber)

        if (existing != null) {
            etAvatarKey.setText(existing.avatarKey)
            etNameTe.setText(existing.labelTe)
            etNameEn.setText(existing.labelEn)
            etPhone.setText(existing.number)
        } else {
            etAvatarKey.setText("mom")
        }

        val builder = AlertDialog.Builder(this)
            .setTitle(if (existing == null) "Add Phone Number" else "Edit Phone Number")
            .setView(view)
            .setPositiveButton("Save") { _, _ ->
                val digits = etPhone.text.toString().filter { it.isDigit() }
                if (digits.length != 10) {
                    Toast.makeText(this, "Please enter a valid 10-digit number", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                val avatarKey = etAvatarKey.text.toString().trim().ifBlank { "dad" }
                val te = etNameTe.text.toString().trim().ifBlank { "నాన్న" }
                val en = etNameEn.text.toString().trim().ifBlank { "Dad" }

                val list = prefs.getFamilyCards()
                val updated = PhoneCard(
                    id = existing?.id ?: UUID.randomUUID().toString(),
                    avatarKey = avatarKey,
                    labelTe = te,
                    labelEn = en,
                    number = digits,
                    meaningTe = "$te ఫోన్ నంబర్ కొట్టు!",
                    meaningEn = "Type $en's phone number!",
                    customPhotoPath = existing?.customPhotoPath ?: "",
                    customPromptAudioPath = existing?.customPromptAudioPath ?: ""
                )
                if (existing != null) {
                    val idx = list.indexOfFirst { it.id == existing.id }
                    if (idx >= 0) list[idx] = updated else list.add(updated)
                } else list.add(updated)
                prefs.saveFamilyCards(list)
                renderPhoneCards()
                refreshHeatmap()
            }
            .setNegativeButton("Cancel", null)

        if (existing != null && prefs.getFamilyCards().size > 1) {
            builder.setNeutralButton("Delete") { _, _ ->
                prefs.saveFamilyCards(prefs.getFamilyCards().filter { it.id != existing.id })
                renderPhoneCards()
                refreshHeatmap()
            }
        }
        builder.show()
    }

    private fun isAccessibilityEnabled(): Boolean {
        val enabledServices = Settings.Secure.getString(
            contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        return enabledServices.contains(packageName) &&
            enabledServices.contains(AppBlockerService::class.java.simpleName)
    }

    private fun isBatteryUnrestricted(): Boolean {
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return true
        return pm.isIgnoringBatteryOptimizations(packageName)
    }

    override fun onDestroy() {
        stopRecorderSafe()
        handler.removeCallbacksAndMessages(null)
        voice.shutdown()
        super.onDestroy()
    }
}
