<!-- IMPL-REVIEW-REPORT -->
# Implementation Review: F-02 Logowanie do pliku

- **Plan**: context/changes/file-logging/plan.md
- **Scope**: Phase 7 of 7
- **Date**: 2026-12-28
- **Verdict**: REJECTED
- **Findings**: 1 critical, 5 warnings, 2 observations

Kompilacja OK, testy 50/50. Znaleziska pochodzą z analizy kodu; żadnego nie odtworzono na żywej aplikacji.

## Verdicts

| Dimension | Verdict |
|-----------|---------|
| Plan Adherence | FAIL |
| Scope Discipline | PASS |
| Safety & Quality | FAIL |
| Architecture | PASS |
| Pattern Consistency | PASS |
| Success Criteria | PASS |

## Findings

### F1 — Rotacja logu najpewniej nie działa w aplikacji

- **Severity**: ❌ CRITICAL
- **Impact**: 🏃 LOW — quick decision; fix is obvious and narrowly scoped
- **Dimension**: Safety & Quality
- **Location**: src/main/java/hexatorn/mysmaug/app/MySmaugApplication.java:44, src/main/java/hexatorn/mysmaug/logging/ExceptionHandler.java:25
- **Detail**: Statyczne pole `HANDLER_WYJATKOW` ładuje `ExceptionHandler`, którego statyczny logger uruchamia Logbacka przed `init()`. Plik logu jest otwarty, gdy `LogRotation` woła `Files.move`; na Windows przeniesienie zawodzi, a `IOException` jest połykany. Błąd sprzed Fazy 7. Komentarze w `MySmaugApplication.java:35-37` i `62-68` opisują kolejność, której kod nie zapewnia.
- **Fix**: Pobierać logger w `ExceptionHandler` leniwie (w metodzie); zweryfikować startem z logiem powyżej 1 MB. Naprawiać razem z F2.
- **Decision**: FIXED — leniwy logger w `ExceptionHandler`. Błąd odtworzony na żywej aplikacji (log 2 MB bez archiwum), potem stały test integracyjny `StartupRotationIntegrationTest.startAplikacjiRotujeZaDuzyPlikLogu`: czerwony przed poprawką, zielony po niej (po przeniesieniu do osobnej klasy czerwień potwierdzona ponownie).

### F2 — Zła data w nazwie archiwum może zablokować start

- **Severity**: ⚠️ WARNING
- **Impact**: 🏃 LOW — quick decision; fix is obvious and narrowly scoped
- **Dimension**: Safety & Quality
- **Location**: src/main/java/hexatorn/mysmaug/logging/LogRotation.java:112
- **Detail**: `LocalDateTime.parse` rzuca wyjątek, którego `catch (IOException)` nie łapie (np. `mysmaug-99999999_999999.log`). Dziś ścieżkę zasłania F1; po naprawie F1 stanie się aktywna. Tak samo ucieknie `UncheckedIOException` z iteracji `Files.list`.
- **Fix**: Test, potem pomijanie nazw, których nie da się sparsować, i obsługa `RuntimeException` w `obrocJesliZaDuzy`.
- **Decision**: FIXED — wzorzec nazwy archiwum sprawdza zakresy pól daty i godziny, a `dopasujArchiwum` dodatkowo traktuje nazwę, której nie da się sparsować, jak plik obcy; TODO z `MySmaugApplication` usunięte. Test `LoggingTest.nazwaZNiemozliwaDataNiePrzerywaRotacjiIZostajeNietknieta`: czerwony przed poprawką, zielony po niej. Ogólnej obsługi `RuntimeException` świadomie nie dodano (ukryłaby błędy w kodzie); `UncheckedIOException` z `Files.list` nadal nie jest łapany.

### F3 — Zwykłe wyjątki sprzed zmontowania okna nie są buforowane

- **Severity**: ⚠️ WARNING
- **Impact**: 🔎 MEDIUM — real tradeoff; pause to reason through it
- **Dimension**: Plan Adherence
- **Location**: src/main/java/hexatorn/mysmaug/logging/ExceptionHandler.java:146-168
- **Detail**: Aneks Fazy 7 (2026-08-02) obiecuje bufor dla każdego wyjątku zgłoszonego przed rejestracją odbiornika; buforowana jest tylko awaria logowania. Klasa wyjątku trafia do zbioru tłumionych mimo braku dialogu.
- **Fix A ⭐ Recommended**: Buforować w `uncaughtException`, test-first.
  - Strength: Zgodne z planem i decyzją z aneksu.
  - Tradeoff: Mała zmiana i 1-2 testy.
  - Confidence: MEDIUM — przy wyjątku w samym `start()` okno i tak nie powstanie.
  - Blind spot: Nie odtworzono na żywej aplikacji.
- **Fix B**: Zawęzić zapis w planie do stanu kodu.
  - Strength: Tańsze.
  - Tradeoff: Luka zostaje.
  - Confidence: HIGH — zmiana tylko w dokumencie.
  - Blind spot: None significant.
- **Decision**: FIXED — Fix B (aneks w planie z 2026-12-29) oraz naprawa tłumienia: klasa wyjątku trafia do tłumionych dopiero, gdy jest komu pokazać dialog. Test `ExceptionHandlerTest.wyjatekPrzedRejestracjaOdbiornikaNieTlumiDialoguDlaTejKlasy`: czerwony przed poprawką, zielony po niej.

### F4 — Test UI otwiera dialog i go nie zamyka

- **Severity**: ⚠️ WARNING
- **Impact**: 🔎 MEDIUM — real tradeoff; pause to reason through it
- **Dimension**: Safety & Quality
- **Location**: src/test/units/hexatorn/mysmaug/controller/MainWindowTest.java:198-223
- **Detail**: Zbuforowana awaria powoduje pokazanie modalnego `Alert`a, którego test nie sprawdza ani nie zamyka; może przeszkadzać kolejnym testom. Plan zostawiał pokazanie okna do weryfikacji manualnej właśnie z tego powodu.
- **Fix**: Znaleźć dialog, sprawdzić go i zamknąć.
- **Decision**: FIXED — test sprawdza i zamyka dialog, a strażnik `MainWindowTest.zadenDialogNieZostajeOtwarty` (`@AfterEach`) pilnuje pozostałych testów. Strażnik był czerwony przed poprawką testu, zielony po niej.

### F5 — Testy granic sesji dotykają prawdziwego log/ i mogą przejść, niczego nie sprawdzając

- **Severity**: ⚠️ WARNING
- **Impact**: 🔎 MEDIUM — real tradeoff; pause to reason through it
- **Dimension**: Safety & Quality
- **Location**: src/test/units/hexatorn/mysmaug/app/MySmaugApplicationTest.java:44-66
- **Detail**: `init()` działa na realnym `log/` (może zrotować log dewelopera i usunąć stare archiwa). Asercje szukają stałych napisów w pliku dopisywanym między przebiegami. Domyślny handler JVM nie jest przywracany.
- **Fix**: Umożliwić podmianę katalogu logów w teście; asercje tylko na treści dopisanej w trakcie testu; przywracać domyślny handler.
- **Decision**: FIXED — inaczej niż w propozycji: zamiast podmienialnego katalogu test `SessionBoundaryIntegrationTest` uruchamia aplikację w osobnym procesie z katalogiem tymczasowym jako roboczym, bez zmian w kodzie produkcyjnym. Zastąpił `MySmaugApplicationTest`. Przy usuniętym logowaniu końca sesji stary test był zielony, nowy czerwony.

### F6 — Test zapisywalności: fałszywy alarm i niewykryty pełny dysk

- **Severity**: ⚠️ WARNING
- **Impact**: 🏃 LOW — quick decision; fix is obvious and narrowly scoped
- **Dimension**: Safety & Quality
- **Location**: src/main/java/hexatorn/mysmaug/logging/LoggingState.java:51-53
- **Detail**: Nieudane `Files.delete` pliku próbnego daje fałszywy alarm i zostawia plik. Pusty zapis prawdopodobnie nie wykryje pełnego dysku, choć komentarz (linia 67) to sugeruje.
- **Fix**: Zapisywać kilka bajtów; usuwanie wydzielić tak, żeby porażka nie zmieniała wyniku.
- **Decision**: FIXED — porażka usuwania nie zmienia wyniku, a pozostałe pliki próbne usuwa następne uruchomienie (oba testy w `LoggingTest` były czerwone przed poprawką). Plik próbny ma 8 KB zamiast kilku bajtów, bo bardzo małe pliki NTFS mieści bez przydziału miejsca. Wykrycie pełnego dysku nie ma testu i nie było sprawdzone na żywo.

### F7 — Plan i komentarze rozjechały się z kodem

- **Severity**: 👁 OBSERVATION
- **Impact**: 🏃 LOW — quick decision; fix is obvious and narrowly scoped
- **Dimension**: Plan Adherence
- **Location**: context/changes/file-logging/plan.md, src/main/java/hexatorn/mysmaug/logging/ExceptionHandler.java:130-136, src/test/units/hexatorn/mysmaug/logging/LoggingTest.java
- **Detail**: Plan mówi o komunikacie „Prawdopodobnie brak praw…”, kod pokazuje „Błąd zapisu do logu…”. Nieaktualne nazwy metod w aneksie (`zbadajZapisywalnosc`, `wynikSondy`). „Sonda” została w `LoggingTest`. Javadoc wymienia testy, które nie używają wspólnej instancji. Wiersze Progress 3.3-3.6 nie mówią o przeniesieniu testów rotacji. Dowody 7.5 i 7.6 są słabsze niż deklarowane.
- **Fix**: Uzupełnić plan aneksem i dopiskami w Progress, poprawić Javadoc i dokończyć rename.
- **Decision**: FIXED — zmiana nazwy „sonda” na „test zapisywalności” w `LoggingTest` i `plan.md`, poprawiony opis komunikatu błędu zapisu i nazwy metod, Javadoc `zresetujDlaTestu`, dopisek o miejscu testów rotacji plików logu i mocniejsze dowody 7.5 i 7.6 (po F4). Raporty z review zostają w pierwotnym brzmieniu.

### F8 — Dialog błędu nie ma właściciela okna

- **Severity**: 👁 OBSERVATION
- **Impact**: 🏃 LOW — quick decision; fix is obvious and narrowly scoped
- **Dimension**: Safety & Quality
- **Location**: src/main/java/hexatorn/mysmaug/logging/ErrorDialog.java:29
- **Detail**: Brak `initOwner`; modalny dialog może schować się za głównym oknem bez ramki.
- **Fix**: `initOwner`, gdy scena ma już okno.
- **Decision**: DISMISSED — sprawdzone na żywej aplikacji (plik logu tylko do odczytu): dialog błędu zostaje zawsze na wierzchu, a główne okno jest zablokowane do czasu jego zamknięcia, bo dialog jest modalny. Kod bez zmian.
