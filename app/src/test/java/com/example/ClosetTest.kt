package com.example

import com.example.camera.*
import org.junit.Assert.*
import org.junit.Test

class ClosetTest {
    @Test fun multiWordSearchRespectsLaundryAndCategory() {
        val shirt = CapturedGarmentPhoto("one", "", ClothingCategory.TOP, 11, color = "Cobalt blue", fabric = "linen")
        val other = shirt.copy(id = "two", inLaundry = true)
        val pants = shirt.copy(id = "three", category = ClothingCategory.BOTTOM)
        val state = ClothingCameraUiState(
            savedPhotos = listOf(shirt, other, pants), hideLaundryItems = true,
            searchQuery = " LINEN  blue ", activeFilterCategory = ClothingCategory.TOP,
        )
        assertEquals(listOf(shirt), state.filteredPhotos)
        assertTrue(state.copy(searchQuery = "wool").filteredPhotos.isEmpty())
    }
}
