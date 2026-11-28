# Flecha Livre

Jogo de quebra-cabeça de setas para Android, feito para uso pessoal, sem anúncios e 100% offline.

- Toque numa seta: se a ponta tiver caminho livre até a borda, ela sai deslizando pelo próprio trajeto; se bater em outra, perde 1 coração (3 por jogo).
- 100 níveis x 5 jogos (500 tabuleiros gerados de forma determinística, todos com solução garantida).
- Tema claro, escuro ou seguindo o sistema.

## Build

```
cd android
.\gradlew.bat :app:testDebugUnitTest :app:assembleRelease
adb install -r app\build\outputs\apk\release\app-release.apk
```

Precisa de `android/local.properties` com `sdk.dir` apontando para o Android SDK.
