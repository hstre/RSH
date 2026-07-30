# Korrekturspiegel

Native Android-App, die Lehrkräften bei der Korrektur handschriftlicher deutscher
Schülerarbeiten hilft. Die App überträgt eine gescannte Seite zeilenweise in Text,
macht unsichere Erkennungen sichtbar und lässt jede Zeile von Hand nachbearbeiten.

**Die App ist eine Korrekturhilfe. Sie bewertet nicht, vergibt keine Note und
zählt keine Fehler.**

Package: `de.hstre.korrekturspiegel`

---

## Stand der Umsetzung

Umgesetzt sind die Meilensteine **0** (Projektgrundlage), **1** (Scan und
lokale OCR), **2** (positionsgleiche PDF-Ausgabe, Vorschau, Druck) und **3**
(Korrekturvorschläge mit rotem Diff) sowie die **Cloud-Vision-Erkennung** als
zweite, optionale OCR-Engine.

Damit ist die in Abschnitt 17 der Spezifikation beschriebene *erste brauchbare
Version* inhaltlich vollständig. Offen bleibt der Praxistest auf einem Gerät.

| Meilenstein | Inhalt | Stand |
|---|---|---|
| 0 | Projekt, Compose-Navigation, Startseite, Einstellungen, Debug-APK, README | fertig |
| 1 | Scan/Import, lokale OCR, Zeilenpositionen, blaue Unsicherheiten, Zeilenbearbeitung, temporäre Sitzung | fertig |
| 4′ | Cloud-Vision-OCR als zweite Engine, verschlüsselter API-Key, EU-Endpunkt | fertig |
| 2 | Positionsgleiche PDF-Ausgabe, Druckvorschau, PDF speichern, Druckdialog | fertig |
| 3 | OpenRouter-Korrektur, Antwortprüfung, lokaler Diff, roter Ausdruck | fertig |
| 5 | Praxistest auf einem Gerät | **offen** |

Meilenstein 4 war ursprünglich als OpenRouter-Vision-OCR geplant. Er wurde für
die **Erkennung** durch Google Cloud Vision ersetzt und vorgezogen — Begründung
im Abschnitt „Warum Cloud Vision statt eines Sprachmodells". Für die
**Korrektur** bleibt es bei OpenRouter: dort ist ein Sprachmodell genau richtig,
weil Korrigieren erwünscht ist.

Was in der App **nicht** vorhanden ist: mehrseitige Arbeiten, Grammatikkorrektur
(laut Spezifikation ausdrücklich kein Teil des MVP) und der automatische
Vergleich zweier OCR-Engines. Ohne angeforderte Korrektur ist die untere Zeile
jedes Zeilenbandes eine gekennzeichnete Kopie der Transkription — das steht so
in der App und als Fußzeile auf dem Ausdruck, damit der Druck nicht wie eine
geprüfte Korrektur wirkt.

---

## Was die App aktuell kann

1. **Neue Arbeit** — eine Seite über den ML Kit Document Scanner erfassen oder
   über das Storage Access Framework aus der Galerie importieren.
2. **Scan kontrollieren** — Vorschau mit Quelle und Pixelmaßen.
3. **Texterkennung** in einem von zwei Modi (umschaltbar in den Einstellungen):
   - **Lokal (ML Kit)** — Standard, offline, ohne Konto.
   - **Cloud Vision** — überträgt das Seitenbild an Google (EU-Endpunkt),
     erkennt Handschrift deutlich besser und liefert Sicherheitswerte je Wort.
     Vor jeder Übertragung wird ausdrücklich nachgefragt.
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
7. **Korrekturvorschläge** — erst nach Bestätigung der Transkription, mit
   Rückfrage vor der Übertragung. Oben die Schülerfassung unverändert, unten die
   Korrektur mit **rot** markierten Änderungen. Nur Rechtschreibung,
   Groß-/Kleinschreibung und Interpunktion.
8. **Druckvorschau** — A4 hoch, jede erkannte Zeile als positionsgleiches Band:
   oben die Transkription, unten die Korrekturzeile. Der Ausdruck lässt sich
   neben die Originalarbeit legen.
9. **PDF speichern** (Storage Access Framework) und **Drucken** über den
   Android-Druckdialog; optional automatisches Löschen nach dem Speichern.
10. **Alle temporären Daten löschen** — mit Rückfrage.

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
- Kein automatischer Vergleich zweier Engines — die Quelle „zwei Engines liefern
  Unterschiedliches" aus Abschnitt 6.3 ist noch nicht umgesetzt. Umschalten und
  von Hand vergleichen ist möglich.

Praktische Konsequenz: die lokale OCR liefert zuverlässig die **Zeilenpositionen**
und einen **Rohentwurf** des Textes. Für echte Handschrift ist der
Cloud-Vision-Modus gedacht — er schließt genau diese Lücke.

Der Dokumentenscanner selbst benötigt aktuelle Google Play services. Fehlt er auf
dem Gerät, meldet die App das verständlich und der Galerie-Import bleibt nutzbar.
Eine eigene Kameraaufnahme über CameraX ist noch nicht umgesetzt.

---

## Cloud-Vision-Erkennung einrichten

Optionaler zweiter Erkennungsmodus. Die lokale Erkennung bleibt Standard; ohne
hinterlegten Schlüssel stellt die App keine Verbindung her.

### Einmalig bei Google

1. Google-Cloud-Projekt anlegen.
2. **Cloud Vision API** aktivieren.
3. **Abrechnungskonto hinterlegen** — auch für das Freikontingent Pflicht.
4. API-Schlüssel erzeugen und ihn einschränken:
   - **API-Beschränkung** auf die Cloud Vision API,
   - **Kontingentlimit** setzen. Ein Schlüssel in einer App lässt sich
     grundsätzlich auslesen; ein Limit begrenzt den Schaden, falls das passiert.
     Google empfiehlt für mobile Apps eigentlich einen zwischengeschalteten
     Server — den schließt Abschnitt 3 der Spezifikation („kein Backend“) aus,
     deshalb ist dieser Restrisiko-Punkt bewusst in Kauf genommen.
5. Schlüssel in der App unter *Einstellungen → Cloud Vision* eintragen und
   „Verbindung testen“ drücken (kostet eine Einheit, überträgt kein
   Schülermaterial).

### Kosten

**1000 Einheiten je Feature und Monat sind frei**, und das Kontingent erneuert
sich monatlich. Eine Seite ist eine Einheit. Eine Klasse mit 30 Schülern à 2
Seiten sind 60 Seiten — also rund 16 Klassensätze im Monat, kostenlos. Darüber
hinaus 1,50 $ je 1000 Seiten, also 0,15 Cent pro Seite.

### Datenspeicherort

Fest verdrahtet auf den **EU-Endpunkt** `eu-vision.googleapis.com`; Google
speichert und verarbeitet die Daten dann ausschließlich in der EU. Das ist
**bewusst keine Einstellung** — eine versehentlich auf die globale Adresse
gestellte Option wäre ein Datenschutzunfall.

### Schlüsselablage

Umsetzung von Abschnitt 8.2 der Spezifikation:

1. AES-256-Schlüssel im **Android Keystore** (nicht exportierbar),
2. API-Schlüssel damit per **AES-GCM** verschlüsselt,
3. nur Geheimtext und IV im privaten App-Speicher,
4. Entschlüsselung erst unmittelbar vor dem HTTP-Aufruf.

Der Schlüssel geht als Header `X-Goog-Api-Key` mit, **nicht** als
Abfrageparameter — ein Schlüssel in der URL landet sonst in Ausnahmetexten,
Protokollen und Zwischenspeichern. Er steht nicht im Quelltext, nicht in
BuildConfig, wird nicht protokolliert und erscheint in keiner Fehlermeldung
(dafür gibt es einen Test).

---

## Warum Cloud Vision statt eines Sprachmodells

Meilenstein 4 war ursprünglich als OpenRouter-Vision-OCR geplant. Cloud Vision
gewinnt für diese App aus drei Gründen:

1. **Es liefert Koordinaten mit.** Ein Sprachmodell gibt nur geordneten Text
   zurück; Abschnitt 9 sah deshalb einen eigenen Bildschirm „Zeilenzuordnung
   prüfen“ vor. Cloud Vision liefert Wort- und Zeichenboxen selbst — dieser
   Bildschirm entfällt ersatzlos.
2. **Es liefert Konfidenzwerte je Wort.** Damit wirkt der Schwellenwert-Regler
   und die blaue Markierung zum ersten Mal überhaupt — genau die Lücke, die bei
   der lokalen Erkennung offen bleibt.
3. **Es korrigiert nicht still.** Ein Sprachmodell ist darauf trainiert,
   flüssigen, korrekten Text zu erzeugen; gezeigt man ihm „Ich wahr gestern“,
   ist seine stärkste Neigung, „war“ zu schreiben. Die Systemanweisung aus
   Abschnitt 9 arbeitet dagegen an — als weiche Bitte, nicht als Garantie.
   Cloud Vision ist ein Transkriptionsmodell und kennt den Begriff „richtig“
   gar nicht. Für eine App, deren ganzer Zweck das Erhalten der Schülerfehler
   ist (Grundsatz 2.1), ist das der entscheidende Punkt: ein stilles Glätten von
   „wahr“ zu „war“ zerstört unsichtbar genau die Information, die die Lehrkraft
   braucht.

Zeilenbildung: Cloud Vision kennt **keine Zeilenebene** (Seite → Block → Absatz
→ Wort → Zeichen). Sichtbare Umbrüche stecken in `property.detectedBreak` des
letzten Zeichens eines Wortes. `CloudVisionMapper` rekonstruiert die Zeilen
daraus. Ein `HYPHEN` bedeutet einen sichtbaren Trennstrich, den Google im Text
weglässt — er wird wieder eingefügt, weil die Transkription buchstabengetreu
sein muss.

---

## Drucklayout

A4 hoch. Jede erkannte handschriftliche Zeile bildet ein festes senkrechtes
**Band**, das an der ursprünglichen Höhe der Schülerzeile beginnt. Im Band steht
oben die Transkription, unten die Korrekturzeile. Dadurch verdoppelt sich nicht
die Seitenhöhe, und der Ausdruck lässt sich neben die Originalarbeit legen.

Positionen (Abschnitt 12 der Spezifikation):

```
pdfX = linker Textrand + normalizedX × nutzbare Breite
pdfY = oberer Rand     + normalizedY × nutzbare Höhe

bandTop    = Oberkante der aktuellen Zeile
bandBottom = Oberkante der nächsten Zeile
letzte Zeile: bandBottom = Unterkante + medianer Zeilenabstand
```

Die Grundlinien liegen bei einem bzw. zwei Dritteln der Bandhöhe. Beim Drucken
kommen Seitenmaße und Ränder vom Android-Druckgerüst; das Layout wird mit diesen
Werten **neu berechnet**, damit die Bänder auch bei abweichenden Rändern stimmen.

**Die Reihenfolge der Seite ist maßgeblich** und wird beim Setzen nicht erneut
sortiert. Die OCR-Engine bringt die Zeilen in Leserichtung, die Zeilenoperationen
erhalten sie. Ein erneutes Sortieren könnte eine von Hand eingefügte Zeile
verschieben — dann stimmten die gedruckten Zeilennummern nicht mehr mit der
Prüfansicht überein. Ein Test hält diese Zusicherung fest.

**Schriftgröße** wird je Band automatisch bestimmt: höchstens 9 pt, begrenzt
durch ein Drittel der Bandhöhe, dann in 0,25-pt-Schritten verkleinert, bis die
Zeile in die Breite passt — Untergrenze 5 pt. Passt sie auch dann nicht, wird
**nicht heimlich umbrochen**: der Text bleibt vollständig, und am rechten Rand
erscheint ein rotes „!“. Die Anzahl solcher Zeilen steht in der Vorschau.

**Farben** wie in der Oberfläche: schwarz = normaler Text, **blau** = unsichere
Erkennung, **rot** = Korrektur bzw. Warnzeichen, hellgrau = Zeilennummern. Die
Nummern stehen in einem eigenen Streifen links außerhalb des Textbereichs.

Vorschau, gespeichertes PDF und Ausdruck entstehen aus **demselben** Layout und
**demselben** Renderer. Die Vorschau ist also nicht bloß ähnlich, sondern zeigt
dasselbe wie das Papier.

Solange es keine Korrektur-Engine gibt, ist die untere Zeile eine Kopie der
Transkription. Das steht als Fußzeile auf jeder Seite — ein Ausdruck, der wie
eine geprüfte Korrektur aussieht, ohne eine zu sein, wäre schlimmer als gar
keiner.

---

## Korrekturvorschläge

Schritt B der Verarbeitung, strikt getrennt von der Transkription. Die Korrektur
lässt sich erst starten, **nachdem** der Nutzer die Transkription bestätigt hat,
und fragt vor jeder Übertragung nach. Gesendet wird ausschließlich der bestätigte
Text — **nie das Seitenbild**.

### Einrichtung

*Einstellungen → OpenRouter (Korrektur)*: API-Schlüssel eintragen und eine
**Korrektur-Modell-ID** angeben. Die Modell-ID ist ein freies Textfeld und steht
bewusst nicht im Programm — das Modell ist damit austauschbar, ohne die App zu
ändern. Es muss strukturierte Ausgabe nach JSON-Schema beherrschen.

Der Schlüssel liegt genauso verschlüsselt wie der Cloud-Vision-Schlüssel
(Android Keystore, AES-GCM) und geht als `Authorization: Bearer` mit, nie in der
Adresse.

### Was korrigiert wird — und was nicht

Erlaubt sind nur Rechtschreibung, Groß-/Kleinschreibung und Interpunktion. Die
Systemanweisung entspricht wortgleich Abschnitt 10 der Spezifikation und
schließt Stilverbesserung, andere Wortwahl, Umformulierung, Vereinfachung,
inhaltliche Ergänzung, Grammatiküberarbeitung, Bewertung, Note und
pädagogischen Kommentar einzeln aus. Ein Test prüft, dass diese Sätze
tatsächlich in der Anfrage stehen.

Grammatik ist laut Spezifikation ausdrücklich **kein** Teil des MVP.

### Prüfung vor der Anzeige

Jede Antwort wird geprüft, bevor sie überhaupt sichtbar wird:

- alle gesendeten `line_id` sind vorhanden,
- keine unbekannte und keine doppelte `line_id`,
- `original` stimmt **zeichengenau** mit dem gesendeten Text überein,
- keine Zeile fehlt, keine ist zusätzlich da.

Schlägt die Prüfung fehl, wird die Antwort verworfen und **höchstens einmal**
mit einem Reparaturhinweis erneut angefragt. Danach wird abgebrochen.

Das ist kein Formalismus: verrutscht die Zuordnung, stünde die Korrektur eines
fremden Satzes unter der Schülerzeile — auf dem Ausdruck fiele das kaum auf.
Lieber gar kein Ergebnis als ein falsch zugeordnetes. Ein Test füttert genau
diesen Fall (vertauschte Zuordnung) ein und stellt sicher, dass er abgelehnt
wird.

### Roter Diff — lokal berechnet

Der sichtbare Unterschied wird **nicht** aus den Angaben des Modells übernommen,
sondern lokal aus Transkription und Korrektur berechnet (Abschnitt 11).
Zweistufig:

1. **tokenbasiert** — Wörter, Leerzeichenfolgen und einzelne Satzzeichen sind je
   ein Token,
2. innerhalb ersetzter Stellen zusätzlich **zeichenbasiert**.

Dadurch wird bei „wahr" → „war" nur das überzählige *h* markiert und nicht das
ganze Wort. Ausgabe über `AnnotatedString`, kein HTML; der Diff fügt keine
Zeilenumbrüche ein.

In der Oberfläche: oben die Schülerfassung (unsichere Stellen blau, gelöschte
Zeichen rot durchgestrichen), unten die Korrektur mit roten Einfügungen. Im
Ausdruck dieselbe Farbgebung.

Modell-ID und Kosten des Aufrufs werden angezeigt, soweit die Antwort sie
hergibt.

Ändert der Nutzer nach einer Korrektur noch eine Transkriptionszeile, werden die
Vorschläge automatisch verworfen — sie beziehen sich auf den vorherigen Text und
wären danach falsch zugeordnet.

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
- Die App deklariert genau **eine** Berechtigung: `INTERNET`, ausschließlich für
  den optionalen Cloud-Vision-Modus. Keine CAMERA-Berechtigung (der
  Dokumentenscanner läuft in Google Play services), keine Medien-Berechtigung
  (der Import nutzt das Storage Access Framework).
- Im lokalen Modus verlässt nichts das Gerät. Im Cloud-Vision-Modus das
  Seitenbild, und nur nach ausdrücklicher Bestätigung im Dialog.
- Beim Start werden liegengebliebene Bilder älterer Sitzungen (> 24 h) entfernt.
- „Alle temporären Daten löschen“ räumt Sitzung, Bild und den App-Cache.

Was **nicht** in der Hand dieser App liegt und von Abschnitt 13 der
Spezifikation abweicht:

> Die verwendeten ML-Kit-Bibliotheken von Google übertragen eigene Nutzungs- und
> Leistungsmetriken an Google — unabhängig vom gewählten Erkennungsmodus.
> Deshalb enthält das zusammengeführte Manifest zusätzlich
> `android.permission.ACCESS_NETWORK_STATE`, eingebracht über
> `com.google.android.datatransport:transport-backend-cct` in der
> ML-Kit-Abhängigkeitskette. Google nennt in den ML-Kit-Nutzungsbedingungen
> keinen Abschalter dafür. Betroffen sind Angaben zur Nutzung der Schnittstelle,
> nicht der erkannte Schülertext.

Dieser Punkt steht auch in der App unter *Einstellungen → Was das Gerät verlässt*,
damit die Aussage gegenüber der Lehrkraft nicht schöner ist als die Wirklichkeit.
Wer die ML-Kit-Metrik ausschließen muss, kann das Gerät für die Korrektur in den
Flugmodus setzen: die lokale Erkennung braucht kein Netz.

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
    correction/ CorrectionScreen, CorrectionViewModel
    printpreview/ PrintPreviewScreen, PrintPreviewViewModel
    settings/   SettingsScreen, SettingsViewModel
    components/ TranscriptionText (blaue Markierung), LineCropImage
    theme/      Theme.kt (Farbbedeutungen)
  domain/
    model/      OcrModels, CorrectionModels, WorkSession
    ocr/        OcrEngine, LineOrdering, UncertaintyDetector,
                OcrElementSpans, LineEditor
    correction/ CorrectionEngine, CorrectionValidator
    pdf/        PrintGeometry, PrintLayout, PrintLayoutCalculator,
                TextSegmentation
  data/
    scanner/    DocumentScanner (ML Kit Document Scanner)
    ocr/        LocalMlKitOcrEngine, CloudVisionOcrEngine,
                CloudVisionConnectionTester, FakeOcrEngine (mit SampleOcrPages),
                SampleStudentText, DemoPageRenderer
    vision/     CloudVisionApi (OkHttp), CloudVisionDtos, CloudVisionMapper
    openrouter/ OpenRouterApi, OpenRouterDtos
    correction/ OpenRouterCorrectionEngine, FakeCorrectionEngine
    security/   ApiKeyStore, CryptoEnvelope, SecretKeyProvider
    pdf/        KorrekturPdfWriter, PdfPageRenderer, KorrekturPrintAdapter
    session/    SessionRepository, PageImageRepository
    settings/   SettingsRepository (DataStore)
  util/         CoordinateMapper, ImageUtils, CacheCleaner, DiffCalculator
```

Die Projektstruktur entspricht damit Abschnitt 14 der Spezifikation.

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
Domänenschicht frei vom Android-Framework und in JVM-Tests prüfbar. Beide
Engines bekommen einen `bitmapLoader` injiziert und benutzen damit dasselbe
zwischengespeicherte Bild wie die Oberfläche — nur so beziehen sich
OCR-Koordinaten und Zeilenausschnitte auf exakt dasselbe Bild.

Zwei Implementierungen: `LocalMlKitOcrEngine` (Standard) und
`CloudVisionOcrEngine`. `AppContainer.engineFor(mode)` wählt anhand der
Einstellung aus. Wichtig beim Cloud-Modus: für die Übertragung wird eine
verkleinerte Kopie erzeugt (lange Kante 3000 px, nur im Arbeitsspeicher, nichts
auf der Platte). Cloud Vision liefert Koordinaten **des gesendeten Bildes** —
`CloudVisionMapper` bekommt deshalb dessen Maße übergeben, nicht die des
Originals.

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

Ein **fehlender** Konfidenzwert gilt ausdrücklich nicht als Fehler. Beide
Engines speisen ihre Wortspannen in denselben `UncertaintyDetector` — im
Cloud-Modus greift Regel 1 tatsächlich, im lokalen Modus meist nicht.

### Farben

Gleiche Bedeutung in Oberfläche und späterem Ausdruck: schwarz = normaler Text,
**blau** = unsichere Erkennung, **rot** = Korrekturvorschlag (ab Meilenstein 3),
hellgrau = Hilfsangaben.

---

## Tests

### Unit-Tests (`./gradlew test`)

211 Tests, alle grün. Ohne Gerät, ohne Netz, ohne echte OCR und **ohne einen
einzigen Aufruf an Google oder OpenRouter**.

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
| `CloudVisionMapperTest` | Zeilenbildung aus `detectedBreak`, Trennstrich am Zeilenende, Wortkonfidenzen → blaue Markierung, fehlende Nullkoordinaten, Fehlerantworten, Leserichtung |
| `CloudVisionApiTest` | Schlüssel als Header statt in der URL, Anfrageformat, HTTP-Fehler → verständliche Meldung, genau ein Wiederholungsversuch, kein Schlüssel in Fehlertexten |
| `CryptoEnvelopeTest` | Ver-/Entschlüsselung, zufälliger IV, falscher Schlüssel, erkannte Manipulation, verkürzte Anzeigeform |
| `PrintLayoutCalculatorTest` | Bandoberkante = Zeilenposition, Bandunterkante = nächste Zeile, letztes Band mit medianem Abstand, keine Überlappung, Seitenhöhe verdoppelt sich nicht, Drittel-Grundlinien, Schriftgrößen-Grenzen, Überlauf-Markierung ohne Umbruch, blaue Spannen, entartete Bänder |
| `TextSegmentationTest` | Einfärbung verliert und verdoppelt kein Zeichen, überlappende/verschachtelte/ungültige Spannen, Umlaute |
| `DiffCalculatorTest` | Tokenisierung, „wahr"→„war" markiert nur das *h*, Groß-/Kleinschreibung, eingefügte und entfernte Satzzeichen, mehrere Änderungen je Zeile, Markierungen immer im Text und überschneidungsfrei, keine Zeilenumbrüche |
| `CorrectionValidatorTest` | fehlende, unbekannte und doppelte `line_id`, abweichendes `original`, Reihenfolge der Anfrage, Reparaturhinweis |
| `OpenRouterCorrectionEngineTest` | nur Text und kein Bild in der Anfrage, Systemanweisung vollständig, Bearer-Header, Markdown-verpacktes JSON, genau ein Reparaturversuch, vertauschte Zuordnung wird abgelehnt, kein Schlüssel im Fehlertext |
| `FakeCorrectionEngineTest` | Attrappe besteht die Prüfung, Weg von der Korrektur bis ins Drucklayout, rote Markierung nur auf der Änderung |
| `CorrectionStartRulesTest` | Korrektur ist ohne API-Schlüssel, ohne bestätigte Transkription und ohne Modell-ID gesperrt |

### Was bewusst nicht als UI-Test existiert

Zwei Zusicherungen aus Abschnitt 16 — „Korrektur kann ohne API-Key nicht
gestartet werden" und der Zustand der Druckvorschau — sind reine Zustandslogik
und werden als **Unit-Test** geprüft (`CorrectionStartRulesTest`). Ein UI-Test,
der nur nachsieht, ob eine Schaltfläche existiert, würde die Zusicherung nicht
belegen, aber so aussehen, als täte er es.

### Gerätetests (`./gradlew connectedDebugAndroidTest`)

`AppFlowTest` (Startbildschirm, Scan-Einstiege, Einstellungen, Löschabfrage,
Navigation, Cloud Vision ist nicht Standard) und `LineReviewCardTest` (Zeile
bearbeiten, abbrechen, an der Cursorposition teilen, Zeilenoperationen, leere
Zeile).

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

Beide HTTP-Schichten werden gegen einen lokalen `MockWebServer` geprüft, nie
gegen Google oder OpenRouter. Echte Aufrufe kosten Kontingent bzw. Geld und
wären nicht reproduzierbar; Abschnitt 16 der Spezifikation schließt sie in
automatisierten Tests aus.

`FakeOcrEngine` und `FakeCorrectionEngine` erlauben es, Oberfläche und
PDF-Erzeugung ohne reale Schnittstellenaufrufe zu prüfen. Beide werden in der
App **nicht** als Modus angeboten.

Nicht durch Tests abgedeckt und nur auf dem Gerät prüfbar: der Android Keystore
(`AndroidKeystoreSecretKeyProvider`), die echten Aufrufe an Cloud Vision und
OpenRouter samt Authentifizierung sowie die eigentliche PDF-Erzeugung und das
Zeichnen
(`PdfDocument`, `Canvas`, `PrintManager` gibt es in JVM-Tests nicht). Geprüft
ist dort die vollständige Layout-**Berechnung** — also alle Positionen,
Schriftgrößen, Farben und Überlauf-Entscheidungen —, nicht das Zeichnen selbst.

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
| OkHttp / MockWebServer | 5.4.0 |

PDF und Druck nutzen ausschließlich das Android-Framework
(`android.graphics.pdf.PdfDocument`, `android.print`) — keine zusätzliche
Bibliothek.

Kompatibilität mit `minSdk 26`: alle ML-Kit- und AndroidX-Bibliotheken setzen
`minSdk 21` oder niedriger.

**Hinweis zu AGP 9:** Ab AGP 9.0 ist die Kotlin-Unterstützung im Android-Plugin
eingebaut. Das Plugin `org.jetbrains.kotlin.android` darf nicht mehr angewandt
werden (der Build bricht sonst ab). Die eigenständigen Compiler-Plugins für
Compose und Serialization werden weiterhin angewandt.

---

## Bekannte Einschränkungen (Zusammenfassung)

- Lokale Handschrifterkennung nur begrenzt brauchbar — siehe eigener Abschnitt.
  Für echte Handschrift ist der Cloud-Vision-Modus gedacht.
- Keine Konfidenzwerte vom gebündelten Latin-Modell; der Schwellenwert greift
  dadurch bei der lokalen Erkennung meist nicht. Im Cloud-Modus greift er.
- **Der Cloud-Vision-Aufruf ist nicht auf echter Hardware erprobt.** Ob
  `images:annotate` am EU-Endpunkt einen einfachen API-Schlüssel akzeptiert oder
  ein OAuth-Token verlangt, geht aus Googles Einrichtungsdoku nicht eindeutig
  hervor — die projektbezogene URI-Form des EU-Endpunkts deutet auf OAuth hin.
  Falls der Schlüssel abgelehnt wird, zeigt die App den HTTP-Code an; dann ist
  auf OAuth umzustellen. Die Ablage des Geheimnisses bleibt davon unberührt.
- Ein API-Schlüssel in einer App lässt sich grundsätzlich auslesen. Google
  empfiehlt dafür einen zwischengeschalteten Server; Abschnitt 3 der
  Spezifikation schließt ein Backend aus. Gegenmittel: Schlüssel auf die Vision
  API einschränken und ein Kontingentlimit setzen.
- Der Android Keystore ist nur auf dem Gerät prüfbar; die Unit-Tests decken die
  Krypto-Logik ab, nicht die Keystore-Anbindung.
- **Der Schwellenwert wirkt nicht rückwirkend.** Er wird beim Erkennen gelesen;
  die blauen Markierungen einer bereits erkannten Seite ändern sich nicht, wenn
  man ihn danach verstellt. Dafür müsste die Erkennung erneut laufen. Die
  Wortkonfidenzen werden nicht mitgespeichert, ein nachträgliches Neuberechnen
  wäre daher kein kleiner Eingriff.
- **Der Ausdruck ist nicht auf Papier erprobt.** Layout-Berechnung und
  Segmentierung sind vollständig getestet, das Zeichnen und die PDF-Erzeugung
  brauchen ein Gerät. Ob die Zeilen neben der Originalarbeit tatsächlich auf
  gleicher Höhe liegen, muss ein echter Ausdruck zeigen — das ist das
  Abnahmekriterium von Meilenstein 2.
- Genau eine Seite je PDF; mehrseitige Arbeiten sind nicht vorgesehen.
- **Kein echter Korrekturaufruf erprobt.** Ob ein konkretes Modell die
  Systemanweisung einhält — also wirklich nur Rechtschreibung, Groß-/Klein­
  schreibung und Interpunktion ändert und nicht doch den Stil glättet —, lässt
  sich nur mit echten Aufrufen feststellen. Die Antwortprüfung fängt falsche
  Zuordnungen ab, **nicht** aber eine inhaltlich zu weit gehende Korrektur:
  ändert das Modell eigenmächtig die Wortwahl, ist das eine gültige Antwort mit
  unerwünschtem Inhalt. Deshalb bleibt die Prüfung durch die Lehrkraft
  unverzichtbar; die Oberfläche sagt das auch.
- Ohne angeforderte Korrektur ist die untere Zeile eine Kopie der Transkription.
  Der Ausdruck weist das in der Fußzeile aus.
- Grammatik wird nicht korrigiert (laut Spezifikation kein Teil des MVP).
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
