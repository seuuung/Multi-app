package com.multiclone.app.engine.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleaseVersionComparatorTest {

    @Test
    fun comparesNumericVersionsCorrectly() {
        assertTrue(ReleaseVersionComparator.isNewer("v1.0.1", "1.0.0"))
        assertTrue(ReleaseVersionComparator.isNewer("v1.0.10", "1.0.2"))
        assertTrue(ReleaseVersionComparator.isNewer("2.0.0", "1.9.9"))
        assertFalse(ReleaseVersionComparator.isNewer("v1.0.0", "1.0.0"))
        assertFalse(ReleaseVersionComparator.isNewer("1.0.0", "1.0.1"))
    }

    @Test
    fun comparesPreReleaseVersionsCorrectly() {
        assertTrue(ReleaseVersionComparator.isNewer("1.1.0", "1.1.0-beta.1"))
        assertFalse(ReleaseVersionComparator.isNewer("1.1.0-beta.1", "1.1.0"))
        assertTrue(ReleaseVersionComparator.isNewer("1.1.0-rc.2", "1.1.0-rc.1"))
        assertTrue(ReleaseVersionComparator.isNewer("1.1.0-rc.1", "1.1.0-beta.9"))
    }

    @Test
    fun normalizesTagPrefix() {
        assertEquals("1.2.3", ReleaseVersionComparator.normalizeTag("v1.2.3"))
        assertEquals("1.2.3", ReleaseVersionComparator.normalizeTag(" V1.2.3 "))
    }
}
