# SR mini Control

Rozszerzenie dla Hammerhead Karoo 3 do sterowania lampką z radarem iGPSPORT SR mini przez Bluetooth.

## Pola danych

| Pole | Co robi |
|---|---|
| **All light modes** | osobny przycisk dla każdego trybu lampki i OFF; najlepiej w wysokim polu na całą szerokość |
| **Light controls** | SOLID / FLASH / EFFECT / OFF; kolejne dotknięcie przełącza poziom lub efekt |
| **Light controls (slim)**, **(compact)** | to samo w mniejszym polu |
| **Light battery** | sama bateria |

Przyciskom Karoo można przypisać: następny tryb, solid, flash, effect, comet, waterfall, off, otwarcie aplikacji.

## Aplikacja na Karoo

Wszystkie tryby, alert hamowania, własne tryby (jeśli lampka je udostępnia), funkcje lampki i ustawienia jazdy.
**Light data → Show light data** pokazuje, co lampka sama zgłasza; przydaje się, gdy brakuje trybu lub funkcji.

Język (polski lub angielski) wybiera się w aplikacji, w sekcji **Język / Language**.

## Instalacja

Aktualizacja z wcześniejszej wersji SR mini Control: wystarczy zainstalować nowy plik (krok 3).


1. Usuń z Karoo rozszerzenie „Light Control for iGPSPORT” i jego wpis lampki w Sensors. Wpis radaru zostaw.
2. Zamknij aplikację iGPSPORT w telefonie.
3. Prześlij plik APK na telefon i udostępnij go aplikacji Hammerhead Companion albo zainstaluj przez USB:
   `adb install -r SR-mini-Control-0.3.0.apk`
4. Otwórz SR mini Control na Karoo i zezwól na „Nearby devices”.
5. Sensors → Add sensor → wybierz lampkę, a potem dodaj pole do ekranu jazdy.

## Budowanie

Wymaga JDK 17 i Android SDK 34.

    gradlew :protocol:test :app:testDebugUnitTest :app:assembleDebug

## Pochodzenie

Na bazie [igpsport-karoo](https://github.com/tiagodias00/igpsport-karoo) (Tiago Dias, MIT, zob. LICENSE).
Protokół: [cparfait/Bike-Light-Control](https://github.com/cparfait/Bike-Light-Control) (MIT); numery trybów i funkcji
SR mini według [igpsport-srmini-ble-py](https://github.com/newtondotcom/igpsport-srmini-ble-py) (bez kopiowania kodu).
Projekt niezależny od iGPSPORT i Hammerhead.
