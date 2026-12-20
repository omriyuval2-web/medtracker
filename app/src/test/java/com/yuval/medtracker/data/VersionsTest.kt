package com.yuval.medtracker.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionsTest {
    @Test fun newerMinor() = assertTrue(Versions.isNewer("v3.24", "3.23"))
    @Test fun sameIsNotNewer() = assertFalse(Versions.isNewer("v3.23", "3.23"))
    @Test fun olderIsNotNewer() = assertFalse(Versions.isNewer("3.9", "3.23"))
    @Test fun numericNotText() = assertTrue(Versions.isNewer("3.10", "3.9"))
    @Test fun patchPart() {
        assertTrue(Versions.isNewer("3.15.1", "3.15"))
        assertFalse(Versions.isNewer("3.15", "3.15.1"))
    }
    @Test fun unreadableNeverNewer() = assertFalse(Versions.isNewer("latest", "3.23"))
    @Test fun clean() = assertEquals("3.24", Versions.clean("v3.24"))
}
