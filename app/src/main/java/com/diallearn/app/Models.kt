package com.diallearn.app

enum class SkillType {
    PHONE_NUMBER,
    COUNT_MATH,
    PATTERN,
    TRACING,
    NAME_SAFETY,
    PHONICS,
    EYE_REST,
    SHAKE_PUPPY,
    BLOW_CANDLES,
    BEDTIME_SLEEP
}

enum class WallpaperTheme(val key: String, val label: String, val mascotEmoji: String) {
    SPACE("space", "Space Stars", "🚀"),
    MEADOW("meadow", "Meadow Clouds", "🚂"),
    OCEAN("ocean", "Ocean Bubbles", "🐬"),
    SAFARI("safari", "Safari Fireflies", "🦁");

    companion object {
        fun fromKey(k: String?): WallpaperTheme =
            entries.firstOrNull { it.key == k } ?: SPACE
    }
}

data class PhoneCard(
    val id: String,
    val avatarKey: String, // "dad", "mom", "grandpa", "police", "ambulance", "fire"
    val labelTe: String,
    val labelEn: String,
    val number: String,
    val meaningTe: String,
    val meaningEn: String,
    val customPhotoPath: String = "",
    val customPromptAudioPath: String = "",
    val isEmergency: Boolean = false
) {
    fun displayTitle(): String {
        return if (labelTe.isNotBlank() && labelEn.isNotBlank()) {
            "$labelTe ($labelEn)"
        } else {
            labelTe.ifBlank { labelEn }
        }
    }
}

data class CountMathChallenge(
    val isAddition: Boolean,
    val a: Int,
    val b: Int,
    val answer: Int,
    val itemEmoji: String,
    val promptTe: String,
    val promptEn: String,
    val choices: List<Int>
)

data class PatternChallenge(
    val sequence: List<String>,
    val answer: String,
    val choices: List<String>,
    val promptTe: String,
    val promptEn: String
)

data class ChoiceQuizChallenge(
    val titleTe: String,
    val titleEn: String,
    val spokenTe: String,
    val spokenEn: String,
    val correctChoice: String,
    val choices: List<String>,
    val isEnglishSpoken: Boolean = false
)

data class TracingChallenge(
    val symbol: String,
    val spokenNameEn: String,
    val promptTe: String,
    val promptEn: String
)
