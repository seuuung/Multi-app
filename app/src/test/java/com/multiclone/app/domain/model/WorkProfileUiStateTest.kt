package com.multiclone.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class WorkProfileUiStateTest {

    @Test
    fun resolvesAllFourWorkProfileModesCorrectly() {
        assertEquals(
            WorkProfileMode.NONE,
            WorkProfileUiState.resolveMode(
                isProfileOwnerNow = false,
                hasSecondaryWorkProfile = false,
                isWorkProfileOwnedBySelf = false
            )
        )
        assertEquals(
            WorkProfileMode.OWNED_BY_MULTICLONE_INSIDE_WORK,
            WorkProfileUiState.resolveMode(
                isProfileOwnerNow = true,
                hasSecondaryWorkProfile = false,
                isWorkProfileOwnedBySelf = false
            )
        )
        assertEquals(
            WorkProfileMode.OWNED_BY_MULTICLONE_FROM_PERSONAL,
            WorkProfileUiState.resolveMode(
                isProfileOwnerNow = false,
                hasSecondaryWorkProfile = true,
                isWorkProfileOwnedBySelf = true
            )
        )
        assertEquals(
            WorkProfileMode.EXTERNAL_WORK_PROFILE,
            WorkProfileUiState.resolveMode(
                isProfileOwnerNow = false,
                hasSecondaryWorkProfile = true,
                isWorkProfileOwnedBySelf = false
            )
        )
    }
}
