package hexatorn.mysmaug.logging;

import java.io.IOException;
import java.nio.file.AccessDeniedException;
import java.nio.file.DirectoryIteratorException;
import java.nio.file.DirectoryStream;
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

    // Kilka kilobajtów, a nie pusty plik: pełny dysk wychodzi dopiero wtedy, gdy zapis potrzebuje
    // miejsca na dane. Bardzo małe pliki NTFS mieści we własnym wpisie, bez przydziału miejsca.
    private static final int ROZMIAR_PROBY_W_BAJTACH = 8 * 1024;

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
        return testZapisywalnosc(katalogLogow, plikLogu, Files::delete);
    }

    /**
     * Sposób usunięcia pliku próbnego; w aplikacji {@link Files#delete}.
     *
     * <p>Interfejs istnieje po to, żeby test mógł wstawić popsute usuwanie zamiast prawdziwego
     * (tzw. seam — miejsce podmiany na potrzeby testu). Aplikacja przekazuje prawdziwe usuwanie
     * jako method reference {@code Files::delete}.
     */
    @FunctionalInterface
    interface UsuwaniePliku {
        void usun(Path plik) throws IOException;
    }

    /**
     * Test zapisywalności z podanym sposobem usuwania pliku próbnego. Tworzy katalog logów, zapisuje
     * w nim plik próbny i usuwa go, a gdy {@code plikLogu} już istnieje, sprawdza też, czy da się go
     * otworzyć do dopisywania. Nie rzuca wyjątku — porażka jest zwracana jako dane.
     *
     * <p>Przy okazji usuwa pliki próbne pozostałe po wcześniejszych uruchomieniach, których nie
     * dało się wtedy usunąć. Nieudane usuwanie nie zmienia wyniku testu.
     *
     * <p>Ta przeciążona wersja istnieje ze względu na test: parametr {@code usuwanie} pozwala
     * podstawić usuwanie, które się nie udaje, czego na prawdziwym systemie plików nie da się
     * wywołać na żądanie. Stąd widoczność pakietowa — aplikacja woła publiczną, dwuargumentową
     * wersję, która przekazuje tu {@code Files::delete}.
     */
    static Result testZapisywalnosc(Path katalogLogow, Path plikLogu, UsuwaniePliku usuwanie) {
        try {
            Files.createDirectories(katalogLogow);
            Path plikProbny = katalogLogow.resolve("tmp-zapis-probny-" + System.nanoTime() + ".log");
            try {
                Files.write(plikProbny, new byte[ROZMIAR_PROBY_W_BAJTACH]);
            } finally {
                // Sprzątanie także po przerwanym zapisie, żeby plik próbny nie zostawał w log/.
                usunPlikProbny(plikProbny, usuwanie);
                usunPozostalePlikiProbne(katalogLogow, usuwanie);
            }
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

    /**
     * Usuwa plik próbny. Porażka nie zmienia wyniku testu zapisywalności, bo mówi tylko o
     * sprzątaniu, nie o możliwości zapisu (plik może na chwilę przytrzymać np. antywirus). Plik,
     * którego nie dało się usunąć teraz, jest zgłaszany do usunięcia przy zamykaniu aplikacji.
     */
    private static void usunPlikProbny(Path plikProbny, UsuwaniePliku usuwanie) {
        try {
            usuwanie.usun(plikProbny);
        } catch (IOException e) {
            plikProbny.toFile().deleteOnExit();
        }
    }

    /**
     * Usuwa pliki próbne, które zostały w katalogu logów po wcześniejszych uruchomieniach, bo nie
     * dało się ich wtedy usunąć. Porażka przeglądania katalogu nie zmienia wyniku testu
     * zapisywalności, bo mówi tylko o sprzątaniu, nie o możliwości zapisu.
     */
    private static void usunPozostalePlikiProbne(Path katalogLogow, UsuwaniePliku usuwanie) {
        try (DirectoryStream<Path> pozostale = Files.newDirectoryStream(katalogLogow, "tmp-zapis-probny-*.log")) {
            for (Path plik : pozostale) {
                usunPlikProbny(plik, usuwanie);
            }
        } catch (IOException | DirectoryIteratorException e) {
            // Pliki zostają do następnego uruchomienia.
        }
    }

    private static String komunikatBrakuPraw(Path plikLogu) {
        return "Brak praw zapisu do katalogu logów lub pliku logu (" + plikLogu.toAbsolutePath() + ").";
    }

    private static String komunikatBleduZapisu(Path plikLogu, IOException e) {
        return "Błąd zapisu do logu (" + plikLogu.toAbsolutePath() + "): " + e.getMessage();
    }
}