# Korrekturspiegel

Native Android-App, die Lehrkräften bei der Korrektur handschriftlicher deutscher
Schülerarbeiten hilft. Die App überträgt eine gescannte Seite zeilenweise in Text,
macht unsichere Erkennungen sichtbar und lässt jede Zeile von Hand nachbearbeiten.

**Die App ist eine Korrekturhilfe. Sie bewertet nicht, vergibt keine Note und
zählt keine Fehler.**

Package: `de.hstre.korrekturspiegel`

---

## Stand der Umsetzung

Umgesetzt sind **Meilenstein 0** (Projektgrundlage) und **Meilenstein 1**
(Scan und lokale OCR).

| Meilenstein | Inhalt | Stand |
|---|---|---|
| 0 | Projekt, Compose-Navigation, Startseite, Einstellungen, Debug-APK, README | fertig |
| 1 | Scan/Import, lokale OCR, Zeilenpositionen, blaue Unsicherheiten, Zeilenbearbeitung, temporäre Sitzung | fertig |
| 2 | Positionsgleiche PDF-Ausgabe, Druckvorschau, Android-Druckdialog | **nicht begonnen** |
| 3 | OpenRouter-Korrektur, verschlüsselter API-Key, roter Diff | **nicht begonnen** |
| 4 | OpenRouter-OCR, Vergleich mit lokaler OCR, Zeilenzuordnung | **nicht begonnen** |
| 5 | Praxistest | **nicht begonnen** |

Was in der App **nicht** vorhanden ist: PDF, Drucken, OpenRouter, API-Key-Feld,
Korrekturvorschläge, roter Diff, mehrseitige Arbeiten. Es gibt dafür auch keine
Platzhalter-Schaltflächen, die etwas anderes vortäuschen.

---

## Was die App aktuell kann

1. **Neue Arbeit** — eine Seite über den ML Kit Document Scanner erfassen oder
   über das Storage Access Framework aus der Galerie importieren.
2. **Scan kontrollieren** — Vorschau mit Quelle und Pixelmaßen.
3. **Lokale Texterkennung** — ML Kit Text Recognition V2 (lateinische Schrift),
   vollständig auf dem Gerät.
4. **Transkription prüfen** — je Zeile eine Karte mit
   - Bildausschnitt der handschriftlichen Zeile,
   - erkanntem Text, unsichere Stellen **blau**,
   - möglichen Lesarten,
   - „Bearbeiten“ (ohne automatische Rechtschreibkorrektur der Tastatur),
   - Zeile darüber/darunter verbinden, an der Cursorposition teilen, löschen,
     leere Zeile einfügen.
5. **Transkription bestätigen** — der Zustand wird gespeichert; er ist ab
   Meilenstein 3 die Voraussetzung für einen Korrekturvorschlag.
6. **Letzte Sitzung fortsetzen** — erscheint nur, wenn wirklich eine temporäre
   Sitzung samt Bild vorliegt.
7. **Alle temporären Daten löschen** — mit Rückfrage.

Original und Korrektur sind strikt getrennt: die Transkription überträgt
buchstabengetreu. Rechtschreibfehler, Groß-/Kleinschreibung, Satzzeichen,
Grammatik, Wortwahl und Zeilenumbrüche bleiben unverändert. `originalText` (Ausgabe
der Engine) und `editedText` (Fassung des Nutzers) werden getrennt gespeichert,
damit nachvollziehbar bleibt, was die Erkennung geliefert hat.

---

## Bauen und installieren

### Voraussetzungen

- JDK 17 oder neuer (getestet mit OpenJDK 21)
- Android SDK mit Plattform **API 37** und Build-Tools **37.0.0**
- Kein Android Studio erforderlich; der Gradle-Wrapper ist enthalten.

Das SDK-Verzeichnis entweder über die Umgebungsvariable `ANDROID_HOME` setzen
oder in `local.properties` eintragen (die Datei ist nicht im Repository):

```properties
sdk.dir=/pfad/zum/android-sdk
```

Fehlt das SDK, lässt es sich ohne Android Studio einrichten:

```bash
# Kommandozeilenwerkzeuge entpacken nach $ANDROID_HOME/cmdline-tools/latest
sdkmanager "platform-tools" "platforms;android-37.0" "build-tools;37.0.0"
```

### Befehle

```bash
./gradlew test            # Unit-Tests (JVM, ohne Gerät)
./gradlew assembleDebug   # Debug-APK bauen
```

Die Debug-APK liegt danach unter:

```
app/build/outputs/apk/debug/app-debug.apk
```

### Auf dem Telefon installieren

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Alternativ die Datei auf das Gerät kopieren und dort öffnen; dafür muss
„Installation aus unbekannten Quellen“ für die verwendete Dateiverwaltung
erlaubt sein.

Die APK ist mit dem Debug-Schlüssel signiert und damit direkt installierbar.
Sie ist rund **57 MB** groß, weil das OCR-Modell im APK enthalten ist und die
App dadurch offline erkennt.

### Gerätetests

```bash
./gradlew connectedDebugAndroidTest   # braucht Gerät oder Emulator
```

---

## Einschränkungen der lokalen Handschrifterkennung

Das ist der wichtigste Punkt für die Praxis. **ML Kit Text Recognition V2 ist
ein Modell für gedruckten Text, keine Handschrifterkennung.** Es gibt für die
lokale Erkennung keine Zusage über die Trefferquote bei Handschrift.

Konkret zu erwarten:

- **Verbundene Handschrift** wird häufig nur teilweise oder falsch erkannt.
  Ganze Wörter können ausfallen, ganze Zeilen können fehlen.
- **Keine Konfidenzwerte.** `Text.Line.getConfidence()` und
  `Text.Element.getConfidence()` liefern beim gebündelten Latin-Modell in der
  Praxis keinen brauchbaren Wert (0.0 bzw. NaN). Die App behandelt das als
  „kein Wert vorhanden“ und **nicht** als Fehler — so verlangt es die
  Spezifikation. Folge: der einstellbare Schwellenwert greift bei der lokalen
  Erkennung derzeit meist gar nicht. Die blaue Markierung entsteht dann nur noch
  über die übrigen Regeln (leerer Text, ungewöhnliche Zeichen).
  **Eine Zeile ohne blaue Markierung ist deshalb nicht als „sicher erkannt“ zu
  lesen.** Jede Zeile muss gegen den Bildausschnitt geprüft werden.
- **Zeilenbildung ist eine Schätzung.** ML Kit gruppiert nach Textblöcken. Zwei
  handschriftliche Zeilen können zu einer zusammengefasst werden, eine Zeile kann
  in zwei zerfallen. Dafür gibt es „verbinden“ und „teilen“.
- **Durchstreichungen und Einfügungen** (Wörter über der Zeile, Einfügepfeile)
  werden nicht als solche erkannt. Durchgestrichenes erscheint gegebenenfalls als
  normaler Text, Einfügungen landen als eigene Zeile an ihrer Bildposition.
- **Satzzeichen** sind besonders unzuverlässig: Kommata, Punkte und
  Anführungszeichen gehen bei Handschrift oft verloren. Das betrifft ausgerechnet
  eine der drei Korrekturkategorien.
- **Schwache Beleuchtung, Schatten, Schrägaufnahmen** verschlechtern das Ergebnis
  deutlich. Der Document Scanner richtet zwar aus und schneidet zu, kann fehlende
  Bildinformation aber nicht ersetzen.
- **Blasse Bleistiftschrift** und **Lineatur, die die Schrift schneidet** führen
  zu Ausfällen.
- **Nur lateinische Schrift.** Umlaute und ß funktionieren; andere Schriftsysteme
  sind nicht eingebunden.
- **Genau eine Seite** pro Sitzung.
- Kein Vergleich zweier Engines und keine Selbstmeldung eines Modells als
  unsicher — das sind Quellen von Unsicherheit aus Abschnitt 6.3 der
  Spezifikation, die erst mit Meilenstein 4 dazukommen.

Praktische Konsequenz: die lokale OCR liefert zuverlässig die **Zeilenpositionen**
und einen **Rohentwurf** des Textes. Die Textgenauigkeit bei echter Handschrift
muss durch die manuelle Nachbearbeitung hergestellt werden. Die spätere
OpenRouter-OCR (Meilenstein 4) ist genau für diese Lücke vorgesehen.

Der Dokumentenscanner selbst benötigt aktuelle Google Play services. Fehlt er auf
dem Gerät, meldet die App das verständlich und der Galerie-Import bleibt nutzbar.
Eine eigene Kameraaufnahme über CameraX ist noch nicht umgesetzt.

---

## Datenschutz: was tatsächlich passiert

Was die App selbst tut:

- Seitenbild in `cacheDir/korrekturspiegel-bilder/`, Sitzungs-JSON in
  `filesDir/korrekturspiegel-sitzung/` — beides privater App-Speicher.
- Kein Schreiben in öffentlich sichtbare Fotoordner.
- `allowBackup="false"` plus `data_extraction_rules.xml`, die Cloud-Backup und
  Gerätewechsel-Transfer für alle Bereiche ausschließen.
- Keine Schülernamen, keine Gesichtserkennung, keine eigene Telemetrie, keine
  Werbung, keine Analytics-SDKs, keine Crash-Uploads.
- Die App deklariert selbst **keine** Berechtigung. Der Dokumentenscanner läuft
  in Google Play services (deshalb keine CAMERA-Berechtigung), der Import nutzt
  das Storage Access Framework.
- Beim Start werden liegengebliebene Bilder älterer Sitzungen (> 24 h) entfernt.
- „Alle temporären Daten löschen“ räumt Sitzung, Bild und den App-Cache.

Was **nicht** in der Hand dieser App liegt und von Abschnitt 13 der
Spezifikation abweicht:

> Die verwendeten ML-Kit-Bibliotheken von Google übertragen eigene Nutzungs- und
> Leistungsmetriken an Google. Deshalb enthält das zusammengeführte Manifest
> `android.permission.INTERNET` und `android.permission.ACCESS_NETWORK_STATE`,
> eingebracht über `com.google.android.datatransport:transport-backend-cct` in
> der ML-Kit-Abhängigkeitskette. Google nennt in den ML-Kit-Nutzungsbedingungen
> keinen Abschalter dafür. Betroffen sind Angaben zur Nutzung der Schnittstelle,
> nicht der erkannte Schülertext. Der Programmcode dieser App stellt keine
> Netzverbindung her.

Dieser Punkt steht auch in der App unter *Einstellungen → Was das Gerät verlässt*,
damit die Aussage gegenüber der Lehrkraft nicht schöner ist als die Wirklichkeit.
Wer das ausschließen muss, kann das Gerät für die Korrektur in den Flugmodus
setzen: die lokale Erkennung braucht kein Netz.

---

## Architektur

Bewusst klein gehalten: Compose-UI, ViewModels, eine Repository-Schicht, getrennte
OCR-Engines, Coroutines/Flow, `kotlinx.serialization` für JSON. Kein
Dependency-Injection-Framework — ein `AppContainer` genügt. Keine leeren
Abstraktionsschichten.

```
app/src/main/java/de/hstre/korrekturspiegel/
  MainActivity.kt
  KorrekturspiegelApplication.kt
  AppContainer.kt                       Abhängigkeitsgraph
  ui/
    KorrekturspiegelNavHost.kt          Navigation (home, scan, review, settings)
    ViewModelFactories.kt
    home/       HomeScreen, HomeViewModel
    scan/       ScanScreen, ScanViewModel
    review/     ReviewScreen, ReviewViewModel, LineReviewCard
    settings/   SettingsScreen, SettingsViewModel
    components/ TranscriptionText (blaue Markierung), LineCropImage
    theme/      Theme.kt (Farbbedeutungen)
  domain/
    model/      OcrModels, CorrectionModels, WorkSession
    ocr/        OcrEngine, LineOrdering, UncertaintyDetector,
                OcrElementSpans, LineEditor
  data/
    scanner/    DocumentScanner (ML Kit Document Scanner)
    ocr/        LocalMlKitOcrEngine, FakeOcrEngine (mit SampleOcrPages),
                SampleStudentText, DemoPageRenderer
    session/    SessionRepository, PageImageRepository
    settings/   SettingsRepository (DataStore)
  util/         CoordinateMapper, ImageUtils, CacheCleaner
```

Noch nicht vorhanden, weil zu späteren Meilensteinen gehörend:
`domain/correction/`, `domain/pdf/`, `data/openrouter/`, `data/security/`.

### OCR-Schnittstelle

```kotlin
interface OcrEngine {
    val id: String
    val displayName: String
    val requiresNetwork: Boolean
    suspend fun recognize(image: OcrInputImage): Result<OcrPage>
}
```

`OcrInputImage` verweist auf eine Datei, nicht auf ein `Bitmap`. So bleibt die
Domänenschicht frei vom Android-Framework und in JVM-Tests prüfbar. Die lokale
Engine bekommt einen `bitmapLoader` injiziert und benutzt damit dasselbe
zwischengespeicherte Bild wie die Oberfläche — nur so beziehen sich
OCR-Koordinaten und Zeilenausschnitte auf exakt dasselbe Bild.

### Koordinaten

Alle Begrenzungsboxen werden zusätzlich normalisiert gespeichert
(`x = Pixel / Bildbreite`, `y = Pixel / Bildhöhe`, Werte 0.0 – 1.0), damit die
Zeilenpositionen in Meilenstein 2 unabhängig von der Bildauflösung auf eine
A4-Seite abgebildet werden können. `LineOrdering.medianLineSpacing()` gibt es
bereits, weil die Berechnung zur Zeilenordnung gehört; die Bandhöhe des Ausdrucks
wird darauf aufbauen.

### Zeilenreihenfolge

Sortiert wird primär nach `boundingBox.top`, bei nahezu gleicher Höhe nach
`boundingBox.left`. Umgesetzt als Gruppierung in Bänder, nicht als Comparator mit
Toleranz: eine Toleranz im Vergleich ist nicht transitiv und lässt `sortedWith`
mit „Comparison method violates its general contract“ scheitern. Die Toleranz wird
gegen die *erste* Zeile eines Bandes geprüft, damit sich viele leicht versetzte
Zeilen nicht zu einem einzigen Band aufsummieren.

### Unsicherheit

`UncertaintyDetector` markiert:

1. vorhandene Konfidenz unterhalb des Schwellenwerts (Standard 0.75, in den
   Einstellungen änderbar),
2. Elemente ohne erkannten Text,
3. ungewöhnliche Zeichen, die in deutschem Schülertext nicht vorkommen.

Ein **fehlender** Konfidenzwert gilt ausdrücklich nicht als Fehler.

### Farben

Gleiche Bedeutung in Oberfläche und späterem Ausdruck: schwarz = normaler Text,
**blau** = unsichere Erkennung, **rot** = Korrekturvorschlag (ab Meilenstein 3),
hellgrau = Hilfsangaben.

---

## Tests

### Unit-Tests (`./gradlew test`)

73 Tests, alle grün. Ohne Gerät, ohne Netz, ohne echte OCR.

| Testklasse | Prüft |
|---|---|
| `LineOrderingTest` | Sortierung nach Position, Toleranzverhalten, Median-Berechnungen |
| `CoordinateMapperTest` | Normalisierung, Begrenzung, Division durch Null, Rückrechnung, `expand`, `union` |
| `UncertaintyDetectorTest` | Schwellenwert, fehlende Konfidenz, leere Zeile, Ersatzzeichen, Zusammenfassen |
| `OcrElementSpansTest` | Zeichenoffsets der Wörter, Wiederholungen, Umlaute, nicht auffindbare Wörter |
| `LineEditorTest` | Textänderung, verbinden, teilen, löschen, leere Zeile, Verschiebung der Unsicherheiten |
| `UncertaintyHighlightTest` | blaue Einfärbung, Robustheit gegen ungültige Indizes |
| `SessionSerializationTest` | Sitzung speichern/lesen, unbekannte Felder |
| `FakeOcrEngineTest` | Attrappe, buchstabengetreue Beispieldaten, Boxen im Bild |
| `CacheCleanerTest` | Löschen temporärer Daten, Altersgrenze, Rekursion |

### Gerätetests (`./gradlew connectedDebugAndroidTest`)

`AppFlowTest` (Startbildschirm, Scan-Einstiege, Einstellungen, Löschabfrage,
Navigation) und `LineReviewCardTest` (Zeile bearbeiten, abbrechen, an der
Cursorposition teilen, Zeilenoperationen, leere Zeile).

**Diese Tests sind geschrieben und übersetzen fehlerfrei
(`./gradlew assembleDebugAndroidTest`), wurden aber nicht ausgeführt**, weil in
der Entwicklungsumgebung kein Gerät und kein Emulator zur Verfügung stand. Sie
sind damit nicht als „bestanden“ zu betrachten.

### Attrappen

`FakeOcrEngine` liefert feste Testdaten (`SampleOcrPages` / `SampleStudentText` —
erfundene deutsche Sätze mit typischen Fehlern) und ist nur für Tests gedacht; sie
wird in der App **nicht** als Erkennungsmodus angeboten.

Im Debug-Build gibt es im Scan-Bildschirm „Demo-Seite erzeugen“. Das zeichnet eine
künstliche Seite in ein Bitmap, auf das anschließend die **echte** lokale OCR
angewandt wird. Es werden keine Erkennungsergebnisse vorgetäuscht. Einschränkung:
die Demo-Seite ist gedruckt, nicht handschriftlich — sie zeigt den Ablauf und die
Positionstreue, nicht die Erkennungsqualität bei Handschrift.

Es finden in den automatisierten Tests keine OpenRouter-Aufrufe statt; OpenRouter
ist noch überhaupt nicht eingebunden.

---

## Versionen

Vor dem Einbau gegen die Repositories `dl.google.com/dl/android/maven2` und
`repo1.maven.org` geprüft und auf die jeweils aktuell stabile Fassung gesetzt
(Stand 2026-07-30). Keine Alpha-, Beta- oder RC-Versionen.

| Baustein | Version |
|---|---|
| Gradle | 9.6.1 |
| Android Gradle Plugin | 9.3.1 |
| Kotlin (Compose-/Serialization-Plugin) | 2.4.10 |
| compileSdk / targetSdk | 37 |
| minSdk | 26 |
| Compose BOM | 2026.06.01 |
| Navigation Compose | 2.9.8 |
| Lifecycle | 2.11.0 |
| DataStore Preferences | 1.2.1 |
| kotlinx.serialization | 1.11.0 |
| Coroutines | 1.11.0 |
| ML Kit Text Recognition | 16.0.1 |
| ML Kit Document Scanner | 16.0.0 |

Kompatibilität mit `minSdk 26`: alle ML-Kit- und AndroidX-Bibliotheken setzen
`minSdk 21` oder niedriger.

**Hinweis zu AGP 9:** Ab AGP 9.0 ist die Kotlin-Unterstützung im Android-Plugin
eingebaut. Das Plugin `org.jetbrains.kotlin.android` darf nicht mehr angewandt
werden (der Build bricht sonst ab). Die eigenständigen Compiler-Plugins für
Compose und Serialization werden weiterhin angewandt.

---

## Bekannte Einschränkungen (Zusammenfassung)

- Lokale Handschrifterkennung nur begrenzt brauchbar — siehe eigener Abschnitt.
- Keine Konfidenzwerte vom gebündelten Latin-Modell; der Schwellenwert greift
  dadurch bei der lokalen Erkennung meist nicht.
- Genau eine Seite pro Sitzung, genau eine Sitzung zur Zeit.
- Kein CameraX-Fallback; ohne Dokumentenscanner bleibt der Galerie-Import.
- „Zeile teilen“ teilt die Begrenzungsbox waagerecht (obere/untere Hälfte). Das
  passt zum häufigen Fall zweier zusammengefasster handschriftlicher Zeilen, nicht
  zu zwei Textspalten in einer Zeile.
- Manuelle Änderung einer Zeile löscht deren blaue Markierungen: der Nutzer hat
  die Stelle gelesen und entschieden.
- Arbeitsbild auf 4096 px an der langen Kante begrenzt (Speicherschutz);
  JPEG-Qualität 95, damit Satzzeichen erhalten bleiben.
- Gerätetests nicht ausgeführt (kein Emulator in der Bauumgebung).
- Die Compose-Testregeln nutzen absichtlich noch die stabile v1-Variante; die
  neuen `junit4.v2`-Regeln verlangen möglicherweise zusätzliche Synchronisierung
  und werden erst nach einem Gerätedurchlauf übernommen.
- `CorrectionCategory`, `CorrectionChange` und `CorrectedLine` sind als Teil des
  Datenmodells definiert, aber noch unbenutzt — es gibt keine Korrektur-Engine.

---

## Nicht-Ziele

Keine automatische Benotung, kein Fehlerquotient, kein Notenvorschlag, kein
Überschreiben der Handschrift, keine Schülerverwaltung, keine Klassenlisten, keine
Konten, keine Cloud-Synchronisation, kein Webportal, keine Statistik, keine
Lernstandsdiagnose, keine Stilbewertung, keine Plagiatserkennung.
