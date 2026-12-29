# `MainController`: kontroler głównego okna aplikacji

`src/main/java/hexatorn/mysmaug/controller/MainController.java`

`MainController` to kontroler głównego okna aplikacji, czyli widoku opisanego w `main-view.fxml`: paska
tytułu z przyciskami okna, paska bocznego z nawigacją i paska statusu. Trzyma `BorderPane` głównego okna
i podmienia jego środek na widok wybranej sekcji. Nie zawiera logiki domenowej, tylko nawigację i obsługę
elementów głównego okna.
Instancję tworzy `FXMLLoader` na podstawie atrybutu `fx:controller` w FXML, kod aplikacji nie woła
konstruktora.

**Dokumenty powiązane:**

- [MySmaugApplication](../app/MySmaugApplication.md): główna klasa aplikacji JavaFX, buduje scenę
  głównego okna. **Relacja:** `MySmaugApplication.createMainWindowScene()` odbiera kontroler przez
  `fxmlLoader.getController()`, woła na nim `setThemeManager(...)` i rejestruje referencję
  `controller::pokazBlad` w `ExceptionHandler`. **W dokumencie:** kolejność budowy sceny, wpięcie
  odbiorników błędów i diagram zagnieżdżenia obiektów JavaFX (`Stage`, `Scene`, korzeń, kontroler).

## Odpowiedzialność

- Przełącza widoki sekcji (Wprowadzanie, Podsumowania, Ustawienia) w środku `BorderPane`.
- Ładuje widok sekcji leniwie, przy pierwszym wejściu, i trzyma go w cache.
- Podświetla przycisk aktywnej sekcji w pasku bocznym.
- Obsługuje przyciski okna i przeciąganie okna bez systemowej ramki (minimalizacja, maksymalizacja,
  zamknięcie, przesuwanie po pasku tytułu).
- Pokazuje wybór motywu w dymku i przekazuje wybór do `ThemeManager`.
- Wyświetla zwykły komunikat i komunikat błędu na pasku statusu, z dowolnego wątku.

## Zagnieżdżenie obiektów JavaFX i klas projektu

Diagram pokazuje, co w czym jest zawarte w gotowej aplikacji. `Stage` (okno) trzyma `Scene`, scena trzyma
korzeń (`BorderPane` z `main-view.fxml`), a korzeń trzyma cztery obszary głównego okna: pasek tytułu, pasek
boczny, środek z widokiem aktywnej sekcji i pasek statusu. Zagnieżdżenie na rysunku oznacza zawieranie w
drzewie elementów JavaFX. `MainController` nie jest elementem tego drzewa: stoi obok niego i trzyma
referencje do jego elementów (pola `@FXML`), których diagram nie rysuje. Strzałki pokazują dwa wywołania:
[MySmaugApplication](../app/MySmaugApplication.md) ustawia scenę na `Stage` (`configureStage`), a
`MainController` podmienia środek `BorderPane` na widok aktywnej sekcji (`setCenter`).

```mermaid
flowchart TB
    App["MySmaugApplication<br/>(start() i createMainWindowScene())"]

    subgraph Stage["Stage: okno aplikacji (UNDECORATED)"]
        subgraph Scene["Scene 900 x 600"]
            subgraph Root["BorderPane fx:id=root z main-view.fxml"]
                direction TB
                Top["<span style='display:inline-block;width:440px'>top: HBox styleClass=title-bar<br/>pasek tytułu</span>"]
                Left["<span style='display:inline-block;width:440px'>left: VBox fx:id=sidebar<br/>boczne menu</span>"]
                Center["<span style='display:inline-block;width:440px'>center: widok aktywnej sekcji<br/>Tu są ładowane sekcje wybrane z menu</span>"]
                Bottom["<span style='display:inline-block;width:440px'>bottom: HBox styleClass=status-bar<br/>Dolny pasek statusu</span>"]

                Top ~~~ Left ~~~ Center ~~~ Bottom
            end
        end
    end

    MC["MainController<br/>(fx:controller, tworzy go FXMLLoader)"]

    App -->|"stage.setScene(scene)<br/>(configureStage)"| Stage
    MC -->|"setCenter(view)"| Root

    classDef region font-family:monospace,text-align:center
    class Top,Left,Center,Bottom region
```

**Legenda.** Prostokąt w prostokącie to zawieranie w drzewie elementów JavaFX. Linia ciągła ze strzałką to
wywołanie opisane na strzałce. Cztery obszary `BorderPane` są narysowane jeden pod drugim, w kolejności
`top`, `left`, `center`, `bottom`. To lista obszarów, a nie układ z ekranu (tam pasek boczny stoi obok
widoku sekcji). Elementy tych obszarów i metody, które je obsługują, opisuje sekcja
`Powiązanie z main-view.fxml` poniżej.

**Dlaczego kontroler stoi poza drzewem elementów.** `FXMLLoader` tworzy kontroler na podstawie
`fx:controller` jako zwykły obiekt Javy i wstrzykuje do jego pól elementy z drzewa. Kontroler nie jest
węzłem sceny, więc w drzewie elementów nic go nie zawiera (kod aplikacji zapisuje go tylko w polu
`userData` sceny, żeby testy widoku mogły go pobrać). To kontroler sięga do sceny przez `root`
(np. `stage()` pobiera okno przez `root.getScene().getWindow()`).

## Powiązanie z `main-view.fxml`

`FXMLLoader` łączy elementy FXML z kontrolerem na dwa sposoby: atrybut `fx:id` wstrzykuje element do
pola z adnotacją `@FXML`, a atrybuty `onAction`, `onMousePressed` i `onMouseDragged` wskazują metody
kontrolera po nazwie (`#nazwaMetody`).

Struktura widoku z `main-view.fxml`, bez szczegółów układu. Element jest opisany przez `fx:id` (to nazwa pola
w kontrolerze), a gdy go nie ma, przez `styleClass`. Tabele pokazują zdarzenia i metody kontrolera, które je
obsługują. Elementów, których kontroler nie używa (tytuł, wypełniacze `Region`, ikony), na liście nie ma.

- `BorderPane fx:id=root` (korzeń; `fx:controller` wskazuje `MainController`)
  - top: `HBox styleClass=title-bar` (pasek tytułu)

    | Element                                               | Zdarzenie → metoda | Opis metody |
    |-------------------------------------------------------|---|---|
    | cały pasek                                           | `onMousePressed` → `onTitleBarPressed(...)` | `@FXML` wiąże atrybut `onMousePressed` z metodą w kodzie o tej samej nazwie.<br><br>Początek przeciągania głównego okna aplikacji za pasek tytułu. |
    | cały pasek             | `onMouseDragged` → `onTitleBarDragged(...)` | `@FXML` wiąże atrybut `onMouseDragged` z metodą w kodzie o tej samej nazwie.<br><br>Przesuwanie głównego okna aplikacji za kursorem podczas przeciągania paska tytułu. |
    | `Button fx:id=btnMotyw`                               | `onAction` → `onActionMotyw()` | `@FXML` wiąże atrybut `onAction` z metodą w kodzie o tej samej nazwie.<br><br>Wybór motywu graficznego dla głównego okna aplikacji. Krok po kroku w sekcji `Przepływ w onActionMotyw()` poniżej. |
    | `Button styleClass=window-button`                     | `onAction` → `onActionMinimalizuj()` | `@FXML` wiąże atrybut `onAction` z metodą w kodzie o tej samej nazwie.<br><br>Zwinięcie głównego okna aplikacji. |
    | `Button fx:id=btnMaksymalizuj`                        | `onAction` → `onActionMaksymalizuj()` | `@FXML` wiąże atrybut `onAction` z metodą w kodzie o tej samej nazwie.<br><br>Przełączanie głównego okna aplikacji między zmaksymalizowanym a zwykłym, ze zmianą ikony przycisku. |
    | `Button styleClass=window-button-close`                | `onAction` → `onActionZamknij()` | `@FXML` wiąże atrybut `onAction` z metodą w kodzie o tej samej nazwie.<br><br>Zamknięcie głównego okna i zakończenie aplikacji. |

  - left: `VBox fx:id=sidebar` (pasek boczny)

    | Element | Zdarzenie → metoda | Opis metody |
    |---|---|---|
    | `Button fx:id=btnWprowadzanie` | `onAction` → `onActionWprowadzanie()` | `@FXML` wiąże atrybut `onAction` z metodą w kodzie o tej samej nazwie.<br><br>Przejście do sekcji Wprowadzanie: ładuje widok z pliku `view/entry-view.fxml` do centralnego elementu (center) `BorderPane` głównego okna. |
    | `Button fx:id=btnPodsumowania` | `onAction` → `onActionPodsumowania()` | `@FXML` wiąże atrybut `onAction` z metodą w kodzie o tej samej nazwie.<br><br>Przejście do sekcji Podsumowania: ładuje widok z pliku `view/summary-view.fxml` do centralnego elementu (center) `BorderPane` głównego okna. |
    | `Button fx:id=btnUstawienia` | `onAction` → `onActionUstawienia()` | `@FXML` wiąże atrybut `onAction` z metodą w kodzie o tej samej nazwie.<br><br>Przejście do sekcji Ustawienia: ładuje widok z pliku `view/settings-view.fxml` do centralnego elementu (center) `BorderPane` głównego okna. |
    | `Button fx:id=btnZamknij` | `onAction` → `onActionZamknij()` | `@FXML` wiąże atrybut `onAction` z metodą w kodzie o tej samej nazwie.<br><br>Zamknięcie głównego okna i zakończenie aplikacji. |

  - bottom: `HBox styleClass=status-bar` (pasek statusu)
    - `Label fx:id=lblStatus`

## Pola

| Pole | Opis |
|---|---|
| `log` | `private`, `static`, `final`: stałą można odczytać tylko w kodzie tej samej klasy, ma jedną wartość wspólną dla całej klasy i nie można jej zmienić po utworzeniu.<br><br>Logger SLF4J klasy `MainController`. Używa go tylko `loadView(...)`, żeby zapisać w logu błąd wczytania widoku. |
| `Section` | `private`: typ zagnieżdżony można użyć tylko w kodzie tej samej klasy.<br><br>Typ zagnieżdżony (`enum`), deklaracja typu, a nie pole: nie przechowuje stanu kontrolera. Opisuje sekcje nawigacji i ścieżkę pliku FXML każdej z nich, względem pakietu kontrolera: `WPROWADZANIE` (`view/entry-view.fxml`), `PODSUMOWANIA` (`view/summary-view.fxml`) i `USTAWIENIA` (`view/settings-view.fxml`). Jest kluczem mapy `viewCache` i parametrem metod `show(...)`, `markActive(...)`, `buttonFor(...)` i `loadView(...)`. |
| `themeManager` | `private`: pole można odczytać i zmienić tylko w kodzie tej samej klasy.<br><br>Manager motywu wstrzykiwany z `MySmaugApplication` przez `setThemeManager(...)`. Pole nie jest `final`, bo kontroler powstaje w trakcie `load()`, a `ThemeManager` wymaga gotowej sceny, która istnieje dopiero po `load()`. Do wstrzyknięcia ma wartość `null`. |
| `motywPopover` | `private`: pole można odczytać i zmienić tylko w kodzie tej samej klasy.<br><br>Dymek z wyborem motywu (`Popover` z AtlantaFX). Do pierwszego kliknięcia selektora ma wartość `null`, wtedy `onActionMotyw()` buduje dymek i zapisuje go w tym polu. Kolejne kliknięcia pokazują ten sam dymek. |
| `CSS_CLASS_ACTIVE` | `private`, `static`, `final`: stałą można odczytać tylko w kodzie tej samej klasy Javy, ma jedną wartość wspólną dla całej klasy Javy i nie można jej zmienić po utworzeniu.<br><br>Stała zawierająca nazwę klasy CSS (stylu) `nav-button-active`, którą `markActive(...)` dodaje przyciskowi aktywnej sekcji i zdejmuje poprzedniemu. |
| `CSS_CLASS_STATUS_ERROR` | `private`, `static`, `final`: stałą można odczytać tylko w kodzie tej samej klasy Javy, ma jedną wartość wspólną dla całej klasy Javy i nie można jej zmienić po utworzeniu.<br><br>Stała zawierająca nazwę klasy CSS (stylu) `status-message-error`. `pokazBlad(...)` dodaje ją etykiecie `lblStatus`, żeby błąd wyglądał inaczej niż zwykły status. |
| `viewCache` | `private`, `final`: pole można odczytać tylko w kodzie tej samej klasy, a po przypisaniu mapy w deklaracji nie można go przestawić na inną.<br><br>`EnumMap` z kluczem `Section` i wartością `Node`. Trzyma wczytane widoki sekcji, więc każdy plik FXML jest wczytywany najwyżej raz. Mapa jest zmieniana, a nie wymieniana: `show(...)` dodaje do niej wpisy. |
| `active` | `private`: pole można odczytać i zmienić tylko w kodzie tej samej klasy.<br><br>Sekcja, którą pokazano ostatnio. `markActive(...)` czyta ją, żeby zdjąć klasę aktywności z poprzedniego przycisku, i zapisuje w niej nową sekcję. Do pierwszego `show(...)` ma wartość `null`. |
| `dragOffsetX` | `private`: pole można odczytać i zmienić tylko w kodzie tej samej klasy.<br><br>Odległość w poziomie między kursorem a lewą krawędzią okna, zapisana w momencie naciśnięcia paska tytułu (`onTitleBarPressed(...)`). `onTitleBarDragged(...)` odejmuje ją od pozycji kursora, żeby okno nie przeskakiwało pod kursor. |
| `dragOffsetY` | `private`: pole można odczytać i zmienić tylko w kodzie tej samej klasy.<br><br>Odległość w pionie między kursorem a górną krawędzią okna, zapisana w momencie naciśnięcia paska tytułu (`onTitleBarPressed(...)`). `onTitleBarDragged(...)` odejmuje ją od pozycji kursora, żeby okno nie przeskakiwało pod kursor. |
| `bladAktywny` | `private`: pole można odczytać i zmienić tylko w kodzie tej samej klasy.<br><br>Znacznik, że na pasku statusu jest błąd. Pierwszy `pokazBlad(...)` ustawia go na `true` i nic go nie zeruje do końca sesji. Dopóki jest `true`, `pokazStatus(...)` nie zmienia paska, a kolejny `pokazBlad(...)` zwiększa licznik stłumionych błędów. |
| `liczbaStlumionychBledow` | `private`: pole można odczytać i zmienić tylko w kodzie tej samej klasy.<br><br>Licznik błędów, które przyszły po pierwszym błędzie na pasku statusu. `pokazBlad(...)` zwiększa go przy każdym kolejnym błędzie i dopisuje jego wartość do komunikatu (`(+N wcześniejszych)`). |

Pola `@FXML` (`root`, `btn…`, `lblStatus`) opisuje sekcja `Powiązanie z main-view.fxml`.

## Metody

| Metoda | Opis |
|---|---|
| `initialize()` | `@FXML`, `private`: metodę można wywołać tylko z kodu tej samej klasy, a adnotacja `@FXML` pozwala `FXMLLoader` wywołać ją po wstrzyknięciu pól.<br><br>Wołana przez `FXMLLoader` raz, w trakcie `load()`. Pokazuje sekcję Wprowadzanie (`show(Section.WPROWADZANIE)`), więc główne okno od razu ma widok w środku. Przebieg jest w sekcji `Przepływ w show()`. |
| `setThemeManager(ThemeManager themeManager)` | `public`: metodę można wywołać z każdej klasy.<br><br>Zapisuje podany manager w polu `themeManager` i ustawia tekst selektora motywu na `Motyw: ` plus nazwa motywu, który manager wybrał przy starcie (`displayName(themeManager.getTheme())`). Wołana przez `MySmaugApplication.createMainWindowScene()` po zbudowaniu sceny. |
| `pokazStatus(String komunikat)` | `public`: metodę można wywołać z każdej klasy.<br><br>Wypycha zwykły komunikat na pasek statusu, z dowolnego wątku. Gdy na pasku jest aktywny błąd, komunikat jest ignorowany. Krok po kroku w sekcji `Przepływ w pokazStatus()` poniżej. |
| `pokazBlad(String komunikat)` | `public`: metodę można wywołać z każdej klasy.<br><br>Wypycha komunikat błędu na pasek statusu, z dowolnego wątku. Jest implementacją odbiornika komunikatów (`Consumer<String>`): `MySmaugApplication` rejestruje ją jako `controller::pokazBlad` w `ExceptionHandler`. Krok po kroku w sekcji `Przepływ w pokazBlad()` poniżej. |
| `buildMotywPopover()` | `private`: metodę można wywołać tylko z kodu tej samej klasy Javy.<br><br>`result`: obiekt `Popover`. Dymek z trzema opcjami motywu. Zwrócony dymek zapisuje w polu `motywPopover` metoda `onActionMotyw()`, która woła `buildMotywPopover()`.<br><br>Składa pionowy kontener (`VBox`) z trzema przyciskami opcji (po jednym na wartość `ThemeManager.Theme`, utworzonymi przez `themeOption(...)`), nadaje mu klasę CSS `theme-popover` i owija go w dymek ze strzałką u góry pośrodku, bez możliwości odpięcia i bez nagłówka. |
| `themeOption(ThemeManager.Theme theme)` | `private`: metodę można wywołać tylko z kodu tej samej klasy Javy.<br><br>`result`: obiekt `Button`. Przycisk opcji motywu. `buildMotywPopover()` wkłada go do dymku.<br><br>Tworzy przycisk z nazwą motywu (`displayName(theme)`), nadaje mu klasę CSS `theme-option`, rozciąga na pełną szerokość i podpina akcję: kliknięcie woła `selectMotyw(theme)`. |
| `selectMotyw(ThemeManager.Theme theme)` | `private`: metodę można wywołać tylko z kodu tej samej klasy.<br><br>Wywoływana z akcji przycisku opcji. Przełącza motyw aplikacji, zmienia tekst selektora i zamyka dymek. Krok po kroku w sekcji `Przepływ w selectMotyw()` poniżej. |
| `displayName(ThemeManager.Theme theme)` | `private`: metodę można wywołać tylko z kodu tej samej klasy.<br><br>`result`: `String`. Nazwa motywu pokazywana w interfejsie, którą wykorzystują `setThemeManager(...)`, `themeOption(...)` i `selectMotyw(...)`.<br><br>Mapuje wartość `ThemeManager.Theme` na tekst: `JASNY` na `Jasny`, `CIEMNY` na `Dracula` (motyw ciemny jest pokazany po nazwie palety) i `FIOLETOWY` na `Fioletowy`. |
| `stage()` | `private`: metodę można wywołać tylko z kodu tej samej klasy.<br><br>`result`: obiekt `Stage`. Okno aplikacji, na którym działają `onActionMinimalizuj()`, `onActionMaksymalizuj()`, `onTitleBarPressed(...)` i `onTitleBarDragged(...)`.<br><br>Pobiera okno ze sceny korzenia (`root.getScene().getWindow()`) i rzutuje je na `Stage`. Okno jest bezramkowe (`UNDECORATED`), a kontroler nie dostaje referencji do `Stage` z zewnątrz, więc sięga po nie przez scenę. |
| `show(Section section)` | `private`: metodę można wywołać tylko z kodu tej samej klasy.<br><br>Pokazuje wskazaną sekcję: bierze jej widok z `viewCache` albo wczytuje go przy pierwszym wejściu, ustawia go w środku `root` i oznacza przycisk sekcji jako aktywny. Krok po kroku w sekcji `Przepływ w show()` poniżej. |
| `markActive(Section section)` | `private`: metodę można wywołać tylko z kodu tej samej klasy Javy.<br><br>Przełącza klasę CSS aktywności: jeśli `active` nie jest `null`, zdejmuje `CSS_CLASS_ACTIVE` z przycisku poprzedniej sekcji, potem zapisuje nową sekcję w `active` i dodaje `CSS_CLASS_ACTIVE` jej przyciskowi. Wołana przez `show(...)`, jej efekt na przyciskach jest pokazany w sekcji `Przepływ w show()`. |
| `buttonFor(Section section)` | `private`: metodę można wywołać tylko z kodu tej samej klasy.<br><br>`result`: obiekt `Button`. Przycisk paska bocznego odpowiadający sekcji, który `markActive(...)` oznacza lub odznacza.<br><br>Mapuje wartość `Section` na pole przycisku: `WPROWADZANIE` na `btnWprowadzanie`, `PODSUMOWANIA` na `btnPodsumowania`, `USTAWIENIA` na `btnUstawienia`. |
| `loadView(Section section)` | `private`: metodę można wywołać tylko z kodu tej samej klasy.<br><br>`result`: obiekt `Node`. Korzeń wczytanego widoku sekcji. `computeIfAbsent(...)` zapisuje go w `viewCache` pod kluczem `section`. Metodę woła `computeIfAbsent(...)` w `show(...)` (jako `this::loadView`), tylko gdy widoku nie ma w cache.<br><br>Wczytuje plik FXML sekcji przez nowy `FXMLLoader`. Gdy wczytanie się nie uda, zapisuje błąd w logu i rzuca wyjątek `UncheckedIOException`. Krok po kroku w sekcji `Przepływ w loadView()` poniżej. |

## Cykl życia w tej klasie

### Opis działania

`MainController` nie ma własnego cyklu życia, bo nie rozszerza klasy z JavaFX. Ma za to pięć rodzajów wywołań z zewnątrz:

- JavaFX woła na `MySmaugApplication` metodę `start(...)`. W niej `MySmaugApplication` woła `load()` na `FXMLLoader`. `FXMLLoader` tworzy instancję kontrolera, wstrzykuje pola `@FXML` i woła `initialize()`.
- Po zbudowaniu sceny `MySmaugApplication` wstrzykuje manager motywu przez `setThemeManager(...)`.
- Następnie `MySmaugApplication` rejestruje `pokazBlad(...)` w `ExceptionHandler` jako odbiornik komunikatów.
- W trakcie działania aplikacji JavaFX woła metody `onAction...` i `onTitleBar...` w odpowiedzi na zdarzenia z elementów zdefiniowanych w FXML.
- Niezależnie od tego `ExceptionHandler` woła `pokazBlad(...)` przez zarejestrowany odbiornik, kiedy wyjątek nie zostanie obsłużony (JVM zgłasza go, gdy zwykły wątek kończy się wyjątkiem, a JavaFX, gdy wyjątek wyleci z obsługi zdarzenia na wątku FX, który działa dalej) albo gdy logowanie do pliku zawiedzie (komunikat czeka wtedy w buforze do rejestracji odbiornika).

### Diagram

Kontrakt widziany z zewnątrz, bez współpracujących klas wewnątrz kontrolera. Szczegóły metod są
niżej, w osobnych diagramach.

```mermaid
sequenceDiagram
    participant JFX as JavaFX i JVM
    participant App as MySmaugApplication
    participant FL as FXMLLoader
    participant EH as ExceptionHandler
    participant MC as MainController

    JFX->>App: pokaz glowne okno <br> (start(stage), na watku FX Application Thread)
    activate App
    App->>FL: wczytaj widok glownego okna <br> (load(), main-view.fxml)
    activate FL
    FL->>MC: utworz instancje (fx:controller) i wstrzyknij pola @FXML <br> (konstruktor bezargumentowy, potem pola z adnotacja @FXML)
    activate MC
    MC-->>FL: instancja kontrolera
    deactivate MC
    FL->>MC: zainicjalizuj kontroler (initialize())
    activate MC
    MC-->>FL: powrot
    deactivate MC
    FL-->>App: korzen drzewa wezlow (typ Parent, nie Scene)
    deactivate FL
    App->>FL: pobierz kontroler (getController())
    FL-->>App: MainController
    App->>MC: wstrzyknij manager motywu <br> (setThemeManager(new ThemeManager(scene)))
    activate MC
    MC-->>App: powrot
    deactivate MC
    App->>EH: zarejestruj odbiornik krotkiego komunikatu (pasek statusu) <br> (ustawOdbiornikKomunikatow(controller::pokazBlad))
    activate EH
    opt gdy bufor ma zapisana awarie logowania <br> (z init())
        EH->>MC: pokaz komunikat bledu na pasku statusu <br> (pokazBlad(komunikat) z bufora, jako odbiornik.accept(komunikat))
        activate MC
        MC-->>EH: powrot
        deactivate MC
    end
    EH-->>App: powrot
    deactivate EH
    Note over App: dalsza czesc start(): konfiguracja okna i stage.show() <br> (opis w MySmaugApplication)
    App-->>JFX: powrot
    deactivate App
    Note over MC: glowne okno dziala, kontroler obsluguje zdarzenia i komunikaty
    JFX->>MC: obsluz zdarzenie z elementu FXML <br> (onAction... lub onTitleBar...)
    activate MC
    MC-->>JFX: powrot
    deactivate MC
    JFX->>EH: zglos nieobsluzony wyjatek: watek zakonczyl sie wyjatkiem <br> albo wyjatek wylecial z obslugi zdarzenia na watku <br> FX Application Thread, ktory dziala dalej <br> (uncaughtException(t, e))
    activate EH
    EH->>MC: pokaz komunikat bledu na pasku statusu <br> (pokazBlad(komunikat), wolane przez referencje controller::pokazBlad jako odbiornik.accept(komunikat))
    activate MC
    MC-->>EH: powrot
    deactivate MC
    EH-->>JFX: powrot
    deactivate EH
```

**Dlaczego `ThemeManager` jest wstrzykiwany setterem, a nie konstruktorem.** Konstruktor kontrolera
woła `FXMLLoader` w trakcie `load()`, bez żadnych argumentów. `ThemeManager` wymaga sceny
(`new ThemeManager(scene)`), a scena powstaje dopiero z wyniku `load()`. Gdyby kontroler miał dostać
manager w konstruktorze, w chwili tworzenia kontrolera ani sceny, ani managera jeszcze by nie było.
Dlatego manager trafia do kontrolera osobnym wywołaniem `setThemeManager(...)` po zbudowaniu sceny
(patrz [MySmaugApplication](../app/MySmaugApplication.md)).

## Przepływ w `show()`

### Opis działania

Metoda pyta `viewCache` o widok wskazanej sekcji, a gdy go tam nie ma, `computeIfAbsent` woła
`loadView(section)`, który wczytuje plik FXML (szczegóły w `Przepływ w loadView()`). Wynik, wczytany
przed chwilą albo wzięty z cache, trafia do środka `root` przez `setCenter(view)`. Na końcu metoda oznacza
przycisk sekcji jako aktywny: jeśli była już jakaś aktywna sekcja, jej przycisk traci klasę CSS
`nav-button-active`, a przycisk nowej sekcji ją dostaje.

Jeśli wczytanie widoku się nie powiedzie, wyjątek z `loadView(...)` przerywa `show(...)`: środek `root`
i aktywny przycisk zostają bez zmian, a widok nie trafia do cache.

### Diagram

```mermaid
sequenceDiagram
    participant Wol as "Wolajacy (initialize() lub onAction...)"
    participant MC as MainController
    participant Cache as "viewCache (EnumMap)"
    participant Root as "root (BorderPane)"
    participant Btn as "Przyciski nawigacji (Button)"

    Wol->>MC: show(section)
    activate MC
    MC->>Cache: pobierz widok sekcji, a gdy go brak, zaladuj <br> (computeIfAbsent(section, this::loadView))
    activate Cache
    opt widoku sekcji nie ma jeszcze w cache <br> (klucza section nie ma w viewCache)
        Cache->>MC: zaladuj widok sekcji z pliku FXML <br> (loadView(section), szczegoly w sekcji Przeplyw w loadView())
        activate MC
        MC-->>Cache: widok (Node)
        deactivate MC
        Note over Cache: widok trafia do cache pod kluczem section
    end
    Cache-->>MC: widok (Node, z cache albo swiezo zaladowany)
    deactivate Cache
    MC->>Root: ustaw widok jako srodek okna <br> (setCenter(view))
    activate Root
    Root-->>MC: powrot
    deactivate Root
    Note over MC,Btn: markActive(section) <br> (wlasna metoda MainController operujaca na przyciskach nawigacji: <br> poprzedni przycisk traci klase aktywnosci, nowy ja dostaje, section trafia do pola active)
    opt byla juz aktywna sekcja (active != null)
        MC->>Btn: zdejmij klase aktywnosci z przycisku poprzedniej sekcji <br> (buttonFor(active).getStyleClass().remove(CSS_CLASS_ACTIVE))
        activate Btn
        Btn-->>MC: powrot
        deactivate Btn
    end
    MC->>Btn: dodaj klase aktywnosci przyciskowi wybranej sekcji <br> (buttonFor(section).getStyleClass().add(CSS_CLASS_ACTIVE))
    activate Btn
    Btn-->>MC: powrot
    deactivate Btn
    MC-->>Wol: powrot
    deactivate MC
```

**Dlaczego widoki są ładowane leniwie i trzymane w cache.** Każde wejście w sekcję przechodzi przez
`computeIfAbsent`, więc plik FXML sekcji jest wczytywany najwyżej raz, a kolejne wejścia pokazują ten
sam obiekt `Node`. Gdyby `show(...)` wczytywało widok przy każdym kliknięciu, każde wejście tworzyłoby
nowy widok z nową instancją jego kontrolera, więc wszystko, co użytkownik zdążył wpisać lub ustawić w
sekcji, zniknęłoby po przełączeniu na inną i z powrotem. Leniwe wczytanie sprawia też, że aplikacja przy
starcie wczytuje tylko sekcję Wprowadzanie, a pozostałe dopiero na żądanie.

**Dlaczego wyjątek z `loadView(...)` nie psuje cache.** `computeIfAbsent` zapisuje wynik w mapie dopiero po
tym, jak funkcja zwróci wartość. Gdy `loadView(...)` rzuci wyjątek, w `viewCache` nie powstaje wpis, więc
następne wejście w tę sekcję spróbuje wczytać plik jeszcze raz.

## Przepływ w `loadView()`

### Opis działania

Metoda najpierw pobiera adres pliku FXML sekcji (`MainController.class.getResource(section.fxml)`). Jeśli
zasobu nie ma w classpath, `Objects.requireNonNull` rzuca wyjątek `NullPointerException` z komunikatem
`Brak zasobu FXML: ...`, więc literówka w ścieżce pliku wychodzi od razu i z nazwą pliku. Potem tworzy
nowy `FXMLLoader` dla tego adresu i woła `load()`.

Jeśli `load()` się powiedzie, metoda zwraca korzeń wczytanego widoku. Jeśli `load()` rzuci wyjątek
`IOException`, metoda zapisuje w logu błąd z nazwą sekcji, ścieżką pliku i samym wyjątkiem (ze
stacktrace'em), a potem rzuca nowy wyjątek `UncheckedIOException` z przyczyną w postaci oryginalnego
`IOException`.

### Diagram

```mermaid
sequenceDiagram
    participant Cache as "viewCache (EnumMap)"
    participant MC as MainController
    participant FL as FXMLLoader
    participant Log as "Logger (log)"

    Cache->>MC: zaladuj widok sekcji z pliku FXML <br> (loadView(section))
    activate MC
    Note over MC: adres pliku FXML sekcji jest pobierany z classpath, <br> brak zasobu konczy metode wyjatkiem NullPointerException <br> (Objects.requireNonNull(MainController.class.getResource(section.fxml), ...))
    MC->>FL: wczytaj widok z pliku FXML sekcji <br> (new FXMLLoader(url).load())
    activate FL
    Note over FL: wynik jest dokladnie 1 z 2, zalezy od tego, czy load() rzucil IOException
    alt wczytanie udane (load() nie rzucil IOException)
        FL-->>MC: widok (Node, korzen wczytanego pliku FXML)
        MC-->>Cache: widok (Node)
    else wczytanie nieudane (load() rzucil IOException)
        FL-->>MC: IOException
        MC->>Log: zapisz blad wczytania widoku ze stacktrace'em <br> (error("Nie udalo sie zaladowac widoku sekcji {} ({})", section, section.fxml, e))
        activate Log
        Log-->>MC: powrot
        deactivate Log
        MC--xCache: wyjatek UncheckedIOException z przyczyna IOException <br> (throw new UncheckedIOException(..., e))
    end
    deactivate FL
    deactivate MC
```

**Dlaczego `IOException` jest zamieniany na `UncheckedIOException`.** Metoda `loadView(...)` jest podawana
do `computeIfAbsent` jako `this::loadView`, czyli jako `Function`, której metoda `apply` nie deklaruje
wyjątków kontrolowanych. Gdyby `loadView(...)` deklarowała `throws IOException`, nie mogłaby być
przekazana w tym miejscu. Opakowanie wyjątku w `UncheckedIOException` zachowuje oryginalną przyczynę
(`getCause()`), a jednocześnie pozwala wyjątkowi wyjść przez `computeIfAbsent` do `show(...)`.

**Dlaczego błąd jest logowany tutaj, choć i tak wyleci wyjątek.** Wpis w `loadView(...)` zapisuje w logu
nazwę sekcji (`section`), ścieżkę pliku FXML i oryginalny `IOException` ze stacktrace'em, w chwili, gdy
błąd się zdarzył. Komunikat samego `UncheckedIOException` zawiera tylko ścieżkę pliku, bez nazwy sekcji.
Wpis w logu nie zależy też od tego, kto i czy w ogóle obsłuży wyjątek wyżej (patrz sekcja
`Obsługa błędów` i [ExceptionHandler](../logging/ExceptionHandler.md)).

## Przepływ w `pokazStatus()`

### Opis działania

Metoda może być wołana z dowolnego wątku, a etykieta paska statusu wolno zmieniać tylko na wątku FX
Application Thread. Dlatego cała zmiana jest opakowana w `Platform.runLater(...)`: wołający dostaje
powrót od razu, a lambda wykona się później na wątku FX.

Gdy lambda się wykonuje, sprawdza znacznik `bladAktywny`. Jeśli na pasku jest aktywny błąd, lambda wraca
bez zmiany paska, więc zwykły komunikat nie przykrywa błędu. W przeciwnym razie wpisuje komunikat do
`lblStatus`.

### Diagram

```mermaid
sequenceDiagram
    participant Wol as "Wolajacy (dowolny watek)"
    participant MC as MainController
    participant PL as Platform
    participant Lbl as "lblStatus (Label)"

    Wol->>MC: pokaz zwykly komunikat na pasku statusu <br> (pokazStatus(komunikat))
    activate MC
    MC->>PL: odloz zmiane paska na watek FX Application Thread <br> (Platform.runLater(lambda))
    activate PL
    PL-->>MC: powrot (zadanie zakolejkowane)
    deactivate PL
    MC-->>Wol: powrot
    deactivate MC
    Note over PL,MC: pozniej, na watku FX Application Thread
    PL->>MC: wykonaj odlozone zadanie (lambda z runLater)
    activate MC
    Note over MC: wynik jest dokladnie 1 z 2, zalezy od znacznika bladAktywny
    alt na pasku jest aktywny blad (bladAktywny == true)
        Note over MC: komunikat jest ignorowany, lambda wraca bez zmiany paska
    else na pasku nie ma bledu (bladAktywny == false)
        MC->>Lbl: wpisz komunikat na pasek <br> (lblStatus.setText(komunikat))
        activate Lbl
        Lbl-->>MC: powrot
        deactivate Lbl
    end
    MC-->>PL: powrot
    deactivate MC
```

**Dlaczego `Platform.runLater(...)`.** Etykieta jest elementem interfejsu, który wolno zmieniać tylko
na wątku FX. Komunikat statusu może przyjść z wątku roboczego, na przykład z zadania w tle. Gdyby metoda
zmieniała etykietę bezpośrednio, taki wątek zmodyfikowałby ją poza wątkiem FX. JavaFX nie zabezpiecza
elementów interfejsu przed dostępem z wielu wątków, więc taka zmiana może zgłosić wyjątek albo zostawić
interfejs w niespójnym stanie.

**Dlaczego błąd ma priorytet nad zwykłym komunikatem.** Błąd na pasku oznacza stan aplikacji, w którym
dalsza praca jest niezalecana, więc zwykły status nie może go po cichu zastąpić. Gdyby `pokazStatus(...)`
nadpisywał pasek zawsze, komunikat o błędzie znikałby przy najbliższym statusie, a użytkownik nie
zobaczyłby, że coś jest nie tak.

## Przepływ w `pokazBlad()`

### Opis działania

Tak jak `pokazStatus(...)`, metoda może być wołana z dowolnego wątku i odkłada zmianę paska na wątek FX
przez `Platform.runLater(...)`. Lambda sprawdza znacznik `bladAktywny`. Jeśli na pasku nie było jeszcze
błędu, ustawia znacznik na `true` i wpisuje komunikat do `lblStatus`. Jeśli błąd już jest, zwiększa
licznik `liczbaStlumionychBledow` i wpisuje najnowszy komunikat z dopiskiem ` (+N wcześniejszych)`, gdzie
N to wartość licznika.

W obu przypadkach, jeśli etykieta nie ma jeszcze klasy CSS `status-message-error`, lambda ją dodaje.
Znacznik `bladAktywny` nie jest nigdy zerowany, więc błąd zostaje na pasku do końca sesji.

### Diagram

```mermaid
sequenceDiagram
    participant EH as ExceptionHandler
    participant MC as MainController
    participant PL as Platform
    participant Lbl as "lblStatus (Label)"

    EH->>MC: pokaz komunikat bledu na pasku statusu <br> (pokazBlad(komunikat), wolane przez referencje controller::pokazBlad jako odbiornik.accept(komunikat))
    activate MC
    MC->>PL: odloz zmiane paska na watek FX Application Thread <br> (Platform.runLater(lambda))
    activate PL
    PL-->>MC: powrot (zadanie zakolejkowane)
    deactivate PL
    MC-->>EH: powrot
    deactivate MC
    Note over PL,MC: pozniej, na watku FX Application Thread
    PL->>MC: wykonaj odlozone zadanie (lambda z runLater)
    activate MC
    Note over MC: wynik jest dokladnie 1 z 2, zalezy od znacznika bladAktywny
    alt na pasku jest juz blad (bladAktywny == true)
        Note over MC: zwieksz licznik stlumionych bledow <br> (liczbaStlumionychBledow++)
        MC->>Lbl: wpisz najnowszy komunikat z licznikiem wczesniejszych <br> (lblStatus.setText(komunikat + " (+" + liczbaStlumionychBledow + " wczesniejszych)"))
        activate Lbl
        Lbl-->>MC: powrot
        deactivate Lbl
    else na pasku nie bylo jeszcze bledu (bladAktywny == false)
        Note over MC: oznacz, ze blad jest aktywny <br> (bladAktywny = true)
        MC->>Lbl: wpisz komunikat bledu <br> (lblStatus.setText(komunikat))
        activate Lbl
        Lbl-->>MC: powrot
        deactivate Lbl
    end
    opt etykieta nie ma jeszcze klasy bledu <br> (!lblStatus.getStyleClass().contains(CSS_CLASS_STATUS_ERROR))
        MC->>Lbl: nadaj etykiecie wyglad bledu <br> (lblStatus.getStyleClass().add(CSS_CLASS_STATUS_ERROR))
        activate Lbl
        Lbl-->>MC: powrot
        deactivate Lbl
    end
    MC-->>PL: powrot
    deactivate MC
```

**Dlaczego pierwszy błąd zostaje do końca sesji i kolejne go nie zastępują po cichu.** Błąd na pasku
statusu oznacza stan aplikacji, w którym dalsza praca jest niezalecana, więc nic go nie czyści:
ani nawigacja, ani kolejny zwykły status. Kolejny błąd pokazuje najnowszy komunikat z licznikiem
błędów stłumionych po drodze: log ma komplet wpisów, a pasek tylko ostatni komunikat i informację,
że wcześniej były inne.

**Dlaczego w kodzie produkcyjnym nie ma wywołania `pokazBlad(...)` po nazwie.** `MySmaugApplication`
rejestruje metodę w `ExceptionHandler` jako referencję `controller::pokazBlad`, czyli jako odbiornik
(`Consumer<String>`: funkcja „przyjmij tekst, nic nie zwracaj"). Gdy `ExceptionHandler` woła
`odbiornik.accept(komunikat)`, wykonuje się `pokazBlad(komunikat)`. Wywołanie po nazwie jest tylko w
testach widoku. Szczegóły rejestracji są w [MySmaugApplication](../app/MySmaugApplication.md), a
dostarczania komunikatów w [ExceptionHandler](../logging/ExceptionHandler.md).

## Przepływ w `onActionMotyw()`

### Opis działania

Metoda otwiera dymek wyboru motywu przy przycisku selektora. Jeśli dymek nie był jeszcze zbudowany
(`motywPopover == null`), najpierw buduje go przez `buildMotywPopover()` i zapisuje w polu. Potem pokazuje
dymek przy przycisku `btnMotyw` (`motywPopover.show(btnMotyw)`). Kolejne kliknięcia pokazują ten sam dymek.

### Diagram

```mermaid
sequenceDiagram
    participant JFX as JavaFX (zdarzenia z interfejsu)
    participant MC as MainController
    participant Pop as "Popover (AtlantaFX)"

    JFX->>MC: obsluz klikniecie selektora motywu <br> (onActionMotyw())
    activate MC
    opt dymek nie byl jeszcze zbudowany <br> (motywPopover == null)
        MC->>Pop: buildMotywPopover() <br> (wlasna metoda MainController operujaca na Popover: <br> tworzy dymek z trzema opcjami motywu)
        activate Pop
        Pop-->>MC: Popover (zapisany w polu motywPopover)
        deactivate Pop
    end
    MC->>Pop: pokaz dymek przy przycisku selektora <br> (motywPopover.show(btnMotyw))
    activate Pop
    Pop-->>MC: powrot
    deactivate Pop
    MC-->>JFX: powrot
    deactivate MC
```

**Dlaczego dymek jest budowany leniwie.** Dymek ma sens dopiero wtedy, gdy użytkownik kliknie
selektor, więc `onActionMotyw()` buduje go przy pierwszym kliknięciu i zapisuje w `motywPopover`. Kolejne
kliknięcia wykorzystują ten sam obiekt zamiast tworzyć nowy za każdym razem. Dzięki temu kontroler nie
płaci kosztu budowy dymku przy starcie aplikacji ani wtedy, gdy selektor nigdy nie zostanie użyty.

## Przepływ w `selectMotyw()`

### Opis działania

Metoda jest wołana z akcji przycisku opcji (`themeOption(...)` podpina kliknięcie pod
`selectMotyw(theme)`). Najpierw przełącza motyw aplikacji w `ThemeManager` (`setTheme(theme)`), potem
zmienia tekst przycisku selektora na `Motyw: ` plus nazwa wybranego motywu, a na końcu zamyka dymek.

Jeśli `ThemeManager` rzuci wyjątek, tekst selektora i dymek zostają bez zmian, a wyjątek trafia do
handlera nieobsłużonych wyjątków wątku FX.

### Diagram

```mermaid
sequenceDiagram
    participant JFX as JavaFX (zdarzenia z interfejsu)
    participant MC as MainController
    participant TM as ThemeManager
    participant Btn as "btnMotyw (Button)"
    participant Pop as "Popover (AtlantaFX)"

    JFX->>MC: obsluz klikniecie opcji motywu <br> (selectMotyw(theme), wolane z akcji e -> selectMotyw(theme) ustawionej w themeOption)
    activate MC
    MC->>TM: przelacz motyw aplikacji <br> (setTheme(theme))
    activate TM
    TM-->>MC: powrot
    deactivate TM
    MC->>Btn: wpisz na przycisku nazwe wybranego motywu <br> (btnMotyw.setText("Motyw: " + displayName(theme)))
    activate Btn
    Btn-->>MC: powrot
    deactivate Btn
    MC->>Pop: zamknij dymek <br> (motywPopover.hide())
    activate Pop
    Pop-->>MC: powrot
    deactivate Pop
    MC-->>JFX: powrot
    deactivate MC
```

## Klasy, z którymi `MainController` się komunikuje

Pomijam typy JDK i frameworka (`Platform`, `Stage`, `Node`, `BorderPane`, `Button`, `Label`,
`FXMLLoader`, `Popover`, `Logger`), bo mają własną dokumentację. Poniżej tylko klasy z pakietu
`hexatorn.*`.

### `ThemeManager` (`hexatorn.mysmaug.tools.ThemeManager`)

**Skąd:** instancję tworzy `MySmaugApplication.createMainWindowScene()` (`new ThemeManager(scene)`) i podaje
kontrolerowi przez `setThemeManager(...)`. Kontroler nie tworzy jej sam.

- `getTheme()`: zwraca motyw wybrany przez managera przy starcie (wg ustawienia systemu), wołane w
  `setThemeManager(...)` do ustawienia tekstu selektora.
- `setTheme(ThemeManager.Theme theme)`: przełącza motyw aplikacji, wołane w `selectMotyw(...)`.
- `ThemeManager.Theme`: enum motywów (`JASNY`, `CIEMNY`, `FIOLETOWY`), używany w sygnaturach
  `themeOption(...)`, `selectMotyw(...)` i `displayName(...)` oraz w `buildMotywPopover()` do utworzenia
  trzech opcji.

## Obsługa błędów

- **`loadView(...)`** rzuca wyjątek `NullPointerException`, gdy brakuje pliku FXML sekcji, oraz
  `UncheckedIOException`, gdy `FXMLLoader.load()` rzuci `IOException` (po zapisaniu błędu w logu). Żaden z
  nich nie jest łapany w kontrolerze: wychodzą przez `computeIfAbsent` do `show(...)`, a stamtąd do
  wołającego.
- **Wyjątek z `show(...)` przy starcie** (z `initialize()`, wołanego w trakcie `load()` w
  `createMainWindowScene()`) wychodzi z `load()` do `start(...)`, które deklaruje `throws IOException` i nie
  łapie go, więc przerywa start aplikacji.
- **Wyjątek z `show(...)` po kliknięciu** (pierwsze wejście w sekcję Podsumowania lub Ustawienia) wychodzi
  z metody `onAction...` do JavaFX, na wątku FX, gdzie obsługuje go handler nieobsłużonych wyjątków tego
  wątku ([ExceptionHandler](../logging/ExceptionHandler.md), wpięty w `MySmaugApplication.start(...)`).
  Widok nie trafia do cache, więc następne kliknięcie ponowi próbę wczytania.
- **`pokazStatus(...)` i `pokazBlad(...)`** odkładają całą pracę na etykiecie do `Platform.runLater(...)`,
  więc ewentualny wyjątek z lambdy wystąpi później, na wątku FX, a nie w kodzie, który zgłasza komunikat.
- **`selectMotyw(...)`** nie łapie wyjątków z `ThemeManager.setTheme(...)`: wyjątek wychodzi z akcji
  przycisku do JavaFX, a tekst selektora i dymek zostają bez zmian.
