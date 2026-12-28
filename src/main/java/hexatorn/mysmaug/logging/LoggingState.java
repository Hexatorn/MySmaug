package hexatorn.mysmaug.logging;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AccessDeniedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/**
 * Test zapisywalności katalogu logów — wykrywa niemożliwość zapisu
 * <b>niezależnie od Logbacka</b>, który przy nieudanym utworzeniu pliku nie rzuca,
 * tylko milczy funkcjonalnie (raportuje przez własny {@code StatusManager}). Wynik
 * jest danymi, nie wyjątkiem — test nie może przerwać startu aplikacji.
 */
public final class LoggingState {

    private LoggingState() {
        // celowo puste — klasa narzędziowa (same metody static), prywatny konstruktor
        // blokuje tworzenie instancji (bez niego Java dodałaby publiczny domyślny)
    }

    /** Wynik testu: albo katalog jest zapisywalny, albo nie — {@code przyczyna} do pokazania użytkownikowi. */
    public record Result(boolean zapisywalny, String przyczyna) {
    }

    /**
     * Nośnik awarii logowania dla wspólnego kanału {@code ExceptionHandler} → {@link ErrorDialog} —
     * nigdy nie jest rzucany, tylko budowany, żeby zgłoszenie awarii z testu zapisywalności dało się pokazać tym samym
     * dialogiem co nieobsłużony wyjątek, bez drugiej implementacji okna błędu.
     */
    public static final class Failure extends RuntimeException {
        public Failure(String komunikat) {
            super(komunikat);
        }
    }

    /**
     * Próbuje utworzyć katalog logów i zapisać w nim plik próbny, potem go usuwa. Nie rzuca —
     * porażka jest zwracana jako dane, żeby wołający mógł ją zapamiętać i pokazać użytkownikowi
     * w chwili, gdy będzie już na czym (scena JavaFX jeszcze nie istnieje w momencie wywołania).
     *
     * <p>Sam plik próbny nie wystarcza: katalog może pozwalać tworzyć nowe pliki, a mimo to
     * {@code plikLogu} (jeśli już istnieje z poprzedniej sesji) mieć zapis odcięty osobno —
     * uprawnienie „utwórz nowy plik w katalogu” i „zapisz do tego konkretnego, istniejącego
     * pliku” to dwa różne sprawdzenia systemu plików. Dlatego druga próba, gdy plik istnieje.
     */
    public static Result testZapisywalnosc(Path katalogLogow, Path plikLogu) {
        try {
            Files.createDirectories(katalogLogow);
            Path plikProbny = katalogLogow.resolve("tmp-zapis-probny-" + System.nanoTime() + ".log");
            Files.writeString(plikProbny, "", StandardCharsets.UTF_8);
            Files.delete(plikProbny);
            if (Files.exists(plikLogu)) {
                // Samo otwarcie w trybie dopisywania wystarcza jako dowód zapisywalności — nic nie
                // zapisujemy, więc istniejąca treść (wpisy z poprzednich sesji) zostaje nietknięta.
                // Brak wyjątku z otwarcia jest wynikiem, więc kanał zamykamy od razu.
                Files.newByteChannel(plikLogu, StandardOpenOption.APPEND).close();
            }
            return new Result(true, null);
        } catch (AccessDeniedException e) {
            // Jednoznaczne — system plików wprost odmówił prawa zapisu. Komunikat może być
            // stanowczy, bez surowego tekstu wyjątku (nazwa pliku próbnego to szum, nie informacja
            // przydatna użytkownikowi).
            return new Result(false, komunikatBrakuPraw(plikLogu));
        } catch (IOException e) {
            // Inna awaria I/O (katalog zastąpiony plikiem, brak miejsca na dysku, ...) — przyczyna
            // nieznana z góry, więc zamiast zgadywać (błędnie sugerować brak uprawnień) pokazujemy
            // realny komunikat wyjątku.
            return new Result(false, komunikatBleduZapisu(plikLogu, e));
        }
    }

    private static String komunikatBrakuPraw(Path plikLogu) {
        return "Brak praw zapisu do katalogu logów lub pliku logu (" + plikLogu.toAbsolutePath() + ").";
    }

    private static String komunikatBleduZapisu(Path plikLogu, IOException e) {
        return "Błąd zapisu do logu (" + plikLogu.toAbsolutePath() + "): " + e.getMessage();
    }
}