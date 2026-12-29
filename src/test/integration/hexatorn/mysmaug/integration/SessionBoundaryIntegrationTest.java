package hexatorn.mysmaug.integration;

import hexatorn.mysmaug.app.MySmaugApplication;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Test integracyjny granic sesji: {@code MySmaugApplication.init()} zapisuje w logu start sesji,
 * a {@code stop()} jej koniec. Obie metody wołane wprost, bez {@code Application.launch()}, w tej
 * samej kolejności, w jakiej woła je JavaFX.
 *
 * <p>Aplikacja biegnie w osobnym procesie Javy, którego katalogiem roboczym jest katalog
 * tymczasowy. Dzięki temu test nie dotyka {@code log/} w projekcie, czyta plik logu, który powstał
 * w tym przebiegu (stary wpis nie może go fałszywie zazielenić), a domyślny handler wyjątków
 * ustawiany przez {@code init()} ginie razem z procesem.
 *
 * <p>Bez {@code @Tag("ui")} — żadna z metod nie potrzebuje toolkitu JavaFX.
 */
@Tag("integration")
class SessionBoundaryIntegrationTest {

    @Test
    void initLogujeStartSesji(@TempDir Path katalogRoboczy) throws IOException, InterruptedException {
        ProcessTestSupportTools.uruchomWOsobnymProcesie(PelnaSesja.class, katalogRoboczy);

        assertThat(trescLogu(katalogRoboczy))
                .as("init() nie zalogował startu sesji — granica startu nie jest realnie wpięta")
                .contains("START SESJI MYSMAUG");
    }

    @Test
    void stopLogujeKoniecSesji(@TempDir Path katalogRoboczy) throws IOException, InterruptedException {
        ProcessTestSupportTools.uruchomWOsobnymProcesie(PelnaSesja.class, katalogRoboczy);

        assertThat(trescLogu(katalogRoboczy))
                .as("stop() nie zalogował końca sesji — granica końca nie jest realnie wpięta")
                .contains("KONIEC SESJI MYSMAUG");
    }

    /** Punkt wejścia osobnego procesu: jedna sesja aplikacji bez okna. */
    public static final class PelnaSesja {
        public static void main(String[] args) {
            MySmaugApplication aplikacja = new MySmaugApplication();
            aplikacja.init();
            aplikacja.stop();
        }
    }

    private static String trescLogu(Path katalogRoboczy) throws IOException {
        return Files.readString(katalogRoboczy.resolve("log").resolve("mysmaug.log"), StandardCharsets.UTF_8);
    }
}
