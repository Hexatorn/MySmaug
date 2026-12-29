# `ExceptionHandler`: nieobsłużone wyjątki i awarie logowania w jednym kanale

`src/main/java/hexatorn/mysmaug/logging/ExceptionHandler.java`

`ExceptionHandler` implementuje `Thread.UncaughtExceptionHandler`. Wyjątek, który nie został obsłużony nigdzie po drodze, trafia do logu zamiast zginąć na konsoli, której w spakowanej aplikacji nie ma. Ta sama klasa przekazuje zdarzenie dalej do interfejsu: krótki komunikat na pasek statusu i pełny dialog błędu. Obsługuje też drugie źródło zdarzeń, awarię samego logowania (zgłaszaną przez kod startowy), tym samym kanałem. Klasa nie zna ekranu: odbiorniki (`Consumer`) dostaje z zewnątrz i mogą zostać zarejestrowane później niż pierwsze zdarzenie, dlatego część zdarzeń czeka w buforze. Jedna współdzielona instancja żyje w [MySmaugApplication](../app/MySmaugApplication.md) jako `HANDLER_WYJATKOW`.

**Dokumenty powiązane:**

- [MySmaugApplication](../app/MySmaugApplication.md): główna klasa aplikacji JavaFX, jej punkt wejścia i cykl życia. **Relacja:** tworzy instancję `ExceptionHandler`, wpina ją jako handler wątków i woła jej metody w `init()` i `createMainWindowScene()`. **W dokumencie:** gdzie handler jest wpinięty w wątki (`init()`, `start()`) i skąd pochodzą zarejestrowane odbiorniki.
- [LoggingState](LoggingState.md): klasa narzędziowa sprawdzająca, czy da się pisać do katalogu i pliku logów. **Relacja:** `ExceptionHandler` używa typu `LoggingState.Failure` jako nośnika komunikatu awarii logowania. **W dokumencie:** skąd bierze się komunikat awarii logowania i do czego służy nośnik `Failure`.
- [ErrorDialog](ErrorDialog.md): klasa narzędziowa budująca i pokazująca okno błędu ze stacktrace'em. **Relacja:** brak wywołań między tymi klasami. `ExceptionHandler` woła tylko `odbiornikBledu.accept(...)`, a lambda zarejestrowana w `MySmaugApplication` przekazuje ten wyjątek do `ErrorDialog.pokaz(...)`. **W dokumencie:** jak okno przedstawia dostarczony wyjątek (nagłówek, treść, stacktrace) i na którym wątku się pokazuje.

## Odpowiedzialność

- Zapisuje w logu każdy nieobsłużony wyjątek, ze stacktrace'em i łańcuchem przyczyn.
- Przekazuje zdarzenie do dwóch niezależnych odbiorników: krótkiego komunikatu (np. pasek statusu) i dialogu błędu.
- Pokazuje dialog najwyżej raz na klasę wyjątku w sesji. Tłumi tylko prezentację, a nie zapis do logu.
- Zgłasza awarię logowania tym samym kanałem co wyjątki, bez tłumienia, i buforuje ją, gdy odbiornik jeszcze nie istnieje.
- Rejestruje odbiorniki i dostarcza im to, co czekało w buforze.

## Pola

Klasa nie ma jawnego konstruktora (instancję tworzy `new ExceptionHandler()` w `MySmaugApplication`). Pola:

| Pole | Opis |
| --- | --- |
| `odbiornikKomunikatow` | `private`, `volatile`: pole można odczytać i zmienić tylko w kodzie tej samej klasy, a zmiana zapisana przez jeden wątek jest od razu widoczna dla innych wątków.<br><br>Pole typu `Consumer<String>`. Odbiornik krótkiego komunikatu (np. pasek statusu), `null` do czasu rejestracji.<br><br>`Consumer` to interfejs JDK z jedną metodą `void accept(T)`: przyjmuje wartość i coś z nią robi, nic nie zwracając. Klasa nie zna tego „czegoś". Woła tylko `odbiornikKomunikatow.accept(komunikat)`, a to, co się wtedy wykona, podaje z zewnątrz `MySmaugApplication.createMainWindowScene()` w `ustawOdbiornikKomunikatow(...)`. Jest to referencja do metody `MainController.pokazBlad`, która wpisuje tekst na pasek statusu. Dzięki temu `ExceptionHandler` nie zależy od JavaFX. Referencja do metody (`obiekt::metoda`) i lambda (`tekst -> ...`) to zapis funkcji jako wartości. Kompilator zamienia je na obiekt implementujący `Consumer`, więc klasy z własną metodą `accept` nie ma w kodzie.<br><br>`volatile`, bo rejestracja przychodzi z innego wątku niż zgłoszenia wyjątków. Gdyby pole nie było `volatile`, wątek zgłaszający mógłby nadal widzieć `null` mimo wykonanej rejestracji i komunikat nie dotarłby na ekran. |
| `odbiornikBledu` | `private`, `volatile`: pole można odczytać i zmienić tylko w kodzie tej samej klasy, a zmiana zapisana przez jeden wątek jest od razu widoczna dla innych wątków.<br><br>Pole typu `Consumer<Throwable>`. Odbiornik dialogu błędu, `null` do czasu rejestracji. Przyjmuje `Throwable`, więc obsługuje i prawdziwy wyjątek, i nośnik `LoggingState.Failure`.<br><br>`Consumer` to interfejs JDK z jedną metodą `void accept(T)`: przyjmuje wartość i coś z nią robi, nic nie zwracając. Klasa nie zna tego „czegoś". Woła tylko `odbiornikBledu.accept(wyjatek)`, a to, co się wtedy wykona, podaje z zewnątrz `MySmaugApplication.createMainWindowScene()` w `ustawOdbiornikBledu(...)`. Jest to lambda, która zleca wątkowi JavaFX otwarcie `ErrorDialog`. Dzięki temu `ExceptionHandler` nie zależy od JavaFX. Lambda (`wyjatek -> ...`) i referencja do metody (`obiekt::metoda`) to zapis funkcji jako wartości. Kompilator zamienia je na obiekt implementujący `Consumer`, więc klasy z własną metodą `accept` nie ma w kodzie. |
| `zbuforowanyKomunikat` | `private`, `volatile`: pole można odczytać i zmienić tylko w kodzie tej samej klasy, a zmiana zapisana przez jeden wątek jest od razu widoczna dla innych wątków.<br><br>Pole typu `String`. Jednomiejscowy bufor kanału komunikatów: komunikat awarii logowania zgłoszony, zanim `odbiornikKomunikatow` został zarejestrowany. Nowe zgłoszenie nadpisuje poprzednie. `null` oznacza pusty bufor. |
| `zbuforowanyBlad` | `private`, `volatile`: pole można odczytać i zmienić tylko w kodzie tej samej klasy, a zmiana zapisana przez jeden wątek jest od razu widoczna dla innych wątków.<br><br>Pole typu `Throwable`. Jednomiejscowy bufor kanału dialogu: nośnik awarii logowania zgłoszony, zanim `odbiornikBledu` został zarejestrowany. Bufory są osobne dla każdego kanału, bo kanały rejestrują się niezależnie. |
| `tlumioneKlasyBledow` | `private`, `final`: pole można odczytać tylko w kodzie tej samej klasy, a referencji nie można podmienić po utworzeniu (zawartość zbioru zmienia się).<br><br>Pole typu `Set<String>`, tworzone przez `ConcurrentHashMap.newKeySet()`. Zbiór nazw klas wyjątków, których dialog jest tłumiony: pierwszy wyjątek danej klasy pokazuje dialog i wpisuje jej nazwę do zbioru, kolejne wyjątki tej klasy w sesji dialogu już nie pokazują. Wersja współbieżna, bo handler bywa wołany z wielu wątków naraz, a nie tylko z wątku FX Application Thread. |

## Metody

| Metoda | Opis |
| --- | --- |
| `log()` | `private`, `static`: metodę można wywołać tylko z kodu klasy `ExceptionHandler`, na samej klasie, bez instancji.<br>`result`: `Logger`, własny logger tej klasy. W odróżnieniu od [Diagnostics](Diagnostics.md) tutaj nazwa klasy w pliku logu ma wskazywać `ExceptionHandler`, bo to on rzeczywiście zapisuje każdy z tych wpisów.<br><br>Logger jest pobierany w metodzie, a nie trzymany w polu statycznym, i tak ma zostać. `LoggerFactory.getLogger(...)` uruchamia Logbacka, który od razu otwiera plik logu. `MySmaugApplication` tworzy instancję `ExceptionHandler` już przy swoim ładowaniu, czyli przed rotacją pliku logu w `init()`, a Windows nie pozwala przenieść otwartego pliku. |
| `ustawOdbiornikKomunikatow(Consumer<String> odbiornik)` | `public`: metodę można wywołać z każdej klasy, na instancji `ExceptionHandler`.<br><br>Rejestruje odbiornik krótkich komunikatów: zapisuje go w polu `odbiornikKomunikatow`. Jeśli w buforze `zbuforowanyKomunikat` czeka komunikat zgłoszony przed rejestracją, czyści bufor i od razu przekazuje komunikat nowemu odbiornikowi. Metoda `void`. Wołana spoza klasy przez `MySmaugApplication.createMainWindowScene()`. Krok po kroku w sekcji `Przepływ w ustawOdbiornikKomunikatow()` poniżej. |
| `ustawOdbiornikBledu(Consumer<Throwable> odbiornik)` | `public`: metodę można wywołać z każdej klasy, na instancji `ExceptionHandler`.<br><br>Rejestruje odbiornik dialogu błędu: zapisuje go w polu `odbiornikBledu`. Jeśli w buforze `zbuforowanyBlad` czeka błąd zgłoszony przed rejestracją, czyści bufor i od razu przekazuje błąd nowemu odbiornikowi. Metoda `void`. Wołana spoza klasy przez `MySmaugApplication.createMainWindowScene()`. Krok po kroku w sekcji `Przepływ w ustawOdbiornikBledu()` poniżej. |
| `zglosAwarieLogowania(String komunikat)` | `public`: metodę można wywołać z każdej klasy, na instancji `ExceptionHandler`.<br><br>Zapisuje ostrzeżenie w logu, owija komunikat w `LoggingState.Failure` i dostarcza go do obu kanałów: natychmiast, jeśli odbiornik jest zarejestrowany, albo do bufora, jeśli nie. Metoda `void`. Wołana spoza klasy przez `MySmaugApplication.init()`. Krok po kroku w sekcji `Przepływ w zglosAwarieLogowania()` poniżej. |
| `zresetujDlaTestu()` | `public`: metodę można wywołać z każdej klasy, na instancji `ExceptionHandler`.<br><br>Czyści zbiór `tlumioneKlasyBledow`, wyrejestrowuje oba odbiorniki i opróżnia oba bufory. Metoda `void`. Służy wyłącznie izolacji testów. Jest `public` mimo testowego przeznaczenia, bo `MainWindowTest` (pakiet `controller`) sięga do dzielonej instancji z `MySmaugApplication`, a dostęp pakietowy zamykałby ją testom spoza pakietu `logging`. |
| `uncaughtException(Thread t, Throwable e)` | `public`: metodę można wywołać z każdej klasy, a woła ją na instancji JVM (gdy zwykły wątek bez własnego handlera zakończy się wyjątkiem) albo JavaFX (gdy wyjątek wyleci z obsługi zdarzenia na wątku FX Application Thread).<br><br>Zapisuje wyjątek w logu, wysyła krótki komunikat do odbiornika komunikatów i pokazuje dialog, ale tylko dla pierwszego wyjątku danej klasy w sesji. Metoda `void`, implementuje `Thread.UncaughtExceptionHandler` (`@Override`). Krok po kroku w sekcji `Przepływ w uncaughtException()` poniżej. |
| `rozpakuj(Throwable wyjatek)` | `private`, `static`: metodę można wywołać tylko z kodu klasy `ExceptionHandler`, na samej klasie, bez instancji.<br>`result`: `Throwable`, prawdziwy wyjątek.<br><br>Gdy wyjątek ma układ `RuntimeException(InvocationTargetException(przyczyna))`, który `FXMLLoader` tworzy dla wyjątku z metody `onAction="#..."`, zwraca przyczynę. W każdym innym przypadku (także dla podklas `RuntimeException`) zwraca wyjątek bez zmian. Wołana tylko przez `uncaughtException(...)`. |

Kod układa metody od rejestracji do zgłoszeń. Diagramy poniżej idą w kolejności cyklu życia: najpierw rejestracja, potem zgłoszenie awarii logowania, na końcu nieobsłużony wyjątek.

## Kontrakt zewnętrzny

Zewnętrzni uczestnicy wołają klasę w trzech momentach: kod startowy zgłasza awarię logowania w `init()`, kod budujący scenę rejestruje odbiorniki, a `uncaughtException` woła JVM (gdy zwykły wątek bez własnego handlera zakończy się wyjątkiem) albo JavaFX (gdy wyjątek wyleci z obsługi zdarzenia na wątku FX Application Thread).

```mermaid
sequenceDiagram
    participant MSA as MySmaugApplication
    participant JVM as JVM (wątek bez własnego handlera)
    participant EH as ExceptionHandler

    MSA->>EH: zglosAwarieLogowania(komunikat) <br> (init(), gdy test zapisywalnosci logu nie przeszedl)
    activate EH
    EH-->>MSA: powrot
    deactivate EH
    MSA->>EH: ustawOdbiornikKomunikatow(odbiornik) <br> (createMainWindowScene(), wolane ze start())
    activate EH
    EH-->>MSA: powrot
    deactivate EH
    MSA->>EH: ustawOdbiornikBledu(odbiornik) <br> (createMainWindowScene(), wolane ze start())
    activate EH
    EH-->>MSA: powrot
    deactivate EH
    JVM->>EH: uncaughtException(t, e) <br> (po zakonczeniu watku nieobsluzonym wyjatkiem)
    activate EH
    EH-->>JVM: powrot
    deactivate EH
```

## Przepływ w `ustawOdbiornikKomunikatow()`

### Opis działania

Metoda najpierw zapisuje podany odbiornik w polu, więc od tej chwili wszystkie nowe zgłoszenia trafiają do niego bezpośrednio. Potem odczytuje do zmiennej lokalnej to, co czekało w buforze. Jeśli odbiornik nie jest `null` i w buforze był komunikat, metoda czyści bufor (ustawia `null`) i dopiero potem przekazuje komunikat odbiornikowi. Gdy nic nie czekało albo podano `null`, metoda kończy się po samym zapisaniu pola.

### Diagram

```mermaid
sequenceDiagram
    participant MSA as MySmaugApplication
    participant EH as ExceptionHandler
    participant Odb as Odbiornik komunikatow <br> (np. pasek statusu)

    MSA->>EH: ustawOdbiornikKomunikatow(odbiornik)
    activate EH
    Note right of EH: zapisz odbiornik w polu odbiornikKomunikatow <br> i odczytaj zbuforowanyKomunikat do zmiennej lokalnej
    opt odbiornik nie jest null <br> i w buforze czekal komunikat (zbuforowanyKomunikat nie byl null)
        Note right of EH: najpierw wyczysc bufor <br> (zbuforowanyKomunikat = null)
        EH->>Odb: dostarcz komunikat z bufora <br> (accept(buforowany))
        activate Odb
        Odb-->>EH: powrot
        deactivate Odb
    end
    EH-->>MSA: powrot
    deactivate EH
```

**Dlaczego bufor jest czyszczony przed dostarczeniem.** Komunikat wychodzi z bufora najwyżej raz. Gdyby bufor czyszczono dopiero po `accept(...)`, a odbiornik rzuciłby wyjątek, komunikat zostałby w buforze i trafiłby do kolejnego odbiornika przy następnej rejestracji, choć poprzedni już go próbował pokazać. Teraz wyjątek z odbiornika przerywa metodę, ale bufor jest już pusty (patrz `Obsługa błędów`).

## Przepływ w `ustawOdbiornikBledu()`

### Opis działania

Metoda najpierw zapisuje podany odbiornik w polu `odbiornikBledu`, więc od tej chwili nowe zgłoszenia dla dialogu trafiają do niego bezpośrednio. Potem odczytuje do zmiennej lokalnej błąd, który czekał w buforze `zbuforowanyBlad`. Jeśli odbiornik nie jest `null` i w buforze był błąd, metoda czyści bufor (ustawia `zbuforowanyBlad` na `null`) i dopiero potem przekazuje błąd odbiornikowi. Gdy nic nie czekało albo podano `null`, metoda kończy się po samym zapisaniu pola.

W praktyce w buforze `zbuforowanyBlad` czeka nośnik `LoggingState.Failure`, zgłoszony przez `zglosAwarieLogowania(...)` przed rejestracją odbiornika dialogu.

### Diagram

```mermaid
sequenceDiagram
    participant MSA as MySmaugApplication
    participant EH as ExceptionHandler
    participant Dlg as Odbiornik dialogu bledu

    MSA->>EH: ustawOdbiornikBledu(odbiornik)
    activate EH
    Note right of EH: zapisz odbiornik w polu odbiornikBledu <br> i odczytaj zbuforowanyBlad do zmiennej lokalnej
    opt odbiornik nie jest null <br> i w buforze czekal blad (zbuforowanyBlad nie byl null)
        Note right of EH: najpierw wyczysc bufor <br> (zbuforowanyBlad = null)
        EH->>Dlg: dostarcz blad z bufora <br> (accept(buforowany))
        activate Dlg
        Dlg-->>EH: powrot
        deactivate Dlg
    end
    EH-->>MSA: powrot
    deactivate EH
```

**Dlaczego bufor `zbuforowanyBlad` jest czyszczony przed dostarczeniem.** Błąd wychodzi z bufora najwyżej raz. Gdyby bufor czyszczono dopiero po `accept(...)`, a odbiornik dialogu rzuciłby wyjątek, nośnik awarii zostałby w buforze i dialog pokazałby się ponownie przy następnej rejestracji. Teraz wyjątek z odbiornika przerywa metodę, ale bufor jest już pusty (patrz `Obsługa błędów`).

## Przepływ w `zglosAwarieLogowania()`

### Opis działania

Metoda najpierw zapisuje ostrzeżenie w logu z treścią komunikatu, potem tworzy z komunikatu obiekt `LoggingState.Failure`. To nośnik, który nigdy nie jest rzucany: służy tylko po to, żeby komunikat pasował do odbiornika dialogu przyjmującego `Throwable`. Następnie metoda obsługuje oba kanały niezależnie od siebie.

Dla kanału komunikatów: jeśli `odbiornikKomunikatow` jest zarejestrowany, dostaje surowy komunikat natychmiast. W przeciwnym razie komunikat ląduje w buforze `zbuforowanyKomunikat` i czeka na rejestrację. Dla kanału dialogu postępowanie jest takie samo: odbiornik dialogu dostaje `Failure` od razu albo nośnik trafia do `zbuforowanyBlad`. Zgłoszenie nie przechodzi przez zbiór `tlumioneKlasyBledow`, więc nie jest tłumione.

### Diagram

```mermaid
sequenceDiagram
    participant MSA as MySmaugApplication.init()
    participant EH as ExceptionHandler
    participant Log as Logger (log())
    participant F as LoggingState.Failure
    participant Ost as Odbiornik komunikatow
    participant Dlg as Odbiornik dialogu bledu

    MSA->>EH: zglosAwarieLogowania(komunikat)
    activate EH
    EH->>Log: zapisz ostrzezenie o niedostepnym logowaniu <br> (log().warn("Logowanie do pliku niedostępne: {}", komunikat))
    activate Log
    Log-->>EH: powrot
    deactivate Log
    EH->>F: utworz nosnik komunikatu, ktory nie bedzie rzucany <br> (new Failure(komunikat))
    activate F
    F-->>EH: syntetycznyBlad
    deactivate F
    Note right of EH: dwa kanaly obslugiwane niezaleznie: <br> kazdy ma wlasny odbiornik i wlasny bufor
    alt odbiornikKomunikatow jest zarejestrowany (nie null)
        EH->>Ost: dostarcz komunikat od razu <br> (accept(komunikat))
        activate Ost
        Ost-->>EH: powrot
        deactivate Ost
    else odbiornikKomunikatow jeszcze nie zarejestrowany (null)
        Note right of EH: zbuforowanyKomunikat = komunikat <br> (nadpisuje poprzedni, jesli byl)
    end
    alt odbiornikBledu jest zarejestrowany (nie null)
        EH->>Dlg: dostarcz nosnik awarii od razu <br> (accept(syntetycznyBlad))
        activate Dlg
        Dlg-->>EH: powrot
        deactivate Dlg
    else odbiornikBledu jeszcze nie zarejestrowany (null)
        Note right of EH: zbuforowanyBlad = syntetycznyBlad <br> (nadpisuje poprzedni, jesli byl)
    end
    EH-->>MSA: powrot
    deactivate EH
```

**Dlaczego awaria logowania wymaga bufora, a wyjątki nie.** Zgłoszenie z `init()` przychodzi, zanim scena JavaFX istnieje, więc żaden odbiornik nie jest jeszcze zarejestrowany. Bez bufora komunikat o tym, że log nie działa, zniknąłby, a użytkownik dowiedziałby się o awarii dopiero z braku pliku. Bufor trzyma go do najbliższej rejestracji danego kanału (patrz `Przepływ w ustawOdbiornikKomunikatow()` i `Przepływ w ustawOdbiornikBledu()`).

**Dlaczego zgłoszenie nie jest tłumione „raz na typ”.** Nośnik ma zawsze ten sam typ `Failure`. Gdyby przechodził przez `tlumioneKlasyBledow`, zająłby wpis dla `Failure` i późniejsze zgłoszenie awarii nie pokazałoby dialogu. Wołający zgłasza awarię logowania jawnie i jednorazowo, więc nie ma serii zdarzeń do filtrowania.

**Dlaczego bufory są jednomiejscowe.** Bufor trzyma jedną wartość, a kolejne zgłoszenie ją nadpisuje. To wystarcza, bo awaria logowania jest zgłaszana raz na start. Kolejka byłaby kodem na przypadek, który nie występuje.

## Przepływ w `uncaughtException()`

### Opis działania

Metodę woła JVM, gdy zwykły wątek bez własnego handlera zakończy się wyjątkiem, albo JavaFX, gdy wyjątek wyleci z obsługi zdarzenia na wątku FX Application Thread, na którym ten handler jest wpięty (ten wątek wtedy nie kończy działania). W obu przypadkach metoda dostaje wątek i wyjątek. Metoda najpierw zapisuje błąd w logu poziomu `ERROR`: nazwa wątku, nazwa klasy i komunikat wyjątku oraz sam wyjątek jako ostatni argument, więc SLF4J rozwija stacktrace i łańcuch przyczyn (`Caused by:`) bez dodatkowego kodu. Ten zapis dostaje każde wystąpienie, bez limitu, i zawsze z oryginalnym wyjątkiem.

Następnie `rozpakuj(e)` zdejmuje opakowanie, które `FXMLLoader` dokłada do wyjątków z przycisków. Wynik trafia do zmiennej `pokazywany` i to on, a nie `e`, jest używany w dalszych krokach.

Potem metoda odczytuje odbiornik komunikatów do zmiennej lokalnej. Jeśli jest zarejestrowany, wysyła mu krótki napis „Błąd: ” z prostą nazwą klasy wyjątku. Następnie odczytuje odbiornik dialogu. Jeśli nie jest zarejestrowany, na tym kończy i nie zapisuje klasy wyjątku w zbiorze `tlumioneKlasyBledow`. Jeśli jest, dodaje pełną nazwę klasy wyjątku do zbioru. Dodanie zwraca `true` tylko przy pierwszym dodaniu tej klasy w sesji i tylko wtedy metoda przekazuje wyjątek odbiornikowi dialogu. Przy kolejnych wyjątkach tej samej klasy dialog się nie pojawia, ale log i komunikat statusu dostają je nadal.

### Diagram

```mermaid
sequenceDiagram
    participant JVM as JVM (wątek bez własnego handlera)
    participant EH as ExceptionHandler
    participant Log as Logger (log())
    participant Ost as Odbiornik komunikatow
    participant Set as tlumioneKlasyBledow
    participant Dlg as Odbiornik dialogu bledu

    JVM->>EH: uncaughtException(t, e)
    activate EH
    EH->>Log: zapisz blad ze stacktrace i lancuchem przyczyn <br> (log().error(..., e) z wyjatkiem jako ostatnim argumentem)
    activate Log
    Log-->>EH: powrot
    deactivate Log
    Note right of EH: zdejmij opakowanie FXMLLoadera, jesli jest <br> (pokazywany = rozpakuj(e))
    Note right of EH: odczytaj odbiornikKomunikatow do zmiennej lokalnej
    opt odbiornikKomunikatow jest zarejestrowany (nie null)
        EH->>Ost: wyslij krotki komunikat <br> (accept("Błąd: " + pokazywany.getClass().getSimpleName()))
        activate Ost
        Ost-->>EH: powrot
        deactivate Ost
    end
    Note right of EH: odczytaj odbiornikBledu do zmiennej lokalnej
    opt odbiornikBledu jest zarejestrowany (nie null)
        EH->>Set: dodaj pelna nazwe klasy wyjatku do zbioru <br> (add(pokazywany.getClass().getName()), atomowo)
        activate Set
        Set-->>EH: true, gdy klasa nowa w zbiorze, false, gdy juz byla
        deactivate Set
        opt klasa wyjatku dodana po raz pierwszy w sesji <br> (add zwrocil true)
            EH->>Dlg: przekaz wyjatek do dialogu <br> (accept(pokazywany))
            activate Dlg
            Dlg-->>EH: powrot
            deactivate Dlg
        end
    end
    EH-->>JVM: powrot
    deactivate EH
```

**Dlaczego opakowanie z przycisków jest zdejmowane.** Każdy wyjątek z metody `onAction="#..."` ma po opakowaniu tę samą klasę `RuntimeException`. Bez zdjęcia opakowania pasek i dialog nie nazywałyby błędu, a pierwszy dialog wyciszałby wszystkie następne błędy z przycisków. Zdejmowany jest tylko dokładnie ten układ, żeby nie zgubić informacji z innych łańcuchów przyczyn.

**Dlaczego tłumienie dotyczy tylko dialogu.** Jeden błąd potrafi powtarzać się w pętli (np. w handlerze zdarzeń), a dialog za każdym razem zasłaniałby użytkownikowi ekran. Log dostaje komplet wystąpień, bo to z niego diagnozuje się potem częstość i kolejność zdarzeń. Gdyby tłumić też log, utracono by dokładnie te dane.

**Dlaczego sprawdzenie i zapamiętanie klasy to jedno wywołanie `add(...)`.** `add` na zbiorze współbieżnym jest atomowe i zwraca `true` tylko jednemu wątkowi. Gdyby kod najpierw pytał `contains(...)`, a potem dodawał, dwa wątki zgłaszające ten sam typ naraz mogłyby oba przejść przez tłumienie i pokazać dialog dwukrotnie.

**Dlaczego odbiornik dialogu jest sprawdzany przed wpisaniem klasy do zbioru.** Wyjątek, którego użytkownik nie zobaczył, bo dialogu nie było jeszcze komu pokazać, nie może wyciszyć kolejnych wyjątków tego samego typu.

**Dlaczego odbiornik jest kopiowany do zmiennej lokalnej.** Rejestracja przyjmuje także `null` (wyrejestrowanie), a pole jest zmieniane z innego wątku. Gdyby kod odczytał pole raz do sprawdzenia `!= null`, a drugi raz do wywołania `accept(...)`, między tymi dwoma odczytami inny wątek mógłby ustawić `null` i wywołanie zakończyłoby się `NullPointerException`. Zmienna lokalna daje sprawdzenie i wywołanie na tej samej referencji.

**Dlaczego komunikat statusu jest krótki (sama nazwa klasy).** Pasek statusu ma pokazać, że coś poszło źle, nie opisywać błędu. Szczegóły są w logu (stacktrace) i w dialogu, więc „Błąd: ” plus prosta nazwa klasy wystarcza na pasku.

### Porównanie dwóch wejść do klasy

| Metoda | Tłumienie „raz na typ” | Bufor przed rejestracją | Kanały |
| --- | --- | --- | --- |
| `uncaughtException` | tak, ale tylko dla dialogu | nie, zdarzenie bez odbiornika trafia tylko do logu | status i dialog |
| `zglosAwarieLogowania` | nie | tak, osobny dla każdego kanału | status i dialog |

## Klasy, z którymi `ExceptionHandler` się komunikuje

Pominięto typy JDK i bibliotek (`Thread`, `Throwable`, `Consumer`, `Set`, `ConcurrentHashMap`, `Logger`). Z klas projektu (`hexatorn.*`) `ExceptionHandler` woła bezpośrednio jedną, a odbiorniki dostaje jako `Consumer`, więc nie zna ich klas.

### `LoggingState.Failure` (`hexatorn.mysmaug.logging.LoggingState.Failure`)

- `new Failure(komunikat)`: tworzy nośnik komunikatu awarii logowania w `zglosAwarieLogowania(...)`. Obiekt nie jest rzucany, tylko przekazywany jako dana do `odbiornikBledu`.

### Odbiorniki rejestrowane z `MySmaugApplication` (`hexatorn.mysmaug.app.MySmaugApplication`)

**Skąd:** `ExceptionHandler` nie tworzy odbiorników. Przekazuje je `MySmaugApplication.createMainWindowScene()` w wywołaniach `ustawOdbiornikKomunikatow(...)` (referencja do `pokazBlad` kontrolera głównego okna) i `ustawOdbiornikBledu(...)` (lambda otwierająca `ErrorDialog.pokaz(...)` przez `Platform.runLater`). Handler wywołuje wyłącznie `accept(...)` i nie wie, co jest po drugiej stronie.

- `accept(String)`: odbiornik komunikatów, krótki napis na pasku statusu.
- `accept(Throwable)`: odbiornik dialogu, pełne okno błędu. Odbiornik sam przenosi pokazanie dialogu na wątek JavaFX, więc handler może być wołany z dowolnego wątku.

## Obsługa błędów

- Klasa **nie deklaruje `throws`** i sama nie rzuca wyjątku. Jest ostatnią linią obrony: nie ma gdzie dalej przekazać błędu, więc tylko zapisuje go w logu i przekazuje odbiornikom.
- Wyjątki z samych odbiorników **nie są łapane**. W `uncaughtException` JVM ignoruje wyjątek wyrzucony z handlera, więc nie wywróci to aplikacji, ale następne kroki metody (np. dialog) się nie wykonają. W `zglosAwarieLogowania` wyjątek z odbiornika wyleci do wołającego, czyli do `init()`.
- Wyjątek zgłoszony w `uncaughtException`, zanim odbiornik dialogu został zarejestrowany, **nie jest buforowany**. Trafia do logu i na pasek statusu (jeśli ten odbiornik jest). Jego klasa nie trafia do `tlumioneKlasyBledow`, więc późniejsze wystąpienie tej klasy, już po rejestracji odbiornika, pokaże dialog. Bufor obsługuje wyłącznie awarię logowania.
- Awaria logowania jest przechowywana w buforze jednomiejscowym. Drugie zgłoszenie przed rejestracją nadpisuje pierwsze (log dostaje oba ostrzeżenia).
