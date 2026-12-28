# Ditado

App Android de ditado com botão flutuante. Transcreve com o Whisper (Groq) e revisa o texto.
Cada pessoa usa a própria chave da Groq, digitada no app. Nenhuma chave fica neste repositório.

## Compilar (Ubuntu)

    apt-get install aapt apksigner zipalign dalvik-exchange android-sdk-platform-23
    DITADO_KS=/caminho/release.keystore DITADO_PASS=... bash build.sh

A chave de assinatura fica fora do repositório. Sem ela, atualizações não instalam por cima.

## Publicar versão

1. Subir `versionCode` e `versionName` no `AndroidManifest.xml`.
2. Compilar e criar a release `vX.Y` com o `Ditado.apk`.
3. Atualizar `version.json` na branch `main`.
