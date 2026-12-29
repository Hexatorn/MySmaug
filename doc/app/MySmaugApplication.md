# `MySmaugApplication`: punkt wejścia aplikacji

`src/main/java/hexatorn/mysmaug/app/MySmaugApplication.java`

`MySmaugApplication` to klasa startowa aplikacji JavaFX, dziedziczy po `javafx.application.Application`
i implementuje jej cykl życia (`init()` → `start()` → `stop()`). To tutaj aplikacja przygotowuje
logowanie, rejestruje globalny handler nieobsłużonych wyjątków i buduje pierwszy widoczny ekran (główne okno aplikacji).

## Odpowiedzialność

- Uruchamia logowanie do pliku, zanim cokolwiek innego w aplikacji zdąży coś zalogować.
- Sprawdza, czy katalog/plik logów są zapisywalne, i rotuje plik logu, jeśli urósł za duży.
- Rejestruje globalny handler nieobsłużonych wyjątków (`Thread.UncaughtExceptionHandler`), żeby
  żaden błąd nie ginął po cichu.
- Buduje scenę głównego okna (`main-view.fxml`) i konfiguruje okno aplikacji (własny, bezramkowy pasek
  tytułu zamiast systemowego).
- Zapisuje w logu granice sesji, start i koniec, żeby dało się odróżnić czyste zamknięcie od
  crasha.

## Dwa punkty wejścia, jeden cel

Aplikację można uruchomić dwiema drogami, obie kończą się tym samym wywołaniem:

- **`Launcher.main(String[] args)`**: zwykły `main()`, wołany jak każdy plain-Javowy program
  (`java -cp ... hexatorn.mysmaug.app.Launcher`). Ta ścieżka będzie używana przez spakowaną
  aplikację (jlink/jpackage), tam nie ma Mavena, potrzebny jest goły plik wykonywalny.
- **`mvn javafx:run`**: wtyczka `javafx-maven-plugin` (konfiguracja `mainClass` w `pom.xml`)
  sama, pod maską, woła `Application.launch(...)` na `MySmaugApplication`, z pominięciem
  `Launcher`a. Ścieżka używana w developmencie (testy tego repo jej nie używają).

Obie drogi kończą się w `Application.launch(MySmaugApplication.class, args)`. Stąd zasada
obowiązująca w całej tej klasie: **logika bootstrapu należy do `init()`/`start()`, nigdy do
`Launcher.main()`**, tylko wtedy działa niezależnie od tego, którymi drzwiami aplikacja
wystartowała.

## Cykl życia JavaFX w tej klasie

### Opis działania

JavaFX woła trzy metody klasy w stałej kolejności. Najpierw `init()`, jeszcze przed uruchomieniem toolkitu, więc bez sceny. Potem `start(stage)`, po starcie toolkitu, na wątku UI: tu aplikacja buduje i pokazuje okno. Kiedy aplikacja działa, żadna z tych metod nie jest wołana. Przy wyjściu przez `Platform.exit()` JavaFX woła `stop()`.

### Diagram

Kontrakt widziany z zewnątrz, tylko JavaFX i `MySmaugApplication`, bez współpracujących klas.
Szczegóły każdej metody są niżej, w osobnych diagramach.

```mermaid
sequenceDiagram
    participant JFX as JavaFX runtime
    participant App as MySmaugApplication

    Note over JFX,App: Launcher.main() lub mvn javafx:run -> Application.launch(MySmaugApplication.class)
    JFX->>App: init()
    activate App
    App-->>JFX: powrot
    deactivate App
    JFX->>App: start(stage)
    activate App
    App-->>JFX: powrot
    deactivate App
    Note over App: aplikacja dziala
    JFX->>App: stop() [Platform.exit()]
    activate App
    App-->>JFX: powrot
    deactivate App
```

### `init()`

Wołane przez JavaFX **przed** uruchomieniem toolkitu, w tym momencie nie ma jeszcze sceny,
więc wszystko, co ta metoda robi, musi radzić sobie bez ekranu.

**Dokumenty powiązane:**

- [LoggingState](../logging/LoggingState.md): klasa narzędziowa sprawdzająca, czy da się pisać do katalogu i
  pliku logów. **Relacja:** `MySmaugApplication` wywołuje `testZapisywalnosc(...)` na początku `init()` i
  przekazuje przyczynę awarii do `ExceptionHandler`. **W dokumencie:** przepływ testu, komunikaty błędów i
  rola nośnika `Failure` w kanale do dialogu błędu.
- [LogRotation](../logging/LogRotation.md): klasa narzędziowa archiwizująca zbyt duży plik logu.
  **Relacja:** `MySmaugApplication` wywołuje `obrocJesliZaDuzy(...)` w `init()`, zaraz po teście
  zapisywalności. **W dokumencie:** przepływ rotacji, nazewnictwo archiwów i usuwanie najstarszych archiwów
  ponad limit.
- [Diagnostics](../logging/Diagnostics.md): klasa narzędziowa zapisująca w logu nagłówek startowy i granice
  sesji. **Relacja:** `MySmaugApplication` wywołuje `zalogujNaglowekStartowy(...)` w `init()` i
  `zalogujZakonczenieSesji(...)` w `stop()`, podając własny logger. **W dokumencie:** zawartość nagłówka i
  powód, dla którego logger podaje wołający.
- [ExceptionHandler](../logging/ExceptionHandler.md): handler nieobsłużonych wyjątków, który przekazuje błędy
  do logu, paska statusu i dialogu. **Relacja:** `MySmaugApplication` tworzy instancję `HANDLER_WYJATKOW`,
  wpina ją jako handler wątków, woła `zglosAwarieLogowania(...)` w `init()` i rejestruje odbiorniki w
  `createMainWindowScene()`. **W dokumencie:** bufor, tłumienie i dostarczenie komunikatu na ekran.

#### Opis działania

Metoda najpierw sprawdza, czy da się pisać do katalogu i pliku logów (`LoggingState.testZapisywalnosc`), i zapamiętuje wynik, jeszcze go nie obsługując. Potem wywołuje `LogRotation.obrocJesliZaDuzy`, która archiwizuje zbyt duży plik logu i usuwa najstarsze archiwa ponad limit. Dopiero po tych dwóch krokach metoda wywołuje `LoggerFactory.getLogger(...)`, co wiąże SLF4J z Logbackiem i otwiera plik logu do zapisu, a wynik przypisuje do pola `log`. Zaraz potem zapisuje w logu nagłówek startowy (`Diagnostics.zalogujNaglowekStartowy`).

Jeśli wynik sprawdzenia zapisywalności był negatywny, metoda zgłasza przyczynę przez `HANDLER_WYJATKOW.zglosAwarieLogowania(...)`. Scena JavaFX jeszcze nie istnieje, więc komunikat czeka w buforze na ekran (patrz `Przepływ powiadomień o błędzie` niżej). Na końcu metoda rejestruje `HANDLER_WYJATKOW` jako domyślny handler nieobsłużonych wyjątków dla wątków bez własnego handlera.

#### Diagram

```mermaid
sequenceDiagram
    participant JFX as JavaFX runtime
    participant App as MySmaugApplication
    participant LS as LoggingState
    participant LR as LogRotation
    participant SLF as SLF4J/Logback
    participant Diag as Diagnostics
    participant EH as "ExceptionHandler<BR>(HANDLER_WYJATKOW)"

    JFX->>App: init()
    activate App
    App->>LS: testZapisywalnosc<BR>(KATALOG_LOGOW, PLIK_LOGU)
    activate LS
    LS-->>App: Result
    deactivate LS
    App->>LR: obrocJesliZaDuzy(PLIK_LOGU, ...)
    activate LR
    LR-->>App: powrot
    deactivate LR
    App->>SLF: LoggerFactory.getLogger(MySmaugApplication.class)
    activate SLF
    SLF-->>App: log
    deactivate SLF
    App->>Diag: zalogujNaglowekStartowy(log)
    activate Diag
    Diag-->>App: powrot
    deactivate Diag
    opt test zapisywalnosci nieudany <br> (wynikSprawdzenia.zapisywalny() == false)
        App->>EH: zglos awarie logowania <br> (zglosAwarieLogowania(przyczyna))
        activate EH
        EH-->>App: powrot
        deactivate EH
    end
    Note over App,EH: wpiecie jako domyslny handler watkow bez wlasnego handlera <br> (Thread.setDefault, UncaughtExceptionHandler)
    App-->>JFX: powrot
    deactivate App
```

**Dlaczego kolejność jest sztywna.** Trzy pierwsze wywołania (`testZapisywalnosc` →
`obrocJesliZaDuzy` → `getLogger`) **muszą** iść w tej kolejności, bo dopiero
`LoggerFactory.getLogger(...)`, pierwsze w całej JVM, wiąże SLF4J z Logbackiem (przez
`ServiceLoader`, na module-path udostępnionym przez `requires ch.qos.logback.classic;` w
`module-info.java`) i w tym samym momencie Logback otwiera/tworzy `log/mysmaug.log` do zapisu.

Gdyby sprawdzenie zapisywalności albo rotacja uruchomiły się **po** tym wywołaniu:

- sprawdzenie zapisywalności trafiłoby na plik już otwarty przez Logback, ewentualny błąd
  trafiłby tylko na konsolę (status Logbacka, appender `KONSOLA`), a w spakowanej aplikacji GUI
  bez konsoli zniknąłby bez śladu, zamiast kontrolowanego `zglosAwarieLogowania`.
- rotacja próbowałaby zmienić nazwę pliku z aktywnym uchwytem zapisu, na Windows to się nie uda
  (stąd też zamiast `RollingFileAppender` jest własna rotacja przy starcie,
  ten sam powód).

Pole `log` nie jest `static final` z inline-inicjalizacją właśnie dlatego, musi zostać
przypisane w `init()`, **po** teście i rotacji, nie wcześniej.

Jeśli test zapisywalności wykryje problem, `init()` zgłasza to przez
`HANDLER_WYJATKOW.zglosAwarieLogowania(...)`, komunikat czeka na ekran, który jeszcze nie
istnieje (patrz `Przepływ powiadomień o błędzie` niżej). Na końcu `init()` rejestruje też globalny
handler nieobsłużonych wyjątków (`Thread.setDefaultUncaughtExceptionHandler`).

### `start(Stage)`

Wołane po starcie toolkitu JavaFX, na właściwym wątku UI (FX Application Thread). Scenę i
widoczne okno tworzy dopiero ta metoda.

**Dokumenty powiązane:**

- [MainController](../controller/MainController.md): kontroler głównego okna (`main-view.fxml`), podmienia widoki
  sekcji i obsługuje pasek tytułu, nawigację i pasek statusu. **Relacja:** `createMainWindowScene()` odbiera
  kontroler przez `fxmlLoader.getController()`, woła na nim `setThemeManager(...)` i rejestruje referencję
  `controller::pokazBlad` jako odbiornik komunikatów w `ExceptionHandler`. **W dokumencie:** diagram
  zagnieżdżenia `Stage`, `Scene` i `BorderPane`, powiązanie FXML z polami i metodami, przepływy `show()`,
  `pokazBlad()` i wyboru motywu.
- [ErrorDialog](../logging/ErrorDialog.md): klasa narzędziowa budująca i pokazująca okno błędu ze
  stacktrace'em. **Relacja:** `createMainWindowScene()` rejestruje odbiornik dialogu, którego lambda woła
  `ErrorDialog.pokaz(wyjatek, PLIK_LOGU, scene)`. **W dokumencie:** budowa okna, kopiowanie stylu i motywu
  głównej sceny oraz wybór wątku, na którym okno się pokazuje.

#### Opis działania

Metoda najpierw rejestruje `HANDLER_WYJATKOW` jako handler nieobsłużonych wyjątków na bieżącym wątku, czyli wątku FX Application Thread (powód w tabeli niżej). Potem buduje scenę przez `createMainWindowScene()`: ładuje `main-view.fxml`, wstrzykuje `ThemeManager` do kontrolera i rejestruje w `HANDLER_WYJATKOW` odbiorniki komunikatów i błędów. Jeśli w `init()` sprawdzenie logów zawiodło, rejestracja odbiorników od razu przekazuje im zapamiętany wcześniej komunikat. Następnie `configureStage(...)` ustawia okno (bez systemowej ramki, własny tytuł, ikona, obsługa zmiany rozmiaru), a na końcu metoda pokazuje okno przez `stage.show()`.

Metoda deklaruje `throws IOException`: błąd ładowania pliku FXML nie jest tu łapany.

#### Diagram

```mermaid
sequenceDiagram
    participant JFX as JavaFX runtime
    participant App as MySmaugApplication
    participant FL as FXMLLoader
    participant EH as "ExceptionHandler (HANDLER_WYJATKOW)"
    participant MC as MainController
    participant St as Stage

    JFX->>App: start(stage)
    activate App
    Note over App,EH: wpiecie HANDLER_WYJATKOW jako handlera biezacego watku (FX Application Thread) <br> (Thread.currentThread().setUncaughtExceptionHandler) <br> to wpiecie jest PRZED zbudowaniem sceny
    rect rgba(100, 150, 255, 0.12)
    Note over JFX,St: createMainWindowScene() buduje scene glownego okna
    App->>FL: load() (main-view.fxml)
    activate FL
    FL->>MC: tworzy instancje (fx:controller), wstrzykuje pola @FXML, initialize()
    activate MC
    MC-->>FL: instancja kontrolera (FXMLLoader zapisuje ja w swoim polu)
    deactivate MC
    FL-->>App: korzen drzewa wezlow (typ Parent)
    deactivate FL
    App->>App: utworz scene z korzenia wezlow zwroconego przez load() <br> (new Scene(fxmlLoader.load(), 900, 600))
    App->>FL: getController()
    FL-->>App: MainController
    App->>MC: setThemeManager(new ThemeManager(scene))
    activate MC
    MC-->>App: powrot
    deactivate MC
    App->>EH: zarejestruj odbiornik krotkiego komunikatu (pasek statusu) <br> (ustawOdbiornikKomunikatow(controller::pokazBlad))
    activate EH
    EH-->>App: powrot
    deactivate EH
    App->>EH: zarejestruj odbiornik dialogu bledu <br> (ustawOdbiornikBledu(lambda otwierajaca ErrorDialog))
    activate EH
    EH-->>App: powrot
    deactivate EH
    Note right of EH: jesli init() zglosil awarie logowania, kazda rejestracja od razu <br> przekazuje odbiornikowi zbuforowana awarie <br> szczegoly: sekcja Przeplyw powiadomien o bledzie
    end
    App->>St: configureStage(stage, scene) <br> (wlasna metoda MySmaugApplication operujaca na Stage: <br> konfiguruje okno, bez systemowej ramki, tytul, ikona, scena, obsluga zmiany rozmiaru)
    activate St
    St-->>App: powrot
    App->>St: stage.show()
    St-->>App: powrot
    deactivate St
    App-->>JFX: powrot
    deactivate App
```

Zaznaczony prostokąt obejmuje kroki wykonywane wewnątrz `createMainWindowScene()`. Poza budową sceny
(`createMainWindowScene()`, ładuje `main-view.fxml`, wstrzykuje `ThemeManager` do
kontrolera) i konfiguracją okna (`configureStage()`, bez systemowej ramki, własny pasek tytułu),
`start(Stage)` wpina też drugi handler wyjątków i rejestruje odbiorniki błędów. Na diagramie widać
tylko te wywołania, a szczegóły omawiają poniższe notatki i sekcja `Przepływ powiadomień o błędzie`.

Odbiorniki to implementacje `Consumer` (interfejs JDK: funkcja „przyjmij wartość, nic nie
zwracaj"), które `createMainWindowScene()` podaje do [ExceptionHandler](../logging/ExceptionHandler.md):
referencja `controller::pokazBlad` dla paska statusu (`Consumer<String>`) i lambda otwierająca
`ErrorDialog` dla dialogu (`Consumer<Throwable>`). Handler woła na nich tylko `accept(...)` i nie
zna JavaFX. Co wykonuje `accept`, widać właśnie w `createMainWindowScene()`, nie w klasie handlera.

**Bufor: dlaczego `zglosAwarieLogowania` nie pokazuje niczego od razu.** W momencie wykrycia
awarii (`init()`) scena JavaFX **jeszcze nie istnieje**, nie ma paska statusu, nie ma dialogu,
nie ma czego pokazać. `HANDLER_WYJATKOW.zglosAwarieLogowania(...)` zapamiętuje komunikat (osobno
dla kanału statusu i dla kanału dialogu) i wypycha go automatycznie dopiero przy najbliższej
rejestracji odbiorników, czyli tutaj, w `createMainWindowScene()`, gdy główne okno jest już zmontowane.

**Pułapka kolejności dialogu i głównego okna:** rejestracja odbiornika dialogu (`ustawOdbiornikBledu`)
w `createMainWindowScene()` dzieje się **przed** `stage.show()`. Gdyby flush wołał
`ErrorDialog.pokaz(...)` synchronicznie, `Alert.show()` wykonałby się pierwszy, a zaraz po nim
`stage.show()` pokazałby główne okno **na wierzchu**, przykrywając dialog w ułamku sekundy,
z perspektywy użytkownika popup „nie pokazywał się". Naprawa: konsument w `createMainWindowScene()`
owija `ErrorDialog.pokaz(...)` w dodatkowe `Platform.runLater(...)`, więc pokazanie zawsze ląduje
na **kolejnym** pulsie pętli zdarzeń, czyli zawsze po `stage.show()`.

**Dlaczego handler wyjątków jest wpięty w dwóch miejscach.** `HANDLER_WYJATKOW` jest ustawiany
jako handler wyjątków **dwukrotnie** (raz w `init()`, raz tutaj), z różnych powodów,
rozstrzygnięte empirycznie (cztery kontrolowane obserwacje na żywej aplikacji):

| Wpięcie | Zasięg | Łapie |
| --- | --- | --- |
| `Thread.setDefaultUncaughtExceptionHandler(...)` w `init()` | globalny, każdy wątek bez własnego handlera | wyjątek W TRAKCIE `start()` (przerzucany przez `LauncherImpl` na wątek `main`), wyjątki z osobnych wątków |
| `Thread.currentThread().setUncaughtExceptionHandler(...)` w `start()` | tylko wątek FX Application Thread, na którym zostało wywołane | wyjątek z event handlera PO starcie (ma pierwszeństwo przed fallbackiem) |

Samo `init()`-owe wpięcie wystarczyłoby do złapania każdego przetestowanego przypadku,
`start()`-owe zostaje jako tania (jedna linia) polisa: gdyby coś na wątku FX (np. biblioteka UI)
nadpisało handler wątku, `init()` by tego nie naprawił (nadpisany handler wątku ma pierwszeństwo
przed domyślnym).

### `stop()`

Wołane przez JavaFX przy każdym wyjściu przez `Platform.exit()`, jedyna odpowiedzialność to
zapisanie granicy końca sesji, żeby brak takiego wpisu w logu był sam w sobie sygnałem crasha.

#### Opis działania

Metoda zapisuje w logu wpis o końcu sesji (`Diagnostics.zalogujZakonczenieSesji`) i kończy pracę. Brak tego wpisu w logu oznacza, że aplikacja nie zamknęła się czysto.

#### Diagram

```mermaid
sequenceDiagram
    participant JFX as JavaFX runtime
    participant App as MySmaugApplication
    participant Diag as Diagnostics

    JFX->>App: stop() [Platform.exit()]
    activate App
    App->>Diag: zalogujZakonczenieSesji(log)
    activate Diag
    Diag-->>App: powrot
    deactivate Diag
    App-->>JFX: powrot
    deactivate App
```

## Pola

| Pole | Opis |
| --- | --- |
| `KATALOG_LOGOW`, `PLIK_LOGU` | Ścieżki do katalogu logów (`log/`) i pliku logu (`log/mysmaug.log`), względne, liczą się od katalogu roboczego procesu (`jpackage` tego nie gwarantuje). |
| `PROG_ROTACJI_MB`, `LIMIT_ARCHIWALNYCH` | Limit rozmiaru (1 MB) i liczba archiwalnych plików logu, które rotacja zostawia, parametry przekazywane do `LogRotation.obrocJesliZaDuzy`. |
| `log` | Logger tej klasy (`org.slf4j.Logger`). **Nie** jest `static final` z inline-inicjalizacją, musi być przypisany w `init()`, po teście zapisywalności i rotacji (patrz `init()` wyżej), bo kolejność ma znaczenie. |
| `HANDLER_WYJATKOW` | Jedna, wspólna instancja `ExceptionHandler` (`static final`), używana przez cały czas życia aplikacji do łapania nieobsłużonych wyjątków i buforowania komunikatów, zanim powstanie ekran. Musi być statyczna, bo `createMainWindowScene()` (wołana też przez testy widoku bez instancji aplikacji) potrzebuje do niej dostępu bez referencji do `this`. |

## Klasy, z którymi `MySmaugApplication` się komunikuje

Pomijam typy JDK/JavaFX (`Application`, `Stage`, `Scene`, `FXMLLoader`, `Thread`, `Platform`),
standardowe API frameworka, oczywiste z kontekstu.

### `LoggingState` (`hexatorn.mysmaug.logging.LoggingState`, [dokumentacja](../logging/LoggingState.md))

- `testZapisywalnosc(Path, Path)`: sprawdza, czy da się pisać do katalogu i pliku logów; zwraca
  wynik (`Result`) zamiast rzucać.

### `LogRotation` (`hexatorn.mysmaug.logging.LogRotation`)

- `obrocJesliZaDuzy(Path, double, int)`: zmienia nazwę zbyt dużego pliku logu na nazwę ze znacznikiem czasu (archiwizuje go),
  usuwa najstarsze archiwa ponad limit archiwalnych.

### `Diagnostics` (`hexatorn.mysmaug.logging.Diagnostics`)

- `zalogujNaglowekStartowy(Logger)`: zapisuje w logu wersję aplikacji, środowisko, ścieżkę logu.
- `zalogujZakonczenieSesji(Logger)`: zapisuje granicę końca sesji.

### `ExceptionHandler` (`hexatorn.mysmaug.logging.ExceptionHandler`, instancja `HANDLER_WYJATKOW`)

- `zglosAwarieLogowania(String)`: zgłasza problem z logowaniem, zanim istnieje ekran do jego
  pokazania.
- `ustawOdbiornikKomunikatow(...)`, `ustawOdbiornikBledu(...)`: rejestrują, gdzie mają trafiać
  komunikaty i dialogi błędów.
- Wpięty jako `Thread.UncaughtExceptionHandler` przez `setDefaultUncaughtExceptionHandler`/
  `setUncaughtExceptionHandler` (patrz tabela w `start(Stage)` wyżej).

### `MainController` (`hexatorn.mysmaug.controller.MainController`)

**Skąd:** zwracany przez `FXMLLoader.getController()` po załadowaniu `main-view.fxml` w
`createMainWindowScene()`.

- `setThemeManager(ThemeManager)`: wstrzyknięcie zarządcy motywu kolorystycznego.
- `pokazBlad(String)`: pokazanie komunikatu błędu na pasku statusu (użyte jako referencja metody,
  nie wywołane wprost).

### `ThemeManager` (`hexatorn.mysmaug.tools.ThemeManager`)

Tworzona (`new ThemeManager(scene)`) przez `MySmaugApplication` i wstrzykiwana do kontrolera,
zarządza jasnym/ciemnym motywem.

### `ErrorDialog` (`hexatorn.mysmaug.logging.ErrorDialog`)

- `pokaz(Throwable, Path, Scene)`: pokazuje użytkownikowi okno błędu ze szczegółami; wołane
  z wnętrza lambdy zarejestrowanej jako odbiornik dialogu.

### `WindowResizeHelper` (`hexatorn.mysmaug.tools.WindowResizeHelper`)

- `install(Stage, Scene)`: dodaje obsługę zmiany rozmiaru bezramkowego okna, w
  `configureStage(...)`.

## Obsługa błędów

- `start(Stage)` (i pomocnicze `createMainWindowScene()`) deklarują `throws IOException`, błąd
  ładowania pliku FXML propaguje się dalej, bez łapania na tym poziomie (patrz
  `MainController.loadView` dla ścieżki, która faktycznie loguje przed rzuceniem wyjątku).
- Sprawdzenie zapisywalności logów **nigdy nie rzuca wyjątku**, zwraca wynik jako dane
  (`LoggingState.Result`). Rotacja plików logu połyka `IOException`, ale `UncheckedIOException`
  z przeglądania katalogu (`Files.list`) nie jest łapany i przerwałby `init()`
  (patrz [LogRotation](../logging/LogRotation.md)).
- `zglosAwarieLogowania` i handler wyjątków też nie rzucają wyjątku dalej, to ostatnia linia obrony;
  wyjątek stąd nie miałby już gdzie trafić.

### Przepływ powiadomień o błędzie

`ExceptionHandler` ma jeden fan-out (status + dialog), ale dwie rozłączne ścieżki dostarczenia,
o tym, która ma miejsce, decyduje **stan odbiorników w momencie zgłoszenia**, nie to, skąd
zgłoszenie przyszło:

- **Z buforem**: odbiornik (status albo dialog) jeszcze `null`. W praktyce dotyczy to wyłącznie
  `zglosAwarieLogowania` wołanego z `init()`, jedyne realne
  miejsce wywołania w kodzie produkcyjnym, bo w tym momencie scena JavaFX jeszcze nie istnieje.
  Komunikat/wyjątek trafia do `zbuforowanyKomunikat`/`zbuforowanyBlad` i wypycha się automatycznie
  przy najbliższej rejestracji **tego samego** kanału.
- **Bez bufora**: odbiornik już zarejestrowany. Dotyczy `uncaughtException`, wołanego przez JVM
  po `start()`, gdy `createMainWindowScene()` już zarejestrował oba odbiorniki. Dostarczenie jest
  natychmiastowe; dialog dodatkowo podlega tłumieniu, raz na klasę wyjątku w sesji (log dostaje
  komplet wystąpień bez limitu).

#### Z buforem: zgłoszenie przed rejestracją odbiorników

```mermaid
sequenceDiagram
    participant App as MySmaugApplication
    participant EH as "ExceptionHandler (HANDLER_WYJATKOW)"
    participant MC as MainController
    participant Odb as Odbiornik dialogu <br> (lambda z MySmaugApplication)
    participant FX as Platform (watek JavaFX)
    participant ED as ErrorDialog
    participant SLF as SLF4J/Logback

    Note over App,EH: init(): test zapisywalności logów zawiódł, scena jeszcze nie istnieje, oba odbiorniki == null
    App->>EH: zglosAwarieLogowania(komunikat)
    activate EH
    EH->>SLF: log().warn(..., komunikat)
    activate SLF
    SLF-->>EH: powrot
    deactivate SLF
    Note right of EH: odbiornik statusu == null -> zbuforowanyKomunikat = komunikat
    Note right of EH: odbiornik dialogu == null -> zbuforowanyBlad = syntetyczny blad
    EH-->>App: powrot
    deactivate EH

    Note over App,ED: start(): createMainWindowScene() rejestruje odbiorniki, bufor wypycha się od razu przy rejestracji
    App->>EH: ustawOdbiornikKomunikatow(controller::pokazBlad)
    activate EH
    EH->>MC: pokazBlad(komunikat) [z bufora]
    activate MC
    MC-->>EH: powrot
    deactivate MC
    EH-->>App: powrot
    deactivate EH
    App->>EH: ustawOdbiornikBledu(wyjatek -> Platform.runLater(...))
    activate EH
    EH->>Odb: przekaz blad z bufora <br> (accept(buforowany))
    activate Odb
    Odb->>FX: zlec pokazanie dialogu na pozniej <br> (runLater(() -> ErrorDialog.pokaz(wyjatek, PLIK_LOGU, scene)))
    activate FX
    FX-->>Odb: powrot
    deactivate FX
    Odb-->>EH: powrot
    deactivate Odb
    EH-->>App: powrot
    deactivate EH

    Note over FX,ED: po zakonczeniu start(), watek JavaFX wykonuje zlecone zadanie
    FX->>ED: pokaz(wyjatek, PLIK_LOGU, scene)
    activate FX
    activate ED
    ED-->>FX: powrot
    deactivate ED
    deactivate FX
```

#### Bez bufora: zgłoszenie po rejestracji odbiorników

```mermaid
sequenceDiagram
    participant JVM as JVM
    participant EH as "ExceptionHandler (HANDLER_WYJATKOW)"
    participant MC as MainController
    participant Odb as Odbiornik dialogu (lambda z MySmaugApplication)
    participant FX as Platform (watek JavaFX)
    participant ED as ErrorDialog
    participant SLF as SLF4J/Logback

    Note over JVM,EH: po start(): oba odbiorniki już zarejestrowane, watek konczy sie nieobslużonym wyjatkiem
    JVM->>EH: uncaughtException(t, e)
    activate EH
    EH->>SLF: log().error(..., wyjatek)
    activate SLF
    SLF-->>EH: powrot
    deactivate SLF
    EH->>MC: pokazBlad("Błąd: " + nazwaKlasy) [natychmiast, bez bufora]
    activate MC
    MC-->>EH: powrot
    deactivate MC
    alt klasa wyjątku jeszcze nie pokazana w tej sesji
        EH->>Odb: przekaz wyjatek <br> (accept(e))
        activate Odb
        Odb->>FX: zlec pokazanie dialogu <br> (runLater(() -> ErrorDialog.pokaz(wyjatek, PLIK_LOGU, scene)))
        activate FX
        FX-->>Odb: powrot
        deactivate FX
        Odb-->>EH: powrot
        deactivate Odb
    else klasa już pokazana wcześniej w tej sesji
        Note right of EH: tłumienie dialogu: log i tak dostał komplet powyżej, bez limitu
    end
    EH-->>JVM: powrot
    deactivate EH

    opt dialog zostal zlecony (klasa pokazana po raz pierwszy)
        FX->>ED: pokaz(wyjatek, PLIK_LOGU, scene)
        activate FX
        activate ED
        ED-->>FX: powrot
        deactivate ED
        deactivate FX
    end
```
