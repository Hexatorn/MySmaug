package hexatorn.mysmaug.logging;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Dowód, że handler nieobsłużonych wyjątków zapisuje komplet informacji
 * potrzebnych do diagnozy — bez uruchamiania toolkitu JavaFX i bez faktycznego
 * rzucania wyjątku z wątku (handler wołany wprost, tak jak zrobiłby to
 * {@code Thread.UncaughtExceptionHandler}). Dokłada dowód tłumienia
 * odbiornika dialogu „raz na typ wyjątku w sesji": logika
 * stanu testowana tu, bez UI, przez zastępczy {@code Consumer<Throwable>}
 * zamiast realnego {@link ErrorDialog}.
 *
 * <p>Pisze do {@code target/test-logs/}, wskazanego przez {@code logback-test.xml}.
 * Bez {@code @Tag("ui")}.
 */
class ExceptionHandlerTest {

    private static final Path PLIK_LOGU = Path.of("target", "test-logs", "mysmaug-test.log");

    @Test
    void handlerZapisujeNazweWatkuKomunikatIKlaseWyjatku() throws IOException {
        String komunikat = "awaria-testowa-" + System.nanoTime();
        RuntimeException wyjatek = new IllegalStateException(komunikat);
        Thread watek = new Thread(() -> { }, "watek-testowy-" + System.nanoTime());

        String tresc = LogTestSupportTools.trescDopisanaPrzez(PLIK_LOGU,
                () -> new ExceptionHandler().uncaughtException(watek, wyjatek));

        assertThat(tresc)
                .as("Brak nazwy wątku w wpisie o nieobsłużonym wyjątku")
                .contains(watek.getName());
        assertThat(tresc)
                .as("Brak komunikatu wyjątku w logu")
                .contains(komunikat);
        assertThat(tresc)
                .as("Brak nazwy klasy wyjątku w logu")
                .contains(IllegalStateException.class.getName());
    }

    @Test
    void handlerZapisujeStacktraceIPrzyczyneZrodlowa() throws IOException {
        String komunikatPrzyczyny = "przyczyna-zrodlowa-" + System.nanoTime();
        Exception przyczyna = new IOException(komunikatPrzyczyny);
        RuntimeException wyjatek = new RuntimeException("opakowanie-zewnetrzne", przyczyna);
        Thread watek = new Thread(() -> { }, "watek-przyczyna-" + System.nanoTime());

        String tresc = LogTestSupportTools.trescDopisanaPrzez(PLIK_LOGU,
                () -> new ExceptionHandler().uncaughtException(watek, wyjatek));

        assertThat(tresc)
                .as("Brak linii stacktrace'u — wpis nie niesie pełnego śladu wywołań. Uwaga: build modularny"
                        + " (JPMS) dopisuje przed nazwą klasy prefiks modułu (\"hexatorn.mysmaug@.../\"),"
                        + " więc sprawdzamy samą obecność linii \"at\" i nazwy klasy, nie ich bezpośrednie"
                        + " sąsiedztwo")
                .contains("\tat ")
                .contains(ExceptionHandlerTest.class.getName());
        assertThat(tresc)
                .as("Brak przyczyny źródłowej w logu — zapisano wyłącznie zewnętrzne opakowanie,"
                        + " nie IOException spod spodu")
                .contains(IOException.class.getName())
                .contains(komunikatPrzyczyny);
    }

    @Test
    void pierwszyWyjatekDanejKlasyWywolujeOdbiornikBledu() {
        ExceptionHandler handler = new ExceptionHandler();
        List<Throwable> zgloszone = new ArrayList<>();
        handler.ustawOdbiornikBledu(zgloszone::add);
        RuntimeException wyjatek = new IllegalStateException("pierwszy-w-sesji-" + System.nanoTime());

        handler.uncaughtException(new Thread(() -> { }, "watek-pierwszy"), wyjatek);

        assertThat(zgloszone)
                .as("Pierwszy wyjątek danej klasy w sesji powinien wywołać odbiornik dialogu")
                .containsExactly(wyjatek);
    }

    @Test
    void powtorkaTejSamejKlasyNieWywolujeOdbiornikaBleduAleTrafiaDoLoga() throws IOException {
        ExceptionHandler handler = new ExceptionHandler();
        List<Throwable> zgloszone = new ArrayList<>();
        handler.ustawOdbiornikBledu(zgloszone::add);
        String komunikatPierwszego = "powtorka-pierwszy-" + System.nanoTime();
        String komunikatDrugiego = "powtorka-drugi-" + System.nanoTime();
        RuntimeException pierwszy = new IllegalStateException(komunikatPierwszego);
        RuntimeException drugi = new IllegalStateException(komunikatDrugiego);

        handler.uncaughtException(new Thread(() -> { }, "watek-powtorka-1"), pierwszy);
        handler.uncaughtException(new Thread(() -> { }, "watek-powtorka-2"), drugi);

        assertThat(zgloszone)
                .as("Powtórka tej samej klasy wyjątku w sesji nie powinna wywołać odbiornika dialogu drugi raz")
                .containsExactly(pierwszy);
        String tresc = Files.readString(PLIK_LOGU, StandardCharsets.UTF_8);
        assertThat(tresc)
                .as("Stłumiony w UI wyjątek mimo to nie trafił do logu — log ma być bez limitu")
                .contains(komunikatPierwszego)
                .contains(komunikatDrugiego);
    }

    @Test
    void wyjatekInnejKlasyWywolujeOdbiornikBleduPonownie() {
        ExceptionHandler handler = new ExceptionHandler();
        List<Throwable> zgloszone = new ArrayList<>();
        handler.ustawOdbiornikBledu(zgloszone::add);
        RuntimeException stanu = new IllegalStateException("inna-klasa-stanu-" + System.nanoTime());
        RuntimeException argumentu = new IllegalArgumentException("inna-klasa-argumentu-" + System.nanoTime());

        handler.uncaughtException(new Thread(() -> { }, "watek-inna-1"), stanu);
        handler.uncaughtException(new Thread(() -> { }, "watek-inna-2"), argumentu);

        assertThat(zgloszone)
                .as("Wyjątek innej klasy powinien wywołać odbiornik dialogu niezależnie od tłumienia poprzedniej klasy")
                .containsExactly(stanu, argumentu);
    }

    @Test
    void wyjatkiZPrzyciskowFxmlSaRozpakowaneITlumioneWedlugPrawdziwejKlasy() {
        ExceptionHandler handler = new ExceptionHandler();
        List<String> statusy = new ArrayList<>();
        List<Throwable> zgloszone = new ArrayList<>();
        handler.ustawOdbiornikKomunikatow(statusy::add);
        handler.ustawOdbiornikBledu(zgloszone::add);
        RuntimeException stanu = new IllegalStateException("przycisk-stanu-" + System.nanoTime());
        RuntimeException argumentu = new IllegalArgumentException("przycisk-argumentu-" + System.nanoTime());

        // Taki sam układ warstw tworzy FXMLLoader dla wyjątku z metody onAction="#...".
        handler.uncaughtException(new Thread(() -> { }, "watek-przycisk-1"),
                new RuntimeException(new InvocationTargetException(stanu)));
        handler.uncaughtException(new Thread(() -> { }, "watek-przycisk-2"),
                new RuntimeException(new InvocationTargetException(argumentu)));

        assertThat(statusy)
                .as("Pasek statusu pokazuje klasę opakowania FXMLLoadera zamiast prawdziwego błędu")
                .containsExactly("Błąd: IllegalStateException", "Błąd: IllegalArgumentException");
        assertThat(zgloszone)
                .as("Dialog powinien dostać prawdziwe wyjątki, po jednym na klasę — opakowanie FXMLLoadera"
                        + " nie może tłumić różnych błędów z przycisków jako jednej klasy")
                .containsExactly(stanu, argumentu);
    }

    @Test
    void wyjatekPrzedRejestracjaOdbiornikaNieTlumiDialoguDlaTejKlasy() {
        ExceptionHandler handler = new ExceptionHandler();
        RuntimeException przedRejestracja = new IllegalStateException("przed-rejestracja-" + System.nanoTime());
        RuntimeException poRejestracji = new IllegalStateException("po-rejestracji-" + System.nanoTime());

        // Pierwszy wyjątek pada, zanim jest komu pokazać dialog — użytkownik go nie zobaczył.
        handler.uncaughtException(new Thread(() -> { }, "watek-przed-rejestracja"), przedRejestracja);
        List<Throwable> zgloszone = new ArrayList<>();
        handler.ustawOdbiornikBledu(zgloszone::add);
        handler.uncaughtException(new Thread(() -> { }, "watek-po-rejestracji"), poRejestracji);

        assertThat(zgloszone)
                .as("Wyjątek tej samej klasy po rejestracji odbiornika nie wywołał dialogu — klasa została"
                        + " wytłumiona przez wystąpienie, którego użytkownik nie widział")
                .containsExactly(poRejestracji);
    }

    @Test
    void awariaZgloszonaPrzedRejestracjaOdbiornikowJestZbuforowanaIWypchnietaPrzyRejestracji() {
        ExceptionHandler handler = new ExceptionHandler();
        String komunikat = "awaria-logowania-bufor-" + System.nanoTime();

        // Zgłoszenie PRZED rejestracją odbiorników — dokładnie sytuacja z MySmaugApplication.init(),
        // gdzie test zapisywalności działa, zanim scena JavaFX (a więc i odbiorniki) w ogóle istnieje.
        handler.zglosAwarieLogowania(komunikat);

        List<String> statusy = new ArrayList<>();
        List<Throwable> bledy = new ArrayList<>();
        handler.ustawOdbiornikKomunikatow(statusy::add);
        handler.ustawOdbiornikBledu(bledy::add);

        assertThat(statusy)
                .as("Zbuforowana awaria logowania powinna trafić do odbiornika statusu zaraz po jego rejestracji")
                .containsExactly(komunikat);
        assertThat(bledy)
                .as("Zbuforowana awaria logowania powinna wywołać odbiornik dialogu zaraz po jego rejestracji")
                .hasSize(1);
    }

    @Test
    void awariaZgloszonaGdyOdbiornikiJuzZarejestrowaneTrafiaNatychmiastBezBuforowania() {
        ExceptionHandler handler = new ExceptionHandler();
        List<String> statusy = new ArrayList<>();
        List<Throwable> bledy = new ArrayList<>();
        handler.ustawOdbiornikKomunikatow(statusy::add);
        handler.ustawOdbiornikBledu(bledy::add);
        String komunikat = "awaria-logowania-natychmiast-" + System.nanoTime();

        handler.zglosAwarieLogowania(komunikat);

        assertThat(statusy)
                .as("Awaria zgłoszona przy już zarejestrowanym odbiorniku statusu powinna trafić do niego od razu")
                .containsExactly(komunikat);
        assertThat(bledy)
                .as("Awaria zgłoszona przy już zarejestrowanym odbiorniku dialogu powinna trafić do niego od razu")
                .hasSize(1);
    }

    @Test
    void zresetujDlaTestuCzysciTlumienieIOdbiorniki() {
        ExceptionHandler handler = new ExceptionHandler();
        List<Throwable> zgloszone = new ArrayList<>();
        handler.ustawOdbiornikBledu(zgloszone::add);
        RuntimeException wyjatek = new IllegalStateException("reset-" + System.nanoTime());
        handler.uncaughtException(new Thread(() -> { }, "watek-reset-1"), wyjatek);

        handler.zresetujDlaTestu();
        handler.ustawOdbiornikBledu(zgloszone::add);
        handler.uncaughtException(new Thread(() -> { }, "watek-reset-2"), wyjatek);

        assertThat(zgloszone)
                .as("Po zresetujDlaTestu() ta sama klasa wyjątku powinna znów wywołać odbiornik dialogu"
                        + " — tłumienie sprzed resetu nie powinno przetrwać")
                .hasSize(2);
    }
}
