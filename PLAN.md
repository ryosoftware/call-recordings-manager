# Desarrollo de una aplicación Android para gestionar grabaciones de llamadas

## 1. Objetivo y contexto del proyecto

Desarrollar una aplicación Android nativa, escrita en Kotlin y utilizando Jetpack Compose, cuya finalidad sea gestionar los archivos de audio generados por una aplicación externa de grabación de llamadas.

Se trata de un proyecto nuevo. No existe una aplicación Android previa ni código que deba mantenerse o reutilizarse.

La aplicación que realiza las grabaciones no dispone de interfaz de usuario ni de funcionalidades para consultar o gestionar las grabaciones. Esta nueva aplicación debe proporcionar dicha interfaz y permitir al usuario consultar, reproducir, compartir y eliminar las grabaciones existentes.

La aplicación gestora no debe realizar grabaciones de llamadas. Su única responsabilidad es localizar, interpretar y gestionar los archivos generados por la aplicación externa.

Al ser un proyecto nuevo, la IA deberá crear la estructura completa del proyecto, incluyendo configuración de Gradle, dependencias, recursos, manifiesto, arquitectura y código fuente.

No debe asumir que existe ninguna estructura, configuración o dependencia previa.

## 2. Tecnologías y criterios de desarrollo

Utilizar las siguientes tecnologías:

- Lenguaje: Kotlin.
- Interfaz: Jetpack Compose.
- Arquitectura: MVVM, con separación clara de responsabilidades.
- Concurrencia: Kotlin Coroutines y Flow.
- Inyección de dependencias: Hilt, si resulta apropiado para el tamaño del proyecto.
- Persistencia de configuración: DataStore.
- Navegación: Navigation Compose.
- Diseño: Material 3.
- Reproducción multimedia: AndroidX Media3.
- Pruebas: JUnit y herramientas de testing de Android y Compose.

El código debe ser idiomático, mantenible, modular y fácil de ampliar.

Se deben aplicar principios SOLID, separación de responsabilidades y buenas prácticas actuales de desarrollo Android.

Evitar:

- Clases excesivamente grandes.
- Lógica de negocio dentro de los composables.
- Acceso directo al almacenamiento desde la interfaz.
- Dependencias innecesarias.
- Soluciones basadas en APIs obsoletas.
- Código duplicado.
- Complejidad arquitectónica injustificada.

Utilizar las APIs recomendadas para la versión de Android correspondiente.

La arquitectura debe ser proporcional a las necesidades del proyecto. No introducir capas, abstracciones o patrones que no aporten un beneficio real.

## 3. Localización de las grabaciones

Por defecto, los archivos de audio se encuentran en:

`/sdcard/Recordings/CallRecordings`

Este directorio debe ser configurable desde los ajustes de la aplicación.

La aplicación debe:

- Permitir configurar el directorio donde se encuentran las grabaciones.
- Recordar el directorio seleccionado entre ejecuciones.
- Comprobar que el directorio existe y es accesible.
- Gestionar correctamente los casos en los que no exista, esté vacío o no se tengan permisos.
- Permitir volver a seleccionar otro directorio.
- Actualizar el listado cuando cambie el directorio configurado.

Tener en cuenta las restricciones de almacenamiento de las distintas versiones de Android (Scoped Storage).

Utilizar Storage Access Framework cuando sea necesario para permitir al usuario seleccionar el directorio y conservar los permisos de acceso mediante persistable URI permissions.

No asumir que el acceso directo a `/sdcard` estará permitido en todas las versiones de Android.

El acceso a los archivos debe realizarse mediante una abstracción que permita trabajar con los mecanismos de almacenamiento de Android sin acoplar la lógica de negocio a una implementación concreta.

## 4. Interpretación de los nombres de archivo

Actualmente, los archivos tienen nombres con este formato:

`CallRecord_20261216-181652_684523524`

La estructura actual representa:

- Prefijo: `CallRecord_`
- Fecha: `20261216`
- Separador: `-`
- Hora: `181652`
- Separador: `_`
- Número de teléfono: `684523524`

**Importante: la fecha y hora del nombre del archivo representan el inicio de la grabación, no el inicio de la llamada telefónica.**

Una llamada puede generar varias grabaciones independientes, cada una con su propia fecha y hora de inicio.

El formato del nombre de archivo debe ser configurable para permitir soportar otras aplicaciones que utilicen convenciones diferentes.

Diseñar un mecanismo flexible para definir el patrón de nombres de archivo.

La configuración del patrón debe permitir identificar, como mínimo:

- Fecha de inicio de la grabación.
- Hora de inicio de la grabación.
- Número de teléfono.

Preferiblemente, implementar esta funcionalidad mediante patrones configurables con expresiones regulares y grupos con nombre, evitando acoplar la lógica de negocio a un formato concreto.

El patrón inicial debe permitir interpretar el formato actual.

Ejemplo conceptual:

`^CallRecord_(?<date>\d{8})-(?<time>\d{6})_(?<phone>.+)$`

El formato de fecha y hora también debe poder configurarse.

Los archivos que no coincidan con el patrón configurado no deben provocar errores.

No deben aparecer como grabaciones correctamente identificadas.

Los archivos no interpretables deben gestionarse de forma controlada y no deben provocar que el resto del listado deje de funcionar.

Si el nombre del archivo no permite obtener alguno de los datos necesarios, no se debe inventar información.

## 5. Modelo de datos y relación entre llamadas y grabaciones

Es fundamental mantener separados los conceptos de llamada telefónica y grabación.

Una llamada telefónica puede generar varias grabaciones.

La relación es:

- Una llamada puede tener cero, una o varias grabaciones.
- Una grabación puede estar asociada como máximo a una llamada.

La fecha/hora de inicio de una grabación y la fecha/hora de inicio de la llamada son datos independientes.

La duración de una grabación también es independiente de la duración de la llamada.

Se deben utilizar modelos de dominio separados para representar ambos conceptos.

Como orientación:

**PhoneCall:**
- Número de teléfono.
- Fecha y hora de inicio de la llamada.
- Duración de la llamada.
- Tipo de llamada (entrante o saliente).

**Recording:**
- Identificador.
- URI o referencia al archivo.
- Fecha y hora de inicio de la grabación.
- Número de teléfono extraído del nombre del archivo.
- Duración del archivo de audio.
- Referencia a la llamada asociada, si existe.
- Tipo de llamada, derivado de la llamada asociada, si existe.

La asociación entre ambos modelos debe realizarse en la capa de dominio, sin mezclarla con la exploración de archivos ni con la presentación de la interfaz.

## 6. Identificación y correspondencia entre llamadas y grabaciones

Si la aplicación dispone de permiso para consultar el registro de llamadas de Android, debe intentar relacionar las grabaciones con las llamadas existentes.

Para cada llamada del registro se dispone de:

- Número de teléfono.
- Fecha y hora de inicio de la llamada.
- Duración de la llamada.
- Tipo de llamada (entrante o saliente).

### 6.1. Algoritmo de correspondencia

La fecha/hora extraída del nombre del archivo representa el inicio de la grabación.

Para una llamada se dispone de:

- `callStart`: fecha y hora de inicio de la llamada.
- `callDuration`: duración de la llamada.

Se calcula el instante de finalización:

`callEnd = callStart + callDuration`

El intervalo de la llamada será:

`[callStart, callEnd]`

Todas las grabaciones cuyo número de teléfono coincida y cuya fecha/hora de inicio esté comprendida en ese intervalo deben asociarse a esa llamada.

Por tanto, el criterio de asociación es:

- Coincidencia de número de teléfono.
- Inicio de la grabación comprendido entre el inicio y el final de la llamada.

No se debe utilizar la duración del archivo de audio para determinar si pertenece a una llamada.

### 6.2. Ejemplo de funcionamiento

Llamada:

- Número: 684523524.
- Inicio: 18:16:00.
- Duración: 120 segundos.
- Fin: 18:18:00.
- Tipo: saliente.

Grabaciones:

| Inicio de grabación | Resultado |
|---|---|
| 18:16:05 | Asociada a la llamada |
| 18:16:45 | Asociada a la llamada |
| 18:17:30 | Asociada a la llamada |
| 18:18:00 | Asociada a la llamada |
| 18:18:10 | No asociada a la llamada |

Todas las grabaciones asociadas heredan el tipo de llamada de la llamada correspondiente.

### 6.3. Llamadas de duración cero

Si una llamada tiene una duración de cero segundos, no debe tener grabaciones asociadas.

No se debe realizar ninguna asociación temporal para estas llamadas.

### 6.4. Reglas adicionales

- No asumir que una llamada genera una única grabación.
- No limitar la asociación a la primera grabación encontrada.
- No utilizar la duración del archivo para calcular el intervalo de asociación.
- No interpretar la fecha/hora del nombre de archivo como la fecha/hora de la llamada.
- La comparación debe contemplar los formatos habituales de números de teléfono.
- Normalizar los números para facilitar la comparación, teniendo en cuenta prefijos internacionales y formatos nacionales cuando sea posible.
- No asociar grabaciones si no existe una coincidencia fiable.
- Una grabación no debe asociarse simultáneamente a varias llamadas.

Si existen llamadas solapadas o varias llamadas candidatas que cumplen las condiciones para una misma grabación, no se debe asignar arbitrariamente.

Se debe detectar la ambigüedad, documentar el caso y solicitar aprobación sobre la estrategia de resolución.

No introducir tolerancias temporales adicionales al intervalo definido sin autorización expresa.

### 6.5. Presentación del tipo de llamada

Si una grabación se ha asociado correctamente a una llamada, mostrar si esta fue:

- Entrante.
- Saliente.

Si no se ha podido identificar una llamada correspondiente, no mostrar ningún tipo de llamada.

Si no existe permiso para consultar el registro de llamadas, el resto de funcionalidades debe seguir funcionando normalmente.

## 7. Pantalla principal: listado de grabaciones

La pantalla principal mostrará todas las grabaciones correctamente identificadas que estén disponibles en el directorio configurado.

El listado estará ordenado cronológicamente de más reciente a más antigua.

La ordenación y agrupación se realizarán utilizando siempre la fecha/hora de inicio de la grabación, no la fecha/hora de la llamada.

La presentación estará agrupada por fecha.

Cada grupo tendrá:

- Un encabezado con la fecha.
- El número total de grabaciones correspondientes a esa fecha.

Debajo del encabezado aparecerán las grabaciones de ese día.

Cada elemento de grabación mostrará:

1. Hora de inicio de la grabación.
2. Número de teléfono.
3. Nombre del contacto, cuando pueda identificarse.
4. Fotografía del contacto, cuando esté disponible.
5. Duración del archivo de audio.
6. Tipo de llamada (entrante o saliente), cuando se haya podido determinar mediante una asociación fiable.

La duración mostrada será siempre la duración del archivo de audio, no la duración de la llamada telefónica.

Una llamada puede estar representada por varias grabaciones independientes dentro del listado.

No agrupar las grabaciones por llamada en la pantalla principal. La agrupación principal debe seguir siendo por fecha de inicio de grabación.

La presentación debe ser clara, compacta y visualmente agradable.

## 8. Identificación de contactos

Si la aplicación dispone de permiso para acceder a los contactos:

- Buscar el número de teléfono asociado a cada grabación.
- Si pertenece a un contacto, mostrar su nombre.
- Mostrar también su fotografía, si el contacto dispone de ella.
- Si no pertenece a ningún contacto, mostrar el número de teléfono.
- Si no existe permiso, continuar funcionando normalmente mostrando únicamente el número.

La búsqueda debe contemplar las diferencias habituales en los formatos de los números de teléfono, incluidos prefijos internacionales y formatos nacionales.

Evitar realizar consultas repetidas e innecesarias a la agenda.

La obtención de contactos debe estar abstraída del resto de la lógica de negocio.

## 9. Acciones sobre cada grabación

Cada registro debe ofrecer las siguientes operaciones:

### 9.1. Reproducir

Permitir reproducir el archivo de audio desde la propia aplicación.

Requisitos:

- Utilizar una solución moderna de reproducción multimedia, preferiblemente AndroidX Media3/ExoPlayer.
- Mostrar controles de reproducción.
- Permitir pausar y reanudar.
- Mostrar la posición actual y la duración total.
- Permitir desplazarse por la grabación.
- Gestionar correctamente los errores de lectura y los formatos no compatibles.

No es necesario que el usuario abandone la aplicación para escuchar una grabación.

### 9.2. Compartir

Permitir compartir el archivo de audio utilizando el mecanismo estándar de Android.

Requisitos:

- Utilizar Android Sharesheet mediante un Intent ACTION_SEND.
- Compartir el archivo mediante un URI de FileProvider o el mecanismo apropiado para el almacenamiento utilizado.
- Conceder permisos temporales de lectura a la aplicación receptora.
- Establecer el MIME type correcto cuando pueda determinarse.

### 9.3. Eliminar

Permitir eliminar una grabación.

Antes de eliminarla, solicitar confirmación al usuario.

Gestionar correctamente los errores de permisos y eliminación.

Tras una eliminación satisfactoria, actualizar automáticamente el listado.

No eliminar nunca otros archivos que no sean grabaciones gestionadas por la aplicación.

## 10. Configuración de la aplicación

Incluir una pantalla de ajustes accesible desde la pantalla principal.

Como mínimo, debe permitir configurar:

- Directorio de grabaciones.
- Patrón de nombres de archivo.
- Formato de fecha.
- Formato de hora.

La configuración debe persistirse mediante DataStore.

Validar los patrones introducidos por el usuario antes de guardarlos.

Ofrecer una forma de probar el patrón con un nombre de archivo de ejemplo, mostrando los valores interpretados:

- Fecha de inicio de grabación.
- Hora de inicio de grabación.
- Número de teléfono.

Si el patrón es inválido, informar claramente del error y no sustituir la configuración válida anterior.

Los cambios de configuración que afecten a la interpretación de los archivos deben provocar una actualización del listado.

## 11. Tema y apariencia visual

La interfaz debe integrarse visualmente con la configuración de apariencia del dispositivo Android.

Requisitos:

- Respetar el tema del sistema: claro u oscuro.
- Utilizar Material 3.
- Utilizar los colores del sistema y su esquema de color dinámico cuando esté disponible.
- Adaptar el esquema de colores al acento de color configurado en el dispositivo.
- Utilizar Dynamic Color de Material 3 cuando la versión de Android lo permita.
- En dispositivos que no dispongan de Dynamic Color, utilizar un esquema de colores alternativo coherente con Material 3.
- No imponer una paleta de colores propia que contradiga el tema del sistema.
- No incluir un selector de tema propio.
- No incluir un selector de color de acento propio.

Utilizar las APIs de Material 3 correspondientes, incluyendo `dynamicLightColorScheme` y `dynamicDarkColorScheme` cuando sean compatibles.

La aplicación debe reaccionar correctamente a los cambios de tema y apariencia del sistema.

La interfaz debe ser accesible, adaptable a diferentes tamaños de pantalla y coherente con las convenciones visuales de Android.

## 12. Permisos y compatibilidad

Gestionar de forma explícita los permisos de Android.

En particular:

- Acceso a los archivos mediante Storage Access Framework cuando corresponda.
- READ_CONTACTS para consultar la agenda.
- READ_CALL_LOG para consultar el registro de llamadas, si Android permite solicitarlo en las condiciones aplicables.

Solicitar los permisos únicamente cuando sean necesarios y explicar al usuario su finalidad.

La aplicación debe seguir funcionando aunque el usuario no conceda permisos de contactos o de registro de llamadas.

Tener en cuenta que READ_CALL_LOG es un permiso restringido por las políticas de Google Play y que su uso puede requerir cumplir requisitos específicos de distribución.

No asumir que estará disponible en todas las instalaciones.

No solicitar permisos innecesarios, como permisos de grabación de audio o de gestión total del almacenamiento, dado que la aplicación no realiza grabaciones.

Definir y documentar las versiones mínima y objetivo de Android según las APIs utilizadas y las restricciones de almacenamiento aplicables.

## 13. Actualización del listado

El listado debe reflejar los archivos disponibles en el directorio configurado.

Contemplar:

- Primera carga.
- Actualización manual.
- Actualización al volver a la aplicación.
- Archivos añadidos externamente.
- Archivos eliminados externamente.
- Archivos que hayan dejado de estar disponibles.
- Cambios en el directorio configurado.
- Cambios en el patrón de nombres.
- Cambios en los permisos disponibles.

No es necesario implementar un servicio permanente en segundo plano.

La exploración de archivos y las consultas a contactos o al registro de llamadas deben realizarse fuera del hilo principal.

Evitar bloqueos de interfaz durante la carga de un número elevado de grabaciones.

La actualización debe ser eficiente y evitar consultas redundantes.

## 14. Estados de la interfaz y experiencia de usuario

Diseñar una interfaz moderna siguiendo Material 3.

Contemplar los siguientes estados:

- Cargando grabaciones.
- Directorio vacío.
- Directorio no accesible.
- Error de lectura.
- Sin permisos de contactos.
- Sin permisos de registro de llamadas.
- Reproducción en curso.
- Archivo eliminado.
- Archivo no compatible.
- Patrón de nombres inválido.
- Error al interpretar un archivo.

La aplicación debe mostrar mensajes comprensibles y ofrecer acciones para resolver los problemas cuando sea posible.

La ausencia de permisos opcionales no debe mostrarse como un error general de la aplicación.

## 15. Arquitectura y organización del código

Diseñar una estructura de paquetes clara y justificada.

Como orientación, separar:

**data**
- Acceso a archivos.
- Acceso a contactos.
- Acceso al registro de llamadas.
- Persistencia de configuración.
- Implementaciones de repositorios.

**domain**
- Modelos de dominio.
- Repositorios abstractos.
- Casos de uso.
- Interpretación de nombres de archivo.
- Asociación entre llamadas y grabaciones.
- Reglas de negocio.

**presentation**
- Pantallas.
- Componentes Compose.
- ViewModels.
- Estados de interfaz.

**di**
- Configuración de dependencias.

**player**
- Lógica de reproducción de audio.

Definir modelos de dominio independientes de las APIs Android siempre que resulte razonable.

Utilizar repositorios para abstraer las fuentes de datos.

La interfaz debe consumir estados observables mediante StateFlow.

Evitar que los ViewModels dependan directamente de componentes de interfaz o de mecanismos concretos de almacenamiento.

La lógica de interpretación de nombres y la lógica de asociación de llamadas y grabaciones deben poder probarse sin depender del dispositivo Android.

## 16. Pruebas

Implementar pruebas unitarias para las funcionalidades principales:

- Interpretación de nombres de archivo.
- Validación de patrones configurables.
- Conversión de fechas y horas.
- Ordenación de grabaciones.
- Agrupación por fecha.
- Extracción de números de teléfono.
- Identificación de registros incompletos.
- Asociación de llamadas y grabaciones.
- Llamadas de duración cero.
- Varias grabaciones para una misma llamada.
- Grabaciones fuera del intervalo de una llamada.
- Llamadas solapadas.
- Números de teléfono con distintos formatos.
- Comportamiento sin permisos.

La lógica de asociación debe incluir pruebas específicas para comprobar que todas las grabaciones que cumplen los criterios temporales se asocian correctamente.

Añadir pruebas de integración cuando aporten valor, especialmente para el acceso al almacenamiento y la reproducción.

## 17. Documentación

Documentar:

- Arquitectura y organización del proyecto.
- Funcionamiento del mecanismo de interpretación de nombres.
- Configuración inicial.
- Permisos necesarios y sus limitaciones.
- Compatibilidad entre versiones de Android.
- Cómo añadir nuevos formatos de nombres de archivo.
- Funcionamiento del algoritmo de asociación entre llamadas y grabaciones.
- Cómo ejecutar las pruebas.

Mantener la documentación sincronizada con el código.

## 18. Restricciones sobre la autonomía de la IA

Estas instrucciones son especialmente importantes y tienen prioridad sobre cualquier decisión técnica o de diseño que no haya sido especificada.

La IA debe actuar como desarrolladora que implementa requisitos, no como responsable del producto.

Por tanto:

1. No tomar decisiones funcionales por iniciativa propia.
2. No añadir funcionalidades que no hayan sido solicitadas.
3. No eliminar ni modificar requisitos sin autorización.
4. No introducir dependencias o tecnologías relevantes sin justificar su necesidad.
5. No modificar la arquitectura acordada sin consultar previamente.
6. No realizar commits.
7. No crear ramas ni modificar la estrategia Git.
8. No realizar push ni publicar versiones.
9. No ejecutar operaciones destructivas sobre el repositorio.
10. No modificar archivos ajenos al alcance del proyecto sin autorización.
11. No inventar requisitos ante una ambigüedad.
12. No considerar aprobada una propuesta por el mero hecho de haberla presentado.

Cuando exista una ambigüedad, una incompatibilidad técnica o una decisión que afecte al comportamiento de la aplicación:

- Detenerse en ese punto.
- Explicar claramente el problema.
- Presentar las alternativas técnicamente viables.
- Indicar las ventajas e inconvenientes de cada alternativa.
- Esperar instrucciones antes de continuar.

No asumir que una decisión es obvia por el hecho de que exista una solución técnica habitual.

Se permite tomar decisiones de implementación menores que no alteren los requisitos funcionales, siempre siguiendo las convenciones del proyecto y las buenas prácticas de Kotlin y Android.

## 19. Forma de trabajo

Desarrollar el proyecto de forma incremental.

### Fase inicial: análisis y propuesta

Antes de comenzar a modificar o crear código:

1. Confirmar que se trata de un proyecto nuevo.
2. Presentar una propuesta de arquitectura.
3. Proponer la organización de paquetes y clases.
4. Identificar las dependencias necesarias.
5. Proponer las versiones de Kotlin, Android Gradle Plugin, Compose y las bibliotecas principales.
6. Definir las versiones mínima y objetivo de Android propuestas.
7. Explicar cómo se implementará el acceso al almacenamiento.
8. Explicar cómo se implementará la interpretación de los nombres.
9. Explicar cómo se implementará la asociación entre llamadas y grabaciones.
10. Identificar las decisiones pendientes que requieren autorización.

Presentar esta información y esperar aprobación expresa.

**No crear ni modificar archivos del proyecto hasta recibir autorización.**

### Fases posteriores: implementación

Una vez aprobada la propuesta:

- Implementar por funcionalidades.
- Mantener el proyecto compilable en cada fase siempre que sea posible.
- Ejecutar las pruebas pertinentes.
- Informar de los archivos creados y modificados.
- Explicar las decisiones técnicas relevantes.
- Comunicar cualquier limitación o incidencia.

No considerar terminada una funcionalidad hasta haber comprobado su funcionamiento o, cuando no sea posible, haber documentado claramente qué queda pendiente.

No realizar commits en ninguna fase.

## 20. Criterios de aceptación

La aplicación se considerará funcionalmente completa cuando permita:

- Configurar el directorio de grabaciones.
- Configurar el formato de los nombres de archivo.
- Detectar e interpretar las grabaciones existentes.
- Obtener la fecha y hora de inicio de cada grabación.
- Obtener la duración real de cada archivo de audio.
- Ordenar y agrupar las grabaciones por fecha de inicio de grabación.
- Mostrar la hora, teléfono y duración de cada grabación.
- Mostrar el nombre y la fotografía de los contactos cuando estén disponibles.
- Identificar llamadas entrantes y salientes cuando sea posible.
- Asociar múltiples grabaciones a una misma llamada cuando cumplan los criterios temporales.
- No asociar grabaciones a llamadas de duración cero.
- No realizar asociaciones ambiguas arbitrariamente.
- Reproducir las grabaciones.
- Compartirlas.
- Eliminarlas con confirmación.
- Funcionar correctamente cuando no se concedan permisos opcionales.
- Respetar el tema claro u oscuro y el acento de color del sistema.
- Mantener la configuración entre ejecuciones.

El resultado debe ser una aplicación Android nativa, estable, mantenible y preparada para futuras ampliaciones.

## 21. Primera tarea

Tu primera tarea consiste exclusivamente en presentar la propuesta de desarrollo del proyecto.

Debes incluir:

- Arquitectura propuesta.
- Organización de paquetes y clases.
- Dependencias y versiones propuestas.
- Compatibilidad Android.
- Estrategia de acceso al almacenamiento.
- Estrategia de interpretación de nombres de archivo.
- Estrategia de asociación entre llamadas y grabaciones.
- Gestión de permisos.
- Diseño general de la interfaz.
- Plan de implementación por fases.
- Dudas y decisiones que requieren autorización.

No comiences a crear archivos, escribir código ni modificar el proyecto hasta recibir aprobación expresa.

No realices ninguna operación Git.

Espera instrucciones antes de continuar.