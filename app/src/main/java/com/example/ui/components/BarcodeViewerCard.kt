package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.ViewWeek
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.BarcodeFormatType
import com.example.data.model.OutletRecord
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.util.BarcodeGenerator
import com.example.util.ReverseGeocoder

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BarcodeViewerCard(
    outlet: OutletRecord,
    currentIndex: Int,
    totalCount: Int,
    barcodeFormat: BarcodeFormatType,
    onFormatChange: (BarcodeFormatType) -> Unit,
    onStepBack: () -> Unit,
    onStepNext: () -> Unit,
    onZoomQr: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current

    var resolvedGpsAddress by remember(outlet.outletCode, outlet.latLong, outlet.gpsAddress) {
        mutableStateOf(outlet.gpsAddress)
    }

    LaunchedEffect(outlet.outletCode, outlet.parsedLat, outlet.parsedLng, outlet.gpsAddress) {
        if (outlet.gpsAddress.isNotBlank()) {
            resolvedGpsAddress = outlet.gpsAddress
        } else {
            val lat = outlet.parsedLat
            val lng = outlet.parsedLng
            resolvedGpsAddress = if (lat != null && lng != null) {
                ReverseGeocoder.resolveAddress(context, lat, lng).orEmpty()
            } else {
                ""
            }
        }
    }

    val barcodeBitmap = remember(outlet.qrPayload, barcodeFormat) {
        BarcodeGenerator.generateBitmap(
            content = outlet.qrPayload,
            formatType = barcodeFormat,
            sizePx = 720
        )
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Format switcher + Counter Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Text(
                    text = "#${currentIndex + 1} / $totalCount",
                    style = MaterialTheme.typography.titleMedium,
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }

            SingleChoiceSegmentedButtonRow {
                SegmentedButton(
                    selected = barcodeFormat == BarcodeFormatType.QR_CODE,
                    onClick = { onFormatChange(BarcodeFormatType.QR_CODE) },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                    icon = {
                        Icon(
                            imageVector = Icons.Default.QrCode2,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                ) {
                    Text("QR", style = MaterialTheme.typography.labelMedium)
                }
                SegmentedButton(
                    selected = barcodeFormat == BarcodeFormatType.CODE_128,
                    onClick = { onFormatChange(BarcodeFormatType.CODE_128) },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                    icon = {
                        Icon(
                            imageVector = Icons.Default.ViewWeek,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                ) {
                    Text("1D", style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        // Main Barcode Frame (matches Image 3 top block: index number + crisp QR code)
        Surface(
            shape = MaterialTheme.shapes.large,
            color = Color.White,
            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
            shadowElevation = 3.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            AnimatedContent(
                targetState = Pair(outlet.qrPayload, barcodeFormat),
                label = "barcode_switch"
            ) { (_, format) ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onZoomQr() },
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Index header bar matching Image 3 ("1")
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFFF8FAFC))
                            .padding(vertical = 8.dp, horizontal = 14.dp)
                    ) {
                        Text(
                            text = "${currentIndex + 1}",
                            style = MaterialTheme.typography.titleLarge,
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF0F172A),
                            modifier = Modifier.align(Alignment.Center)
                        )
                        Icon(
                            imageVector = Icons.Default.Fullscreen,
                            contentDescription = "Perbesar QR Code",
                            tint = Color(0xFF475569),
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .size(20.dp)
                        )
                    }
                    HorizontalDivider(color = Color(0xFFCBD5E1), thickness = 1.dp)

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        if (barcodeBitmap != null) {
                            Image(
                                bitmap = barcodeBitmap.asImageBitmap(),
                                contentDescription = "Barcode untuk ${outlet.outletName} (${outlet.qrPayload})",
                                contentScale = ContentScale.Fit,
                                modifier = if (format == BarcodeFormatType.QR_CODE) {
                                    Modifier.size(216.dp)
                                } else {
                                    Modifier
                                        .fillMaxWidth()
                                        .height(110.dp)
                                }
                            )
                        } else {
                            Text(
                                text = "Gagal membuat barcode",
                                color = Color(0xFFDC2626),
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }

                    if (format == BarcodeFormatType.CODE_128 || outlet.barcodeValue.isNotBlank()) {
                        Text(
                            text = outlet.qrPayload,
                            style = MaterialTheme.typography.titleSmall,
                            fontFamily = JetBrainsMonoFamily,
                            color = Color(0xFF0F172A),
                            modifier = Modifier.padding(bottom = 12.dp)
                        )
                    }
                }
            }
        }

        // Stepper Row: ◀ BACK   NEXT ▶ positioned between barcode serial number and outlet name
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            FilledTonalButton(
                onClick = onStepBack,
                enabled = totalCount > 1,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .weight(1f)
                    .height(54.dp)
                    .testTag("viewer_back_button")
            ) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier
                        .size(20.dp)
                        .rotate(180f)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.btn_back),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            FilledTonalButton(
                onClick = onStepNext,
                enabled = totalCount > 1,
                shape = MaterialTheme.shapes.medium,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(54.dp)
                    .testTag("viewer_next_button")
            ) {
                Text(
                    text = stringResource(R.string.btn_next),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // Structured Outlet Details Table
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.outline),
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // NAMA OUTLET centered + CYCLE & VISIT DAY
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = outlet.outletName,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        MetaPill(outlet.cycle)
                        MetaPill(outlet.visitDay)
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                DetailTableRow(
                    label = stringResource(R.string.label_outlet_code),
                    value = outlet.outletCode,
                    trailingAction = {
                        IconButton(
                            onClick = {
                                clipboardManager.setText(AnnotatedString(outlet.outletCode))
                                onShowMessage("Kode outlet disalin: ${outlet.outletCode}")
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = "Salin kode outlet",
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                DetailTableRow(
                    label = stringResource(R.string.label_route_id),
                    value = outlet.routeId.ifBlank { "-" }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                DetailTableRow(
                    label = stringResource(R.string.label_muh_id),
                    value = outlet.muhId.ifBlank { "-" }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                DetailTableRow(
                    label = stringResource(R.string.label_muh_name),
                    value = outlet.muhName.ifBlank { "-" },
                    maxLines = 2
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                DetailTableRow(
                    label = stringResource(R.string.label_latitude),
                    value = outlet.latitude.ifBlank { "-" }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                DetailTableRow(
                    label = stringResource(R.string.label_longitude),
                    value = outlet.longitude.ifBlank { "-" }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                DetailTableRow(
                    label = stringResource(R.string.label_latlong),
                    value = outlet.latLong.ifBlank { "-" },
                    trailingAction = if (outlet.hasValidCoordinates) {
                        {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = {
                                        clipboardManager.setText(AnnotatedString(outlet.latLong))
                                        onShowMessage("Koordinat disalin: ${outlet.latLong}")
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ContentCopy,
                                        contentDescription = "Salin koordinat",
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        val uri = Uri.parse(
                                            "geo:${outlet.parsedLat},${outlet.parsedLng}?q=${outlet.parsedLat},${outlet.parsedLng}(${Uri.encode(outlet.outletName)})"
                                        )
                                        val intent = Intent(Intent.ACTION_VIEW, uri)
                                        runCatching { context.startActivity(intent) }
                                            .onFailure {
                                                onShowMessage("Tidak ada aplikasi peta terpasang")
                                            }
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Map,
                                        contentDescription = "Buka di Peta",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    } else null
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (resolvedGpsAddress.isNotBlank()) {
                                Modifier.clickable {
                                    clipboardManager.setText(AnnotatedString(resolvedGpsAddress))
                                    onShowMessage("Alamat disalin")
                                }
                            } else {
                                Modifier
                            }
                        )
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = resolvedGpsAddress.ifBlank { "-" },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun DetailTableRow(
    label: String,
    value: String,
    maxLines: Int = 1,
    trailingAction: (@Composable () -> Unit)? = null
) {
    val verticalPadding = if (trailingAction != null) 0.dp else 5.dp
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = verticalPadding),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.width(114.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Start,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = ":",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontFamily = JetBrainsMonoFamily,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (trailingAction != null) {
            trailingAction()
        }
    }
}

@Composable
private fun MetaPill(text: String) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}
