<!-- IMPL-REVIEW-REPORT -->
# Implementation Review: F-02 Logowanie do pliku (druga tura)

- **Plan**: context/changes/file-logging/plan.md
- **Scope**: Phase 7 of 7 — implementacja (6a044ea) i poprawki po pierwszej turze (do a6c1e57)
- **Date**: 2026-12-29
- **Verdict**: NEEDS ATTENTION
- **Findings**: 0 critical, 5 warnings, 4 observations

`./mvnw.cmd test`: 55/55, BUILD SUCCESS (bez `clean`, Maven nie kompilował klas ponownie). W kodzie produkcyjnym nie znaleziono błędów. Poprawki F1-F6 są w kodzie, F7 jest prawie pełne, F8 pozostaje odrzucone. Kryteriów manualnych i czerwieni testów w tej turze nie powtarzano.

## Verdicts

| Dimension | Verdict |
|-----------|---------|
| Plan Adherence | WARNING |
| Scope Discipline | PASS |
| Safety & Quality | WARNING |
| Architecture | PASS |
| Pattern Consistency | PASS |
| Success Criteria | PASS |

## Findings

### F1 — Testy treści logu przechodzą na wpisach z dawnych przebiegów

- **Severity**: ⚠️ WARNING
- **Impact**: 🔎 MEDIUM — real tradeoff; pause to reason through it
- **Dimension**: Safety & Quality
- **Location**: src/test/units/hexatorn/mysmaug/logging/DiagnosticsTest.java:32-92, LoggingTest.java:109-112
- **Detail**: `target/test-logs/mysmaug-test.log` ma `append=true`, a asercje szukają stałych napisów w całym pliku. Bez `mvn clean` testy nagłówka i końca sesji zostaną zielone po usunięciu wpisu z kodu. Asercję o polskich znakach w `LoggingTest` może spełnić stary wpis. To ta sama wada, którą pierwsza tura (F5) opisała dla testów granic sesji; kod pochodzi sprzed Fazy 7. Potwierdzone z kodu, nie odtworzone uruchomieniem.
- **Fix**: Sprawdzać tylko treść dopisaną w trakcie testu (zapamiętany rozmiar pliku przed wywołaniem), potem zobaczyć testy czerwone.
- **Decision**: FIXED — `LogTestSupportTools.trescDopisanaPrzez`, użyte w `DiagnosticsTest` i `LoggingTest`. Dowód: po tymczasowym usunięciu wpisu o końcu sesji stare testy były zielone (16/16), nowe czerwone na `koniecSesjiMaOsobnyZnacznik`; po przywróceniu kodu `DiagnosticsTest` i `LoggingTest` zielone.

### F2 — doc/logging/ExceptionHandler.md opisuje zachowanie odwrotne do kodu

- **Severity**: ⚠️ WARNING
- **Impact**: 🏃 LOW — quick decision; fix is obvious and narrowly scoped
- **Dimension**: Plan Adherence
- **Location**: doc/logging/ExceptionHandler.md:27, 198, 224-236, 275
- **Detail**: Dokument mówi, że klasa wyjątku trafia do tłumionych przed sprawdzeniem odbiornika dialogu, więc wyjątek sprzed rejestracji wycisza późniejsze dialogi. Kod (`ExceptionHandler.java:173`) najpierw sprawdza odbiornik (poprawka F3). Wiersz 27 opisuje pole `log`, a w kodzie jest metoda `log()` (poprawka F1), której powód nie jest opisany. Dokument powstał (89aea0a) przed poprawkami.
- **Fix**: Zaktualizować opis, diagram (najpierw `/hex-diagram`), obsługę błędów i opis `log()`.
- **Decision**: FIXED — opis, diagram, obsługa błędów i `log()` w `doc/logging/ExceptionHandler.md` zgodne z kodem.

### F3 — LoggingState.md i LogRotation.md opisują stan sprzed poprawek F2 i F6

- **Severity**: ⚠️ WARNING
- **Impact**: 🏃 LOW — quick decision; fix is obvious and narrowly scoped
- **Dimension**: Plan Adherence
- **Location**: doc/logging/LoggingState.md:28, 52, 72, 86; doc/logging/LogRotation.md:36, 37, 49, 122
- **Detail**: LoggingState: „pusty plik próbny” zamiast 8 KB, „brak pól statycznych” mimo `ROZMIAR_PROBY_W_BAJTACH`, porażka usuwania jako awaria zapisu; brakuje `UsuwaniePliku`, `usunPlikProbny`, `usunPozostalePlikiProbne`. LogRotation: stary wzorzec `\d{8}_\d{6}`, brak `DateTimeParseException`; zdanie „awaria rotacji nigdy nie zatrzymuje startu” pomija nieprzechwytywany `UncheckedIOException` z `Files.list`.
- **Fix**: Dopasować oba dokumenty do kodu.
- **Decision**: FIXED — `LoggingState.md` i `LogRotation.md` zaktualizowane, diagram testu zapisywalności narysowany od nowa według kodu.

### F4 — Diagramy w MySmaugApplication.md: zły wołający ErrorDialog.pokaz

- **Severity**: ⚠️ WARNING
- **Impact**: 🏃 LOW — quick decision; fix is obvious and narrowly scoped
- **Dimension**: Plan Adherence
- **Location**: doc/app/MySmaugApplication.md:426, 456
- **Detail**: Strzałka `EH->>ED: pokaz(...)`. `ExceptionHandler` woła tylko `accept(...)`; `ErrorDialog.pokaz` woła lambda z `MySmaugApplication.java:156`, przez `Platform.runLater`. `ErrorDialog.md:11` mówi wprost, że te klasy się nie wołają.
- **Fix**: Poprawić oba diagramy po `/hex-diagram`.
- **Decision**: FIXED — oba diagramy pokazują lambdę i `Platform.runLater` jako wołających `ErrorDialog.pokaz`.

### F5 — Plan nie odnotowuje poprawek po pierwszej turze

- **Severity**: ⚠️ WARNING
- **Impact**: 🏃 LOW — quick decision; fix is obvious and narrowly scoped
- **Dimension**: Plan Adherence
- **Location**: context/changes/file-logging/plan.md (aneksy Fazy 7)
- **Detail**: Aneksy z 2026-12-29 obejmują tylko bufor i dialog w teście. Brak: zakazu tworzenia loggera przed rotacją (F1), sprawdzania zakresów daty (F2), pliku próbnego 8 KB i sprzątania (F6), podziału testów na `units/` i `integration/` oraz testów w osobnym procesie. Lekcja z `lessons.md` wymaga aneksu przed zamknięciem zmiany.
- **Fix**: Jeden zbiorczy aneks w Fazie 7.
- **Decision**: FIXED — aneks w `plan.md` „zmiany w kodzie i testach po przeglądzie implementacji”.

### F6 — Poprawka F7 z pierwszej tury jest niepełna

- **Severity**: 👁 OBSERVATION
- **Impact**: 🏃 LOW — quick decision; fix is obvious and narrowly scoped
- **Dimension**: Plan Adherence
- **Location**: doc/logging/ExceptionHandler.md:41, plan.md:1184-1187, 1652-1653, 1725-1726
- **Detail**: Dokument i aneks nadal mówią, że `LoggingTest` i `ExceptionHandlerTest` sięgają do wspólnej instancji (robi to tylko `MainWindowTest`). Dopisek o testach rotacji leży pod wierszami 3.3-3.6, nie w nich. Wiersze 7.5 i 7.6 mają SHA 6a044ea, a opisane asercje dialogu dodał 58c7e9d.
- **Fix**: Poprawić zdania i dopisać SHA w wierszach.
- **Decision**: FIXED — w `plan.md` zdanie o wspólnej instancji, dopiski w wierszach 3.3-3.6 i SHA w 7.5 i 7.6; poprawione też zdanie o testach w `doc/logging/ExceptionHandler.md`.

### F7 — Błąd odczytu wyjścia procesu potomnego może przykryć wynik testu

- **Severity**: 👁 OBSERVATION
- **Impact**: 🏃 LOW — quick decision; fix is obvious and narrowly scoped
- **Dimension**: Safety & Quality
- **Location**: src/test/integration/hexatorn/mysmaug/integration/ProcessTestSupportTools.java:65-68
- **Detail**: Wyjście jest czytane przed asercją także przy kodzie 0. Bajty niezgodne z domyślnym kodowaniem (np. komunikat JVM w cp1250) dałyby `MalformedInputException` zamiast wyniku. Wczesny odczyt potwierdzony z kodu; pojawienie się takich bajtów to hipoteza.
- **Fix**: `new String(Files.readAllBytes(wyjscie), Charset.defaultCharset())`.
- **Decision**: FIXED — jak w propozycji. Bez nowego testu (decyzja użytkownika); istniejące testy integracyjne zielone (3/3).

### F8 — Test rotacji przy starcie omija Launcher

- **Severity**: 👁 OBSERVATION
- **Impact**: 🏃 LOW — quick decision; fix is obvious and narrowly scoped
- **Dimension**: Safety & Quality
- **Location**: src/test/integration/hexatorn/mysmaug/integration/StartupRotationIntegrationTest.java:62-65
- **Detail**: Test woła tylko `new MySmaugApplication().init()`. Statyczny logger dodany w `Launcher` zepsułby rotację, a test zostałby zielony. Dziś błędu nie ma.
- **Fix**: Komentarz w `Launcher` z zakazem statycznego loggera.
- **Decision**: FIXED — Javadoc w `Launcher`. Uwaga: `javafx:run` uruchamia `MySmaugApplication` bezpośrednio (`pom.xml:192`), więc ryzyko dotyczy startu przez `Launcher`.

### F9 — Nieaktualne numery linii w doc/

- **Severity**: 👁 OBSERVATION
- **Impact**: 🏃 LOW — quick decision; fix is obvious and narrowly scoped
- **Dimension**: Plan Adherence
- **Location**: doc/app/MySmaugApplication.md:384, doc/logging/LoggingState.md:142-149
- **Detail**: Odwołania `plik.java:NN` nie wskazują już właściwych miejsc (np. `MySmaugApplication.java:144`, a wywołanie `zglosAwarieLogowania` jest w linii 85).
- **Fix**: Usunąć numery linii i zostawić nazwy metod.
- **Decision**: FIXED — numery linii usunięte.
