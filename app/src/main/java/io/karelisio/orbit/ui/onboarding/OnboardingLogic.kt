package io.karelisio.orbit.ui.onboarding

/** Écran racine : onboarding (installation neuve), appairage, ou l'appli. */
enum class RootScreen { ONBOARDING, PAIRING, APP }

/** Pages de l'onboarding, dans l'ordre. */
enum class OnboardingPage { WELCOME, PAIRING, NOTIFICATIONS, EXACT_ALARMS, INSTALL, BATTERY, READY }

/**
 * Onboarding seulement pour une installation neuve : aucune session au
 * lancement, pas de reprise de l'appli Capacitor, et pas déjà terminé. Une
 * session créée PENDANT l'onboarding (page d'appairage) ne l'interrompt pas :
 * c'est la session « au lancement » qui compte.
 */
fun shouldShowOnboarding(sessionAtLaunch: Boolean, migratedFromCapacitor: Boolean, onboardingDone: Boolean): Boolean =
    !sessionAtLaunch && !migratedFromCapacitor && !onboardingDone

/**
 * Onboarding à marquer terminé sans l'afficher : téléphone déjà appairé au
 * lancement ou session reprise de Capacitor. Sinon, un téléphone délié plus
 * tard retomberait sur l'onboarding au lieu de l'appairage.
 */
fun shouldSkipOnboarding(sessionAtLaunch: Boolean, migratedFromCapacitor: Boolean, onboardingDone: Boolean): Boolean =
    !onboardingDone && (sessionAtLaunch || migratedFromCapacitor)

fun rootScreen(
    sessionAtLaunch: Boolean,
    hasSession: Boolean,
    migratedFromCapacitor: Boolean,
    onboardingDone: Boolean
): RootScreen = when {
    shouldShowOnboarding(sessionAtLaunch, migratedFromCapacitor, onboardingDone) -> RootScreen.ONBOARDING
    hasSession -> RootScreen.APP
    else -> RootScreen.PAIRING
}

/**
 * Pages affichées : présentation et appairage d'abord ; les autorisations et
 * la page finale n'apparaissent qu'une fois l'espace créé ou rejoint. Les
 * notifications ne se demandent qu'à partir d'Android 13 (avant, elles sont
 * permises d'office), les alarmes exactes à partir d'Android 12.
 */
fun onboardingPages(sdk: Int, paired: Boolean): List<OnboardingPage> =
    if (!paired) {
        listOf(OnboardingPage.WELCOME, OnboardingPage.PAIRING)
    } else {
        OnboardingPage.entries.filter { page ->
            when (page) {
                OnboardingPage.NOTIFICATIONS -> sdk >= SDK_TIRAMISU
                OnboardingPage.EXACT_ALARMS -> sdk >= SDK_S
                else -> true
            }
        }
    }

/** Bouton de droite de la barre du bas. */
enum class OnboardingAction { NONE, NEXT, LATER, DONE }

/**
 * Page d'appairage pas encore faite : pas de bouton (créer ou rejoindre
 * l'espace d'abord) ; autorisation manquante : « Plus tard » ; sinon « Suivant »,
 * et « Commencer » sur la dernière page.
 */
fun onboardingAction(page: OnboardingPage, paired: Boolean, granted: Boolean?): OnboardingAction = when {
    page == OnboardingPage.READY -> OnboardingAction.DONE
    page == OnboardingPage.PAIRING && !paired -> OnboardingAction.NONE
    granted == false -> OnboardingAction.LATER
    else -> OnboardingAction.NEXT
}

// Build.VERSION_CODES.S / TIRAMISU, recopiés pour rester testables hors Android.
private const val SDK_S = 31
private const val SDK_TIRAMISU = 33
