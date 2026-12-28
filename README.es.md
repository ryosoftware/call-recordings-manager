# Gestor de grabaciones de llamadas

[English](README.md) · **Español**

Aplicación Android nativa para consultar, reproducir, compartir y eliminar las grabaciones de
llamadas que crea una aplicación grabadora externa. **La aplicación no graba llamadas**: solo
gestiona los archivos de audio que ya existen.

- Lista agrupada por día, de más reciente a más antigua.
- Una segunda vista por contacto o número: quiénes tienen grabaciones y todas las del que se toca.
- Para cada grabación: hora, número, nombre y foto del contacto, duración («4 min 3 s») y tipo
  de llamada (entrante/saliente) cuando se puede asociar de forma fiable con el registro de
  llamadas.
- Buscador siempre visible sobre la lista, por nombre del contacto, número o comentario.
- Reproducción en un panel fijo inferior, compartir (`ACTION_SEND`) y eliminar con confirmación.
- Selección múltiple con una pulsación larga, para eliminar varias grabaciones a la vez.
- Grabaciones favoritas, marcadas con una estrella, y un filtro en la barra superior que muestra
  solo esas.
- Un comentario en cualquier grabación, visible en su ficha.
- Una marca en las grabaciones añadidas desde la última vez que se usó la aplicación.
- Borrado automático opcional de las grabaciones antiguas, que respeta las favoritas y las que
  tienen comentario.
- Ajustes: directorio (Storage Access Framework), formato del nombre de archivo (expresión regular
  y formatos de fecha y hora, con un ejemplo de nombre), estado de los permisos, vista inicial,
  vibración al tocar y borrado automático.
- Tema del sistema (claro/oscuro) con color dinámico (Android 12+).
- Interfaz en inglés (por defecto) y en español.

## Tecnologías

Kotlin, Jetpack Compose, Material 3, MVVM, Coroutines/Flow, Hilt, DataStore, Navigation Compose,
Media3 (ExoPlayer), Coil 3 (fotos de contacto), libphonenumber (comparación de números) y
kotlinx.serialization (caché de duraciones). Pruebas con JUnit 4, Turbine,
kotlinx-coroutines-test y Compose UI Test.

Versiones de compilación: AGP 9.5 (Kotlin integrado), Gradle 9.9, Kotlin 2.4.21 (fijado por
compatibilidad con Hilt 2.61) y KSP. Las versiones están en
[gradle/libs.versions.toml](gradle/libs.versions.toml).

## Compatibilidad con Android

| Parámetro     | Valor                                                  |
|---------------|--------------------------------------------------------|
| `minSdk`      | 26 (Android 8.0)                                       |
| `targetSdk`   | 37                                                     |
| `compileSdk`  | 37.2 (lo exige el BOM de Compose)                      |
| applicationId | `com.ryosoftware.call_recordings_manager`              |

Consideraciones de compatibilidad:

- El color dinámico solo existe en Android 12 (API 31) o superior. En versiones anteriores se usa
  la paleta estática de la aplicación.
- Los grupos con nombre de las expresiones regulares se leen con `java.util.regex.Matcher.group(String)`,
  disponible desde API 26.
- El acceso a archivos usa siempre SAF, así que no depende de los cambios de almacenamiento
  (scoped storage) de cada versión.

## Idiomas

La interfaz está en inglés y en español:

- [app/src/main/res/values/strings.xml](app/src/main/res/values/strings.xml): textos en inglés.
  Es el idioma por defecto, el que se usa con cualquier idioma del sistema que no sea el español.
- [app/src/main/res/values-es/strings.xml](app/src/main/res/values-es/strings.xml): textos en
  español, que se usan cuando el idioma del sistema es el español (de cualquier país).

Un texto nuevo debe añadirse a los dos archivos; lint avisa si falta una traducción
(`MissingTranslation`). Los textos que no se traducen se marcan con `translatable="false"` y solo
están en `values/`. Las fechas y horas se formatean con el idioma y la región del sistema.

## Arquitectura y organización

MVVM con capas separadas. El dominio es Kotlin puro (sin dependencias de Android) y se prueba con
pruebas unitarias de JVM.

```
app/src/main/java/com/ryosoftware/call_recordings_manager/
├── domain/                 Lógica de negocio, sin Android
│   ├── model/              Modelos (Recording, PhoneCall, ContactInfo, FileNamePatternConfig, …)
│   ├── parser/             Validación del patrón e interpretación de nombres de archivo
│   ├── matching/           Asociación grabación ↔ llamada y comparación de números
│   ├── grouping/           Agrupación por día y por contacto
│   ├── search/             Búsqueda por nombre, número o comentario
│   ├── repository/         Interfaces que implementa la capa data
│   └── usecase/            Casos de uso (observar grabaciones, eliminar, guardar patrón, …)
├── data/                   Implementaciones con APIs de Android
│   ├── storage/            SAF, lectura de duraciones y su caché JSON
│   ├── settings/           Ajustes en DataStore
│   ├── contacts/           Búsqueda de contactos (PhoneLookup) con caché
│   ├── phone/              Registro de llamadas y región del dispositivo
│   ├── permission/         Estado de los permisos en tiempo de ejecución
│   └── background/         Trabajo diario del borrado automático (JobScheduler)
├── player/                 Reproductor (interfaz AudioPlayer e implementación Media3)
├── presentation/           Compose: pantallas, ViewModels, navegación y tema
│   ├── recordings/         Lista, panel del reproductor, diálogos
│   ├── settings/           Ajustes, permisos
│   ├── common/             Utilidades compartidas (permisos, compartir, llamar, formatos)
│   ├── navigation/
│   └── theme/
└── di/                     Módulos de Hilt
```

Flujo de datos de la lista: `ObserveRecordingsUseCase` combina los ajustes y el contenido del
directorio y produce un `Flow`. Para cada carga:

1. Lista los archivos `audio/*` del directorio.
2. Interpreta los nombres con el patrón configurado.
3. Asocia las grabaciones con el registro de llamadas, si hay permiso (una sola consulta).
4. Muestra la lista enseguida, con las duraciones que ya están en la caché y los contactos que
   ya se buscaron antes.
5. Completa a la vez, de forma progresiva:
   - los contactos que faltan, si hay permiso, en lotes de 20 números, empezando por las
     grabaciones más recientes;
   - las duraciones que faltan, en lotes de 16 archivos.

`RecordingsViewModel` lo expone como `StateFlow` a la interfaz, filtrado por la búsqueda actual.

La lista se vuelve a cargar al volver a la pantalla, con el botón de actualizar o deslizando hacia
abajo y, mientras la pantalla está visible, cuando cambia la carpeta de grabaciones (en este último
caso sin indicador de progreso, cuando los cambios llevan un segundo sin producirse). Esa recarga
automática depende de las notificaciones del proveedor de almacenamiento, que algunos proveedores
pueden no enviar; siempre quedan la actualización manual y la recarga al volver a la aplicación.
Una grabación que todavía está en curso puede aparecer antes de que se pueda leer su duración.

## Pantalla principal

Cada grabación de la lista se muestra así:

```
Nombre del contacto                    Foto
↙ Número
💬 Comentario                                   (solo si lo tiene)
🕒 Hora · duración                 Nueva   ★    («Nueva» si lo es, ★ en las favoritas)
📄 Tipo de archivo · tamaño                     (solo tras tocar la ficha)
─────────────────────────────────────────────   (línea y barra solo tras tocar la ficha)
 ▶   Llamar   Contacto   ☆   💬   Compartir   Eliminar
```

- Sin contacto, el número ocupa la primera línea y no se repite.
- La foto solo aparece si el contacto tiene una y hay permiso de contactos; no hay imagen
  sustituta.
- La flecha indica llamada entrante (↙) o saliente (↗). Solo aparece cuando la grabación se ha
  asociado de forma fiable con una llamada del registro.
- La duración se escribe con símbolos de unidad, omitiendo las unidades que valen cero: «3 s»,
  «4 min 3 s», «2 h 3 s» (los lectores de pantalla la leen con las palabras completas). Mientras
  se calcula se muestra «…», y «—» si no se puede leer.
- Mientras una ficha está abierta muestra además el tipo de archivo (su extensión, p. ej. «M4A») y
  el tamaño.
- Tocar una ficha muestra u oculta su barra de acciones, separada por una línea horizontal: ▶
  (pausa mientras suena), llamar, ver todas las grabaciones de ese contacto o número, favorita,
  comentario, compartir y eliminar (con confirmación), alineadas a la derecha (en pantallas estrechas pasan a
  una segunda línea). Solo una ficha la muestra a la vez, y sigue abierta después de usar una
  acción. La reproducción solo empieza con el ▶ de la barra; tocar la
  ficha nunca reproduce.
- El icono de llamar solo aparece en dispositivos que pueden hacer llamadas de voz.
- Una pulsación larga en una ficha inicia la selección múltiple: las fichas muestran una casilla,
  un toque las selecciona o deselecciona y la barra superior muestra cuántas hay seleccionadas, ✕ y
  eliminar (con una confirmación que indica cuántos archivos se eliminarán) en lugar de actualizar y
  ajustes. Se sale con ✕, con atrás o deseleccionando la última. Mientras tanto el buscador está
  desactivado, para que no se oculte ninguna grabación seleccionada.
- El botón atrás del sistema deshace una cosa en cada pulsación, en este orden: sale de la
  selección múltiple, cierra el reproductor, oculta la barra de acciones abierta y vuelve de un
  contacto a la lista desde la que se abrió. Si no hay nada de esto, sale de la aplicación.
- Las fechas (cabeceras de día y confirmación de borrado) usan el formato medio del sistema, sin el
  año cuando es el actual, y llevan delante «Hoy» o «Ayer» si corresponde («Ayer, 25 dic»).
- Mientras la lista se desplaza aparece un tirador en el borde derecho, que desaparece poco
  después de detenerse. Al arrastrarlo la lista avanza rápido y un globo muestra la fecha del día
  por el que va. No aparece en listas de menos de unas tres pantallas.
- Los botones y las fichas responden con una vibración breve, igual que al arrastrar ese tirador
  cada vez que la lista llega a otro día y al mover la barra de posición del reproductor (unas 20
  vibraciones a lo largo de ella, como mucho una por segundo de audio). Está activada por defecto y
  se puede desactivar en Ajustes; además sigue el ajuste de vibración al tocar del sistema y no
  necesita permiso.

El reproductor es un panel fijo en la parte inferior mientras hay una grabación cargada:

```
 Foto  Nombre (o número)                   ⏸  ✕
       Número (solo si hay nombre de contacto)
       🕒 Fecha · duración
 ━━━━━━━━━━━━━━●──────────────────────────────
```

- Indica qué grabación está cargada: foto del contacto (si la tiene), nombre o número, el número
  debajo del nombre, y fecha y duración. La ficha de esa grabación aparece además resaltada en la
  lista mientras el panel está abierto, también con la reproducción en pausa.
- Pulsar ▶ en otra grabación cambia la que se reproduce; ✕ cierra el panel.
- La barra de posición se puede arrastrar o tocar. No muestra tiempos; los lectores de pantalla
  anuncian la posición y el total.
- Cuando la aplicación pasa a segundo plano, la reproducción se pausa y conserva la posición.
  Girar la pantalla no la pausa.
- Los errores (archivo inexistente, sin permiso, formato no compatible) ocultan el botón de
  reproducir/pausar y sustituyen la barra de posición por un mensaje.
  El de falta de permiso tiene además un botón que abre *Ajustes*, para volver a seleccionar la
  carpeta.

### Favoritas

- La estrella de la barra de acciones de una grabación la marca o desmarca como favorita. Por
  defecto las grabaciones no son favoritas.
- Una favorita muestra además una estrella al final de la línea de la hora, esté la ficha abierta o
  no; tocarla le quita la marca (durante la selección múltiple solo selecciona la ficha).
- La estrella de la barra superior muestra solo las favoritas, combinadas con la búsqueda. En la
  vista por contacto aparecen los que tienen alguna favorita, contando solo esas, y un contacto
  abierto muestra solo las suyas. Al abrir la aplicación está siempre desmarcada.
- Las favoritas se recuerdan por el nombre del archivo, así que se conservan al volver a
  seleccionar la carpeta. Eliminar una grabación desde la aplicación borra su marca.

### Comentarios

- El botón de comentario de la barra de acciones de una grabación abre un diálogo para escribir o
  cambiar su comentario, o eliminarlo. Atrás lo cierra sin guardar; tocar fuera no lo cierra.
- El comentario se muestra siempre en la ficha, entre el número y la hora: hasta tres líneas con la
  ficha cerrada y entero con ella abierta.
- Como las favoritas, los comentarios se recuerdan por el nombre del archivo, así que se conservan
  al volver a seleccionar la carpeta. Eliminar una grabación desde la aplicación borra su
  comentario.

### Grabaciones nuevas

- Una grabación es nueva cuando su archivo se escribió después de la última vez que saliste de la
  aplicación (si el almacenamiento no da esa fecha, se usa la del nombre del archivo). Su ficha
  muestra la etiqueta «Nueva» en la línea de la hora y, en la vista por contacto, el recuento de
  cada uno indica cuántas son nuevas.
- Las marcas se mantienen hasta que sales de la aplicación y vuelves a entrar. Las grabaciones que
  llegan mientras está abierta también se marcan.
- Cuenta cualquier salida, también llamar, compartir con otra aplicación o apagar la pantalla.
  Girar la pantalla o ir a los ajustes de la aplicación, no.
- La primera vez que se usa la aplicación no se marca nada de lo que ya hay.

### Borrado automático

Desactivado por defecto. Al activarlo en *Ajustes → Borrado automático*, las grabaciones de más
días que los elegidos (de 1 a 9999; se proponen 90) **se eliminan del dispositivo y no se pueden
recuperar**.

- Antes de activarlo, o de cambiar los días, un diálogo indica cuántas grabaciones se eliminarían
  en ese momento. Desactivarlo tiene efecto inmediato.
- Las favoritas y las grabaciones con comentario no se eliminan nunca de forma automática, ni
  tampoco la que está en el reproductor o aquella cuyo comentario se está escribiendo.
- La antigüedad se cuenta desde la más reciente entre la fecha del nombre y la fecha de
  modificación del archivo, en periodos de 24 horas.
- Solo se consideran los archivos de audio de la carpeta configurada cuyo nombre coincide con el
  patrón.
- Al seleccionar otra carpeta o cambiar el formato de los nombres se desactiva.
- Se ejecuta al entrar en la aplicación y una vez al día en segundo plano (el sistema decide
  cuándo). No muestra ninguna notificación; en la siguiente entrada un mensaje indica cuántas
  grabaciones se han eliminado automáticamente desde la anterior.

### Vista por contacto

El icono de la barra superior cambia entre todas las grabaciones y la lista de contactos y números,
ordenada por su última grabación. *Ajustes → Vista inicial* elige la que se muestra al abrir la
aplicación (todas las grabaciones por defecto); el icono de la barra superior también cambia ese
ajuste, así que la aplicación se abre en la última vista elegida. Cada contacto o número se muestra
así:

```
Nombre del contacto            Foto
Números
3 grabaciones · 1 nueva     (la segunda parte solo si hay alguna nueva)
Última: fecha
```

- Sin contacto, el número ocupa la primera línea y no se repite.
- Con permiso de contactos, las grabaciones de un contacto van juntas sea cual sea el número. Sin
  él, y para los números sin contacto, van juntos los distintos formatos de un mismo número.
- Al tocar uno se muestran todas sus grabaciones, con las mismas acciones, selección múltiple,
  reproductor y desplazamiento rápido que en la lista completa. La flecha o atrás vuelven a la
  lista de contactos, que sigue donde estaba.
- El botón de la barra de acciones de una grabación de la lista completa también muestra todas las
  de su contacto o número. Al volver se regresa a la lista completa, donde estaba y con su
  búsqueda; la vista que se muestra al abrir la aplicación no cambia.
- El buscador también actúa sobre los contactos: se muestran los que tienen alguna grabación que
  coincide, con todas sus grabaciones. Se oculta mientras hay uno abierto y se conserva al volver.

## Configuración inicial

Al instalar la aplicación:

- **Directorio**: el valor por defecto es `/sdcard/Recordings/CallRecordings`. Android exige que
  el usuario conceda acceso con el selector del sistema: en *Ajustes → Carpeta de grabaciones*
  se pulsa *Seleccionar carpeta*. Sin ese acceso, la lista muestra un aviso.
- **Formato de nombre**: el valor por defecto corresponde a la grabadora actual, con nombres del
  tipo `CallRecord_20261216-181652_684523524.m4a`:
  - Patrón: `^CallRecord_(?<date>\d{8})-(?<time>\d{6})_(?<phone>.+)$`
  - Formato de fecha `yyyyMMdd` y formato de hora `HHmmss`
- **Permisos opcionales**: contactos y registro de llamadas. Se pueden conceder desde el aviso de
  la lista o desde *Ajustes → Permisos*. El permiso de teléfono, para llamar directamente, se pide
  en la primera llamada o se concede también ahí.

## Interpretación de los nombres de archivo

Pasos para cada archivo:

1. Se descartan los archivos cuyo tipo MIME no es `audio/*`.
2. Se quita la extensión del nombre: la expresión regular se aplica al nombre sin extensión.
3. La expresión regular se busca dentro del nombre, así que puede coincidir solo con una parte si
   no está anclada con `^` y `$` (la que viene por defecto lo está). Tiene que contener tres
   grupos con nombre:
   - `date`: la fecha, interpretada con el formato de fecha.
   - `time`: la hora, interpretada con el formato de hora.
   - `phone`: el número de teléfono, tal como aparece en el nombre.
4. Los formatos usan la sintaxis de `java.time.format.DateTimeFormatter` (por ejemplo,
   `yyyyMMdd`, `dd-MM-yyyy`, `HHmmss`, `HH.mm.ss`). Se interpretan en modo estricto, así que se
   rechazan fechas imposibles como el 30 de febrero. La fecha y la hora deben estar completas;
   la precisión es de segundos.
5. Los archivos que no coinciden con el patrón, o cuya fecha u hora no se pueden interpretar,
   **no se muestran**. No se avisa de ello.

La fecha y la hora del nombre son hora local, sin zona horaria. Se convierten con la zona horaria
actual del dispositivo.

El patrón se valida antes de guardarlo: expresión válida, grupos obligatorios presentes y formatos
correctos.

### Cómo añadir nuevos formatos de nombre

No hace falta cambiar el código, pero sí conocer las expresiones regulares. *Ajustes → Formato de
los nombres de archivo* tiene tres campos, siempre visibles:

- **Patrón**: una expresión regular de Java que se aplica al nombre del archivo **sin la
  extensión**, con los grupos con nombre `(?<date>…)`, `(?<time>…)` y `(?<phone>…)`, cada uno donde
  aparece ese dato en el nombre.
- **Formato de fecha** y **Formato de hora**: los patrones de `java.time` del texto que capturan
  los grupos `date` y `time`. La expresión debe coincidir exactamente con ese texto.

Formatos habituales y la parte de la expresión que coincide con ellos:

| Formato de fecha | Regex                 | Formato de hora | Regex                 |
|------------------|-----------------------|-----------------|-----------------------|
| `yyyyMMdd`       | `\d{8}`               | `HHmmss`        | `\d{6}`               |
| `yyyy-MM-dd`     | `\d{4}-\d{2}-\d{2}`   | `HH-mm-ss`      | `\d{2}-\d{2}-\d{2}`   |
| `ddMMyyyy`       | `\d{8}`               | `HH.mm.ss`      | `\d{2}\.\d{2}\.\d{2}` |
| `dd.MM.yyyy`     | `\d{2}\.\d{2}\.\d{4}` | `HHmm`          | `\d{4}`               |

Con un formato de hora sin segundos, puede que una grabación no se asocie con su llamada del
registro, así que puede faltar el tipo de llamada.

Debajo de los campos aparece un **ejemplo de nombre de archivo válido** (con `.m4a`), generado a
partir de la expresión y comprobado con el mismo intérprete que lee los archivos. Si el patrón o
un formato tienen errores, se indica y el campo muestra el motivo. No se genera ejemplo cuando los
formatos no encajan con la expresión, o cuando esta usa construcciones que el generador no entiende
(lookarounds, referencias hacia atrás, opciones en línea, propiedades Unicode…); esto no impide
guardar.

*Restaurar formato inicial* rellena los tres campos con los valores por defecto. Nada se aplica
hasta pulsar *Guardar*. La expresión por defecto y dos escritas a mano:

| Nombre de ejemplo (sin extensión)      | Expresión regular                                                             | Fecha        | Hora       |
|----------------------------------------|-------------------------------------------------------------------------------|--------------|------------|
| `CallRecord_20261216-181652_684523524` | `^CallRecord_(?<date>\d{8})-(?<time>\d{6})_(?<phone>.+)$`                     | `yyyyMMdd`   | `HHmmss`   |
| `684523524_16-12-2026_18.16.52`        | `^(?<phone>[+\d]+)_(?<date>\d{2}-\d{2}-\d{4})_(?<time>\d{2}\.\d{2}\.\d{2})$` | `dd-MM-yyyy` | `HH.mm.ss` |
| `REC 20261216181652 de 684523524`      | `(?<date>\d{8})(?<time>\d{6}) de (?<phone>\d+)`                               | `yyyyMMdd`   | `HHmmss`   |

Para cambiar el patrón **por defecto** (el de una instalación nueva), hay que modificar
`FileNamePatternConfig.DEFAULT` en
[domain/model/FileNamePatternConfig.kt](app/src/main/java/com/ryosoftware/call_recordings_manager/domain/model/FileNamePatternConfig.kt)
y añadir el caso correspondiente a las pruebas de `FileNameParserTest`.

## Permisos y sus limitaciones

| Permiso / acceso      | Uso                                                       | Si no se concede |
|-----------------------|-----------------------------------------------------------|------------------|
| Acceso SAF al directorio | Listar, reproducir, compartir y eliminar las grabaciones | No se muestra ninguna grabación; aparece un aviso |
| `READ_CONTACTS`       | Nombre y foto del contacto (búsqueda `PhoneLookup`)       | Se muestra solo el número, sin foto |
| `READ_CALL_LOG`       | Tipo de llamada (entrante/saliente)                       | No se muestra el tipo de llamada |
| `CALL_PHONE`          | Llamar desde la barra de acciones; se pide al primer toque o desde Ajustes | Se abre el marcador con el número |
| `RECEIVE_BOOT_COMPLETED` | Conservar el trabajo diario del borrado automático tras reiniciar | Se concede al instalar |

- La aplicación **no** pide permisos amplios de almacenamiento (`READ_EXTERNAL_STORAGE`,
  `MANAGE_EXTERNAL_STORAGE`, `READ_MEDIA_AUDIO`). Solo accede al directorio que elige el usuario
  con SAF, y el acceso concedido se conserva entre reinicios.
- Al compartir, se envía la URI del documento con un permiso temporal de lectura para la
  aplicación receptora.
- Solo se pueden eliminar archivos de audio que estén dentro del directorio configurado y cuyo
  nombre coincida con el patrón actual.
- `READ_CALL_LOG` es un permiso restringido por la política de Google Play. La aplicación no se
  distribuye por Google Play, así que se solicita en tiempo de ejecución como cualquier otro
  permiso peligroso. Publicarla en Google Play exigiría la declaración y aprobación de ese
  permiso.
- Los avisos de permisos de la lista se pueden ocultar; ocultarlos es persistente. El estado de
  los permisos de contactos, registro de llamadas y teléfono, y el botón para concederlos, siguen
  disponibles en *Ajustes → Permisos*. Si el usuario ha denegado uno de ellos de forma
  permanente, el botón abre la pantalla de información de la aplicación en los ajustes del
  sistema. `CALL_PHONE` no tiene aviso en la lista, y su tarjeta solo aparece en dispositivos que
  pueden hacer llamadas.
- La búsqueda de contactos usa `PhoneLookup` del sistema, que compara números según la región
  del dispositivo. Un número guardado con prefijo internacional puede no coincidir con un número
  del nombre de archivo sin prefijo si la región del dispositivo no es la del número.

## Búsqueda

El campo de búsqueda, siempre visible sobre la lista, filtra mientras se escribe
([domain/search/RecordingSearch.kt](app/src/main/java/com/ryosoftware/call_recordings_manager/domain/search/RecordingSearch.kt)):

- **Nombre**: el texto se busca en cualquier parte del nombre del contacto, sin distinguir
  mayúsculas, acentos ni espacios repetidos (`marta sol` encuentra «Marta Soler Rovira»).
- **Número**: si el texto solo tiene dígitos y separadores (espacios, `+`, `-`, `.`, `/`,
  paréntesis), sus dígitos se buscan en cualquier parte de los dígitos del número: `684 52`
  encuentra 684523524. El prefijo de país no se trata de forma especial: `+34 684` encuentra
  +34684523524, pero no 684523524.
- **Comentario**: como el nombre, el texto se busca en cualquier parte del comentario de la
  grabación, sin distinguir mayúsculas, acentos ni espacios o saltos de línea repetidos. Un texto
  con solo dígitos también se busca en los comentarios.
- Solo se muestran los días con resultados, y cada cabecera cuenta solo las grabaciones
  encontradas. Si no hay ninguna, se indica «Sin resultados».
- La búsqueda no se guarda: al cerrar la app, la lista vuelve a mostrarse completa.

## Asociación entre llamadas y grabaciones

La asociación con el registro de llamadas es **opcional**: nunca se oculta una grabación válida
por no tener llamada asociada. Está implementada en
[domain/matching/CallRecordingMatcher.kt](app/src/main/java/com/ryosoftware/call_recordings_manager/domain/matching/CallRecordingMatcher.kt).

1. **Llamadas candidatas**: solo se consideran llamadas entrantes y salientes; las perdidas,
   rechazadas, bloqueadas, etc. no cuentan. Se consulta el registro entre un día antes de la
   grabación más antigua y un día después de la más reciente.
2. **Número**: el número del nombre de archivo y el del registro deben coincidir según
   libphonenumber. La región por defecto es la de la SIM; si no hay, la de la red, y si tampoco,
   la del idioma del dispositivo.
   - Se aceptan las coincidencias exactas y las del número nacional (`EXACT_MATCH`,
     `NSN_MATCH`), lo que permite comparar números con y sin prefijo de país.
   - Se rechazan las coincidencias parciales (`SHORT_NSN_MATCH`).
   - Si un número no se puede interpretar, solo coincide si los dígitos son idénticos.
3. **Ventana temporal**: la hora de inicio de la grabación debe estar dentro de la ventana de la
   llamada.
   - La ventana empieza en el inicio de la llamada (incluido).
   - Siempre incluye el final nominal, `inicio + duración` (incluido).
   - Se amplía hasta 60 segundos más, porque la duración del registro solo cuenta el tiempo de
     conversación, no el de llamada. La ampliación nunca llega al inicio de la siguiente llamada
     entrante o saliente del registro, de cualquier número; ese inicio queda excluido.
   - Las llamadas con duración cero nunca tienen grabaciones.
   - La comparación es con precisión de segundos.
   - La tolerancia de 60 s es fija (`END_TOLERANCE`).
4. **Zona horaria y cambios de hora**: la hora local del nombre se convierte con la zona del
   dispositivo.
   - Si la hora local se repite (cambio de horario de verano a invierno), se prueban los dos
     instantes posibles.
   - Si la hora local no existe (cambio de horario de invierno a verano), se usa el
     desplazamiento que aplica `java.time`.
5. **Resultado**:
   - Una sola llamada candidata: la grabación se asocia a ella y se muestra el tipo de llamada.
   - Ninguna llamada candidata: la grabación se muestra sin datos de llamada.
   - Varias llamadas candidatas: la grabación es **ambigua** y se muestra sin datos de llamada.
     Nunca se asigna una llamada al azar.

La duración del audio no interviene en la asociación. Se lee con `MediaMetadataRetriever` y se
guarda en una caché JSON, indexada por la URI del archivo. Una entrada sigue siendo válida
mientras el archivo conserve su tamaño y su fecha de modificación.

## Cómo ejecutar las pruebas

Los comandos de Gradle necesitan un JDK. El más sencillo es usar el que incluye Android Studio
(JBR):

```bash
# Git Bash en Windows
export JAVA_HOME="/c/Program Files/Android/Android Studio/jbr"
```

```powershell
# PowerShell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
```

| Qué                                  | Comando                                   |
|--------------------------------------|-------------------------------------------|
| Compilar                             | `./gradlew assembleDebug`                 |
| Pruebas unitarias (JVM)              | `./gradlew testDebugUnitTest`             |
| Lint                                 | `./gradlew lintDebug`                     |
| Pruebas instrumentadas (dispositivo o emulador conectado) | `./gradlew connectedDebugAndroidTest` |

Desde Android Studio, también se puede pulsar el icono de ejecución junto a una clase o carpeta de
pruebas. Si no aparece, hay que sincronizar el proyecto con Gradle.

**Pruebas unitarias** (`app/src/test`): cubren el dominio y los ViewModels con dobles de prueba
(`Fake*`):

- Interpretación y validación de nombres y generación del ejemplo; asociación de llamadas, incluidos los cambios de hora y
  la ambigüedad; agrupación; búsqueda.
- Casos de uso, incluidas las salvaguardas del borrado automático; caché de duraciones;
  DataStore; ViewModels de la lista y de los ajustes.

**Pruebas instrumentadas** (`app/src/androidTest`):

- `Media3AudioPlayerTest`: reproducción real de un WAV generado, pausa, búsqueda, final y errores
  (archivo inexistente, formato no soportado).
- `MediaMetadataDurationReaderTest`: lectura de duraciones reales.
- `SafRecordingFileRepositoryTest`: comportamiento sin acceso concedido y las salvaguardas de
  eliminación. Usa un directorio que la aplicación no tiene concedido, así que el resultado no
  depende del uso previo de la app en el dispositivo.
- `RecordingItemTest`, `PlayerPanelTest`, `PermissionBannerTest`, `SearchFieldTest`,
  `FileNamePatternSectionTest`: componentes de Compose, descripciones de accesibilidad y acciones.
  Fijan el idioma ellas mismas (`testing/WithLocale.kt`), así que no dependen del idioma del
  dispositivo.
- `CommentDialogTest`, `AutoDeleteDialogTest`: los diálogos, con los textos del idioma del
  dispositivo.

La concesión de un directorio con el selector del sistema no se puede automatizar sin
interacción, así que la lectura de archivos reales con SAF se ha verificado manualmente.

> **Atención:** `connectedDebugAndroidTest` desinstala la aplicación al terminar, lo que borra
> sus datos: el acceso a la carpeta, los ajustes y los permisos concedidos. Después hay que
> volver a seleccionar la carpeta en la aplicación.

## Verificación del certificado de firma

El SHA-256 del certificado usado para firmar la app es el siguiente, y permanece invariable independientemente de la versión:

`b28c6e07645ce96dd607011851fa02a84807b327d38ff8533289238e260619f0`

El SHA-256 del certificado de firma se puede obtener con el siguiente comando:

`apksigner verify --verbose --print-certs app-release.apk | grep "Signer #1 certificate SHA-256 digest"`

