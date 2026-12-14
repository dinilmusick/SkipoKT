package com.dinilmusick.ultrstarmada.skipo

import com.dinilmusick.ultrstarmada.floks.AppUpdateBannerModel
import com.dinilmusick.ultrstarmada.frnl.ComponentState
import com.dinilmusick.ultrstarmada.frnl.FrnlThemeTokens
import com.dinilmusick.ultrstarmada.gut.GutResult
import com.dinilmusick.ultrstarmada.kloks.AppUpdateManifest
import com.dinilmusick.ultrstarmada.kloks.AuthSession
import com.dinilmusick.ultrstarmada.kloks.AuthSessionManager
import com.dinilmusick.ultrstarmada.kloks.InMemoryKeyValueStore
import com.dinilmusick.ultrstarmada.kloks.UpdateCheckResult
import com.dinilmusick.ultrstarmada.krnl.TelemetryController
import com.dinilmusick.ultrstarmada.krnl.TelemetryLevel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SkipoTest {
    @Test
    fun skipoComposerValidatesCompleteManifest() {
        val manifest = SkipoManifest(
            appId = "com.dinilmusick.ataxremote",
            appName = "ATAX Remote",
            version = "0.2.0",
            capabilities = listOf(
                CapabilityRequirement("telemetry.standard", required = true),
                CapabilityRequirement("auth.session", required = true)
            ),
            routes = listOf(
                SkipoRoute("auth.login", SkipoPlane.AUTH, "Login"),
                SkipoRoute("main.home", SkipoPlane.MAIN, "Home")
            )
        )
        assertTrue(SkipoComposer.compose(manifest) is GutResult.Ok)
    }

    @Test
    fun verifyDriftCatchesMissingPlanesInvalidSemverAndDuplicateKeys() {
        val broken = SkipoManifest(
            appId = "app.test",
            appName = "Test",
            version = "invalid-semver",
            planes = setOf(SkipoPlane.AUTH, SkipoPlane.MAIN),
            capabilities = listOf(
                CapabilityRequirement("cap.a"),
                CapabilityRequirement("cap.a")
            ),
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
        assertTrue("cap.a" in report.duplicateCapabilityKeys)
        assertTrue(report.errors.any { "semver" in it })
    }

    @Test
    fun skipoRuntimeBootstrapsFullStack() {
        val telemetry = TelemetryController(TelemetryLevel.STANDARD)
        val store = InMemoryKeyValueStore()
        val authManager = AuthSessionManager(store, telemetry)
        val runtime = SkipoRuntime(authManager, telemetry)

        val manifest = SkipoManifest(
            appId = "com.dinilmusick.skipo.demo",
            appName = "Skipo Demo",
            version = "1.0.0",
            routes = listOf(
                SkipoRoute("auth.login", SkipoPlane.AUTH, "Login"),
                SkipoRoute("main.home", SkipoPlane.MAIN, "Home")
            )
        )
        val updateManifest = AppUpdateManifest(
            latestVersion = "1.2.0",
            minSupportedVersion = "1.0.0",
            downloadUrl = "https://example.com/skipo-demo.apk"
        )

        val unauthCtx = (runtime.bootstrap(manifest, nowEpochMs = 1000L, updateManifest = updateManifest) as GutResult.Ok).value
        assertEquals(SkipoPlane.AUTH, unauthCtx.activePlane)
        assertFalse(unauthCtx.surface.authGate.isAuthenticated)
        assertEquals(UpdateCheckResult.OptionalUpdate(updateManifest), unauthCtx.updateResult)
        val bannerState = unauthCtx.surface.updateBannerState as ComponentState.Ready<AppUpdateBannerModel>
        assertEquals("1.2.0", bannerState.value.latestVersion)
        assertFalse(bannerState.value.mandatory)

        authManager.saveSession(AuthSession("tok-1", "acct-42", 5000L))
        val authCtx = (runtime.bootstrap(manifest, nowEpochMs = 2000L, updateManifest = updateManifest, tokens = FrnlThemeTokens.DefaultLight) as GutResult.Ok).value
        assertEquals(SkipoPlane.MAIN, authCtx.activePlane)
        assertTrue(authCtx.surface.authGate.isAuthenticated)
        assertEquals("acct-42", authCtx.surface.authGate.accountLabel)
        assertEquals(FrnlThemeTokens.DefaultLight, authCtx.surface.scope.tokens)
    }
}
