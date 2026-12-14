package com.dinilmusick.ultrstarmada.skipo

import com.dinilmusick.ultrstarmada.floks.AppUpdateBannerModel
import com.dinilmusick.ultrstarmada.floks.FloksStatusBadgeModel
import com.dinilmusick.ultrstarmada.floks.FloksStatusTone
import com.dinilmusick.ultrstarmada.floks.FloksSurfaceModel
import com.dinilmusick.ultrstarmada.floks.FloksUiCoordinator
import com.dinilmusick.ultrstarmada.floks.LuthAuthGateModel
import com.dinilmusick.ultrstarmada.frnl.ComponentState
import com.dinilmusick.ultrstarmada.frnl.FrnlThemeTokens
import com.dinilmusick.ultrstarmada.gut.GutError
import com.dinilmusick.ultrstarmada.gut.GutResult
import com.dinilmusick.ultrstarmada.gut.GutStrings
import com.dinilmusick.ultrstarmada.gut.Semver
import com.dinilmusick.ultrstarmada.kloks.AppUpdateManifest
import com.dinilmusick.ultrstarmada.kloks.AuthSessionManager
import com.dinilmusick.ultrstarmada.kloks.UpdateCheckResult
import com.dinilmusick.ultrstarmada.kloks.UpdateChecker
import com.dinilmusick.ultrstarmada.krnl.TelemetryController
import com.dinilmusick.ultrstarmada.krnl.TelemetryLevel

typealias SkipoError = GutError
typealias SkipoResult<T> = GutResult<T>

enum class SkipoPlane {
    AUTH,
    WORKSPACES,
    MAIN,
    SETTINGS
}

data class CapabilityRequirement(
    val key: String,
    val required: Boolean = true,
    val description: String = ""
)

data class SkipoRoute(
    val id: String,
    val plane: SkipoPlane,
    val title: String
)

data class SkipoManifest(
    val appId: String,
    val appName: String,
    val version: String,
    val planes: Set<SkipoPlane> = SkipoPlane.entries.toSet(),
    val capabilities: List<CapabilityRequirement> = emptyList(),
    val routes: List<SkipoRoute> = emptyList()
)

data class DriftReport(
    val isValid: Boolean,
    val missingPlanes: Set<SkipoPlane>,
    val duplicateRouteIds: Set<String>,
    val unmountedRoutePlanes: Set<SkipoPlane>,
    val duplicateCapabilityKeys: Set<String>,
    val errors: List<String>
)

object SkipoComposer {
    fun compose(manifest: SkipoManifest): SkipoResult<SkipoManifest> {
        val drift = verifyDrift(manifest)
        if (!drift.isValid) {
            return GutResult.Err(
                SkipoError("MANIFEST_DRIFT", drift.errors.joinToString("; "))
            )
        }
        return GutResult.Ok(manifest)
    }

    fun verifyDrift(manifest: SkipoManifest): DriftReport {
        val errors = mutableListOf<String>()
        if (GutStrings.isBlankOrEmpty(manifest.appId)) {
            errors.add("appId must not be blank")
        }
        if (GutStrings.isBlankOrEmpty(manifest.appName)) {
            errors.add("appName must not be blank")
        }
        if (GutStrings.isBlankOrEmpty(manifest.version)) {
            errors.add("version must not be blank")
        } else {
            when (val semverRes = Semver.parse(manifest.version)) {
                is GutResult.Err -> errors.add("version is invalid semver: ${semverRes.error.message}")
                is GutResult.Ok -> Unit
            }
        }

        val requiredPlanes = SkipoPlane.entries.toSet()
        val missingPlanes = requiredPlanes - manifest.planes
        if (missingPlanes.isNotEmpty()) {
            errors.add("Missing required planes: ${missingPlanes.joinToString(",")}")
        }

        val seenCapabilityKeys = mutableSetOf<String>()
        val duplicateCapabilityKeys = linkedSetOf<String>()
        for (cap in manifest.capabilities) {
            if (GutStrings.isBlankOrEmpty(cap.key)) {
                errors.add("Capability key must not be blank")
            } else if (!seenCapabilityKeys.add(cap.key)) {
                duplicateCapabilityKeys.add(cap.key)
            }
        }
        if (duplicateCapabilityKeys.isNotEmpty()) {
            errors.add("Duplicate capability keys: ${duplicateCapabilityKeys.joinToString(",")}")
        }

        val seenRouteIds = mutableSetOf<String>()
        val duplicateRouteIds = linkedSetOf<String>()
        val unmountedRoutePlanes = linkedSetOf<SkipoPlane>()
        for (route in manifest.routes) {
            if (GutStrings.isBlankOrEmpty(route.id)) {
                errors.add("Route id must not be blank")
            } else if (!seenRouteIds.add(route.id)) {
                duplicateRouteIds.add(route.id)
            }
            if (GutStrings.isBlankOrEmpty(route.title)) {
                errors.add("Route title must not be blank for id '${route.id}'")
            }
            if (route.plane !in manifest.planes) {
                unmountedRoutePlanes.add(route.plane)
            }
        }
        if (duplicateRouteIds.isNotEmpty()) {
            errors.add("Duplicate route IDs: ${duplicateRouteIds.joinToString(",")}")
        }
        if (unmountedRoutePlanes.isNotEmpty()) {
            errors.add("Routes reference unmounted planes: ${unmountedRoutePlanes.joinToString(",")}")
        }

        return DriftReport(
            isValid = errors.isEmpty(),
            missingPlanes = missingPlanes,
            duplicateRouteIds = duplicateRouteIds,
            unmountedRoutePlanes = unmountedRoutePlanes,
            duplicateCapabilityKeys = duplicateCapabilityKeys,
            errors = errors
        )
    }
}

data class SkipoShellContext(
    val manifest: SkipoManifest,
    val activePlane: SkipoPlane,
    val surface: FloksSurfaceModel,
    val updateResult: UpdateCheckResult
)

class SkipoRuntime(
    private val authManager: AuthSessionManager,
    private val telemetry: TelemetryController? = null
) {
    private val uiCoordinator = FloksUiCoordinator(telemetry)

    fun bootstrap(
        manifest: SkipoManifest,
        nowEpochMs: Long,
        updateManifest: AppUpdateManifest? = null,
        tokens: FrnlThemeTokens = FrnlThemeTokens.DefaultDark
    ): SkipoResult<SkipoShellContext> {
        val validManifest = when (val composed = SkipoComposer.compose(manifest)) {
            is GutResult.Err -> return composed
            is GutResult.Ok -> composed.value
        }

        val session = authManager.currentSession(nowEpochMs)
        val isAuthenticated = session != null
        val activePlane = if (isAuthenticated) SkipoPlane.MAIN else SkipoPlane.AUTH

        val updateResult: UpdateCheckResult
        val bannerState: ComponentState<AppUpdateBannerModel>
        if (updateManifest != null) {
            updateResult = UpdateChecker.check(validManifest.version, updateManifest, telemetry)
            bannerState = when (updateResult) {
                is UpdateCheckResult.OptionalUpdate -> when (
                    val banner = AppUpdateBannerModel.fromRelease(
                        currentVersion = validManifest.version,
                        latestVersion = updateResult.manifest.latestVersion,
                        downloadUrl = updateResult.manifest.downloadUrl,
                        mandatory = false
                    )
                ) {
                    is GutResult.Ok -> ComponentState.Ready(banner.value)
                    is GutResult.Err -> ComponentState.Failed(banner.error.code, banner.error.message)
                }
                is UpdateCheckResult.MandatoryUpdate -> when (
                    val banner = AppUpdateBannerModel.fromRelease(
                        currentVersion = validManifest.version,
                        latestVersion = updateResult.manifest.latestVersion,
                        downloadUrl = updateResult.manifest.downloadUrl,
                        mandatory = true
                    )
                ) {
                    is GutResult.Ok -> ComponentState.Ready(banner.value)
                    is GutResult.Err -> ComponentState.Failed(banner.error.code, banner.error.message)
                }
                is UpdateCheckResult.UpToDate -> ComponentState.Idle
                is UpdateCheckResult.InvalidManifest -> ComponentState.Failed(
                    "INVALID_UPDATE_MANIFEST", updateResult.reason
                )
            }
        } else {
            updateResult = UpdateCheckResult.UpToDate
            bannerState = ComponentState.Idle
        }

        val badge = FloksStatusBadgeModel(
            label = if (isAuthenticated) "Connected" else "Sign In Required",
            tone = if (isAuthenticated) FloksStatusTone.SUCCESS else FloksStatusTone.WARNING
        )
        val gate = LuthAuthGateModel(
            title = validManifest.appName,
            subtitle = if (isAuthenticated) "Workspace Ready" else "Authenticate to continue",
            isAuthenticated = isAuthenticated,
            accountLabel = session?.accountId
        )

        val surface = when (
            val surfaceRes = uiCoordinator.buildSurface(
                scopeId = validManifest.appId,
                tokens = tokens,
                statusBadge = badge,
                authGate = gate,
                updateBannerState = bannerState
            )
        ) {
            is GutResult.Err -> return surfaceRes
            is GutResult.Ok -> surfaceRes.value
        }

        telemetry?.record(
            event = "skipo.runtime.bootstrapped",
            requiredLevel = TelemetryLevel.STANDARD,
            attributes = mapOf(
                "appId" to validManifest.appId,
                "activePlane" to activePlane.name
            )
        )

        return GutResult.Ok(
            SkipoShellContext(
                manifest = validManifest,
                activePlane = activePlane,
                surface = surface,
                updateResult = updateResult
            )
        )
    }
}
