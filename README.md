# Bramble

Frontend para Android que reúne todos los emuladores en una sola biblioteca: Lemon, Iron Lemon,
CapyPS5 y Kiwi360 de serie, y cualquier otro emulador instalado que se añada desde la app.
Pensado para consolas portátiles (AYN Odin 3): todo se maneja con el mando.

Web: [bramble-hub.org](https://bramble-hub.org) · Código: [git.bramble-hub.org/Bramble/Bramble](https://git.bramble-hub.org/Bramble/Bramble)
(espejo en [GitHub](https://github.com/Ghael-V/Bramble))

## Cómo funciona

- **Sistemas** (Switch, PS5/PS4, Xbox 360 y los que añadas): cada uno tiene sus carpetas de juegos
  (elegidas con el selector de Android, SAF), las extensiones o archivos que marcan un juego y su
  emulador predeterminado. Una misma carpeta de Switch sirve para Lemon y para Iron Lemon.
- **Emuladores**: cada uno dice qué sistemas emula, con qué paquete está instalado (detecta
  release, nightly, debug…) y cómo recibe el juego.
- **Juegos**: se encuentran escaneando las carpetas. En PS5/PS4 el título y la portada salen de
  `sce_sys/param.json`, `param.sfo` e `icon0.png`. Cada juego puede tener favorito, nombre,
  portada y emulador propios.

## Cómo se lanza cada emulador

| Emulador | Cómo recibe el juego |
|---|---|
| Lemon / Iron Lemon | `ACTION_VIEW` con el `content://` del archivo y permiso de lectura, a `EmulationActivity` |
| CapyPS5 | `MainActivity` con los extras `launch_elf` (ruta de `eboot.bin`) y `launch_dir` |
| Kiwi360 | Acción `dev.kiwi360.LAUNCH_GAME` al paquete (`dev.kiwi360` o `dev.kiwi360.proto`) con la ruta en el extra `path`. Las builds sin esa acción (release 0.1.0) solo se abren |

Los emuladores que reciben rutas necesitan su propio permiso de acceso a todos los archivos.

## Nombres e iconos

Los iconos de Switch y Xbox 360 van cifrados dentro del juego, así que los pide a los emuladores, que
publican un proveedor de solo lectura `<paquete>.library`:

| Emulador | Cómo identifica el juego |
|---|---|
| Lemon / Iron Lemon | `title?doc_id=<document id>`, y si no, `title?program_id=<16 hex>`. Solo conoce los juegos de su propia biblioteca |
| Kiwi360 | `title?path=<ruta absoluta>`. En ISO, nombre e icono existen cuando el juego se ha arrancado una vez |
| CapyPS5 | `title?path=<ruta de eboot.bin>`, y si no, `title?title_id=<PPSA…/CUSA…>`. Nombre e icono salen igualmente de `sce_sys` |

Bramble pregunta al escanear, al volver a la app y cuando el emulador avisa de cambios. Prueba con
todas las versiones instaladas de cada emulador (por ejemplo la nightly de Lemon si la release no
tiene el proveedor). El resultado se guarda en `titles.json`. El nombre que pongas tú en Bramble y
tu portada siempre mandan.
Las rutas solo existen para la memoria interna y las SD (`primary:` y `XXXX-XXXX:`).

Para añadir otro emulador: **Emuladores → Añadir emulador**. Hay plantillas para RetroArch,
Dolphin, AetherSX2/NetherSX2, PPSSPP y un modo genérico; los extras admiten `{path}`, `{dir}`,
`{uri}`, `{name}` y `{title}`.

## Descargas y actualizaciones

Si Lemon, Iron Lemon, CapyPS5 o Kiwi360 no están instalados, su tarjeta en **Emuladores** tiene
**Descargar**. Bramble busca la última release, descarga el APK, comprueba que instala el paquete
del emulador y abre el instalador de Android, que siempre pide confirmación. La primera vez Android
pide permitir a Bramble instalar apps.

| Emulador | Releases | APK |
|---|---|---|
| Lemon | `v*` en `git.lemon-emu.org/lemon/Lemon-Project` (GitHub de respaldo) | `Lemon-v*-standard.apk` → `dev.lemon.lemon_emulator` |
| Iron Lemon | prereleases `ironlemon-v*` en el mismo repo | `IronLemon-v*-standard.apk` → `dev.ironlemon.ironlemon_emulator` |
| CapyPS5 | `v*` en `git.capyps5.org/CapyPS5/CapyPS5` (GitHub de respaldo) | `CapyPS5-v*.apk` → `org.capyps5.emulator` |
| Kiwi360 | `v*` en `git.kiwi360.org/Kiwi360/Kiwi360` (GitHub de respaldo cuando sea público) | `Kiwi360-v*.apk` → `dev.kiwi360` |

Hasta que Kiwi360 publique su primera release, **Descargar** avisa de que no hay ninguna versión con
APK. A los emuladores que añadas tú se les puede poner una página de descarga, que se abre en el
navegador.

**Bramble se actualiza solo**, igual que Lemon y CapyPS5. Con la misma búsqueda, la versión
release de Bramble mira sus propias releases (`git.bramble-hub.org/Bramble/Bramble`, GitHub de
respaldo). Si hay una nueva, al abrirse sale un aviso con las novedades de la release y los botones
**Descargar**, **Más tarde** y **Saltar esta versión**. Descarga con progreso, comprueba que el APK es
de verdad Bramble (`dev.bramble.frontend`) y abre el instalador de Android. Una versión saltada no se
vuelve a ofrecer al abrir, pero Ajustes la sigue enseñando, con un punto en la barra y el botón
**Actualizar a la vX** junto a la versión. Las builds debug son otro paquete y no se actualizan solas.

Cada release de Bramble lleva:
- etiqueta `vX.Y.Z`, sin marcar como prerelease;
- el APK como `Bramble-vX.Y.Z.apk`;
- las novedades en la descripción (Markdown sencillo; el aviso lo enseña como texto).

Todas tienen que ir firmadas con **la misma clave**: Android no instala una actualización firmada con
otra.

**Actualizaciones de los emuladores:** al abrirse (y como mucho cada 6 h mientras sigue abierto), o desde
**Ajustes → Buscar actualizaciones**, Bramble compara la versión instalada del paquete de la
release con la última publicada. Si hay una nueva, sale un punto en **Emuladores** y el botón
**Actualizar a vX**. Las versiones nightly, debug, etc. no se comparan, porque el APK de la
release no las actualiza.

## Lo que guarda cada emulador

Los mismos proveedores dan más datos de cada juego. Bramble pregunta a todas las versiones instaladas de cada emulador
y usa la primera que conoce el juego. Si no es la que lanza, la ficha dice cuál es (por ejemplo
`dev.lemon.lemon_emulator.nightly`). Cada parte sale solo si el emulador la ofrece:

| | Lemon / Iron Lemon | CapyPS5 | Kiwi360 |
|---|---|---|---|
| Tiempo jugado | Sí | Sí, desde su versión con proveedor | Sí, desde su versión con proveedor |
| Logros | No hay en Switch | Trofeos de PS5 (los de PS4, no) | Sí, tras arrancar el juego una vez |
| Copia de la partida | Sí, con permiso en el emulador | Sí, con permiso en el emulador | Sí |
| Restaurar copia | Sí | Sí | Sí |
| Ajustes del juego | Sí | Sí | Sí |
| Capturas | Sí | No | No |

- **Ficha del juego:** el bloque **En <emulador>** tiene su tiempo, la última partida y el tamaño
  de la partida guardada, más los botones **Ajustes del juego**, **Copiar partida** y
  **Restaurar copia**. Debajo van **Trofeos** o **Logros** (progreso, los 4 últimos y
  **Ver los N**) y **Capturas** (galería; en el visor, cruceta o L1/R1 para pasar).
- **Copiar partida:** Lemon, Iron Lemon y CapyPS5 preguntan antes ("Bramble pide una copia de la
  partida") y dan el ZIP una sola vez (`<paquete>.EXPORT_SAVES`). Kiwi360 todavía lo da directamente
  por `zip_uri`. Bramble usa `EXPORT_SAVES` siempre que el emulador lo tenga, y lo guarda donde
  elijas, con el formato que el emulador vuelve a importar.
- **Restaurar copia:** eliges el ZIP y se lo pasa al emulador, que enseña su propia confirmación.
  Bramble nunca escribe partidas.
- **Logros** (sección propia): lo conseguido, juegos con logros, completados, platinos y
  gamerscore. Debajo, los últimos conseguidos y el progreso de cada juego, con filtro por sistema.
- **Tiempo jugado:** lo que cuenta el emulador y Bramble no (antes de Bramble o jugando desde el
  emulador) se suma al juego. La cuenta es lo del emulador menos las sesiones de Bramble con ese
  emulador, así que nada se cuenta dos veces. Ese tiempo no tiene fecha. Por eso solo suma en
  **Siempre** y en la ficha, no en las barras de actividad.

## Biblioteca

- **Juegos de varios discos:** van en una sola tarjeta ("2 discos"). Se agrupan por el Title ID y
  el número de disco que da el emulador, o por "disc1", "Disco 2" o "(CD1)" en el nombre del
  archivo. En la ficha se elige el disco, y por defecto sale el último jugado. Favoritos, estado y
  tiempo jugado son del juego entero.
- **Estado y colecciones:** cada juego puede estar Pendiente, Jugando, Completado o Abandonado, y en
  colecciones propias. Los dos sirven de filtro en la biblioteca. Con una colección seleccionada,
  "Editar colección" la renombra o la borra. Inicio tiene una fila "Jugando ahora".
- **"¿A qué juego?"** (dado en Inicio y en la biblioteca): elige uno al azar entre los que muestra el
  filtro, saltándose los completados y abandonados si quedan otros.
- **Vista:** cuadrícula o carrusel de portadas grandes, y tres tamaños de portada.

## Accesos directos y pantalla de inicio

- **Acceso directo:** en la ficha del juego, pide al escritorio de Android uno que abre el juego
  directamente, en su último disco. Los juegos recientes salen también al mantener pulsado el icono
  de Bramble.
- **Bramble como pantalla de inicio** (Ajustes → Sistema): activa una entrada `HOME` que está
  desactivada por defecto y abre el selector de Android. Con Bramble como inicio, B o atrás en una
  sección vuelve a Inicio en lugar de salir.

## Apariencia y copia de seguridad

- **Apariencia** (Ajustes): color de acento (cambia toda la app al momento), tamaño de portadas,
  cuadrícula o carrusel, y batería y temperatura en la cabecera de Inicio (en rojo a partir de
  42 °C).
- **Copia de seguridad:** exporta a un JSON los sistemas, emuladores, favoritos, estados,
  colecciones, estadísticas y apariencia. Al importar se combina con lo que hay (gana lo importado
  y no se borra nada). Las carpetas de juegos hay que volver a elegirlas en un equipo nuevo, porque
  el permiso de Android no viaja.

## Estadísticas

Cada juego que se abre desde Bramble es una sesión: empieza al lanzarlo y termina al volver a
Bramble. También se cierra al reabrir Bramble si Android lo cerró durante la partida, porque la
sesión abierta queda guardada. Las sesiones de menos de 20 s no cuentan.

- **Con "Acceso al uso"** (Android → Ajustes → Acceso al uso → Bramble; la pantalla de
  Estadísticas lleva un botón): cuenta solo el tiempo que el emulador estuvo en pantalla, según los
  eventos de uso de Android.
- **Sin ese permiso:** cuenta con el reloj, como mucho 6 h por sesión, y marca el tiempo con "≈".

La pantalla **Estadísticas** tiene:
- **Periodo:** 7 días, 30 días o siempre (por semanas, las últimas 12).
- **Cifras clave:** tiempo total, sesiones, juegos distintos, media por sesión y racha de días.
- **Actividad:** gráfico de barras; tocar una barra muestra su valor.
- **Repartos:** tiempo por sistema y por emulador.
- **Listas:** juegos más jugados y últimas sesiones.

La ficha de cada juego muestra su tiempo jugado y la biblioteca se puede ordenar por "Más tiempo
jugado". Las dos cosas incluyen el tiempo que cuentan los emuladores. Con **Siempre**, ese tiempo
se suma también a las cifras, a los repartos y a los más jugados ("contado por el emulador"). Las
sesiones se guardan en `sessions.json`.

## Comunidad

Inicio y Ajustes tienen los botones del Discord y de la web (bramble-hub.org) y, aparte, los de Ko-fi
y Buy Me a Coffee (los mismos enlaces que las webs de Lemon y CapyPS5). Cada 10 aperturas de Bramble sale una tarjeta que los
recuerda. Solo cuentan las aperturas reales: no volver de un juego ni que Android restaure Bramble.

## Idiomas

Bramble está en inglés y en español y sigue el idioma de Android: español si el sistema está en
español, inglés en cualquier otro. En Android 13 o superior se puede elegir solo para Bramble
(Ajustes → Apps → Bramble → Idioma).

- **Textos:** en `app/src/main/res/values/` (inglés, el predeterminado) y `values-es/` (español).
  Hay un archivo por zona: `strings.xml` (comunes, mensajes y formatos), `strings_home.xml`
  (Inicio, biblioteca y navegación), `strings_game.xml` (ficha y logros), `strings_settings.xml`
  (estadísticas, ajustes y comunidad) y `strings_emulators.xml` (emuladores y sistemas).
- **En el código:** las pantallas usan `stringResource`. El resto (repositorio, lanzador,
  formatos de tiempo) usa `Txt.get`. Las fechas, los días de la semana y los decimales salen en el
  formato del idioma.
- **Otro idioma:** crea `values-xx/` con los mismos cinco archivos traducidos y añade `xx` a
  `res/xml/locales_config.xml`.

## Mando

Cruceta para moverse, A para abrir, B para volver, Y marca favorito en la ficha del juego y
L1/R1 cambian de sección.

## Compilar

```powershell
.\gradlew.bat assembleDebug
```

El APK queda en `app/build/outputs/apk/debug/app-debug.apk` (paquete `dev.bramble.frontend.debug`).
Usa el JBR de Android Studio (`gradle.properties`) y el SDK de `local.properties`.

**Release:** `assembleRelease` genera `app-release-unsigned.apk`, sin firmar y reducido con R8. Se
firma con la clave de release, la misma que Lemon y CapyPS5. El script local `tools/sign_release.ps1`
(no se publica, igual que en CapyPS5) compila, pide la contraseña del almacén de claves una vez y
deja `dist/Bramble-vX.Y.Z.apk`, el nombre que busca el actualizador. Todas las versiones tienen que
ir firmadas con esa clave.

## Licencia

[PolyForm Shield 1.0.0](https://polyformproject.org/licenses/shield/1.0.0), igual que Kiwi360
(ver `LICENSE`). El código se puede leer, usar y modificar, pero no para hacer un producto que
compita con Bramble. Un fork que es Bramble con otra estética, otro nombre u otros iconos es
justo eso, y no está permitido. Usar partes del código en un proyecto que no sea otro frontend, sí.
Las librerías con las que se compila conservan su licencia (Apache 2.0).

Cada archivo de código y cada XML lleva su cabecera SPDX:

```kotlin
// SPDX-FileCopyrightText: 2026 Bramble Project
// SPDX-License-Identifier: LicenseRef-PolyForm-Shield-1.0.0
```

En los XML va como comentario `<!-- … -->`, justo después de `<?xml …?>`. Los archivos que no
admiten cabecera (documentación, ajustes de Gradle) están declarados en `REUSE.toml`, y los textos
de las licencias van en `LICENSES/`. El wrapper de Gradle (`gradlew`, `gradle/wrapper/`) es de
Gradle y sigue con Apache 2.0. Al crear un archivo nuevo, copia la cabecera; `reuse lint`
comprueba que no falte ninguna.
