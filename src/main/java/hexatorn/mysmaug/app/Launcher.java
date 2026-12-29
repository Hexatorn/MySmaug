package hexatorn.mysmaug.app;

import javafx.application.Application;

/**
 * Punkt wejścia z metodą {@code main}, który przekazuje start do {@link MySmaugApplication}.
 *
 * <p>Ta klasa nie może mieć statycznego loggera ani w inny sposób uruchamiać Logbacka. Logback od
 * razu otwiera plik logu, a rotacja tego pliku odbywa się dopiero w
 * {@code MySmaugApplication.init()} i na Windows nie przeniesie otwartego pliku. Testy tego nie
 * wychwycą, bo wołają {@code init()} z pominięciem tej klasy.
 */
public class Launcher {
    public static void main(String[] args) {
        Application.launch(MySmaugApplication.class, args);
    }
}
