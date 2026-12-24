package com.attendo.feature.settings

import com.attendo.core.designsystem.theme.ContinuousShape
import androidx.compose.ui.unit.dp
import com.attendo.core.model.FontChoice
import com.attendo.core.designsystem.theme.Space
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.Icons
import com.attendo.core.designsystem.component.AttendoIcons
import com.attendo.core.designsystem.component.NavigationRow
import com.attendo.core.designsystem.component.attendoFilledFieldColors
import com.attendo.core.backup.GoogleDriveBackup
import com.attendo.core.data.backup.CsvImportPlan
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.attendo.core.data.SettingsRepository
import com.attendo.core.designsystem.component.DeveloperCredit
import com.attendo.core.designsystem.component.PrimaryButton
import com.attendo.core.designsystem.motion.BounceContainer
import com.attendo.core.designsystem.motion.CollapsingTopBar
import com.attendo.core.designsystem.motion.LargeTitle
import com.attendo.core.designsystem.motion.rememberCollapseFraction
import com.attendo.core.designsystem.theme.AttendoColors
import com.attendo.core.model.AnimationMode
import com.attendo.core.model.AppSettings
import com.attendo.core.model.Nickname
import com.attendo.core.model.ThemeMode
import android.net.Uri
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(private val settings: SettingsRepository) : ViewModel() {
    val state: StateFlow<AppSettings?> = settings.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun saveName(name: String) {
        if (name.isBlank()) return
        viewModelScope.launch { settings.setUserName(name) }
    }

    fun setAnimationMode(mode: AnimationMode) {
        viewModelScope.launch { settings.setAnimationMode(mode) }
    }

    fun setTheme(mode: ThemeMode) {
        viewModelScope.launch { settings.setTheme(mode) }
    }

    fun setFont(font: FontChoice) {
        viewModelScope.launch { settings.setFont(font) }
    }

    fun setCustomColors(colors: Map<String, String>) {
        viewModelScope.launch { settings.setCustomColors(colors) }
    }
}

/**
 * @param onExportCsv implemented by the app module (needs Android sharing APIs), so this feature stays
 * free of platform plumbing.
 */
@Composable
fun SettingsRoute(
    settings: SettingsRepository,
    appVersion: String,
    onExportCsv: () -> Unit,
    onClose: () -> Unit,
    onPickLaunchImage: (Uri) -> Unit = {},
    onOpenFriends: (() -> Unit)? = null,
    /** Support › Send feedback; null hides it. */
    onOpenFeedback: (() -> Unit)? = null,
    onRemoveLaunchImage: () -> Unit = {},
    onPlanCsvImport: suspend (List<Uri>) -> CsvImportPlan = { CsvImportPlan(emptyList(), emptyList()) },
    onApplyCsvImport: suspend (CsvImportPlan) -> Map<String, Int> = { emptyMap() },
    /** Backup › Google account; null hides the card. */
    googleBackup: GoogleDriveBackup? = null,
) {
    val vm: SettingsViewModel = viewModel { SettingsViewModel(settings) }
    val state by vm.state.collectAsStateWithLifecycle()
    SettingsScreen(
        savedName = state?.userName,
        animationMode = state?.animationMode ?: AnimationMode.IOS,
        appVersion = appVersion,
        onSaveName = vm::saveName,
        onAnimationModeChange = vm::setAnimationMode,
        onExportCsv = onExportCsv,
        onClose = onClose,
        theme = state?.theme ?: ThemeMode.LIGHT,
        customColors = state?.customColors.orEmpty(),
        onThemeChange = vm::setTheme,
        font = state?.font ?: FontChoice.THEME,
        onFontChange = vm::setFont,
        onCustomColorsChange = vm::setCustomColors,
        launchSection = {
            LaunchImageSection(
                hasImage = state?.launchImage == true,
                backgroundHex = state?.launchBackground,
                onPick = onPickLaunchImage,
                onRemove = onRemoveLaunchImage,
            )
        },
        onOpenFriends = onOpenFriends,
        onOpenFeedback = onOpenFeedback,
        backupSection = {
            if (googleBackup != null) {
                GoogleBackupSection(googleBackup)
                Spacer(Modifier.height(Space.S))
            }
            CsvBackupSection(onExport = onExportCsv, onPlanImport = onPlanCsvImport, onApplyImport = onApplyCsvImport)
        },
    )
}

@Composable
fun SettingsScreen(
    savedName: String?,
    animationMode: AnimationMode,
    appVersion: String,
    onSaveName: (String) -> Unit,
    onAnimationModeChange: (AnimationMode) -> Unit,
    onExportCsv: () -> Unit,
    onClose: () -> Unit,
    theme: ThemeMode = ThemeMode.LIGHT,
    customColors: Map<String, String> = emptyMap(),
    onThemeChange: (ThemeMode) -> Unit = {},
    onCustomColorsChange: (Map<String, String>) -> Unit = {},
    font: FontChoice = FontChoice.THEME,
    onFontChange: (FontChoice) -> Unit = {},
    launchSection: @Composable () -> Unit = {},
    backupSection: @Composable () -> Unit = { PrimaryButton("Export CSV files", onClick = onExportCsv) },
    onOpenFriends: (() -> Unit)? = null,
    onOpenFeedback: (() -> Unit)? = null,
) {
    var name by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(savedName) { if (savedName != null && name.isEmpty()) name = savedName }
    val scroll = rememberScrollState()
    val collapse by rememberCollapseFraction(scroll)

    Column(
        Modifier
            .fillMaxSize()
            .background(AttendoColors.Cream)
            .safeDrawingPadding()
            .imePadding(),
    ) {
        CollapsingTopBar(title = "Settings", collapseFraction = { collapse }, onBack = onClose, backLabel = "Home")
        BounceContainer(Modifier.fillMaxSize()) {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(scroll)
                    .padding(horizontal = Space.L),
            ) {
                LargeTitle("Settings")

                SectionTitle("Profile")
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(30) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Your name") },
                    shape = ContinuousShape(20.dp),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    colors = attendoFilledFieldColors(AttendoColors.CreamCard),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (Nickname.isShortened(name)) "The app calls you “${Nickname.of(name)}” (first 4 letters of names over 10 characters)."
                        else "",
                        style = MaterialTheme.typography.labelSmall,
                        color = AttendoColors.Muted,
                        modifier = Modifier.weight(1f).padding(start = Space.XXS),
                    )
                    TextButton(
                        onClick = { onSaveName(name) },
                        enabled = name.isNotBlank() && name.trim() != savedName,
                    ) { Text("Save name") }
                }

                SectionTitle("Font")
                FontSection(font, onFontChange)

                SectionTitle("Theme")
                ThemeSection(theme, customColors, onThemeChange, onCustomColorsChange)

                SectionTitle("Animations")
                AnimationModeSlider(animationMode, onAnimationModeChange)

                SectionTitle("Launch screen")
                launchSection()

                SectionTitle("Backup")
                backupSection()

                if (onOpenFriends != null) {
                    SectionTitle("Friends")
                    NavigationRow(Icons.Filled.Person, "Friends", "Your friends, what they can see, and deleting your account", onOpenFriends)
                }

                if (onOpenFeedback != null) {
                    SectionTitle("Support")
                    NavigationRow(AttendoIcons.Feedback, "Send feedback", "Report a problem, share an idea or rate the app", onOpenFeedback)
                }

                SectionTitle("About")
                Text("Attendo $appVersion", style = MaterialTheme.typography.bodyMedium, color = AttendoColors.Muted)
                Spacer(Modifier.height(Space.XXS))
                DeveloperCredit()
                Spacer(Modifier.height(Space.L))
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(top = Space.L, bottom = Space.S))
}
