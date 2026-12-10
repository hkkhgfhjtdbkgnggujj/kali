package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.DistroInstanceEntity
import com.example.data.local.InstalledPackageEntity
import com.example.engine.LinuxShellEngine
import com.example.engine.RootFsManager
import com.example.engine.ShellSideEffect
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read app name from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("TuxBox", appName)
    }

    @Test
    fun `rootfs and shell engine execute commands and persist files`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val rootFs = RootFsManager(context)
        val engine = LinuxShellEngine(context, rootFs)

        val instance = DistroInstanceEntity(
            id = "test_ubu",
            templateId = "ubuntu-24.04",
            name = "Ubuntu Test",
            distroName = "Ubuntu",
            version = "24.04 LTS",
            codename = "Noble Numbat",
            packageManager = "apt",
            architecture = "aarch64",
            hostname = "ubuntu-test",
            username = "ubuntu",
            ramLimitMb = 1024,
            cpuCores = 2,
            storageLimitMb = 2048,
            accentHex = 0xFFE95420,
            badgeCode = "UBU"
        )
        val pkgs = listOf(
            InstalledPackageEntity("test_ubu", "bash", "5.2", 1800)
        )
        rootFs.initializeRootFs(instance, pkgs)
        val env = engine.defaultEnv(instance)

        val res1 = engine.execute(
            rawCommand = "mkdir work && cd work && echo \"hello linux\" > note.txt",
            instance = instance,
            cwd = "/home/ubuntu",
            env = env,
            installedPackages = pkgs,
            history = emptyList()
        )
        assertEquals("/home/ubuntu/work", res1.newCwd)

        val res2 = engine.execute(
            rawCommand = "cat note.txt | grep hello",
            instance = instance,
            cwd = res1.newCwd,
            env = res1.updatedEnv,
            installedPackages = pkgs,
            history = emptyList()
        )
        assertTrue(res2.lines.any { it.text.contains("hello linux") })

        val res3 = engine.execute(
            rawCommand = "apt install git",
            instance = instance,
            cwd = res2.newCwd,
            env = res2.updatedEnv,
            installedPackages = pkgs,
            history = emptyList()
        )
        assertTrue(res3.sideEffects.any { it == ShellSideEffect.InstallPackage("git") })

        rootFs.deleteDistroStorage("test_ubu")
    }
}
