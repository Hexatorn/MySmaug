package hexatorn.mysmaug.controller;

import hexatorn.mysmaug.app.MySmaugApplication;
import hexatorn.mysmaug.logging.ErrorDialog;
import hexatorn.mysmaug.logging.ExceptionHandler;
import hexatorn.mysmaug.logging.LoggingState;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.layout.BorderPane;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.testfx.api.FxRobot;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.framework.junit5.Start;
import org.testfx.util.WaitForAsyncUtils;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Testy głównego okna — pokrywają jedyną realną logikę, jaką dziś ma: leniwe ładowanie widoków
 * i przełączanie sekcji, pasek statusu na dole głównego okna, oraz budowę
 * dialogu błędu {@link ErrorDialog} — bez pokazywania okna. Celują
 * w ryzyko „cicha regresja GUI: ekran przestaje się ładować po zmianie, wykryte tygodnie później".
 *
 * <p>Scena budowana przez {@link MySmaugApplication#createMainWindowScene()}, czyli tę samą metodę,
 * której używa produkcja. Test omijający ten punkt pobiegłby inną ścieżką — bez wstrzykniętego
 * ThemeManagera — i przegapiłby klasę błędów, które trafiają do użytkownika.
 *
 * <p>Wymaga realnego ekranu; robot przejmuje kursor. Stąd {@code @Tag("ui")}.
 */
@Tag("ui")
@ExtendWith(ApplicationExtension.class)
class MainWindowTest {

    private static final String KLASA_AKTYWNEGO = "nav-button-active";

    private static final String ROOT = "#root";
    private static final String WPROWADZANIE = "#btnWprowadzanie";
    private static final String PODSUMOWANIA = "#btnPodsumowania";
    private static final String USTAWIENIA = "#btnUstawienia";
    private static final String STATUS = "#lblStatus";
    private static final String KLASA_BLEDU = "status-message-error";

    @BeforeAll
    static void wyciszZrzutyTestFx() {
        // TestFX domyślnie drukuje na stdout każdy wyjątek z wątku JavaFX, w trzech opakowaniach
        // i w pełnej długości, zanim test zdąży zareagować. Odkąd klik() sam go wyjmuje i zgłasza
        // jako porażkę, ten zrzut jest duplikatem — a przy tym spycha właściwy komunikat na środek
        // wyjścia builda, gdzie nikt go nie znajdzie.
        WaitForAsyncUtils.printException = false;
    }

    /**
     * Izolacja testów: {@code HANDLER_WYJATKOW} w
     * {@code MySmaugApplication} to jedna, dzielona {@code static} instancja — bez resetu tłumienie
     * i odbiorniki zarejestrowane przez jeden test (albo przez {@code @Start} tego samego testu)
     * mogłyby przeciekać do kolejnego.
     */
    @BeforeEach
    @AfterEach
    void zresetujHandlerWyjatkow() {
        MySmaugApplication.handlerWyjatkow().zresetujDlaTestu();
    }

    /**
     * Strażnik izolacji testów UI: żaden test nie może zostawić otwartego okna dialogowego, bo
     * przykryłoby ono okno następnego testu i przejęło kliknięcia robota. Strażnik najpierw zamyka
     * znalezione dialogi, a dopiero potem zgłasza porażkę, żeby jeden wyciek nie psuł kolejnych
     * testów.
     */
    @AfterEach
    void zadenDialogNieZostajeOtwarty(FxRobot robot) {
        WaitForAsyncUtils.waitForFxEvents();
        List<String> pozostawione = new ArrayList<>();
        robot.interact(() -> otwarteDialogi().forEach(okno -> {
            pozostawione.add(((DialogPane) okno.getScene().getRoot()).getHeaderText());
            okno.hide();
        }));

        assertThat(pozostawione)
                .as("Test zostawił otwarty dialog (na liście nagłówki) — powinien go sprawdzić i zamknąć")
                .isEmpty();
    }

    @Start
    void start(Stage stage) throws IOException {
        MySmaugApplication.configureStage(stage, MySmaugApplication.createMainWindowScene());
        stage.show();
        // Robot klika w to, co jest na wierzchu ekranu — okno zasłonięte przez inne oddaje mu
        // kliknięcia i test pada, mimo że kod jest poprawny.
        stage.toFront();
    }

    @Test
    void oknoGlowneWstajeZDomyslnaSekcjaWCentrum(FxRobot robot) {
        assertThat(root(robot).getCenter())
                .as("Główne okno wstało, ale środek jest pusty — initialize() nie pokazało domyślnej sekcji")
                .isNotNull();
        assertThat(przycisk(robot, WPROWADZANIE).getStyleClass())
                .as("Domyślna sekcja powinna być oznaczona jako aktywna")
                .contains(KLASA_AKTYWNEGO);
    }

    @Test
    void przelaczanieSekcjiPodmieniaWidokIPrzenosiKlaseAktywnego(FxRobot robot) {
        BorderPane root = root(robot);
        Node widokWprowadzania = root.getCenter();

        klik(robot, PODSUMOWANIA);
        Node widokPodsumowan = root.getCenter();
        assertThat(widokPodsumowan)
                .as("Klik w Podsumowania nie podmienił widoku w centrum")
                .isNotSameAs(widokWprowadzania);
        assertThat(przycisk(robot, PODSUMOWANIA).getStyleClass())
                .as("Kliknięty przycisk nie dostał klasy aktywnego")
                .contains(KLASA_AKTYWNEGO);
        assertThat(przycisk(robot, WPROWADZANIE).getStyleClass())
                .as("Poprzedni przycisk nie stracił klasy aktywnego")
                .doesNotContain(KLASA_AKTYWNEGO);

        klik(robot, USTAWIENIA);
        assertThat(root.getCenter())
                .as("Klik w Ustawienia nie podmienił widoku w centrum")
                .isNotSameAs(widokPodsumowan);
        assertThat(przycisk(robot, USTAWIENIA).getStyleClass())
                .as("Klasa aktywnego nie przeszła na Ustawienia")
                .contains(KLASA_AKTYWNEGO);
        assertThat(przycisk(robot, PODSUMOWANIA).getStyleClass())
                .as("Podsumowania powinny stracić klasę aktywnego")
                .doesNotContain(KLASA_AKTYWNEGO);

        // Powrót na odwiedzoną sekcję: porównanie tożsamości, nie równości — ten sam obiekt
        // dowodzi, że widok wyszedł z viewCache, a nie został załadowany po raz drugi.
        klik(robot, WPROWADZANIE);
        assertThat(root.getCenter())
                .as("Powrót na odwiedzoną sekcję załadował widok od nowa zamiast wziąć go z cache")
                .isSameAs(widokWprowadzania);
    }

    @Test
    void bladWypchnietyNaBelkeDostajeOdrebnaKlaseCss(FxRobot robot) {
        String komunikat = "awaria-testowa-" + System.nanoTime();

        robot.interact(() -> controller(robot).pokazBlad(komunikat));
        WaitForAsyncUtils.waitForFxEvents();

        Label status = etykietaStatusu(robot);
        assertThat(status.getText())
                .as("Komunikat błędu wypchnięty przez kontroler nie pojawił się na pasku statusu")
                .isEqualTo(komunikat);
        assertThat(status.getStyleClass())
                .as("Komunikat błędu nie dostał odrębnej klasy CSS odróżniającej go od zwykłego statusu")
                .contains(KLASA_BLEDU);
    }

    @Test
    void zwyklyKomunikatNaBelceNieDostajeKlasyBledu(FxRobot robot) {
        String komunikat = "status-testowy-" + System.nanoTime();

        robot.interact(() -> controller(robot).pokazStatus(komunikat));
        WaitForAsyncUtils.waitForFxEvents();

        Label status = etykietaStatusu(robot);
        assertThat(status.getText())
                .as("Zwykły komunikat wypchnięty przez kontroler nie pojawił się na pasku statusu")
                .isEqualTo(komunikat);
        assertThat(status.getStyleClass())
                .as("Zwykły komunikat nie powinien nieść klasy CSS zarezerwowanej dla błędów")
                .doesNotContain(KLASA_BLEDU);
    }

    @Test
    void komunikatInformacyjnyNiePrzykrywaAktywnegoBledu(FxRobot robot) {
        String blad = "awaria-priorytet-" + System.nanoTime();
        String status = "status-po-bledzie-" + System.nanoTime();

        robot.interact(() -> controller(robot).pokazBlad(blad));
        WaitForAsyncUtils.waitForFxEvents();
        robot.interact(() -> controller(robot).pokazStatus(status));
        WaitForAsyncUtils.waitForFxEvents();

        assertThat(etykietaStatusu(robot).getText())
                .as("Komunikat informacyjny nadpisał aktywny błąd na pasku statusu")
                .isEqualTo(blad);
    }

    @Test
    void kolejnyBladPodczasAktywnegoDostajeLicznikWczesniejszych(FxRobot robot) {
        String pierwszy = "awaria-pierwsza-" + System.nanoTime();
        String drugi = "awaria-druga-" + System.nanoTime();

        robot.interact(() -> controller(robot).pokazBlad(pierwszy));
        WaitForAsyncUtils.waitForFxEvents();
        robot.interact(() -> controller(robot).pokazBlad(drugi));
        WaitForAsyncUtils.waitForFxEvents();

        assertThat(etykietaStatusu(robot).getText())
                .as("Drugi błąd podczas aktywnego pierwszego nie pokazał najnowszego komunikatu z licznikiem stłumionych")
                .isEqualTo(drugi + " (+1 wcześniejszych)");
    }

    @Test
    void awariaLogowaniaZbuforowanaPrzedZmontowaniemGlownegoOknaTrafiaNaBelkePoZmontowaniu(FxRobot robot) {
        // Symulacja realnego startu: MySmaugApplication.init() zgłasza awarię z testu zapisywalności,
        // zanim scena JavaFX (a więc i odbiorniki HANDLER_WYJATKOW) w ogóle istnieje — @BeforeEach
        // już zresetował odbiorniki zarejestrowane przez @Start, więc jesteśmy dokładnie w tym stanie.
        String komunikat = "awaria-logowania-bufor-" + System.nanoTime();
        ExceptionHandler handler = MySmaugApplication.handlerWyjatkow();

        Scene[] nowaScena = new Scene[1];
        robot.interact(() -> {
            handler.zglosAwarieLogowania(komunikat);
            try {
                nowaScena[0] = MySmaugApplication.createMainWindowScene();
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
        WaitForAsyncUtils.waitForFxEvents();

        Label status = (Label) nowaScena[0].lookup("#lblStatus");
        assertThat(status.getText())
                .as("Awaria logowania zbuforowana przed zmontowaniem głównego okna nie trafiła na pasek statusu po jego zbudowaniu")
                .isEqualTo(komunikat);
        assertThat(status.getStyleClass())
                .as("Awaria logowania na belce powinna dostać tę samą klasę CSS co inne błędy")
                .contains(KLASA_BLEDU);

        // Ta sama rejestracja odbiorników otwiera też dialog — sprawdzamy go i zamykamy, żeby nie
        // został na ekranie dla następnego testu.
        List<String> naglowkiDialogow = new ArrayList<>();
        robot.interact(() -> otwarteDialogi().forEach(okno -> {
            naglowkiDialogow.add(((DialogPane) okno.getScene().getRoot()).getHeaderText());
            okno.hide();
        }));
        assertThat(naglowkiDialogow)
                .as("Awaria logowania zbuforowana przed zmontowaniem głównego okna nie otworzyła dokładnie"
                        + " jednego dialogu ze swoim komunikatem w nagłówku")
                .containsExactly(komunikat);
    }

    @Test
    void brakZbuforowanejAwariiLogowaniaZostawiaBelkeStatusuMilczaca(FxRobot robot) {
        Scene[] nowaScena = new Scene[1];
        robot.interact(() -> {
            try {
                nowaScena[0] = MySmaugApplication.createMainWindowScene();
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
        WaitForAsyncUtils.waitForFxEvents();

        Label status = (Label) nowaScena[0].lookup("#lblStatus");
        assertThat(status.getText())
                .as("Bez zbuforowanej awarii pasek statusu powinien pozostać pusty po zmontowaniu głównego okna")
                .isBlank();
    }

    @Test
    void dialogBleduZawieraKomunikatSciezkeLoguIStacktrace(FxRobot robot) {
        Path plikLogu = Path.of("log", "mysmaug.log");
        String komunikatWyjatku = "awaria-dialogu-" + System.nanoTime();
        IllegalStateException wyjatek = new IllegalStateException(komunikatWyjatku);

        Alert[] wynik = new Alert[1];
        robot.interact(() -> wynik[0] = ErrorDialog.zbuduj(wyjatek, plikLogu, root(robot).getScene()));

        Alert dialog = wynik[0];
        assertThat(dialog.getAlertType())
                .as("Dialog błędu powinien być typu ERROR")
                .isEqualTo(Alert.AlertType.ERROR);
        assertThat(dialog.getContentText())
                .as("Treść dialogu nie wskazuje ścieżki pliku logu")
                .contains(plikLogu.toAbsolutePath().toString());

        Node stacktraceNode = dialog.getDialogPane().getExpandableContent().lookup("#stacktrace-area");
        assertThat(stacktraceNode)
                .as("Brak pola ze stacktrace'em w treści rozszerzonej dialogu")
                .isInstanceOf(TextArea.class);
        assertThat(((TextArea) stacktraceNode).getText())
                .as("Stacktrace w dialogu nie zawiera nazwy klasy wyjątku")
                .contains(IllegalStateException.class.getName())
                .as("Stacktrace w dialogu nie zawiera komunikatu wyjątku")
                .contains(komunikatWyjatku);
    }

    @Test
    void dialogBleduPokazujeKomunikatWyjatkuWNaglowkuGdyDostepny(FxRobot robot) {
        // Zgłoszone przez usera: "Wystąpił nieoczekiwany błąd: Failure" nie mówi nic o przyczynie.
        // Nagłówek ma pokazywać SAM komunikat wyjątku, gdy jest — to on niesie konkret
        // (np. "nie udało się przygotować pliku logu w ..."), nie generyczna nazwa klasy.
        String komunikat = "nie udalo sie przygotowac pliku logu w log/mysmaug.log: " + System.nanoTime();
        LoggingState.Failure wyjatek = new LoggingState.Failure(komunikat);

        Alert[] wynik = new Alert[1];
        robot.interact(() -> wynik[0] = ErrorDialog.zbuduj(wyjatek, Path.of("log", "mysmaug.log"), root(robot).getScene()));

        assertThat(wynik[0].getHeaderText())
                .as("Nagłówek dialogu powinien pokazywać komunikat wyjątku wprost, nie generyczną nazwę klasy"
                        + " — użytkownik nie powinien musieć rozwijać stacktrace'u, żeby poznać przyczynę")
                .isEqualTo(komunikat);
    }

    @Test
    void dialogAwariiLogowaniaNieObiecujePelnegoZapisuWPlikuLogu(FxRobot robot) {
        // Zgłoszone przez usera: "Pełny zapis zdarzenia znajduje się w pliku logu" to obietnica,
        // która przy TEJ AKURAT awarii (log nie da się zapisać) może być fałszywa — zapis może się
        // udać częściowo (jeśli problem dotyczy tylko katalogu, a istniejący plik nadal jest
        // zapisywalny) albo wcale. Dla LoggingState.Failure treść nie może kłamać.
        LoggingState.Failure wyjatek = new LoggingState.Failure("Brak praw zapisu do katalogu logów lub pliku"
                + " logu (log/mysmaug.log).");
        Path plikLogu = Path.of("log", "mysmaug.log");

        Alert[] wynik = new Alert[1];
        robot.interact(() -> wynik[0] = ErrorDialog.zbuduj(wyjatek, plikLogu, root(robot).getScene()));

        assertThat(wynik[0].getContentText())
                .as("Treść dialogu dla awarii logowania nie może obiecywać pełnego zapisu w pliku logu"
                        + " — to może być nieprawda właśnie wtedy, gdy ten dialog się pokazuje")
                .doesNotContain("Pełny zapis zdarzenia znajduje się w pliku logu")
                .contains(plikLogu.toAbsolutePath().toString());
    }

    @Test
    void dialogBleduUzywaOgolnegoNaglowkaGdyWyjatekBezKomunikatu(FxRobot robot) {
        RuntimeException wyjatek = new IllegalStateException();

        Alert[] wynik = new Alert[1];
        robot.interact(() -> wynik[0] = ErrorDialog.zbuduj(wyjatek, Path.of("log", "mysmaug.log"), root(robot).getScene()));

        assertThat(wynik[0].getHeaderText())
                .as("Bez komunikatu wyjątku nagłówek powinien wrócić do ogólnego formatu z nazwą klasy"
                        + " — inaczej byłby pusty i mówiłby jeszcze mniej niż dziś")
                .isEqualTo("Wystąpił nieoczekiwany błąd: " + IllegalStateException.class.getSimpleName());
    }

    // Na razie jedyne dodatkowe okno to Alert błędu. Jeśli w projekcie pojawią się kolejne
    // okna typu pop-up (własne Stage, inny Dialog), ten test warto wydzielić do generycznej
    // klasy testowej przyjmującej okno-pod-testem jako parametr (np. Supplier<Window> albo
    // sam DialogPane/Scene) — zamiast kopiować tę samą logikę porównania motywu za każdym
    // razem. Nieimplementowane świadomie — dziś jest tylko jedno takie okno, więc abstrakcja
    // byłaby przedwczesna.
    @Test
    void dialogBleduMaIdentycznyMotywJakOknoGlowne(FxRobot robot) {
        RuntimeException wyjatek = new IllegalStateException("awaria-motywu-" + System.nanoTime());
        String arkuszStylow = MySmaugApplication.class.getResource("/hexatorn/mysmaug/styles.css").toExternalForm();
        // Nazwa spoza znanej trójki (Jasny/Ciemny/Fioletowy) — celowo, żeby dowieść, że mechanizm
        // kopiuje KAŻDĄ klasę motywu po prefiksie, a nie działa na zaszytej liście trzech znanych
        // nazw. Test z literałem "theme-fioletowy" nie wykryłby regresji zawężającej filtr do
        // konkretnych nazw, dopóki fioletowy akurat by się na tej liście znalazł.
        String nieznanyMotyw = "theme-nieznany-" + System.nanoTime();

        Alert[] wynik = new Alert[1];
        List<String> motywOknaGlownego = new ArrayList<>();
        robot.interact(() -> {
            BorderPane korzenTestowy = new BorderPane();
            korzenTestowy.getStyleClass().add(nieznanyMotyw);
            // Arkusz na KORZENIU (Parent.getStylesheets()), nie na scenie — tak realnie wpina go
            // main-view.fxml przez atrybut stylesheets na elemencie roota. Scena testowa z
            // arkuszem na Scene.getStylesheets() nie odzwierciedlałaby produkcji i dałaby
            // fałszywą zieleń.
            korzenTestowy.getStylesheets().add(arkuszStylow);
            Scene scenaTestowa = new Scene(korzenTestowy);
            wynik[0] = ErrorDialog.zbuduj(wyjatek, Path.of("log", "mysmaug.log"), scenaTestowa);
            motywOknaGlownego.addAll(scenaTestowa.getRoot().getStyleClass().stream()
                    .filter(klasa -> klasa.startsWith("theme-"))
                    .toList());
        });

        Alert dialog = wynik[0];
        List<String> motywDialogu = dialog.getDialogPane().getStyleClass().stream()
                .filter(klasa -> klasa.startsWith("theme-"))
                .toList();
        assertThat(motywDialogu)
                .as("Motyw okna błędu rozjechał się z motywem okna głównego — dialog powinien zawsze"
                        + " nieść dokładnie ten sam zestaw klas motywu co scena, z której powstał,"
                        + " niezależnie od tego, jak ten motyw się nazywa")
                .containsExactlyInAnyOrderElementsOf(motywOknaGlownego);
        assertThat(dialog.getDialogPane().getStylesheets())
                .as("Dialog błędu nie ma podpiętego arkusza stylów aplikacji — nadpisania motywu nie zadziałają")
                .contains(arkuszStylow);
    }

    /**
     * Widoczne okna, których korzeniem sceny jest {@link DialogPane}, czyli otwarte dialogi.
     * Zwraca kopię listy, więc zamykanie okien w trakcie przechodzenia po niej jest bezpieczne.
     * Wołać z wątku JavaFX.
     */
    private static List<Window> otwarteDialogi() {
        return Window.getWindows().stream()
                .filter(okno -> okno.getScene().getRoot() instanceof DialogPane)
                .toList();
    }

    private static BorderPane root(FxRobot robot) {
        return robot.lookup(ROOT).queryAs(BorderPane.class);
    }

    private static MainController controller(FxRobot robot) {
        return (MainController) root(robot).getScene().getUserData();
    }

    private static Label etykietaStatusu(FxRobot robot) {
        return robot.lookup(STATUS).queryAs(Label.class);
    }

    private static Button przycisk(FxRobot robot, String fxId) {
        return robot.lookup(fxId).queryAs(Button.class);
    }

    /** Klik plus bariera na kolejkę zdarzeń JavaFX — bez niej asercja może wyprzedzić handler. */
    private static void klik(FxRobot robot, String fxId) {
        robot.clickOn(fxId);
        WaitForAsyncUtils.waitForFxEvents();
        // Wyjątek rzucony w handlerze leci na wątku JavaFX i nigdy nie dociera do wątku testu —
        // TestFX odkłada go na własny stos. Bez tego wyciągnięcia test padłby dopiero na dalszej
        // asercji, mówiąc „widok się nie podmienił" i przemilczając powód.
        try {
            WaitForAsyncUtils.checkException();
        } catch (Throwable wyjatekZWatkuFx) {
            throw new AssertionError(
                    "Klik w " + fxId + " nie doszedł do skutku: " + przyczynaZrodlowa(wyjatekZWatkuFx),
                    wyjatekZWatkuFx);
        }
    }

    /**
     * Schodzi po łańcuchu przyczyn do korzenia. Warstwy pośrednie (InvocationTargetException,
     * opakowania FXMLLoadera) nic nie mówią — komunikat, który wskazuje winowajcę, siedzi na dnie.
     */
    private static Throwable przyczynaZrodlowa(Throwable wyjatek) {
        Throwable korzen = wyjatek;
        while (korzen.getCause() != null && korzen.getCause() != korzen) {
            korzen = korzen.getCause();
        }
        return korzen;
    }
}