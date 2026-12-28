package hexatorn.mysmaug.logging;

import hexatorn.mysmaug.app.MySmaugApplication;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedWriter;
import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/**
 * Dowód, że logowanie działa end-to-end: wpis oddany do SLF4J faktycznie ląduje w pliku
 * i przenosi polskie diakrytyki. Sama obecność biblioteki w buildzie tego nie dowodzi —
 * bez implementacji pod API SLF4J wpina logger NOP i wszystko znika bez śladu i bez błędu.
 *
 * <p>Pisze do {@code target/test-logs/}, wskazanego przez {@code logback-test.xml}, żeby testy
 * nie walczyły o plik z katalogiem {@code log/} w repo. Plik jest dopisywany między przebiegami,
 * więc asercje celują w znacznik unikalny dla tego uruchomienia, a nie w samą obecność treści.
 *
 * <p>Dokłada dowód testu zapisywalności katalogu logów {@link LoggingState} — logicznie
 * to wciąż „czy logowanie działa", więc zamiast osobnego pliku testowego rozbudowuje tę klasę.
 *
 * <p>Dokłada też dowód, że {@link LogRotation} archiwizuje zbyt duży plik logu (zmienia jego nazwę) wyłącznie
 * przy starcie aplikacji — bez podmiany pliku w trakcie działania sesji. Jest tu z tego samego
 * powodu co test zapisywalności: logicznie to wciąż „czy logowanie działa". Pracuje na realnym progu 1 MB — tej samej wartości, której użyje
 * produkcja. Fixture 1 MB jest tworzony raz w {@code @BeforeAll} i kopiowany w miejsce testu, żeby
 * nie generować megabajta danych przy każdym teście. Katalog roboczy leży pod
 * {@code target/test-logs/rotation/}.
 *
 * <p>Testy wołające {@link LogRotation} wprost dowodzą samego mechanizmu, na pliku, którego nikt
 * nie trzyma otwartego. Że rotacja działa przy starcie aplikacji — czyli że nic nie otwiera pliku
 * przed nią — dowodzi {@code startAplikacjiRotujeZaDuzyPlikLogu}, uruchamiający start w osobnym
 * procesie Javy.
 *
 * <p>Bez uruchamiania toolkitu JavaFX, bez {@code @Tag("ui")}.
 */
class LoggingTest {

    /** Ścieżka z {@code logback-test.xml} — rozwiązywana względem katalogu roboczego przebiegu testów. */
    private static final Path PLIK_LOGU = Path.of("target", "test-logs", "mysmaug-test.log");

    /** Komplet polskich znaków w obu wielkościach — {@code ż} musi przeżyć jako {@code ż}, nie jako {@code z}. */
    private static final String DIAKRYTYKI = "ą ć ę ł ń ó ś ź ż Ą Ć Ę Ł Ń Ó Ś Ź Ż";

    private static final double PROG_MB = 1.0;
    private static final long BAJTOW_NA_MB = 1_048_576L;
    private static final int LIMIT_ARCHIWALNYCH = 2;

    private static final Path KATALOG_BAZOWY_ROTACJI = Path.of("target", "test-logs", "rotation");

    /** Musi zgadzać się ze wzorcem, który generuje {@code LogRotation} dla pliku {@code mysmaug.log}. */
    private static final Pattern WZORZEC_ARCHIWUM = Pattern.compile("mysmaug-\\d{8}_\\d{6}\\.log");

    private static Path fixture1MB;

    private Path katalogRotacjiTestu;
    private Path plikLoguRotacji;

    @BeforeAll
    static void utworzFixture1MB() throws IOException {
        Files.createDirectories(KATALOG_BAZOWY_ROTACJI);
        fixture1MB = KATALOG_BAZOWY_ROTACJI.resolve("fixture-1mb.log");
        if (Files.notExists(fixture1MB) || Files.size(fixture1MB) < BAJTOW_NA_MB) {
            String linia = "x".repeat(999) + System.lineSeparator();
            try (BufferedWriter writer = Files.newBufferedWriter(fixture1MB, StandardCharsets.UTF_8)) {
                long zapisanoBajtow = 0;
                while (zapisanoBajtow < BAJTOW_NA_MB) {
                    writer.write(linia);
                    zapisanoBajtow += linia.getBytes(StandardCharsets.UTF_8).length;
                }
            }
        }
    }

    @BeforeEach
    void przygotujKatalogRotacjiTestu(TestInfo testInfo) throws IOException {
        katalogRotacjiTestu = KATALOG_BAZOWY_ROTACJI.resolve(testInfo.getTestMethod().orElseThrow().getName());
        if (Files.exists(katalogRotacjiTestu)) {
            usunRekurencyjnie(katalogRotacjiTestu);
        }
        Files.createDirectories(katalogRotacjiTestu);
        plikLoguRotacji = katalogRotacjiTestu.resolve("mysmaug.log");
    }

    @Test
    void wpisTrafiaDoPlikuZachowujacPolskieZnaki() throws IOException {
        String znacznik = "znacznik-przebiegu-" + System.nanoTime();
        Logger log = LoggerFactory.getLogger(LoggingTest.class);

        // Wiodąca pusta linia odsuwa prefiks logu (znacznik czasu, poziom, logger) od treści —
        // ta sama technika co w Diagnostics, żeby linie w pliku miały spójną, wąską szerokość.
        log.info("""

                Test kodowania UTF-8
                Znacznik   : {}
                Diakrytyki : {}
                """, znacznik, DIAKRYTYKI);

        assertThat(PLIK_LOGU)
                .as("Plik logu nie powstał — appender plikowy nie zadziałał albo pisze gdzie indziej niż %s",
                        PLIK_LOGU)
                .isRegularFile();

        String tresc = Files.readString(PLIK_LOGU, StandardCharsets.UTF_8);

        assertThat(tresc)
                .as("Plik logu istnieje, ale nie ma w nim wpisu z tego przebiegu — komunikat nie dojechał"
                        + " do appendera (poziom loggera? filtr? logger NOP?)")
                .contains(znacznik);
        assertThat(tresc)
                .as("Wpis jest, ale polskie diakrytyki się rozsypały — kodowanie zapisu albo odczytu"
                        + " nie jest UTF-8")
                .contains(DIAKRYTYKI);
    }

    @Test
    void zapisywalnyKatalogDajeSukcesSondy(@TempDir Path tmp) {
        Path katalogLogow = tmp.resolve("log");

        LoggingState.Result wynik = LoggingState.testZapisywalnosc(katalogLogow, katalogLogow.resolve("mysmaug.log"));

        assertThat(wynik.zapisywalny())
                .as("Świeży, zapisywalny katalog powinien dać sukces sondy")
                .isTrue();
    }

    @Test
    void katalogLogowZastapionyPlikiemDajeAwarieSondyBezRzucania(@TempDir Path tmp) throws IOException {
        Path sciezkaKatalogu = tmp.resolve("log");
        // Zwykły plik tam, gdzie test zapisywalności oczekuje katalogu — musi próbować Files.createDirectories
        // i to musi się nie udać, bez wyjątku wylatującego na zewnątrz metody.
        Files.writeString(sciezkaKatalogu, "przeszkoda");

        Path plikLogu = sciezkaKatalogu.resolve("mysmaug.log");
        LoggingState.Result wynik = LoggingState.testZapisywalnosc(sciezkaKatalogu, plikLogu);

        assertThat(wynik.zapisywalny())
                .as("Katalog logów zastąpiony plikiem powinien dać awarię sondy, nie wyjątek")
                .isFalse();
        // Katalog zastąpiony plikiem to nie awaria uprawnień (nie AccessDeniedException), więc
        // komunikat nie może stanowczo twierdzić, że brakuje praw zapisu. Ma pokazać rzeczywistą
        // awarię zapisu wraz ze ścieżką pliku logu.
        assertThat(wynik.przyczyna())
                .as("Przyczyna awarii innej niż AccessDeniedException ma opisywać błąd zapisu,"
                        + " bez stanowczego twierdzenia o braku praw")
                .contains("Błąd zapisu do logu")
                .doesNotContain("Brak praw zapisu")
                .contains(plikLogu.toAbsolutePath().toString());
    }

    @Test
    void istniejacyPlikLoguTylkoDoOdczytuDajeAwarieSondyMimoZeKatalogPozwalaTworzycNowePliki(@TempDir Path tmp)
            throws IOException {
        // Luka odkryta manualnie (user, weryfikacja 7.9): katalog może pozwalać tworzyć nowe pliki,
        // a mimo to KONKRETNY plik mysmaug.log ma odcięty zapis (np. zablokowany osobno). Test zapisywalności,
        // który sprawdza wyłącznie tworzenie własnego pliku próbnego, tego by nie złapał — Logback
        // milczałby przy każdym wpisie, a aplikacja startowałaby bez ostrzeżenia.
        Path katalogLogow = tmp.resolve("log");
        Files.createDirectories(katalogLogow);
        Path plikLogu = katalogLogow.resolve("mysmaug.log");
        Files.writeString(plikLogu, "istniejacy wpis sprzed awarii");
        assertThat(plikLogu.toFile().setReadOnly())
                .as("Nie udało się ustawić pliku logu jako tylko-do-odczytu — test nie może kontynuować")
                .isTrue();

        try {
            LoggingState.Result wynik = LoggingState.testZapisywalnosc(katalogLogow, plikLogu);

            assertThat(wynik.zapisywalny())
                    .as("Istniejący plik logu zablokowany do zapisu (tylko-do-odczytu) powinien dać awarię sondy,"
                            + " mimo że katalog nadal pozwala tworzyć w sobie nowe pliki")
                    .isFalse();
            // Zgłoszone przez usera (weryfikacja manualna): plik tylko-do-odczytu daje jednoznaczny
            // AccessDeniedException — komunikat może więc być STANOWCZY ("Brak praw zapisu"), bez
            // "prawdopodobnie", i bez technicznego szumu (nazwy pliku próbnego).
            assertThat(wynik.przyczyna())
                    .as("Jednoznaczna awaria uprawnień (AccessDeniedException) powinna dać stanowczy"
                            + " komunikat o braku praw zapisu, nie ostrożne \"prawdopodobnie\"")
                    .contains("Brak praw zapisu")
                    .doesNotContain("Prawdopodobnie")
                    .contains(plikLogu.toAbsolutePath().toString());
        } finally {
            // @TempDir sprząta po teście — musi mieć prawo zapisu, żeby skasować plik.
            plikLogu.toFile().setWritable(true);
        }
    }

    @Test
    void plikPonizejProguZostajeBezZmian() throws IOException {
        Files.writeString(plikLoguRotacji, "krotki wpis");
        // Rozmiar i liczba archiwów liczone PRZED wywołaniem rotacji — z dwóch powodów. Po
        // pierwsze, to one opisują stan faktycznie sprawdzany względem progu. Po drugie, gdyby
        // coś jednak przekształciło oryginał w archiwum, sam pomiar rozmiaru pod starą ścieżką
        // rzuciłby NoSuchFileException, maskując prawdziwą porażkę asercji poniżej.
        double rozmiarPrzedMB = rozmiarMB(plikLoguRotacji);
        int liczbaArchiwowPrzed = zliczArchiwa().size();

        LogRotation.obrocJesliZaDuzy(plikLoguRotacji, PROG_MB, LIMIT_ARCHIWALNYCH);

        // Brak rotacji = (2.1) liczba archiwów stała, (2.2) oryginał wciąż istnieje pod pierwotną
        // nazwą. Rotacja przekształciłaby oryginał w archiwum (mysmaug.log -> mysmaug-<data>.log)
        // — plik pod starą nazwą by zniknął, nowy mysmaug.log powstałby dopiero przy pierwszym
        // zapisie przez appender, nie w tej metodzie.
        assertThat(plikLoguRotacji)
                .as("Plik miał %.6f MB przy progu %.1f MB (poniżej) — nie powinien zostać"
                        + " przekształcony w archiwum, a zniknął spod pierwotnej nazwy",
                        rozmiarPrzedMB, PROG_MB)
                .isRegularFile();
        assertThat(zliczArchiwa())
                .as("Plik poniżej progu nie powinien wygenerować nowego archiwum — przed wywołaniem"
                        + " było ich %d, a liczba się zmieniła", liczbaArchiwowPrzed)
                .hasSize(liczbaArchiwowPrzed);
    }

    @Test
    void brakPlikuNieRzucaINicNieRobi() {
        assertThatCode(() -> LogRotation.obrocJesliZaDuzy(plikLoguRotacji, PROG_MB, LIMIT_ARCHIWALNYCH))
                .as("Brak pliku logu (pierwsze uruchomienie) nie powinien wywoływać wyjątku — start"
                        + " aplikacji nie może paść na tym")
                .doesNotThrowAnyException();
        assertThat(plikLoguRotacji)
                .as("Sonda nie powinna niczego utworzyć, gdy pliku logu jeszcze nie ma")
                .doesNotExist();
    }

    @Test
    void plikPowyzejProguZostajeOdsunietyJakoArchiwumZZachowaniemTresci() throws IOException {
        Files.copy(fixture1MB, plikLoguRotacji);
        String tresc = Files.readString(plikLoguRotacji, StandardCharsets.UTF_8);
        double rozmiarFixtureMB = rozmiarMB(plikLoguRotacji);

        LogRotation.obrocJesliZaDuzy(plikLoguRotacji, PROG_MB, LIMIT_ARCHIWALNYCH);

        assertThat(plikLoguRotacji)
                .as("Plik miał %.6f MB przy progu %.1f MB (powyżej) — powinien zniknąć z oryginalnej"
                        + " ścieżki po rotacji, a appender startowy ma tworzyć go od nowa",
                        rozmiarFixtureMB, PROG_MB)
                .doesNotExist();
        List<Path> archiwa = zliczArchiwa();
        assertThat(archiwa)
                .as("Rotacja jednego przekroczenia progu %.1f MB powinna zostawić dokładnie jedno"
                        + " archiwum, a zostawiła %d", PROG_MB, archiwa.size())
                .hasSize(1);
        Path archiwum = archiwa.getFirst();
        assertThat(Files.readString(archiwum, StandardCharsets.UTF_8))
                .as("Archiwum %s powinno zachować pełną treść oryginalnego pliku, a jej nie zachowało",
                        archiwum)
                .isEqualTo(tresc);
    }

    @Test
    void nadmiaroweArchiwaSaPrzycinaneZZachowaniemNajnowszych() throws IOException {
        Path najstarsze = utworzArchiwum("mysmaug-20260101_000000.log", Instant.parse("2026-01-01T00:00:00Z"));
        utworzArchiwum("mysmaug-20260201_000000.log", Instant.parse("2026-02-01T00:00:00Z"));
        utworzArchiwum("mysmaug-20260301_000000.log", Instant.parse("2026-03-01T00:00:00Z"));
        Files.copy(fixture1MB, plikLoguRotacji);

        LogRotation.obrocJesliZaDuzy(plikLoguRotacji, PROG_MB, LIMIT_ARCHIWALNYCH);

        List<Path> archiwa = zliczArchiwa();
        assertThat(archiwa)
                .as("Po rotacji przy trzech istniejących archiwach i limicie %d plików powinny"
                        + " zostać dokładnie %d, a zostało %d", LIMIT_ARCHIWALNYCH, LIMIT_ARCHIWALNYCH,
                        archiwa.size())
                .hasSize(LIMIT_ARCHIWALNYCH);
        assertThat(archiwa)
                .as("Najstarsze archiwum %s powinno zostać usunięte przy przycinaniu do limitu %d"
                        + " plików, a wciąż istnieje", najstarsze, LIMIT_ARCHIWALNYCH)
                .doesNotContain(najstarsze);
    }

    @Test
    void obcePlikiWKatalogNieSaUsuwanePrzyPrzycinaniu() throws IOException {
        utworzArchiwum("mysmaug-20260101_000000.log", Instant.parse("2026-01-01T00:00:00Z"));
        utworzArchiwum("mysmaug-20260201_000000.log", Instant.parse("2026-02-01T00:00:00Z"));
        // Plik, który NIE pasuje do wzorca nazwy archiwum tej rotacji — symuluje realny scenariusz
        // (np. użytkownik zostawił notatkę w log/), nie tylko debugowy artefakt. Przycinanie nie ma
        // prawa uznać go za swoje archiwum tylko dlatego, że nie jest aktywnym plikiem logu.
        Path obcyPlik = katalogRotacjiTestu.resolve("notatka.txt");
        Files.writeString(obcyPlik, "nie mam nic wspolnego z rotacja logow");
        Files.copy(fixture1MB, plikLoguRotacji);

        LogRotation.obrocJesliZaDuzy(plikLoguRotacji, PROG_MB, LIMIT_ARCHIWALNYCH);

        assertThat(obcyPlik)
                .as("Plik %s nie pasuje do wzorca nazwy archiwum rotacji — przycinanie nie powinno"
                        + " go ruszać, a zniknął", obcyPlik)
                .isRegularFile();
        List<Path> archiwa = zliczArchiwa();
        assertThat(archiwa)
                .as("Liczba prawdziwych archiwów rotacji (dopasowanych do wzorca nazwy) powinna być"
                        + " przycięta do limitu %d, a jest %d", LIMIT_ARCHIWALNYCH, archiwa.size())
                .hasSize(LIMIT_ARCHIWALNYCH);
    }

    @Test
    void przycinanieOpierASieNaZnacznikuCzasuZNazwyNieNaCzasieModyfikacji() throws IOException {
        Path stareNazwa = utworzArchiwum("mysmaug-20260101_000000.log", Instant.parse("2026-01-01T00:00:00Z"));
        Path mlodeNazwa = utworzArchiwum("mysmaug-20260301_000000.log", Instant.parse("2026-03-01T00:00:00Z"));
        // Ktoś dotknął starego pliku PO utworzeniu obu (np. otworzył i dopisał znak) — jego mtime
        // jest teraz nowszy niż mtime pliku, który po nazwie jest młodszy. Kolejność przycinania ma
        // się opierać na znaczniku w nazwie, nie na tym metadanym — który jest mutowalny przez
        // kogokolwiek, bez zmiany tego, KIEDY faktycznie doszło do rotacji.
        Files.setLastModifiedTime(stareNazwa, FileTime.from(Instant.parse("2026-06-01T00:00:00Z")));
        Files.copy(fixture1MB, plikLoguRotacji);

        LogRotation.obrocJesliZaDuzy(plikLoguRotacji, PROG_MB, LIMIT_ARCHIWALNYCH);

        List<Path> archiwa = zliczArchiwa();
        assertThat(archiwa)
                .as("%s ma najstarszy znacznik w nazwie (styczeń) mimo najnowszego czasu modyfikacji"
                        + " (czerwiec) — przycinanie oparte na nazwie powinno je usunąć jako"
                        + " najstarsze niezależnie od mtime, a wciąż istnieje", stareNazwa)
                .doesNotContain(stareNazwa);
        assertThat(archiwa)
                .as("%s ma nowszy znacznik w nazwie (marzec) niż %s (styczeń) — powinno przetrwać"
                        + " przycinanie niezależnie od mtime, a zniknęło", mlodeNazwa, stareNazwa)
                .contains(mlodeNazwa);
    }

    @Test
    void nazwaZNiemozliwaDataNiePrzerywaRotacjiIZostajeNietknieta() throws IOException {
        // Ma układ nazwy archiwum (8 cyfr, podkreślenie, 6 cyfr), ale nie jest datą —
        // rotacja nigdy takiej nazwy nie utworzy, więc to plik obcy.
        Path zlaData = katalogRotacjiTestu.resolve("mysmaug-99999999_999999.log");
        Files.writeString(zlaData, "plik z niemozliwa data w nazwie");
        Path starsze = utworzArchiwum("mysmaug-20260101_000000.log", Instant.parse("2026-01-01T00:00:00Z"));
        Path nowsze = utworzArchiwum("mysmaug-20260201_000000.log", Instant.parse("2026-02-01T00:00:00Z"));
        Files.copy(fixture1MB, plikLoguRotacji);

        assertThatCode(() -> LogRotation.obrocJesliZaDuzy(plikLoguRotacji, PROG_MB, LIMIT_ARCHIWALNYCH))
                .as("Plik %s z niemożliwą datą w nazwie przerwał rotację wyjątkiem — w aplikacji"
                        + " oznacza to, że init() pada i aplikacja nie startuje", zlaData)
                .doesNotThrowAnyException();

        assertThat(zlaData)
                .as("Plik z niemożliwą datą nie jest własnym archiwum rotacji — nie wolno go usunąć")
                .isRegularFile();
        assertThat(starsze)
                .as("Najstarsze prawdziwe archiwum powinno zostać przycięte do limitu %d", LIMIT_ARCHIWALNYCH)
                .doesNotExist();
        assertThat(nowsze)
                .as("Plik z niemożliwą datą nie może zajmować miejsca w limicie %d — %s powinno przetrwać",
                        LIMIT_ARCHIWALNYCH, nowsze)
                .isRegularFile();
    }

    /**
     * Windows nie pozwala przenieść pliku otwartego do zapisu, a porażka rotacji jest połykana,
     * więc zbyt wczesne uruchomienie Logbacka nie daje żadnego objawu poza rosnącym plikiem.
     * Start biegnie w osobnym procesie Javy, bo błąd zależy od kolejności ładowania klas, a w JVM
     * testów Logback bywa już uruchomiony przez wcześniejsze testy. Katalogiem roboczym procesu
     * jest katalog tymczasowy, więc test nie dotyka {@code log/} w projekcie.
     */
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
        Files.copy(fixture1MB, plikLogu);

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

    private Path utworzArchiwum(String nazwa, Instant czasModyfikacji) throws IOException {
        Path archiwum = katalogRotacjiTestu.resolve(nazwa);
        Files.writeString(archiwum, "tresc-" + nazwa);
        Files.setLastModifiedTime(archiwum, FileTime.from(czasModyfikacji));
        return archiwum;
    }

    private List<Path> zliczArchiwa() throws IOException {
        try (Stream<Path> pliki = Files.list(katalogRotacjiTestu)) {
            return pliki.filter(Files::isRegularFile)
                    .filter(plik -> WZORZEC_ARCHIWUM.matcher(plik.getFileName().toString()).matches())
                    .sorted()
                    .toList();
        }
    }

    private static double rozmiarMB(Path plik) throws IOException {
        return Files.size(plik) / (double) BAJTOW_NA_MB;
    }

    private static void usunRekurencyjnie(Path katalog) throws IOException {
        try (Stream<Path> pliki = Files.walk(katalog)) {
            pliki.sorted(Comparator.reverseOrder()).forEach(plik -> {
                try {
                    Files.delete(plik);
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            });
        }
    }
}