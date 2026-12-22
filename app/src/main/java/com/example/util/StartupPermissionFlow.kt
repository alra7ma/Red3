package com.example.util

enum class StartupPermissionStep {
    BATTERY,
    OVERLAY,
    UNUSED_RESTRICTIONS,
}

/**
 * Determines the next missing critical permission dialog/screen to launch automatically
 * at app startup in the safest order:
 * 1. Battery optimization exemption (direct in-app system dialog)
 * 2. Display over other apps (enables reliable auto-return on Android 10+)
 * 3. Unused app restrictions (guides the user to disable pause-when-unused in App Info)
 */
object StartupPermissionFlow {

    fun nextStep(
        isIgnoringBatteryOptimizations: Boolean,
        hasOverlayPermission: Boolean,
        isUnusedAppRestrictionsSupported: Boolean,
        isUnusedAppRestrictionsDisabled: Boolean,
        alreadyPrompted: Set<StartupPermissionStep>,
    ): StartupPermissionStep? = when {
        !isIgnoringBatteryOptimizations && StartupPermissionStep.BATTERY !in alreadyPrompted ->
            StartupPermissionStep.BATTERY
        !hasOverlayPermission && StartupPermissionStep.OVERLAY !in alreadyPrompted ->
            StartupPermissionStep.OVERLAY
        isUnusedAppRestrictionsSupported &&
            !isUnusedAppRestrictionsDisabled &&
            StartupPermissionStep.UNUSED_RESTRICTIONS !in alreadyPrompted ->
            StartupPermissionStep.UNUSED_RESTRICTIONS
        else -> null
    }

    fun shouldShowOnboardingDialog(
        initialAutoRestoreCompleted: Boolean,
        checkedDirectBackupAccess: Boolean,
        freshInstallImportCheckCompleted: Boolean,
        showBackupFolderSetupDialog: Boolean,
        pendingFolderPickerForImport: Boolean,
        pendingImportAllAfterFolderPick: Boolean,
        isImportingAllBackups: Boolean,
        hasPendingBackupPreview: Boolean,
        hasCompletedOnboarding: Boolean,
    ): Boolean =
        initialAutoRestoreCompleted &&
            checkedDirectBackupAccess &&
            freshInstallImportCheckCompleted &&
            !showBackupFolderSetupDialog &&
            !pendingFolderPickerForImport &&
            !pendingImportAllAfterFolderPick &&
            !isImportingAllBackups &&
            !hasPendingBackupPreview &&
            !hasCompletedOnboarding
}
