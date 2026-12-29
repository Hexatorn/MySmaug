package hexatorn.mysmaug.logging;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;

/**
 * Wspólne dane testów plików logu: próg rozmiaru, wzorzec nazwy archiwum i gotowy duży plik.
 * Publiczna, bo korzystają z niej testy z różnych pakietów. To nie jest klasa testowa.
 */
public final class LogTestSupportTools {

    public static final long BAJTOW_NA_MB = 1_048_576L;

    /**
     * Nazwa archiwum pliku {@code mysmaug.log}: te same zakresy pól daty i godziny, które
     * {@code LogRotation} uznaje za własne archiwum. Celowo zapisany tu osobno, a nie pobrany
     * z kodu produkcyjnego — inaczej test sprawdzałby wzorzec nim samym.
     */
    public static final Pattern WZORZEC_ARCHIWUM = Pattern.compile(
            "mysmaug-(?!0000)\\d{4}(?:0[1-9]|1[0-2])(?:0[1-9]|[12]\\d|3[01])"
                    + "_(?:[01]\\d|2[0-3])[0-5]\\d[0-5]\\d\\.log");

    private static final Path FIXTURE_1MB = Path.of("target", "test-logs", "rotation", "fixture-1mb.log");

    private LogTestSupportTools() {
    }

    /**
     * Zwraca plik większy niż 1 MB, tworząc go przy pierwszym użyciu — żeby nie generować
     * megabajta danych w każdym teście. Test powinien go kopiować, nie modyfikować w miejscu.
     */
    public static Path fixture1MB() throws IOException {
        if (Files.notExists(FIXTURE_1MB) || Files.size(FIXTURE_1MB) < BAJTOW_NA_MB) {
            Files.createDirectories(FIXTURE_1MB.getParent());
            String linia = "x".repeat(999) + System.lineSeparator();
            try (BufferedWriter writer = Files.newBufferedWriter(FIXTURE_1MB, StandardCharsets.UTF_8)) {
                long zapisanoBajtow = 0;
                while (zapisanoBajtow < BAJTOW_NA_MB) {
                    writer.write(linia);
                    zapisanoBajtow += linia.getBytes(StandardCharsets.UTF_8).length;
                }
            }
        }
        return FIXTURE_1MB;
    }

    /**
     * Wykonuje akcję i zwraca tylko tekst, który w jej trakcie został dopisany do pliku (UTF-8).
     * Plik logu testów jest dopisywany między przebiegami, więc asercja na całej jego treści
     * przeszłaby na starym wpisie. Gdy pliku po akcji nie ma, zwraca pusty tekst.
     */
    public static String trescDopisanaPrzez(Path plik, Runnable akcja) throws IOException {
        int rozmiarPrzed = Files.exists(plik) ? (int) Files.size(plik) : 0;
        akcja.run();
        if (Files.notExists(plik)) {
            return "";
        }
        byte[] bajty = Files.readAllBytes(plik);
        return new String(bajty, rozmiarPrzed, bajty.length - rozmiarPrzed, StandardCharsets.UTF_8);
    }
}
