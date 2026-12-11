package com.izmuzic.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EnhancedEncryption
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.izmuzic.app.data.protocol.MetadataPayloadType
import com.izmuzic.app.ui.WarpExchangeModalState
import com.izmuzic.app.ui.theme.AbyssVoid
import com.izmuzic.app.ui.theme.CyberAmber
import com.izmuzic.app.ui.theme.CyberBorder
import com.izmuzic.app.ui.theme.CyberSlate
import com.izmuzic.app.ui.theme.DeepSlate
import com.izmuzic.app.ui.theme.ElectricCyan
import com.izmuzic.app.ui.theme.MatrixEmerald
import com.izmuzic.app.ui.theme.PulsarVioletGlow
import com.izmuzic.app.ui.theme.TextMuted
import com.izmuzic.app.ui.theme.TextPrimary
import com.izmuzic.app.ui.theme.TextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WarpExchangeBottomSheet(
    modalState: WarpExchangeModalState,
    onTransmit: (MetadataPayloadType, String, String, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    if (!modalState.isOpen) return

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = DeepSlate,
        contentColor = TextPrimary
    ) {
        val audited = modalState.auditedTransfer
        val sealed = modalState.lastSealedEnvelope

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (audited != null) {
                val (transfer, audit) = audited
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        modifier = Modifier.size(42.dp),
                        shape = RoundedCornerShape(12.dp),
                        color = MatrixEmerald.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, MatrixEmerald.copy(alpha = 0.5f))
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.VerifiedUser,
                                contentDescription = null,
                                tint = MatrixEmerald
                            )
                        }
                    }
                    Column {
                        Text(
                            text = "Decentralized Envelope Audit",
                            style = MaterialTheme.typography.titleLarge,
                            color = TextPrimary
                        )
                        Text(
                            text = "${transfer.envelopeId} · ${transfer.cipherSuite}",
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricCyan
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = CyberSlate,
                    border = BorderStroke(1.dp, MatrixEmerald.copy(alpha = 0.45f))
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        EnvelopeField("Relay Target", transfer.warpRelayUri, ElectricCyan)
                        EnvelopeField("Sender Commitment", transfer.senderCommitment, PulsarVioletGlow)
                        EnvelopeField("Session Key Fingerprint", transfer.sessionKeyFingerprint, TextSecondary)
                        EnvelopeField("Merkle Proof Hash", audit.verifiedMerkleHash, CyberAmber)
                        HorizontalDivider(color = CyberBorder)
                        Text(
                            text = "AES-256-GCM CIPHERTEXT (BASE64)",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                        Text(
                            text = transfer.encryptedPayloadBase64.take(96) + "…",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                        HorizontalDivider(color = CyberBorder)
                        Text(
                            text = if (audit.isIntegrityValid) "VERIFIED DECRYPTED METADATA" else "INTEGRITY WARNING",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (audit.isIntegrityValid) MatrixEmerald else CyberAmber
                        )
                        Text(
                            text = audit.decryptedMetadata,
                            style = MaterialTheme.typography.labelSmall,
                            color = TextPrimary
                        )
                    }
                }

                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ElectricCyan,
                        contentColor = AbyssVoid
                    )
                ) {
                    Text("Close Audit", style = MaterialTheme.typography.labelLarge)
                }
            } else if (sealed != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        modifier = Modifier.size(44.dp),
                        shape = RoundedCornerShape(12.dp),
                        color = MatrixEmerald.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, MatrixEmerald)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = MatrixEmerald
                            )
                        }
                    }
                    Column {
                        Text(
                            text = "Warp.plus Metadata Sealed",
                            style = MaterialTheme.typography.titleLarge,
                            color = TextPrimary
                        )
                        Text(
                            text = "${sealed.envelopeId} · +25 base PTS transit credit",
                            style = MaterialTheme.typography.labelSmall,
                            color = MatrixEmerald
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = CyberSlate,
                    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.45f))
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        EnvelopeField("Protocol Route", sealed.warpRelayUri, ElectricCyan)
                        EnvelopeField("Cipher Suite", sealed.cipherSuite, MatrixEmerald)
                        EnvelopeField("Sender Commitment", sealed.senderCommitment, PulsarVioletGlow)
                        EnvelopeField("Merkle Proof", sealed.merkleProofHash, CyberAmber)
                        HorizontalDivider(color = CyberBorder)
                        Text(
                            text = "AES-GCM ENCRYPTED PAYLOAD",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                        Text(
                            text = sealed.encryptedPayloadBase64.take(110) + "…",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                }

                Button(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("warp_done_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MatrixEmerald,
                        contentColor = AbyssVoid
                    )
                ) {
                    Text("Done", style = MaterialTheme.typography.labelLarge)
                }
            } else {
                var selectedType by remember { mutableStateOf(MetadataPayloadType.COVENANT_ATTESTATION) }
                var relayUri by remember { mutableStateOf("warp.plus/nQB8n") }
                var note by remember { mutableStateOf("") }
                var privacyMasked by remember { mutableStateOf(true) }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        modifier = Modifier.size(42.dp),
                        shape = RoundedCornerShape(12.dp),
                        color = ElectricCyan.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.5f))
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.EnhancedEncryption,
                                contentDescription = null,
                                tint = ElectricCyan
                            )
                        }
                    }
                    Column {
                        Text(
                            text = "Warp.plus Secure Exchange",
                            style = MaterialTheme.typography.titleLarge,
                            color = TextPrimary
                        )
                        Text(
                            text = "AES-256-GCM · Ephemeral zero-PII reward metadata",
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricCyan
                        )
                    }
                }

                Text(
                    text = "Select Metadata Payload",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MetadataPayloadType.entries.forEach { type ->
                        FilterChip(
                            selected = selectedType == type,
                            onClick = { selectedType = type },
                            label = { Text(type.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ElectricCyan.copy(alpha = 0.18f),
                                selectedLabelColor = ElectricCyan
                            )
                        )
                    }
                }

                OutlinedTextField(
                    value = relayUri,
                    onValueChange = { relayUri = it },
                    label = { Text("Warp.plus Peer Relay URI") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ElectricCyan,
                        unfocusedBorderColor = CyberBorder,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    )
                )

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Reward Metadata Note (Optional)") },
                    placeholder = { Text(selectedType.summary) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ElectricCyan,
                        unfocusedBorderColor = CyberBorder,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    )
                )

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = CyberSlate,
                    border = BorderStroke(1.dp, CyberBorder)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Shield,
                                contentDescription = null,
                                tint = MatrixEmerald
                            )
                            Column {
                                Text(
                                    text = "Zero-PII Privacy Masking",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "Blinds node identity into SHA-256 zk-commitment",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                            }
                        }
                        Switch(
                            checked = privacyMasked,
                            onCheckedChange = { privacyMasked = it },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = AbyssVoid,
                                checkedTrackColor = MatrixEmerald
                            )
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, CyberBorder)
                    ) {
                        Text("Cancel", color = TextSecondary)
                    }
                    Button(
                        onClick = { onTransmit(selectedType, note, relayUri, privacyMasked) },
                        modifier = Modifier
                            .weight(1.5f)
                            .testTag("warp_transmit_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElectricCyan,
                            contentColor = AbyssVoid
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Encrypt & Send", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun EnvelopeField(label: String, value: String, valueColor: androidx.compose.ui.graphics.Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = TextMuted)
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall,
            color = valueColor,
            fontWeight = FontWeight.SemiBold
        )
    }
}
