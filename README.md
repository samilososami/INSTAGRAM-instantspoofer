# InstantSpoofer

Cámara virtual para las historias de Instagram. App Android + módulo Xposed (API clásica, compatible con **Vector / LSPosed**) que sustituye la cámara de Instagram por una foto o un vídeo elegido por ti.

<p align="center">
  <img src="docs/onboarding.png" width="240" alt="Bienvenida" />
  <img src="docs/main.png" width="240" alt="Pantalla principal" />
  <img src="docs/instagram.png" width="240" alt="App objetivo" />
</p>

## Qué hace

- **Onboarding a pantalla completa** con estética modo oscuro de Instagram: bienvenida con el nombre en tipografía script y gradiente → petición de root → comprobación de dependencias (Vector / Zygisk / módulo activado) → app objetivo (detecta si Instagram está instalado).
- **Autodetecta Instagram** y avisa si no está instalado.
- **Elegir imagen o vídeo** y ver una **vista previa 9:16** con esquinas redondeadas, anillo degradado y cuadrícula.
- **Recorte automático a 1 minuto** (máximo de historia de Instagram) en vídeos; las imágenes se convierten en un mp4 H.264 en bucle.
- **Iniciar cámara virtual**: activa el módulo en Vector con scope a la app objetivo, escribe el medio y `config.json` en los datos de esa app, la reinicia, la abre y muestra una **notificación persistente** con botón **Detener**.
- **Ajustes** (engranaje arriba a la derecha): elegir otra app objetivo, abrir la app automáticamente al iniciar, volver a ver el tutorial y créditos.
- Créditos y enlace al repositorio en la parte inferior.

## Requisitos

- Root con `su` (KernelSU o Magisk).
- Zygisk (NeoZygisk, Zygisk Next…) + **Vector** o LSPosed con soporte del API clásico de Xposed (`de.robv.android.xposed`).
- Android 10 o superior (minSdk 29).
- Probado en Samsung Galaxy S23 Ultra (SM-S918U1, One UI 9 / Android 17) con KernelSU + NeoZygisk + Vector 2.2.

## Instalación

1. Descarga el APK desde [Releases](../../releases).
2. Instálalo y ábrelo: el onboarding te pedirá root y activará el módulo en Vector automáticamente.
3. Concede root a InstantSpoofer en KernelSU/Magisk cuando lo pida.
4. En la pantalla principal elige una foto o vídeo y pulsa **Iniciar cámara virtual**.

## Compilar

No usa Gradle: el build es `aapt2 → javac → d8 → zipalign → apksigner` con el SDK de Android.

```bash
./build.sh
```

- Salida: `dist/InstantSpoofer-1.0.0.apk`.
- Necesita JDK 11+ y Android SDK (build-tools y platform; se autodetectan en `ANDROID_HOME` / `ANDROID_SDK_ROOT`, o en `/tools/codex/android-sdk`).
- La firma usa un keystore de debug local en `.signing/` (ignorado por git). Para distribuir una build propia, cambia la ruta/claves en `build.sh`.

## Cómo funciona

1. **MediaProcessor** copia el archivo elegido y lo normaliza a `spoofer_media.mp4`:
   - imagen → 30 frames 720×1280 H.264 con `MediaCodec` + `MediaMuxer`;
   - vídeo → remux con `MediaExtractor` + `MediaMuxer`, cortado a 60 s si hace falta.
2. **SpooferConfig** ejecuta con `su` un script que crea `/data/data/<app objetivo>/files/instantspoofer/` con `media.mp4` y `config.json` (`{"active":true,"media":"..."}`), ajustando propietario y contexto SELinux al de la app objetivo. Además habilita el módulo y fija su scope en Vector con su CLI (`/data/adb/modules/zygisk_vector/cli`), y hace `am force-stop` de la app para que recargue los hooks.
3. **Hook** (proceso de la app objetivo, `hook/HookMain`, `Camera2Hook`, `HookState`):
   - `CameraManager.openCamera`, `CameraDeviceImpl.createCaptureSession*`, `CaptureRequest.Builder.addTarget/removeTarget/build`, `ImageReader.newInstance`.
   - Cambia las salidas reales de la cámara por un `Surface` dummy y reproduce el medio en las superficies reales de la app: `MediaPlayer` en loop para la preview y un hilo `MediaCodec` decoder para superficies de tipo ImageReader.
   - Un poller lee `config.json` cada 600 ms; cuando se escribe `{"active":false}` (botón Detener o acción de la notificación) se libera la reproducción.
4. **SpooferService**: servicio en primer plano con la notificación "InstantSpoofer está activo" y acción **Detener**.

## Estructura

```
app/src/main/java/com/samilososami/instantspoofer/
├── MainActivity.java        pantalla principal
├── OnboardingActivity.java  tutorial de 4 pantallas
├── SettingsActivity.java    app objetivo, opciones y créditos
├── SpooferService.java      notificación persistente + detener
├── hook/                    módulo Xposed (HookMain, Camera2Hook, HookState, FeedThread)
├── ui/                      vistas propias (gradiente, preview 9:16, helpers)
└── util/                    Prefs, Root, Deps, SpooferConfig, MediaProcessor
```

## Limitaciones

- Solo engancha la API **Camera2** (no Camera1). No funciona con apps que usen la cámara antigua.
- Los `ImageReader` en formato JPEG no se alimentan; sí las superficies de preview y los readers YUV/PRIVATE.
- Si reinstalas la app y KernelSU le asigna otro UID, tendrás que volver a concederle root en KernelSU.
- Si el sistema mata el proceso de InstantSpoofer mientras la cámara está activa, el aviso persistente desaparece; vuelve a abrir la app y pulsa Detener/Iniciar.
- Proyecto personal/educativo, sin garantías.

## Créditos

Creado por **Sami González Kamel** ([@samilososami](https://github.com/samilososami)).

La técnica de hook de cámara virtual está inspirada en [Yaahua/vcam](https://github.com/Yaahua/vcam) (MIT, Copyright (c) 2021 w2016561536).

## Licencia

MIT — consulta [LICENSE](LICENSE).
