package kar.torrentdownloader

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material3.Icon
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

enum class TrackerDnsMode(val id: String, val label: String, val needsCustom: Boolean = false, val hint: String = "") {
    System("system", "System DNS", hint = "Your network's DNS. Works everywhere."),
    Cloudflare("cloudflare", "Cloudflare · DoH", hint = "Fast and private · 1.1.1.1"),
    Google("google", "Google · DoH", hint = "Reliable · dns.google"),
    Quad9("quad9", "Quad9 · DoH", hint = "Blocks known malware domains"),
    AdGuard("adguard", "AdGuard · DoH", hint = "Blocks ads and trackers"),
    CustomDns("custom-dns", "Custom DNS · IP address", true, hint = "Your own server, like 1.1.1.1"),
    CustomDoh("custom-doh", "Custom DNS-over-HTTPS", true, hint = "Your own https:// endpoint");

    companion object {
        fun parse(id: String?): TrackerDnsMode = entries.firstOrNull { it.id == id } ?: System
    }
}

@Composable
internal fun TrackerDnsSettingsContent(
    state: UiState,
    onApply: (TrackerDnsMode, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    var mode by remember(state.dnsMode) { mutableStateOf(state.dnsMode) }
    var custom by remember(state.dnsCustom) { mutableStateOf(state.dnsCustom) }
    val changed = mode != state.dnsMode || (mode.needsCustom && custom.trim() != state.dnsCustom.trim())
    Column(
        modifier = modifier.fillMaxWidth().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Status first: what is in use right now.
        val ok = state.dnsError == null && state.dnsApplied
        Row(
            Modifier.fillMaxWidth()
                .background(if (state.dnsError != null) colors.errorContainer else colors.surfaceContainerHighest, RoundedCornerShape(14.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                if (state.dnsError != null) Icons.Default.ErrorOutline else Icons.Default.Dns,
                null, Modifier.size(20.dp),
                tint = if (state.dnsError != null) colors.onErrorContainer else colors.primary,
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    when {
                        state.dnsError != null -> "DNS problem"
                        ok -> "In use: ${state.dnsMode.label}"
                        else -> "Waiting for engine…"
                    },
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = if (state.dnsError != null) colors.onErrorContainer else colors.onSurface,
                )
                Text(
                    state.dnsError ?: "Used to look up trackers. System DNS is fine for most people.",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (state.dnsError != null) colors.onErrorContainer else colors.onSurfaceVariant,
                )
            }
        }
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            TrackerDnsMode.entries.forEach { option ->
                val selected = mode == option
                val shape = RoundedCornerShape(16.dp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .tvFocusRing(shape = shape, scaleOnFocus = 1.0f)
                        .clip(shape)
                        .background(if (selected) colors.secondaryContainer else Color.Transparent)
                        .selectable(selected = selected, role = Role.RadioButton, onClick = { mode = option })
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            option.label,
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal),
                            color = if (selected) colors.onSecondaryContainer else colors.onSurface,
                        )
                        Text(
                            option.hint,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (selected) colors.onSecondaryContainer.copy(alpha = 0.8f) else colors.onSurfaceVariant,
                        )
                    }
                    if (option == state.dnsMode && state.dnsApplied && state.dnsError == null) {
                        Text(
                            "Active",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.primary,
                            modifier = Modifier.padding(end = 8.dp),
                        )
                    }
                    Icon(
                        if (selected) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                        null, Modifier.size(22.dp),
                        tint = if (selected) colors.primary else colors.outline,
                    )
                }
            }
        }
        if (mode.needsCustom) {
            OutlinedTextField(
                value = custom,
                onValueChange = { custom = it },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                label = { Text(if (mode == TrackerDnsMode.CustomDoh) "HTTPS DoH endpoint" else "DNS server IP or IP:port") },
                placeholder = { Text(if (mode == TrackerDnsMode.CustomDoh) "https://resolver.example/dns-query" else "1.1.1.1") },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        // The button only shows when there is something to apply.
        if (changed) {
            Button(
                onClick = { onApply(mode, custom) },
                enabled = state.engineReady && (!mode.needsCustom || custom.isNotBlank()),
                modifier = Modifier.fillMaxWidth().tvFocusRing(scaleOnFocus = 1.0f),
            ) {
                Text("Use ${mode.label.substringBefore(" ·")}")
            }
        }
    }
}
