package com.example

import com.example.data.model.DistroCatalog
import com.example.data.model.LinuxPackageCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShellEngineUnitTest {

    @Test
    fun `distro catalog contains distinct distributions`() {
        val ids = DistroCatalog.templates.map { it.id }
        assertEquals(ids.size, ids.distinct().size)
        assertTrue(ids.contains("ubuntu-24.04"))
        assertTrue(ids.contains("alpine-3.20"))
        assertTrue(ids.contains("debian-12"))
        assertTrue(ids.contains("kali-2024"))
        assertTrue(ids.contains("arch-arm"))
        assertTrue(ids.contains("fedora-41"))
    }

    @Test
    fun `package catalog resolves default distro packages`() {
        DistroCatalog.templates.forEach { tpl ->
            tpl.defaultPackages.forEach { pkg ->
                assertNotNull("Missing package $pkg for ${tpl.id}", LinuxPackageCatalog.findByName(pkg))
            }
        }
    }
}
