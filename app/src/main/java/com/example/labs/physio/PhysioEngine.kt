package com.example.labs.physio

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Pure JVM Quantitative Human Physiology & Biophysics engine (zero android.* imports).
 * STRICTLY EDUCATIONAL modeling — no diagnosis, treatment, or clinical advice.
 *
 * Covers 5 deterministic modules:
 *   1. Acid-Base / ABG (Henderson-Hasselbalch, Anion Gap, Winter's formula)
 *   2. Neurophysiology (Nernst equilibrium potential at 37°C)
 *   3. Hemodynamics (MAP, CO, TPR & causal reflex vectors)
 *   4. Renal / Osmolarity (calculated serum Osm & clearance)
 *   5. PK / Enzyme Kinetics (1st-order t½, decay & Michaelis-Menten inhibition)
 */
enum class PhysioSubmodule(
    val id: String,
    val labelEs: String,
    val labelEn: String
) {
    ACID_BASE("abg", "Ácido-Base", "Acid-Base"),
    NERNST("nernst", "Nernst", "Nernst"),
    HEMODYNAMICS("hemo", "Hemodinámica", "Hemodynamics"),
    RENAL("renal", "Renal/Osm", "Renal/Osm"),
    PK_ENZYME("pk", "PK/Enzimas", "PK/Enzymes");

    fun label(isSpanish: Boolean): String = if (isSpanish) labelEs else labelEn
}

enum class AbgDisorder(val labelEs: String, val labelEn: String) {
    NORMAL("Equilibrio Normal", "Normal Acid-Base"),
    METABOLIC_ACIDOSIS("Acidosis Metabólica", "Metabolic Acidosis"),
    METABOLIC_ALKALOSIS("Alcalosis Metabólica", "Metabolic Alkalosis"),
    RESPIRATORY_ACIDOSIS("Acidosis Respiratoria", "Respiratory Acidosis"),
    RESPIRATORY_ALKALOSIS("Alcalosis Respiratoria", "Respiratory Alkalosis");

    fun label(isSpanish: Boolean): String = if (isSpanish) labelEs else labelEn
}

enum class WintersStatus(val labelEs: String, val labelEn: String) {
    NOT_APPLICABLE("No aplica", "Not applicable"),
    COMPENSATED("Compensación esperada", "Expected compensation"),
    CONCOMITANT_RESP_ACIDOSIS("Trastorno mixto (+Acidosis Resp.)", "Mixed (+Resp. Acidosis)"),
    CONCOMITANT_RESP_ALKALOSIS("Trastorno mixto (+Alcalosis Resp.)", "Mixed (+Resp. Alkalosis)");

    fun label(isSpanish: Boolean): String = if (isSpanish) labelEs else labelEn
}

data class AbgResult(
    val pH: Double,
    val hco3: Double,
    val paCo2: Double,
    val anionGap: Double,
    val isHighAnionGap: Boolean,
    val primaryDisorder: AbgDisorder,
    val wintersExpectedPaCo2: Double?,
    val wintersStatus: WintersStatus
)

enum class IonSpecies(
    val symbol: String,
    val chargeZ: Int,
    val defaultOutMm: Double,
    val defaultInMm: Double
) {
    K("K⁺", +1, 4.0, 140.0),
    NA("Na⁺", +1, 145.0, 15.0),
    CL("Cl⁻", -1, 110.0, 10.0),
    CA("Ca²⁺", +2, 1.2, 0.0001)
}

enum class MembraneShift(val labelEs: String, val labelEn: String) {
    DEPOLARIZE("Despolariza (más +)", "Depolarizes (more +)"),
    HYPERPOLARIZE("Hiperpolariza (más −)", "Hyperpolarizes (more −)"),
    EQUILIBRIUM("Sin cambio neto", "At equilibrium");

    fun label(isSpanish: Boolean): String = if (isSpanish) labelEs else labelEn
}

data class NernstResult(
    val ion: IonSpecies,
    val outMm: Double,
    val inMm: Double,
    val equilibriumMv: Double,
    val shiftFromRest: MembraneShift
)

enum class TrendVector(val arrow: String) {
    UP("↑"),
    DOWN("↓"),
    STABLE("↔")
}

enum class HemoPerturbation(
    val labelEs: String,
    val labelEn: String,
    val hr: TrendVector,
    val sv: TrendVector,
    val co: TrendVector,
    val tpr: TrendVector,
    val map: TrendVector
) {
    ACUTE_BLOOD_LOSS(
        "Hemorragia aguda", "Acute blood loss",
        hr = TrendVector.UP, sv = TrendVector.DOWN, co = TrendVector.DOWN, tpr = TrendVector.UP, map = TrendVector.DOWN
    ),
    AEROBIC_EXERCISE(
        "Ejercicio aeróbico", "Aerobic exercise",
        hr = TrendVector.UP, sv = TrendVector.UP, co = TrendVector.UP, tpr = TrendVector.DOWN, map = TrendVector.UP
    ),
    SYSTEMIC_VASODILATION(
        "Vasodilatación sist.", "Systemic vasodilation",
        hr = TrendVector.UP, sv = TrendVector.STABLE, co = TrendVector.UP, tpr = TrendVector.DOWN, map = TrendVector.DOWN
    ),
    BETA_BLOCKADE(
        "Bloqueo β-adrenérgico", "β-Adrenergic blockade",
        hr = TrendVector.DOWN, sv = TrendVector.DOWN, co = TrendVector.DOWN, tpr = TrendVector.STABLE, map = TrendVector.DOWN
    );

    fun label(isSpanish: Boolean): String = if (isSpanish) labelEs else labelEn
}

data class HemodynamicsResult(
    val mapMmHg: Double,
    val cardiacOutputLpm: Double,
    val tprPru: Double,
    val pulsePressureMmHg: Double
)

data class RenalResult(
    val osmolarityMOsmKg: Double,
    val clearanceMlMin: Double
)

enum class InhibitorType(
    val labelEs: String,
    val labelEn: String,
    val kmEffect: TrendVector,
    val vmaxEffect: TrendVector
) {
    COMPETITIVE("Competitiva", "Competitive", TrendVector.UP, TrendVector.STABLE),
    NON_COMPETITIVE("No competitiva", "Non-competitive", TrendVector.STABLE, TrendVector.DOWN),
    UNCOMPETITIVE("Acompetitiva", "Uncompetitive", TrendVector.DOWN, TrendVector.DOWN);

    fun label(isSpanish: Boolean): String = if (isSpanish) labelEs else labelEn
}

data class PkResult(
    val kPerHour: Double,
    val halfLifeHours: Double,
    val c0: Double,
    val vdL: Double,
    val clLph: Double
) {
    fun concentrationAt(timeHours: Double): Double =
        c0 * exp(-kPerHour * timeHours.coerceAtLeast(0.0))
}

data class PhysioExamProblem(
    val id: String,
    val submodule: PhysioSubmodule,
    val conceptTag: String,
    val promptEs: String,
    val promptEn: String,
    val optionsEs: List<String>,
    val optionsEn: List<String>,
    val correctOptionIndex: Int,
    val derivationEs: String,
    val derivationEn: String
) {
    fun prompt(isSpanish: Boolean): String = if (isSpanish) promptEs else promptEn
    fun options(isSpanish: Boolean): List<String> = if (isSpanish) optionsEs else optionsEn
    fun derivation(isSpanish: Boolean): String = if (isSpanish) derivationEs else derivationEn
}

object PhysioEngine {

    private const val NERNST_FACTOR_37C = 61.5
    private const val RESTING_MEMBRANE_MV = -70.0
    private const val LN2_APPROX = 0.693

    fun computeAbg(
        hco3: Double,
        paCo2: Double,
        na: Double = 140.0,
        cl: Double = 104.0
    ): AbgResult {
        val safeHco3 = hco3.coerceAtLeast(1.0)
        val safePaCo2 = paCo2.coerceAtLeast(5.0)
        val pH = 6.1 + log10(safeHco3 / (0.03 * safePaCo2))
        val ag = na - (cl + safeHco3)
        val primary = classifyPrimaryDisorder(pH, safeHco3, safePaCo2)
        val expectedPaCo2 = if (primary == AbgDisorder.METABOLIC_ACIDOSIS) {
            1.5 * safeHco3 + 8.0
        } else {
            null
        }
        val winters = if (expectedPaCo2 != null) {
            when {
                safePaCo2 > expectedPaCo2 + 2.0 -> WintersStatus.CONCOMITANT_RESP_ACIDOSIS
                safePaCo2 < expectedPaCo2 - 2.0 -> WintersStatus.CONCOMITANT_RESP_ALKALOSIS
                else -> WintersStatus.COMPENSATED
            }
        } else {
            WintersStatus.NOT_APPLICABLE
        }
        return AbgResult(
            pH = pH,
            hco3 = safeHco3,
            paCo2 = safePaCo2,
            anionGap = ag,
            isHighAnionGap = ag > 12.0,
            primaryDisorder = primary,
            wintersExpectedPaCo2 = expectedPaCo2,
            wintersStatus = winters
        )
    }

    /**
     * Isobar curve for Davenport diagram: [HCO3-] as a function of pH at constant PaCO2.
     */
    fun davenportHco3(pH: Double, paCo2: Double): Double =
        0.03 * paCo2 * 10.0.pow(pH - 6.1)

    private fun classifyPrimaryDisorder(pH: Double, hco3: Double, paCo2: Double): AbgDisorder {
        return when {
            pH in 7.35..7.45 && abs(hco3 - 24.0) <= 3.0 && abs(paCo2 - 40.0) <= 5.0 ->
                AbgDisorder.NORMAL
            pH < 7.35 -> if (hco3 < 22.0) AbgDisorder.METABOLIC_ACIDOSIS else AbgDisorder.RESPIRATORY_ACIDOSIS
            pH > 7.45 -> if (hco3 > 26.0) AbgDisorder.METABOLIC_ALKALOSIS else AbgDisorder.RESPIRATORY_ALKALOSIS
            else -> if (hco3 < 22.0) AbgDisorder.METABOLIC_ACIDOSIS else AbgDisorder.NORMAL
        }
    }

    fun computeNernst(
        ion: IonSpecies,
        outMm: Double,
        inMm: Double,
        baselinePotentialMv: Double = RESTING_MEMBRANE_MV
    ): NernstResult {
        val safeOut = outMm.coerceAtLeast(1e-6)
        val safeIn = inMm.coerceAtLeast(1e-6)
        val eIon = (NERNST_FACTOR_37C / ion.chargeZ.toDouble()) * log10(safeOut / safeIn)
        val shift = when {
            eIon > baselinePotentialMv + 1.0 -> MembraneShift.DEPOLARIZE
            eIon < baselinePotentialMv - 1.0 -> MembraneShift.HYPERPOLARIZE
            else -> MembraneShift.EQUILIBRIUM
        }
        return NernstResult(
            ion = ion,
            outMm = safeOut,
            inMm = safeIn,
            equilibriumMv = eIon,
            shiftFromRest = shift
        )
    }

    fun computeHemodynamics(
        sbpMmHg: Double,
        dbpMmHg: Double,
        hrBpm: Double,
        svMl: Double,
        cvpMmHg: Double = 4.0
    ): HemodynamicsResult {
        val pulse = (sbpMmHg - dbpMmHg).coerceAtLeast(0.0)
        val map = dbpMmHg + pulse / 3.0
        val co = ((hrBpm * svMl) / 1000.0).coerceAtLeast(0.01)
        val tpr = (map - cvpMmHg) / co
        return HemodynamicsResult(
            mapMmHg = map,
            cardiacOutputLpm = co,
            tprPru = tpr,
            pulsePressureMmHg = pulse
        )
    }

    fun computeOsmolarity(
        naMeqL: Double,
        glucoseMgDl: Double,
        bunMgDl: Double
    ): Double = 2.0 * naMeqL + glucoseMgDl / 18.0 + bunMgDl / 2.8

    fun computeClearance(
        urineConc: Double,
        urineFlowMlMin: Double,
        plasmaConc: Double
    ): Double {
        if (plasmaConc <= 1e-9) return 0.0
        return (urineConc * urineFlowMlMin) / plasmaConc
    }

    fun computePk(
        c0: Double,
        vdL: Double,
        clLph: Double
    ): PkResult {
        val safeVd = vdL.coerceAtLeast(0.1)
        val safeCl = clLph.coerceAtLeast(0.01)
        val k = safeCl / safeVd
        val tHalf = (LN2_APPROX * safeVd) / safeCl
        return PkResult(
            kPerHour = k,
            halfLifeHours = tHalf,
            c0 = c0.coerceAtLeast(0.0),
            vdL = safeVd,
            clLph = safeCl
        )
    }

    fun generateExamSet(
        count: Int = 5,
        seed: Long = System.currentTimeMillis()
    ): List<PhysioExamProblem> {
        val rng = Random(seed)
        val mods = PhysioSubmodule.entries
        return List(count.coerceAtLeast(1)) { idx ->
            when (mods[idx % mods.size]) {
                PhysioSubmodule.ACID_BASE -> buildAbgProblem(rng, idx)
                PhysioSubmodule.NERNST -> buildNernstProblem(rng, idx)
                PhysioSubmodule.HEMODYNAMICS -> buildHemoProblem(rng, idx)
                PhysioSubmodule.RENAL -> buildRenalProblem(rng, idx)
                PhysioSubmodule.PK_ENZYME -> buildPkProblem(rng, idx)
            }
        }
    }

    private fun buildAbgProblem(rng: Random, idx: Int): PhysioExamProblem {
        val hco3Options = doubleArrayOf(12.0, 14.0, 16.0, 18.0)
        val hco3 = hco3Options[rng.nextInt(hco3Options.size)]
        val expected = 1.5 * hco3 + 8.0
        val mode = rng.nextInt(3)
        val paCo2 = when (mode) {
            0 -> expected // compensated
            1 -> expected + 9.0 // concomitant resp acidosis
            else -> (expected - 8.0).coerceAtLeast(14.0) // concomitant resp alkalosis
        }
        val res = computeAbg(hco3, paCo2)
        val correctIdx = when (res.wintersStatus) {
            WintersStatus.COMPENSATED -> 0
            WintersStatus.CONCOMITANT_RESP_ACIDOSIS -> 1
            else -> 2
        }
        return PhysioExamProblem(
            id = "phys_abg_${idx}_${rng.nextInt(999)}",
            submodule = PhysioSubmodule.ACID_BASE,
            conceptTag = "winters_formula",
            promptEs = "Modelado ABG: HCO₃⁻=${fmt(hco3)} mEq/L, PaCO₂=${fmt(paCo2)} mmHg (pH ${fmt(res.pH, 2)}). Según Winter, ¿estado respiratorio?",
            promptEn = "ABG model: HCO₃⁻=${fmt(hco3)} mEq/L, PaCO₂=${fmt(paCo2)} mmHg (pH ${fmt(res.pH, 2)}). Per Winter's formula, respiratory status?",
            optionsEs = listOf("Compensación esperada", "Trastorno mixto (+Acidosis resp.)", "Trastorno mixto (+Alcalosis resp.)"),
            optionsEn = listOf("Expected compensation", "Mixed (+Resp. acidosis)", "Mixed (+Resp. alkalosis)"),
            correctOptionIndex = correctIdx,
            derivationEs = "Winter: 1.5×${fmt(hco3)} + 8 = ${fmt(expected, 1)} ± 2 mmHg. Real PaCO₂=${fmt(paCo2, 1)} mmHg.",
            derivationEn = "Winter: 1.5×${fmt(hco3)} + 8 = ${fmt(expected, 1)} ± 2 mmHg. Measured PaCO₂=${fmt(paCo2, 1)} mmHg."
        )
    }

    private fun shuffledOptions(
        rng: Random,
        correctEs: String,
        correctEn: String,
        d1Es: String,
        d1En: String,
        d2Es: String,
        d2En: String
    ): Triple<List<String>, List<String>, Int> {
        val entries = mutableListOf(
            Triple(correctEs, correctEn, true),
            Triple(d1Es, d1En, false),
            Triple(d2Es, d2En, false)
        )
        entries.shuffle(rng)
        val correctIdx = entries.indexOfFirst { it.third }.coerceAtLeast(0)
        return Triple(entries.map { it.first }, entries.map { it.second }, correctIdx)
    }

    private fun buildNernstProblem(rng: Random, idx: Int): PhysioExamProblem {
        val ion = IonSpecies.entries[rng.nextInt(IonSpecies.entries.size)]
        val out = when (ion) {
            IonSpecies.K -> doubleArrayOf(3.0, 4.0, 6.0, 8.0)[rng.nextInt(4)]
            IonSpecies.NA -> doubleArrayOf(120.0, 145.0, 160.0)[rng.nextInt(3)]
            IonSpecies.CL -> doubleArrayOf(100.0, 110.0, 125.0)[rng.nextInt(3)]
            IonSpecies.CA -> doubleArrayOf(1.0, 1.2, 2.0)[rng.nextInt(3)]
        }
        val res = computeNernst(ion, out, ion.defaultInMm)
        val correct = "${fmt(res.equilibriumMv, 0)} mV"
        val distract1 = "${fmt(res.equilibriumMv + 25.0, 0)} mV"
        val distract2 = "${fmt(-res.equilibriumMv, 0)} mV"
        val (optEs, optEn, correctIdx) = shuffledOptions(rng, correct, correct, distract1, distract1, distract2, distract2)
        return PhysioExamProblem(
            id = "phys_nernst_${idx}_${rng.nextInt(999)}",
            submodule = PhysioSubmodule.NERNST,
            conceptTag = "nernst_potential",
            promptEs = "Nernst (37°C) para ${ion.symbol}: [out]=${fmt(out)} mM, [in]=${fmt(ion.defaultInMm, if (ion == IonSpecies.CA) 4 else 0)} mM (z=${ion.chargeZ}). ¿Eᵢₒₙ?",
            promptEn = "Nernst (37°C) for ${ion.symbol}: [out]=${fmt(out)} mM, [in]=${fmt(ion.defaultInMm, if (ion == IonSpecies.CA) 4 else 0)} mM (z=${ion.chargeZ}). Find Eᵢₒₙ?",
            optionsEs = optEs,
            optionsEn = optEn,
            correctOptionIndex = correctIdx,
            derivationEs = "E = (61.5/${ion.chargeZ})·log₁₀([out]/[in]) = ${fmt(res.equilibriumMv, 1)} mV (${res.shiftFromRest.labelEs}).",
            derivationEn = "E = (61.5/${ion.chargeZ})·log₁₀([out]/[in]) = ${fmt(res.equilibriumMv, 1)} mV (${res.shiftFromRest.labelEn})."
        )
    }

    private fun buildHemoProblem(rng: Random, idx: Int): PhysioExamProblem {
        val pert = HemoPerturbation.entries[rng.nextInt(HemoPerturbation.entries.size)]
        val correct = "${pert.hr.arrow} HR · ${pert.tpr.arrow} TPR · ${pert.map.arrow} MAP"
        val d1 = "${if (pert.hr == TrendVector.UP) "↓" else "↑"} HR · ${pert.tpr.arrow} TPR · ${pert.map.arrow} MAP"
        val d2 = "${pert.hr.arrow} HR · ${if (pert.tpr == TrendVector.UP) "↓" else "↑"} TPR · ${pert.map.arrow} MAP"
        val (optEs, optEn, correctIdx) = shuffledOptions(rng, correct, correct, d1, d1, d2, d2)
        return PhysioExamProblem(
            id = "phys_hemo_${idx}_${rng.nextInt(999)}",
            submodule = PhysioSubmodule.HEMODYNAMICS,
            conceptTag = "hemodynamic_reflex",
            promptEs = "Perturbación: ${pert.labelEs}. ¿Qué vector causal describe el reflejo barorreceptor?",
            promptEn = "Perturbation: ${pert.labelEn}. Which causal vector matches the baroreceptor reflex?",
            optionsEs = optEs,
            optionsEn = optEn,
            correctOptionIndex = correctIdx,
            derivationEs = "MAP = DBP + ⅓(SBP−DBP), CO = HR·SV, TPR = (MAP−CVP)/CO ⇒ $correct.",
            derivationEn = "MAP = DBP + ⅓(SBP−DBP), CO = HR·SV, TPR = (MAP−CVP)/CO ⇒ $correct."
        )
    }

    private fun buildRenalProblem(rng: Random, idx: Int): PhysioExamProblem {
        val na = doubleArrayOf(136.0, 140.0, 144.0, 148.0)[rng.nextInt(4)]
        val glu = doubleArrayOf(90.0, 180.0, 360.0)[rng.nextInt(3)]
        val bun = doubleArrayOf(14.0, 28.0, 42.0)[rng.nextInt(3)]
        val osm = computeOsmolarity(na, glu, bun)
        val c = "${fmt(osm, 0)} mOsm/kg"
        val d1 = "${fmt(osm + 22.0, 0)} mOsm/kg"
        val d2 = "${fmt(osm - 20.0, 0)} mOsm/kg"
        val (optEs, optEn, correctIdx) = shuffledOptions(rng, c, c, d1, d1, d2, d2)
        return PhysioExamProblem(
            id = "phys_renal_${idx}_${rng.nextInt(999)}",
            submodule = PhysioSubmodule.RENAL,
            conceptTag = "serum_osmolarity",
            promptEs = "Osmolaridad calculada: Na⁺=${fmt(na)} mEq/L, Glu=${fmt(glu)} mg/dL, BUN=${fmt(bun)} mg/dL.",
            promptEn = "Calculated osmolarity: Na⁺=${fmt(na)} mEq/L, Glu=${fmt(glu)} mg/dL, BUN=${fmt(bun)} mg/dL.",
            optionsEs = optEs,
            optionsEn = optEn,
            correctOptionIndex = correctIdx,
            derivationEs = "Osm = 2×${fmt(na)} + ${fmt(glu)}/18 + ${fmt(bun)}/2.8 = ${fmt(osm, 1)} mOsm/kg.",
            derivationEn = "Osm = 2×${fmt(na)} + ${fmt(glu)}/18 + ${fmt(bun)}/2.8 = ${fmt(osm, 1)} mOsm/kg."
        )
    }

    private fun buildPkProblem(rng: Random, idx: Int): PhysioExamProblem {
        val inh = InhibitorType.entries[rng.nextInt(InhibitorType.entries.size)]
        val correct = "Km ${inh.kmEffect.arrow} · Vmax ${inh.vmaxEffect.arrow}"
        val pool = InhibitorType.entries.filter { it != inh }.map { "Km ${it.kmEffect.arrow} · Vmax ${it.vmaxEffect.arrow}" }
        val (optEs, optEn, correctIdx) = shuffledOptions(rng, correct, correct, pool[0], pool[0], pool[1], pool[1])
        return PhysioExamProblem(
            id = "phys_pk_${idx}_${rng.nextInt(999)}",
            submodule = PhysioSubmodule.PK_ENZYME,
            conceptTag = "michaelis_menten_inhibition",
            promptEs = "Inhibición enzimática ${inh.labelEs} (Michaelis-Menten). ¿Cómo cambian Km aparente y Vmax?",
            promptEn = "${inh.labelEn} enzyme inhibition (Michaelis-Menten). How do apparent Km and Vmax shift?",
            optionsEs = optEs,
            optionsEn = optEn,
            correctOptionIndex = correctIdx,
            derivationEs = "${inh.labelEs}: $correct (y en cinética de 1er orden: t½ = 0.693·Vd/CL).",
            derivationEn = "${inh.labelEn}: $correct (and in 1st-order PK: t½ = 0.693·Vd/CL)."
        )
    }

    fun fmt(v: Double, decimals: Int = 0): String {
        if (decimals <= 0) return v.roundToInt().toString()
        val scale = 10.0.pow(decimals)
        return ((v * scale).roundToInt() / scale).toString()
    }
}
