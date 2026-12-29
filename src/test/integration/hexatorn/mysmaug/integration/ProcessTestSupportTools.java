package hexatorn.mysmaug.integration;

import java.io.File;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Narzędzia testów integracyjnych, które uruchamiają kod aplikacji w osobnym procesie Javy.
 * Osobny proces daje świeżą JVM (nieuruchomiony Logback, własny domyślny handler wyjątków) oraz
 * własny katalog roboczy, więc {@code log/} aplikacji powstaje w nim, a nie w projekcie.
 */
final class ProcessTestSupportTools {

    private ProcessTestSupportTools() {
    }

    /**
     * Uruchamia {@code main} wskazanej klasy w osobnym procesie Javy i czeka na jego koniec. Zgłasza
     * porażkę testu, gdy proces nie skończy się w 60 s albo skończy się błędem — w komunikacie jest
     * wtedy jego wyjście.
     *
     * @param punktWejscia    publiczna klasa testowa z metodą {@code main}
     * @param katalogRoboczy  katalog roboczy procesu; trafia tam też plik z jego wyjściem
     */
    static void uruchomWOsobnymProcesie(Class<?> punktWejscia, Path katalogRoboczy)
            throws IOException, InterruptedException {
        // Proces startuje modularnie, tak jak aplikacja (nagłówek diagnostyczny czyta wersję JavaFX
        // z deskryptora modułu). Ścieżki przejęte z JVM testów, przerobione na bezwzględne, bo proces
        // ma inny katalog roboczy. Klasy testowe doklejone do modułu przez --patch-module.
        String sciezkaModulow = bezwzgledne(System.getProperty("jdk.module.path"));
        String classpath = bezwzgledne(System.getProperty("java.class.path"));
        Path klasyTestowe = Path.of("target", "test-classes").toAbsolutePath();
        // Konfiguracja produkcyjna wskazana jawnie — bez tego wygrałby logback-test.xml, który
        // pisze do innego pliku niż aplikacja.
        Path konfiguracja = Path.of("src", "main", "resources", "logback.xml").toAbsolutePath();
        Path wyjscie = katalogRoboczy.resolve("wyjscie-procesu.txt");

        Process proces = new ProcessBuilder(
                Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-Dlogback.configurationFile=" + konfiguracja,
                "--module-path", sciezkaModulow,
                "--class-path", classpath,
                "--patch-module", "hexatorn.mysmaug=" + klasyTestowe,
                "--module", "hexatorn.mysmaug/" + punktWejscia.getName())
                .directory(katalogRoboczy.toFile())
                .redirectErrorStream(true)
                .redirectOutput(wyjscie.toFile())
                .start();

        boolean zakonczony = proces.waitFor(60, TimeUnit.SECONDS);
        if (!zakonczony) {
            proces.destroyForcibly().waitFor();
        }
        assertThat(zakonczony)
                .as("Osobny proces z kodem aplikacji nie zakończył się w 60 s")
                .isTrue();
        // new String zamienia niepoprawne bajty na znaki zastępcze, a Files.readString rzuca wtedy
        // wyjątek, który przykryłby wynik testu (np. komunikat systemu w innym kodowaniu).
        assertThat(proces.exitValue())
                .as("Kod aplikacji w osobnym procesie zakończył się błędem:%n%s",
                        new String(Files.readAllBytes(wyjscie), Charset.defaultCharset()))
                .isZero();
    }

    /** Zamienia listę ścieżek rozdzielonych separatorem systemowym na ścieżki bezwzględne. */
    private static String bezwzgledne(String sciezki) {
        return Stream.of(sciezki.split(Pattern.quote(File.pathSeparator)))
                .map(sciezka -> Path.of(sciezka).toAbsolutePath().toString())
                .collect(Collectors.joining(File.pathSeparator));
    }
}
