# `ErrorDialog`: okno błędu ze stacktrace'em

`src/main/java/hexatorn/mysmaug/logging/ErrorDialog.java`

`ErrorDialog` to bezstanowa klasa narzędziowa (`final`, prywatny konstruktor), która pokazuje użytkownikowi nieobsłużony wyjątek w oknie `Alert` typu błąd. Okno ma nagłówek z komunikatem wyjątku, treść ze ścieżką pliku logu (jedynego miejsca z pełną historią) i rozwijaną część z pełnym stacktrace'em, który można zaznaczyć i skopiować. Klasa dzieli się na dwie części: `zbuduj(...)` jest czystą metodą budującą, która nie pokazuje okna (da się ją przetestować bez interakcji z ekranem), a `pokaz(...)` dokłada pokazanie okna na wątku JavaFX.

**Dokumenty powiązane:**

- [MySmaugApplication](../app/MySmaugApplication.md): główna klasa aplikacji JavaFX, jej punkt wejścia i cykl życia. **Relacja:** w `createMainWindowScene()` rejestruje odbiornik dialogu, którego lambda woła `ErrorDialog.pokaz(wyjatek, PLIK_LOGU, scene)`. **W dokumencie:** skąd pochodzą argumenty `plikLogu` i `glownaScena` oraz dlaczego lambda owija pokazanie w dodatkowe `Platform.runLater(...)`.
- [LoggingState](LoggingState.md): klasa narzędziowa sprawdzająca zapisywalność logów, która definiuje też nośnik awarii `LoggingState.Failure`. **Relacja:** `ErrorDialog.zbuduj(...)` rozpoznaje ten typ przez `instanceof` i dla niego zmienia treść okna. **W dokumencie:** skąd bierze się `Failure` i dlaczego nigdy nie jest rzucany jako wyjątek.
- [ExceptionHandler](ExceptionHandler.md): handler nieobsłużonych wyjątków, który przekazuje błędy do logu, paska statusu i dialogu. **Relacja:** brak wywołań między tymi klasami. `ExceptionHandler` woła tylko `accept(...)` odbiornika dialogu (`Consumer<Throwable>`), a lambda zarejestrowana w `MySmaugApplication` przekazuje wyjątek do `ErrorDialog.pokaz(...)`. **W dokumencie:** tłumienie dialogu (najwyżej raz na klasę wyjątku w sesji) i bufor awarii logowania.

## Odpowiedzialność

- Buduje okno błędu z komunikatem wyjątku w nagłówku, ścieżką pliku logu w treści i stacktrace'em w rozwijanej części.
- Dobiera treść okna do rodzaju zdarzenia: dla zwykłego wyjątku obiecuje pełny zapis w logu, dla awarii samego logowania (`LoggingState.Failure`) nie składa takiej obietnicy.
- Przenosi do okna styl i motyw głównego okna, bo `Alert` ma własną scenę i sam ich nie dostaje.
- Pokazuje okno na wątku JavaFX, z dowolnego wątku, z którego wołany jest handler wyjątków.

## Pola

Klasa nie ma pól. Jedyny element do opisania to konstruktor:

| Element | Opis |
| --- | --- |
| `ErrorDialog()` | `private`: konstruktor można wywołać tylko z kodu tej samej klasy, więc nikt spoza niej nie utworzy instancji.<br><br>Konstruktor prywatny. Blokuje tworzenie instancji: klasa to zestaw metod statycznych (utility class) i nie potrzebuje stanu. Ciało jest puste, a sam konstruktor istnieje tylko po to, żeby Java nie dodała publicznego domyślnego. |

## Metody

| Metoda | Opis |
| --- | --- |
| `zbuduj(Throwable wyjatek, Path plikLogu, Scene glownaScena)` | `public`, `static`: metodę można wywołać z każdej klasy, na samej klasie, bez tworzenia instancji.<br>`result`: `Alert`. Zbudowane, jeszcze niepokazane okno błędu. Metoda zwraca je zamiast pokazywać, więc wołający decyduje, czy i kiedy je pokazać: `pokaz(...)` woła na nim `show()`, a `MainWindowTest` odczytuje jego zawartość bez otwierania okna.<br><br>Buduje okno błędu dla podanego wyjątku: ustawia tytuł, nagłówek i treść, dokłada rozwijaną część ze stacktrace'em i kopiuje do okna styl głównej sceny. `plikLogu` trafia do treści jako ścieżka bezwzględna, a `glownaScena` jest źródłem arkuszy stylów i klasy motywu. Wołana spoza klasy przez `pokaz(...)` oraz przez testy. Krok po kroku w sekcji `Przepływ w zbuduj()` poniżej. |
| `pokaz(Throwable wyjatek, Path plikLogu, Scene glownaScena)` | `public`, `static`: metodę można wywołać z każdej klasy, na samej klasie, bez tworzenia instancji.<br><br>Pokazuje okno błędu na wątku JavaFX. Jeśli kod już działa na tym wątku, buduje i pokazuje okno od razu. W przeciwnym razie zleca to wątkowi JavaFX przez `Platform.runLater(...)` i wraca bez czekania. Metoda `void`. Wołana spoza klasy przez lambdę zarejestrowaną w `MySmaugApplication.createMainWindowScene()`. Krok po kroku w sekcji `Przepływ w pokaz()` poniżej. |
| `stacktraceJakoTekst(Throwable wyjatek)` | `private`, `static`: metodę można wywołać tylko z kodu klasy `ErrorDialog`, na samej klasie, bez instancji.<br>`result`: `String`. Pełny stacktrace wyjątku (razem z łańcuchem przyczyn) jako zwykły tekst. Korzysta z niego tylko `zbuduj(...)`, żeby wypełnić pole tekstowe w rozwijanej części okna.<br><br>Wywołuje `wyjatek.printStackTrace(...)` na `PrintWriter` zapisującym do `StringWriter` i zwraca zebrany tekst. Zamienia wydruk, który normalnie trafiłby na konsolę, na wartość. Nie dotyka okna ani systemu plików. Metoda trywialna, bez własnego diagramu. |

## Przepływ w `zbuduj()`

### Opis działania

Metoda tworzy `Alert` typu błąd i ustawia tytuł „Błąd aplikacji". Potem wybiera nagłówek: jeśli wyjątek ma komunikat i nie jest on pusty, nagłówkiem jest ten komunikat, bo niesie konkret, którego nazwa klasy nie zdradza. Gdy komunikatu nie ma, nagłówek jest ogólny i zawiera prostą nazwę klasy wyjątku.

Następnie metoda wybiera treść okna. Dla awarii logowania (`wyjatek instanceof LoggingState.Failure`) treść podaje ścieżkę pliku logu i uczciwie zastrzega, że zapis do niego może być niepełny albo się nie udać. Dla każdego innego wyjątku treść zapewnia, że pełny zapis zdarzenia jest w pliku logu, i podaje jego ścieżkę bezwzględną.

Dalej metoda składa tekst stacktrace'u (`stacktraceJakoTekst(wyjatek)`) i wkłada go do pola tekstowego: nieedytowalnego (da się je zaznaczyć i skopiować, ale nie zmienić), bez zawijania wierszy, z identyfikatorem `stacktrace-area`, po którym test odnajduje to pole. Metoda pobiera z okna jego panel (`alert.getDialogPane()`) tylko raz i zapisuje go w zmiennej `panelDialogu`. Do tego panelu wkłada pole jako treść rozwijaną (`setExpandableContent`), a potem kopiuje do niego styl.

Na końcu metoda kopiuje do panelu okna styl głównego okna aplikacji: arkusze stylów z samej sceny, arkusze stylów z jej korzenia oraz klasy stylu korzenia, których nazwa zaczyna się od `theme-`. Metoda zwraca gotowy `Alert`, niepokazany. W żadnym z tych kroków nie łapie wyjątków: błąd (np. `null` zamiast sceny) wylatuje do wołającego.

### Diagram

```mermaid
sequenceDiagram
    participant Wol as Wolajacy (ErrorDialog.pokaz() lub test)
    participant ED as ErrorDialog
    participant EX as Throwable (parametr wyjatek)
    participant AL as Alert
    participant TA as TextArea
    participant DP as DialogPane (zmienna panelDialogu)
    participant SC as Scene (parametr glownaScena)
    participant RT as Parent (korzen glownej sceny)

    Wol->>ED: zbuduj(wyjatek, plikLogu, glownaScena)
    activate ED

    ED->>AL: utworz okno bledu <br> (new Alert(Alert.AlertType.ERROR) tworzy jeszcze niepokazane okno)
    activate AL
    AL-->>ED: nowy Alert, jeszcze niepokazany
    deactivate AL
    ED->>AL: setTitle("Błąd aplikacji")
    activate AL
    AL-->>ED: powrot
    deactivate AL

    ED->>EX: pobierz komunikat wyjatku (getMessage())
    activate EX
    EX-->>ED: String z komunikatem albo null, gdy wyjatek nie ma komunikatu
    deactivate EX
    Note right of ED: naglowek ustawiany jest dokladnie raz, <br> wybor 1 z 2 zalezy od komunikatu wyjatku
    alt komunikat wyjatku istnieje i nie jest pusty <br> (komunikatWyjatku != null i nie isBlank())
        ED->>AL: ustaw naglowek na komunikat wyjatku <br> (setHeaderText(komunikatWyjatku))
        activate AL
        AL-->>ED: powrot
        deactivate AL
    else wyjatek nie ma komunikatu albo komunikat jest pusty
        ED->>EX: pobierz prosta nazwe klasy wyjatku <br> (wyjatek.getClass().getSimpleName(): getClass() zwraca obiekt Class, a getSimpleName() jego nazwe bez pakietu)
        activate EX
        EX-->>ED: String z nazwa klasy, np. "Failure"
        deactivate EX
        ED->>AL: ustaw naglowek ogolny z nazwa klasy <br> (setHeaderText("Wystąpił nieoczekiwany błąd: " + nazwa klasy))
        activate AL
        AL-->>ED: powrot
        deactivate AL
    end

    Note right of ED: tresc ustawiana jest dokladnie raz, <br> wybor 1 z 2 zalezy od rodzaju wyjatku
    alt wyjatek jest nosnikiem awarii logowania <br> (wyjatek instanceof LoggingState.Failure)
        ED->>AL: ustaw tresc ze sciezka logu i zastrzezeniem, ze zapis moze byc niepelny <br> (setContentText("Ścieżka pliku logu: " + plikLogu.toAbsolutePath() + ". Zapis do niego może być niepełny albo się nie udać."))
        activate AL
        AL-->>ED: powrot
        deactivate AL
    else zwykly wyjatek
        ED->>AL: ustaw tresc z zapewnieniem o pelnym zapisie w logu i sciezka logu <br> (setContentText("Pełny zapis zdarzenia znajduje się w pliku logu: " + plikLogu.toAbsolutePath()))
        activate AL
        AL-->>ED: powrot
        deactivate AL
    end

    ED->>TA: utworz pole tekstowe z pelnym stacktrace <br> (new TextArea(stacktraceJakoTekst(wyjatek)) tekst sklada wlasna metoda ErrorDialog)
    activate TA
    TA-->>ED: nowy TextArea z tekstem stacktrace
    deactivate TA
    ED->>TA: setId("stacktrace-area")
    activate TA
    TA-->>ED: powrot
    deactivate TA
    ED->>TA: setEditable(false)
    activate TA
    TA-->>ED: powrot
    deactivate TA
    ED->>TA: setWrapText(false)
    activate TA
    TA-->>ED: powrot
    deactivate TA
    ED->>AL: pobierz panel okna i zapisz go w zmiennej <br> (DialogPane panelDialogu = alert.getDialogPane())
    activate AL
    AL-->>ED: DialogPane tego okna, od teraz dostepny w zmiennej panelDialogu
    deactivate AL
    ED->>DP: wstaw pole ze stacktrace jako tresc rozwijana <br> (panelDialogu.setExpandableContent(obszarStacktrace))
    activate DP
    DP-->>ED: powrot
    deactivate DP

    ED->>SC: pobierz arkusze stylow sceny (glownaScena.getStylesheets())
    activate SC
    SC-->>ED: lista arkuszy (ObservableList<String>), w tej aplikacji zwykle pusta
    deactivate SC
    ED->>DP: dopisz arkusze sceny do arkuszy okna <br> (panelDialogu.getStylesheets().addAll(glownaScena.getStylesheets()))
    activate DP
    DP-->>ED: boolean: czy lista sie zmienila (wynik ignorowany)
    deactivate DP

    ED->>SC: pobierz korzen glownej sceny (glownaScena.getRoot())
    activate SC
    SC-->>ED: korzen wezlow sceny (Parent)
    deactivate SC
    ED->>RT: pobierz arkusze stylow korzenia (getStylesheets())
    activate RT
    RT-->>ED: lista arkuszy korzenia, tu jest styles.css przypiety w main-view.fxml
    deactivate RT
    ED->>DP: dopisz arkusze korzenia do arkuszy okna <br> (panelDialogu.getStylesheets().addAll(glownaScena.getRoot().getStylesheets()))
    activate DP
    DP-->>ED: boolean: czy lista sie zmienila (wynik ignorowany)
    deactivate DP

    ED->>SC: pobierz korzen glownej sceny (glownaScena.getRoot())
    activate SC
    SC-->>ED: korzen wezlow sceny (Parent)
    deactivate SC
    ED->>RT: pobierz klasy stylu korzenia (getStyleClass())
    activate RT
    RT-->>ED: lista klas stylu korzenia, w tym klasa motywu ustawiona przez ThemeManager, np. theme-fioletowy
    deactivate RT
    loop dla kazdej klasy stylu korzenia, ktorej nazwa zaczyna sie od "theme-" <br> (filter(klasa -> klasa.startsWith("theme-")))
        ED->>DP: dopisz te klase do klas stylu okna <br> (panelDialogu.getStyleClass()::add)
        activate DP
        DP-->>ED: powrot
        deactivate DP
    end

    ED-->>Wol: zbudowany Alert, jeszcze niepokazany <br> (return alert)
    deactivate ED
```

**Dlaczego styl i klasę motywu trzeba kopiować.** `Alert` ma własną, odrębną scenę, więc nie widzi ani `styles.css`, ani klasy motywu, którą `ThemeManager` nakłada na korzeń głównej sceny. Bazowy motyw AtlantaFX jest ustawiany globalnie dla aplikacji (`Application.setUserAgentStylesheet(...)`), więc okno dostaje go samo. Reszta już nie: bez kopiowania okno zawsze wyglądałoby jak motyw Jasny, także gdy użytkownik wybrał Ciemny albo Fioletowy. Selektory w `styles.css` dla okna (`.dialog-pane.theme-fioletowy:header ...`) dopasowują klasę motywu na tym samym węźle co `dialog-pane`, bo `DialogPane` jest korzeniem własnej sceny okna, więc klasa motywu musi trafić właśnie na `DialogPane`.

**Dlaczego arkusze są kopiowane z dwóch list.** `main-view.fxml` podpina `styles.css` atrybutem `stylesheets` na elemencie korzenia (`Parent.getStylesheets()`), a nie na scenie. Gdyby metoda kopiowała tylko `Scene.getStylesheets()`, dialog nie dostałby żadnego arkusza i nadal wyglądałby jak Jasny. Lista sceny zostaje na wypadek, gdyby ktoś kiedyś dopiął arkusz na poziomie sceny.

| Źródło | Zawartość w tej aplikacji | Dokąd trafia w oknie |
| --- | --- | --- |
| `glownaScena.getStylesheets()` | zwykle pusta | `DialogPane.getStylesheets()` |
| `glownaScena.getRoot().getStylesheets()` | `styles.css` (z atrybutu `stylesheets` w `main-view.fxml`) | `DialogPane.getStylesheets()` |
| klasy stylu korzenia z prefiksem `theme-` | aktualny motyw ustawiony przez `ThemeManager` (`theme-jasny`, `theme-ciemny` albo `theme-fioletowy`) | `DialogPane.getStyleClass()` |

**Dlaczego filtr po prefiksie `theme-`, a nie lista trzech znanych nazw.** Filtr obejmuje każdy motyw, który ktoś doda w przyszłości. Z twardą listą nowy motyw przestałby się przenosić do okna błędu, a okno znów wyglądałoby jak Jasny, bez żadnego błędu ani ostrzeżenia.

**Dlaczego komunikat wyjątku w nagłówku.** Komunikat niesie konkret, np. „nie udało się przygotować pliku logu w ...", którego sama nazwa klasy nie mówi. Ogólny nagłówek z nazwą klasy jest tylko zapasowy, gdy wyjątek naprawdę nie ma komunikatu (sama nazwa klasy, np. `Failure`, nic nie mówi o przyczynie).

**Dlaczego inna treść dla `LoggingState.Failure`.** Dla zwykłego wyjątku logowanie działa, więc zapewnienie „pełny zapis zdarzenia znajduje się w pliku logu" jest prawdziwe. [LoggingState.Failure](LoggingState.md) oznacza, że to właśnie zapis do pliku logu nie działa. Gdyby okno dla tej awarii powtarzało to samo zapewnienie, obiecywałoby coś, czego samo jest zaprzeczeniem. Dlatego podaje tylko ścieżkę i zastrzega, że zapis może być niepełny albo się nie udać.

**Dlaczego `zbuduj` nie pokazuje okna.** Metoda tylko buduje i zwraca `Alert`, więc test może sprawdzić nagłówek, treść, rozwijaną część i klasy stylu bez otwierania okna na ekranie. Gdyby `zbuduj` sama wołała `show()`, każdy taki test otwierałby prawdziwe okno i zależał od interakcji z ekranem.

## Przepływ w `pokaz()`

### Opis działania

Metoda najpierw sprawdza, na którym wątku działa. Zbudowanie i pokazanie `Alert` jest dozwolone tylko na wątku JavaFX, a [handler nieobsłużonych wyjątków](ExceptionHandler.md) bywa wołany z dowolnego wątku.

Jeśli kod już działa na wątku JavaFX, metoda woła `zbuduj(...)` i od razu `show()` na zwróconym oknie. `show()` nie czeka na zamknięcie okna, więc metoda wraca natychmiast po otwarciu.

Jeśli kod działa na innym wątku, metoda nie buduje okna sama. Przekazuje wątkowi JavaFX lambdę, która zbuduje okno i je pokaże (`Platform.runLater(...)`), i od razu wraca. `runLater` nie czeka na wykonanie lambdy, więc `pokaz(...)` kończy się, zanim okno powstanie. Lambdę wykonuje później wątek JavaFX, a wyjątek z jej wnętrza nie wraca do wołającego.

### Diagram: wywołanie na wątku JavaFX

```mermaid
sequenceDiagram
    participant Wol as Wolajacy (lambda zarejestrowana w MySmaugApplication)
    participant ED as ErrorDialog
    participant PL as Platform
    participant AL as Alert

    Wol->>ED: pokaz(wyjatek, plikLogu, glownaScena)
    activate ED
    ED->>PL: sprawdz biezacy watek (Platform.isFxApplicationThread())
    activate PL
    PL-->>ED: boolean: true, kod dziala na watku JavaFX
    deactivate PL
    ED->>ED: zbuduj(wyjatek, plikLogu, glownaScena) <br> (wlasna metoda ErrorDialog, buduje okno, patrz Przepływ w zbuduj())
    ED-->>ED: zbudowany Alert, jeszcze niepokazany
    ED->>AL: pokaz okno (show())
    activate AL
    AL-->>ED: powrot, okno jest otwarte (show() nie czeka na jego zamkniecie)
    deactivate AL
    ED-->>Wol: powrot
    deactivate ED
```

### Diagram: wywołanie na innym wątku

```mermaid
sequenceDiagram
    participant Wol as Wolajacy (dowolny watek)
    participant ED as ErrorDialog
    participant PL as Platform
    participant AL as Alert

    Wol->>ED: pokaz(wyjatek, plikLogu, glownaScena)
    activate ED
    ED->>PL: sprawdz biezacy watek (Platform.isFxApplicationThread())
    activate PL
    PL-->>ED: boolean: false, kod dziala na innym watku
    deactivate PL
    ED->>PL: zlec watkowi JavaFX zbudowanie i pokazanie okna <br> (Platform.runLater(() -> zbuduj(wyjatek, plikLogu, glownaScena).show()))
    activate PL
    PL-->>ED: powrot, lambda czeka w kolejce (runLater nie czeka na jej wykonanie)
    deactivate PL
    ED-->>Wol: powrot, zanim okno powstalo
    deactivate ED

    Note over Wol ,AL: pozniej, na watku JavaFX, Platform wykonuje zakolejkowana lambde
    PL->>ED: wykonaj lambde <br> (() -> zbuduj(wyjatek, plikLogu, glownaScena).show())
    activate ED
    ED->>ED: zbuduj(wyjatek, plikLogu, glownaScena) <br> (wlasna metoda ErrorDialog, buduje okno, patrz Przepływ w zbuduj())
    ED-->>ED: zbudowany Alert, jeszcze niepokazany
    ED->>AL: pokaz okno (show())
    activate AL
    AL-->>ED: powrot, okno jest otwarte
    deactivate AL
    ED-->>PL: powrot
    deactivate ED
```

**Dlaczego wybór wątku.** `Alert` jest elementem interfejsu JavaFX i wolno go budować oraz pokazywać tylko na wątku JavaFX. Handler wyjątków dostaje błędy z dowolnych wątków, np. z wątku roboczego. Gdyby `pokaz` wołała `show()` bez sprawdzenia wątku, wywołanie z wątku roboczego kończyłoby się wyjątkiem `IllegalStateException` („Not on FX application thread"), czyli błędem w obsłudze błędu: użytkownik nie zobaczyłby dialogu.

**Dlaczego `pokaz` nie ustala kolejności względem głównego okna.** Metoda gwarantuje tylko wątek. To, że dialog ma się pokazać dopiero po `stage.show()` głównego okna (inaczej główne okno przykryłoby dialog w ułamku sekundy), zapewnia wołający: lambda w [MySmaugApplication](../app/MySmaugApplication.md) owija wywołanie `ErrorDialog.pokaz(...)` w dodatkowe `Platform.runLater(...)`.

## Klasy, z którymi `ErrorDialog` się komunikuje

Pominięto typy JDK i JavaFX (`Alert`, `TextArea`, `DialogPane`, `Scene`, `Platform`, `Throwable`, `Path`, `StringWriter`, `PrintWriter`). Z klas projektu (`hexatorn.*`) `ErrorDialog` odwołuje się do jednej, a z drugą łączy ją tylko umowa o nazwach klas stylu.

### `LoggingState.Failure` (`hexatorn.mysmaug.logging.LoggingState.Failure`)

**Skąd:** `ErrorDialog` nie tworzy tego obiektu. Powstaje w `ExceptionHandler.zglosAwarieLogowania(...)` i dociera do `zbuduj(...)` jako zwykły parametr `wyjatek` (typ `Throwable`).

- `instanceof LoggingState.Failure`: rozpoznanie typu. to jedyne użycie tego typu w `ErrorDialog`. Sam nośnik nie wie nic o oknie, a decyzję „jak pokazać" podejmuje `ErrorDialog`.

### `ThemeManager` (`hexatorn.mysmaug.tools.ThemeManager`)

**Skąd:** `ErrorDialog` nie tworzy go i nie ma do niego referencji.

`ErrorDialog` nie woła `ThemeManager` i nie zna jego typu. Zależy od efektu jego pracy: `ThemeManager` nakłada na korzeń głównej sceny klasę `theme-jasny`, `theme-ciemny` albo `theme-fioletowy`, a `zbuduj(...)` kopiuje każdą klasę z prefiksem `theme-` do okna. Umowa między klasami to właśnie ten prefiks.

## Obsługa błędów

- Klasa **nie deklaruje `throws`** i nie łapie wyjątków. `zbuduj(...)` nie sprawdza argumentów: `null` zamiast `plikLogu` (wywołanie `toAbsolutePath()`) albo `glownaScena` (odczyt arkuszy stylów) kończy się wyjątkiem `NullPointerException`, który wylatuje do wołającego.
- Wyjątek z `zbuduj(...)` lub `show()` uruchomionych w `Platform.runLater(...)` nie wraca do wołającego `pokaz(...)`, bo ten już zakończył działanie. Trafia do handlera nieobsłużonych wyjątków jak każdy inny błąd na wątku JavaFX, czyli do [ExceptionHandler](ExceptionHandler.md).