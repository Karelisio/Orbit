package io.karelisio.orbit.widget

import io.karelisio.orbit.data.AppContainer
import io.karelisio.orbit.data.model.OrbitEvent
import io.karelisio.orbit.data.model.OrbitJournalEntry
import io.karelisio.orbit.data.model.OrbitTask
import io.karelisio.orbit.ui.theme.ThemeColorSource
import io.karelisio.orbit.ui.theme.themeColorSource
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf

/**
 * Données des widgets, lues uniquement dans Room et les réglages locaux
 * (session, espace, résumé Wenn en cache, préférences de CET appareil).
 * Téléphone non appairé : [NOT_PAIRED_SNAPSHOT], sans lire Room.
 */
@OptIn(ExperimentalCoroutinesApi::class)
fun widgetSnapshots(container: AppContainer): Flow<WidgetSnapshot> {
    val repository = container.repository
    val prefs = container.prefsStore
    val displayPrefs = combine(
        prefs.showPeriodInWidget,
        prefs.widgetFontScale,
        prefs.preferThemeImage,
        prefs.themeSeed
    ) { showPeriod, fontScale, preferImage, seed ->
        val imageSeed = seed.takeIf { themeColorSource(preferImage, seed) == ThemeColorSource.IMAGE }
        DisplayPrefs(showPeriod, fontScale.factor, imageSeed)
    }
    val rows = combine(repository.events, repository.tasks, repository.journal, ::Rows)
    return container.sessionStore.session
        .flatMapLatest { session ->
            if (session == null) {
                flowOf(NOT_PAIRED_SNAPSHOT)
            } else {
                combine(
                    rows,
                    container.spaceStore.space,
                    container.wennRepository.summary,
                    displayPrefs
                ) { (events, tasks, journal), space, summary, display ->
                    WidgetSnapshot(
                        paired = true,
                        memberId = session.memberId,
                        ownerId = space?.couple?.ownerId,
                        partnerId = space?.couple?.partnerId,
                        events = events,
                        tasks = tasks,
                        journal = journal,
                        summary = summary,
                        showPeriod = display.showPeriod,
                        userFontScale = display.fontScale,
                        themeSeed = display.themeSeed
                    )
                }
            }
        }
        .distinctUntilChanged()
}

private data class DisplayPrefs(val showPeriod: Boolean, val fontScale: Float, val themeSeed: Int?)

private data class Rows(
    val events: List<OrbitEvent>,
    val tasks: List<OrbitTask>,
    val journal: List<OrbitJournalEntry>,
)
