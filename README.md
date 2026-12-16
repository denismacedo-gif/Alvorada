# Alvorada

Despertador Android progressivo, com uma janela de até 30 minutos para um despertar gradual. O app oferece alarmes configuráveis, curva de volume progressivo, monitoramento de sono e telas de análise.

## Estado do projeto

O app foi instalado em um dispositivo Android e passou por teste manual funcional em 15/12/2026, conforme registro do autor. O modelo do dispositivo, a versão do Android e os cenários exercitados não foram anotados. Esse teste confirma a execução observada naquele aparelho, mas não substitui testes automatizados nem garante compatibilidade com outros dispositivos.

## Requisitos

- Android Studio compatível com Android Gradle Plugin e Gradle Wrapper declarados neste repositório.
- JDK configurado para a versão exigida pelo Gradle Wrapper.
- Android SDK instalado conforme `compileSdk` em `app/build.gradle.kts`.
- Dispositivo Android ou emulador com API igual ou superior ao `minSdk` declarado pelo app.

## Compilar e testar

No Windows:

```powershell
.\gradlew.bat testDebugUnitTest assembleDebug
```

No macOS/Linux:

```sh
./gradlew testDebugUnitTest assembleDebug
```

O APK de depuração é gerado em `app/build/outputs/apk/debug/`. Para instalar em um dispositivo autorizado com ADB conectado:

```sh
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## Configuração de credenciais

Não versione `.env`, chaves de API, senhas ou arquivos de assinatura. Use `.env.example` como referência e mantenha os valores reais apenas localmente ou em secrets do CI. A configuração de assinatura de release deve ser fornecida por secrets/variáveis de ambiente fora do repositório.

## Publicação

A automação em `.github/workflows/build-apk.yml` compila o app e publica o artefato conforme os eventos configurados no workflow. Revise as permissões e secrets do repositório antes de habilitar uma publicação de release.
