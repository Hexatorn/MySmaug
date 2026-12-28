package hexatorn.mysmaug.logging;

import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.DialogPane;
import javafx.scene.control.TextArea;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.Path;

/**
 * Dialog błędu — prezentuje nieobsłużony wyjątek użytkownikowi ze zwijaną
 * treścią zawierającą pełny stacktrace (do zaznaczenia i skopiowania) oraz ścieżką
 * pliku logu, jedynego miejsca z pełną historią.
 *
 * <p>{@link #zbuduj} jest czystą metodą budującą — nie pokazuje okna, żeby dało się ją
 * przetestować bez interakcji z ekranem. {@link #pokaz} dokłada
 * pokazanie na wątku JavaFX, wymagane niezależnie od tego, z jakiego wątku wołany jest
 * handler wyjątków.
 */
public final class ErrorDialog {

    private ErrorDialog() {
    }

    public static Alert zbuduj(Throwable wyjatek, Path plikLogu, Scene glownaScena) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle("Błąd aplikacji");
        // Komunikat wyjątku, gdy jest — niesie konkret (np. "nie udało się przygotować pliku logu
        // w ..."), którego generyczna nazwa klasy nie mówi. Fallback na starą, ogólną treść tylko
        // gdy wyjątek naprawdę nie ma komunikatu (sama nazwa klasy, np. "Failure", nie mówi nic
        // o przyczynie).
        String komunikatWyjatku = wyjatek.getMessage();
        alert.setHeaderText(komunikatWyjatku != null && !komunikatWyjatku.isBlank()
                ? komunikatWyjatku
                : "Wystąpił nieoczekiwany błąd: " + wyjatek.getClass().getSimpleName());
        // Dla zwykłego wyjątku logowanie działa normalnie, więc obietnica "pełny zapis w pliku logu"
        // jest prawdziwa. Dla LoggingState.Failure — to WŁAŚNIE zapis do pliku logu nie działa —
        // ta sama obietnica byłaby fałszywa: treść musi być uczciwa,
        // bez zapewniania o czymś, czego dialog sam jest zaprzeczeniem.
        alert.setContentText(wyjatek instanceof LoggingState.Failure
                ? "Ścieżka pliku logu: " + plikLogu.toAbsolutePath()
                        + ". Zapis do niego może być niepełny albo się nie udać."
                : "Pełny zapis zdarzenia znajduje się w pliku logu: " + plikLogu.toAbsolutePath());

        TextArea obszarStacktrace = new TextArea(stacktraceJakoTekst(wyjatek));
        obszarStacktrace.setId("stacktrace-area");
        obszarStacktrace.setEditable(false);
        obszarStacktrace.setWrapText(false);
        DialogPane panelDialogu = alert.getDialogPane();
        panelDialogu.setExpandableContent(obszarStacktrace);

        // Alert ma WŁASNĄ, odrębną scenę — bez tego kopiowania dialog nie widzi ani styles.css,
        // ani klasy motywu nałożonej przez ThemeManager na root głównej sceny, i renderuje się
        // zawsze jak Jasny. main-view.fxml podpina styles.css atrybutem
        // stylesheets na ELEMENCIE ROOTA (Parent.getStylesheets()), nie na scenie — stąd kopiowanie
        // z OBU list: Scene.getStylesheets() (gdyby ktoś kiedyś dopiął coś na poziomie sceny) i
        // Parent.getStylesheets() korzenia (rzeczywiste źródło w tej aplikacji).
        panelDialogu.getStylesheets().addAll(glownaScena.getStylesheets());
        panelDialogu.getStylesheets().addAll(glownaScena.getRoot().getStylesheets());
        glownaScena.getRoot().getStyleClass().stream()
                .filter(klasa -> klasa.startsWith("theme-"))
                .forEach(panelDialogu.getStyleClass()::add);
        return alert;
    }

    /** Pokazuje dialog na wątku JavaFX; bezpieczne do wołania z dowolnego wątku. */
    public static void pokaz(Throwable wyjatek, Path plikLogu, Scene glownaScena) {
        if (Platform.isFxApplicationThread()) {
            zbuduj(wyjatek, plikLogu, glownaScena).show();
        } else {
            Platform.runLater(() -> zbuduj(wyjatek, plikLogu, glownaScena).show());
        }
    }

    private static String stacktraceJakoTekst(Throwable wyjatek) {
        StringWriter zapis = new StringWriter();
        wyjatek.printStackTrace(new PrintWriter(zapis));
        return zapis.toString();
    }
}