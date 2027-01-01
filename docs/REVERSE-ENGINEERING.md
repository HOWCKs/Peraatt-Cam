# Engenharia reversa: Rabbit Cam 1.2.34 -> Peraatt-Cam MVP

Este documento registra a análise evidenciada do APK `Rabbit_Cam_1.2.34_APKPure.apk`
(30.244.909 bytes, SHA-256 abaixo) feita seguindo o catálogo de ferramentas Android do
projeto [storytold/craft-anything](https://github.com/storytold/craft-anything)
(`android_package_show`, `android_components_list`, `android_classes_find`,
`android_class_show`, `android_method_show`, `android_resources_read`,
`android_package_show` / `apk_sign`), reproduzido neste ambiente com `androguard 4.1.4`
porque o binário Rust do craft-anything não pode ser baixado neste sandbox
(egresso restrito a `github.com`, `codeload.github.com`, `api.github.com`,
`registry.npmjs.org`, `pypi.org` e `files.pythonhosted.org`; os assets de release
redirecionam para `objects.githubusercontent.com`).

Modo de análise: **Deep** (inspeção integral do pacote, manifesto, recursos, DEX e
assinatura), sem reutilização de código, assets, LUTs ou chaves do original.
O resultado é uma reconstrução *clean room* com API e comportamento próprios.

---

## 1. Evidências do pacote (`android_package_show`)

| Campo | Valor observado |
| --- | --- |
| Package | `com.rabbits.rabbitscam` |
| versionName / versionCode | `1.2.34` / `38` |
| minSdk / targetSdk / compileSdk | `32` / `37` / `37` |
| Assinatura | APK Signature Scheme v2 (`v1=false`, `v2=true`, `v3=false`) |
| Application class | `com.pairip.application.Application` (PairIP anti-tamper / licenciamento Play) |
| Orientação | `screenOrientation=1` (PORTRAIT), `launchMode=2` (singleTask) |
| Permissões | `CAMERA`, `RECORD_AUDIO`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MICROPHONE`, `POST_NOTIFICATIONS`, `ACCESS_COARSE_LOCATION`, `ACCESS_LOCAL_NETWORK`, `CHANGE_WIFI_MULTICAST_STATE`, `ACCESS_NETWORK_STATE`, `INTERNET`, `com.android.vending.BILLING`, `com.android.vending.CHECK_LICENSE`, `AD_ID`, `ACCESS_ADSERVICES_*` |
| Hardware declarado | `camera.any` (required), `microphone`, `screen.portrait`, `wifi`, `location.network`, `sensor.compass` |
| Biblioteca nativa | `lib/arm64-v8a/libandroidx.graphics.path.so` (única; todo o motor é Kotlin/DEX) |
| Entradas no ZIP | 157 (1 `classes.dex` de 6.411.236 bytes, `resources.arsc`, `assets/l10n_en.json` com 1.087 entradas, 45 arquivos em `assets/`) |

### Componentes (`android_components_list`)

* `com.rabbits.rabbitscam.MainActivity` — **única Activity da aplicação**, `exported=true`,
  filtro `MAIN`/`LAUNCHER`. Toda a navegação é interna (Compose), não via Activities.
* `com.rabbits.rabbitscam.remote.MicService` — foreground service
  (`foregroundServiceType=0x80` = microphone), `exported=false`: microfone de lapela remoto.
* `androidx.core.content.FileProvider` (`authorities=com.rabbits.rabbitscam.reports`).
* Demais componentes pertencem a bibliotecas: Billing Client (`ProxyBillingActivity*`),
  Play Core, Facebook SDK, DataTransport, ProfileInstaller, PairIP `LicenseActivity`.

Nenhum componente da aplicação é alcançável externamente além do launcher.

---

## 2. Stack identificada (`android_classes_find` + strings DEX)

* **Kotlin + Jetpack Compose** (115 classes em `com.rabbits.rabbitscam.ui`,
  composables nomeados `RabbitScreen`, `PhotoDrawer`, `SettingsDrawer`, `BunnyMenuKt`,
  `ViewfinderKt`, `PanelKt`, `HistogramScreen`, `AudioScreenKt`, `MonitorScreen`,
  `MicSenderScreen`, `ColorLabKt`, `PaywallKt`, `IntroKt`, `TeleprompterKt`...);
  `kotlin/` no ZIP com metadados Kotlin; `DebugProbesKt.bin` (coroutines).
* **Camera2** (`android.hardware.camera2`): `CONTROL_ZOOM_RATIO_RANGE`,
  `CONTROL_AE_EXPOSURE_COMPENSATION`, `CONTROL_AWB_MODE`, `CONTROL_VIDEO_STABILIZATION_MODE`,
  `SENSOR_SENSITIVITY`, `SENSOR_EXPOSURE_TIME`, `CONTROL_AF_REGIONS` — ou seja,
  motor próprio sobre Camera2, **não CameraX**.
* **GLES 3.0** para processamento de imagem (`GLES 3 (LUT ok)` / `GLES 2 (no LUT)`),
  `LutCube`, `LogPipeline`, `LutBake`, `ExtrasBake`, `RbLogCal`, `VuiColour`.
* **MediaCodec / MediaRecorder / MediaMuxer / Media3 ExoPlayer** para gravação,
  reprodução e WAV (`AudioRec`, `AudioChannels`, `Fft`, `HeadphoneMonitor`).
* **Persistência local**: SharedPreferences (`Prefs`, `AppSettings`) + `assets/l10n_en.json`
  para localização PT -> EN (1.087 chaves); storage em `DCIM/RabbitCam`.
* **Serviços / infraestrutura**: Play Billing 9.1.0, Play App Update (`app-update.properties`),
  Firebase (`transport-*`, `firebase-encoders-*`), Facebook SDK, PairIP (`com.pairip.*`),
  AndroidX Startup / ProfileInstaller / Emoji2 / Window / Core.

### Pacotes da aplicação (709 classes)

| Pacote | Classes | Responsabilidade inferida das evidências |
| --- | ---: | --- |
| `ui` | 344 | Telas Compose, desenho do viewfinder, menus, painéis, diálogos, L10n, Preferências |
| `camera` | 279 | `CameraEngine`, `DualCam`, `LutCube`, `PresetEngine`, `LogPipeline`, `WhiteBalance`, `ThermalState`, `TakeNames`, `VideoRes`, `PhotoAspect` |
| `remote` | 47 | `MicService`, `MicSender`, `RemoteHost`, `RemoteClient`, `StreamEncoder/Decoder`, `RemoteCommand` (Wi‑Fi/LAN local, `ACCESS_LOCAL_NETWORK`) |
| `audio` | 18 | `AudioRec` (WAV), `AudioChannels`, `VoiceCommand`, `VoiceCue`, `HeadphoneMonitor`, `Fft` |
| `store` | 6 | `Store`, `FreePass` (assinaturas mensal/anual/vitalícia) |
| raiz | 15 | `MainActivity`, `CrashLog`, `MetaEvents`, `BuildConfig` |

---

## 3. Mapa de navegação e funções do original

Reconstruído a partir de `assets/l10n_en.json` (1.077 strings únicas em inglês),
nomes de arquivos/composables no DEX e chaves de preferência:

```
MainActivity (portrait, Compose)
├── Viewfinder / RabbitScreen
│   ├── Action/Control plate (shutter, flash/light, LUT/look, EV, SS/EV/ISO, M/S/I, lente)
│   ├── BunnyMenu (flash, LUT, presets, WHITE BALANCE, EXPOSURE, FOCUS, ZOOM MODE, TIMER,
│   │              ASPECT RATIO, GUIDES, HORIZON LEVEL, GRID, HISTOGRAM, ZEBRA, SUN POSITION,
│   │              AUDIO · CHANNELS, DUAL CAM, EXTERNAL SSD, CLEAN VIEW)
│   ├── PhotoDrawer / Photo presets / Filtros (.cube, Lightroom XMP)
│   ├── SettingsDrawer (SETTINGS, CUSTOMIZE INTERFACE, YOUR LAYOUT, MENU OPACITY,
│   │                   INTERFACE, ON-SET TOOLS, STORAGE, FILE NAMES, LANGUAGE,
│   │                   CHECK FOR UPDATES, REPORT A PROBLEM, RATE THE APP)
│   ├── AudioScreen (MICROPHONE, CHANNELS, MONO/STEREO, WAV FORMAT, GAIN, VOICE COMMAND,
│   │                HEADPHONE MONITOR, PHONE AS A LAPEL MIC)
│   ├── ColorLab / LUT library (MY LUTS, RABBIT CAM LUTS, IMPORT LUT, .cube)
│   ├── Presets library (MY PRESETS, IMPORT PRESET, RABBITS PRESETS)
│   ├── Cinema / TimeLapse / Burst / Prompter / SunOverlay / BigHistogram
│   ├── MonitorScreen / MicSenderScreen (BE MONITOR, USE AS MONITOR, SEND THE SOUND)
│   └── Paywall / Trial / Intro / UpdateChecker
```

Recursos visuais do APK: `res/drawable-nodpi-v4/layout_mc0..mc5.jpg`, `layout_sk0..sk6.jpg`
(preview de layouts da interface), `bunny*.png`, `forged_panel.png`, `rosso_panel.png`,
`rec_knob.png`, `paywall_frame1..8.jpg`, `assets/Filtros/*.cube` e `assets/LUTsRabbit/*.cube`.
**Nenhum desses asset proprietário foi copiado para este repositório.**

---

## 4. Análise do protótipo fixado ("Moment Pro Camera — Action Plate / Concept 096")

Decomposição por medição da imagem (751×751 px; placa de x≈50–720, y≈300–575,
proporção ≈ 2,44:1):

| Elemento | Medição / material | Função mapeada no MVP |
| --- | --- | --- |
| Placa base | Raio ~24 px, borda preta fina ~2 px, sombra difusa sob a placa | Contêiner `ActionPlate` com `graphicsLayer(shadowElevation)` |
| Banda superior | Preto puro `#000000`, ~44% da altura, cantos superiores arredondados | Faixa de controle de exposição e redis |
| Banda inferior | Gradiente horizontal marrom-escuro quente (`#33201B`) à esquerda -> carvão (`#1B1A1A`) à direita; recorte central em "C" (dois cantos internos ~28 px) | Faixa de acesso rápido; entalhe para o obturador |
| Botão FVL | Círculo ~64 px, arco gradiente âmbar/laranja ~270°, fundo marrom escuro, tipografia fina "FVL" | Menu real de flash/lanterna (Auto / On / Off / Torch) |
| Separador | Linha vertical fina 1 px ao lado do FVL | Divisão visual |
| Dial criativo | Círculo ~64 px, arco multicolor segmentado (azul, ciano, magenta, laranja, verde), ícone vetorial central, pontos laterais | Menu real de cor/look (LUT .cube, WB, grade, proporção) |
| Régua EV | ~24 marcas verticais finas, marcas centrais em laranja/vermelho | Controle real de `CONTROL_AE_EXPOSURE_COMPENSATION` por arraste |
| Leituras SS / EV / ISO | Fonte técnica fina, valores sobre rótulos (`1/12k` / `0.0` / `2.4K`) | Telemetria real do `CaptureResult` (`SENSOR_EXPOSURE_TIME`, `AE_EXPOSURE_COMPENSATION`, `SENSOR_SENSITIVITY`) |
| Obturador | Círculo ~120 px, cinza claro `#D0D0D0`, anel preto de ~4 px, intersectingo as duas bandas | Foto (toque) / Vídeo (toque longo ou modo vídeo), anel vermelho ao gravar |
| Miniatura | Quadrado arredondado ~65 px, canto ~14 px, foto real | Última mídia salva pelo app (MediaStore), sem placeholder |
| Selo "SK" | Retângulo preto arredondado, "SK" em laranja-vermelho `#FF4A2A` + ícone de câmera vetorial | Seletor real de modo de captura (Foto / Vídeo / Time-lapse) |
| Seletor M / S / I | Pílula escura ~102×60 px, "S" ativa em destaque circular | Modos reais de exposição: Manual, Shutter/Auto, ISO lock (guiados pela capacidade do hardware) |
| Botão circular direito | Círculo ~60 px, fundo escuro com anel claro fino | Troca real de lente entre as câmeras disponíveis no dispositivo |

O cabeçalho "MOMENT PRO CAMERA / MPC STNDRD / Action Plate / Concept 096" é
enquadramento da folha de conceito, não parte da UI do aplicativo.

---

## 5. Decisão de arquitetura do MVP Peraatt-Cam

Stack **same/similar**: Kotlin + Jetpack Compose + Camera2 + MediaRecorder + SharedPreferences,
`minSdk 32` (igual ao original), single portrait `MainActivity`, navegação 100% Compose.

**Implementado de verdade (sem dados falsos, sem placeholders, sem emojis):**
* Preview Camera2 com seleção de lente a partir de `CameraCharacteristics` reais;
  zoom por pinça dentro de `CONTROL_ZOOM_RATIO_RANGE`; toque para foco/exposição;
  EV real; modos M/S/I condicionados a `AE_MODE_OFF` / `SENSOR_SENSITIVITY` /
  `SENSOR_EXPOSURE_TIME`; flash e lanterna reais; captura JPEG e gravação MP4/MPEG4
  com áudio; time-lapse por intervalo real; persistência de mídia no MediaStore.
* `ActionPlate` reconstruída fielmente com as proporções, cores, arcos e tipografia acima,
  todos os controles ligados ao motor de câmera.
* Navegação completa: Câmera, Galeria (mídia real do app), Configurações (abas Câmera,
  Vídeo, Interface, Armazenamento, Sobre), Biblioteca de LUT (importação real de `.cube`
  via SAF e aplicação por interpolação trilinear na foto capturada), menus de Flash,
  Cor/Look e Modo de captura, e relatório de capacidades reais do dispositivo.

**Intencionalmente não recriado no MVP:** Paywall/assinaturas, PairIP, SDK Facebook,
Firebase Analytics/Ads, monitor remoto Wi‑Fi, teleprompter, SSD externo, presets XMP
proprietários e LUTs licenciadas do Rabbit Cam. São recursos de escopo posterior,
documentados em `docs/ROADMAP.md`.
# ci trigger
