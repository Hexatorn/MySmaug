package hexatorn.mysmaug.logging;

import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.TextArea;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.Path;

/**
 * Dialog błędu (Faza 6) — prezentuje nieobsłużony wyjątek użytkownikowi ze zwijaną
 * treścią zawierającą pełny stacktrace (do zaznaczenia i skopiowania) oraz ścieżką
 * pliku logu, jedynego miejsca z pełną historią.
 *
 * <p>{@link #zbuduj} jest czystą metodą budującą — nie pokazuje okna, żeby dało się ją
 * przetestować bez interakcji z ekranem (patrz aneks Fazy 6). {@link #pokaz} dokłada
 * pokazanie na wątku JavaFX, wymagane niezależnie od tego, z jakiego wątku wołany jest
 * handler wyjątków.
 */
public final class ErrorDialog {

    private ErrorDialog() {
    }

    public static Alert zbuduj(Throwable wyjatek, Path plikLogu, Scene glownaScena) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle("Błąd aplikacji");
        alert.setHeaderText("Wystąpił nieoczekiwany błąd: " + wyjatek.getClass().getSimpleName());
        alert.setContentText("Pełny zapis zdarzenia znajduje się w pliku logu: "
                + plikLogu.toAbsolutePath());

        TextArea obszarStacktrace = new TextArea(stacktraceJakoTekst(wyjatek));
        obszarStacktrace.setId("stacktrace-area");
        obszarStacktrace.setEditable(false);
        obszarStacktrace.setWrapText(false);
        alert.getDialogPane().setExpandableContent(obszarStacktrace);

        // Alert ma WŁASNĄ, odrębną scenę — bez tego kopiowania dialog nie widzi ani styles.css,
        // ani klasy motywu nałożonej przez ThemeManager na root głównej sceny, i renderuje się
        // zawsze jak Jasny (patrz aneks Fazy 6). main-view.fxml podpina styles.css atrybutem
        // stylesheets na ELEMENCIE ROOTA (Parent.getStylesheets()), nie na scenie — stąd kopiowanie
        // z OBU list: Scene.getStylesheets() (gdyby ktoś kiedyś dopiął coś na poziomie sceny) i
        // Parent.getStylesheets() korzenia (rzeczywiste źródło w tej aplikacji).
        alert.getDialogPane().getStylesheets().addAll(glownaScena.getStylesheets());
        alert.getDialogPane().getStylesheets().addAll(glownaScena.getRoot().getStylesheets());
        glownaScena.getRoot().getStyleClass().stream()
                .filter(klasa -> klasa.startsWith("theme-"))
                .forEach(alert.getDialogPane().getStyleClass()::add);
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