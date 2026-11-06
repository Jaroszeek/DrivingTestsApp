# CLAUDE.md

Ten plik opisuje projekt dla Claude Code. Czytaj go na początku każdej sesji i trzymaj się zapisanych tu decyzji. Jeśli coś w kodzie przeczy temu plikowi, zapytaj, zanim zmienisz kierunek.

## Projekt

Aplikacja na Androida do nauki do teoretycznego egzaminu na prawo jazdy w Polsce (domyślnie kategoria B). Nazwa robocza: **Prawko Prestige**. Pakiet: `pl.prawko.prestige`.

Jedyny cel aplikacji to rozwiązywanie testów. Są trzy rzeczy do zrobienia i nic ponad nie:

1. **Egzamin** w trzech wariantach: pełny (32 pytania), tylko podstawowe (20), tylko specjalistyczne (12).
2. **Nieskończona trasa**: niekończący się strumień pytań z wybranej puli (podstawowe albo specjalistyczne).
3. **Statystyki i ustawienia** jako dodatek do dwóch powyższych.

Ekran główny to pływający pasek nawigacji z czterema zakładkami: Egzamin, Trasa, Statystyki, Baza. Bazę pytań (lista z wyszukiwaniem, podgląd pytania z poprawną odpowiedzią i wyjaśnieniem) zatwierdził właściciel. Ustawienia otwiera ikona na zakładce Statystyki.

Nie dodawaj kont, logowania, reklam, analityki, czatu, rankingów online ani modułów nauki teorii. Jeśli uważasz, że coś takiego by się przydało, zaproponuj to, ale nie implementuj bez zgody.

Właściciel projektu nie jest zawodowym programistą. Pisz czytelny kod z krótkimi komentarzami po polsku tam, gdzie logika nie jest oczywista. Po każdej większej zmianie napisz w 2 do 4 zdaniach, co zrobiłeś i jak to sprawdzić na emulatorze.

## Stos technologiczny

Kotlin, Jetpack Compose, Material 3, jedna `MainActivity`, Navigation Compose z bezpiecznymi typami tras (kotlinx.serialization).

`compileSdk = 37` (wymagają tego aktualne biblioteki AndroidX), `targetSdk = 36`, `minSdk = 26`. Uwaga: Sklep Play od 31 sierpnia 2026 wymaga targetSdk 36 dla nowych aplikacji i aktualizacji. Nie obniżaj tej wartości.

Gradle w Kotlin DSL z Version Catalog (`gradle/libs.versions.toml`). Wszystkie wersje bibliotek tylko w katalogu, nigdy na sztywno w `build.gradle.kts`. Używaj najnowszych stabilnych wersji dostępnych w chwili tworzenia projektu.

| Obszar | Biblioteka |
|---|---|
| DI | Hilt (z KSP, nie kapt) |
| Baza lokalna | Room (z KSP) |
| Ustawienia i stan trasy | DataStore Preferences |
| Sieć | OkHttp + Retrofit + kotlinx.serialization converter |
| Wideo | Media3 ExoPlayer + `SimpleCache` + `CacheDataSource` |
| Obrazy | Coil 3 z cache dyskowym |
| Praca w tle | WorkManager + Hilt Worker |
| Testy | JUnit 4, kotlinx-coroutines-test, Turbine, Room in-memory |

## Architektura

MVVM z trzema warstwami. Każda warstwa w osobnym pakiecie, bez modułów Gradle na start (jeden moduł `app` wystarczy).

```
pl.prawko.prestige
├── data
│   ├── remote        # Retrofit API, DTO, ManifestDto, QuestionDto
│   ├── local         # Room: AppDatabase, encje, DAO
│   ├── media         # MediaCache, ExoPlayer factory, prefetch
│   ├── prefs         # DataStore: ustawienia, worek trasy, rekordy
│   ├── sync          # SyncRepository, SyncWorker
│   └── repository    # implementacje repozytoriów
├── domain
│   ├── model         # Question, ExamConfig, ExamVariant, ExamResult, RouteSession
│   ├── engine        # ExamGenerator, ScoreCalculator, ShuffleBag
│   └── repository    # interfejsy repozytoriów
├── ui
│   ├── theme         # Theme.kt (Palette), Type.kt (AppType), Tokens.kt
│   ├── components    # Glass.kt (design system), AnswerCard, TimerBar, ResultRing, MediaView
│   ├── home          # zakładki z paskiem nawigacji, statystyki
│   ├── base          # baza pytań: lista z wyszukiwaniem, szczegóły pytania
│   ├── exam          # wybór wariantu, ekran pytania, ekran wyniku, przegląd
│   ├── route         # wybór puli, ekran trasy, podsumowanie
│   ├── settings
│   └── onboarding    # pierwsza synchronizacja, brak sieci
└── di                # moduły Hilt
```

Zasady:

1. Warstwa `domain` nie importuje niczego z Androida. Silnik egzaminu i liczenie punktów to czysty Kotlin, w pełni testowalny jednostkowo.
2. ViewModel wystawia jeden `StateFlow<UiState>` i przyjmuje zdarzenia przez funkcje. Ekrany Compose są bezstanowe (stan przekazywany z góry).
3. Stan trwającego egzaminu trzymaj w `SavedStateHandle`, żeby przetrwał obrót ekranu i śmierć procesu.
4. Repozytoria zwracają `Flow` z Room. Sieć tylko aktualizuje Room, UI nigdy nie czyta bezpośrednio z sieci.

## Dane w chmurze (GitHub)

Dane nie są w APK. Repozytorium danych na GitHubie: `Jaroszeek/prawko-prestige-dane` (publiczne). Adres manifestu trzymaj w `BuildConfig.MANIFEST_URL`, ustawianym w `build.gradle.kts`:

```
https://cdn.jsdelivr.net/gh/Jaroszeek/prawko-prestige-dane@main/manifest.json
```

### manifest.json

```json
{
  "dataVersion": 1,
  "minAppVersion": 1,
  "questionsUrl": "https://cdn.jsdelivr.net/gh/USER/REPO@v1/questions.json",
  "questionsSha256": "…",
  "mediaBaseUrl": "https://github.com/USER/REPO/releases/download/media-v1/",
  "offlinePackSizeMb": 1800,
  "examConfig": {
    "totalTimeSeconds": 1500,
    "basicReadSeconds": 20,
    "basicAnswerSeconds": 15,
    "specialistSeconds": 50,
    "variants": {
      "FULL":       { "basic": {"3": 10, "2": 6, "1": 4}, "specialist": {"3": 6, "2": 4, "1": 2}, "passPoints": 68 },
      "BASIC_ONLY": { "basic": {"3": 10, "2": 6, "1": 4}, "specialist": {},                       "passPoints": 43 },
      "SPEC_ONLY":  { "basic": {},                       "specialist": {"3": 6, "2": 4, "1": 2}, "passPoints": 26 }
    }
  }
}
```

### questions.json

Tablica obiektów:

```json
{
  "id": 1234,
  "type": "BASIC",
  "text": "Czy w tej sytuacji masz prawo wyprzedzić…?",
  "answers": null,
  "correct": "T",
  "points": 3,
  "categories": ["B", "A"],
  "media": "1234.mp4",
  "mediaType": "VIDEO"
}
```

`type`: `BASIC` (odpowiedź `T` lub `N`) albo `SPECIALIST` (`answers` to obiekt `{"A": "...", "B": "...", "C": "..."}`, `correct` to `A`, `B` lub `C`). `mediaType`: `IMAGE`, `VIDEO` albo `null`.

Opcjonalne pole `explanation`: 1 do 3 zdań, dlaczego poprawna odpowiedź jest poprawna. Oficjalna baza MI nie ma wyjaśnień; zostały wygenerowane przez AI (na razie tylko kategoria B) i leżą w `tools/explanations.json`, skąd `convert.py` dołącza je do `questions.json`. Właściciel zatwierdził tę funkcję. Wyjaśnienie widać po złej odpowiedzi w trasie i w przeglądzie egzaminu, nigdy w trakcie egzaminu.

### Zasady synchronizacji

1. `mediaBaseUrl` i `questionsUrl` zawsze czytaj z manifestu. Nigdy nie wpisuj ich w kod. Dzięki temu hosting można zmienić (np. na Cloudflare R2) bez aktualizacji aplikacji.
2. Przy starcie aplikacji i raz na dobę (WorkManager, wymagana sieć) pobierz manifest. Jeśli `dataVersion` > lokalna, pobierz `questions.json`, sprawdź SHA256 i dopiero wtedy podmień dane w Room w jednej transakcji.
3. Jeśli `minAppVersion` > `BuildConfig.VERSION_CODE`, pokaż nienachalny baner z prośbą o aktualizację, ale nie blokuj aplikacji.
4. Brak sieci przy istniejących danych lokalnych: działaj normalnie, bez komunikatów o błędach.
5. Brak sieci przy pierwszym uruchomieniu: ekran onboardingu z prośbą o połączenie i przyciskiem ponowienia.
6. `examConfig` zapisuj lokalnie. W kodzie trzymaj wartości domyślne identyczne z przykładem wyżej, na wypadek gdyby konfiguracji jeszcze nie było.

### Media

ExoPlayer z `CacheDataSource` na `SimpleCache` (limit 3 GB, `LeastRecentlyUsedCacheEvictor`; limit musi mieścić całą paczkę offline). Coil z cache dyskowym. Podczas egzaminu i trasy pobieraj z wyprzedzeniem media dwóch następnych pytań. W ustawieniach: „Pobierz wszystko do trybu offline” (WorkManager, pasek postępu, rozmiar z `offlinePackSizeMb`) oraz „Wyczyść pamięć podręczną”.

Jeśli medium nie da się pobrać, pokaż w miejscu mediów przycisk ponowienia. Licznik czasu pytania startuje dopiero po załadowaniu mediów albo po wyborze „Pomiń media” po 2 nieudanych próbach.

## Reguły egzaminu (źródło prawdy dla silnika)

Pełny egzamin: 20 pytań podstawowych (TAK/NIE) i 12 specjalistycznych (A/B/C). Podstawowe: 10 po 3 pkt, 6 po 2 pkt, 4 po 1 pkt. Specjalistyczne: 6 po 3 pkt, 4 po 2 pkt, 2 po 1 pkt. Maksimum 74 pkt, zdaje się od 68. Limit całkowity 25 minut.

Warianty własne aplikacji (nie istnieją na prawdziwym egzaminie, próg około 92 procent jak w oryginale): tylko podstawowe, maks. 46, zdaje się od 43; tylko specjalistyczne, maks. 28, zdaje się od 26.

Kolejność: najpierw wszystkie podstawowe, potem specjalistyczne (jak na egzaminie państwowym).

Czas pytania podstawowego: 20 s na zapoznanie się z treścią i mediami, potem 15 s na odpowiedź. Przy filmie użytkownik naciska „Start”, film odtwarza się raz bez przewijania i powtórki, po jego zakończeniu startuje 15 s na odpowiedź. Użytkownik może nacisnąć „Start” wcześniej, nie czekając 20 s. Pytanie bez mediów: od razu 15 s na odpowiedź po 20 s czytania (albo po naciśnięciu „Jestem gotowy”).

Czas pytania specjalistycznego: 50 s łącznie.

Brak powrotu do poprzednich pytań. „Następne pytanie” zatwierdza wybór i jest nieaktywne, dopóki nie zaznaczysz odpowiedzi. Brak odpowiedzi po upływie czasu = odpowiedź błędna, automatyczne przejście dalej. Po upływie 25 minut egzamin kończy się, pozostałe pytania liczą się jako błędne.

Losowanie: tylko pytania z kategorią wybraną w ustawieniach, bez powtórzeń w ramach jednego egzaminu. Jeśli w puli brakuje pytań o danej wadze, dobierz z innej wagi tego samego typu i zapisz ostrzeżenie w logu (nie w UI).

## Nieskończona trasa

Wybór puli: podstawowe, specjalistyczne albo mieszane (obie razem), zawsze z kategorii z ustawień.

Losowanie metodą worka (`ShuffleBag`): potasuj wszystkie ID z puli, podawaj po kolei, po wyczerpaniu potasuj od nowa, pilnując, by pierwsze pytanie nowego worka nie było ostatnim z poprzedniego. Stan worka (lista ID i indeks) trzymaj w DataStore osobno dla każdej puli i kategorii, żeby po zamknięciu aplikacji można było kontynuować.

Po odpowiedzi natychmiast pokaż, czy była poprawna, podświetl poprawną odpowiedź, a po złej odpowiedzi pokaż kartę „Wyjaśnienie”, jeśli pytanie je ma. Przejście dalej przyciskiem albo automatycznie po 1,5 s przy poprawnej odpowiedzi (ustawienie, domyślnie włączone).

Motyw drogi: poprawna odpowiedź = +1 km, licznik serii, zła odpowiedź zeruje serię. Licznik czasu włączany przełącznikiem przed startem (domyślnie wyłączony; gdy włączony, te same czasy co na egzaminie).

Sesja trwa, dopóki użytkownik jej nie zakończy. Podsumowanie: kilometry, skuteczność w procentach, najdłuższa seria w sesji, rekord wszechczasów. Rekordy osobno dla każdej puli.

## Statystyki

Zaliczone pytania: takie, na które ostatnia odpowiedź była dobra (z ukończonego egzaminu albo z trasy; brak odpowiedzi to zła). Tabela `question_progress` w Room, czyszczona razem ze statystykami. Poza tym wyniki egzaminów i rekordy trasy dla każdej puli.

## Wygląd: „liquid glass” jak w GymTrackerze

Styl przeniesiony z repozytorium właściciela `Jaroszeek/GymTrackerv2` (design system „liquid glass”, paleta Volt). Przy zmianach wyglądu wzoruj się na nim, a nie na ogólnych szablonach Material.

Wyłącznie ciemny motyw. `dynamicColor = false` zawsze, stała paleta. Kolory tylko z `Palette` w `ui/theme/Theme.kt`, w ekranach nie ma `Color(0x…)`.

| Token | Kolor | Użycie |
|---|---|---|
| `Background` | `#0A0B0E` | tło pod zorzą |
| `Surface` | `#14161B` | karty (matowe, nieprzezroczyste) |
| `SurfaceRaised` | `#1D2027` | przyciski drugorzędne, chipy, okna dialogowe, tory pasków |
| `TextPrimary` / `TextSecondary` / `TextTertiary` | `#F2F4F7` / `#A8AEBA` / `#858C99` | tekst |
| `Accent` | `#C6F135` | limonka: przycisk główny, wybór, pasek czasu, duże liczby |
| `OnAccent` | `#0A0B0E` | tekst na limonce |
| `Success` | `#4ADE80` | poprawna odpowiedź |
| `Danger` | `#FF7A7A` | błędna odpowiedź, ostatnie 5 s czasu, akcje niszczące |
| `Aurora` | `#C6F135`, `#3DDC97`, `#7BD3F7` z alfą 0,20 | plamy zorzy w tle |

Typografia (`AppType` w `Type.kt`): **Geist** (statyczne grubości, cyfry tabelaryczne `tnum`) do wszystkiego, **Instrument Serif** tylko do dużych tytułów ekranów (powitanie, Zdany/Niezdany, Koniec trasy), nigdy do liczb. Pliki czcionek w `res/font`, licencje OFL w `assets/licenses`. Bez Google Fonts.

Tokeny w `Tokens.kt`: odstępy co 4 dp (`Spacing`), kształty (`Shapes`: pigułka, 14, 20, karta 28 dp), rozmiary (`Sizes`), sprężyny (`Motion`). Margines ekranu 20 dp, odstęp między kartami 16 dp.

Komponenty (`ui/components/Glass.kt` i `Components.kt`):

1. `AuroraBackground`: tło całej aplikacji (w `MainActivity`, pod nawigacją), 3 powoli dryfujące plamy; stoi w miejscu, gdy animacje systemowe są wyłączone.
2. `GlassCard`: matowa karta z miękkim cieniem i krawędzią 1 px jaśniejszą u góry. Karta zaczyna się od `CardHeader` (limonkowa ikona i tytuł).
3. `GlassButton`: pigułka; `Primary` limonkowa, `Secondary` szklana, `Ghost` sam tekst, `Danger` czerwony tekst. `GlassIconButton` 48 dp.
4. `GlassChip`, `GlassBadge`, `GlassSegmentedControl` i `GlassSwitch` (wskaźnik i kciuk rozciągają się w ruchu, `LiquidSpan`), `GlassSwitchRow`, `GlassProgressRing`, `GlassDialog` (przyciski jeden pod drugim; `destructive` dla przerwania lub resetu).
5. `AnswerCard`: wybrana ma pełne limonkowe wypełnienie; po rozstrzygnięciu (trasa, przegląd) zielona albo czerwona krawędź 1,5 dp i lekkie tło w tym kolorze.
6. `TimerBar`: pasek 4 dp w kolorze `Accent`, płynnie maleje, w ostatnich 5 s przechodzi w `Danger`.
7. `ResultRing`: pierścień wyniku z rosnącym łukiem i odliczaną liczbą punktów.
8. `MediaView`: media na pełną szerokość, zaokrąglenie 20 dp, 16:9, nad treścią pytania; przy filmie limonkowy przycisk „Start” na środku. Przed pierwszym odtworzeniem film jest całkowicie zasłonięty, a po końcu zatrzymuje się na ostatniej klatce (ponowny „Start”, gdzie wolno powtarzać, stoi w rogu).
9. `GlassNavBar`: pływająca szklana pigułka z kroplą pod wybraną zakładką (z GymTrackera, bez biblioteki Backdrop). `GlassSearchField`: pole wyszukiwania w kształcie pigułki.

Ruch: przejścia między pytaniami slide + fade (300 ms), animowany licznik kilometrów, sprężynujące zmniejszenie kart i przycisków przy naciśnięciu. Wibracje (`HapticFeedbackType`) przy zatwierdzeniu odpowiedzi, wyłączane w ustawieniach.

Edge to edge z poprawną obsługą `WindowInsets` (przewijana treść wchodzi pod pasek nawigacji). Podczas egzaminu i trasy ekran nie wygasa (`FLAG_KEEP_SCREEN_ON`). Orientacja pionowa.

## Język i teksty

Cały interfejs po polsku. Każdy tekst widoczny dla użytkownika w `res/values/strings.xml`, bez tekstów na sztywno w kodzie Compose. Liczebniki przez `plurals` (1 pytanie, 2 pytania, 5 pytań); `MainActivity` wymusza polską lokalizację, więc odmiana jest poprawna także na telefonie w innym języku. W tekstach interfejsu nie używaj myślników ani pauz.

## Jakość i testy

Obowiązkowe testy jednostkowe dla `domain/engine`:

1. `ExamGenerator`: poprawna liczba pytań i rozkład wag dla każdego wariantu, brak powtórzeń, filtrowanie po kategorii, zachowanie przy niedoborze pytań.
2. `ScoreCalculator`: liczenie punktów, progi zdawalności (68/74, 43/46, 26/28), brak odpowiedzi jako błąd.
3. `ShuffleBag`: każde pytanie dokładnie raz na worek, brak powtórzenia na styku worków, odtwarzanie stanu.

Test integracyjny Room dla podmiany danych w transakcji. Przed oznaczeniem zadania jako skończone uruchom `./gradlew test` i `./gradlew assembleDebug`.

Przy przerwaniu egzaminu (wyjście z aplikacji) po powrocie zapytaj: „Kontynuować egzamin?” z opcjami Kontynuuj i Przerwij. Przerwany egzamin nie trafia do statystyk.

## Narzędzia danych

Folder `tools/` w repozytorium aplikacji zawiera `convert.py` do przygotowania danych z oficjalnej bazy pytań Ministerstwa Infrastruktury (arkusz xlsx i paczka mediów). Szczegóły w `prompty.md`, etap 0.

## Czego nie robić

1. Nie wkładaj pytań ani mediów do APK (poza ewentualnym małym zestawem testowym w `src/debug`).
2. Nie wpisuj adresów mediów w kod.
3. Nie dodawaj zależności spoza tabeli bez pytania.
4. Nie włączaj dynamicznych kolorów ani jasnego motywu.
5. Nie używaj kapt, LiveData, XML layoutów ani Fragmentów.
