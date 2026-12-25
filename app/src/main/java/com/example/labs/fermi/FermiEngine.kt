package com.example.labs.fermi

import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Pure JVM Fermi Estimation, Log-Space Winkler Interval Scoring & SI Dimensional Analysis
 * engine (zero android.* imports).
 * Reference values are explicitly tagged as order-of-magnitude baseline ranges, never false precision.
 */
enum class FermiDomain(val labelEs: String, val labelEn: String) {
    PHYSICS("Física", "Physics"),
    HUMAN_BIOLOGY("Biología Humana", "Human Biology"),
    URBAN_LOGISTICS("Logística Urbana", "Urban Logistics"),
    HISTORY("Historia", "History"),
    MACRO_DEMOGRAPHICS("Demografía Macro", "Macro Demographics"),
    BANDWIDTH_COMPUTE("Cómputo y Red", "Bandwidth & Compute");

    fun label(isSpanish: Boolean): String = if (isSpanish) labelEs else labelEn
}

enum class FermiAccuracyTier(val labelEs: String, val labelEn: String, val colorHex: Long) {
    TIGHT("≤2× (~0.3 OOM)", "≤2× (~0.3 OOM)", 0xFF34D399),
    CLOSE("≤5× (~0.7 OOM)", "≤5× (~0.7 OOM)", 0xFF38BDF8),
    WITHIN_OOM("≤10× (1 OOM)", "≤10× (1 OOM)", 0xFFFBBF24),
    MISS(">10× (Fuera)", ">10× (Miss)", 0xFFFB7185);

    fun label(isSpanish: Boolean): String = if (isSpanish) labelEs else labelEn
}

data class FermiCase(
    val id: String,
    val domain: FermiDomain,
    val promptEs: String,
    val promptEn: String,
    val unit: String,
    val referenceValue: Double,
    val minLog10: Double,
    val maxLog10: Double,
    val assumptionEs: String,
    val assumptionEn: String,
    val factorsHintEs: String,
    val factorsHintEn: String
) {
    fun prompt(isSpanish: Boolean): String = if (isSpanish) promptEs else promptEn
    fun assumption(isSpanish: Boolean): String = if (isSpanish) assumptionEs else assumptionEn
    fun factorsHint(isSpanish: Boolean): String = if (isSpanish) factorsHintEs else factorsHintEn
}

data class FermiIntervalEvaluation(
    val logErrorMidpoint: Double,
    val tier: FermiAccuracyTier,
    val confidenceP: Double,
    val alpha: Double,
    val winklerScoreLog10: Double,
    val hitInterval: Boolean
)

/**
 * SI exponent vector [M, L, T, I, Θ] for dimensional consistency checks.
 */
data class DimVector(
    val m: Int = 0,
    val l: Int = 0,
    val t: Int = 0,
    val i: Int = 0,
    val theta: Int = 0
) {
    operator fun times(other: DimVector): DimVector =
        DimVector(m + other.m, l + other.l, t + other.t, i + other.i, theta + other.theta)

    operator fun div(other: DimVector): DimVector =
        DimVector(m - other.m, l - other.l, t - other.t, i - other.i, theta - other.theta)

    fun pow(exp: Int): DimVector = DimVector(m * exp, l * exp, t * exp, i * exp, theta * exp)

    fun format(): String {
        val parts = mutableListOf<String>()
        if (m != 0) parts.add(if (m == 1) "M" else "M^$m")
        if (l != 0) parts.add(if (l == 1) "L" else "L^$l")
        if (t != 0) parts.add(if (t == 1) "T" else "T^$t")
        if (i != 0) parts.add(if (i == 1) "I" else "I^$i")
        if (theta != 0) parts.add(if (theta == 1) "Θ" else "Θ^$theta")
        return if (parts.isEmpty()) "1 (dimensionless)" else parts.joinToString("·")
    }
}

data class DimensionalEquation(
    val id: String,
    val labelEs: String,
    val labelEn: String,
    val formula: String,
    val lhs: DimVector,
    val rhs: DimVector
) {
    val isConsistent: Boolean get() = lhs == rhs
    fun label(isSpanish: Boolean): String = if (isSpanish) labelEs else labelEn
}

object FermiEngine {

    val DIM_FORCE = DimVector(m = 1, l = 1, t = -2)
    val DIM_ENERGY = DimVector(m = 1, l = 2, t = -2)
    val DIM_POWER = DimVector(m = 1, l = 2, t = -3)
    val DIM_PRESSURE = DimVector(m = 1, l = -1, t = -2)
    val DIM_VELOCITY = DimVector(l = 1, t = -1)
    val DIM_ACCEL = DimVector(l = 1, t = -2)
    val DIM_MASS = DimVector(m = 1)
    val DIM_LENGTH = DimVector(l = 1)
    val DIM_TIME = DimVector(t = 1)
    val DIM_AREA = DimVector(l = 2)
    val DIM_CURRENT = DimVector(i = 1)
    val DIM_VOLTAGE = DimVector(m = 1, l = 2, t = -3, i = -1)
    val DIM_RESISTANCE = DimVector(m = 1, l = 2, t = -3, i = -2)

    val DIMENSIONAL_PRESETS: List<DimensionalEquation> = listOf(
        DimensionalEquation("ke", "Energía cinética", "Kinetic energy", "E = ½·m·v²", DIM_ENERGY, DIM_MASS * DIM_VELOCITY.pow(2)),
        DimensionalEquation("power", "Potencia mecánica", "Mechanical power", "P = F·v", DIM_POWER, DIM_FORCE * DIM_VELOCITY),
        DimensionalEquation("press", "Presión", "Pressure", "P = F / A", DIM_PRESSURE, DIM_FORCE / DIM_AREA),
        DimensionalEquation("ohm", "Ley de Ohm", "Ohm's Law", "V = I·R", DIM_VOLTAGE, DIM_CURRENT * DIM_RESISTANCE),
        DimensionalEquation("bad_ke", "Ecuación rota (prueba)", "Broken eq. (test)", "E = m·v", DIM_ENERGY, DIM_MASS * DIM_VELOCITY),
        DimensionalEquation("bad_p", "Potencia rota (prueba)", "Broken power (test)", "P = F / t", DIM_POWER, DIM_FORCE / DIM_TIME)
    )

    /**
     * Exact base-10 log error |log10(estimate / reference)|. Guards strictly > 0.
     */
    fun logError(estimate: Double, reference: Double): Double? {
        if (estimate <= 0.0 || reference <= 0.0 || estimate.isNaN() || reference.isNaN()) return null
        return abs(log10(estimate / reference))
    }

    fun classifyLogError(eLog: Double): FermiAccuracyTier = when {
        eLog <= 0.3 + 1e-9 -> FermiAccuracyTier.TIGHT
        eLog <= 0.7 + 1e-9 -> FermiAccuracyTier.CLOSE
        eLog <= 1.0 + 1e-9 -> FermiAccuracyTier.WITHIN_OOM
        else -> FermiAccuracyTier.MISS
    }

    /**
     * Strictly proper log-space Winkler Interval Score (lower is better):
     *   S_α(l, u; x) = (u - l) + (2/α)*(l - x)*I(x < l) + (2/α)*(x - u)*I(x > u)
     * with α = 1 - p, l = log10(low), u = log10(high), x = log10(ref).
     */
    fun winklerScoreLog10(low: Double, high: Double, reference: Double, confidenceP: Double): Double? {
        if (low <= 0.0 || high <= 0.0 || reference <= 0.0) return null
        val safeP = confidenceP.coerceIn(0.50, 0.99)
        val alpha = 1.0 - safeP
        val lo = minOf(low, high)
        val hi = maxOf(low, high)
        val l = log10(lo)
        val u = log10(hi)
        val x = log10(reference)
        val width = u - l
        val penaltyLow = if (x < l) (2.0 / alpha) * (l - x) else 0.0
        val penaltyHigh = if (x > u) (2.0 / alpha) * (x - u) else 0.0
        return width + penaltyLow + penaltyHigh
    }

    fun evaluateInterval(
        low: Double,
        high: Double,
        reference: Double,
        confidenceP: Double
    ): FermiIntervalEvaluation {
        val lo = minOf(low, high).coerceAtLeast(1e-12)
        val hi = maxOf(low, high).coerceAtLeast(lo)
        val safeRef = reference.coerceAtLeast(1e-12)
        val safeP = confidenceP.coerceIn(0.50, 0.99)
        val alpha = 1.0 - safeP
        val midLog = (log10(lo) + log10(hi)) / 2.0
        val mid = 10.0.pow(midLog)
        val eLog = abs(log10(mid / safeRef))
        val winkler = winklerScoreLog10(lo, hi, safeRef, safeP) ?: 99.0
        val hit = safeRef >= lo - 1e-12 && safeRef <= hi + 1e-12
        return FermiIntervalEvaluation(
            logErrorMidpoint = eLog,
            tier = classifyLogError(eLog),
            confidenceP = safeP,
            alpha = alpha,
            winklerScoreLog10 = winkler,
            hitInterval = hit
        )
    }

    /** Curated bilingual bank: 24 multi-domain order-of-magnitude Fermi reference cases. */
    val CASE_BANK: List<FermiCase> = listOf(
        FermiCase("f01", FermiDomain.PHYSICS, "Energía diaria de un adulto en joules (J)", "Daily human metabolic energy in joules (J)", "J", 8.4e6, 5.0, 9.0, "Rango ref.: ~2,000 kcal × 4,184 J/kcal.", "Baseline ref: ~2,000 kcal × 4,184 J/kcal.", "kcal/día × 4,184", "kcal/day × 4,184"),
        FermiCase("f02", FermiDomain.PHYSICS, "Segundos en un año gregoriano", "Seconds in one calendar year", "s", 3.15e7, 6.0, 9.0, "Rango ref.: 365 × 24 × 3,600 ≈ 3.15×10⁷ s.", "Baseline ref: 365 × 24 × 3,600 ≈ 3.15×10⁷ s.", "365 × 86,400", "365 × 86,400"),
        FermiCase("f03", FermiDomain.PHYSICS, "Distancia Tierra–Luna en metros (m)", "Earth–Moon mean distance in meters (m)", "m", 3.84e8, 7.0, 10.0, "Rango ref.: ~384,400 km (orden 10⁸ m).", "Baseline ref: ~384,400 km (order 10⁸ m).", "3.8×10⁵ km × 10³", "3.8×10⁵ km × 10³"),
        FermiCase("f04", FermiDomain.PHYSICS, "Potencia solar por m² sobre la atmósfera (W)", "Solar irradiance above atmosphere (W/m²)", "W/m²", 1.36e3, 1.5, 4.5, "Rango ref.: constante solar ~1.36 kW/m².", "Baseline ref: solar constant ~1.36 kW/m².", "~1.4 kW/m²", "~1.4 kW/m²"),
        FermiCase("f05", FermiDomain.HUMAN_BIOLOGY, "Latidos de un corazón humano en 1 año", "Human heartbeats in 1 year", "beats", 3.7e7, 6.0, 9.0, "Rango ref.: ~70 bpm × 5.26×10⁵ min/año.", "Baseline ref: ~70 bpm × 5.26×10⁵ min/yr.", "70 × 60 × 24 × 365", "70 × 60 × 24 × 365"),
        FermiCase("f06", FermiDomain.HUMAN_BIOLOGY, "Glóbulos rojos en un adulto promedio", "Red blood cells in an average adult", "cells", 2.5e13, 11.0, 15.0, "Rango ref.: ~5 L sangre × 5×10¹² células/L.", "Baseline ref: ~5 L blood × 5×10¹² cells/L.", "5 L × 5×10¹²/L", "5 L × 5×10¹²/L"),
        FermiCase("f07", FermiDomain.HUMAN_BIOLOGY, "Litros de aire respirados por un adulto al día", "Liters of air breathed by an adult daily", "L", 1.1e4, 2.5, 5.5, "Rango ref.: ~0.5 L/respiración × 15/min × 1,440 min.", "Baseline ref: ~0.5 L/breath × 15/min × 1,440 min.", "0.5 × 15 × 1,440", "0.5 × 15 × 1,440"),
        FermiCase("f08", FermiDomain.HUMAN_BIOLOGY, "Neuronas en el encéfalo humano", "Neurons in the adult human brain", "neurons", 8.6e10, 9.0, 13.0, "Rango ref.: orden ~8.6×10¹⁰ neuronas.", "Baseline ref: order ~8.6×10¹⁰ neurons.", "~10¹¹ orden de magnitud", "~10¹¹ order of magnitude"),
        FermiCase("f09", FermiDomain.URBAN_LOGISTICS, "Tazas de café consumidas al día en una ciudad de 1M hab.", "Coffee cups consumed daily in a 1M-person city", "cups", 1.0e6, 4.5, 7.5, "Rango ref.: ~50% adultos × ~2 tazas/día ≈ 10⁶.", "Baseline ref: ~50% adults × ~2 cups/day ≈ 10⁶.", "10⁶ × 0.5 × 2", "10⁶ × 0.5 × 2"),
        FermiCase("f10", FermiDomain.URBAN_LOGISTICS, "Viajes diarios en metro en una megaciudad (~10M)", "Daily subway rides in a ~10M megacity", "rides", 4.0e6, 5.0, 8.0, "Rango ref.: ~40% de población usando 1–2 tramos/día.", "Baseline ref: ~40% commuters riding ~1–2 trips.", "10⁷ × 0.4", "10⁷ × 0.4"),
        FermiCase("f11", FermiDomain.URBAN_LOGISTICS, "Estaciones de carga para 100k autos eléctricos (carga semanal)", "Chargers needed for 100k EVs (weekly charge)", "chargers", 1.0e4, 2.5, 5.5, "Rango ref.: ~100k autos / ~10 cargas/semana por puerto.", "Baseline ref: ~100k EVs / ~10 charges/wk per port.", "10⁵ / 10", "10⁵ / 10"),
        FermiCase("f12", FermiDomain.URBAN_LOGISTICS, "Toneladas de agua potable usadas por 1M hab. al día", "Metric tons of potable water used daily by 1M people", "tons", 1.5e5, 3.5, 6.5, "Rango ref.: ~150 L/persona/día × 10⁶ = 1.5×10⁵ m³.", "Baseline ref: ~150 L/person/day × 10⁶ = 1.5×10⁵ m³.", "10⁶ × 0.15 t", "10⁶ × 0.15 t"),
        FermiCase("f13", FermiDomain.HISTORY, "Humanos que han nacido en total (histórico)", "Total humans ever born throughout history", "people", 1.1e11, 9.0, 13.0, "Rango ref.: estimación demográfica histórica ~1.1×10¹¹.", "Baseline ref: historical demographic estimate ~1.1×10¹¹.", "~10¹¹ acumulado", "~10¹¹ cumulative"),
        FermiCase("f14", FermiDomain.HISTORY, "Días transcurridos desde el año 1500 hasta 2025", "Days elapsed from year 1500 to 2025", "days", 1.92e5, 4.0, 6.5, "Rango ref.: 525 años × 365.25 días ≈ 1.92×10⁵.", "Baseline ref: 525 yr × 365.25 d ≈ 1.92×10⁵.", "525 × 365", "525 × 365"),
        FermiCase("f15", FermiDomain.HISTORY, "Horas en un siglo completo (100 años)", "Hours in one full century (100 years)", "h", 8.76e5, 4.5, 7.5, "Rango ref.: 100 × 365.25 × 24 ≈ 8.76×10⁵ h.", "Baseline ref: 100 × 365.25 × 24 ≈ 8.76×10⁵ h.", "100 × 8,760", "100 × 8,760"),
        FermiCase("f16", FermiDomain.HISTORY, "Población mundial aproximada en el año 1800", "Approximate world population in year 1800", "people", 1.0e9, 7.5, 10.5, "Rango ref.: alrededor de ~10⁹ personas (mil millones).", "Baseline ref: roughly ~10⁹ people (1 billion).", "~10⁹ personas", "~10⁹ people"),
        FermiCase("f17", FermiDomain.MACRO_DEMOGRAPHICS, "Nacimientos globales por día en la actualidad", "Global human births per day today", "births", 3.6e5, 4.0, 7.0, "Rango ref.: ~132M/año ÷ 365 ≈ 3.6×10⁵/día.", "Baseline ref: ~132M/yr ÷ 365 ≈ 3.6×10⁵/day.", "1.3×10⁸ / 365", "1.3×10⁸ / 365"),
        FermiCase("f18", FermiDomain.MACRO_DEMOGRAPHICS, "Superficie terrestre total de continentes (km²)", "Total Earth land surface area (km²)", "km²", 1.49e8, 6.5, 9.5, "Rango ref.: ~29% de 5.1×10⁸ km² ≈ 1.49×10⁸ km².", "Baseline ref: ~29% of 5.1×10⁸ km² ≈ 1.49×10⁸ km².", "5.1×10⁸ × 0.29", "5.1×10⁸ × 0.29"),
        FermiCase("f19", FermiDomain.MACRO_DEMOGRAPHICS, "Personas cumpliendo 18 años al año globalmente", "People turning 18 globally each year", "people", 1.3e8, 6.5, 9.5, "Rango ref.: cohorte anual ~1.3×10⁸ jóvenes.", "Baseline ref: annual cohort ~1.3×10⁸.", "8×10⁹ / 60", "8×10⁹ / 60"),
        FermiCase("f20", FermiDomain.MACRO_DEMOGRAPHICS, "Número aproximado de ciudades con >1M hab.", "Approx. count of cities with >1M inhabitants", "cities", 5.5e2, 1.5, 4.0, "Rango ref.: orden ~500–600 áreas metropolitanas.", "Baseline ref: order ~500–600 metro areas.", "~550 ciudades", "~550 cities"),
        FermiCase("f21", FermiDomain.BANDWIDTH_COMPUTE, "GB necesarios para 100 horas de video 1080p (~5 Mbps)", "GB needed for 100 hours of 1080p video (~5 Mbps)", "GB", 2.25e2, 1.0, 4.0, "Rango ref.: 5 Mbps × 360,000 s ÷ 8 ≈ 225 GB.", "Baseline ref: 5 Mbps × 360,000 s ÷ 8 ≈ 225 GB.", "0.625 MB/s × 3.6×10⁵", "0.625 MB/s × 3.6×10⁵"),
        FermiCase("f22", FermiDomain.BANDWIDTH_COMPUTE, "Peticiones por segundo si 10M usuarios hacen 20/día", "Requests/sec if 10M users send 20/day", "req/s", 2.3e3, 2.0, 5.0, "Rango ref.: 2×10⁸ req ÷ 86,400 s ≈ 2.3×10³ req/s.", "Baseline ref: 2×10⁸ req ÷ 86,400 s ≈ 2.3×10³ req/s.", "2×10⁸ / 8.6×10⁴", "2×10⁸ / 8.6×10⁴"),
        FermiCase("f23", FermiDomain.BANDWIDTH_COMPUTE, "Ciclos de CPU en 1 minuto a 3 GHz (1 núcleo)", "CPU clock cycles in 1 minute at 3 GHz (1 core)", "cycles", 1.8e11, 9.0, 13.0, "Rango ref.: 3×10⁹ Hz × 60 s = 1.8×10¹¹ ciclos.", "Baseline ref: 3×10⁹ Hz × 60 s = 1.8×10¹¹ cycles.", "3×10⁹ × 60", "3×10⁹ × 60"),
        FermiCase("f24", FermiDomain.BANDWIDTH_COMPUTE, "Latencia de ida y vuelta de luz a través de 3,000 km de fibra", "Light RTT across 3,000 km of fiber (ms)", "ms", 3.0e1, 0.5, 3.0, "Rango ref.: 6,000 km ÷ 200 km/ms ≈ 30 ms.", "Baseline ref: 6,000 km ÷ 200 km/ms ≈ 30 ms.", "2×3000 / 200", "2×3000 / 200")
    )

    fun formatScientific(value: Double): String {
        if (value <= 0.0 || value.isNaN()) return "—"
        val exp = kotlin.math.floor(log10(value)).toInt()
        val mant = value / 10.0.pow(exp)
        val roundedMant = (mant * 10.0).roundToInt() / 10.0
        return if (exp in 0..4 && value >= 1.0) {
            value.roundToInt().toString()
        } else {
            "${roundedMant}×10^$exp"
        }
    }

    fun generateExamSet(count: Int = 5, seed: Long = System.currentTimeMillis()): List<FermiCase> {
        val rng = Random(seed)
        return CASE_BANK.shuffled(rng).take(count.coerceIn(1, CASE_BANK.size))
    }
}
