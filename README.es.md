# Teleprompter Pro (Android)

[English](README.md) · [Русский](README.ru.md) · **Español** · [Français](README.fr.md) · [Deutsch](README.de.md) · [中文](README.zh.md)

Teleprompter para grabar en solitario y para directos: texto en desplazamiento
tras un cristal beam-splitter (espejo X/Y/XY, inversión de color), ventana
flotante sobre otras apps, seguimiento de voz sin conexión, mando Bluetooth
(HID) y panel web de control desde el móvil o el portátil.

## Interfaz

| Biblioteca de guiones | Editor | Teleprompter |
|---|---|---|
| ![Lista](docs/images/01-list.png) | ![Editor](docs/images/02-editor.png) | ![Teleprompter](docs/images/03-prompter.png) |
| **Mando web (QR)** | **Panel web** | **Ajustes** |
| ![QR](docs/images/04-web-dialog.png) | ![Panel](docs/images/05-web-panel.png) | ![Ajustes](docs/images/06-settings.png) |

Guía completa — [docs/GUIDE.es.md](docs/GUIDE.es.md).

## Compilación

Requisitos: JDK 17, Android SDK con la plataforma `android-37.2` (compileSdk 37 + minor 2), minSdk 26.

```powershell
# Windows
.\gradlew.bat assembleDebug      # app/build/outputs/apk/debug/app-debug.apk
```

```bash
# Linux/macOS
./gradlew assembleDebug
```

Verificaciones (tests, puerta de mutación, build) — en `AGENTS.md` §6;
definición de CI: `.github/workflows/ci.yml`.

## Firma de release

Sin `keystore.properties` el release se compila sin firmar (así vive la CI).
Para un APK firmado:

1. Copiar `keystore.properties.example` → `keystore.properties` (no se commitea).
2. Generar la clave con el comando del comentario en el ejemplo.
3. `.\gradlew.bat assembleRelease` → `app/build/outputs/apk/release/teleprompter-pro-1.1.0.apk`.

## Instalación

```powershell
adb install -r teleprompter-pro-1.1.0.apk
```

La ABI nativa de ASR es `arm64-v8a` (todos los móviles modernos). En dispositivos
sin arm64 la app sigue funcionando: el modo de voz informa con honestidad del
error de carga del modelo y el resto de funciones funciona.

## Inicio rápido

1. Crear un guion (o importar `.txt`/`.md`/`.docx` / intent de compartir);
   etiquetas: `[PAUSA 3 s]`, `[ACELERAR]`, `[DESACELERAR]`.
2. Abrir el teleprompter: velocidad por WPM del perfil, línea de foco, espejo e
   inversión en el panel de perfiles, continuación desde la última posición.
3. «Leer en el cristal» — ventana flotante sobre cualquier app.
4. MIC — seguimiento de voz sin conexión (modelo RU en streaming, ~28 MB desde
   assets); el glosario de términos se configura en ajustes.
5. Mando web: ajustes → mando web → código QR (misma Wi-Fi); el panel permite
   play/pausa, velocidad, reinicio y salto a segmento. El texto del guion nunca
   se envía al panel — solo números y primeras palabras de los segmentos;
   acceso con token.
6. Mando Bluetooth (teclado HID): ajustes → teclas → asignar.

## Licencia

© WTF Software. El código y los materiales del repositorio se distribuyen bajo la
[Source-Available Free Use License (No Modification)](LICENSE): usar, ejecutar y
distribuir copias sin modificar es gratuito, incluso con fines comerciales; el
código fuente puede estudiarse y auditarse. Cobrar por copias o por acceso al
software está prohibido; modificarlo requiere permiso escrito previo de
WTF Software.

Los componentes de terceros (Sherpa-ONNX, el modelo ASR y las bibliotecas)
conservan sus propias licencias — ver [THIRD-PARTY-LICENSES.md](THIRD-PARTY-LICENSES.md).

## Lista de comprobación en dispositivo

Puerta de release tras cada build; una máquina no puede verificar esto:

- [ ] Instalar los APK debug y release, primer arranque, lista vacía
- [ ] Importar `.docx` desde Archivos, intent de compartir desde otra app
- [ ] Teleprompter: iniciar/pausar, WPM arriba/abajo, pausa en `[PAUSA 3 s]`
- [ ] Espejo X/Y/XY + inversión bajo un cristal real (legibilidad)
- [ ] Cuenta 3-2-1, continuación desde la última posición tras reiniciar la app
- [ ] Overlay: arrancar sobre Notas, click-through, notificación de parada
- [ ] Voz: leer en voz alta mantiene el ancla, silencio ≥3 s → auto-pausa, toque = ancla manual
- [ ] Panel web desde el móvil: play/pausa/velocidad/salto; token equivocado → 401
- [ ] Mando BT: las teclas asignadas funcionan (la fila MASTER «en dispositivo»)
- [ ] Sesión de 30+ min: la pantalla no se apaga, sin deriva de posición
