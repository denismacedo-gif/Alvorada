<p align="center">
  <img src="app/src/main/res/drawable/img_dawn_horizon_1797117810540.jpg" alt="Horizonte ao amanhecer" width="720" />
</p>

<h1 align="center">Alvorada</h1>

<h3 align="center">Seu despertador parou de gritar. Agora ele negocia com o seu cérebro.</h3>

<p align="center"><strong>Um app Android gratuito para acordar aos poucos — sem susto, sem assinatura e sem vender sua alma por um botão soneca.</strong></p>

<p align="center">
  <a href="https://developer.android.com/"><img src="https://img.shields.io/badge/Android-24%2B-3DDC84?logo=android&logoColor=white" alt="Android 24 ou superior"></a>
  <img src="https://img.shields.io/badge/pre%C3%A7o-gr%C3%A1tis-ffb703" alt="Gratuito">
  <a href="https://kotlinlang.org/"><img src="https://img.shields.io/badge/Kotlin-Compose-7F52FF?logo=kotlin&logoColor=white" alt="Kotlin e Compose"></a>
</p>

> **Gratuito.** O Alvorada não cobra para baixar ou usar os recursos implementados: o código não integra cobrança, assinatura ou paywall. A licença de reutilização do código ainda precisa ser definida pelo mantenedor — “grátis para usar” não é a mesma coisa que “licenciado para copiar”.

## O despertador que não começa com um ataque cardíaco

Você escolhe a hora em que quer estar acordado. O Alvorada começa antes dela — com janela padrão de 30 minutos, ajustável — e aumenta o volume gradualmente. A ideia: sair do sono sem a trilha sonora de uma invasão policial.

### O que ele faz

- **Despertar progressivo:** curva de volume em três fases — início suave, transição e despertar pleno. Ajuste a duração da janela e o volume máximo. O app também pode elevar o volume de alarme do sistema gradualmente e restaurá-lo ao encerrar, se essa opção estiver ativada.
- **Alarmes do seu jeito:** horário, rótulo, repetição por dia da semana, paisagem sonora e vibração configuráveis.
- **Soneca suave:** adie o despertar por alguns minutos sem reiniciar a manhã do zero.
- **Confirmação para sair da cama:** escolha deslizar, resolver contas simples ou movimentar o celular para confirmar que o “eu de amanhã” realmente apareceu.
- **Auditoria acústica do sono:** análise heurística local de sons, com estimativas de ronco/respiração, movimento e ruído. O app informa que não grava o áudio em arquivo.
- **Histórico e insights:** registre como você acordou e acompanhe seus despertares e estimativas de descanso.
- **Vibração em smartwatch compatível:** pode tentar enviar pulsos a um dispositivo vestível pareado via Bluetooth. Compatibilidade depende do relógio e do suporte Bluetooth; não é integração universal.
- **Demonstração acelerada:** experimente a sequência de despertar sem esperar meia hora. O relógio continua inocente.

## Honestidade antes do primeiro bocejo

A auditoria acústica é uma **estimativa experimental baseada em áudio**, não diagnóstico médico, polissonografia nem detector clínico de apneia. Ronco, movimento e ruído podem ser classificados incorretamente. Não use os resultados para decisões de saúde.

O áudio é analisado no dispositivo pelo código atual; a interface diz que não é gravado em arquivo. O Android exige permissão de microfone para usar a auditoria. Alarmes confiáveis também podem exigir permissões de notificações, alarmes exatos, tela cheia e exclusão da otimização de bateria. O próprio Android/fabricante pode limitar alarmes em segundo plano.

Os recursos de Bluetooth dependem do aparelho, relógio e permissões. O app não promete que todo smartwatch vibre — relógios também têm suas manias.

## Instalar e experimentar

O projeto foi instalado e testado manualmente em um dispositivo Android pelo autor. Modelo, versão do Android e roteiro detalhado desse teste não foram registrados; compatibilidade com outros aparelhos não está implícita.

O APK de depuração é um artefato de teste, não uma publicação assinada para Play Store. A execução aprovada mais recente está em [GitHub Actions](https://github.com/denismacedo-gif/Alvorada/actions/runs/49793619487); baixe `Alvorada-debug-apk` na seção **Artifacts** (disponível por 30 dias). As próximas versões aparecem na página [Build Alvorada APK](https://github.com/denismacedo-gif/Alvorada/actions/workflows/build-apk.yml). Para gerar o seu, compile localmente seguindo abaixo.

Depois de obter o APK, instale-o no Android. O sistema pode pedir autorização para instalar apps obtidos fora da loja. Abra o Alvorada e conceda somente as permissões dos recursos que quiser usar.

## Compilar localmente

**Requisitos:** Android Studio, JDK 17 e Android SDK conforme `app/build.gradle.kts`.

Windows, no PowerShell (com Git Bash instalado, necessário para executar o wrapper `gradlew`):

```powershell
& "C:\Program Files\Git\bin\bash.exe" -lc "cd /c/caminho/para/Alvorada && ./gradlew :app:testDebugUnitTest :app:assembleDebug"
```

macOS/Linux:

```sh
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

APK resultante: `app/build/outputs/apk/debug/app-debug.apk`.

Instalação em aparelho conectado e autorizado via ADB:

```sh
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## Construído com

- Kotlin e Jetpack Compose
- Room e Preferences DataStore
- AlarmManager, serviços em primeiro plano e notificações Android
- Bluetooth LE para tentativa de vibração compatível

## Para quem desenvolve

Issues e pull requests são bem-vindos. Para mudanças maiores, abra uma issue antes — o despertador já tem trabalho suficiente de manhã.

## Licença

Ainda não há um arquivo de licença no repositório. O código é público, mas **público não significa automaticamente open source com permissão de reutilização**. A licença precisa ser escolhida pelo mantenedor antes de anunciar direitos de uso, modificação ou redistribuição.

---

**Alvorada — porque “só mais cinco minutos” merece uma tecnologia menos cruel.**
