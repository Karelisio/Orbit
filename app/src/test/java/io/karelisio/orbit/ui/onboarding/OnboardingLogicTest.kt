package io.karelisio.orbit.ui.onboarding

import io.karelisio.orbit.ui.components.PermissionStatus
import io.karelisio.orbit.ui.onboarding.OnboardingPage.BATTERY
import io.karelisio.orbit.ui.onboarding.OnboardingPage.EXACT_ALARMS
import io.karelisio.orbit.ui.onboarding.OnboardingPage.INSTALL
import io.karelisio.orbit.ui.onboarding.OnboardingPage.NOTIFICATIONS
import io.karelisio.orbit.ui.onboarding.OnboardingPage.PAIRING
import io.karelisio.orbit.ui.onboarding.OnboardingPage.READY
import io.karelisio.orbit.ui.onboarding.OnboardingPage.WELCOME
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OnboardingLogicTest {
    @Test
    fun onlyForFreshInstall() {
        assertTrue(shouldShowOnboarding(sessionAtLaunch = false, migratedFromCapacitor = false, onboardingDone = false))
        assertFalse(shouldShowOnboarding(sessionAtLaunch = true, migratedFromCapacitor = false, onboardingDone = false))
        assertFalse(shouldShowOnboarding(sessionAtLaunch = false, migratedFromCapacitor = true, onboardingDone = false))
        assertFalse(shouldShowOnboarding(sessionAtLaunch = false, migratedFromCapacitor = false, onboardingDone = true))
    }

    @Test
    fun pairedOrMigratedLaunchMarksOnboardingDone() {
        assertTrue(shouldSkipOnboarding(sessionAtLaunch = true, migratedFromCapacitor = false, onboardingDone = false))
        assertTrue(shouldSkipOnboarding(sessionAtLaunch = false, migratedFromCapacitor = true, onboardingDone = false))
        assertFalse(shouldSkipOnboarding(sessionAtLaunch = false, migratedFromCapacitor = false, onboardingDone = false))
        assertFalse(shouldSkipOnboarding(sessionAtLaunch = true, migratedFromCapacitor = true, onboardingDone = true))
    }

    @Test
    fun rootScreenOrder() {
        assertEquals(RootScreen.ONBOARDING, rootScreen(sessionAtLaunch = false, hasSession = false, migratedFromCapacitor = false, onboardingDone = false))
        // Espace créé pendant l'onboarding : on reste dans l'onboarding (autorisations).
        assertEquals(RootScreen.ONBOARDING, rootScreen(sessionAtLaunch = false, hasSession = true, migratedFromCapacitor = false, onboardingDone = false))
        assertEquals(RootScreen.APP, rootScreen(sessionAtLaunch = false, hasSession = true, migratedFromCapacitor = false, onboardingDone = true))
        assertEquals(RootScreen.PAIRING, rootScreen(sessionAtLaunch = false, hasSession = false, migratedFromCapacitor = false, onboardingDone = true))
        // Reprise Capacitor dont la session a ensuite été perdue : appairage direct.
        assertEquals(RootScreen.PAIRING, rootScreen(sessionAtLaunch = false, hasSession = false, migratedFromCapacitor = true, onboardingDone = false))
        // Session reprise de Capacitor : l'appli directement, sans onboarding.
        assertEquals(RootScreen.APP, rootScreen(sessionAtLaunch = true, hasSession = true, migratedFromCapacitor = true, onboardingDone = false))
    }

    @Test
    fun permissionPagesOnlyOncePaired() {
        assertEquals(listOf(WELCOME, PAIRING), onboardingPages(sdk = 36, paired = false))
        assertEquals(
            listOf(WELCOME, PAIRING, NOTIFICATIONS, EXACT_ALARMS, INSTALL, BATTERY, READY),
            onboardingPages(sdk = 36, paired = true)
        )
    }

    @Test
    fun permissionPagesFollowAndroidVersion() {
        // Android 12 : pas de permission de notification à demander.
        assertEquals(listOf(WELCOME, PAIRING, EXACT_ALARMS, INSTALL, BATTERY, READY), onboardingPages(sdk = 31, paired = true))
        // Android 8 à 11 : ni notifications ni alarmes exactes.
        assertEquals(listOf(WELCOME, PAIRING, INSTALL, BATTERY, READY), onboardingPages(sdk = 26, paired = true))
    }

    @Test
    fun bottomAction() {
        assertEquals(OnboardingAction.NEXT, onboardingAction(WELCOME, paired = false, granted = null))
        assertEquals(OnboardingAction.NONE, onboardingAction(PAIRING, paired = false, granted = null))
        assertEquals(OnboardingAction.NEXT, onboardingAction(PAIRING, paired = true, granted = null))
        assertEquals(OnboardingAction.LATER, onboardingAction(NOTIFICATIONS, paired = true, granted = false))
        assertEquals(OnboardingAction.NEXT, onboardingAction(BATTERY, paired = true, granted = true))
        assertEquals(OnboardingAction.DONE, onboardingAction(READY, paired = true, granted = null))
    }

    @Test
    fun attentionOnlyForReminders() {
        val all = PermissionStatus(
            notifications = true,
            exactAlarms = true,
            canInstallPackages = true,
            ignoringBatteryOptimizations = true,
            honorLike = false
        )
        assertFalse(all.needsAttention)
        assertFalse(all.copy(canInstallPackages = false, ignoringBatteryOptimizations = false).needsAttention)
        assertTrue(all.copy(notifications = false).needsAttention)
        assertTrue(all.copy(exactAlarms = false).needsAttention)
    }
}
