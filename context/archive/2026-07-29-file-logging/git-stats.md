# Statystyki: F-02 `file-logging` a cały projekt

Plik dodany 2026-12-30, już po archiwizacji zmiany.

## Zakres i metoda

- **F-02:** `94477a7`..`5b6bddc` (od 2026-07-29 do archiwizacji), 52 commity. Obejmuje wszystkie commity z tego okresu, także niezwiązane bezpośrednio z logowaniem.
- **Cały projekt:** historia do `492afc5`, 87 commitów. F-02 to 60% commitów.
- Linie dodane i usunięte to suma po kolejnych commitach (`git log --numstat --no-renames`).

## Całość

| Metryka | F-02 | Cały projekt | Udział |
|---|---:|---:|---:|
| Dodane | 12 698 | 23 778 | 53% |
| Usunięte | 5 545 | 9 452 | 59% |
| Netto | +7 153 | +14 326 | 50% |

## Produkcja a dokumentacja (dodane / usunięte)

| Kategoria | F-02 | Cały projekt | Udział dodanych | Udział usuniętych |
|---|---:|---:|---:|---:|
| Dokumentacja (`.md`, `.svg`) | 7 600 / 2 906 | 15 738 / 5 793 | 48% | 50% |
| **Produkcja razem** | 5 098 / 2 639 | 8 040 / 3 659 | 63% | 72% |
| w tym kod | 4 964 / 2 637 | 7 153 / 3 616 | 69% | 73% |
| w tym konfiguracja | 134 / 2 | 887 / 43 | 15% | 5% |

## Kod: testy i kod aplikacji

„Kod aplikacji” to pliki `.java`, `.fxml` i `.css` spoza katalogu testów.

| Kategoria | F-02 dodane / usunięte (netto) | Cały projekt dodane / usunięte (netto) | Udział dodanych |
|---|---:|---:|---:|
| Testy | 3 794 / 2 411 (+1 383) | 4 313 / 2 546 (+1 767) | 88% |
| Kod aplikacji | 1 170 / 226 (+944) | 2 840 / 1 070 (+1 770) | 41% |

W F-02 powstało 78% wszystkich linii testów netto. Na każdą linię kodu aplikacji netto przypada w F-02 prawie 1,5 linii testów, a w całym projekcie mniej więcej jedna.

**Uwaga:** przeniesienie pliku liczy się jako usunięcie całości i dodanie od nowa. W F-02 testy przeniesiono do `units/` i `integration/`, więc ich liczby „dodane” i „usunięte” są zawyżone. Liczby netto tego problemu nie mają.

## Żywy kod i komentarze

Stan plików na `492afc5`, a nie historia zmian.

| Zakres | Pliki | Wiersze kodu | Wiersze komentarzy | Udział kodu | Udział komentarzy | Puste (poza udziałem) |
|---|---:|---:|---:|---:|---:|---:|
| Produkcja (`src/main`) | 19 | 1 066 | 502 | 68% | 32% | 202 |
| Testy (`src/test`) | 9 | 1 182 | 367 | 76% | 24% | 218 |
| Razem | 28 | 2 248 | 869 | 72% | 28% | 420 |

Uwzględnione są pliki `.java`, `.fxml` i `.css`. Wiersz z kodem i komentarzem na końcu liczy się jako kod.
