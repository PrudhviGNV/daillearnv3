package com.diallearn.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class LearningEngineTest {

    @Test
    fun autoLadderProgression_advancesEveryThreeCleanWins() {
        assertEquals(2, LearningEngine.blankDigitsForLadder(0))
        assertEquals(2, LearningEngine.blankDigitsForLadder(2))
        assertEquals(3, LearningEngine.blankDigitsForLadder(3))
        assertEquals(5, LearningEngine.blankDigitsForLadder(6))
        assertEquals(7, LearningEngine.blankDigitsForLadder(9))
        assertEquals(10, LearningEngine.blankDigitsForLadder(12))
        assertEquals(10, LearningEngine.blankDigitsForLadder(50))
    }

    @Test
    fun prefilledPrefix_matchesLadderBlanks() {
        assertEquals("98765432", LearningEngine.prefilledPrefix("9876543210", true, 0))
        assertEquals("98765", LearningEngine.prefilledPrefix("9876543210", true, 6))
        assertEquals("", LearningEngine.prefilledPrefix("9876543210", true, 15))
        assertEquals("", LearningEngine.prefilledPrefix("9876543210", false, 0))
        assertEquals("", LearningEngine.prefilledPrefix("108", true, 0))
    }

    @Test
    fun formatNumber_supportsIndian55And334() {
        assertEquals("98765 - 43210", LearningEngine.formatNumber("9876543210", true))
        assertEquals("987 - 654 - 3210", LearningEngine.formatNumber("9876543210", false))
        assertEquals("108", LearningEngine.formatNumber("108", true))
    }

    @Test
    fun digitMasteryClassifier_handlesUntestedRedYellowGreen() {
        assertEquals(0, LearningEngine.classifyDigitMastery(0, 0))
        assertEquals(1, LearningEngine.classifyDigitMastery(1, 3))
        assertEquals(2, LearningEngine.classifyDigitMastery(2, 1))
        assertEquals(3, LearningEngine.classifyDigitMastery(5, 0))
    }

    @Test
    fun bedtimeCheck_enforcesHoursAndDailyCap() {
        assertFalse(LearningEngine.isBedtimeOrCapReached(false, 22, 50))
        assertTrue(LearningEngine.isBedtimeOrCapReached(true, 21, 5))
        assertTrue(LearningEngine.isBedtimeOrCapReached(true, 5, 1))
        assertFalse(LearningEngine.isBedtimeOrCapReached(true, 15, 10))
        assertTrue(LearningEngine.isBedtimeOrCapReached(true, 15, 20))
    }

    @Test
    fun skillMixer_respectsPhonePriorityAndExtrasRotation() {
        val extras = listOf(SkillType.COUNT_MATH, SkillType.TRACING, SkillType.PATTERN)
        assertEquals(SkillType.PHONE_NUMBER, LearningEngine.pickNextSkill(60, extras, 59, 0))
        assertEquals(SkillType.COUNT_MATH, LearningEngine.pickNextSkill(60, extras, 60, 0))
        assertEquals(SkillType.TRACING, LearningEngine.pickNextSkill(60, extras, 80, 1))
        assertEquals(SkillType.PHONE_NUMBER, LearningEngine.pickNextSkill(100, extras, 99, 2))
        assertEquals(SkillType.PHONE_NUMBER, LearningEngine.pickNextSkill(0, emptyList(), 50, 0))
    }

    @Test
    fun generators_alwaysIncludeCorrectAnswerInChoices() {
        val rng = Random(1234)
        repeat(25) {
            val math = LearningEngine.generateCountOrMath(rng)
            assertTrue(math.answer in math.choices)
            assertEquals(3, math.choices.size)

            val pat = LearningEngine.generatePattern(rng)
            assertTrue(pat.answer in pat.choices)

            val ph = LearningEngine.generatePhonicsOrOpposites(rng)
            assertTrue(ph.correctChoice in ph.choices)

            val safe = LearningEngine.generateSafetyOrCity("Gudivada", rng)
            assertTrue(safe.correctChoice in safe.choices)
        }
    }

    @Test
    fun nameBuilder_containsAllTargetLetters() {
        val (clean, pool) = LearningEngine.buildShuffledNameLetters("aarya 123", Random(7))
        assertEquals("AARYA", clean)
        for (ch in clean) {
            assertTrue(pool.contains(ch))
        }
    }
}
