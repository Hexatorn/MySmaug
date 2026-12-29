# `LogRotation`: rotacja pliku logu przy starcie

`src/main/java/hexatorn/mysmaug/logging/LogRotation.java`

`LogRotation` to bezstanowa klasa narzędziowa (`final`, prywatny konstruktor), która zmienia nazwę zbyt dużego pliku logu na nazwę ze znacznikiem czasu (archiwizuje go) i usuwa najstarsze archiwa, zostawiając zadaną liczbę najnowszych. Jest wołana wyłącznie raz, na początku [MySmaugApplication.init()](../app/MySmaugApplication.md), zanim `LoggerFactory.getLogger(...)` zwiąże SLF4J z Logbackiem i Logback otworzy plik logu do zapisu.

**Dokumenty powiązane:**

- [MySmaugApplication](../app/MySmaugApplication.md): główna klasa aplikacji JavaFX, jej punkt wejścia i cykl życia. **Relacja:** wywołuje `obrocJesliZaDuzy(...)` raz, w `init()`. **W dokumencie:** kolejność kroków w `init()` i powód, dla którego rotacja musi być przed pierwszym `getLogger`.
## Odpowiedzialność

- Sprawdza, czy aktywny plik logu istnieje i czy przekracza zadany limit rozmiaru (w MB).
- Gdy przekracza, zmienia jego nazwę na nazwę z dopisanym znacznikiem czasu (np. `mysmaug-20261025_193301.log`).
- Usuwa najstarsze archiwa, zostawiając w katalogu logów `limitArchiwalnych` najnowszych.
- Rozpoznaje wyłącznie **własne** archiwa po nazwie, więc nie rusza obcych plików w katalogu logów.
- Nie propaguje `IOException` na zewnątrz: awaria systemu plików jest połykana, żeby rotacja nie przerwała startu aplikacji.

## Pola

Klasa nie ma pól instancyjnych, jest bezstanowa. Poza dwiema stałymi opisuję też typ zagnieżdżony i konstruktor, w kolejności jak w kodzie.

| Element | Opis |
| --- | --- |
| `BAJTOW_NA_MB` | `private`, `static`, `final`: stałą można odczytać tylko w kodzie tej samej klasy, ma jedną wartość wspólną dla całej klasy i nie można jej zmienić po utworzeniu.<br><br>Stała `long` równa `1_048_576L` (1 MB w bajtach). Zamienia limit rozmiaru podany w MB na bajty, żeby dało się go porównać z `Files.size(...)`. |
| `WZORZEC_ZNACZNIKA` | `private`, `static`, `final`: stałą można odczytać tylko w kodzie tej samej klasy, ma jedną wartość wspólną dla całej klasy i nie można jej zmienić po utworzeniu.<br><br>Stała typu `DateTimeFormatter` ze wzorcem `yyyyMMdd_HHmmss`. Ten sam formatter służy do zapisu znacznika w nazwie nowego archiwum (`nazwaArchiwum`) i do odczytu znacznika ze starych archiwów (`dopasujArchiwum`), więc oba kierunki nie mogą się rozjechać. |
| `Archiwum(Path plik, LocalDateTime znacznik)` | `private`, `record`: typ jest dostępny tylko w kodzie tej samej klasy, a kompilator sam generuje konstruktor, akcesory i `equals`/`hashCode`/`toString` dla swoich dwóch składowych (jest też niejawnie `static`, więc istnieje bez instancji `LogRotation`).<br><br>Typ zagnieżdżony, nie pole: deklaracja typu, a nie przechowywana wartość. Para: ścieżka pliku archiwum i znacznik czasu odczytany z jego nazwy. Pozwala posortować archiwa po znaczniku bez ponownego parsowania nazwy. |
| `LogRotation()` | `private`: konstruktor można wywołać tylko z kodu tej samej klasy, więc nikt spoza niej nie utworzy instancji.<br><br>Konstruktor prywatny. Blokuje tworzenie instancji, klasa to zestaw statycznych metod (utility class), stanu nie potrzebuje. |

## Metody

| Metoda | Opis |
| --- | --- |
| `obrocJesliZaDuzy(Path plikLogu, double progMB, int limitArchiwalnych)` | `public`, `static`: metodę można wywołać z każdej klasy, na samej klasie, bez tworzenia instancji; jedyna metoda publiczna.<br><br>Gdy `plikLogu` istnieje i jest większy niż `progMB`, zmienia jego nazwę na nazwę archiwum, a potem usuwa najstarsze archiwa ponad `limitArchiwalnych`. Gdy pliku nie ma albo jest nie większy niż limit rozmiaru, nie robi nic. Połyka `IOException`. Wołana spoza klasy przez `MySmaugApplication.init()`. Krok po kroku w sekcji `Przepływ` poniżej. |
| `przytnijArchiwa(Path plikAktywny, int limitArchiwalnych)` | `private`, `static`: metodę można wywołać tylko z kodu klasy `LogRotation`, na samej klasie, bez instancji.<br><br>Wylistowuje pliki w katalogu aktywnego logu, wybiera własne archiwa, sortuje je od najnowszego i usuwa wszystkie ponad `limitArchiwalnych`. Deklaruje `throws IOException`, a łapie go dopiero `obrocJesliZaDuzy`, jedyny wołający. Krok po kroku w sekcji `Przepływ` poniżej. |
| `nazwaArchiwum(Path plikLogu)` | `private`, `static`: metodę można wywołać tylko z kodu klasy `LogRotation`, na samej klasie, bez instancji.<br>`result`: `String`. Nazwa pliku archiwum, np. `mysmaug-20261025_193301.log`, używana przez `obrocJesliZaDuzy` jako nowa nazwa pliku logu.<br><br>Składa nazwę z rdzenia nazwy aktywnego pliku, myślnika, bieżącego czasu lokalnego w formacie `yyyyMMdd_HHmmss` i oryginalnego rozszerzenia. |
| `wzorzecNazwyArchiwum(Path plikLogu)` | `private`, `static`: metodę można wywołać tylko z kodu klasy `LogRotation`, na samej klasie, bez instancji.<br>`result`: `Pattern`. Wyrażenie regularne rozpoznające własne archiwa danego pliku logu, używane przez `przytnijArchiwa` i dalej przez `dopasujArchiwum`.<br><br>Buduje wzorzec `rdzeń-(data_godzina)rozszerzenie`, z rdzeniem i rozszerzeniem zabezpieczonymi przez `Pattern.quote`. Wzorzec sprawdza zakresy pól: rok inny niż 0000, miesiąc 01-12, dzień 01-31, godzina 00-23, minuta i sekunda 00-59. Grupa przechwytująca wyciąga znacznik czasu do sortowania. Kopia tego wzorca jest w `LogTestSupportTools.WZORZEC_ARCHIWUM`, więc zmienia się je razem. |
| `dopasujArchiwum(Path plik, Pattern wzorzecArchiwum)` | `private`, `static`: metodę można wywołać tylko z kodu klasy `LogRotation`, na samej klasie, bez instancji.<br>`result`: `Archiwum` albo `null`. Obiekt z plikiem i jego znacznikiem czasu, gdy nazwa pasuje do wzorca, a `null` dla obcego pliku oraz dla nazwy, której znacznika nie da się sparsować (`DateTimeParseException`). Używana przez `przytnijArchiwa` jako filtr i źródło klucza sortowania naraz.<br><br>Dopasowuje nazwę pliku do wzorca jeden raz i wyciąga znacznik z grupy 1, zamiast dopasowywać dwukrotnie (osobno w filtrze, osobno przy sortowaniu). |
| `rdzenNazwy(Path plikLogu)` | `private`, `static`: metodę można wywołać tylko z kodu klasy `LogRotation`, na samej klasie, bez instancji.<br>`result`: `String`. Nazwa pliku bez rozszerzenia (np. `mysmaug`), używana przez `nazwaArchiwum` i `wzorzecNazwyArchiwum`.<br><br>Obcina nazwę przed ostatnią kropką. Gdy kropki nie ma, zwraca całą nazwę. |
| `rozszerzenieNazwy(Path plikLogu)` | `private`, `static`: metodę można wywołać tylko z kodu klasy `LogRotation`, na samej klasie, bez instancji.<br>`result`: `String`. Rozszerzenie z kropką (np. `.log`) albo pusty tekst, używane przez `nazwaArchiwum` i `wzorzecNazwyArchiwum`.<br><br>Bierze nazwę od ostatniej kropki. Gdy kropki nie ma, zwraca pusty tekst. |

## Przepływ w `obrocJesliZaDuzy()`

### Opis działania

Metoda zaczyna od sprawdzenia, czy aktywny plik logu istnieje i jest zwykłym plikiem. Jeśli go nie ma, nie ma czego archiwizować i metoda od razu kończy pracę. Jeśli plik jest, metoda odczytuje jego rozmiar w bajtach. Limit rozmiaru jest podany w megabajtach, więc metoda zamienia go na bajty i dopiero wtedy porównuje z rozmiarem pliku. Gdy plik mieści się w limicie, metoda też kończy pracę bez żadnej zmiany.

Dopiero gdy rozmiar przekracza limit, metoda zmienia nazwę pliku na nazwę ze znacznikiem czasu, czyli archiwizuje go. Zaraz potem wywołuje `przytnijArchiwa`, która usuwa najstarsze archiwa ponad `limitArchiwalnych` (jej przebieg opisuje następna sekcja). Po powrocie z niej metoda kończy pracę.

Każdy z tych kroków może zakończyć się wyjątkiem `IOException`. Metoda go łapie i kończy pracę normalnie, więc taka awaria nie zatrzymuje startu aplikacji. Jeden przypadek nie jest łapany: błąd w trakcie przeglądania listy plików w `przytnijArchiwa` przychodzi jako `UncheckedIOException` i opuszcza metodę.

### Diagram

```mermaid
sequenceDiagram
    participant Wol as Wolajacy (MySmaugApplication.init())
    participant LR as LogRotation
    participant FS as Files (java.nio.file)

    Wol->>LR: obrocJesliZaDuzy(plikLogu, progMB, limitArchiwalnych)
    activate LR
    LR->>FS: sprawdz, czy aktywny plik logu istnieje i jest zwyklym plikiem <br> (isRegularFile(plikLogu))
    activate FS
    FS-->>LR: powrot
    deactivate FS
    alt plik logu nie istnieje <br> (nie ma czego rotowac)
        LR-->>Wol: powrot, nic nie zmieniono
    else plik logu istnieje
        LR->>FS: odczytaj rozmiar pliku logu w bajtach <br> (size(plikLogu))
        activate FS
        FS-->>LR: powrot
        deactivate FS
        alt rozmiar nie wiekszy niz limit rozmiaru <br> (progMB przeliczone na bajty)
            LR-->>Wol: powrot, nic nie zmieniono
        else rozmiar wiekszy niz limit rozmiaru
            LR->>FS: zmien nazwe pliku logu na nazwe archiwum ze znacznikiem czasu <br> (move(plikLogu, archiwum))
            activate FS
            FS-->>LR: powrot
            deactivate FS
            Note right of LR: przytnijArchiwa(plikLogu, limitArchiwalnych) <br> opisane w osobnym diagramie ponizej
            LR-->>Wol: powrot po rotacji
        end
    end
    Note right of LR: kazde wywolanie FS moze zamiast powrotu rzucic IOException <br> jest on polykany, a metoda konczy sie zwyklym powrotem
    deactivate LR
```

**Dlaczego rotacja jest wołana tylko przy starcie, przed pierwszym `getLogger`.** Dopiero `LoggerFactory.getLogger(...)` wiąże SLF4J z Logbackiem i w tym samym momencie Logback otwiera `log/mysmaug.log` do zapisu. Wcześniej plik nie ma aktywnego uchwytu zapisu, więc `Files.move` może go swobodnie przemianować. Gdyby rotacja szła w trakcie sesji, próbowałaby zmienić nazwę pliku z otwartym uchwytem, co na Windows się nie udaje. Dlatego aplikacja ma własną rotację przy starcie, a nie `RollingFileAppender`, który podmienia plik w trakcie działania (szczegóły kolejności w opisie `init()` w [MySmaugApplication](../app/MySmaugApplication.md)).

**Dlaczego wyjątki `IOException` są połykane.** Rotacja jest dodatkiem do logowania, nie warunkiem uruchomienia aplikacji. Gdyby awaria zmiany nazwy pliku (np. brak uprawnień, brak miejsca, archiwum o tej samej nazwie już istnieje, bo `Files.move` nie nadpisuje) przerwała `init()`, użytkownik nie uruchomiłby aplikacji z powodu sprzątania starych logów. Konsekwencja: po takiej awarii plik logu zostaje większy niż limit rozmiaru i rotacja po cichu nie zadziałała, a najstarsze archiwa też nie są usuwane, bo usuwanie zaczyna się dopiero po udanej zmianie nazwy pliku logu. Brak zgłoszenia jest tu świadomy: ta sama zasada co przy teście zapisywalności w [LoggingState](LoggingState.md).

## Przepływ w `przytnijArchiwa()`

### Opis działania

Metoda pobiera listę plików z katalogu, w którym leży aktywny plik logu. Z tej listy zostawia tylko własne archiwa, czyli pliki, których nazwa pasuje do wzorca archiwum, a z każdej pasującej nazwy odczytuje znacznik czasu. Obce pliki są w tym momencie pomijane i nigdy nie trafiają do usunięcia.

Następnie sortuje archiwa od najnowszego do najstarszego według znacznika z nazwy pliku. Pierwsze `limitArchiwalnych` archiwów zostaje w katalogu. Każde kolejne, czyli starsze, metoda usuwa po kolei, od najnowszego z nadmiarowych do najstarszego. Jeśli archiwum zniknęło w międzyczasie, usunięcie nie jest błędem.

Metoda nie łapie `IOException`. Wyjątek z pobrania listy albo z usuwania trafia do `obrocJesliZaDuzy`, która jest jedynym wołającym i go połyka.

### Diagram

```mermaid
sequenceDiagram
    participant LR as LogRotation
    participant FS as Files (java.nio.file)

    LR->>FS: pobierz liste plikow w katalogu logow <br> (list(katalog))
    activate FS
    FS-->>LR: strumien plikow
    deactivate FS
    Note right of LR: dopasujArchiwum zostawia tylko wlasne archiwa (nazwa pasuje do wzorca) <br> lista sortowana od najnowszego, wedlug znacznika z NAZWY pliku
    loop dla kazdego archiwum ponad limit najnowszych <br> (od najnowszego z nadmiarowych do najstarszego)
        LR->>FS: usun archiwum, jesli jeszcze istnieje <br> (deleteIfExists(archiwum))
        activate FS
        FS-->>LR: powrot
        deactivate FS
    end
    Note right of LR: IOException z list lub deleteIfExists propaguje sie dalej <br> lapie go obrocJesliZaDuzy
```

**Dlaczego usuwanie dotyczy tylko plików pasujących do wzorca własnych archiwów.** Bez tego każdy plik w katalogu logów poza aktywnym logiem byłby kandydatem do usunięcia. Gdyby użytkownik zostawił tam notatkę albo plik z innej aplikacji, usuwanie by go skasowało tylko dlatego, że nie jest aktywnym logiem. Wzorzec `rdzeń-(data_godzina)rozszerzenie` z zakresami pól rozpoznaje tylko nazwy w takiej postaci, w jakiej tworzy je sama rotacja.

**Dlaczego kolejność „najnowsze" liczy się po znaczniku z nazwy, a nie po czasie modyfikacji pliku.** Czas modyfikacji (`mtime`) może zmienić każdy: wystarczy otworzyć stare archiwum i dopisać znak. Gdyby sortowanie szło po `mtime`, takie stare archiwum uchodziłoby za najnowsze, a naprawdę najnowsze mogłoby zostać usunięte jako nadmiarowe. Znacznik w nazwie jest ustalany raz, przy rotacji, i nie zmienia się bez jawnej zmiany nazwy pliku.

**Dlaczego `dopasujArchiwum` dopasowuje nazwę do wzorca tylko raz.** Ta jedna operacja jednocześnie filtruje (obcy plik daje `null`) i wyciąga znacznik czasu z grupy przechwytującej. Osobne dopasowanie w filtrze i przy sortowaniu wykonywałoby tę samą pracę dwa razy.

## Klasy, z którymi `LogRotation` się komunikuje

Klasa nie wywołuje żadnej innej klasy projektu (`hexatorn.*`), korzysta wyłącznie z JDK (`java.nio.file.Files`, `Path`, `java.time.LocalDateTime`, `DateTimeFormatter`, `java.util.regex.Pattern`), pominiętego tu jako oczywiste z kontekstu.
Jest za to **wywoływana** przez jedną klasę projektu: [MySmaugApplication](../app/MySmaugApplication.md), w `init()`, zaraz po teście zapisywalności z [LoggingState](LoggingState.md). Parametry limitu rozmiaru i liczby archiwów (`PROG_ROTACJI_MB`, `LIMIT_ARCHIWALNYCH`) są stałymi tamtej klasy.

## Obsługa błędów

- `obrocJesliZaDuzy` **nie rzuca wyjątku `IOException` na zewnątrz**. Łapie go w jednym bloku `catch` wokół całego ciała, więc dotyczy to każdego kroku: sprawdzenia pliku, odczytu rozmiaru, zmiany nazwy i usuwania archiwów. Blok jest pusty z założenia: awaria sprzątania starych logów nie jest powodem do zatrzymania startu, a w tym momencie nie istnieje jeszcze logger ani ekran, więc nie ma gdzie jej od razu pokazać (ta sama zasada co przy teście zapisywalności, patrz [LoggingState](LoggingState.md)).
- `przytnijArchiwa` deklaruje `throws IOException` i nie łapie go sam. Propagacja kończy się w `obrocJesliZaDuzy`. Przerwane w połowie usuwanie nie psuje niczego, ale też nie jest dokańczane przy następnym starcie: usuwanie archiwów uruchamia się wyłącznie po udanej zmianie nazwy pliku logu, czyli przy kolejnej rotacji.
