package com.diallearn.app

import kotlin.random.Random

/**
 * Pure Kotlin educational engine:
 * - Auto-Ladder backward chaining progression (2 -> 3 -> 5 -> 7 -> 10 blanks)
 * - 10-digit mastery heatmap scoring
 * - Weighted Skill Mixer routing & bedtime cap checks
 * - Interactive generators for Count/Math, Patterns, Phonics, Safety, and Tracing
 */
object LearningEngine {

    val LADDER_STEPS = listOf(2, 3, 5, 7, 10)

    /**
     * Given the child's current clean-unlock streak count in Auto-Ladder mode,
     * returns how many trailing digits of a 10-digit number should be blank.
     * Advances 1 step every 3 clean unlocks (0..2 -> 2 blanks, 3..5 -> 3, etc.).
     */
    fun blankDigitsForLadder(ladderWins: Int, totalLength: Int = 10): Int {
        if (totalLength <= 4) return totalLength
        val stepIdx = (ladderWins / 3).coerceIn(0, LADDER_STEPS.lastIndex)
        return LADDER_STEPS[stepIdx].coerceAtMost(totalLength)
    }

    /**
     * Returns the pre-filled prefix for Auto-Ladder mode (empty string for non-ladder modes).
     */
    fun prefilledPrefix(number: String, isAutoLadder: Boolean, ladderWins: Int): String {
        if (!isAutoLadder || number.length <= 4) return ""
        val blanks = blankDigitsForLadder(ladderWins, number.length)
        val prefillLen = (number.length - blanks).coerceAtLeast(0)
        return number.substring(0, prefillLen)
    }

    /**
     * Formats a 10-digit number in Indian 5-5 or 3-3-4 grouping.
     */
    fun formatNumber(num: String, group55: Boolean): String {
        if (num.length != 10) return num
        return if (group55) {
            "${num.substring(0, 5)} - ${num.substring(5)}"
        } else {
            "${num.substring(0, 3)} - ${num.substring(3, 6)} - ${num.substring(6)}"
        }
    }

    /**
     * Classifies a digit slot's mastery level:
     * 0 = Untested, 1 = Needs Practice (red), 2 = Learning (yellow), 3 = Mastered (green)
     */
    fun classifyDigitMastery(hits: Int, misses: Int): Int {
        val total = hits + misses
        if (total == 0) return 0
        val ratio = hits.toDouble() / total.toDouble()
        return when {
            hits >= 3 && ratio >= 0.85 -> 3
            ratio >= 0.55 -> 2
            else -> 1
        }
    }

    /**
     * Checks whether Sleepy Moon bedtime mode should activate.
     */
    fun isBedtimeOrCapReached(
        bedtimeEnabled: Boolean,
        currentHour24: Int,
        todayUnlocks: Int,
        bedtimeStartHour: Int = 21,
        bedtimeEndHour: Int = 6,
        dailyCap: Int = 20
    ): Boolean {
        if (!bedtimeEnabled) return false
        val isNight = currentHour24 >= bedtimeStartHour || currentHour24 < bedtimeEndHour
        return isNight || todayUnlocks >= dailyCap
    }

    /**
     * Weighted Skill Mixer: picks PHONE_NUMBER with probability [phoneWeightPercent],
     * otherwise rotates/picks cleanly across [enabledExtras].
     */
    fun pickNextSkill(
        phoneWeightPercent: Int,
        enabledExtras: List<SkillType>,
        rollPercent0To99: Int,
        rotationCounter: Int
    ): SkillType {
        if (enabledExtras.isEmpty() || phoneWeightPercent >= 100) {
            return SkillType.PHONE_NUMBER
        }
        val clampedWeight = phoneWeightPercent.coerceIn(0, 100)
        if (rollPercent0To99 < clampedWeight) {
            return SkillType.PHONE_NUMBER
        }
        val idx = (rotationCounter.coerceAtLeast(0)) % enabledExtras.size
        return enabledExtras[idx]
    }

    fun generateCountOrMath(rng: Random = Random.Default): CountMathChallenge {
        val isAddition = rng.nextBoolean()
        return if (!isAddition) {
            val count = rng.nextInt(3, 9) // 3..8 mangoes/stars
            val item = listOf("🥭", "🎈", "⭐", "🍎").random(rng)
            val choices = buildIntChoices(count, 2, 9, rng)
            CountMathChallenge(
                isAddition = false,
                a = count,
                b = 0,
                answer = count,
                itemEmoji = item,
                promptTe = "ఒక్కోటి నొక్కి లెక్కపెట్టు!",
                promptEn = "Tap each one and count!",
                choices = choices
            )
        } else {
            val a = rng.nextInt(1, 5) // 1..4
            val b = rng.nextInt(1, 4) // 1..3
            val ans = a + b
            val choices = buildIntChoices(ans, 2, 9, rng)
            CountMathChallenge(
                isAddition = true,
                a = a,
                b = b,
                answer = ans,
                itemEmoji = "🍪",
                promptTe = "కుక్కపిల్లకి $a + $b బిస్కెట్లు ఎన్ని?",
                promptEn = "Puppy has $a + $b biscuits. How many?",
                choices = choices
            )
        }
    }

    private fun buildIntChoices(answer: Int, minVal: Int, maxVal: Int, rng: Random): List<Int> {
        val set = mutableSetOf(answer)
        var guard = 0
        while (set.size < 3 && guard < 40) {
            set.add(rng.nextInt(minVal, maxVal + 1))
            guard++
        }
        return set.shuffled(rng)
    }

    fun generatePattern(rng: Random = Random.Default): PatternChallenge {
        val pairs = listOf(
            Triple("🚂", "🚗", "🚌"),
            Triple("🍎", "🍌", "🍇"),
            Triple("🐶", "🐱", "🐸"),
            Triple("⭐", "🌙", "☀️"),
            Triple("🔴", "🔵", "🟢")
        )
        val (a, b, decoy) = pairs.random(rng)
        val abab = rng.nextBoolean()
        val seq = if (abab) listOf(a, b, a, b) else listOf(a, a, b, a, a)
        val ans = if (abab) a else b
        val choices = listOf(a, b, decoy).distinct().shuffled(rng)
        return PatternChallenge(
            sequence = seq,
            answer = ans,
            choices = choices,
            promptTe = "తర్వాత ఏది వస్తుంది?",
            promptEn = "What comes next?"
        )
    }

    fun generatePhonicsOrOpposites(rng: Random = Random.Default): ChoiceQuizChallenge {
        val bank = listOf(
            ChoiceQuizChallenge("🔤 B - Ball", "B for Ball", "బి అంటే ఏంటి?", "Which one starts with B, Buh?", "⚽ Ball", listOf("⚽ Ball", "🐱 Cat", "☀️ Sun"), isEnglishSpoken = true),
            ChoiceQuizChallenge("🔤 A - Apple", "A for Apple", "ఏ అంటే ఏంటి?", "Which one starts with A, Ah?", "🍎 Apple", listOf("🍎 Apple", "🐶 Dog", "🚗 Car"), isEnglishSpoken = true),
            ChoiceQuizChallenge("🔤 C - Cat", "C for Cat", "సి అంటే ఏంటి?", "Which one starts with C, Kuh?", "🐱 Cat", listOf("🐱 Cat", "🍌 Banana", "🐟 Fish"), isEnglishSpoken = true),
            ChoiceQuizChallenge("🔤 S - Sun", "S for Sun", "ఎస్ అంటే ఏంటి?", "Which one starts with S, Sss?", "☀️ Sun", listOf("☀️ Sun", "🐘 Elephant", "🦁 Lion"), isEnglishSpoken = true),
            ChoiceQuizChallenge("🐘 పెద్దది ఏది?", "Which is Bigger?", "వీటిలో పెద్ద జంతువు ఏది?", "Which animal is bigger?", "🐘 Elephant", listOf("🐘 Elephant", "🐭 Mouse", "🐜 Ant"), isEnglishSpoken = false),
            ChoiceQuizChallenge("🔥 వేడిగా ఉండేది ఏది?", "Which is Hot?", "వీటిలో వేడిగా ఉండేది ఏది?", "Which one is hot?", "☀️ Sun", listOf("☀️ Sun", "🍦 Ice Cream", "❄️ Snow"), isEnglishSpoken = false)
        )
        val q = bank.random(rng)
        return q.copy(choices = q.choices.shuffled(rng))
    }

    fun generateSafetyOrCity(homeCity: String, rng: Random = Random.Default): ChoiceQuizChallenge {
        val city = homeCity.trim().ifBlank { "Gudivada" }
        val bank = mutableListOf(
            ChoiceQuizChallenge(
                titleTe = "🚦 ట్రాఫిక్ సిగ్నల్",
                titleEn = "Traffic Signal",
                spokenTe = "రోడ్డు మీద ఆగాలంటే ఏ లైట్ చూడాలి?",
                spokenEn = "Which traffic light means STOP?",
                correctChoice = "🔴 Red (Stop)",
                choices = listOf("🔴 Red (Stop)", "🟢 Green (Go)", "🔵 Blue")
            ),
            ChoiceQuizChallenge(
                titleTe = "🔥 జాగ్రత్త!",
                titleEn = "Stay Safe!",
                spokenTe = "వీటిలో దేనిని ముట్టుకోకూడదు?",
                spokenEn = "Which one is hot and unsafe to touch?",
                correctChoice = "🔥 Fire",
                choices = listOf("🔥 Fire", "🧸 Teddy", "⚽ Ball")
            ),
            ChoiceQuizChallenge(
                titleTe = "🏠 మన ఊరు",
                titleEn = "Where Do I Live?",
                spokenTe = "మన ఊరు పేరు ఏంటి?",
                spokenEn = "What is the name of our city?",
                correctChoice = "🏠 $city",
                choices = listOf("🏠 $city", "🌙 Moon", "🦖 Jungle")
            )
        )
        val q = bank.random(rng)
        return q.copy(choices = q.choices.shuffled(rng))
    }

    fun generateTracingTarget(rng: Random = Random.Default): TracingChallenge {
        val items = listOf(
            TracingChallenge("A", "A", "వేలితో A గీయు!", "Trace the letter A!"),
            TracingChallenge("B", "B", "వేలితో B గీయు!", "Trace the letter B!"),
            TracingChallenge("C", "C", "వేలితో C గీయు!", "Trace the letter C!"),
            TracingChallenge("O", "Circle", "వేలితో వృత్తం గీయు!", "Trace the circle!"),
            TracingChallenge("1", "One", "వేలితో One గీయు!", "Trace the number One!"),
            TracingChallenge("2", "Two", "వేలితో Two గీయు!", "Trace the number Two!"),
            TracingChallenge("3", "Three", "వేలితో Three గీయు!", "Trace the number Three!"),
            TracingChallenge("5", "Five", "వేలితో Five గీయు!", "Trace the number Five!"),
            TracingChallenge("8", "Eight", "వేలితో Eight గీయు!", "Trace the number Eight!"),
            TracingChallenge("△", "Triangle", "వేలితో త్రిభుజం గీయు!", "Trace the triangle!")
        )
        return items.random(rng)
    }

    fun buildShuffledNameLetters(childName: String, rng: Random = Random.Default): Pair<String, List<Char>> {
        val clean = childName.uppercase().filter { it in 'A'..'Z' }.take(8).ifBlank { "BABU" }
        val extras = ('A'..'Z').filter { it !in clean }.shuffled(rng).take(2)
        val pool = (clean.toList() + extras).shuffled(rng)
        return clean to pool
    }
}
