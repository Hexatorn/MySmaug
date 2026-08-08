package hexatorn.mysmaug.logging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * Handler nieobsłużonych wyjątków (Faza 4) — domyka kontrakt roadmapy F-02: wyjątek,
 * który nie został obsłużony nigdzie po drodze, trafia do logu zamiast ginąć na
 * nieistniejącej w spakowanej aplikacji konsoli. Bez prezentacji użytkownikowi —
 * dialog należy do Fazy 6.
 *
 * <p>SLF4J przyjmuje {@link Throwable} jako ostatni argument i sam rozwija pełny
 * stacktrace wraz z łańcuchem przyczyn ({@code Caused by:}), więc przyczyna źródłowa
 * trafia do logu bez dodatkowego kodu.
 *
 * <p>Faza 5 dokłada odbiornika krótkiego komunikatu (pasek statusu shella). Rejestracja
 * jest opcjonalna i może przyjść później niż pierwszy wyjątek — stąd sprawdzenie na
 * {@code null} zamiast założenia, że konsument już istnieje.
 */
public final class ExceptionHandler implements Thread.UncaughtExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ExceptionHandler.class);

    private volatile Consumer<String> odbiornikKomunikatow;
    private volatile Consumer<Throwable> odbiornikBledu;
    // Klasy wyjątków już pokazane dialogiem w tej sesji — tłumienie dotyczy WYŁĄCZNIE prezentacji,
    // log (powyżej) dostaje komplet wystąpień bez limitu. ConcurrentHashMap.newKeySet(), bo handler
    // bywa wołany z wielu wątków naraz (nie tylko z wątku FX Application Thread).
    private final Set<String> pokazaneKlasy = ConcurrentHashMap.newKeySet();

    /** Rejestruje odbiornik krótkich komunikatów o błędzie (np. pasek statusu). */
    public void ustawOdbiornikKomunikatow(Consumer<String> odbiornik) {
        this.odbiornikKomunikatow = odbiornik;
    }

    /** Rejestruje odbiornik dialogu błędu (Faza 6) — wołany raz na typ wyjątku w sesji. */
    public void ustawOdbiornikBledu(Consumer<Throwable> odbiornik) {
        this.odbiornikBledu = odbiornik;
    }

    @Override
    public void uncaughtException(Thread t, Throwable e) {
        log.error("Nieobsłużony wyjątek w wątku {} — {}: {}", t.getName(), e.getClass().getName(), e.getMessage(), e);
        Consumer<String> odbiornikStatusu = odbiornikKomunikatow;
        if (odbiornikStatusu != null) {
            odbiornikStatusu.accept("Błąd: " + e.getClass().getSimpleName());
        }
        // pokazaneKlasy.add(...) zwraca true tylko przy pierwszym dodaniu danej klasy — to samo
        // sprawdzenie i zapamiętanie muszą być atomowe, inaczej dwa wątki zgłaszające ten sam typ
        // naraz mogłyby obie przejść przez tłumienie i pokazać dialog dwukrotnie.
        if (pokazaneKlasy.add(e.getClass().getName())) {
            Consumer<Throwable> odbiornikDialogu = odbiornikBledu;
            if (odbiornikDialogu != null) {
                odbiornikDialogu.accept(e);
            }
        }
    }
}