# Wydanie w Sklepie Play

## 1. Klucz do podpisu (raz, przed pierwszym wydaniem)

Sklep Play wymaga, żeby każdy plik aplikacji był podpisany Twoim kluczem („upload key”).
Google trzyma osobny klucz końcowy (Play App Signing), więc gdy zgubisz upload key, da się go wymienić
przez pomoc Google. Mimo to **zrób kopię zapasową pliku klucza i haseł** (np. menedżer haseł i pendrive).

1. Utwórz folder na klucz **poza projektem**, np. `C:\prawko\klucze`.
2. W PowerShell wygeneruj klucz (narzędzie `keytool` jest w Android Studio):

   ```
   & "C:\Program Files\Android\Android Studio1\jbr\bin\keytool.exe" -genkeypair -v -keystore C:\prawko\klucze\prawko-upload.jks -alias prawko -keyalg RSA -keysize 4096 -validity 10000
   ```

   Program zapyta o hasło (zapamiętaj je) i o dane właściciela (wystarczy imię i nazwisko oraz kraj `PL`).
3. W głównym folderze projektu (obok `settings.gradle.kts`) utwórz plik `keystore.properties`:

   ```
   storeFile=C:/prawko/klucze/prawko-upload.jks
   storePassword=TWOJE_HASLO
   keyAlias=prawko
   keyPassword=TWOJE_HASLO
   ```

   Ten plik jest w `.gitignore` i nigdy nie trafia do gita. Ukośniki w ścieżce mają być zwykłe (`/`).

Bez `keystore.properties` budowanie dalej działa, tylko pakiet wydania jest niepodpisany.

## 2. Zbudowanie pakietu

Przed każdym wydaniem podnieś w `app/build.gradle.kts` wartość `versionCode` o 1 i ustaw `versionName`.

```
./gradlew test assembleDebug bundleRelease
```

Gotowy plik: `app/build/outputs/bundle/release/app-release.aab`. Ten plik wgrywasz w Play Console.

## 3. Opis w Sklepie Play

**Nazwa (maks. 30 znaków):** Prawko Prestige

**Krótki opis (maks. 80 znaków):**
Egzamin teoretyczny na prawo jazdy. Pytania z oficjalnej bazy, prawdziwy czas.

**Pełny opis:**

Prawko Prestige to elegancki trening do egzaminu teoretycznego na prawo jazdy. Bez kont, bez reklam,
bez rozpraszaczy. Tylko pytania i Twój wynik.

EGZAMIN JAK W WORD
• 32 pytania: 20 podstawowych (TAK/NIE) i 12 specjalistycznych (A/B/C)
• Te same zasady czasu: 20 s na zapoznanie się z pytaniem, 15 s na odpowiedź, 50 s na pytanie specjalistyczne, 25 minut na całość
• Film odtwarza się raz, bez przewijania, tak jak na egzaminie państwowym
• Zdajesz od 68 na 74 punkty
• Tryby treningowe: same pytania podstawowe albo same specjalistyczne
• Po egzaminie przegląd odpowiedzi z filtrem tylko błędnych

NIESKOŃCZONA TRASA
• Pytania bez końca z wybranej puli
• Każda dobra odpowiedź to kolejny kilometr, licz serie i bij rekordy
• Od razu widzisz poprawną odpowiedź
• Każde pytanie pojawi się, zanim zacznie się powtarzać

WYGODA
• Kategoria prawa jazdy do wyboru (domyślnie B)
• Tryb offline: pobierz wszystkie filmy i zdjęcia raz i ucz się bez internetu
• Baza pytań aktualizuje się sama

Źródło pytań: pytania, zdjęcia i filmy pochodzą z oficjalnej bazy pytań egzaminacyjnych udostępnianej
przez Ministerstwo Infrastruktury na stronie gov.pl/web/infrastruktura/prawo-jazdy.
Aplikacja jest niezależnym projektem i nie jest powiązana z Ministerstwem Infrastruktury,
WORD ani żadnym innym urzędem.

(Zdanie o źródle i braku powiązań z urzędem jest wymagane przez zasady Google Play dla aplikacji
korzystających z informacji publicznych. Nie usuwaj go.)

## 4. Zrzuty ekranu (gotowe w `docs/sklep/`)

Telefon, pionowo, 1080 x 2400, z prawdziwymi danymi i czystym paskiem stanu (tryb demo):

1. `1_ekran_glowny.png`: ekran główny z wynikami.
2. `2_warianty.png`: wybór wariantu egzaminu.
3. `3_film_start.png`: pytanie podstawowe z filmem i limonkowym przyciskiem Start.
4. `4_specjalistyczne.png`: pytanie specjalistyczne z zaznaczoną odpowiedzią.
5. `5_wynik.png`: zdany egzamin, 73 z 74 pkt.
6. `6_przeglad_lista.png` albo `6b_przeglad_szczegol.png`: przegląd odpowiedzi
   (Sklep Play przyjmuje maksymalnie 8 zrzutów, więc wybierz jeden z tych dwóch).
7. `7_trasa.png`: nieskończona trasa po poprawnej odpowiedzi (+1 km, seria).
8. `8_koniec_trasy.png`: podsumowanie trasy z nowym rekordem.

Przy nowych zrzutach unikaj pytań, w których film lub zdjęcie ma znak wodny firmy innej niż PWPW
(np. „Zdamy.to”, „Liwona”); w sklepie wygląda to jak cudza marka.
Zrzut z emulatora: `adb exec-out screencap -p > zrzut1.png`.
Grafika „feature graphic” 1024 x 500: limonkowa kierownica z ikony na tle `#0A0B0E` i nazwa w Instrument Serif.

## 5. Prywatność

Aplikacja nie zbiera, nie wysyła ani nie udostępnia żadnych danych użytkownika. Wyniki, rekordy
i ustawienia zostają w telefonie. Do internetu łączy się tylko po pytania i media (jsDelivr, GitHub).

**Formularz „Bezpieczeństwo danych” w Play Console:**
* Czy aplikacja zbiera lub udostępnia dane? **Nie.**
* Szyfrowanie przesyłania: **Tak** (wszystkie połączenia przez HTTPS).
* Prośba o usunięcie danych: nie dotyczy (brak kont).

**Polityka prywatności:** Play Console wymaga adresu strony z polityką. Najprościej dodać plik
`privacy.md` do repozytorium danych i podać adres `https://github.com/Jaroszeek/prawko-prestige-dane/blob/main/privacy.md`.
Treść:

> Prawko Prestige nie zbiera, nie przechowuje na serwerach i nie udostępnia żadnych danych osobowych.
> Wyniki egzaminów, rekordy i ustawienia są zapisywane wyłącznie na urządzeniu użytkownika.
> Aplikacja pobiera pytania i materiały multimedialne z serwisów jsDelivr i GitHub; te serwisy,
> jak każdy serwer, mogą technicznie rejestrować adres IP urządzenia zgodnie z własnymi zasadami.
> Aplikacja nie zawiera reklam ani narzędzi analitycznych. Kontakt: ADRES_EMAIL

W miejsce `ADRES_EMAIL` wpisz adres kontaktowy, który podajesz w Play Console (będzie publiczny).

**Klasyfikacja treści:** kwestionariusz IARC, kategoria „Edukacja”. Brak przemocy, brak interakcji między użytkownikami.
**Grupa docelowa:** 16+ (kandydaci na kierowców). Nie zaznaczaj, że aplikacja jest dla dzieci.

## 6. Lista kontrolna przed wysłaniem

- [ ] Repozytorium danych działa: manifest, pytania i przykładowy plik z mediów otwierają się w przeglądarce (`tools/README.md`, punkt 6).
- [ ] `versionCode` podniesiony, `versionName` ustawiony.
- [ ] `./gradlew test` przechodzi.
- [ ] Wersja release zainstalowana na emulatorze: pierwsze uruchomienie pobiera dane, egzamin i trasa działają, film się odtwarza.
- [ ] Wersja release bez internetu po pobraniu danych: działa bez komunikatów o błędach.
- [ ] `keystore.properties` istnieje, a `bundleRelease` tworzy podpisany `app-release.aab`.
- [ ] Kopia zapasowa klucza i haseł zrobiona.
- [ ] Opis zawiera zdanie o źródle pytań i braku powiązań z urzędem.
- [ ] Polityka prywatności opublikowana, adres wpisany w Play Console.
- [ ] Formularz bezpieczeństwa danych, klasyfikacja treści i grupa docelowa wypełnione.
- [ ] Zrzuty ekranu i grafika 1024 x 500 wgrane.
- [ ] Najpierw ścieżka testów wewnętrznych (Internal testing), dopiero potem produkcja.
  Nowe konta osobiste muszą przed produkcją przejść test zamknięty z co najmniej 12 testerami przez 14 dni
  (sprawdź aktualny wymóg w Play Console, Google go zmieniał).
