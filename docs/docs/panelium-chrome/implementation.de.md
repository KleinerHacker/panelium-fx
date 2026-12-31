# Panelium Chrome - Implementierung

`PaneliumFX` kann ein JavaFX-Fenster in ein undekoriertes, transparentes Fenster mit
eigenem Rahmen (`ChromePane`) um den eigentlichen Inhalt verwandeln: Schlagschatten,
Rahmenlinie, eine zusammensetzbare Titelleiste und den Inhaltsbereich.

## Abhängigkeit hinzufügen

Die Artefakte werden auf Maven Central unter der Gruppe `org.pcsoft.framework` veröffentlicht.

=== "Gradle (Kotlin DSL)"

    ```kotlin
    dependencies {
        implementation("org.pcsoft.framework:panelium:0.5.2")
    }
    ```

=== "Maven"

    ```xml
    <dependency>
        <groupId>org.pcsoft.framework</groupId>
        <artifactId>panelium</artifactId>
        <version>0.5.2</version>
    </dependency>
    ```

JavaFX (`javafx.controls`, Version 25 oder neuer, Java 25 oder neuer) wird transitiv
mitgeliefert, sodass für die öffentlichen API-Typen keine zusätzliche JavaFX-Abhängigkeit
nötig ist. Das Laden von `ChromePane` oder `ChromeCaptionBar` aus FXML erfordert
zusätzlich das Modul `javafx.fxml` auf dem Modulpfad.

Die Bibliothek ist ein benanntes Java-Modul (`org.pcsoft.framework.panelium.fx`). Auf dem Modulpfad
genügt `requires org.pcsoft.framework.panelium.fx;` in der eigenen `module-info.java`. Die Pakete
`org.pcsoft.framework.panelium.chrome` und `org.pcsoft.framework.panelium.menupane` werden exportiert.

## Einstiegspunkte

Es gibt drei Einstiegspunkte, die über eine gemeinsame Konfigurationsroutine alle
dieselbe Rahmenstruktur erzeugen:

- `PaneliumChrome.install(stage)` - wandelt eine bestehende `Stage` um, bevor sie
  angezeigt wird; die aktuelle Scene-Root wird zum Inhalt des Rahmens. Gibt den erzeugten
  `ChromePane` zurück.
- `PaneliumStage` - eine `Stage`-Unterklasse, die bereits mit einem `ChromePane`
  vorkonfiguriert ist; die `content`-Eigenschaft setzt die eigene Oberfläche. Unterstützt
  `initOwner`/`initModality` wie jede andere `Stage`.
- `ChromePane` - der Rahmen selbst, für Fälle, in denen `Scene` und `Stage` manuell
  aufgebaut werden, oder als Wurzelelement einer FXML-Datei.

!!! warning
    `PaneliumChrome.install(stage)` muss vor `Stage.show()` aufgerufen werden. Es
    schaltet die Stage auf `StageStyle.TRANSPARENT` und installiert eine neue
    transparente `Scene`.

Jedes Beispiel unten zeigt die Kotlin-Variante und die entsprechende FXML-Variante
nebeneinander. In der FXML-Variante wird `ChromePane` (`@DefaultProperty("content")`)
bzw. `ChromeCaptionBar` direkt in die FXML-Datei eingebettet - entweder als
Wurzelelement der Datei oder über das `<fx:root>`-Muster - und mit `FXMLLoader` geladen.

## PaneliumStage

`PaneliumStage` baut die `Stage` selbst auf und bleibt daher Kotlin-Code; der darauf
platzierte Inhalt kann trotzdem aus FXML stammen.

```kotlin
val stage = PaneliumStage()
stage.content = Label("Hallo, PaneliumFX!")
stage.show()
```

## PaneliumChrome.install

`PaneliumChrome.install(stage)` baut ebenfalls die `Stage` auf, die umschlossene
Scene-Root kann aber genauso gut in Kotlin gebaut oder aus FXML geladen werden.

```kotlin
val stage = Stage()
stage.scene = Scene(buildRoot())
val chrome = PaneliumChrome.install(stage)
stage.show()
```

## ChromePane

=== "Kotlin"

    ```kotlin
    val chrome = ChromePane(Label("Hallo, PaneliumFX!"))
    val scene = Scene(chrome)
    scene.fill = Color.TRANSPARENT

    val stage = Stage()
    stage.initStyle(StageStyle.TRANSPARENT)
    stage.scene = scene
    stage.show()
    ```

=== "FXML"

    ```xml
    <?import javafx.scene.control.Label?>
    <?import org.pcsoft.framework.panelium.chrome.ChromePane?>

    <ChromePane xmlns:fx="http://javafx.com/fxml">
        <Label text="Hallo, PaneliumFX!"/>
    </ChromePane>
    ```

    ```kotlin
    val chrome = FXMLLoader.load<ChromePane>(resource)
    val stage = Stage()
    stage.initStyle(StageStyle.TRANSPARENT)
    stage.scene = Scene(chrome).apply { fill = Color.TRANSPARENT }
    chrome.attachStage(stage)
    stage.show()
    ```

Der Inhalt kann zur Laufzeit über die `content`-Eigenschaft ausgetauscht werden (bzw.
`contentProperty()` für Bindings).

Sobald der Rahmen an eine `Stage` angehängt ist, übernimmt der Rahmen selbst die
üblichen Fensteroperationen (Verschieben, Größenänderung, Maximieren, Vollbild) - keine
zusätzliche Verdrahtung ist nötig. Die Größenänderung berücksichtigt `Stage.isResizable`
sowie die `minWidth`/`minHeight`/`maxWidth`/`maxHeight`-Einschränkungen der `Stage`.

## Inhalts- und Titelleisten-Slots

Die Titelleiste (`ChromePane.captionBar`, ein `ChromeCaptionBar`) besitzt drei
Inhalts-Slots, jeweils eine `ObservableList<Node>`:

- `captionLeftItems` - Vorderkante, nach dem Standardsymbol, vor oder nach dem
  Standardtitel (siehe [Titelposition](#titelposition))
- `captionCenterItems` - horizontal wachsender mittlerer Bereich
- `captionRightItems` - Hinterkante, vor den Fensterschaltflächen

=== "Kotlin"

    ```kotlin
    val chrome = ChromePane(buildRoot())
    chrome.captionCenterItems.add(Label("Unbenannt"))
    chrome.captionRightItems.add(Button("Anmelden"))
    ```

=== "FXML"

    ```xml
    <?import javafx.scene.control.Button?>
    <?import javafx.scene.control.Label?>
    <?import org.pcsoft.framework.panelium.chrome.ChromePane?>

    <ChromePane xmlns:fx="http://javafx.com/fxml">
        <captionCenterItems>
            <Label text="Unbenannt"/>
        </captionCenterItems>
        <captionRightItems>
            <Button text="Anmelden"/>
        </captionRightItems>
    </ChromePane>
    ```

Ein Standard-Titelknoten (gebunden an `Stage.title`) und ein Standard-Symbolknoten
(gebunden an das erste Bild in `Stage.icons`) werden im vorderen Slot angezeigt.
Beides lässt sich über `isDefaultTitleVisible` / `isDefaultIconVisible` (bzw. deren
`*Property()`-Zugriffe) abschalten:

=== "Kotlin"

    ```kotlin
    chrome.isDefaultTitleVisible = false
    ```

=== "FXML"

    ```xml
    <ChromePane xmlns:fx="http://javafx.com/fxml" defaultTitleVisible="false">
        ...
    </ChromePane>
    ```

### Drag-Bereiche und Passthrough

Der Hintergrund der Titelleiste ist die Ziehzone des Fensters; interaktive Steuerelemente,
die einem Slot hinzugefügt werden, behalten ihre eigenen Klicks. Bei Knoten, für die die
Heuristik falsch liegt, lässt sich das über die angehängte Eigenschaft
`ChromeCaptionBar.setDragRegion(node, value)` überschreiben:

- `true` - der Knoten zieht das Fenster, obwohl er interaktiv ist (z. B. eine gefüllte
  Symbolleiste)
- `false` - der Knoten zieht nie, auch wenn er inaktiv wirkt (ein eigenes Hit-Target)
- `null` - Überschreibung aufheben und zur Heuristik zurückkehren (Standard)

=== "Kotlin"

    ```kotlin
    val strip = HBox(Label("Projekt"), Separator(), Label("main"))
    ChromeCaptionBar.setDragRegion(strip, true)
    chrome.captionCenterItems.add(strip)
    ```

=== "FXML"

    ```xml
    <?import javafx.scene.control.Label?>
    <?import javafx.scene.control.Separator?>
    <?import javafx.scene.layout.HBox?>
    <?import org.pcsoft.framework.panelium.chrome.ChromeCaptionBar?>

    <captionCenterItems>
        <HBox ChromeCaptionBar.dragRegion="true">
            <Label text="Projekt"/>
            <Separator/>
            <Label text="main"/>
        </HBox>
    </captionCenterItems>
    ```

Die Markierung wird ausgehend vom Knoten unter dem Zeiger nach oben aufgelöst; der erste
Knoten mit einer Markierung entscheidet.

### Fensterschaltflächen

Die Schaltflächen zum Minimieren, Maximieren/Wiederherstellen und Schließen werden
automatisch hinzugefügt, sobald der Rahmen (über einen der drei Einstiegspunkte) an eine
`Stage` angehängt wird. Sie belegen den reservierten Schaltflächen-Slot der Titelleiste
und bleiben daher stets außerhalb der selbst hinzugefügten `captionRightItems` /
`captionLeftItems`.

Anordnung und natives Erscheinungsbild folgen dem Host-Betriebssystem: Unter Windows,
Linux und jeder anderen Plattform sitzen die Schaltflächen an der Hinterkante in der
Reihenfolge Minimieren, Maximieren, Schließen; unter macOS sitzen sie an der Vorderkante
in der Reihenfolge Schließen, Minimieren, Zoomen. Standardsymbol und -titel sitzen stets
zusammen an der Vorderkante, auf jeder Plattform (siehe [Titelposition](#titelposition)
für ihre Position relativ zu `captionLeftItems`).

Das erkannte Betriebssystem lässt sich über `captionOsProperty()` (bzw. die
`captionOs`-Eigenschaft) überschreiben - nützlich für Tests, Demos und
plattformübergreifende Vorschauen:

=== "Kotlin"

    ```kotlin
    val chrome = PaneliumStage().apply { content = buildRoot() }
    chrome.chromePane.captionOs = ChromeOs.MAC
    ```

=== "FXML"

    ```xml
    <?import org.pcsoft.framework.panelium.chrome.ChromeOs?>
    <?import org.pcsoft.framework.panelium.chrome.ChromePane?>

    <ChromePane xmlns:fx="http://javafx.com/fxml" captionOs="MAC">
        ...
    </ChromePane>
    ```

#### Minimieren und Maximieren sperren

`minimizable` und `maximizable` (beide standardmäßig `true`) legen wie `Stage.resizable` fest, was der Benutzer mit dem
Fenster tun darf. Eine gesperrte Aktion deaktiviert ihre Schaltfläche und ihren Eintrag im Fenstermenü; sind beide
gesperrt, zeigt die Titelleiste nur „Schließen“. Eine nicht größenveränderbare `Stage` lässt sich ohnehin nicht
maximieren. Der Code darf `Stage.isMaximized` und `Stage.isIconified` weiterhin setzen.

=== "Kotlin"

    ```kotlin
    val chrome = PaneliumStage().apply { content = buildRoot() }
    chrome.chromePane.isMinimizable = false
    chrome.chromePane.isMaximizable = false
    ```

=== "FXML"

    ```xml
    <ChromePane xmlns:fx="http://javafx.com/fxml" minimizable="false" maximizable="false">
        ...
    </ChromePane>
    ```

### Titelposition

Das Standardsymbol bleibt stets an der Vorderkante. Der Standardtitel sitzt
standardmäßig direkt daneben, vor `captionLeftItems`
(`ChromeCaptionTitlePosition.NEXT_TO_LOGO`). Mit
`ChromeCaptionTitlePosition.AFTER_LEFT_ITEMS` wandert der Titel stattdessen hinter
`captionLeftItems`, während das Symbol an seinem Platz bleibt - über
`captionTitlePositionProperty()` (bzw. die `captionTitlePosition`-Eigenschaft):

=== "Kotlin"

    ```kotlin
    val chrome = PaneliumStage().apply { content = buildRoot() }
    chrome.chromePane.captionTitlePosition = ChromeCaptionTitlePosition.AFTER_LEFT_ITEMS
    ```

=== "FXML"

    ```xml
    <?import org.pcsoft.framework.panelium.chrome.ChromeCaptionTitlePosition?>
    <?import org.pcsoft.framework.panelium.chrome.ChromePane?>

    <ChromePane xmlns:fx="http://javafx.com/fxml" captionTitlePosition="AFTER_LEFT_ITEMS">
        ...
    </ChromePane>
    ```

## Ein MenuPane andocken

`MenuChromePane` ist die `ChromePane`-Subklasse für MenuPane-Fenster. Ihr `menuPane`-Slot dockt ein
`FXMenuPane` direkt unter der Titelleiste an; `body` nimmt den Rest des Fensters auf.
`MenuChromePane` zeichnet zudem die Datei-Tab-Backstage als Overlay über dem `body`; das angedockte
Tab bleibt sichtbar.

=== "Kotlin"

    ```kotlin
    val menuPane = FXMenuPane().apply {
        tabs.addAll(FXMenuTab("home", "Home"), FXMenuTab("view", "View"))
        activate(tabs.first())
    }
    val chrome = MenuChromePane().apply {
        this.menuPane = menuPane
        body = buildContent()
    }
    ```

=== "FXML"

    ```xml
    <?import org.pcsoft.framework.panelium.chrome.MenuChromePane?>
    <?import org.pcsoft.framework.panelium.menupane.FXMenuPane?>

    <MenuChromePane xmlns:fx="http://javafx.com/fxml">
        <menuPane>
            <FXMenuPane fx:id="menuPane"/>
        </menuPane>
        <body>
            <!-- Fensterinhalt -->
        </body>
    </MenuChromePane>
    ```

`MenuChromePane` ist ein `ChromePane`, daher gelten die Einstiegspunkte, Titelleisten-Slots und das
Styling unten unverändert; nur der Frame-Inhalt wird verwaltet (`content` nicht setzen). Die
Konfiguration der Tabs, des Datei-Tabs und der Backstage steht in der *MenuPane*-Doku. Ein
einfaches `ChromePane` kann ein `FXMenuPane` auch per Komposition aufnehmen (als `top` eines
`BorderPane`-Inhalts), dann ist aber das Backstage-Overlay nicht verdrahtet.

## Komplexes Beispiel

Ein vollständiges Editor-Fenster: `PaneliumStage` als Einstiegspunkt, alle drei
Titelleisten-Slots belegt, ein ziehbarer Breadcrumb-Streifen in der Mitte, interaktive
Steuerelemente an der Hinterkante, ein erzwungenes OS-Erscheinungsbild für eine
plattformübergreifende Vorschau, ein eingebundenes Anwendungs-Stylesheet und ein
Austausch des Inhalts zur Laufzeit.

![Vorschau des komplexen Beispiels](../assets/images/complex_example.png)

=== "Kotlin"

    ```kotlin
    class EditorApp : Application() {

        override fun start(primaryStage: Stage) {
            val stage = PaneliumStage()
            stage.title = "PaneliumFX Editor"
            stage.icons.add(Image(javaClass.getResourceAsStream("/app/icon.png")))
            stage.width = 900.0
            stage.height = 600.0
            stage.minWidth = 640.0
            stage.minHeight = 420.0

            val chrome = stage.chromePane

            // Windows-Layout unabhängig vom Host-OS erzwingen (Demo / Vorschau).
            chrome.captionOs = ChromeOs.WINDOWS

            // Vorderer Slot: menüartige Schaltfläche neben Standardsymbol und -titel.
            chrome.captionLeftItems.add(MenuButton("File", null,
                MenuItem("New"), MenuItem("Open…"), MenuItem("Save")))

            // Mittlerer Slot: Breadcrumb, der das Fenster weiterhin zieht.
            val breadcrumb = HBox(6.0,
                Label("workspace"), Label("›"), Label("docs"), Label("›"),
                Label("implementation.md")).apply {
                alignment = Pos.CENTER
                styleClass.add("breadcrumb")
            }
            ChromeCaptionBar.setDragRegion(breadcrumb, true)
            chrome.captionCenterItems.add(breadcrumb)

            // Hinterer Slot: Live-Steuerelemente, von der Heuristik klickbar gehalten.
            val dirty = Label("●")
            chrome.captionRightItems.addAll(dirty, Button("Share"))

            // Inhalt, zur Laufzeit ausgetauscht.
            val welcome = Label("Open a file to start editing")
            val editor = TextArea()
            stage.content = welcome

            editor.textProperty().addListener { _, _, _ -> dirty.text = "● unsaved" }

            Platform.runLater {
                stage.content = editor          // contentProperty() unterstützt auch Bindings
                editor.requestFocus()
            }

            stage.scene.stylesheets.add(
                javaClass.getResource("/app/editor-chrome.css").toExternalForm())

            stage.show()
        }
    }
    ```

=== "FXML"

    ```xml
    <?import javafx.scene.control.Button?>
    <?import javafx.scene.control.Label?>
    <?import javafx.scene.control.MenuButton?>
    <?import javafx.scene.control.MenuItem?>
    <?import javafx.scene.control.TextArea?>
    <?import javafx.geometry.Pos?>
    <?import javafx.scene.layout.HBox?>
    <?import org.pcsoft.framework.panelium.chrome.ChromeCaptionBar?>
    <?import org.pcsoft.framework.panelium.chrome.ChromePane?>

    <ChromePane xmlns:fx="http://javafx.com/fxml" captionOs="WINDOWS">
        <captionLeftItems>
            <MenuButton text="File">
                <items>
                    <MenuItem text="New"/>
                    <MenuItem text="Open&#8230;"/>
                    <MenuItem text="Save"/>
                </items>
            </MenuButton>
        </captionLeftItems>
        <captionCenterItems>
            <HBox spacing="6.0" styleClass="breadcrumb" ChromeCaptionBar.dragRegion="true">
                <alignment><Pos fx:constant="CENTER"/></alignment>
                <children>
                    <Label text="workspace"/>
                    <Label text="&#8250;"/>
                    <Label text="docs"/>
                    <Label text="&#8250;"/>
                    <Label text="implementation.md"/>
                </children>
            </HBox>
        </captionCenterItems>
        <captionRightItems>
            <Label text="&#9679;"/>
            <Button text="Share"/>
        </captionRightItems>
        <content>
            <TextArea/>
        </content>
    </ChromePane>
    ```

    ```kotlin
    val chrome = FXMLLoader.load<ChromePane>(
        javaClass.getResource("/app/editor.fxml"))
    val stage = Stage()
    stage.initStyle(StageStyle.TRANSPARENT)
    stage.title = "PaneliumFX Editor"
    stage.scene = Scene(chrome).apply {
        fill = Color.TRANSPARENT
        stylesheets.add(javaClass.getResource("/app/editor-chrome.css").toExternalForm())
    }
    chrome.attachStage(stage)
    stage.show()
    ```
