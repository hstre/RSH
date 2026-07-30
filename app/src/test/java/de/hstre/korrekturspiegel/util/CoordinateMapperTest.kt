package de.hstre.korrekturspiegel.util

import de.hstre.korrekturspiegel.domain.model.NormalizedRect
import org.junit.Assert.assertEquals
import org.junit.Test

class CoordinateMapperTest {

    @Test
    fun `normalisiert Pixel auf Werte zwischen 0 und 1`() {
        val rect = CoordinateMapper.normalize(
            left = 100,
            top = 200,
            right = 500,
            bottom = 260,
            imageWidth = 1000,
            imageHeight = 2000,
        )

        assertEquals(0.10f, rect.left, 1e-6f)
        assertEquals(0.10f, rect.top, 1e-6f)
        assertEquals(0.50f, rect.right, 1e-6f)
        assertEquals(0.13f, rect.bottom, 1e-6f)
        assertEquals(0.40f, rect.width, 1e-6f)
        assertEquals(0.03f, rect.height, 1e-6f)
    }

    @Test
    fun `begrenzt Koordinaten ausserhalb des Bildes auf den Rand`() {
        val rect = CoordinateMapper.normalize(
            left = -50,
            top = -10,
            right = 1400,
            bottom = 2500,
            imageWidth = 1000,
            imageHeight = 2000,
        )

        assertEquals(0f, rect.left, 1e-6f)
        assertEquals(0f, rect.top, 1e-6f)
        assertEquals(1f, rect.right, 1e-6f)
        assertEquals(1f, rect.bottom, 1e-6f)
    }

    @Test
    fun `korrigiert vertauschte Kanten`() {
        val rect = CoordinateMapper.normalize(
            left = 500,
            top = 400,
            right = 100,
            bottom = 200,
            imageWidth = 1000,
            imageHeight = 1000,
        )

        assertEquals(0.1f, rect.left, 1e-6f)
        assertEquals(0.5f, rect.right, 1e-6f)
        assertEquals(0.2f, rect.top, 1e-6f)
        assertEquals(0.4f, rect.bottom, 1e-6f)
    }

    @Test
    fun `ungueltige Bildmasse erzeugen ein leeres Rechteck statt einer Division durch Null`() {
        assertEquals(
            NormalizedRect.EMPTY,
            CoordinateMapper.normalize(0, 0, 10, 10, imageWidth = 0, imageHeight = 100),
        )
        assertEquals(
            NormalizedRect.EMPTY,
            CoordinateMapper.normalize(0, 0, 10, 10, imageWidth = 100, imageHeight = 0),
        )
        assertEquals(
            NormalizedRect.EMPTY,
            CoordinateMapper.normalize(0, 0, 10, 10, imageWidth = -5, imageHeight = -5),
        )
    }

    @Test
    fun `Hin und Rueckrechnung ergibt bei exakt darstellbaren Werten dieselben Pixel`() {
        // 0.125 / 0.5 sind in Gleitkomma exakt darstellbar.
        val normalized = CoordinateMapper.normalize(125, 250, 500, 1000, 1000, 2000)

        val pixels = CoordinateMapper.toPixels(normalized, 1000, 2000)

        assertEquals(125, pixels.left)
        assertEquals(250, pixels.top)
        assertEquals(500, pixels.right)
        assertEquals(1000, pixels.bottom)
    }

    @Test
    fun `Hin und Rueckrechnung bleibt bei krummen Werten innerhalb eines Pixels`() {
        // A4 bei 150 dpi: die Bruchteile sind nicht exakt darstellbar, deshalb
        // wird nur Pixelgenauigkeit zugesichert. Fuer Zeilenausschnitte und
        // PDF-Positionen ist ein Pixel Abweichung ohne Bedeutung.
        val width = 1240
        val height = 1754
        val normalized = CoordinateMapper.normalize(124, 175, 1116, 245, width, height)

        val pixels = CoordinateMapper.toPixels(normalized, width, height)

        assertEquals(124.0, pixels.left.toDouble(), 1.0)
        assertEquals(175.0, pixels.top.toDouble(), 1.0)
        assertEquals(1116.0, pixels.right.toDouble(), 1.0)
        assertEquals(245.0, pixels.bottom.toDouble(), 1.0)
    }

    @Test
    fun `sehr flaches Rechteck behaelt mindestens einen Pixel Hoehe`() {
        val flat = NormalizedRect(0.5f, 0.5f, 0.5001f, 0.50001f)

        val pixels = CoordinateMapper.toPixels(flat, 1000, 1000)

        assert(pixels.width >= 1) { "Breite war ${pixels.width}" }
        assert(pixels.height >= 1) { "Hoehe war ${pixels.height}" }
    }

    @Test
    fun `toPixels bleibt bei ungueltigen Bildmassen bei Null`() {
        val pixels = CoordinateMapper.toPixels(NormalizedRect(0f, 0f, 1f, 1f), 0, 0)

        assertEquals(0, pixels.width)
        assertEquals(0, pixels.height)
    }

    @Test
    fun `expand vergroessert anteilig und begrenzt auf das Bild`() {
        val rect = NormalizedRect(0.20f, 0.40f, 0.60f, 0.50f)

        val expanded = CoordinateMapper.expand(rect, horizontalFraction = 0.5f, verticalFraction = 1f)

        // Breite 0.40 -> Rand 0.20 je Seite; Hoehe 0.10 -> Rand 0.10 je Seite.
        assertEquals(0.0f, expanded.left, 1e-6f)
        assertEquals(0.30f, expanded.top, 1e-6f)
        assertEquals(0.80f, expanded.right, 1e-6f)
        assertEquals(0.60f, expanded.bottom, 1e-6f)
    }

    @Test
    fun `union umschliesst beide Rechtecke`() {
        val a = NormalizedRect(0.1f, 0.1f, 0.4f, 0.2f)
        val b = NormalizedRect(0.3f, 0.15f, 0.9f, 0.28f)

        val union = a.union(b)

        assertEquals(NormalizedRect(0.1f, 0.1f, 0.9f, 0.28f), union)
    }
}
