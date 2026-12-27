package com.diallearn.app

import android.content.Context
import android.os.SystemClock
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

class PrefsManager(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences("diallearn_v3_prefs", Context.MODE_PRIVATE)

    companion object {
        const val MODE_LADDER = 0
        const val MODE_GUIDED = 1
        const val MODE_HINT = 2
        const val MODE_MEMORY = 3

        const val VOICE_TELUGU_ENG_DIGITS = 1
        const val VOICE_ENGLISH = 2

        const val GROUP_5_5 = 0
        const val GROUP_3_3_4 = 1

        const val WIDGET_SECRET_CORNER = 0
        const val WIDGET_BIOMETRIC = 1
        const val WIDGET_DIRECT = 2

        val EMERGENCY_CARDS = listOf(
            PhoneCard(
                id = "em_police",
                avatarKey = "police",
                labelTe = "పోలీస్",
                labelEn = "Police",
                number = "100",
                meaningTe = "పోలీస్ సహాయం కోసం నంబర్ కొట్టు!",
                meaningEn = "Dial 100 for Police help!",
                isEmergency = true
            ),
            PhoneCard(
                id = "em_ambulance",
                avatarKey = "ambulance",
                labelTe = "ఆంబులెన్స్",
                labelEn = "Ambulance",
                number = "108",
                meaningTe = "ఎవరికైనా దెబ్బ తగిలితే ఆంబులెన్స్ నంబర్ కొట్టు!",
                meaningEn = "Someone is hurt! Dial 108 for Ambulance!",
                isEmergency = true
            ),
            PhoneCard(
                id = "em_fire",
                avatarKey = "fire",
                labelTe = "ఫైర్ ఇంజిన్",
                labelEn = "Fire Engine",
                number = "101",
                meaningTe = "మంటలు వస్తే ఫైర్ ఇంజిన్ నంబర్ కొట్టు!",
                meaningEn = "See fire? Dial 101 for Fire Engine!",
                isEmergency = true
            )
        )
    }

    var isProtectionEnabled: Boolean
        get() = prefs.getBoolean("protection_enabled", false)
        set(value) {
            prefs.edit().putBoolean("protection_enabled", value).apply()
            if (!value) unlockExpiryElapsedMs = 0L
        }

    var lockIntervalMinutes: Int
        get() = prefs.getInt("lock_interval_min", 2).coerceIn(1, 15)
        set(value) = prefs.edit().putInt("lock_interval_min", value.coerceIn(1, 15)).apply()

    var learningMode: Int
        get() = prefs.getInt("learning_mode", MODE_LADDER)
        set(value) = prefs.edit().putInt("learning_mode", value).apply()

    var voiceMode: Int
        get() = prefs.getInt("voice_mode", VOICE_TELUGU_ENG_DIGITS)
        set(value) = prefs.edit().putInt("voice_mode", value).apply()

    var groupingMode: Int
        get() = prefs.getInt("grouping_mode", GROUP_5_5)
        set(value) = prefs.edit().putInt("grouping_mode", value).apply()

    var widgetToggleMode: Int
        get() = prefs.getInt("widget_toggle_mode", WIDGET_SECRET_CORNER)
        set(value) = prefs.edit().putInt("widget_toggle_mode", value).apply()

    var toddlerFriendlyErrors: Boolean
        get() = prefs.getBoolean("toddler_friendly_errors", true)
        set(value) = prefs.edit().putBoolean("toddler_friendly_errors", value).apply()

    var protectSettingsApp: Boolean
        get() = prefs.getBoolean("protect_settings_app", true)
        set(value) = prefs.edit().putBoolean("protect_settings_app", value).apply()

    var emergencyCardsEnabled: Boolean
        get() = prefs.getBoolean("emergency_cards_enabled", true)
        set(value) = prefs.edit().putBoolean("emergency_cards_enabled", value).apply()

    var rotateFamilyNumbers: Boolean
        get() = prefs.getBoolean("rotate_family_numbers", false)
        set(value) = prefs.edit().putBoolean("rotate_family_numbers", value).apply()

    var musicalNotesEnabled: Boolean
        get() = prefs.getBoolean("musical_notes_enabled", true)
        set(value) = prefs.edit().putBoolean("musical_notes_enabled", value).apply()

    var greenCallFinaleEnabled: Boolean
        get() = prefs.getBoolean("green_call_finale", true)
        set(value) = prefs.edit().putBoolean("green_call_finale", value).apply()

    var countdownPillEnabled: Boolean
        get() = prefs.getBoolean("countdown_pill_enabled", true)
        set(value) = prefs.edit().putBoolean("countdown_pill_enabled", value).apply()

    var bedtimeSleepEnabled: Boolean
        get() = prefs.getBoolean("bedtime_sleep_enabled", false)
        set(value) = prefs.edit().putBoolean("bedtime_sleep_enabled", value).apply()

    var wallpaperThemeKey: String
        get() = prefs.getString("wallpaper_theme", WallpaperTheme.SPACE.key) ?: WallpaperTheme.SPACE.key
        set(value) = prefs.edit().putString("wallpaper_theme", value).apply()

    var customWallpaperPath: String
        get() = prefs.getString("custom_wallpaper_path", "") ?: ""
        set(value) = prefs.edit().putString("custom_wallpaper_path", value).apply()

    var childName: String
        get() = prefs.getString("child_name", "BABU") ?: "BABU"
        set(value) = prefs.edit().putString("child_name", value.trim()).apply()

    var homeCity: String
        get() = prefs.getString("home_city", "Gudivada") ?: "Gudivada"
        set(value) = prefs.edit().putString("home_city", value.trim()).apply()

    var phoneWeightPercent: Int
        get() = prefs.getInt("phone_weight_pct", 60).coerceIn(0, 100)
        set(value) = prefs.edit().putInt("phone_weight_pct", value.coerceIn(0, 100)).apply()

    var skillCountEnabled: Boolean
        get() = prefs.getBoolean("skill_count", true)
        set(v) = prefs.edit().putBoolean("skill_count", v).apply()

    var skillPatternEnabled: Boolean
        get() = prefs.getBoolean("skill_pattern", true)
        set(v) = prefs.edit().putBoolean("skill_pattern", v).apply()

    var skillTraceEnabled: Boolean
        get() = prefs.getBoolean("skill_trace", true)
        set(v) = prefs.edit().putBoolean("skill_trace", v).apply()

    var skillNameSafetyEnabled: Boolean
        get() = prefs.getBoolean("skill_name_safety", true)
        set(v) = prefs.edit().putBoolean("skill_name_safety", v).apply()

    var skillPhonicsEnabled: Boolean
        get() = prefs.getBoolean("skill_phonics", true)
        set(v) = prefs.edit().putBoolean("skill_phonics", v).apply()

    var skillEyeRestEnabled: Boolean
        get() = prefs.getBoolean("skill_eye_rest", true)
        set(v) = prefs.edit().putBoolean("skill_eye_rest", v).apply()

    var skillShakePuppyEnabled: Boolean
        get() = prefs.getBoolean("skill_shake_puppy", true)
        set(v) = prefs.edit().putBoolean("skill_shake_puppy", v).apply()

    var skillBlowCandlesEnabled: Boolean
        get() = prefs.getBoolean("skill_blow_candles", true)
        set(v) = prefs.edit().putBoolean("skill_blow_candles", v).apply()

    var hasCompletedFirstSetup: Boolean
        get() = prefs.getBoolean("first_setup_done", false)
        set(value) = prefs.edit().putBoolean("first_setup_done", value).apply()

    var lockedPackages: Set<String>
        get() = prefs.getStringSet("locked_packages", emptySet())?.toSet() ?: emptySet()
        set(value) = prefs.edit().putStringSet("locked_packages", value).apply()

    var unlockExpiryElapsedMs: Long
        get() = prefs.getLong("unlock_expiry_elapsed_ms", 0L)
        set(value) = prefs.edit().putLong("unlock_expiry_elapsed_ms", value).apply()

    var lastBlockedPackage: String
        get() = prefs.getString("last_blocked_pkg", "") ?: ""
        set(value) = prefs.edit().putString("last_blocked_pkg", value).apply()

    var ladderCleanWins: Int
        get() = prefs.getInt("ladder_clean_wins", 0)
        set(value) = prefs.edit().putInt("ladder_clean_wins", value.coerceAtLeast(0)).apply()

    fun isCurrentlyUnlocked(): Boolean {
        val expiry = unlockExpiryElapsedMs
        return expiry > 0L && SystemClock.elapsedRealtime() < expiry
    }

    fun remainingUnlockSeconds(): Long {
        val expiry = unlockExpiryElapsedMs
        if (expiry <= 0L) return 0L
        val diff = expiry - SystemClock.elapsedRealtime()
        return if (diff > 0L) (diff + 999L) / 1000L else 0L
    }

    fun startUnlockWindow() {
        val durationMs = lockIntervalMinutes * 60_000L
        unlockExpiryElapsedMs = SystemClock.elapsedRealtime() + durationMs
    }

    fun forceRelockNow() {
        unlockExpiryElapsedMs = 0L
    }

    fun getEnabledExtraSkills(): List<SkillType> {
        val list = mutableListOf<SkillType>()
        if (skillCountEnabled) list.add(SkillType.COUNT_MATH)
        if (skillPatternEnabled) list.add(SkillType.PATTERN)
        if (skillTraceEnabled) list.add(SkillType.TRACING)
        if (skillNameSafetyEnabled) list.add(SkillType.NAME_SAFETY)
        if (skillPhonicsEnabled) list.add(SkillType.PHONICS)
        if (skillEyeRestEnabled) list.add(SkillType.EYE_REST)
        if (skillShakePuppyEnabled) list.add(SkillType.SHAKE_PUPPY)
        if (skillBlowCandlesEnabled) list.add(SkillType.BLOW_CANDLES)
        return list
    }

    fun pickNextSkillForLock(): SkillType {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        if (LearningEngine.isBedtimeOrCapReached(bedtimeSleepEnabled, hour, getTodayUnlocks())) {
            return SkillType.BEDTIME_SLEEP
        }
        val rot = prefs.getInt("skill_rot_counter", 0)
        prefs.edit().putInt("skill_rot_counter", rot + 1).apply()
        val roll = kotlin.random.Random.nextInt(0, 100)
        return LearningEngine.pickNextSkill(phoneWeightPercent, getEnabledExtraSkills(), roll, rot)
    }

    fun getFamilyCards(): MutableList<PhoneCard> {
        val raw = prefs.getString("family_cards_json", null)
        if (raw.isNullOrBlank()) {
            val defaults = mutableListOf(
                PhoneCard(
                    id = UUID.randomUUID().toString(),
                    avatarKey = "dad",
                    labelTe = "నాన్న",
                    labelEn = "Dad",
                    number = "9876543210",
                    meaningTe = "నాన్న ఫోన్ నంబర్ కొట్టు!",
                    meaningEn = "Type Dad's phone number!"
                )
            )
            saveFamilyCards(defaults)
            return defaults
        }
        val list = mutableListOf<PhoneCard>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                list.add(
                    PhoneCard(
                        id = o.optString("id", UUID.randomUUID().toString()),
                        avatarKey = o.optString("avatarKey", "dad"),
                        labelTe = o.optString("labelTe", "నాన్న"),
                        labelEn = o.optString("labelEn", "Dad"),
                        number = o.optString("number", "9876543210"),
                        meaningTe = o.optString("meaningTe", ""),
                        meaningEn = o.optString("meaningEn", ""),
                        customPhotoPath = o.optString("customPhotoPath", ""),
                        customPromptAudioPath = o.optString("customPromptAudioPath", ""),
                        isEmergency = false
                    )
                )
            }
        } catch (_: Exception) {
        }
        if (list.isEmpty()) {
            list.add(
                PhoneCard(
                    id = UUID.randomUUID().toString(),
                    avatarKey = "dad",
                    labelTe = "నాన్న",
                    labelEn = "Dad",
                    number = "9876543210",
                    meaningTe = "నాన్న ఫోన్ నంబర్ కొట్టు!",
                    meaningEn = "Type Dad's phone number!"
                )
            )
        }
        return list
    }

    fun saveFamilyCards(cards: List<PhoneCard>) {
        val arr = JSONArray()
        for (c in cards) {
            arr.put(JSONObject().apply {
                put("id", c.id)
                put("avatarKey", c.avatarKey)
                put("labelTe", c.labelTe)
                put("labelEn", c.labelEn)
                put("number", c.number)
                put("meaningTe", c.meaningTe)
                put("meaningEn", c.meaningEn)
                put("customPhotoPath", c.customPhotoPath)
                put("customPromptAudioPath", c.customPromptAudioPath)
            })
        }
        prefs.edit().putString("family_cards_json", arr.toString()).apply()
    }

    fun pickNextPhoneCard(): PhoneCard {
        val counter = prefs.getInt("card_pick_counter", 0)
        prefs.edit().putInt("card_pick_counter", counter + 1).apply()

        if (emergencyCardsEnabled && counter > 0 && counter % 4 == 3) {
            return EMERGENCY_CARDS[(counter / 4) % EMERGENCY_CARDS.size]
        }
        val family = getFamilyCards()
        if (!rotateFamilyNumbers || family.size == 1) return family.first()
        val idx = prefs.getInt("family_rotate_idx", 0) % family.size
        prefs.edit().putInt("family_rotate_idx", idx + 1).apply()
        return family[idx]
    }

    fun recordDigitOutcome(index: Int, correct: Boolean) {
        if (index !in 0..9) return
        val key = if (correct) "dm_hit_$index" else "dm_miss_$index"
        prefs.edit().putInt(key, prefs.getInt(key, 0) + 1).apply()
    }

    fun getDigitMasteryLevels(): List<Int> {
        return (0..9).map { idx ->
            val hits = prefs.getInt("dm_hit_$idx", 0)
            val misses = prefs.getInt("dm_miss_$idx", 0)
            LearningEngine.classifyDigitMastery(hits, misses)
        }
    }

    fun getTodayUnlocks(): Int {
        val todayKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        return if (prefs.getString("stat_date", "") == todayKey) prefs.getInt("stat_today", 0) else 0
    }

    fun recordUnlockSuccess(usedHint: Boolean, wasPhoneCard: Boolean) {
        val todayKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val savedDate = prefs.getString("stat_date", "")
        val todayCount = if (savedDate == todayKey) prefs.getInt("stat_today", 0) + 1 else 1
        val totalCount = prefs.getInt("stat_total", 0) + 1
        val streak = if (usedHint) 0 else prefs.getInt("stat_streak", 0) + 1

        if (wasPhoneCard && !usedHint && learningMode == MODE_LADDER) {
            ladderCleanWins += 1
        }

        prefs.edit()
            .putString("stat_date", todayKey)
            .putInt("stat_today", todayCount)
            .putInt("stat_total", totalCount)
            .putInt("stat_streak", streak)
            .apply()
    }

    fun getProgressSummary(): String {
        val today = getTodayUnlocks()
        val total = prefs.getInt("stat_total", 0)
        val streak = prefs.getInt("stat_streak", 0)
        return "Today: $today unlocks · Total: $total · No-Hint Streak: $streak"
    }
}
