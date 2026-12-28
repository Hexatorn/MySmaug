package hexatorn.mysmaug.app;

import hexatorn.mysmaug.controller.MainController;
import hexatorn.mysmaug.logging.Diagnostics;
import hexatorn.mysmaug.logging.ErrorDialog;
import hexatorn.mysmaug.logging.ExceptionHandler;
import hexatorn.mysmaug.logging.LogRotation;
import hexatorn.mysmaug.logging.LoggingState;
import hexatorn.mysmaug.tools.ThemeManager;
import hexatorn.mysmaug.tools.WindowResizeHelper;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.URL;
import java.nio.file.Path;
import java.util.Objects;

public class MySmaugApplication extends Application {

    private static final String FXML_MAIN_WINDOW = "/hexatorn/mysmaug/controller/main-view.fxml";
    private static final String IKONA_APLIKACJI = "/hexatorn/mysmaug/app-icon.png";
    private static final Path KATALOG_LOGOW = Path.of("log");
    private static final Path PLIK_LOGU = KATALOG_LOGOW.resolve("mysmaug.log");
    private static final double PROG_ROTACJI_MB = 1.0;
    private static final int LIMIT_ARCHIWALNYCH = 2;

    // Nie static-final z inline-inicjalizacją: LoggerFactory.getLogger(...) wiąże Logbacka i otwiera
    // plik logu w tym samym momencie. Pole musi zostać przypisane w init() PO rotacji
    // logu — inaczej rotacja próbowałaby przenieść plik, który appender ma już otwarty do zapisu.
    private Logger log;

    // Jedna instancja dla obu punktów wpięcia (domyślny handler JVM i handler wątku FX) — handler
    // trzyma tłumienie ze stanem per typ wyjątku, które musi być współdzielone między oboma wpięciami.
    // Statyczne, bo createMainWindowScene rejestruje na niej odbiornik komunikatów, a ta metoda
    // jest statyczna — współdzielona z testami widoku, które wołają ją bez instancji aplikacji.
    private static final ExceptionHandler HANDLER_WYJATKOW = new ExceptionHandler();

    /**
     * Dostęp do dzielonej instancji handlera wyjątków — wyłącznie dla testów:
     * {@code createMainWindowScene()} nadpisuje jej odbiorniki przy każdym wywołaniu, więc
     * testy wołające tę ścieżkę muszą mieć jak zresetować stan między przebiegami.
     */
    public static ExceptionHandler handlerWyjatkow() {
        return HANDLER_WYJATKOW;
    }

    /**
     * Tu startuje MySmaugApplication. Granica startu sesji — wołane przed toolkitem JavaFX,
     * w tym momencie nie ma jeszcze sceny. Pokrywa oba punkty wejścia (Launcher i javafx:run),
     * bo oba wołają launch(MySmaugApplication).
     */
    @Override
    public void init() {
        /*
         * Sprawdzenie praw zapisu do pliku/katalogu logów oraz rotacja plików logów (jeśli
         * rozmiar przekracza limit) muszą zostać wykonane przed uruchomieniem mechanizmu
         * logowania — bo gdy Logback otworzy plik logu do zapisu, nie da się go już przenieść
         * ani zmienić mu nazwy: nie można przenosić plików otwartych/z aktywnym uchwytem
         * (przynajmniej w Windows).
         *
         * Mechanizm logowania to SLF4J — interfejs komunikacji z właściwą biblioteką (silnikiem)
         * piszącą logi — oraz Logback jako ta właściwa biblioteka logowania.
         *
         * Logback jako taki nie występuje wprost w kodzie — jest zadeklarowany w module-info.java;
         * na tej podstawie SLF4J wiąże się z Logbackiem, który następnie wczytuje własną
         * konfigurację z logback.xml.
         */
        LoggingState.Result wynikSprawdzenia = LoggingState.testZapisywalnosc(KATALOG_LOGOW, PLIK_LOGU);
        // TODO: LogRotation może rzucić DateTimeParseException (to nie IOException, więc nie zostanie
        //  połknięty) dla nazwy pasującej do regexa archiwum, ale z niepoprawną datą (np.
        //  mysmaug-99999999_999999.log), co przerwałoby init(). Najpierw stały test w LoggingTest,
        //  który rozstrzygnie, czy formatter takiej nazwy nie przyjmie, potem zaostrzyć regex.
        LogRotation.obrocJesliZaDuzy(PLIK_LOGU, PROG_ROTACJI_MB, LIMIT_ARCHIWALNYCH);
        log = LoggerFactory.getLogger(MySmaugApplication.class);
        Diagnostics.zalogujNaglowekStartowy(log);
        if (!wynikSprawdzenia.zapisywalny()) {
            // Bufor w HANDLER_WYJATKOW — scena JavaFX jeszcze nie istnieje, więc komunikat
            // czeka na najbliższą rejestrację odbiorników w createMainWindowScene() (wywołane z start()).
            // wynikSprawdzenia.przyczyna() jest już gotowym, czytelnym komunikatem ze ścieżką (LoggingState) —
            // bez dublowania jej tutaj.
            HANDLER_WYJATKOW.zglosAwarieLogowania(wynikSprawdzenia.przyczyna());
        }
        // Pokrywa wątki bez własnego handlera, na obu punktach wejścia (Launcher i javafx:run) —
        // patrz też jawne wpięcie na wątku FX Application Thread w start().
        Thread.setDefaultUncaughtExceptionHandler(HANDLER_WYJATKOW);
    }

    @Override
    public void start(Stage stage) throws IOException {
        // JavaFX obsługuje wyjątki z kolejki zdarzeń własną ścieżką i domyślny handler z init()
        // nie zawsze go łapie — jawne wpięcie na samym wątku FX Application Thread, na którym
        // faktycznie teraz jesteśmy (init() biegnie wcześniej, na osobnym wątku JavaFX-Launcher,
        // zanim ten wątek w ogóle powstanie).
        Thread.currentThread().setUncaughtExceptionHandler(HANDLER_WYJATKOW);
        configureStage(stage, createMainWindowScene());
        stage.show();
    }

    /**
     * Składa scenę głównego okna: wczytuje main-view.fxml i wstrzykuje ThemeManager do kontrolera.
     * Wołane przez start() oraz przez testy widoku, żeby jedne i drugie szły tą samą ścieżką.
     */
    public static Scene createMainWindowScene() throws IOException {
        URL fxmlUrl = Objects.requireNonNull(
                MySmaugApplication.class.getResource(FXML_MAIN_WINDOW),
                "Brak zasobu FXML: " + FXML_MAIN_WINDOW);
        FXMLLoader fxmlLoader = new FXMLLoader(fxmlUrl);
        Scene scene = new Scene(fxmlLoader.load(), 900, 600);
        // Motyw (AtlantaFX light/dark) wstrzykiwany do kontrolera — ThemeManager nakłada
        // user-agent stylesheet i pilnuje auto light/dark wg motywu OS.
        MainController controller = fxmlLoader.getController();
        controller.setThemeManager(new ThemeManager(scene));
        // Odkładamy referencję do kontrolera na scenie — jedyny punkt, w którym testy widoku
        // (i przyszli konsumenci paska statusu) mogą go pobrać bez duplikowania FXMLLoadera.
        // Scene ma wolne pole userData typu Object (podobne pole ma też każdy węzeł JavaFX).
        // JavaFX niczego w nim nie trzyma ani nie używa: to miejsce na dowolny obiekt, który
        // programista chce dołączyć do sceny. Tu trzymamy w nim MainController, do odczytu przez
        // scene.getUserData().
        //
        // TODO: odczyt z userData wymaga rzutowania bez sprawdzenia kompilatora i opiera się na
        //  umowie, że ktoś wpisał tam właśnie MainController. Dla jednego odbiorcy (MainWindowTest) to
        //  wystarcza. Gdy pojawią się kolejni, opakować dostęp w osobną metodę (np. statyczną
        //  w MySmaugApplication, zwracającą MainController dla danej sceny).
        scene.setUserData(controller);
        // Punkt podłączenia paska statusu: rejestrując odbiornik, dajemy handlerowi wyjątków
        // możliwość wypychania krótkich komunikatów na pasek statusu (zrobi to przy wyjątku lub
        // awarii logowania). Ten sam punkt obsługuje bufor awarii logowania, bez drugiego mechanizmu.
        // TODO: S-01 (first-transaction-persist) ma tym samym punktem podłączenia pokazać
        //  potwierdzenie zapisu transakcji. Po jego realizacji usunąć to odwołanie.
        // Odbiornik to implementacja Consumer<String> (funkcja „przyjmij tekst, nic nie zwracaj"):
        // referencja controller::pokazBlad znaczy, że gdy ExceptionHandler zawoła
        // odbiornik.accept(komunikat), wykona się controller.pokazBlad(komunikat).
        HANDLER_WYJATKOW.ustawOdbiornikKomunikatow(controller::pokazBlad);
        // Punkt podłączenia dialogu: ExceptionHandler decyduje CZY pokazać (tłumienie raz na typ),
        // ErrorDialog decyduje JAK pokazać. Wołane raz na typ wyjątku w sesji.
        //
        // Platform.runLater(...) tutaj jest CELOWE:
        // gdy odbiornik jest wołany od razu przy tej rejestracji (bufor niesie awarię
        // sprzed zmontowania głównego okna — patrz ExceptionHandler.zglosAwarieLogowania), dzieje się to
        // W TRAKCIE start(), PRZED stage.show(). Bez odroczenia Alert.show() wykonałby się pierwszy,
        // a zaraz po nim stage.show() pokazuje główne okno NA WIERZCHU, przykrywając dialog w
        // ułamku sekundy — z perspektywy użytkownika popup „nie pokazuje się" (widać tylko belkę,
        // bo jej aktualizacja i tak idzie przez Platform.runLater w MainController.pokazBlad).
        // Odroczenie o jeden pulse gwarantuje, że dialog pokazuje się PO stage.show(), więc zawsze
        // ląduje na wierzchu. Dla zwykłej ścieżki (realny wyjątek już po starcie) różnica
        // jest niezauważalna — okno główne już jest widoczne, więc kolejność i tak nie miała znaczenia.
        //
        // Odbiornik to implementacja Consumer<Throwable> (funkcja „przyjmij wyjątek, nic nie
        // zwracaj"): lambda poniżej znaczy, że gdy ExceptionHandler zawoła odbiornik.accept(wyjatek),
        // wykona się Platform.runLater(...) z ErrorDialog.pokaz(wyjatek, ...).
        HANDLER_WYJATKOW.ustawOdbiornikBledu(
                wyjatek -> Platform.runLater(() -> ErrorDialog.pokaz(wyjatek, PLIK_LOGU, scene))
        );
        return scene;
    }

    /**
     * Konfiguruje okno: własne chrome, tytuł, ikona, obsługa zmiany rozmiaru. Bez show() —
     * o momencie pokazania decyduje wołający. Testy widoku przechodzą tędy tak samo jak
     * produkcja, żeby okno w teście powstawało dokładnie tak, jak u użytkownika.
     */
    public static void configureStage(Stage stage, Scene scene) {
        // Zdejmuje systemową belkę tytułu i ramkę okna — własny pasek tytułu rysujemy w main-view.fxml.
        // Strażnik idempotencji: JavaFX zabrania zmiany stylu okna po pierwszym pokazaniu, a TestFX
        // wywołuje przygotowanie sceny osobno dla każdego testu na tym samym Stage'u.
        if (stage.getStyle() != StageStyle.UNDECORATED) {
            stage.initStyle(StageStyle.UNDECORATED);
        }
        stage.setTitle("MySmaug");
        // Ikona aplikacji opcjonalna — wczytujemy tylko, gdy plik istnieje.
        URL iconUrl = MySmaugApplication.class.getResource(IKONA_APLIKACJI);
        if (iconUrl != null) {
            stage.getIcons().add(new Image(iconUrl.toExternalForm()));
        }
        stage.setScene(scene);
        WindowResizeHelper.install(stage, scene);
    }

    /**
     * Granica końca sesji — JavaFX woła stop() przy każdym wyjściu przez Platform.exit(),
     * więc pokrywa obie dzisiejsze ścieżki zamknięcia (pasek tytułu i sidebar).
     */
    @Override
    public void stop() {
        Diagnostics.zalogujZakonczenieSesji(log);
    }
}
