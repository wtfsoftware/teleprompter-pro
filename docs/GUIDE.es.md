# Guía de Teleprompter Pro

[English](GUIDE.md) · [Русский](GUIDE.ru.md) · **Español** · [Français](GUIDE.fr.md) · [Deutsch](GUIDE.de.md) · [中文](GUIDE.zh.md)

Teleprompter para grabar en solitario y para directos. El idioma de la interfaz
sigue el del sistema (EN, RU, ES, FR, DE, ZH); en Android 13+ puedes elegir un
idioma por aplicación en los ajustes del sistema.

## Biblioteca de guiones

Los guiones son texto plano con etiquetas de control. «+» crea un guion, el
botón de lectura lanza el teleprompter de inmediato, «⋮» — cola, «Leer en el
cristal», exportar `.txt`, mover a carpeta, eliminar. La búsqueda recorre el
cuerpo de todos los guiones.

![Lista de guiones](images/01-list.png)

## Editor y etiquetas

Título + texto. Las etiquetas controlan el desplazamiento durante la lectura:

- `[PAUSA 3 s]` — parada de N segundos;
- `[ACELERAR]` / `[DESACELERAR]` — multiplicador de velocidad hasta la siguiente etiqueta.

Las etiquetas se reconocen en los seis idiomas de la interfaz; la forma canónica
de tu idioma aparece en la pista del editor (EN `[PAUSE 3s]`, `[SPEED UP]`,
`[SLOW DOWN]`; RU `[ПАУЗА 3с]`, `[УСКОРИТЬ]`, `[ЗАМЕДЛИТЬ]`; FR `[PAUSE 3 s]`,
`[ACCÉLÉRER]`, `[RALENTIR]`; DE `[PAUSE 3 s]`, `[BESCHLEUNIGEN]`,
`[VERLANGSAMEN]`; ZH `[暂停3秒]`, `[加速]`, `[减速]`).

Importación de `.txt` / `.md` / `.docx` — con el botón de importar, mediante un
intent de compartir desde otra app o pegando desde el portapapeles.

![Editor](images/02-editor.png)

## Pantalla del teleprompter

Cuenta 3-2-1 y luego desplazamiento a la velocidad del perfil (WPM) con
micropausas en la puntuación. El segmento activo se resalta, la línea de foco
fija a la altura del perfil, barra de progreso a la derecha. Barra superior:
salir, reiniciar, MIC (seguimiento de voz), WEB (mando web), velocidad −/+ en
10 WPM, fuente A-/A+, LOOP, perfil, temporizador con estimación restante. Al
salir, la lectura continúa desde la última posición.

![Pantalla del teleprompter](images/03-prompter.png)

## Mando web

WEB en la pantalla del teleprompter muestra un QR y una dirección del tipo
`http://<ip>:<port>/?t=<token>`. La misma dirección y token sirven para el panel
en el navegador del móvil u portátil de la misma red. El idioma del panel sigue
el del navegador (EN, RU, ES, FR, DE, ZH). Controles: play/pausa, paso por
segmentos, velocidad, reinicio, salto a segmento. El texto del guion nunca se
envía al panel — solo números y primeras palabras de los segmentos.

![QR del mando web](images/04-web-dialog.png)

![Panel web](images/05-web-panel.png)

## Ajustes

Perfiles de lectura (velocidad, fuente, interlineado, línea de foco, exhalación,
espejo NONE/X/Y/XY, inversión de color), glosario de términos para el modo de
voz, mapeo de teclas del mando BT (HID), copia de seguridad y restauración
(archivo `.zip`).

![Ajustes](images/06-settings.png)

## Ventana flotante

«Leer en el cristal» desde el menú del guion — el teleprompter sobre otras apps
(requiere el permiso «superponer sobre otras ventanas»). El control es una baldosa
en el panel rápido (Android 13+): play/pausa y velocidad. La ventana solo recibe
clics en su propio panel.

## Seguimiento de voz

MIC en la pantalla del teleprompter: el reconocimiento de voz sin conexión
(Sherpa-ONNX, modelo ruso en streaming) mueve el desplazamiento según la
lectura; una pausa en la voz detiene el desplazamiento, tocar un segmento es un
ancla manual. El glosario de ajustes aumenta el peso de nombres y términos al
comparar.
