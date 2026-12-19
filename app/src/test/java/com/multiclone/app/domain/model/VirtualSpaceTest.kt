package com.multiclone.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class VirtualSpaceTest {
    @Test
    fun eachNewSpaceHasAnIndependentInstallTarget() {
        val spaces = List(3) { VirtualSpace.newPackage() }
        assertEquals(3, spaces.distinct().size)
        spaces.forEachIndexed { index, target ->
            assertNull(CloneConfig("org.example.app", target, "공간", index + 1, virtual = true).validate())
        }
    }

    @Test
    fun ordinaryCloneCannotOverwriteAnExistingSpace() {
        val config = CloneConfig("org.example.app", VirtualSpace.newPackage(), "앱", 1)
        assertNotNull(config.validate())
        assertFalse(VirtualSpace.isInstance("com.multiclone.instance.video"))
        assertNull(config.copy(targetPackageName = "org.example.app.mc1").validate())
    }

    @Test
    fun rejectsNestedSpacesAndCustomPackageTargets() {
        val config = CloneConfig(VirtualSpace.newPackage(), VirtualSpace.newPackage(), "공간", 1, true)
        assertNotNull(config.validate())
        assertNotNull(config.copy(sourcePackageName = "org.example.app", targetPackageName = "org.example.other").validate())
    }
}
