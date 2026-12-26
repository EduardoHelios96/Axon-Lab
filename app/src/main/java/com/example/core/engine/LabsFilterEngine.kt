package com.example.core.engine

/**
 * Pure JVM Labs filter, status badge, and priority sorting engine (zero android.* imports).
 * Maps all 11 isolated STEM labs to multi-tag categories without touching Cognitive EMA%.
 */
enum class LabCategory(val labelEs: String, val labelEn: String) {
    ALL("Todos", "All"),
    SCI_ENG("Ciencia/Ing", "Sci/Eng"),
    BIO_MED("Bio/Med", "Bio/Med"),
    LOGIC_STRATEGY("Lógica/Estrategia", "Logic/Strategy");

    fun label(isSpanish: Boolean): String = if (isSpanish) labelEs else labelEn
}

enum class LabStatus(val priorityOrder: Int, val labelEs: String, val labelEn: String) {
    BLIND_SPOT(0, "Punto Ciego", "Blind Spot"),
    DUE(1, "Pendiente", "Due"),
    ACTIVE(2, "Activo", "Active"),
    RETIRED(3, "Retirado", "Retired");

    fun label(isSpanish: Boolean, retiredDays: Int = 0): String = when (this) {
        RETIRED -> if (retiredDays > 0) {
            if (isSpanish) "Retirado ${retiredDays}d" else "Retired ${retiredDays}d"
        } else {
            if (isSpanish) labelEs else labelEn
        }
        else -> if (isSpanish) labelEs else labelEn
    }
}

enum class LabSortMode(val labelEs: String, val labelEn: String) {
    PRIORITY("Prioridad", "Priority"),
    ALPHA("A–Z", "A–Z");

    fun label(isSpanish: Boolean): String = if (isSpanish) labelEs else labelEn
}

data class LabFilterItem(
    val labId: StemLabId,
    val titleEs: String,
    val titleEn: String,
    val accuracyPercent: Double,
    val examSessions: Int,
    val status: LabStatus,
    val retiredDays: Int = 0,
    val paradoxReady: Boolean = false,
    val mutatorActive: Boolean = false,
    val categories: Set<LabCategory> = LabsFilterEngine.categoriesFor(labId)
) {
    fun title(isSpanish: Boolean): String = if (isSpanish) titleEs else titleEn
}

object LabsFilterEngine {

    const val MASTERY_THRESHOLD_PERCENT: Double = 85.0

    private val categoryMap: Map<StemLabId, Set<LabCategory>> = mapOf(
        StemLabId.BOOLE to setOf(LabCategory.SCI_ENG, LabCategory.LOGIC_STRATEGY),
        StemLabId.OPTIK to setOf(LabCategory.SCI_ENG),
        StemLabId.MATRIX to setOf(LabCategory.SCI_ENG),
        StemLabId.STOICH to setOf(LabCategory.SCI_ENG),
        StemLabId.TRUSS to setOf(LabCategory.SCI_ENG),
        StemLabId.FERMI to setOf(LabCategory.SCI_ENG, LabCategory.LOGIC_STRATEGY),
        StemLabId.PHYSIO to setOf(LabCategory.BIO_MED),
        StemLabId.BAYES to setOf(LabCategory.BIO_MED, LabCategory.LOGIC_STRATEGY),
        StemLabId.GAME_THEORY to setOf(LabCategory.LOGIC_STRATEGY),
        StemLabId.ACH to setOf(LabCategory.LOGIC_STRATEGY),
        StemLabId.DIALECTICA to setOf(LabCategory.LOGIC_STRATEGY),
        StemLabId.SHANNON to setOf(LabCategory.SCI_ENG, LabCategory.LOGIC_STRATEGY),
        StemLabId.GRAPH to setOf(LabCategory.SCI_ENG, LabCategory.LOGIC_STRATEGY),
        StemLabId.DYN_SYS to setOf(LabCategory.SCI_ENG),
        StemLabId.SIGNALS to setOf(LabCategory.SCI_ENG)
    )

    fun categoriesFor(labId: StemLabId): Set<LabCategory> =
        categoryMap[labId].orEmpty()

    fun buildItems(
        progressList: List<StemLabProgress>,
        masteryStates: Map<String, MasteryState>,
        calibrationRecords: List<CalibrationRecord>,
        nowMs: Long
    ): List<LabFilterItem> {
        val progressByLab = progressList.associateBy { it.labId }
        val blindSpotsByModule = CalibrationEngine.extractBlindSpots(calibrationRecords)
            .groupBy { it.moduleId }

        return StemLabId.entries.map { labId ->
            val prog = progressByLab[labId]
            val acc = (prog?.accuracyPercent ?: 0.0).coerceIn(0.0, 100.0)
            val sessions = (prog?.examSessions ?: 0).coerceAtLeast(0)
            val statesForLab = masteryStates.values.filter { it.moduleId == labId.registryId }
            val blindSpotsForLab = blindSpotsByModule[labId.registryId].orEmpty()

            val hasActiveBlindSpot = statesForLab.any { it.hadBlindSpotMiss } ||
                blindSpotsForLab.any { bs ->
                    val state = masteryStates[MasteryScheduler.keyFor(bs.moduleId, bs.conceptTag)]
                    state == null || !state.isRetired(nowMs)
                }

            val isDue = statesForLab.any { it.isDue(nowMs) }
            val isRetired = statesForLab.isNotEmpty() && statesForLab.all { it.isRetired(nowMs) }
            val retiredDays = if (isRetired) statesForLab.minOf { it.intervalDays } else 0

            val status = when {
                hasActiveBlindSpot -> LabStatus.BLIND_SPOT
                isDue -> LabStatus.DUE
                isRetired -> LabStatus.RETIRED
                else -> LabStatus.ACTIVE
            }

            val highMastery = sessions > 0 && acc >= MASTERY_THRESHOLD_PERCENT
            LabFilterItem(
                labId = labId,
                titleEs = labId.titleEs,
                titleEn = labId.titleEn,
                accuracyPercent = acc,
                examSessions = sessions,
                status = status,
                retiredDays = retiredDays,
                paradoxReady = highMastery,
                mutatorActive = highMastery,
                categories = categoriesFor(labId)
            )
        }
    }

    fun filterAndSort(
        items: List<LabFilterItem>,
        category: LabCategory,
        hideRetired: Boolean,
        sortMode: LabSortMode,
        isSpanish: Boolean = true
    ): List<LabFilterItem> {
        val filtered = items.filter { item ->
            val matchesCat = category == LabCategory.ALL || category in item.categories
            val matchesRetired = !hideRetired || item.status != LabStatus.RETIRED
            matchesCat && matchesRetired
        }
        return when (sortMode) {
            LabSortMode.PRIORITY -> filtered.sortedWith(
                compareBy<LabFilterItem> { it.status.priorityOrder }
                    .thenBy { it.accuracyPercent }
                    .thenBy { it.title(isSpanish).lowercase() }
            )
            LabSortMode.ALPHA -> filtered.sortedBy { it.title(isSpanish).lowercase() }
        }
    }
}
