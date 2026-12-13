package com.dinilmusick.ultrstarmada.skipo

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SkipoTest {
    @Test
    fun `SkipoComposer validates complete manifest`() {
        val manifest = SkipoManifest(
            appId = "com.dinilmusick.ataxremote",
            appName = "ATAX Remote",
            version = "0.1.0",
            routes = listOf(
                SkipoRoute("auth.login", SkipoPlane.AUTH, "Login"),
                SkipoRoute("main.home", SkipoPlane.MAIN, "Home")
            )
        )
        assertTrue(SkipoComposer.compose(manifest) is SkipoResult.Ok)
    }

    @Test
    fun `verifyDrift catches missing planes and duplicate route IDs`() {
        val broken = SkipoManifest(
            appId = "app.test",
            appName = "Test",
            version = "0.1.0",
            planes = setOf(SkipoPlane.AUTH, SkipoPlane.MAIN),
            routes = listOf(
                SkipoRoute("dup", SkipoPlane.MAIN, "One"),
                SkipoRoute("dup", SkipoPlane.SETTINGS, "Two")
            )
        )
        val report = SkipoComposer.verifyDrift(broken)
        assertFalse(report.isValid)
        assertTrue(SkipoPlane.WORKSPACES in report.missingPlanes)
        assertTrue("dup" in report.duplicateRouteIds)
        assertTrue(SkipoPlane.SETTINGS in report.unmountedRoutePlanes)
    }
}
