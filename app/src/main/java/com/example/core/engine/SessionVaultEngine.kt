package com.example.core.engine

/**
 * Pure Kotlin JVM Post-Mortem History Vault engine (0 android.*, 0 org.json.*).
 * Combines cognitive sessions and STEM calibration records into a unified filterable/sortable vault
 * without mixing STEM metrics into Global AXON cognitive EMA%.
 */
enum class VaultFilter(val labelEs: String, val labelEn: String) {
    ALL("Todos", "All"),
    COGNITIVE("Cognitivo", "Cognitive"),
    STEM("STEM", "STEM"),
    BLIND_SPOT("Puntos Ciegos", "Blind Spots");

    fun label(isSpanish: Boolean): String = if (isSpanish) labelEs else labelEn
}

enum class VaultSort(val labelEs: String, val labelEn: String) {
    NEWEST("Reciente", "Newest"),
    WORST_BRIER("Peor Brier", "Worst Brier"),
    SLOWEST_RT("Mayor RT", "Slowest RT");

    fun label(isSpanish: Boolean): String = if (isSpanish) labelEs else labelEn
}

enum class VaultEntryKind {
    COGNITIVE,
    STEM
}

data class VaultEntry(
    val id: String,
    val kind: VaultEntryKind,
    val moduleId: String,
    val conceptTag: String? = null,
    val timestampMs: Long,
    val accuracyPercent: Double,
    val meanReactionMs: Int? = null,
    val confidence: Double? = null,
    val brierPenalty: Double? = null,
    val isBlindSpot: Boolean = false,
    val context: SessionContext? = null,
    val replaySeed: Long? = null,
    val postMortem: String = "",
    val recordId: String? = null
)

object SessionVaultEngine {

    fun buildEntries(
        sessions: List<SessionResult>,
        calibrationRecords: List<CalibrationRecord>
    ): List<VaultEntry> {
        val out = ArrayList<VaultEntry>(sessions.size + calibrationRecords.size)
        sessions.forEachIndexed { idx, s ->
            out.add(
                VaultEntry(
                    id = "cog_${s.moduleId}_${s.timestampMs}_$idx",
                    kind = VaultEntryKind.COGNITIVE,
                    moduleId = s.moduleId,
                    conceptTag = s.domain.code,
                    timestampMs = s.timestampMs,
                    accuracyPercent = s.accuracyPercent.coerceIn(0.0, 100.0),
                    meanReactionMs = s.meanReactionMs,
                    confidence = null,
                    brierPenalty = null,
                    isBlindSpot = false,
                    context = s.context,
                    replaySeed = null,
                    postMortem = s.postMortem,
                    recordId = null
                )
            )
        }
        calibrationRecords.forEachIndexed { idx, c ->
            val conf = c.clampedConfidence
            val blindSpot = !c.correct && conf >= CalibrationEngine.BLIND_SPOT_THRESHOLD
            out.add(
                VaultEntry(
                    id = "stem_${c.id}_$idx",
                    kind = VaultEntryKind.STEM,
                    moduleId = c.moduleId,
                    conceptTag = c.conceptTag,
                    timestampMs = c.timestampMs,
                    accuracyPercent = if (c.correct) 100.0 else 0.0,
                    meanReactionMs = null,
                    confidence = conf,
                    brierPenalty = c.brierPenalty,
                    isBlindSpot = blindSpot,
                    context = c.context,
                    replaySeed = c.replaySeed,
                    postMortem = c.postMortem,
                    recordId = c.id
                )
            )
        }
        return out
    }

    fun filterAndSort(
        entries: List<VaultEntry>,
        filter: VaultFilter,
        query: String,
        sort: VaultSort
    ): List<VaultEntry> {
        val q = query.trim().lowercase()
        val filtered = entries.filter { entry ->
            val matchesFilter = when (filter) {
                VaultFilter.ALL -> true
                VaultFilter.COGNITIVE -> entry.kind == VaultEntryKind.COGNITIVE
                VaultFilter.STEM -> entry.kind == VaultEntryKind.STEM
                VaultFilter.BLIND_SPOT -> entry.isBlindSpot
            }
            if (!matchesFilter) return@filter false
            if (q.isEmpty()) return@filter true
            entry.moduleId.lowercase().contains(q) ||
                (entry.conceptTag?.lowercase()?.contains(q) == true) ||
                entry.postMortem.lowercase().contains(q)
        }

        return when (sort) {
            VaultSort.NEWEST -> filtered.sortedByDescending { it.timestampMs }
            VaultSort.WORST_BRIER -> filtered.sortedWith(
                compareByDescending<VaultEntry> { it.brierPenalty ?: -1.0 }
                    .thenByDescending { it.timestampMs }
            )
            VaultSort.SLOWEST_RT -> filtered.sortedWith(
                compareByDescending<VaultEntry> { it.meanReactionMs ?: -1 }
                    .thenByDescending { it.timestampMs }
            )
        }
    }
}
