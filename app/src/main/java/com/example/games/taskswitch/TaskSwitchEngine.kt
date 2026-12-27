package com.example.games.taskswitch

import com.example.core.engine.AdaptiveDifficultyEngine
import com.example.core.engine.CognitiveDomain
import com.example.core.engine.CognitiveScoringEngine
import com.example.core.engine.EzDiffusionEngine
import com.example.core.engine.LabRegistry
import com.example.core.engine.ModuleDifficultyState
import com.example.core.engine.SessionResult
import kotlin.math.roundToInt
import kotlin.random.Random

enum class SwitchRuleSet { COLOR_SHAPE, NUMBER_LETTER }

enum class ActiveRule(
    val set: SwitchRuleSet,
    val labelEs: String,
    val labelEn: String,
    val leftEs: String,
    val leftEn: String,
    val rightEs: String,
    val rightEn: String
) {
    COLOR(SwitchRuleSet.COLOR_SHAPE, "COLOR", "COLOR", "CIAN", "CYAN", "CORAL", "CORAL"),
    SHAPE(SwitchRuleSet.COLOR_SHAPE, "FORMA", "SHAPE", "CÍRCULO", "CIRCLE", "ROMBO", "DIAMOND"),
    NUMBER(SwitchRuleSet.NUMBER_LETTER, "NÚMERO (PAR/IMPAR)", "NUMBER (EVEN/ODD)", "PAR", "EVEN", "IMPAR", "ODD"),
    LETTER(SwitchRuleSet.NUMBER_LETTER, "LETRA (VOCAL/CONS.)", "LETTER (VOWEL/CONS.)", "VOCAL", "VOWEL", "CONS.", "CONS.");

    fun label(isSpanish: Boolean): String = if (isSpanish) labelEs else labelEn
    fun leftLabel(isSpanish: Boolean): String = if (isSpanish) leftEs else leftEn
    fun rightLabel(isSpanish: Boolean): String = if (isSpanish) rightEs else rightEn
}

data class SwitchTrial(
    val rule: ActiveRule,
    val isSwitchTrial: Boolean,
    val expectedLeft: Boolean,
    val displayText: String,
    val isCyanTint: Boolean,
    val isCircleShape: Boolean
)

/**
 * Pure JVM engine for Task-Switching (Set-Shifting) paradigm.
 */
object TaskSwitchEngine {

    private val VOWELS = charArrayOf('A', 'E', 'I', 'O', 'U')
    private val CONSONANTS = charArrayOf('B', 'K', 'M', 'R', 'T')

    fun nextTrial(
        ruleSet: SwitchRuleSet,
        previousRule: ActiveRule?,
        level: Int,
        random: Random = Random.Default
    ): SwitchTrial {
        val rules = when (ruleSet) {
            SwitchRuleSet.COLOR_SHAPE -> listOf(ActiveRule.COLOR, ActiveRule.SHAPE)
            SwitchRuleSet.NUMBER_LETTER -> listOf(ActiveRule.NUMBER, ActiveRule.LETTER)
        }
        val switchProb = (0.42 + level * 0.04).coerceAtMost(0.65)
        val rule = if (previousRule == null || previousRule.set != ruleSet) {
            rules[random.nextInt(rules.size)]
        } else if (random.nextDouble() < switchProb) {
            rules.first { it != previousRule }
        } else {
            previousRule
        }
        val isSwitch = previousRule != null && previousRule.set == ruleSet && rule != previousRule

        return when (ruleSet) {
            SwitchRuleSet.COLOR_SHAPE -> {
                val isCyan = random.nextBoolean()
                val isCircle = random.nextBoolean()
                val expectedLeft = if (rule == ActiveRule.COLOR) isCyan else isCircle
                SwitchTrial(
                    rule = rule,
                    isSwitchTrial = isSwitch,
                    expectedLeft = expectedLeft,
                    displayText = if (isCircle) "●" else "◆",
                    isCyanTint = isCyan,
                    isCircleShape = isCircle
                )
            }
            SwitchRuleSet.NUMBER_LETTER -> {
                val num = random.nextInt(2, 10)
                val isVowel = random.nextBoolean()
                val letter = if (isVowel) VOWELS[random.nextInt(VOWELS.size)] else CONSONANTS[random.nextInt(CONSONANTS.size)]
                val expectedLeft = if (rule == ActiveRule.NUMBER) (num % 2 == 0) else isVowel
                val text = if (random.nextBoolean()) "$num  $letter" else "$letter  $num"
                SwitchTrial(
                    rule = rule,
                    isSwitchTrial = isSwitch,
                    expectedLeft = expectedLeft,
                    displayText = text,
                    isCyanTint = true,
                    isCircleShape = true
                )
            }
        }
    }

    /**
     * Switch Cost (ms) = mean RT (switch trials) - mean RT (repeat trials).
     */
    fun computeSwitchCostMs(repeatRts: List<Int>, switchRts: List<Int>): Int? {
        if (repeatRts.isEmpty() || switchRts.isEmpty()) return null
        return (switchRts.average() - repeatRts.average()).roundToInt()
    }

    fun buildSessionResult(
        difficulty: ModuleDifficultyState,
        durationSec: Int,
        totalTrials: Int,
        correctTrials: Int,
        repeatRts: List<Int>,
        switchRts: List<Int>,
        timestampMs: Long = System.currentTimeMillis()
    ): SessionResult {
        val acc = if (totalTrials <= 0) 0.0 else (correctTrials.toDouble() / totalTrials) * 100.0
        val allRts = repeatRts + switchRts
        val meanRt = if (allRts.isNotEmpty()) allRts.average().roundToInt() else null
        val switchCost = computeSwitchCostMs(repeatRts, switchRts)
        val speedRatio = if (meanRt != null) {
            ((1500 - meanRt).toDouble() / 950.0).coerceIn(0.0, 1.0)
        } else 0.0
        val rawScore = CognitiveScoringEngine.normalizeSessionScore(
            accuracyPercent = acc,
            level = difficulty.level,
            maxLevel = 8,
            speedBonusRatio = speedRatio
        )
        val next = AdaptiveDifficultyEngine.adaptStandardLevel(
            current = difficulty,
            accuracyPercent = acc,
            meanReactionMs = meanRt,
            fastThresholdMs = 1100
        )
        return SessionResult(
            moduleId = LabRegistry.ID_TASK_SWITCH,
            domain = CognitiveDomain.COGNITIVE_FLEXIBILITY,
            timestampMs = timestampMs,
            durationSec = durationSec,
            rawScorePercent = rawScore,
            accuracyPercent = acc,
            meanReactionMs = meanRt,
            interferenceMs = switchCost,
            startLevel = difficulty.level,
            endLevel = next.level,
            trialsCompleted = totalTrials,
            correctTrials = correctTrials,
            correctRtVarSec = EzDiffusionEngine.sampleVarianceSec(allRts)
        )
    }
}
