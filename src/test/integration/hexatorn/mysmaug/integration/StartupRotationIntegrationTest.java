package hexatorn.mysmaug.integration;

import hexatorn.mysmaug.app.MySmaugApplication;
import hexatorn.mysmaug.logging.LogTestSupportTools;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static hexatorn.mysmaug.logging.LogTestSupportTools.BAJTOW_NA_MB;
import static hexatorn.mysmaug.logging.LogTestSupportTools.WZORZEC_ARCHIWUM;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Test integracyjny: start aplikacji rotuje zbyt duży plik logu, czyli nic nie otwiera tego pliku,
 * zanim {@code MySmaugApplication.init()} go przeniesie. Windows nie pozwala przenieść pliku
 * otwartego do zapisu, a porażka rotacji jest połykana, więc zbyt wczesne uruchomienie Logbacka
 * nie daje żadnego objawu poza rosnącym plikiem.
 *
 * <p>Start biegnie w osobnym procesie Javy, bo błąd zależy od kolejności ładowania klas, a w JVM
 * testów Logback bywa już uruchomiony przez wcześniejsze testy. Katalogiem roboczym procesu jest
 * katalog tymczasowy, więc test nie dotyka {@code log/} w projekcie.
 *
 * <p>Bez {@code @Tag("ui")} — {@code init()} nie potrzebuje toolkitu JavaFX.
 */
@Tag("integration")
class StartupRotationIntegrationTest {

    // TODO: przy uruchamianiu projektu na Linuksie sprawdzić, czy ten test nadal czerwienieje, gdy
    //  log zostaje otwarty przed rotacją. Linux pozwala przenieść otwarty plik, więc archiwum
    //  powstanie mimo błędu, a Logback będzie pisał dalej do przeniesionego pliku. Objawem powinien
    //  być brak aktywnego mysmaug.log — w razie potrzeby dodać asercję na jego istnienie
    //  z komunikatem nazywającym przyczynę.
    @Test
    void startAplikacjiRotujeZaDuzyPlikLogu(@TempDir Path katalogRoboczy)
            throws IOException, InterruptedException {
        Path katalogLogow = Files.createDirectories(katalogRoboczy.resolve("log"));
        Path plikLogu = katalogLogow.resolve("mysmaug.log");
        Files.copy(LogTestSupportTools.fixture1MB(), plikLogu);

        uruchomStartWOsobnymProcesie(katalogRoboczy);

        List<String> pliki;
        try (Stream<Path> zawartosc = Files.list(katalogLogow)) {
            pliki = zawartosc.map(plik -> plik.getFileName().toString()).toList();
        }
        assertThat(pliki)
                .as("Start aplikacji nie zarchiwizował pliku logu większego niż próg rotacji — coś"
                        + " otworzyło plik (uruchomiło Logbacka) przed rotacją w init()")
                .anyMatch(nazwa -> WZORZEC_ARCHIWUM.matcher(nazwa).matches());
        assertThat(Files.size(plikLogu))
                .as("Po rotacji aktywny plik logu powinien zaczynać się od nowa")
                .isLessThan(BAJTOW_NA_MB);
    }

    /** Punkt wejścia osobnego procesu: ładuje aplikację i wykonuje sam {@code init()}. */
    public static final class StartAplikacji {
        public static void main(String[] args) {
            new MySmaugApplication().init();
        }
    }

    private static void uruchomStartWOsobnymProcesie(Path katalogRoboczy)
            throws IOException, InterruptedException {
        // Proces startuje modularnie, tak jak aplikacja (nagłówek diagnostyczny czyta wersję JavaFX
        // z deskryptora modułu). Ścieżki przejęte z JVM testów, przerobione na bezwzględne, bo proces
        // ma inny katalog roboczy. Klasy testowe doklejone do modułu przez --patch-module.
        String sciezkaModulow = bezwzgledne(System.getProperty("jdk.module.path"));
        String classpath = bezwzgledne(System.getProperty("java.class.path"));
        Path klasyTestowe = Path.of("target", "test-classes").toAbsolutePath();
        // Konfiguracja produkcyjna wskazana jawnie — bez tego wygrałby logback-test.xml, który
        // pisze do innego pliku niż rotowany, i test przeszedłby mimo błędu.
        Path konfiguracja = Path.of("src", "main", "resources", "logback.xml").toAbsolutePath();
        Path wyjscie = katalogRoboczy.resolve("wyjscie-procesu.txt");

        Process proces = new ProcessBuilder(
                Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-Dlogback.configurationFile=" + konfiguracja,
                "--module-path", sciezkaModulow,
                "--class-path", classpath,
                "--patch-module", "hexatorn.mysmaug=" + klasyTestowe,
                "--module", "hexatorn.mysmaug/" + StartAplikacji.class.getName())
                .directory(katalogRoboczy.toFile())
                .redirectErrorStream(true)
                .redirectOutput(wyjscie.toFile())
                .start();

        boolean zakonczony = proces.waitFor(60, TimeUnit.SECONDS);
        if (!zakonczony) {
            proces.destroyForcibly().waitFor();
        }
        assertThat(zakonczony)
                .as("Osobny proces ze startem aplikacji nie zakończył się w 60 s")
                .isTrue();
        assertThat(proces.exitValue())
                .as("Start aplikacji w osobnym procesie się nie powiódł:%n%s",
                        Files.readString(wyjscie, Charset.defaultCharset()))
                .isZero();
    }

    /** Zamienia listę ścieżek rozdzielonych separatorem systemowym na ścieżki bezwzględne. */
    private static String bezwzgledne(String sciezki) {
        return Stream.of(sciezki.split(Pattern.quote(File.pathSeparator)))
                .map(sciezka -> Path.of(sciezka).toAbsolutePath().toString())
                .collect(Collectors.joining(File.pathSeparator));
    }
}
