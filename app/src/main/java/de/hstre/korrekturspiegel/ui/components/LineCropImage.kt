package de.hstre.korrekturspiegel.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.hstre.korrekturspiegel.domain.model.NormalizedRect
import de.hstre.korrekturspiegel.util.CoordinateMapper
import de.hstre.korrekturspiegel.util.ImageUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Breitenbegrenzung eines Zeilenausschnitts in Pixeln. */
private const val MAX_CROP_WIDTH_PX = 1400

/**
 * Zeigt den Bildausschnitt einer handschriftlichen Zeile.
 *
 * Der Ausschnitt wird ausserhalb des Compose-Threads berechnet und an
 * Zeilen-Id und Rechteck gebunden zwischengespeichert, damit das Scrollen in
 * der Pruefansicht nicht ruckelt.
 */
@Composable
fun LineCropImage(
    pageBitmap: Bitmap?,
    boundingBox: NormalizedRect,
    lineNumber: Int,
    modifier: Modifier = Modifier,
) {
    // Etwas Rand, damit Ober- und Unterlaengen sowie Satzzeichen sichtbar sind.
    val paddedBox = CoordinateMapper.expand(
        rect = boundingBox,
        horizontalFraction = 0.01f,
        verticalFraction = 0.22f,
    )

    val crop by produceState<Bitmap?>(initialValue = null, pageBitmap, paddedBox) {
        val source = pageBitmap
        value = if (source == null || source.isRecycled) {
            null
        } else {
            withContext(Dispatchers.Default) {
                runCatching {
                    ImageUtils.crop(source, paddedBox, maxWidth = MAX_CROP_WIDTH_PX)
                }.getOrNull()
            }
        }
    }

    val cropBitmap = crop
    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 34.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (cropBitmap != null && !cropBitmap.isRecycled) {
            Image(
                bitmap = cropBitmap.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.FillWidth,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { contentDescription = "Bildausschnitt der Zeile $lineNumber" },
            )
        } else {
            Text(
                text = "Kein Bildausschnitt verfügbar",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .height(34.dp)
                    .padding(horizontal = 8.dp, vertical = 9.dp),
            )
        }
    }
}
