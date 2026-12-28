# `LoggingState`: test zapisywalności katalogu logów

`src/main/java/hexatorn/mysmaug/logging/LoggingState.java`

`LoggingState` to bezstanowa klasa narzędziowa (`final`, prywatny konstruktor), sprawdza, czy da
się pisać do katalogu/pliku logów, **zanim** Logback zdąży spróbować i zamiast rzucić wyjątek, zawiedzie
po cichu (Logback przy nieudanym utworzeniu pliku nie rzuca wyjątku, tylko raportuje przez własny
`StatusManager`, którego nikt w tej aplikacji nie ogląda). Test jest uruchamiany z
[MySmaugApplication.init()](../app/MySmaugApplication.md), zanim `LoggerFactory.getLogger(...)`
zwiąże SLF4J z Logbackiem i otworzy plik logu do zapisu.

**Dokumenty powiązane:**

- [MySmaugApplication](../app/MySmaugApplication.md): główna klasa aplikacji JavaFX, jej punkt wejścia i cykl życia. **Relacja:** wywołuje `testZapisywalnosc(...)` w `init()` i zapamiętuje wynik. **W dokumencie:** kolejność kroków w `init()` i to, co aplikacja robi z wynikiem testu.
- [ExceptionHandler](ExceptionHandler.md): handler nieobsłużonych wyjątków, który przekazuje błędy do logu, paska 
  statusu i okna dialogu. **Relacja:** używa typu `Failure` z tej klasy jako nośnika awarii logowania. **W dokumencie:** bufor, tłumienie i dostarczenie komunikatu na ekran.
- [ErrorDialog](ErrorDialog.md): klasa narzędziowa budująca i pokazująca okno błędu ze stacktrace'em. **Relacja:** `ErrorDialog.zbuduj(...)` rozpoznaje typ `Failure` przez `instanceof` i dla niego zmienia treść okna. **W dokumencie:** jak okno dobiera treść do rodzaju zdarzenia i dlaczego dla `Failure` nie obiecuje pełnego zapisu w logu.

## Odpowiedzialność

- Tworzy katalog logów, jeśli nie istnieje, i sprawdza zapisywalność próbnym plikiem (zapis + usunięcie).
- Osobno sprawdza możliwość dopisywania do **już istniejącego** pliku logu, drugie, niezależne sprawdzenie systemu plików.
- Rozróżnia jednoznaczną odmowę praw (`AccessDeniedException`) od innej awarii I/O, dobierając komunikat odpowiednio stanowczy albo ostrożny.
- Nigdy nie rzuca wyjątku, wynik (`Result`) i nośnik awarii dla UI (`Failure`) to dane, nie wyjątki propagowane dalej.

## Pola

Klasa nie ma pól instancyjnych ani statycznych, jest bezstanowa. Elementy warte opisania:

| Element | Opis |
| --- | --- |
| `LoggingState()` | `private`: konstruktor można wywołać tylko z kodu tej samej klasy, więc nikt spoza niej nie utworzy instancji.<br><br>Konstruktor prywatny. Blokuje tworzenie instancji, klasa to zestaw statycznych metod (utility class), stanu nie potrzebuje. |
| `Result(boolean zapisywalny, String przyczyna)` | `public`, `record`: typ jest dostępny z każdej klasy, a kompilator sam generuje konstruktor, akcesory i `equals`/`hashCode`/`toString` dla swoich dwóch składowych (jest też niejawnie `static`, więc istnieje bez instancji `LoggingState`).<br><br>Typ zagnieżdżony, nie pole: deklaracja typu, a nie przechowywana wartość. Wynik testu zwracany z `testZapisywalnosc`. `zapisywalny` mówi, czy da się pisać do logu. `przyczyna` (`null` przy sukcesie) to czytelny komunikat ze ścieżką, bez potrzeby dublowania go u wołającego. |
| `Failure(String komunikat)` | `public`, `static`, `final`: klasa jest dostępna z każdej klasy, istnieje bez instancji `LoggingState` i nie można po niej dziedziczyć.<br><br>Typ zagnieżdżony (klasa dziedzicząca po `RuntimeException`), nie pole: deklaracja typu, a nie przechowywana wartość. Nośnik komunikatu awarii dla wspólnego kanału `ExceptionHandler` → `ErrorDialog`, **nigdy nie jest rzucany** (patrz `Obsługa błędów` niżej), tylko konstruowany jako dana. |

## Metody

| Metoda | Opis |
| --- | --- |
| `testZapisywalnosc(Path katalogLogow, Path plikLogu)` | `public`, `static`: metodę można wywołać z każdej klasy, na samej klasie, bez tworzenia instancji; jedyna metoda publiczna.<br>`result`: obiekt typu `Result`. Zwraca go zamiast rzucać wyjątkiem. Niesie odpowiedź, czy da się pisać do logu (`zapisywalny`) i, gdy nie, tekst przyczyny (`przyczyna`) do pokazania użytkownikowi.<br><br>Test zapisywalności. Tworzy katalog logów, zapisuje i usuwa plik próbny, a gdy `plikLogu` już istnieje, otwiera go w trybie `APPEND` (bez zapisu). Wołana spoza klasy przez `MySmaugApplication.init()`, który przy `zapisywalny == false` przekazuje `przyczyna` do `ExceptionHandler`. Krok po kroku w sekcji `Przepływ` poniżej. |
| `komunikatBrakuPraw(Path plikLogu)` | `private`, `static`: metodę można wywołać tylko z kodu klasy `LoggingState`, na samej klasie, bez instancji.<br>`result`: `String`. Jasna treść komunikatu błędu dostępu, zwracana potem w polu `przyczyna` obiektu `Result` przez `testZapisywalnosc(...)`, jedynego wołającego.<br><br>Składa komunikat dla `AccessDeniedException`: „Brak praw zapisu do katalogu logów lub pliku logu (`<ścieżka bezwzględna>`).". Nie dotyka systemu plików. |
| `komunikatBleduZapisu(Path plikLogu, IOException e)` | `private`, `static`: metodę można wywołać tylko z kodu klasy `LoggingState`, na samej klasie, bez instancji.<br>`result`: `String`. Treść komunikatu o błędzie zapisu z rzeczywistą przyczyną z wyjątku, zwracana potem w polu `przyczyna` obiektu `Result` przez `testZapisywalnosc(...)`, jedynego wołającego.<br><br>Składa komunikat dla pozostałych `IOException`: „Błąd zapisu do logu (`<ścieżka bezwzględna>`): `<e.getMessage()>`". Nie dotyka systemu plików. |

Obie metody pomocnicze używają `Path.toAbsolutePath()`, żeby użytkownik zobaczył pełną ścieżkę
pliku logu, a nie względną względem katalogu roboczego procesu. Wydzielenie ich z bloków `catch`
trzyma treść komunikatów w jednym miejscu, a sam przepływ testu w `testZapisywalnosc`, czytelny.

## Przepływ w `testZapisywalnosc()`

### Opis działania

Metoda najpierw przygotowuje katalog logów: tworzy go, a jeśli już istnieje, nie robi nic. Potem sprawdza, czy w tym katalogu da się zapisywać pliki. Tworzy w nim pusty plik próbny o unikalnej nazwie i od razu go usuwa.

Jeśli właściwy plik logu już istnieje (na przykład z poprzedniej sesji), metoda robi jeszcze jedno, osobne sprawdzenie: otwiera ten plik w trybie dopisywania, ale niczego do niego nie zapisuje, więc dotychczasowa treść zostaje nietknięta. Samo udane otwarcie dowodzi, że zapis do tego konkretnego pliku jest możliwy.

Jeśli żaden z tych kroków nie zakończył się wyjątkiem, metoda zwraca `Result` z `zapisywalny == true` i bez przyczyny. Gdy któryś krok zakończy się wyjątkiem `AccessDeniedException`, system plików wprost odmówił dostępu, więc metoda zwraca `Result` z `zapisywalny == false` i stanowczym komunikatem o braku praw zapisu. Gdy któryś krok zakończy się innym `IOException`, przyczyna jest nieznana z góry, więc komunikat zawiera treść tego wyjątku. W żadnym z tych przypadków wyjątek nie opuszcza metody: awaria jest zwracana jako dane.

### Diagram

```mermaid
sequenceDiagram
    participant Wol as Wolajacy (MySmaugApplication.init())
    participant LS as LoggingState
    participant FS as Files (java.nio.file)

    Wol->>LS: testZapisywalnosc(katalogLogow, plikLogu)
    activate LS
    LS->>FS: createDirectories(katalogLogow)
    activate FS
    FS-->>LS: powrot
    deactivate FS
    LS->>FS: utworz pusty plik probny <br> (writeString(plikProbny, "") tworzy plik i zapisuje w nim pusty tekst)
    activate FS
    FS-->>LS: powrot
    deactivate FS
    LS->>FS: usun plik probny <br> (delete(plikProbny))
    activate FS
    FS-->>LS: powrot
    deactivate FS
    opt gdy wlasciwy plik logu już istnieje <br> (plikLogu, nie plik probny)
        LS->>FS: otworz plik logu w trybie dopisywania, bez zapisu <br> (newByteChannel(plikLogu, APPEND))
        activate FS
        FS-->>LS: powrot
        deactivate FS
    end
    Note right of LS: kazde z powyzszych wywolan FS moze zamiast powrotu rzucic wyjatek <br> zwracany jest dokladnie 1 z 3 wynikow, zalezy od wyniku testu zapisywalnosci
    alt test zapisywalnosci udany <br> (zadne wywolanie FS nie rzucilo wyjatku)
        LS-->>Wol: zwroc wynik: da sie pisac do logu <br> (Result(true, null))
    else test nieudany: odmowa dostepu <br> (AccessDeniedException w ktoryms z wywolan FS)
        LS-->>Wol: zwroc wynik: nie da sie, brak praw zapisu <br> (Result(false, "Brak praw zapisu do ..."))
    else test nieudany: inna awaria zapisu <br> (inny IOException w ktoryms z wywolan FS)
        LS-->>Wol: zwroc wynik: nie da sie, inny blad zapisu <br> (Result(false, "Blad zapisu do logu (...): komunikat wyjatku"))
    end
    deactivate LS
```

**Dlaczego sprawdzenie jest dwuczęściowe (katalog + osobno plik).** Sam zapis pliku próbnego w
katalogu nie wystarcza: katalog może pozwalać tworzyć nowe pliki, a mimo to `plikLogu`, jeśli
istnieje z poprzedniej sesji, mieć zapis odcięty osobno (np. atrybut tylko-do-odczytu
ustawiony na tym jednym pliku). „Utwórz nowy plik w katalogu" i „zapisz do tego konkretnego,
istniejącego pliku" to dwa różne sprawdzenia systemu plików. Gdyby test ograniczył się do
pliku próbnego, awaria zapisu do istniejącego `mysmaug.log` zostałaby wykryta dopiero przez sam
Logback, czyli po cichu, dokładnie ten przypadek, który ta klasa ma wyłapać.

**Dlaczego rozróżnienie `AccessDeniedException` od pozostałych `IOException`.** Jeden komunikat na
wszystkie awarie I/O osłabiałby pewny przypadek niepewnym słowem: `AccessDeniedException` to
wprost odmowa systemu plików, komunikat może być stanowczy. Każda inna `IOException` (katalog
zastąpiony plikiem, brak miejsca na dysku, ...) nie da się jednoznacznie przypisać do braku
uprawnień, zamiast zgadywać (i błędnie sugerować brak uprawnień), komunikat pokazuje rzeczywistą
treść wyjątku (`e.getMessage()`).

| Wyjątek | Komunikat | Pewność diagnozy |
| --- | --- | --- |
| `AccessDeniedException` | „Brak praw zapisu do katalogu logów lub pliku logu (`<ścieżka>`)." | Jednoznaczna, system plików wprost odmówił. |
| inny `IOException` | „Błąd zapisu do logu (`<ścieżka>`): `<e.getMessage()>`." | Nieznana z góry (dysk pełny, katalog zastąpiony plikiem, ...), zamiast zgadywać, komunikat niesie rzeczywistą przyczynę z wyjątku. |

## Klasy, z którymi `LoggingState` się komunikuje

Klasa nie wywołuje żadnej innej klasy projektu (`hexatorn.*`), korzysta wyłącznie z JDK
(`java.nio.file.Files`, `Path`, `StandardOpenOption`), pominiętego tu jako oczywiste z kontekstu.
Jest za to **wywoływana i wykorzystywana** przez trzy klasy projektu,
[MySmaugApplication](../app/MySmaugApplication.md), `ExceptionHandler` i `ErrorDialog`, co
tłumaczy istnienie `Failure`, patrz `Obsługa błędów`.

## Obsługa błędów

- `testZapisywalnosc` **nigdy nie rzuca wyjątku**. Łapie `AccessDeniedException` i ogólny `IOException`,
  zwraca `Result` jako dane, awaria dysku nie może zablokować startu całej aplikacji (ta sama
  zasada co reszta kroków w `init()`, patrz [doc/app/MySmaugApplication.md](../app/MySmaugApplication.md)).
- `Failure` jest `RuntimeException`, ale **świadomie nigdy nie jest rzucany** (`throw`), dziedziczy
  po `RuntimeException` wyłącznie po to, by pasować do sygnatury `Consumer<Throwable>` kanału
  dialogu w `ExceptionHandler`. Pełni rolę zbliżoną do interfejsu-znacznika (jak `Serializable`,
  `Cloneable`), bez własnych metod, tylko jako tag do rozpoznania przez `instanceof`, z tą
  różnicą, że musi być **klasą**, nie interfejsem: `Throwable` to konkretna klasa, nie interfejs,
  więc nie istnieje `implements Throwable`. Jedyny sposób, by obiekt dało się przypisać tam, gdzie
  oczekiwany jest `Throwable` (ten sam `Consumer<Throwable> odbiornikBledu`, którym płynie też
  prawdziwy wyjątek z `uncaughtException(Thread, Throwable)`), to dziedziczenie (`extends`),
  interfejs by tu nie zadziałał niezależnie od tego, jak by go zaprojektować. Przepływ komunikatu
  od testu do dialogu, krok po kroku:
  1. `MySmaugApplication.init()` woła `testZapisywalnosc` i przy `!wynikSprawdzenia.zapisywalny()`
     przekazuje gotowy komunikat (`wynikSprawdzenia.przyczyna()`) do
     `HANDLER_WYJATKOW.zglosAwarieLogowania(...)` (`MySmaugApplication.java:135-144`), w tym
     momencie nie ma jeszcze prawdziwego wyjątku, bo test zwrócił `Result`, nie rzucił wyjątku.
  2. `ExceptionHandler.zglosAwarieLogowania(String)` (`ExceptionHandler.java:74`) dopiero tu owija
     string w `new LoggingState.Failure(komunikat)`, string staje się (nierzucanym) wyjątkiem, i
     przekazuje go do odbiornika dialogu (`ustawOdbiornikBledu`), tym samym kanałem `Consumer<Throwable>`
     co prawdziwe nieobsłużone wyjątki, żeby awaria logowania dała się pokazać tym samym `ErrorDialog`
     co zwykły nieobsłużony wyjątek, bez drugiej implementacji okna błędu.
  3. `ErrorDialog.zbuduj` (`ErrorDialog.java:42`) rozpoznaje `instanceof LoggingState.Failure` i
     pokazuje dla niego inną treść, patrz punkt niżej.
- `ErrorDialog.zbuduj` rozpoznaje `instanceof LoggingState.Failure` i pokazuje dla niego inną treść
  („Zapis do niego może być niepełny albo się nie udać") niż dla zwykłego wyjątku („Pełny zapis
  zdarzenia znajduje się w pliku logu"), bo akurat przy tej awarii obietnica pełnego zapisu byłaby
  fałszywa: to właśnie zapis do pliku logu nie działa. `LoggingState` sam o tym rozróżnieniu nic nie
  wie, dostarcza tylko nośnik z komunikatem, decyzję „jak pokazać" podejmuje `ErrorDialog`.
