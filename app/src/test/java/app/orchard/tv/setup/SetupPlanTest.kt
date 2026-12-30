package app.orchard.tv.setup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SetupPlanTest {
    private val pkg = "io.github.kyomomoxia.momotv"
    private fun plan(sdk: Int, xiaomi: Boolean = true, home: Boolean = true) =
        SetupPlan.steps(pkg, "$pkg/app.orchard.tv.MainActivity", "$pkg/app.orchard.tv.guard.RevivalListener", sdk, xiaomi, home)
    private fun List<SetupPlan.Step>.has(text: String) = any { text in it.command }

    @Test fun onlyTheGuardGrantIsRequired() {
        for (sdk in 21..36) assertEquals(listOf("pm grant $pkg android.permission.WRITE_SECURE_SETTINGS"), plan(sdk).filter { it.required }.map { it.command })
    }

    @Test fun xiaomiKeepsItsDefaultHome() {
        for (sdk in 21..36) assertFalse(plan(sdk, xiaomi = true).run { has("HOME") || has("set-home-activity") })
    }

    @Test fun othersGetItTheWayTheirAndroidKnows() {
        assertTrue(plan(34, xiaomi = false).has("cmd role add-role-holder"))
        assertTrue(plan(28, xiaomi = false).has("cmd package set-home-activity"))
        assertTrue(plan(23, xiaomi = false).has("pm set-home-activity"))
        assertFalse(plan(22, xiaomi = false).has("set-home-activity"))
        assertFalse(plan(34, xiaomi = false, home = false).has("role"))
    }

    @Test fun oldAndroidHasNoCmd() {
        for (sdk in 21..23) assertFalse(plan(sdk, xiaomi = false).any { it.command.startsWith("cmd ") })
    }

    @Test fun touchesNoOtherPackage() {
        for (sdk in 21..36) for (x in listOf(true, false)) assertTrue(plan(sdk, x).all { pkg in it.command })
        for (sdk in 21..36) assertFalse(plan(sdk, false).run { has("pm disable") || has("uninstall") || has("settings put") })
    }

    @Test fun nothingElseGetsIntoTheShell() {
        assertThrows(IllegalArgumentException::class.java) { SetupPlan.steps("a; reboot", "a/b", "a/c", 30, true, true) }
    }
}
