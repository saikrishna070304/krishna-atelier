package com.example.packing

object PackingOptions {
    val climates: List<String> = listOf(
        "Warm & Sunny",
        "Mild & Breezy",
        "Cool & Layered",
        "Cold Winter",
        "Rainy & Humid",
        "Mixed Forecast",
    )

    val activities: List<String> = listOf(
        "Business",
        "Sightseeing",
        "Fine Dining",
        "Casual Cafe",
        "Nightlife",
        "Active / Walk",
        "Beach / Resort",
    )
}

data class PackedGarmentEntry(
    val garmentId: String,
    val packingReason: String,
    val isPacked: Boolean = false,
)

data class TripOutfitDayPlan(
    val dayLabel: String,
    val activity: String,
    val outfitTitle: String,
    val garmentIds: List<String>,
)

data class PackingPlan(
    val id: String,
    val destination: String,
    val days: Int,
    val climate: String,
    val activities: List<String>,
    val capsuleSummary: String,
    val items: List<PackedGarmentEntry>,
    val dayPlans: List<TripOutfitDayPlan>,
    val missingEssentials: List<String>,
    val packingTips: List<String>,
    val createdAtMillis: Long = System.currentTimeMillis(),
) {
    val packedCount: Int
        get() = items.count { it.isPacked }
}

sealed interface PackingGenerationState {
    data object Idle : PackingGenerationState
    data object Loading : PackingGenerationState
    data class Error(val message: String) : PackingGenerationState
}

data class PackingPlannerUiState(
    val route: String = "Offline",
    val startOffset: Int = 0,
    val destination: String = "",
    val tripDays: Int = 4,
    val selectedClimate: String = PackingOptions.climates[1],
    val selectedActivities: Set<String> = setOf("Sightseeing", "Fine Dining"),
    val notes: String = "",
    val generationState: PackingGenerationState = PackingGenerationState.Idle,
    val savedPlans: List<PackingPlan> = emptyList(),
    val activePlanId: String? = null,
    val showBuilderForm: Boolean = true,
) {
    val activePlan: PackingPlan?
        get() = savedPlans.firstOrNull { it.id == activePlanId } ?: savedPlans.firstOrNull()
}
