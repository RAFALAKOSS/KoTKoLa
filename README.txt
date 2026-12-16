KoT KoLa na Androida - animowana tapeta (ekran główny + ekran blokady)
=====================================================================

Co to jest
  Aplikacja-tapeta: Kola (te same wycięte zdjęcia co na Windows) chodzi, siada, patrzy, leży,
  myje się i śpi (Zzz). Dotknij jej = "Miau!" i podskok.
  Tapeta animowana jest jedyną zwykłą drogą, żeby coś chodziło po pulpicie ORAZ po ekranie blokady
  (zwykłe aplikacje nie mogą rysować na blokadzie). Tło wybierasz w aplikacji (własne zdjęcie).

UWAGA: ten projekt NIE był skompilowany ani uruchomiony na telefonie - nie miałem tu Androida SDK.
  Kod jest napisany starannie, ale pierwsze budowanie może wypluć drobny błąd do poprawki.

Jak dostać plik APK (najłatwiej, bez Android Studio) - przez GitHub:
  1. Załóż konto na github.com, kliknij New repository (np. "kotkola"), Create.
  2. "uploading an existing file" -> przeciągnij CAŁĄ zawartość tego folderu
     (razem z ukrytym folderem .github!) -> Commit changes.
  3. Zakładka Actions -> "Zbuduj APK" -> poczekaj ~5 min -> na dole "Artifacts" -> KoTKoLa-apk (zip z app-debug.apk).
  4. Wyślij apk na telefon, otwórz (zezwól na instalację z nieznanych źródeł).

Albo Android Studio: File > Open (ten folder) > Build > Build APK(s).

Użycie
  Otwórz aplikację "KoT KoLa" -> suwaki (rozmiar, prędkość, wysokość chodzenia), wybór tła ->
  "Ustaw jako tapetę" -> wybierz ekran główny i/lub blokady.
  Uwaga: niektóre telefony (np. część Samsungów/Xiaomi) pozwalają na animowaną tapetę tylko na ekranie głównym,
  na blokadzie zostaje wtedy zwykłe zdjęcie. To ograniczenie producenta.
