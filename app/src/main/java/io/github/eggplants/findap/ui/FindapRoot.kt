package io.github.eggplants.findap.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import io.github.eggplants.findap.AppContainer
import io.github.eggplants.findap.ui.hunt.HuntScreen
import io.github.eggplants.findap.ui.list.ApListScreen
import io.github.eggplants.findap.ui.settings.LicensesScreen
import io.github.eggplants.findap.ui.settings.SettingsScreen

/**
 * Four screens, one stack deep at most: the list, and over it the hunt for one BSSID, or the
 * settings and over those the licenses.
 */
@Composable
fun FindapRoot(container: AppContainer) {
    var target by rememberSaveable { mutableStateOf<String?>(null) }
    // Counts the hunts, so that picking the same access point again starts a new one instead of
    // carrying on the old walk, while a rotation keeps the current one.
    var hunt by rememberSaveable { mutableIntStateOf(0) }
    var settings by rememberSaveable { mutableStateOf(false) }
    var licenses by rememberSaveable { mutableStateOf(false) }

    when {
        licenses -> {
            BackHandler { licenses = false }
            LicensesScreen(onBack = { licenses = false })
        }
        settings -> {
            BackHandler { settings = false }
            SettingsScreen(
                container.settings,
                onBack = { settings = false },
                onLicenses = { licenses = true },
            )
        }
        target != null -> {
            BackHandler { target = null }
            HuntScreen(container, target!!, hunt, onBack = { target = null })
        }
        else ->
            ApListScreen(
                container.scanner,
                onSelect = {
                    hunt++
                    target = it.bssid
                },
                onSettings = { settings = true },
            )
    }
}
