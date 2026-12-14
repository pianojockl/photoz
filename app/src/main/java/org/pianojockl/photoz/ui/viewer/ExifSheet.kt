@file:OptIn(ExperimentalMaterial3Api::class)

package org.pianojockl.photoz.ui.viewer

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.pianojockl.photoz.R
import org.pianojockl.photoz.data.media.PhotoExif
import org.pianojockl.photoz.data.smb.SmbEntry
import java.util.Locale

@Composable
fun ExifSheet(
    entry: SmbEntry,
    loadExif: suspend (SmbEntry) -> PhotoExif?,
    onDismiss: () -> Unit,
) {
    var loading by remember(entry.path.value) { mutableStateOf(true) }
    val exif by produceState<PhotoExif?>(
        initialValue = null,
        key1 = entry.path.value,
        key2 = entry.sizeBytes,
        key3 = entry.modifiedAt,
    ) {
        value = loadExif(entry)
        loading = false
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp),
        ) {
            Text(
                text = entry.name,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(12.dp))

            val data = exif
            if (data == null) {
                if (loading) {
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.padding(4.dp))
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.exif_reading),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(start = 16.dp),
                        )
                    }
                } else {
                    Text(
                        text = stringResource(R.string.exif_unavailable),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                SectionHeader(stringResource(R.string.exif_section_exposure))
                ExifRow(stringResource(R.string.exif_iso), data.iso)
                ExifRow(stringResource(R.string.exif_aperture), data.aperture)
                ExifRow(stringResource(R.string.exif_shutter), data.shutter)
                ExifRow(stringResource(R.string.exif_bias), data.exposureBias)
                ExifRow(
                    stringResource(R.string.exif_focal_length),
                    data.focalLength?.let { focal ->
                        data.focalLength35?.let { "$focal ($it equiv.)" } ?: focal
                    },
                )
                ExifRow(stringResource(R.string.exif_program), data.exposureProgram)
                ExifRow(stringResource(R.string.exif_exposure_mode), data.exposureMode)
                ExifRow(stringResource(R.string.exif_metering), data.meteringMode)
                ExifRow(stringResource(R.string.exif_white_balance), data.whiteBalance)
                ExifRow(stringResource(R.string.exif_flash), data.flash)

                SectionHeader(stringResource(R.string.exif_section_focus))
                ExifRow(stringResource(R.string.exif_af_type), data.afType)

                SectionHeader(stringResource(R.string.exif_section_camera))
                ExifRow(stringResource(R.string.exif_camera), data.model ?: data.make)
                ExifRow(stringResource(R.string.exif_lens), data.lens)
                ExifRow(stringResource(R.string.exif_taken), data.takenAt)
                ExifRow(
                    stringResource(R.string.exif_size),
                    if (data.width != null && data.height != null) {
                        "${data.width} × ${data.height}"
                    } else {
                        null
                    },
                )

                SectionHeader(stringResource(R.string.exif_section_location))
                val gps = data.gps
                if (gps == null) {
                    ExifRow(stringResource(R.string.exif_gps), stringResource(R.string.exif_gps_no))
                } else {
                    ExifRow(stringResource(R.string.exif_gps), stringResource(R.string.exif_gps_yes))
                    ExifRow(
                        stringResource(R.string.exif_coordinates),
                        String.format(Locale.US, "%.5f, %.5f", gps.latitude, gps.longitude),
                    )
                    ExifRow(stringResource(R.string.exif_altitude), gps.altitude)
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 16.dp, bottom = 4.dp),
    )
}

@Composable
private fun ExifRow(label: String, value: String?) {
    if (value.isNullOrBlank()) return
    Row(modifier = Modifier
        .fillMaxWidth()
        .padding(vertical = 3.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.42f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(0.58f),
        )
    }
}
