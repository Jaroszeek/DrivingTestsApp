# Prompty do budowy aplikacji Prawko Prestige

Jak używać: otwórz folder projektu w Claude Code (z plikiem `CLAUDE.md` w głównym katalogu) i wklejaj prompty po kolei. Każdy kolejny dopiero wtedy, gdy poprzedni etap działa na emulatorze. Claude Code sam przeczyta `CLAUDE.md`, więc prompty nie powtarzają wszystkich szczegółów.

Przed startem uzupełnij w `CLAUDE.md` wartości `{GITHUB_USER}` i `{DATA_REPO}`.

---

## Prompt startowy (wklej jako pierwszy, raz)

```
Przeczytaj CLAUDE.md. To jest specyfikacja aplikacji, którą razem zbudujemy etapami.
Nie pisz jeszcze kodu. Odpowiedz krótko:
1. Czy coś w specyfikacji jest niejasne albo sprzeczne?
2. Jakie wersje Kotlina, AGP, Compose BOM, Hilt, Room, Media3, Coil i Retrofit zamierzasz użyć (najnowsze stabilne)?
3. Potwierdź plan etapów od 0 do 8 z pliku prompty.md.
```

---

## Etap 0: Dane (skrypt konwersji i repozytorium danych)

```
Etap 0. Stwórz folder tools/ ze skryptem convert.py (Python 3.11+, zależności w tools/requirements.txt: openpyxl, tqdm) oraz tools/README.md.

Skrypt ma:
1. Przyjąć argumenty: --xlsx (oficjalny arkusz bazy pytań Ministerstwa Infrastruktury), --media (folder z oryginalnymi mediami), --out (folder wyjściowy), --category-filter (opcjonalnie, domyślnie wszystkie), --data-version (int), --base-url-questions i --base-url-media.
2. Wczytać arkusz i zmapować kolumny na format questions.json z CLAUDE.md. Mapowanie kolumn trzymaj w jednym słowniku COLUMN_MAP na górze pliku z komentarzem, żeby łatwo je poprawić, jeśli ministerstwo zmieni układ arkusza. Rozpoznawaj typ pytania po tym, czy ma odpowiedzi A/B/C. Kategorie parsuj z kolumny z listą kategorii rozdzieloną przecinkami.
3. Przekonwertować media przez ffmpeg: filmy do MP4 H.264, max 720p, CRF 26, preset veryfast, faststart, bez ścieżki audio jeśli jej nie ma; zdjęcia do WebP jakości 80, max 1280 px szerokości. Pomijaj pliki już skonwertowane (porównanie dat). Równolegle na wszystkich rdzeniach.
4. Zapisać out/questions.json (UTF-8, bez wcięć) i out/manifest.json z SHA256 pliku pytań, rozmiarem paczki mediów w MB i examConfig z CLAUDE.md.
5. Wypisać raport: liczba pytań BASIC i SPECIALIST per kategoria, rozkład wag, brakujące pliki mediów.
6. Wygenerować out/sample/ z 40 pytaniami kategorii B (po równo z każdej wagi) i ich mediami do testów lokalnych.

W tools/README.md opisz krok po kroku po polsku: skąd pobrać oficjalną bazę z gov.pl, jak uruchomić skrypt, jak wrzucić questions.json i manifest.json do repozytorium na GitHubie, jak wrzucić media do GitHub Releases (np. przez gh release upload, w paczkach po 500 plików), jak sprawdzić, że jsDelivr serwuje pliki, i jak wymusić odświeżenie cache jsDelivr po aktualizacji.

Dodaj test tools/test_convert.py na małym sztucznym arkuszu.
```

---

## Etap 1: Szkielet projektu i motyw

```
Etap 1. Stwórz projekt Android zgodnie z CLAUDE.md: Gradle Kotlin DSL, Version Catalog, Hilt z KSP, compileSdk 36, targetSdk 36, minSdk 26, pakiet pl.prawko.prestige.

Zrób:
1. Pełny motyw w ui/theme: kolory jako tokeny z CLAUDE.md, typografia z Cormorant Garamond i Manrope (Google Fonts provider + pliki w res/font jako fallback), kształty. dynamicColor wyłączony.
2. Komponenty w ui/components: GoldCard, PrimaryButton (złoty, wypełniony) i SecondaryButton (złota krawędź), AnswerCard (stany: zwykła, wybrana, poprawna, błędna), TimerBar, ScoreRing. Do każdego @Preview na ciemnym tle.
3. Navigation Compose z bezpiecznymi trasami: Home, ExamSetup, Exam, ExamResult, ExamReview, RouteSetup, Route, RouteSummary, Settings, Onboarding. Na razie puste ekrany z nazwą.
4. Edge to edge, orientacja pionowa, ekran startowy (SplashScreen API) w kolorach marki.
5. Wszystkie teksty w strings.xml.

Na końcu: ./gradlew assembleDebug musi przejść. Napisz, jak obejrzeć podglądy komponentów w Android Studio.
```

---

## Etap 2: Warstwa danych i synchronizacja

```
Etap 2. Zbuduj warstwę danych zgodnie z sekcją "Dane w chmurze" w CLAUDE.md.

1. DTO z kotlinx.serialization dla manifestu i pytań, mapowanie na modele domenowe.
2. Room: encje QuestionEntity (z kategoriami w osobnej tabeli QuestionCategory dla szybkiego filtrowania), ExamResultEntity, ExamAnswerEntity, MetaEntity (dataVersion, examConfig jako JSON). DAO z Flow.
3. Retrofit z OkHttp (cache HTTP 10 MB, timeouty 20 s). MANIFEST_URL z BuildConfig.
4. SyncRepository: logika z CLAUDE.md (porównanie wersji, SHA256, podmiana w jednej transakcji, minAppVersion). Zwraca sealed SyncResult.
5. SyncWorker (HiltWorker) raz na dobę z wymogiem sieci, plus jednorazowe uruchomienie przy starcie aplikacji.
6. Ekran Onboarding: pierwsza synchronizacja z eleganckim wskaźnikiem postępu, stan braku sieci z przyciskiem ponowienia. Po sukcesie przejście do Home.
7. Wariant debug: jeśli w src/debug/assets/sample/ są pliki z etapu 0, przełącznik w ustawieniach debug pozwala ładować dane lokalnie bez sieci.

Testy: Room in-memory dla podmiany danych, test SyncRepository z MockWebServer (nowa wersja, ta sama wersja, zły SHA, brak sieci).
```

---

## Etap 3: Silnik egzaminu (czysty Kotlin)

```
Etap 3. W domain/engine zbuduj silnik bez żadnych zależności od Androida, zgodnie z sekcją "Reguły egzaminu" w CLAUDE.md.

1. ExamVariant (FULL, BASIC_ONLY, SPEC_ONLY) i ExamConfig parsowany z manifestu z wartościami domyślnymi.
2. ExamGenerator(random: Random): generuje listę pytań dla wariantu i kategorii, podstawowe przed specjalistycznymi, bez powtórzeń, z obsługą niedoboru pytań o danej wadze.
3. ScoreCalculator: punkty, maksimum, próg, wynik zdany lub nie, lista błędów.
4. QuestionTimer jako maszyna stanów (Reading, WaitingForVideo, PlayingVideo, Answering, Finished) oparta na Flow z wstrzykiwanym zegarem, żeby dało się ją testować bez czekania.
5. ShuffleBag z serializowalnym stanem i regułą braku powtórzenia na styku worków.

Napisz komplet testów z sekcji "Jakość i testy" w CLAUDE.md plus testy QuestionTimer na wirtualnym czasie (runTest, advanceTimeBy). ./gradlew test musi przejść w całości.
```

---

## Etap 4: Ekrany egzaminu i wyniku

```
Etap 4. Zbuduj przepływ egzaminu.

1. ExamSetup: trzy duże GoldCard z wariantami (nazwa, liczba pytań, maksimum punktów, próg, czas). Krótka linijka pod spodem, że warianty podstawowe i specjalistyczne to tryb treningowy.
2. Exam: na górze numer pytania (np. 7/32), etykieta Podstawowe lub Specjalistyczne, waga pytania, całkowity pozostały czas; pod tym TimerBar pytania; MediaView; treść pytania; odpowiedzi (TAK/NIE jako dwie duże karty obok siebie, A/B/C jako trzy karty jedna pod drugą); przycisk Następne pytanie.
3. MediaView z ExoPlayerem na CacheDataSource: film nie odtwarza się sam, złoty przycisk Start, brak kontrolek przewijania, brak powtórki. Zdjęcia przez Coil. Prefetch dwóch następnych pytań. Obsługa błędu ładowania zgodnie z CLAUDE.md.
4. ExamViewModel ze stanem w SavedStateHandle. Obsługa wyjścia z aplikacji i powrotu z dialogiem Kontynuować egzamin?
5. FLAG_KEEP_SCREEN_ON tylko na tym ekranie. Wibracja przy zatwierdzeniu.
6. ExamResult: ScoreRing z animacją, duży napis ZDANY w GoldLight albo NIEZDANY w Wrong, punkty, czas, liczba błędów; przyciski Przejrzyj odpowiedzi, Nowy egzamin, Ekran główny. Zapis wyniku do Room.
7. ExamReview: lista wszystkich pytań z filtrem Wszystkie / Tylko błędne; po kliknięciu pełne pytanie z mediami (tu film można odtwarzać wielokrotnie), zaznaczoną odpowiedzią użytkownika i poprawną.
8. Przejścia slide + fade między pytaniami.

Sprawdź na emulatorze cały egzamin na danych testowych z etapu 0.
```

---

## Etap 5: Nieskończona trasa

```
Etap 5. Zbuduj tryb Nieskończona trasa zgodnie z sekcją w CLAUDE.md.

1. RouteSetup: dwie karty wyboru puli (Podstawowe, Specjalistyczne) z liczbą pytań w puli i rekordem kilometrów; przełącznik Licznik czasu; przycisk Ruszaj. Jeśli istnieje zapisany worek w trakcie, pokaż informację, ile pytań z bieżącego okrążenia zostało.
2. Route: na górze animowany licznik kilometrów (Cormorant Garamond, GoldLight) i licznik serii z płomykiem przy serii od 10; pod spodem cienki pasek postępu okrążenia worka; dalej pytanie jak w egzaminie. Po odpowiedzi natychmiastowe podświetlenie poprawnej i błędnej, krótka animacja +1 km przy poprawnej. Automatyczne przejście po 1,5 s przy poprawnej (zgodnie z ustawieniem), przy błędnej przycisk Dalej.
3. Przycisk Zakończ trasę w rogu z potwierdzeniem.
4. RouteSummary: kilometry, skuteczność, najdłuższa seria, informacja o nowym rekordzie z delikatną złotą animacją.
5. Stan worka i rekordy w DataStore osobno dla puli i kategorii. Po zamknięciu aplikacji w trakcie trasy kolejne uruchomienie trasy kontynuuje worek od miejsca przerwania.

Dodaj test ViewModelu trasy z Turbine (poprawna odpowiedź, błędna, zerowanie serii, rekord).
```

---

## Etap 6: Ekran główny i ustawienia

```
Etap 6.

1. Home: powitanie w Cormorant Garamond, dwie duże karty Egzamin i Nieskończona trasa z subtelnym gradientem i ikoną; pod nimi statystyki w rzędzie GoldCard: liczba egzaminów, procent zdanych, ostatni wynik, rekord trasy. Jeśli brak egzaminów, zachęcający tekst zamiast zer. Baner o aktualizacji, gdy minAppVersion tego wymaga.
2. Settings: kategoria prawa jazdy (lista kategorii obecnych w danych), Pobierz wszystko do trybu offline (WorkManager z paskiem postępu i możliwością anulowania), Wyczyść pamięć podręczną z pokazaniem zajętego miejsca, Wibracje, Automatyczne przejście w trasie, Wersja bazy pytań i data ostatniej synchronizacji, Synchronizuj teraz, Resetuj statystyki z potwierdzeniem.
3. Zmiana kategorii resetuje worki trasy dla starej kategorii dopiero po potwierdzeniu.
```

---

## Etap 7: Dopracowanie

```
Etap 7. Przejdź przez całą aplikację i dopracuj:
1. Animacje: spójne czasy, sprężynujące naciśnięcia kart, brak skoków układu przy ładowaniu mediów (stała przestrzeń 16:9 ze złotym shimmerem).
2. Stany brzegowe: pusta pula, utrata sieci w trakcie egzaminu, bardzo długie treści pytań (przewijanie), duże czcionki systemowe (fontScale 1.5), małe ekrany (360 dp szerokości).
3. Dostępność: contentDescription dla mediów i ikon, minimalne obszary dotyku 48 dp, kontrast tekstu sprawdzony na palecie.
4. Wydajność: brak zbędnych rekompozycji (stabilne klasy stanu), zwalnianie ExoPlayera przy wyjściu z ekranu.
5. ProGuard/R8 dla wariantu release z regułami dla kotlinx.serialization, Retrofit i Room. Sprawdź, że ./gradlew assembleRelease przechodzi.
Wypisz listę rzeczy, które poprawiłeś.
```

---

## Etap 8: Przygotowanie do wydania

```
Etap 8.
1. Ikona aplikacji (adaptive icon) w stylu marki: złoty minimalistyczny symbol kierownicy albo litery P na tle #0B0B0D, w wersji monochromatycznej dla themed icons.
2. Konfiguracja podpisywania release przez keystore.properties poza repozytorium (dodaj do .gitignore) z instrukcją po polsku, jak wygenerować keystore.
3. Wygeneruj Android App Bundle (./gradlew bundleRelease).
4. Napisz w docs/release.md: opis do Sklepu Play po polsku (krótki i długi), listę zrzutów ekranu do zrobienia, wymagania polityki prywatności (aplikacja nie zbiera danych) i checklistę przed wysłaniem.
```

---

## Prompty pomocnicze (w dowolnym momencie)

Naprawa błędu:
```
Aplikacja wywala się / nie kompiluje. Oto błąd:
[wklej logcat albo błąd Gradle]
Znajdź przyczynę, popraw ją i wyjaśnij w dwóch zdaniach, co było nie tak. Nie zmieniaj niczego poza tym, co potrzebne do naprawy.
```

Przegląd zgodności ze specyfikacją:
```
Porównaj obecny kod z CLAUDE.md. Wypisz wszystkie miejsca, gdzie kod odbiega od specyfikacji (reguły egzaminu, kolory, architektura, teksty na sztywno, adresy w kodzie). Nie poprawiaj jeszcze, tylko wypisz.
```

Zmiana przepisów egzaminu:
```
Ministerstwo zmieniło zasady egzaminu: [opis zmian]. Zaktualizuj examConfig w CLAUDE.md, wartości domyślne w kodzie, testy silnika i przykładowy manifest w tools/. Sprawdź, czy jakakolwiek reguła jest jeszcze zapisana na sztywno poza ExamConfig.
```

Zmiana hostingu mediów:
```
Przenoszę media z GitHub Releases na [nowy hosting]. Sprawdź, czy aplikacja nie ma nigdzie zapisanego starego adresu i czy wystarczy zmienić mediaBaseUrl w manifest.json. Zaktualizuj tools/README.md o instrukcję wgrywania na nowy hosting.
```
