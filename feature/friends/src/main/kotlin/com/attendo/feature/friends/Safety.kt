package com.attendo.feature.friends

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.attendo.core.designsystem.component.ErrorNote
import com.attendo.core.designsystem.component.attendoFieldColors
import com.attendo.core.designsystem.theme.AttendoColors
import com.attendo.core.designsystem.theme.ContinuousShape
import com.attendo.core.designsystem.theme.Space
import com.attendo.core.model.ReportReason
import com.attendo.core.model.StudentReport
import com.attendo.core.social.StudentProfile
import kotlinx.coroutines.launch

/**
 * What students agree to before Friends shows their name to anyone. Google Play asks for this, and
 * for block and report, in apps where people see what others write (docs/REPORTS.md).
 */
private val Rules = listOf(
    "Use your own name. Don't pretend to be someone else.",
    "Nothing insulting, threatening, sexual, hateful or illegal in your name, your subject names or anything else others can see.",
    "Don't harass anyone, or keep sending requests they don't want.",
    "Block or report a student from their page. The developer reviews reports, and can remove accounts that break these rules.",
)

/** The Friends rules. [agreeLabel] null: only to read them again. */
@Composable
internal fun RulesDialog(agreeLabel: String?, onAgree: () -> Unit = {}, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Friends rules") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Space.S)) {
                Rules.forEach { Text(it) }
            }
        },
        confirmButton = {
            TextButton(onClick = { onDismiss(); onAgree() }) { Text(agreeLabel ?: "Done", color = AttendoColors.Green) }
        },
        dismissButton = {
            if (agreeLabel != null) TextButton(onClick = onDismiss) { Text("Not now", color = AttendoColors.Muted) }
        },
    )
}

/** Block and Report, at the end of a student's page. [onBlock] null once they're blocked. */
@Composable
internal fun SafetyActions(onBlock: (() -> Unit)?, onReport: () -> Unit, enabled: Boolean) {
    Row(Modifier.padding(top = Space.S)) {
        if (onBlock != null) TextButton(onClick = onBlock, enabled = enabled) { Text("Block", color = AttendoColors.Pink) }
        TextButton(onClick = onReport, enabled = enabled) { Text("Report", color = AttendoColors.Pink) }
    }
}

@Composable
internal fun BlockDialog(student: StudentProfile, onBlock: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Block ${student.name}?") },
        text = {
            Text(
                "They won't be able to open your page or send you requests. If you're friends, that ends for both of " +
                    "you. They aren't told. You can unblock them at the bottom of Friends.",
            )
        },
        confirmButton = {
            TextButton(onClick = { onDismiss(); onBlock() }) { Text("Block", color = AttendoColors.Pink) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = AttendoColors.Muted) } },
    )
}

/**
 * Reports [student] to the developer, and blocks them too unless that's unticked ([canBlock]: not
 * blocked yet). Stays open to say how it went.
 */
@Composable
internal fun ReportDialog(
    student: StudentProfile,
    canBlock: Boolean,
    send: suspend (StudentReport, alsoBlock: Boolean) -> Result<Boolean>,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var reason by rememberSaveable { mutableStateOf<ReportReason?>(null) }
    var details by rememberSaveable { mutableStateOf("") }
    // Kept from when the dialog opened: sending blocks the student, which changes [canBlock].
    val offerBlock = rememberSaveable { canBlock }
    var alsoBlock by rememberSaveable { mutableStateOf(canBlock) }
    var sending by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<Result<Boolean>?>(null) }

    val delivered = result?.getOrNull()
    if (delivered != null) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(if (delivered) "Report sent" else "Report saved") },
            text = {
                Text(
                    (if (delivered) "Thank you. The developer will review it." else "It'll send when you're online.") +
                        (if (alsoBlock) " You also blocked ${student.name}." else "") + " ${student.name} isn't told.",
                )
            },
            confirmButton = { TextButton(onClick = onDismiss) { Text("Done", color = AttendoColors.Green) } },
        )
        return
    }

    val report = reason?.let { StudentReport(student.uid, student.name, it, details) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Report ${student.name}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("What's wrong? The developer sees your report, and ${student.name} isn't told.")
                Spacer(Modifier.height(Space.XS))
                Column(Modifier.selectableGroup()) {
                    ReportReason.entries.forEach { r -> ReasonRow(r.label, selected = r == reason, enabled = !sending) { reason = r } }
                }
                Spacer(Modifier.height(Space.XS))
                OutlinedTextField(
                    value = details,
                    onValueChange = { details = it.take(StudentReport.MAX_DETAILS) },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !sending,
                    placeholder = { Text(if (reason == ReportReason.OTHER) "Say what happened" else "Details (optional)") },
                    minLines = 2,
                    maxLines = 5,
                    shape = ContinuousShape(14.dp),
                    colors = attendoFieldColors(),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )
                if (offerBlock) BlockTooRow(student.name, alsoBlock, enabled = !sending) { alsoBlock = it }
                result?.exceptionOrNull()?.let {
                    Spacer(Modifier.height(Space.S))
                    ErrorNote(it.message.orEmpty())
                }
            }
        },
        confirmButton = {
            val ready = report?.isComplete == true && !sending
            TextButton(
                enabled = ready,
                onClick = {
                    sending = true
                    scope.launch {
                        result = send(report!!, alsoBlock)
                        sending = false
                    }
                },
            ) { Text(if (sending) "Sending…" else "Send report", color = if (ready) AttendoColors.Pink else AttendoColors.Muted) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = AttendoColors.Muted) } },
    )
}

@Composable
private fun ReasonRow(label: String, selected: Boolean, enabled: Boolean, onSelect: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().selectable(selected, enabled = enabled, role = Role.RadioButton, onClick = onSelect).padding(vertical = Space.XS),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.S),
    ) {
        RadioButton(selected, onClick = null, colors = RadioButtonDefaults.colors(selectedColor = AttendoColors.Green, unselectedColor = AttendoColors.Muted))
        Text(label, style = MaterialTheme.typography.bodyLarge, color = AttendoColors.Ink)
    }
}

@Composable
private fun BlockTooRow(name: String, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(top = Space.XS).toggleable(checked, enabled = enabled, role = Role.Checkbox, onValueChange = onChange).padding(vertical = Space.S),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.S),
    ) {
        Checkbox(checked, onCheckedChange = null, colors = CheckboxDefaults.colors(checkedColor = AttendoColors.Green, checkmarkColor = AttendoColors.OnAccent, uncheckedColor = AttendoColors.Muted))
        Text("Block $name too", style = MaterialTheme.typography.bodyLarge, color = AttendoColors.Ink)
    }
}
