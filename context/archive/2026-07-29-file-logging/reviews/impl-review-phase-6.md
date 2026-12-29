<!-- IMPL-REVIEW-REPORT -->
# Implementation Review: F-02: Logowanie do pliku

- **Plan**: context/changes/file-logging/plan.md
- **Scope**: Phase 6 of 7 (Dialog ze stacktrace'em i tłumienie)
- **Date**: 2026-08-08
- **Verdict**: NEEDS ATTENTION
- **Findings**: 0 critical, 1 warning, 2 observations

## Verdicts

| Dimension | Verdict |
|-----------|---------|
| Plan Adherence | WARNING |
| Scope Discipline | PASS |
| Safety & Quality | PASS |
| Architecture | WARNING |
| Pattern Consistency | PASS |
| Success Criteria | PASS |

## Findings

### F1 — Kontraktowy wymóg testu wątkowości tłumienia (3e) nigdy nie trafił do `## Progress` ani do kodu testów

- **Severity**: ⚠️ WARNING
- **Impact**: 🔎 MEDIUM — real tradeoff; pause to reason through it
- **Dimension**: Plan Adherence
- **Location**: `src/test/java/hexatorn/mysmaug/logging/ExceptionHandlerTest.java`

- **Detail**: Kontrakt punktu 3 Fazy 6 („Test dialogu i tłumienia") wymienia pięć własności do dowiedzenia, w tym (e) „dostęp do zbioru musi być bezpieczny przy wywołaniach z wielu wątków". Trzy testy `ExceptionHandlerTest` (`pierwszyWyjatekDanejKlasyWywolujeOdbiornikBledu`, `powtorkaTejSamejKlasyNieWywolujeOdbiornikaBleduAleTrafiaDoLoga`, `wyjatekInnejKlasyWywolujeOdbiornikBleduPonownie`) dowodzą (a)-(d) jeden do jednego z checkboxami 6.3-6.6, ale żaden nie ćwiczy zbioru `pokazaneKlasy` pod współbieżnym dostępem — wszystkie trzy są sekwencyjne, jednowątkowe. `## Progress` samo enumeruje tylko 6.3-6.7 (cztery własności), więc wymóg (e) po cichu zniknął z checklisty, mimo że wciąż stoi w treści kontraktu punktu 3.

  Właściwość faktycznie zachodzi w kodzie — `pokazaneKlasy` to `ConcurrentHashMap.newKeySet()` (`ExceptionHandler.java:33`), a sprawdzenie-i-dodanie (`pokazaneKlasy.add(...)`, linia 55) jest atomowe — potwierdzone niezależnie przez oba sub-agenty tego przeglądu przez inspekcję kodu. Nie jest to jednak **dowiedzione testem**, a projekt ma silnie utrwaloną konwencję odwrotną: `lessons.md:54-59` („Test nie jest gotowy, dopóki nie zobaczysz go czerwonego") explicite traktuje inspekcję kodu jako niewystarczającą.

- **Fix A ⭐ Recommended**: Dopisać lekki test współbieżności w `ExceptionHandlerTest` — N wątków wywołuje `uncaughtException` tym samym typem wyjątku równolegle, asercja: odbiornik wywołany dokładnie raz, log ma N wpisów.
  - Strength: Domyka kontrakt punktu 3(e) i jest zgodny z ugruntowaną w tym projekcie zasadą „dowód testem, nie przeglądem kodu" (`lessons.md:54-59`).
  - Tradeoff: Testy współbieżności bywają odrobinę wolniejsze/kruchsze niż zwykłe jednostkowe; dodatkowa powierzchnia do utrzymania.
  - Confidence: HIGH — własność (`ConcurrentHashMap.newKeySet()` + atomowe `add`) jest dobrze zdefiniowana i łatwo testowalna.
  - Blind spot: Brak istotnego.
  - Fix B: Zaakceptować jako udokumentowane ryzyko — dopisać w `## Progress` przy 6.x jawną notkę, że (e) jest dowiedzione wyłącznie inspekcją kodu (`ConcurrentHashMap.newKeySet()` + atomowe `add`), nie testem, i pozostanie bez automatycznego pokrycia.
  - Strength: Tanie — jedna linijka w dokumencie, brak nowego testu do utrzymania.
  - Tradeoff: Łamie spójną w tym projekcie konwencję „test nie jest gotowy, dopóki nie zobaczysz go czerwonego" — zostawia realny, choć wąski, precedens.
  - Confidence: MEDIUM — własność jest bardzo prawdopodobnie poprawna z racji struktury kodu, ale własne zasady projektu traktują „dowiedzione inspekcją" jako niewystarczające gdzie indziej.
  - Blind spot: Brak istotnego.
- **Decision**: PARKED — zaparkowane jako forward-note w `plan.md` § Forward notes (2026-08-08). Zweryfikowano `grep`-em, że `src/main` nie ma dziś żadnego wątku w tle (brak `new Thread`/`ExecutorService`/`CompletableFuture`), więc wymóg (e) jest zabezpieczeniem na przyszłość, nie odpowiedzią na istniejący scenariusz. Test współbieżności do dopisania, gdy aplikacja realnie zacznie spawnować wątki robocze (kandydat: F-03).

### F2 — Statyczny singleton `HANDLER_WYJATKOW` nadpisuje odbiorniki przy każdym `createMainWindowScene()` (dawniej: `createShellScene()`) — pułapka izolacji testów, istotna przed Fazą 7

- **Severity**: ⚠️ WARNING
- **Impact**: 🔎 MEDIUM — real tradeoff; pause to reason through it
- **Dimension**: Architecture
- **Location**: `src/main/java/hexatorn/mysmaug/app/MySmaugApplication.java:64-67`

- **Detail**: `HANDLER_WYJATKOW` (linia 43) to jeden, dzielony `static` instancja `ExceptionHandler`. Każde wywołanie `createMainWindowScene()` (dawniej: `createShellScene()`) nadpisuje jego pola `odbiornikKomunikatow` i `odbiornikBledu`, więc tylko najświeżej zbudowana scena dostaje komunikaty/dialogi. W produkcji `start()` woła to raz — nieszkodliwe. W `MainWindowTest` (dawniej: `ShellTest`; TestFX `@Start`) `createMainWindowScene()` woła się raz per `@Test`, więc każdy test po cichu przepina dzielony handler na swoją scenę; dzisiejsze testy Fazy 6 tego nie ujawniają, bo wołają `ErrorDialog.zbuduj` wprost, z pominięciem `HANDLER_WYJATKOW`.

  To realne ryzyko dla **Fazy 7**: jej kontrakt (aneks 2026-08-02) mówi wprost, że bufor komunikatów sprzed rejestracji ma iść przez ten sam `ExceptionHandler`/kanał co Faza 5-6 — czyli przyszłe testy `StanLogowaniaTest` najpewniej zaczną wołać realną ścieżkę przez `HANDLER_WYJATKOW`. Bez izolacji stan `pokazaneKlasy` (tłumienie) i zarejestrowany odbiornik mogą przeciekać między testami — test mógłby dostać stłumiony dialog, bo poprzedni test tej samej klasy wyjątku już go „skonsumował", albo dialog trafiłby na scenę z poprzedniego testu.

- **Fix**: Przed startem Fazy 7, gdy testy zaczną wołać `HANDLER_WYJATKOW` (nie tylko `ErrorDialog.zbuduj`), dodać pakietowo-prywatny hak resetu stanu (`pokazaneKlasy.clear()` + odbiorniki na `null`) wołany w `@BeforeEach`/`@AfterEach` `MainWindowTest` (dawniej: `ShellTest`)/`StanLogowaniaTest`, albo świadomie odnotować w planie Fazy 7, że dzielony stan jest zamierzony i testy mają go uwzględniać w asercjach.
- **Decision**: FIXED (w planie) — dopisane do `plan.md` jako nowy punkt „0. Izolacja testowa handlera (krok wstępny, przed punktem 1)" Fazy 7, wykonywany przed punktem 1 tej fazy. Realizacja kodu nastąpi przy implementacji Fazy 7, nie w tej turze.

### F3 — Aneks Fazy 6 (Refinement B) opisuje selektor CSS, który przy realnym mechanizmie nigdy by nie zadziałał; kod jest poprawny, tekst planu — nie

- **Severity**: 👁️ OBSERVATION
- **Impact**: 🏃 LOW — quick decision; fix is obvious and narrowly scoped
- **Dimension**: Plan Adherence
- **Location**: `src/main/resources/hexatorn/mysmaug/styles.css:297-303`

- **Detail**: Aneks Fazy 6 („drugie doprecyzowanie") opisuje regułę słownie jako `.theme-fioletowy .dialog-pane:header > .header-panel` — selektor potomka (spacja między klasami), sugerujący, że `.theme-fioletowy` siedzi na jakimś przodku `.dialog-pane`. Faktyczny, działający kod używa selektora złożonego (bez spacji): `.dialog-pane.theme-fioletowy:header > .header-panel` (linie 297-299). To jedyna forma, która mogła zadziałać: `ErrorDialog.zbuduj` dokleja klasę `theme-` wprost na `styleClass` tego samego węzła `DialogPane` (linie 48-50 `ErrorDialog.java`), nie na jakimś przodku — `DialogPane` jest korzeniem własnej sceny `Alert`a, więc przodek niosący `.theme-fioletowy` osobno od `.dialog-pane` po prostu nie istnieje w tej architekturze. Kod jest poprawny i spójny z mechanizmem, który sam aneks opisuje gdzie indziej (Refinement A: „theme classes live directly on DialogPane"); rozjeżdża się wyłącznie dosłowna składnia selektora zacytowana w prozie aneksu.

- **Fix**: W aneksie Fazy 6 („drugie doprecyzowanie") poprawić zacytowany selektor z `.theme-fioletowy .dialog-pane:header > .header-panel` na faktyczny `.dialog-pane.theme-fioletowy:header > .header-panel`, żeby przyszły czytelnik nie oczekiwał reguły potomka, która nigdy by nie zadziałała przy tym mechanizmie.
- **Decision**: FIXED — `plan.md`, aneks Fazy 6 „drugie doprecyzowanie": selektor poprawiony na faktyczny `.dialog-pane.theme-fioletowy:header > .header-panel`, wraz z poprawką numeru linii (`styles.css:288-296` → `297-303`) i odnośnikiem do tego znaleziska.