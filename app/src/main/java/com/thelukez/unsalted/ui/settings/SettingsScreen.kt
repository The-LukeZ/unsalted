package com.thelukez.unsalted.ui.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.thelukez.unsalted.R
import com.thelukez.unsalted.domain.model.AppLanguage
import com.thelukez.unsalted.domain.settings.ThemeMode
import com.thelukez.unsalted.ui.library.TabOrderDialog
import com.thelukez.unsalted.ui.support.openSupportPage

/** App settings: appearance, then the library (what it holds, tab order, rescan), then support and licenses. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onOpenLicenses: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showTabOrder by rememberSaveable { mutableStateOf(false) }
    var showFolderPicker by rememberSaveable { mutableStateOf(false) }
    var showLanguage by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = stringResource(R.string.back))
                    }
                },
            )
        },
    ) { innerPadding ->
        LazyColumn(Modifier.fillMaxSize().padding(innerPadding)) {
            item { SectionHeader(R.string.settings_appearance) }
            item { SubHeader(R.string.settings_theme) }
            items(ThemeMode.entries, key = { "theme_${it.name}" }) { mode ->
                RadioRow(
                    label = stringResource(mode.label()),
                    selected = state.appearance.themeMode == mode,
                    onSelect = { viewModel.setThemeMode(mode) },
                )
            }
            item {
                val enabled = state.appearance.useWallpaperColors
                ListItem(
                    headlineContent = { Text(stringResource(R.string.settings_wallpaper_colors)) },
                    supportingContent = { Text(stringResource(R.string.settings_wallpaper_colors_summary)) },
                    trailingContent = { Switch(checked = enabled, onCheckedChange = null) },
                    modifier = Modifier.toggleable(
                        value = enabled,
                        role = Role.Switch,
                        onValueChange = viewModel::setUseWallpaperColors,
                    ),
                )
            }
            item {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.settings_language)) },
                    supportingContent = { Text(stringResource(AppLocaleController.current(context).label())) },
                    modifier = Modifier.clickable { showLanguage = true },
                )
            }
            item { HorizontalDivider(Modifier.padding(vertical = 8.dp)) }

            item { SectionHeader(R.string.settings_library) }
            item {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.edit_tab_order)) },
                    leadingContent = { Icon(painterResource(R.drawable.ic_drag_handle), contentDescription = null) },
                    modifier = Modifier.clickable { showTabOrder = true },
                )
            }
            item { SubHeader(R.string.settings_min_track_length) }
            items(MinTrackLengthChoicesMs, key = { "min_${it}" }) { ms ->
                RadioRow(
                    label = minTrackLengthLabel(ms),
                    selected = state.minTrackLengthMs == ms,
                    onSelect = { viewModel.setMinTrackLength(ms) },
                )
            }
            item { SubHeader(R.string.settings_excluded_folders) }
            if (state.excludedFolders.isEmpty()) {
                item {
                    ListItem(
                        headlineContent = {
                            Text(
                                stringResource(R.string.settings_no_excluded_folders),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                    )
                }
            }
            items(state.excludedFolders, key = { "folder_$it" }) { folder ->
                ListItem(
                    headlineContent = { Text(folder) },
                    leadingContent = { Icon(painterResource(R.drawable.ic_folder), contentDescription = null) },
                    trailingContent = {
                        IconButton(onClick = { viewModel.removeExcludedFolder(folder) }) {
                            Icon(
                                painterResource(R.drawable.ic_close),
                                contentDescription = stringResource(R.string.settings_remove_excluded_folder, folder),
                            )
                        }
                    },
                )
            }
            item {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.settings_add_folder)) },
                    leadingContent = { Icon(painterResource(R.drawable.ic_folder), contentDescription = null) },
                    modifier = Modifier.clickable { showFolderPicker = true },
                )
            }
            item {
                val idle = !state.isSyncing
                ListItem(
                    headlineContent = { Text(stringResource(R.string.settings_rescan)) },
                    supportingContent = {
                        Column {
                            Text(
                                stringResource(
                                    if (idle) R.string.settings_rescan_summary else R.string.settings_rescanning,
                                ),
                            )
                            if (!idle) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
                        }
                    },
                    modifier = Modifier
                        .alpha(if (idle) 1f else 0.38f)
                        .clickable(enabled = idle, onClick = viewModel::rescan),
                )
            }
            item { HorizontalDivider(Modifier.padding(vertical = 8.dp)) }
            item {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.settings_support)) },
                    supportingContent = { Text(stringResource(R.string.settings_support_summary)) },
                    modifier = Modifier.clickable { openSupportPage(uriHandler, context) },
                )
            }
            item {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.settings_licenses)) },
                    supportingContent = { Text(stringResource(R.string.settings_licenses_summary)) },
                    modifier = Modifier.clickable(onClick = onOpenLicenses),
                )
            }
        }
    }

    if (showLanguage) {
        val selected = AppLocaleController.current(context)
        AlertDialog(
            onDismissRequest = { showLanguage = false },
            title = { Text(stringResource(R.string.settings_language)) },
            text = {
                Column {
                    AppLanguage.entries.forEach { language ->
                        RadioRow(
                            label = stringResource(language.label()),
                            selected = language == selected,
                            onSelect = {
                                showLanguage = false
                                AppLocaleController.set(context, language)
                            },
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLanguage = false }) { Text(stringResource(R.string.sleep_cancel)) }
            },
        )
    }
    if (showTabOrder) {
        TabOrderDialog(
            current = state.tabOrder,
            onConfirm = { order ->
                showTabOrder = false
                viewModel.setTabOrder(order)
            },
            onDismiss = { showTabOrder = false },
        )
    }
    if (showFolderPicker) {
        ExcludedFolderPicker(
            folderChildren = viewModel::folderChildren,
            onPick = { path ->
                showFolderPicker = false
                viewModel.addExcludedFolder(path)
            },
            onDismiss = { showFolderPicker = false },
        )
    }
}

@Composable
private fun SectionHeader(@StringRes title: Int) {
    Text(
        text = stringResource(title),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
    )
}

@Composable
private fun SubHeader(@StringRes title: Int) {
    Text(
        text = stringResource(title),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 0.dp),
    )
}

@Composable
private fun RadioRow(label: String, selected: Boolean, onSelect: () -> Unit) {
    ListItem(
        headlineContent = { Text(label) },
        leadingContent = { RadioButton(selected = selected, onClick = null) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.selectable(selected = selected, role = Role.RadioButton, onClick = onSelect),
    )
}

@StringRes
private fun AppLanguage.label(): Int = when (this) {
    AppLanguage.System -> R.string.settings_language_system
    AppLanguage.EnglishUs -> R.string.language_english_us
    AppLanguage.EnglishUk -> R.string.language_english_uk
    AppLanguage.German -> R.string.language_german
    AppLanguage.French -> R.string.language_french
    AppLanguage.Spanish -> R.string.language_spanish
    AppLanguage.Italian -> R.string.language_italian
    AppLanguage.PortugueseBrazil -> R.string.language_portuguese_brazil
    AppLanguage.Russian -> R.string.language_russian
    AppLanguage.Polish -> R.string.language_polish
    AppLanguage.Turkish -> R.string.language_turkish
    AppLanguage.Hindi -> R.string.language_hindi
    AppLanguage.Indonesian -> R.string.language_indonesian
    AppLanguage.ChineseSimplified -> R.string.language_chinese_simplified
    AppLanguage.Japanese -> R.string.language_japanese
}

@StringRes
private fun ThemeMode.label(): Int = when (this) {
    ThemeMode.System -> R.string.theme_system
    ThemeMode.Light -> R.string.theme_light
    ThemeMode.Dark -> R.string.theme_dark
}

@Composable
private fun minTrackLengthLabel(ms: Long): String = when {
    ms <= 0L -> stringResource(R.string.min_track_length_off)
    ms < 60_000L -> stringResource(R.string.min_track_length_seconds, (ms / 1_000L).toInt())
    else -> stringResource(R.string.min_track_length_minutes, (ms / 60_000L).toInt())
}
