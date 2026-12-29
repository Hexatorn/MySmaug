<!-- IMPL-REVIEW-REPORT -->
# Implementation Review: F-02 Logowanie do pliku (trzecia tura)

- **Plan**: context/changes/file-logging/plan.md
- **Scope**: Phase 7 of 7 — implementacja (6a044ea), poprawki po pierwszej turze (do a6c1e57) i po drugiej (do 0ae610e)
- **Date**: 2026-12-29
- **Verdict**: NEEDS ATTENTION
- **Findings**: 0 critical, 2 warnings, 2 observations

`./mvnw.cmd test`: 55/55, BUILD SUCCESS (bez `clean`, Maven nie kompilował klas ponownie). Nie znaleziono rozjazdu kodu produkcyjnego z planem Fazy 7. Kryteriów manualnych i czerwieni testów nie powtarzano.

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

### F1 — Wyjątki z przycisków FXML trafiają do handlera opakowane

- **Severity**: ⚠️ WARNING
- **Impact**: 🔎 MEDIUM — real tradeoff; pause to reason through it
- **Dimension**: Safety & Quality
- **Location**: src/main/java/hexatorn/mysmaug/logging/ExceptionHandler.java:154-176
- **Detail**: `FXMLLoader` (javafx-fxml 25.0.3) opakowuje wyjątek z metody `onAction="#..."` w `RuntimeException(InvocationTargetException(przyczyna))`, a handler go nie rozpakowuje. Pasek statusu pokazuje wtedy `Błąd: RuntimeException`, nagłówek dialogu nazwę `java.lang.reflect.InvocationTargetException`, a klucz tłumienia jest jeden dla wszystkich błędów z przycisków: po pierwszym dialogu kolejne, inne błędy nie pokażą dialogu. Log zachowuje pełny łańcuch `Caused by`. Zachowanie pochodzi sprzed Fazy 7. Opakowanie sprawdzone w bajtkodzie JavaFX; nie odtworzone w działającej aplikacji.
- **Fix**: Test z opakowanym wyjątkiem (dwie różne przyczyny dają dwa dialogi), potem rozpakowanie dokładnie `RuntimeException` → `InvocationTargetException` → przyczyna przed paskiem statusu, kluczem tłumienia i dialogiem. Log dostaje oryginał.
  - Strength: Jedno miejsce, obejmuje wszystkie przyciski, także przyszłe.
  - Tradeoff: Handler musi znać sposób opakowywania przez FXMLLoader.
  - Confidence: MEDIUM — przed poprawką trzeba potwierdzić opakowanie testem.
  - Blind spot: Nie sprawdzono na żywej aplikacji.
- **Decision**: FIXED — `ExceptionHandler.rozpakuj` zdejmuje dokładnie ten układ opakowań. Test `ExceptionHandlerTest.wyjatkiZPrzyciskowFxmlSaRozpakowaneITlumioneWedlugPrawdziwejKlasy`: czerwony przed poprawką (pasek statusu pokazał klasę opakowania), zielony po niej (10/10 w klasie). Sprawdzone też na żywej aplikacji (dwa przyciski z tymczasowym `throw`): log potwierdził opakowanie `RuntimeException(InvocationTargetException)`, pasek statusu i dialogi pokazały prawdziwe klasy i komunikaty, a dwa różne błędy dały dwa dialogi. Brak ponownego dialogu dla powtórzonego błędu wynika pośrednio z logu (kliknięcia co ok. 0,2 s, niemożliwe przy modalnym dialogu).

### F2 — ExceptionHandlerTest nadal czyta cały dopisywany plik logu

- **Severity**: ⚠️ WARNING
- **Impact**: 🏃 LOW — quick decision; fix is obvious and narrowly scoped
- **Dimension**: Safety & Quality
- **Location**: src/test/units/hexatorn/mysmaug/logging/ExceptionHandlerTest.java:38, 59, 104
- **Detail**: Poprawka F1 z drugiej tury objęła tylko `DiagnosticsTest` i `LoggingTest`, a aneks w `plan.md:1382-1383` mówi o testach treści logu ogólnie. Asercje na `\tat ` i nazwach klas mogą spełnić wpisy z dawnych przebiegów. Ryzyko ogranicza unikalny komunikat przyczyny. Potwierdzone z kodu, czerwieni nie inscenizowano.
- **Fix**: Użyć `LogTestSupportTools.trescDopisanaPrzez` w trzech testach.
- **Decision**: FIXED — w dwóch testach, nie w trzech: `powtorkaTejSamejKlasyNieWywolujeOdbiornikaBleduAleTrafiaDoLoga` sprawdza tylko unikalne komunikaty i został bez zmian. Czerwień zainscenizowana usunięciem z wpisu nazwy klasy i wyjątku: stary `handlerZapisujeNazweWatkuKomunikatIKlaseWyjatku` był zielony, po zmianie oba testy czerwone, po przywróceniu kodu 10/10.

### F3 — Trzy nieprawdziwe zdania w doc/

- **Severity**: 👁 OBSERVATION
- **Impact**: 🏃 LOW — quick decision; fix is obvious and narrowly scoped
- **Dimension**: Plan Adherence
- **Location**: doc/app/MySmaugApplication.md:29, 371; doc/controller/MainController.md:160
- **Detail**: Wiersz 371: rotacja „nigdy nie rzuca wyjątku”, a `UncheckedIOException` z `Files.list` nie jest łapany. Wiersz 29: `javafx:run` używane „w testach tego repo”, a żaden test tak nie startuje. `MainController.md:160`: „wątek zakończony wyjątkiem” także przy zdarzeniu na wątku FX, a wątek FX działa dalej (`ExceptionHandler.md:48`).
- **Fix**: Poprawić trzy zdania; przy `MainController.md` sprawdzić też diagram (najpierw `/hex-diagram`).
- **Decision**: FIXED — trzy zdania i strzałka w diagramie `MainController.md` zgodne z kodem.

### F4 — Plan nie odnotowuje zmian w MainController z 6a044ea

- **Severity**: 👁 OBSERVATION
- **Impact**: 🏃 LOW — quick decision; fix is obvious and narrowly scoped
- **Dimension**: Plan Adherence
- **Location**: context/changes/file-logging/plan.md (aneksy Fazy 7)
- **Detail**: Commit zmienił nazwy `ACTIVE_CLASS` → `CSS_CLASS_ACTIVE` i `STATUS_ERROR_CLASS` → `CSS_CLASS_STATUS_ERROR` oraz kolejność metod. Commit o nazwach mówi, plan nie. Zmiany zachowania w diffie nie stwierdzono.
- **Fix**: Jedno zdanie w aneksie albo pominąć.
- **Decision**: FIXED — dopisane w aneksie Fazy 7 w `plan.md`.
