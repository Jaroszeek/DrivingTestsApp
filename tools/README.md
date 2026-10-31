# Dane do aplikacji Prawko Prestige

Ten folder zamienia oficjalną bazę pytań Ministerstwa Infrastruktury (arkusz xlsx i paczka mediów)
na pliki, które aplikacja pobiera z internetu: `manifest.json`, `questions.json` i folder `media/`.

W tekście `USER` to Twoja nazwa na GitHubie, a `REPO` to nazwa repozytorium z danymi
(np. `prawko-dane`). Te same dwie wartości wpisz w `app/build.gradle.kts`
(`val githubUser = ...` i `val dataRepo = ...`).

## 1. Przygotowanie komputera (raz)

1. Zainstaluj Pythona 3.11 lub nowszego (python.org, zaznacz „Add python.exe to PATH”).
2. Zainstaluj ffmpeg (konwersja filmów i zdjęć). W PowerShell: `winget install Gyan.FFmpeg`,
   potem zamknij i otwórz terminal ponownie. Sprawdź: `ffmpeg -version`.
3. Zainstaluj GitHub CLI: `winget install GitHub.cli`, potem `gh auth login`.
4. W folderze projektu: `pip install -r tools/requirements.txt`.

## 2. Pobranie oficjalnej bazy

1. Wejdź na gov.pl, strona Ministerstwa Infrastruktury, dział „Prawo jazdy”, i znajdź
   „Baza pytań egzaminacyjnych” (najprościej wpisać tę frazę w wyszukiwarkę gov.pl).
2. Pobierz arkusz z pytaniami (`.xlsx`) i paczkę z mediami (zwykle kilka plików `.zip`).
3. Rozpakuj wszystkie paczki mediów do jednego folderu, np. `C:\prawko\media_oryginalne`.
   Arkusz zapisz np. jako `C:\prawko\baza.xlsx`.

## 3. Uruchomienie konwersji

Dla pierwszej wersji danych (`1`):

```
python tools/convert.py ^
  --xlsx C:\prawko\baza.xlsx ^
  --media C:\prawko\media_oryginalne ^
  --out C:\prawko\wynik ^
  --data-version 1 ^
  --base-url-questions https://cdn.jsdelivr.net/gh/USER/REPO@v1 ^
  --base-url-media https://github.com/USER/REPO/releases/download/ ^
  --media-release-tag media-v1
```

GitHub przyjmuje najwyżej 1000 plików w jednym wydaniu, a mediów jest około 3000. Dlatego
`--media-release-tag media-v1` rozkłada je na podfoldery `media-v1-1`, `media-v1-2`, ...
(po 950 plików), a każdy podfolder trafia do osobnego wydania o tej samej nazwie.
W `questions.json` pole `media` ma wtedy postać `media-v1-1/plik.mp4`.

(W PowerShell zamiast `^` na końcu linii użyj znaku `` ` ``, albo wpisz wszystko w jednej linii.)

Opcjonalnie `--category-filter B` zostawi tylko pytania kategorii B (mniejsza paczka).

Konwersja filmów trwa długo (nawet kilka godzin). Można ją przerwać i uruchomić ponownie:
pliki już przekonwertowane są pomijane.

Wynik w `C:\prawko\wynik`:

| Plik | Co to jest |
|---|---|
| `questions.json` | wszystkie pytania |
| `manifest.json` | wersja danych, adresy, suma kontrolna, zasady egzaminu |
| `media/` | podfoldery `media-v1-1`, `media-v1-2`, ... z filmami `.mp4` i zdjęciami `.webp` |
| `sample/` | 40 pytań do testów lokalnych (opcjonalnie skopiuj do `app/src/debug/assets/sample/`) |

Na końcu skrypt wypisuje raport: ile pytań, ile pominiętych wierszy, brakujące media.
Jeśli ministerstwo zmieni nazwy kolumn w arkuszu, popraw słownik `COLUMN_MAP` na górze `convert.py`.

Test skryptu: `python -m unittest tools/test_convert.py`.

## 4. Wrzucenie pytań na GitHuba

1. Na github.com utwórz **publiczne** repozytorium `REPO` (jsDelivr obsługuje tylko publiczne).
2. Sklonuj je i skopiuj do niego `questions.json` oraz `manifest.json` z folderu `wynik`.
3. Najpierw pytania z tagiem wersji, potem manifest:

```
git add questions.json manifest.json
git commit -m "Dane w wersji 1"
git push
git tag v1
git push origin v1
```

Aplikacja czyta manifest z gałęzi `main`, a pytania z tagu `v1`. Dzięki temu stary manifest
nigdy nie wskaże na nowe pytania o innej sumie kontrolnej.

## 5. Wrzucenie mediów do GitHub Releases

Każdy podfolder z `wynik/media` to jedno wydanie (release) o tej samej nazwie.
Skrypt tworzy brakujące wydania i wgrywa tylko pliki, których jeszcze tam nie ma,
więc po przerwie wystarczy uruchomić go ponownie. W Git Bash, w folderze projektu:

```
tools/upload_media.sh USER/REPO C:/prawko/wynik/media media-v1
```

GitHub ogranicza liczbę wgrywanych plików na godzinę. Jeśli skrypt skończy się błędem
`HTTP 403: API rate limit exceeded`, odczekaj godzinę i uruchom go ponownie.

Jeśli kiedyś zechcesz zmienić hosting (np. na Cloudflare R2), zachowaj układ podfolderów
i zmień tylko `mediaBaseUrl` w `manifest.json`. Aplikacji nie trzeba aktualizować.

## 6. Sprawdzenie, że wszystko działa

Otwórz w przeglądarce (albo `curl -I adres`):

1. `https://cdn.jsdelivr.net/gh/USER/REPO@main/manifest.json` powinien pokazać manifest.
2. `https://cdn.jsdelivr.net/gh/USER/REPO@v1/questions.json` powinien pokazać pytania.
3. `https://github.com/USER/REPO/releases/download/media-v1-1/NAZWA_PLIKU` powinien pobrać film albo zdjęcie
   (nazwę weź z folderu `wynik/media/media-v1-1`).

Potem w aplikacji: Ustawienia, „Synchronizuj teraz”. W wersji debug wyłącz najpierw przełącznik
„Dane testowe z pakietu (debug)”.

## 7. Aktualizacja danych (nowa baza z ministerstwa)

1. Uruchom konwersję z kolejnym numerem: `--data-version 2` i `--base-url-questions .../REPO@v2`.
   Jeśli media się nie zmieniły, zostaw `--media-release-tag media-v1` i nie wgrywaj ich ponownie.
   Jeśli się zmieniły, podaj `--media-release-tag media-v2` i wgraj nowe wydania jak w punkcie 5.
2. Skopiuj nowy `questions.json`, zrób commit, `git tag v2`, `git push origin v2`.
3. Skopiuj nowy `manifest.json`, commit i `git push`.
4. Wymuś odświeżenie manifestu w jsDelivr (inaczej aplikacje zobaczą zmianę dopiero po kilku godzinach):
   otwórz `https://purge.jsdelivr.net/gh/USER/REPO@main/manifest.json`.
   Odpowiedź z `"status": "finished"` oznacza sukces.

Aplikacja sama sprawdza manifest przy starcie i raz na dobę. Gdy `dataVersion` jest wyższy niż
zapisany w telefonie, pobiera pytania, sprawdza sumę kontrolną i podmienia bazę.

Jeśli nowa baza wymaga nowszej aplikacji, ustaw `--min-app-version` na numer `versionCode`
tej aplikacji. Starsze wersje pokażą wtedy baner z prośbą o aktualizację.
