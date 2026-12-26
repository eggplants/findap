package io.github.eggplants.findap.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.eggplants.findap.BuildConfig
import io.github.eggplants.findap.R
import io.github.eggplants.findap.core.AppSettings
import io.github.eggplants.findap.core.SettingsRepository
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(settings: SettingsRepository, onBack: () -> Unit, onLicenses: () -> Unit) {
    val state by settings.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    // The slider moves freely and saves when let go; every 5 cm.
    val slider =
        remember(state.stepLength) { SliderState(state.stepLength, 11, AppSettings.STEP_LENGTHS) }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                    }
                },
                title = { Text(stringResource(R.string.settings)) },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())) {
            Header(R.string.settings_tracking)
            ListItem(
                supportingContent = {
                    Slider(
                        state = slider,
                        onValueChange = { slider.value = it },
                        onValueChangeFinished = {
                            scope.launch { settings.setStepLength(slider.value) }
                        },
                    )
                },
                trailingContent = {
                    Text(stringResource(R.string.settings_step_length_value, slider.value))
                },
            ) {
                Text(stringResource(R.string.settings_step_length))
            }
            ListItem(
                onClick = { scope.launch { settings.setKeepScreenOn(!state.keepScreenOn) } },
                trailingContent = {
                    Switch(
                        checked = state.keepScreenOn,
                        onCheckedChange = { scope.launch { settings.setKeepScreenOn(it) } },
                    )
                },
            ) {
                Text(stringResource(R.string.settings_keep_screen_on))
            }
            Header(R.string.settings_about)
            ListItem(supportingContent = { Text(BuildConfig.VERSION_NAME) }) {
                Text(stringResource(R.string.settings_version))
            }
            ListItem(onClick = onLicenses) { Text(stringResource(R.string.settings_licenses)) }
        }
    }
}

@Composable
private fun Header(text: Int) {
    Text(
        stringResource(text),
        Modifier.padding(start = 16.dp, top = 24.dp, bottom = 8.dp),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
    )
}
