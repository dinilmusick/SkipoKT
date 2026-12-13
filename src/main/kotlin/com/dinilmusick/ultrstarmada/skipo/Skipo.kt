package com.dinilmusick.ultrstarmada.skipo

data class SkipoError(
    val code: String,
    val message: String
)

sealed class SkipoResult<out T> {
    data class Ok<T>(val value: T) : SkipoResult<T>()
    data class Err(val error: SkipoError) : SkipoResult<Nothing>()
}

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
    val errors: List<String>
)

object SkipoComposer {
    fun compose(manifest: SkipoManifest): SkipoResult<SkipoManifest> {
        val drift = verifyDrift(manifest)
        if (!drift.isValid) {
            return SkipoResult.Err(
                SkipoError("MANIFEST_DRIFT", drift.errors.joinToString("; "))
            )
        }
        return SkipoResult.Ok(manifest)
    }

    fun verifyDrift(manifest: SkipoManifest): DriftReport {
        val errors = mutableListOf<String>()
        if (manifest.appId.isBlank()) {
            errors.add("appId must not be blank")
        }
        if (manifest.appName.isBlank()) {
            errors.add("appName must not be blank")
        }
        if (manifest.version.isBlank()) {
            errors.add("version must not be blank")
        }

        val requiredPlanes = SkipoPlane.entries.toSet()
        val missingPlanes = requiredPlanes - manifest.planes
        if (missingPlanes.isNotEmpty()) {
            errors.add("Missing required planes: ${missingPlanes.joinToString(",")}")
        }

        val seenRouteIds = mutableSetOf<String>()
        val duplicateRouteIds = linkedSetOf<String>()
        val unmountedRoutePlanes = linkedSetOf<SkipoPlane>()
        for (route in manifest.routes) {
            if (!seenRouteIds.add(route.id)) {
                duplicateRouteIds.add(route.id)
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
            errors = errors
        )
    }
}
