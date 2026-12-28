# `Diagnostics`: nagłówek diagnostyczny i granice sesji w logu

`src/main/java/hexatorn/mysmaug/logging/Diagnostics.java`

`Diagnostics` to bezstanowa klasa narzędziowa (`final`, prywatny konstruktor). Zapisuje w logu dwa wpisy, które obramowują całą sesję aplikacji: blok z opisem środowiska na początku (wersja aplikacji, Javy i JavaFX, system, komputer, katalog roboczy, ścieżka pliku logu) oraz linię zamykającą na końcu. Dzięki temu każdy zgłoszony plik logu niesie komplet informacji o środowisku i nie wymaga dopytywania, na czym aplikacja działała. Oba wpisy są wołane z [MySmaugApplication](../app/MySmaugApplication.md): nagłówek z `init()`, zakończenie ze `stop()`.

**Dokumenty powiązane:**

- [MySmaugApplication](../app/MySmaugApplication.md): główna klasa aplikacji JavaFX, jej punkt wejścia i cykl życia. **Relacja:** wywołuje obie metody `Diagnostics` (`init()` nagłówek, `stop()` zakończenie) i podaje im swój logger. **W dokumencie:** kiedy dokładnie `init()` i `stop()` wołają te metody i skąd pochodzi logger.
## Odpowiedzialność

- Zapisuje jeden wpis logu z całym blokiem diagnostycznym na starcie sesji, a nie osobny wpis na każde pole.
- Zapisuje jedną linię zamykającą na końcu sesji. Brak tej linii w pliku jest sam w sobie sygnałem, że sesja nigdy się nie zamknęła (awaria).
- Zbiera dane o środowisku bez startu toolkitu JavaFX, więc można je zapisać już w `init()`, na wątku `JavaFX-Launcher`.
- Nie ma własnego loggera: pisze loggerem przekazanym przez wołającego, żeby nazwa klasy w pliku logu wskazywała klasę, która naprawdę inicjuje zapis.

## Pola

| Element | Opis |
| --- | --- |
| `WERSJA_APLIKACJI` | `public`, `static`, `final`: stałą można odczytać z każdej klasy, na samej klasie, ma jedną wartość wspólną dla całej klasy i nie można jej zmienić po utworzeniu.<br><br>Stała tekstowa wpisana w kodzie (`"1.0-SNAPSHOT"`). Odczyt `Implementation-Version` z manifestu JAR-a nie jest zaimplementowany, dlatego wersja jest podana na sztywno. Publiczna, żeby test mógł sprawdzić, że nagłówek zawiera dokładnie tę wartość, bez dublowania literału. |
| `PLIK_LOGU` | `private`, `static`, `final`: stałą można odczytać tylko w kodzie tej samej klasy, ma jedną wartość wspólną dla całej klasy i nie można jej zmienić po utworzeniu.<br><br>Stała typu `Path` (`log/mysmaug.log`), ta sama ścieżka co w `logback.xml`. Nagłówek wypisuje ją w postaci bezwzględnej (`toAbsolutePath()`), więc zapis jest samosprawdzalny: czytelnik widzi, w którym katalogu leży plik, który właśnie czyta. |
| `SEPARATOR` | `private`, `static`, `final`: stałą można odczytać tylko w kodzie tej samej klasy, ma jedną wartość wspólną dla całej klasy i nie można jej zmienić po utworzeniu.<br><br>Linia 60 znaków `=` obramowująca całą sesję: jedna górna linia na starcie i jedna dolna na końcu, a nie para na każdy wpis. Obie metody publiczne używają tej samej stałej, więc ramka jest symetryczna. |
| `Diagnostics()` | `private`: konstruktor można wywołać tylko z kodu tej samej klasy, więc nikt spoza niej nie utworzy instancji.<br><br>Konstruktor prywatny. Blokuje tworzenie instancji, klasa to zestaw statycznych metod (utility class) i nie potrzebuje stanu. |

## Metody

| Metoda | Opis |
| --- | --- |
| `zalogujNaglowekStartowy(Logger loggerWolajacego)` | `public`, `static`: metodę można wywołać z każdej klasy, na samej klasie, bez tworzenia instancji.<br><br>Zapisuje jeden wpis poziomu `INFO` z blokiem diagnostycznym: górna ramka, tytuł „START SESJI MYSMAUG" i osiem pól opisujących środowisko. Metoda `void`. Wołana spoza klasy przez `MySmaugApplication.init()`. Krok po kroku w sekcji `Przepływ w zalogujNaglowekStartowy()` poniżej. |
| `zalogujZakonczenieSesji(Logger loggerWolajacego)` | `public`, `static`: metodę można wywołać z każdej klasy, na samej klasie, bez tworzenia instancji.<br><br>Zapisuje jeden wpis poziomu `INFO` zamykający ramkę otwartą przez `zalogujNaglowekStartowy`: tytuł „KONIEC SESJI MYSMAUG" i dolna linia `SEPARATOR`. Metoda `void`. Wołana spoza klasy przez `MySmaugApplication.stop()`. Opis w sekcji `Przepływ w zalogujZakonczenieSesji()` poniżej. |
| `wersjaJavaFx()` | `private`, `static`: metodę można wywołać tylko z kodu klasy `Diagnostics`, na samej klasie, bez instancji.<br>`result`: `String`. Surowy napis wersji JavaFX albo „nieznana", gdy deskryptor modułu nie podaje wersji. Używa go tylko `zalogujNaglowekStartowy(...)`.<br><br>Czyta wersję z deskryptora modułu `javafx.graphics` (`Application.class.getModule().getDescriptor().rawVersion()`), a nie z właściwości systemowej `javafx.runtime.version`. Ta właściwość jest `null`, dopóki toolkit JavaFX nie wystartuje, a nagłówek jest zapisywany wcześniej, w `init()`. Deskryptor niesie tę samą wersję bez żadnego startu toolkitu. |
| `nazwaKomputera()` | `private`, `static`: metodę można wywołać tylko z kodu klasy `Diagnostics`, na samej klasie, bez instancji.<br>`result`: `String`. Nazwa komputera ze zmiennej środowiskowej albo z DNS, a gdy żadne źródło jej nie poda, napis „nieznany". Używa go tylko `zalogujNaglowekStartowy(...)`.<br><br>Najpierw czyta zmienną środowiskową `COMPUTERNAME` (Windows). Jeśli jest ustawiona i niepusta, zwraca ją. W przeciwnym razie pyta DNS o nazwę lokalnego hosta. Nie rzuca wyjątku `UnknownHostException`: łapie go i zwraca „nieznany". |

Obie metody prywatne istnieją po to, żeby `zalogujNaglowekStartowy` zostało czytelną listą pól, a wiedza o tym, skąd brać wersję JavaFX i nazwę komputera (oraz dlaczego akurat stamtąd), leżała w jednym miejscu z komentarzem.

## Przepływ w `zalogujNaglowekStartowy()`

### Opis działania

Metoda przygotowuje wartości wszystkich pól bloku, a dopiero potem jednym wywołaniem `info(...)` zapisuje cały blok. Wartości pochodzą z kilku źródeł: wersje Javy i systemu oraz katalog roboczy z właściwości systemowych (`System.getProperty`), wersja JavaFX z deskryptora modułu `javafx.graphics` (przez `wersjaJavaFx()`), nazwa komputera z `nazwaKomputera()`, a ścieżka pliku logu ze stałej `PLIK_LOGU` zamienionej na postać bezwzględną.

Nazwa komputera ma dwa źródła. Jeśli zmienna środowiskowa `COMPUTERNAME` jest ustawiona i niepusta, metoda użyje jej. W przeciwnym razie pyta DNS o nazwę lokalnego hosta. Gdy DNS zgłosi `UnknownHostException`, metoda łapie wyjątek i podstawia „nieznany". Wersja JavaFX ma prosty wariant zapasowy: gdy deskryptor nie podaje wersji, wpisane zostaje „nieznana".

Na końcu jeden wpis `INFO` trafia do loggera przekazanego przez wołającego. Tekst zaczyna się od pustej linii, która odsuwa automatyczny prefiks Logbacka (znacznik czasu, poziom, logger) od górnej ramki. Jedyny wyjątek zgłaszany przy zbieraniu danych, `UnknownHostException`, jest łapany w `nazwaKomputera()`. Inne wyjątki (np. brak deskryptora modułu) opisuje sekcja `Obsługa błędów`.

### Diagram

```mermaid
sequenceDiagram
    participant Wol as Wolajacy (MySmaugApplication.init())
    participant D as Diagnostics
    participant Sys as System
    participant JFX as Modul javafx.graphics <br> (deskryptor modulu)
    participant DNS as InetAddress
    participant P as Path (PLIK_LOGU)
    participant Log as Logger (loggerWolajacego)

    Wol->>D: zalogujNaglowekStartowy(loggerWolajacego)
    activate D
    D->>Sys: odczytaj wersje Javy <br> (getProperty("java.version"))
    activate Sys
    Sys-->>D: wersja Javy
    deactivate Sys
    D->>JFX: odczytaj wersje JavaFX z deskryptora modulu <br> (wersjaJavaFx(): getDescriptor().rawVersion())
    activate JFX
    JFX-->>D: wersja JavaFX lub "nieznana" <br> (gdy deskryptor nie podaje wersji)
    deactivate JFX
    D->>Sys: odczytaj nazwe systemu <br> (getProperty("os.name"))
    activate Sys
    Sys-->>D: nazwa systemu
    deactivate Sys
    D->>Sys: odczytaj wersje systemu <br> (getProperty("os.version"))
    activate Sys
    Sys-->>D: wersja systemu
    deactivate Sys
    D->>Sys: odczytaj zmienna srodowiskowa z nazwa komputera <br> (nazwaKomputera(): getenv("COMPUTERNAME"))
    activate Sys
    Sys-->>D: wartosc zmiennej lub null
    deactivate Sys
    alt zmienna COMPUTERNAME ustawiona i niepusta
        Note right of D: nazwa komputera = wartosc zmiennej
    else zmienna COMPUTERNAME pusta lub nieustawiona
        D->>DNS: zapytaj DNS o nazwe lokalnego hosta <br> (getLocalHost().getHostName())
        activate DNS
        alt DNS zwrocil nazwe hosta
            DNS-->>D: nazwa hosta
        else DNS zglosil UnknownHostException
            DNS-->>D: wyjatek (laczony w "nieznany")
        end
        deactivate DNS
    end
    D->>Sys: odczytaj katalog roboczy <br> (getProperty("user.dir"))
    activate Sys
    Sys-->>D: katalog roboczy
    deactivate Sys
    D->>P: zamien sciezke wzgledna na bezwzgledna <br> (toAbsolutePath())
    activate P
    P-->>D: sciezka bezwzgledna pliku logu
    deactivate P
    D->>Log: zapisz jeden wpis INFO z calym blokiem diagnostycznym <br> (info(blok, wartosci pol))
    activate Log
    Log-->>D: powrot
    deactivate Log
    D-->>Wol: powrot
    deactivate D
```

**Dlaczego wersja JavaFX pochodzi z deskryptora modułu, a nie z właściwości systemowej.** `System.getProperty("javafx.runtime.version")` zwraca `null`, dopóki toolkit JavaFX nie wystartuje, a nagłówek jest zapisywany w `init()`, czyli wcześniej. Gdyby metoda czytała właściwość, nagłówek miałby w polu JavaFX pustą wartość dokładnie w chwili, gdy jest zapisywany. Deskryptor modułu niesie tę samą wersję bez żadnego startu toolkitu, więc nagłówek nie wymusza ani `Platform.startup`, ani `Application.launch`.

**Dlaczego nazwa komputera najpierw ze zmiennej środowiskowej.** `COMPUTERNAME` jest szybka i pewna. Fallback przez DNS potrafi trwać długo albo zgłosić `UnknownHostException`, a nagłówek jest zapisywany na ścieżce startu aplikacji. Gdyby DNS był pierwszym źródłem, wolna lub niedostępna sieć opóźniałaby start aplikacji w każdej sesji, mimo że na Windows nazwa jest dostępna od ręki w zmiennej środowiskowej. Błąd DNS nie może też przerwać `init()`, dlatego jest łapany i zamieniany na „nieznany".

**Dlaczego cały blok jest jednym wpisem logu.** Osiem pól w osobnych wpisach powtarzałoby przy każdej linii prefiks (znacznik czasu, poziom, logger), co dodawało szumu, a nie czytelności. Jeden wpis z wieloliniowym tekstem ma jeden prefiks i jedną ramkę. Wiodąca pusta linia w tekście odsuwa ten prefiks od górnej ramki. Bez niej ramka byłaby doklejona do prefiksu i blok wyglądałby krzywo.

**Dlaczego logger podaje wołający.** `Diagnostics` nie tworzy własnego loggera. Gdyby miał `LoggerFactory.getLogger(Diagnostics.class)`, każda linia nagłówka w pliku logu nosiłaby nazwę `Diagnostics`, a nie nazwę klasy, która rzeczywiście inicjuje zapis (`MySmaugApplication`). Nazwa loggera w pliku przestałaby wskazywać źródło zdarzenia.

## Przepływ w `zalogujZakonczenieSesji()`

### Opis działania

Metoda jest delegacją bez rozgałęzień: zapisuje jeden wpis `INFO` loggerem przekazanym przez wołającego. Treść składa się z wiodącej pustej linii, tytułu „KONIEC SESJI MYSMAUG", dolnej linii `SEPARATOR` i dodatkowej pustej linii, która oddziela tę sesję od następnej w tym samym pliku. Nie ma tu zbierania danych ani wyjątków do obsłużenia, więc diagram byłby powtórzeniem kodu.

**Dlaczego jedna dolna linia dla całej sesji.** To domknięcie ramki otwartej przez `zalogujNaglowekStartowy`, a nie osobna para linii na każdy wpis. Jeśli sesja kończy się awarią i `stop()` nigdy nie zostanie wywołane, w pliku brakuje dolnej linii. Taki brak jest widoczny od razu (ramka bez zamknięcia), podczas gdy brak samego wpisu „KONIEC" bez ramki ginąłby w tłumie linii.

**Dlaczego bez ręcznego znacznika czasu.** Prefiks Logbacka i tak niesie czas zamknięcia sesji. Dopisanie go w treści tylko by go dublowało. Wiodąca pusta linia, tak jak w nagłówku, odsuwa ten prefiks od treści.

**Dlaczego nagłówek i zakończenie nie są jednym wpisem.** `init()` i `stop()` dzieli czas życia całej sesji, więc dwa zapisy są natychmiastowe i niezależne. Scalenie ich w jeden wpis wymagałoby buforowania treści aż do zamknięcia, a to zgubiłoby ślad po sesjach, które nigdy się nie zamknęły: bez zakończenia nie byłoby też nagłówka.

## Klasy, z którymi `Diagnostics` się komunikuje

Klasa nie wywołuje żadnej innej klasy projektu (`hexatorn.*`). Korzysta wyłącznie z JDK i bibliotek (`System`, `InetAddress`, `Path`, `javafx.application.Application`, `org.slf4j.Logger`), pominiętych tu jako oczywiste z kontekstu. Jest za to **wywoływana** przez jedną klasę projektu.

### `MySmaugApplication` (`hexatorn.mysmaug.app.MySmaugApplication`)

**Skąd:** `Diagnostics` nie tworzy tej klasy ani jej nie przechowuje; to `MySmaugApplication` woła metody statyczne `Diagnostics` i podaje własny logger (`log`).

- `Diagnostics.zalogujNaglowekStartowy(log)`: z `init()`, po utworzeniu loggera i po teście zapisywalności katalogu logów.
- `Diagnostics.zalogujZakonczenieSesji(log)`: ze `stop()`, które JavaFX woła przy każdym wyjściu przez `Platform.exit()`.

## Obsługa błędów

- `zalogujNaglowekStartowy` i `zalogujZakonczenieSesji` nie deklarują `throws` i same nie rzucają wyjątku. Awaria zapisu do pliku nie wychodzi stąd: Logback raportuje ją przez własny `StatusManager`, a to, czy plik logu da się utworzyć, sprawdza wcześniej [LoggingState](LoggingState.md).
- `nazwaKomputera()` **świadomie połyka** `UnknownHostException` i zwraca „nieznany". To bezpieczne, bo nazwa komputera jest informacją pomocniczą w nagłówku: jej brak nie zmienia działania aplikacji, a wyjątek przerwałby `init()` i uniemożliwiłby start.
- `wersjaJavaFx()` zakłada, że `javafx.graphics` jest nazwanym modułem (aplikacja działa na ścieżce modułów i ma `module-info.java`). Gdyby klasa `Application` została załadowana z classpath, `getModule().getDescriptor()` zwróciłoby `null` i metoda rzuciłaby `NullPointerException`. Wariant „nieznana" obejmuje tylko deskryptor bez wersji, a nie brak deskryptora.
