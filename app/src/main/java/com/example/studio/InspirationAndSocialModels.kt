package com.example.studio

data class InspirationPin(
    val id: String,
    val imagePath: String,
    val title: String,
    val styleVibe: String = "Editorial",
    val notes: String = "",
    val matchedGarmentIds: List<String> = emptyList(),
    val createdAtMillis: Long = System.currentTimeMillis(),
)

data class FriendStyledLook(
    val id: String,
    val stylistName: String,
    val outfitTitle: String,
    val stylingNote: String = "",
    val garmentIds: List<String> = emptyList(),
    val isFavorite: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis(),
)

data class VirtualSelfieAllowance(
    val usedThisMonth: Int = 0,
    val monthlyLimit: Int = 50,
    val monthKey: String = "",
) {
    val remaining: Int
        get() = (monthlyLimit - usedThisMonth).coerceAtLeast(0)

    val hasRemaining: Boolean
        get() = remaining > 0
}

data class StudioHubUiState(
    val inspirationPins: List<InspirationPin> = emptyList(),
    val friendStyledLooks: List<FriendStyledLook> = emptyList(),
    val virtualSelfieAllowance: VirtualSelfieAllowance = VirtualSelfieAllowance(),
    val isMatchingInspirationId: String? = null,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
)
