package com.example.feature.profile

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Policy
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material.icons.outlined.Straighten
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Pending
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.R
import com.example.core.design.AmberWarning
import com.example.core.design.EmeraldStatus
import com.example.core.design.LocalizedAlertDialog
import com.example.core.model.AppLanguage
import com.example.core.model.DistanceUnit
import com.example.core.model.SupportedCurrency
import com.example.core.model.ThemeMode

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileScreen(
    viewModel: ProfileViewModel,
    modifier: Modifier = Modifier
) {
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    val history by viewModel.searchHistory.collectAsStateWithLifecycle()
    val providerStatuses by viewModel.providerStatuses.collectAsStateWithLifecycle()
    var showPrivacyDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column {
                Text(stringResource(R.string.profile_title), style = MaterialTheme.typography.headlineMedium)
                Text(
                    "${stringResource(R.string.app_name)} · ${stringResource(R.string.app_tagline)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        // Language Switcher (English LTR / Arabic RTL)
        item {
            PreferenceCard(title = stringResource(R.string.profile_language), icon = Icons.Outlined.Language) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppLanguage.entries.forEach { lang ->
                        FilterChip(
                            selected = prefs.language == lang,
                            onClick = { viewModel.setLanguage(lang) },
                            label = { Text(lang.displayName) },
                            modifier = Modifier.testTag("lang_chip_${lang.code}")
                        )
                    }
                }
            }
        }

        // Theme Mode
        item {
            PreferenceCard(title = stringResource(R.string.profile_theme), icon = Icons.Outlined.Palette) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        val labelRes = when (mode) {
                            ThemeMode.SYSTEM -> R.string.profile_theme_system
                            ThemeMode.DARK -> R.string.profile_theme_dark
                            ThemeMode.LIGHT -> R.string.profile_theme_light
                        }
                        FilterChip(
                            selected = prefs.themeMode == mode,
                            onClick = { viewModel.setThemeMode(mode) },
                            label = { Text(stringResource(labelRes)) }
                        )
                    }
                }
            }
        }

        // Currency
        item {
            PreferenceCard(title = stringResource(R.string.profile_currency), icon = Icons.Outlined.Payments) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SupportedCurrency.entries.forEach { curr ->
                        FilterChip(
                            selected = prefs.currency == curr,
                            onClick = { viewModel.setCurrency(curr) },
                            label = { Text(curr.code) }
                        )
                    }
                }
            }
        }

        // Distance Units
        item {
            PreferenceCard(title = stringResource(R.string.profile_distance_unit), icon = Icons.Outlined.Straighten) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DistanceUnit.entries.forEach { unit ->
                        FilterChip(
                            selected = prefs.distanceUnit == unit,
                            onClick = { viewModel.setDistanceUnit(unit) },
                            label = { Text(unit.symbol.uppercase()) }
                        )
                    }
                }
            }
        }

        // Location & Privacy
        item {
            PreferenceCard(title = stringResource(R.string.profile_location_privacy), icon = Icons.Outlined.PrivacyTip) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.profile_foreground_location_title), style = MaterialTheme.typography.titleSmall)
                        Text(
                            stringResource(R.string.profile_foreground_location_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = prefs.allowForegroundLocation,
                        onCheckedChange = { viewModel.setAllowLocation(it) },
                        modifier = Modifier.testTag("profile_location_switch")
                    )
                }
                OutlinedButton(
                    onClick = { showPrivacyDialog = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_privacy_policy_button")
                ) {
                    Icon(Icons.Outlined.Policy, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text(stringResource(R.string.profile_privacy_policy_button))
                }
            }
        }

        // Favorites
        item {
            PreferenceCard(
                title = "${stringResource(R.string.profile_favorites)} (${favorites.size})",
                icon = Icons.Outlined.Bookmark
            ) {
                if (favorites.isEmpty()) {
                    Text(
                        stringResource(R.string.profile_favorites_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    favorites.forEach { fav ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(fav.title, style = MaterialTheme.typography.titleSmall)
                                fav.subtitle?.let {
                                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            IconButton(onClick = { viewModel.removeFavorite(fav) }) {
                                Icon(Icons.Outlined.DeleteOutline, stringResource(R.string.action_delete), modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }

        // Search History
        item {
            PreferenceCard(
                title = "${stringResource(R.string.profile_recent_history)} (${history.size})",
                icon = Icons.Outlined.Info
            ) {
                if (history.isEmpty()) {
                    Text(stringResource(R.string.profile_history_empty), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Text(history.take(5).joinToString(" · ") { it.query }, style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { viewModel.clearHistory() }) {
                        Text(stringResource(R.string.action_clear))
                    }
                }
            }
        }

        // Data & Provider Status Transparency
        item {
            PreferenceCard(title = stringResource(R.string.profile_providers_status), icon = Icons.Outlined.Info) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    providerStatuses.forEach { p ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = if (p.isConfigured) Icons.Rounded.CheckCircle else Icons.Rounded.Pending,
                                contentDescription = null,
                                tint = if (p.isConfigured) EmeraldStatus else AmberWarning,
                                modifier = Modifier.size(16.dp).padding(top = 2.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${p.displayName} (${p.category})", style = MaterialTheme.typography.titleSmall)
                                Text(p.statusNote, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        stringResource(R.string.profile_version_format, BuildConfig.VERSION_NAME, BuildConfig.APPLICATION_ID),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    if (showPrivacyDialog) {
        LocalizedAlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            title = { Text(stringResource(R.string.profile_privacy_policy_title)) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        text = stringResource(R.string.profile_privacy_policy_body),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { showPrivacyDialog = false },
                    modifier = Modifier.testTag("privacy_policy_close_button")
                ) {
                    Text(stringResource(R.string.action_close))
                }
            }
        )
    }
}

@Composable
private fun PreferenceCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                Text(title, style = MaterialTheme.typography.titleMedium)
            }
            content()
        }
    }
}
