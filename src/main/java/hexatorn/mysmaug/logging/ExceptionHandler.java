package hexatorn.mysmaug.logging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.InvocationTargetException;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * Handler nieobsłużonych wyjątków: wyjątek, który nie został obsłużony nigdzie po
 * drodze, trafia do logu zamiast ginąć na nieistniejącej w spakowanej aplikacji
 * konsoli. Prezentacja użytkownikowi odbywa się przez
 * zarejestrowane odbiorniki (pasek statusu, dialog).
 *
 * <p>SLF4J przyjmuje {@link Throwable} jako ostatni argument i sam rozwija pełny
 * stacktrace wraz z łańcuchem przyczyn ({@code Caused by:}), więc przyczyna źródłowa
 * trafia do logu bez dodatkowego kodu.
 *
 * <p>Rejestracja odbiorników jest opcjonalna i może przyjść później niż pierwszy
 * wyjątek — stąd sprawdzenie na {@code null} zamiast założenia, że konsument już istnieje.
 */
public final class ExceptionHandler implements Thread.UncaughtExceptionHandler {

    /**
     * Zwraca logger tej klasy, pobierany dopiero w chwili użycia.
     *
     * <p>Celowo nie jest to pole statyczne: {@code LoggerFactory.getLogger(...)} uruchamia
     * Logbacka, który od razu otwiera plik logu. {@code MySmaugApplication} tworzy instancję tej
     * klasy już przy swoim ładowaniu, czyli przed rotacją logu w {@code init()} — pole statyczne
     * otworzyłoby więc plik za wcześnie, a Windows nie pozwala przenieść otwartego pliku.
     */
    private static Logger log() {
        return LoggerFactory.getLogger(ExceptionHandler.class);
    }

    /**
     * Odbiornik krótkiego komunikatu o błędzie (np. paska statusu), {@code null} do czasu
     * rejestracji.
     *
     * <p>{@link Consumer} to interfejs JDK z jedną metodą {@code void accept(T)}: przyjmuje
     * wartość i coś z nią robi, nic nie zwracając. Ta klasa nie zna tego „czegoś". Woła tylko
     * {@code odbiornikKomunikatow.accept(komunikat)}, a to, co się wtedy wykona, podaje z zewnątrz
     * {@code MySmaugApplication.createMainWindowScene()} przez {@link #ustawOdbiornikKomunikatow}
     * (referencja do metody {@code MainController.pokazBlad}, która wpisuje tekst na pasek
     * statusu). Dzięki temu {@code ExceptionHandler} nie zależy od JavaFX.
     *
     * <p>Pomoc tymczasowa o lambdach: lambda ({@code tekst -> ...}) i referencja do metody
     * ({@code obiekt::metoda}) to zapis funkcji jako wartości. Kompilator zamienia je na obiekt
     * implementujący {@code Consumer}, więc klasy z własną metodą {@code accept} nie zobaczysz
     * w kodzie.
     */
    private volatile Consumer<String> odbiornikKomunikatow;

    /**
     * Odbiornik dialogu błędu, {@code null} do czasu rejestracji. Przyjmuje {@link Throwable},
     * więc obsługuje i prawdziwy wyjątek, i nośnik {@link LoggingState.Failure} (awaria logowania).
     *
     * <p>{@link Consumer} to interfejs JDK z jedną metodą {@code void accept(T)}: przyjmuje
     * wartość i coś z nią robi, nic nie zwracając. Ta klasa nie zna tego „czegoś". Woła tylko
     * {@code odbiornikBledu.accept(wyjatek)}, a to, co się wtedy wykona, podaje z zewnątrz
     * {@code MySmaugApplication.createMainWindowScene()} przez {@link #ustawOdbiornikBledu}
     * (lambda, która zleca wątkowi JavaFX otwarcie {@code ErrorDialog}). Dzięki temu
     * {@code ExceptionHandler} nie zależy od JavaFX.
     *
     * <p>Pomoc tymczasowa o lambdach: lambda ({@code tekst -> ...}) i referencja do metody
     * ({@code obiekt::metoda}) to zapis funkcji jako wartości. Kompilator zamienia je na obiekt
     * implementujący {@code Consumer}, więc klasy z własną metodą {@code accept} nie zobaczysz
     * w kodzie.
     */
    private volatile Consumer<Throwable> odbiornikBledu;
    // Bufor per kanał — komunikat/błąd zgłoszony, zanim odpowiedni odbiornik zdążył się
    // zarejestrować (np. test zapisywalności w MySmaugApplication.init(), gdzie scena JavaFX
    // jeszcze nie istnieje). Wypychany automatycznie przy najbliższej rejestracji tego kanału.
    private volatile String zbuforowanyKomunikat;
    private volatile Throwable zbuforowanyBlad;
    // Klasy wyjątków już pokazane dialogiem w tej sesji — tłumienie dotyczy WYŁĄCZNIE prezentacji,
    // log (powyżej) dostaje komplet wystąpień bez limitu. ConcurrentHashMap.newKeySet(), bo handler
    // bywa wołany z wielu wątków naraz (nie tylko z wątku FX Application Thread).
    // TODO: tłumienie nie ma dziś czasu życia — klasa wpisana do zbioru jest tłumiona do końca
    //  sesji, więc błąd rzucany bez przerwy znika z oczu użytkownika po pierwszym dialogu.
    //  Docelowo tłumik ma wygasać (np. po 2 minutach liczonych od pokazania dialogu, nie od
    //  ostatniego wystąpienia — inaczej ciągły błąd nigdy by nie wrócił), a ciągle rzucany błąd
    //  ma po wygaśnięciu pokazać dialog ponownie. Zbiór zamienić na mapę klasa → czas pokazania
    //  z atomowym sprawdzeniem i wpisem; czas wstrzykiwany (Clock), żeby test nie czekał.
    //  Patrz plan.md § Forward notes.
    private final Set<String> tlumioneKlasyBledow = ConcurrentHashMap.newKeySet();

    /**
     * Rejestruje odbiornik krótkich komunikatów o błędzie (np. pasek statusu). Jeśli w buforze
     * czeka komunikat zgłoszony przed tą rejestracją, wypycha go od razu i czyści bufor.
     */
    public void ustawOdbiornikKomunikatow(Consumer<String> odbiornik) {
        this.odbiornikKomunikatow = odbiornik;
        String buforowany = zbuforowanyKomunikat;
        if (odbiornik != null && buforowany != null) {
            zbuforowanyKomunikat = null;
            odbiornik.accept(buforowany);
        }
    }

    /**
     * Rejestruje odbiornik dialogu błędu — wołany raz na typ wyjątku w sesji. Jeśli w
     * buforze czeka błąd zgłoszony przed tą rejestracją, wypycha go od razu i czyści bufor.
     */
    public void ustawOdbiornikBledu(Consumer<Throwable> odbiornik) {
        this.odbiornikBledu = odbiornik;
        Throwable buforowany = zbuforowanyBlad;
        if (odbiornik != null && buforowany != null) {
            zbuforowanyBlad = null;
            odbiornik.accept(buforowany);
        }
    }

    /**
     * Zgłasza awarię logowania ({@link LoggingState}) tym samym kanałem co nieobsłużone
     * wyjątki — bez tłumienia „raz na typ w sesji" (to dotyczy wyłącznie {@link #uncaughtException}).
     * Gdy odbiorniki są już zarejestrowane, komunikat trafia do nich natychmiast; gdy nie —
     * buforowany osobno dla każdego kanału i wypychany przy najbliższej rejestracji tego kanału.
     */
    public void zglosAwarieLogowania(String komunikat) {
        log().warn("Logowanie do pliku niedostępne: {}", komunikat);
        LoggingState.Failure syntetycznyBlad = new LoggingState.Failure(komunikat);

        Consumer<String> odbiornikStatusu = odbiornikKomunikatow;
        if (odbiornikStatusu != null) {
            odbiornikStatusu.accept(komunikat);
        } else {
            zbuforowanyKomunikat = komunikat;
        }

        Consumer<Throwable> odbiornikDialogu = odbiornikBledu;
        if (odbiornikDialogu != null) {
            odbiornikDialogu.accept(syntetycznyBlad);
        } else {
            zbuforowanyBlad = syntetycznyBlad;
        }
    }

    /**
     * Reset stanu do izolacji testów.
     * Publiczne mimo przeznaczenia wyłącznie testowego: {@code MainWindowTest} (pakiet
     * {@code controller}) sięga do dzielonej instancji z {@code MySmaugApplication} —
     * widoczność pakietowa zamykałaby dostęp testom spoza pakietu {@code logging}.
     */
    public void zresetujDlaTestu() {
        tlumioneKlasyBledow.clear();
        odbiornikKomunikatow = null;
        odbiornikBledu = null;
        zbuforowanyKomunikat = null;
        zbuforowanyBlad = null;
    }

    @Override
    public void uncaughtException(Thread t, Throwable e) {
        log().error(
                "Nieobsłużony wyjątek w wątku {} — {}: {}",
                t.getName(),
                e.getClass().getName(),
                e.getMessage(),
                e
        );
        // Log dostał oryginał; użytkownik i tłumienie dostają prawdziwy wyjątek bez opakowania.
        Throwable pokazywany = rozpakuj(e);
        Consumer<String> odbiornikStatusu = odbiornikKomunikatow;
        if (odbiornikStatusu != null) {
            odbiornikStatusu.accept("Błąd: " + pokazywany.getClass().getSimpleName());
        }
        // Klasa trafia do tłumionych tylko wtedy, gdy jest komu pokazać dialog — wyjątek, którego
        // użytkownik nie zobaczył, nie może wyciszyć kolejnych tego samego typu.
        // tlumioneKlasyBledow.add(...) zwraca true tylko przy pierwszym dodaniu danej klasy — to samo
        // sprawdzenie i zapamiętanie muszą być atomowe, inaczej dwa wątki zgłaszające ten sam typ
        // naraz mogłyby obie przejść przez tłumienie i pokazać dialog dwukrotnie.
        Consumer<Throwable> odbiornikDialogu = odbiornikBledu;
        if (odbiornikDialogu != null && tlumioneKlasyBledow.add(pokazywany.getClass().getName())) {
            odbiornikDialogu.accept(pokazywany);
        }
    }

    /**
     * Zwraca prawdziwy wyjątek z opakowania, które {@code FXMLLoader} tworzy dla wyjątku
     * z metody {@code onAction="#..."}: {@code RuntimeException(InvocationTargetException(przyczyna))}.
     * Bez tego każdy błąd z przycisku ma tę samą klasę, więc pierwszy dialog tłumi wszystkie następne.
     *
     * <p>Rozpakowywany jest wyłącznie dokładnie ten układ. Podklasy {@code RuntimeException} i inne
     * łańcuchy przyczyn zostają bez zmian, bo ich zewnętrzna klasa niesie informację o błędzie.
     */
    private static Throwable rozpakuj(Throwable wyjatek) {
        if (wyjatek.getClass() == RuntimeException.class
                && wyjatek.getCause() instanceof InvocationTargetException opakowanie
                && opakowanie.getCause() != null) {
            return opakowanie.getCause();
        }
        return wyjatek;
    }
}