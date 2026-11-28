# TV Launcher (Android TV Box, Kotlin, minSdk 25)

Launcher leve inspirado no tvOS: dock com 5 favoritos, grade 16:9 com todos os apps,
foco por D-Pad com zoom 1.12x, borda branca e nome do app abaixo do card.

## Build local
    gradle assembleDebug        # (ou gere o wrapper antes: gradle wrapper --gradle-version 8.5)
APK: app/build/outputs/apk/debug/app-debug.apk

## GitHub Actions
Envie o projeto para o GitHub; o workflow `.github/workflows/build.yml` gera o APK
(artefato "TvLauncher-debug" na aba Actions).

## Instalar
    adb connect IP_DA_BOX:5555
    adb install -r app-debug.apk
Aperte HOME no controle e escolha "TV Launcher" -> "Sempre".

## Papel de parede
Tecla MENU (toque): escolher imagem. MENU (segurar): voltar ao gradiente.
