# Shoebox: hoja de ruta

> Estado: **Fases 0–8 hechas en local** (sin publicar; Play queda fuera) · Creado: 2026-12-15
> Organizador de capturas de pantalla para Android. Detecta cada captura nueva, la lee (OCR), la clasifica sola y permite buscarla por el texto que contiene y por la app de origen. Además, las capturas temporales se van a la papelera solas, detecta duplicados y ofrece acciones rápidas (guardar el link, crear un evento, mandar a Obsidian). Todo local: nada sale del teléfono.

Niveles de pensamiento (esfuerzo sugerido para Claude):
🟢 mecánico (bajo) · 🟡 decisiones locales (medio) · 🟠 diseño con consecuencias (alto) · 🔴 difícil de revertir (máximo + modo plan)

## Decisiones tomadas

| Tema | Decisión |
| --- | --- |
| Plataforma | Android nativo: Kotlin, Jetpack Compose y Material 3 (Expressive). Mismo catálogo de versiones que Pizarra. |
| Dispositivo objetivo | S24 Ultra (One UI). minSdk 31 (Android 12, lo pide `MANAGE_MEDIA`), target y compile 36. |
| Privacidad | **Sin permiso `INTERNET`** si se puede (ver 🔬 en la Fase 3). Modelos de ML Kit incluidos en el APK, no descargados. Así "nada sale del teléfono" se puede comprobar, no solo prometer. |
| Categorías | **Solo etiquetas** dentro de la app. Los archivos no se mueven y la Galería no cambia. Hay una acción opcional "Mover a álbum" que se usa a mano. |
| Temporales | Al vencer van a la **papelera del sistema** (`createTrashRequest`), donde se pueden recuperar durante 30 días. Con el acceso especial "Gestión de multimedia" (`MANAGE_MEDIA`) no se pide confirmación cada vez. Sin ese acceso, se agrupan en un solo diálogo diario. |
| Enlaces | Se agregan a una **nota de enlaces en Obsidian** (p. ej. `Enlaces.md`), escribiendo directo en la carpeta de la bóveda con SAF, igual que Pizarra. |
| Obsidian | La app pide la carpeta de la bóveda una vez. Las notas nuevas copian la imagen a la carpeta de adjuntos y llevan el texto OCR, etiquetas y tu nota. Cubre también la idea "Captura + anotación → Obsidian". |
| Modelo | Igual que Bookloft: repo público GPL-3.0 (cuenta KbzonZito), APK firmado en GitHub Releases por tags, gratis + Pro/propinas, Play más adelante. |
| Firma | La misma clave de Bookloft: `~/.config/biblioteca/release.p12`, alias `biblioteca`, contraseña en `signing.env`. Se reutiliza `setup-signing.sh` con el repo nuevo. |
| appId | `dev.martinvergara.capturas`, fijo aunque cambie el nombre visible. |
| Idiomas | Inglés (por defecto) y español. Idioma por app (Android 13+) y selector en Ajustes. El OCR y los extractores funcionan en ambos idiomas. |
| Tema | Claro, oscuro y "seguir al sistema". Color dinámico (Material You) o un color semilla a elección. |
| Pruebas | Emuladores del Mac ("Telefono" y "Tablet") con capturas de prueba cargadas por `adb`, luego APK local en el S24. Commits locales → tú confirmas → push/release. |

## Cómo funciona

```
Captura nueva en DCIM/Screenshots
   │  (WorkManager con disparador de content URI + ContentObserver con la app abierta)
   ▼
Índice ── nombre One UI → app de origen + fecha ── Room
   │
   ▼  cola de análisis (WorkManager)
OCR (ML Kit Text Recognition v2, Latin, incluido)
Entidades (links, fechas, direcciones, montos, teléfonos)
Etiquetas de imagen (ML Kit Image Labeling, incluido)
Hash perceptual (dHash 64 bits)
   │
   ▼
Motor de reglas → categoría + confianza ── FTS4 para buscar
   │
   ▼
Notificación con acciones rápidas: Guardar link · Crear evento · Obsidian · Temporal · Mantener
```

### Claves técnicas

1. **Detección sin servicio permanente.** Un `ContentObserver` solo vive mientras el proceso está vivo, así que la base es WorkManager con `addContentUriTrigger(MediaStore.Images.Media.EXTERNAL_CONTENT_URI)`. Ese disparador es de un solo uso y se vuelve a encolar cada vez. Al abrir la app se reconcilia con `MediaStore.getGeneration()` para traer solo lo que cambió (incluidos borrados hechos desde la Galería). No hace falta notificación fija.
2. **Qué es una captura.** `RELATIVE_PATH` contiene `Screenshots` (`DCIM/Screenshots` en Samsung, `Pictures/Screenshots` en Pixel). Las grabaciones de pantalla quedan fuera. Opcional: carpetas extra elegidas por ti.
3. **App de origen.** One UI nombra el archivo `Screenshot_20261215_194600_WhatsApp.jpg`, y el último trozo es el **nombre visible** de la app, en el idioma del teléfono. Se normaliza con un mapa de alias ("Samsung Internet" / "Internet", "Mensajes" / "Messages") y se intenta resolver al paquete instalado para mostrar su ícono. Si no hay sufijo, la app queda como "Desconocida".
4. **OCR.** Se usa ML Kit Text Recognition v2, modelo Latin **incluido** (funciona sin Play Services y sin red, y cubre español e inglés). Se guardan bloques y líneas con sus cajas, para resaltar en la imagen dónde apareció lo buscado y poder seleccionar y copiar texto sobre la captura.
5. **Búsqueda.** Room `@Fts4` con tokenizador `unicode61 remove_diacritics=2`, así "direccion" encuentra "dirección". Busca en el texto OCR, tu nota, la app y la categoría. Filtros en chips: categoría, app, rango de fechas, temporal/mantenida y "tiene link/fecha".
6. **Clasificación con reglas, no con magia.** El etiquetado base de ML Kit da etiquetas genéricas (unas 400) y no distingue un recibo de un chat. La categoría sale de combinar señales:
   - **app de origen** (WhatsApp/Telegram → Chat, Maps → Dirección, GitHub/Termux → Código)
   - **entidades** (montos + "total/IVA/boleta" → Recibo; dirección → Dirección)
   - **forma del texto** (densidad de símbolos `{}();=`, indentación, palabras clave → Código)
   - **poco texto + etiquetas de imagen** → Meme/Foto

   Cada regla suma puntos y gana la categoría con más confianza. Si corriges una categoría, la app propone crear una regla ("siempre que venga de X → Y"). Puedes crear categorías y reglas propias.
7. **Duplicados.** Los exactos se detectan por tamaño + hash del contenido. Los casi duplicados, por dHash con distancia de Hamming ≤ 6, comparando solo dentro de una ventana de tiempo y de la misma app, para que sea rápido. En cada grupo se sugiere quedarse con la mejor (mayor resolución o la más nueva) y mandar el resto a la papelera en lote.
8. **Papelera y permisos de escritura.** Se usan `createTrashRequest`/`createDeleteRequest`/`createWriteRequest`. Con `MANAGE_MEDIA` (acceso especial que tú activas en Ajustes del sistema) no aparece el diálogo del sistema. Sin él, todo se agrupa en una sola confirmación.
9. **Backlog inicial.** La primera vez se indexan todas las capturas existentes (pueden ser miles). Va en WorkManager con progreso visible, en lotes, priorizando las más nuevas. Lo pesado (OCR del historial) puede esperar a "cargando + pantalla apagada" si lo eliges.

### Permisos

| Permiso | Para qué | Si se niega |
| --- | --- | --- |
| `READ_MEDIA_IMAGES` (≤ 32: `READ_EXTERNAL_STORAGE`) | Leer las capturas | La app no sirve. Pantalla que explica por qué. Con el "acceso parcial" de Android 14 se avisa que solo ve las elegidas. |
| `POST_NOTIFICATIONS` | Acciones rápidas al tomar una captura | Las acciones siguen disponibles dentro de la app. |
| `MANAGE_MEDIA` (acceso especial) | Papelera sin diálogo para temporales y duplicados | Un diálogo diario para confirmar en lote. |
| SAF (carpeta de la bóveda) | Obsidian: enlaces y notas | Las acciones de Obsidian se ocultan. |

Crear eventos no necesita permiso, porque se usa el intent `CalendarContract` `ACTION_INSERT` que abre tu calendario con el evento ya rellenado.

## Arquitectura

```
app/
  ui/          Compose: inicio, búsqueda, detalle, categorías, duplicados, ajustes, tema, i18n
  media/       MediaStore: escaneo, generación, detección, papelera/escritura, miniaturas
  index/       Room: capturas, texto OCR (FTS4), entidades, categorías, reglas, hashes
  analysis/    OCR, entidades, etiquetas, dHash, motor de reglas, cola de trabajo
  actions/     enlaces, calendario, mapas, compartir, Obsidian (SAF)
  work/        WorkManager: disparador de capturas, backlog, limpieza diaria de temporales
```

## Diseño (tus preferencias)

- **Una mano.** La búsqueda va abajo (barra de búsqueda inferior, M3 `SearchBar` acoplada abajo) y la navegación también, con barra inferior: Inicio · Categorías · Temporales · Ajustes. En el detalle, las acciones van en una barra inferior y "más" en una hoja inferior. Arriba solo va el título.
- **Inicio.** Cuadrícula de miniaturas agrupada por día, con un chip de categoría y el ícono de la app en cada miniatura. Arriba de la cuadrícula hay una fila de "Recién llegadas" sin revisar, que se aceptan o corrigen con un deslizamiento.
- **Detalle.** Captura a pantalla completa con zoom. Un toque muestra u oculta el texto reconocido encima, que se puede seleccionar. Los resultados de búsqueda quedan resaltados en la imagen.
- **Selección múltiple.** Mantener pulsado y arrastrar selecciona varias. La barra inferior pasa a mostrar acciones de lote: categoría, temporal, mantener, papelera, compartir.
- **Animaciones con sentido.** Transición compartida miniatura → detalle, la barra inferior se transforma al entrar en selección, resortes en hojas, "atrás predictivo", y las miniaturas se encogen hacia la papelera al borrar. También hay una vibración sutil al marcar "Mantener".
- **Personalizable.** Tema y color, densidad de la cuadrícula (2–5 columnas, con pellizco), orden y visibilidad de las pestañas, días por defecto de "temporal" por categoría, mano dominante (lado del botón principal) y qué acciones aparecen en la notificación.

## Fases

| Fase | Contenido | Nivel | Estado |
| --- | --- | --- | --- |
| 0 | **Base**: proyecto Gradle (Kotlin, Compose, M3, catálogo de versiones de Pizarra), tema claro/oscuro/sistema + color dinámico, i18n EN/ES, navegación con barra inferior (pantallas vacías), firma con la clave de Bookloft, repo en GitHub, CI (tests + APK firmado + release por tags), scripts `apk` / `release`, CHANGELOG ES/EN, licencia | 🟡 | Hecha (local) |
| 1 | **Índice y detección**: permisos y pantalla de bienvenida, escaneo de carpetas de capturas, lector del nombre One UI (app + fecha) con tests, esquema Room (pensado para crecer: OCR, entidades, reglas), disparador WorkManager + reconciliación por generación, cuadrícula por día, detalle con zoom, compartir y papelera manual | 🔴 | Hecha (local) |
| 2 | **OCR y búsqueda**: cola de análisis con prioridades, ML Kit Text Recognition incluido, backlog con progreso, FTS4 sin tildes, barra de búsqueda inferior con filtros, resaltado en la imagen, seleccionar/copiar texto | 🟠 | Hecha (local) |
| 3 | **Entidades y clasificación**: links, fechas (ES/EN, "mañana a las 5", "15 dic"), direcciones, montos, teléfonos; etiquetas de imagen; motor de reglas con categorías base (Recibo, Código, Chat, Dirección, Meme, Web, Evento, Documento, Otro); corregir → crear regla; categorías y reglas propias; pestaña Categorías | 🟠 | Hecha (local) |
| 4 | **Temporales y limpieza**: marcar temporal/mantener (a mano y por categoría), trabajo diario que manda vencidas a la papelera, flujo de `MANAGE_MEDIA`, aviso previo opcional ("mañana se van 12"), duplicados y casi duplicados con dHash, pantalla de grupos con "quedarse con la mejor", resumen de espacio liberado | 🔴 | Hecha (local) |
| 5 | **Acciones rápidas y Obsidian**: elegir bóveda (SAF), carpetas y plantilla de nota configurables, "Guardar link" → `Enlaces.md` (fecha, app, link a la captura), "Mandar a Obsidian" con nota e imagen en adjuntos, crear evento, abrir dirección en mapas, llamar/copiar; notificación al tomar la captura con las acciones según lo detectado; recibir imágenes por "Compartir" | 🟠 | Hecha (local) |
| 6 | **Pulido y personalización**: una mano y mano dominante, densidad, animaciones, atrás predictivo, vibración, estados vacíos, primera apertura guiada, accesibilidad (TalkBack, contraste, tamaños de toque), rendimiento con 10 000+ capturas | 🟡 | Hecha en parte: mano dominante, columnas, animaciones, atrás predictivo, vibración, estados vacíos y bienvenida. Falta revisar TalkBack y probar con 10 000+ capturas |
| 7 | **Extras**: widget "recién llegadas", mosaico de Ajustes rápidos "la próxima captura es temporal", clasificador opcional con Gemini Nano (ML Kit GenAI) si el S24 lo soporta, exportar/importar el índice (respaldo), estadísticas (apps que más capturas, espacio) | 🟡 | Hecha (local), salvo Gemini Nano: no hay API estable para clasificar imágenes en el S24, queda para después |
| 8 | **Pro y propinas**: como Bookloft (Ko-fi en la versión de GitHub, Play Billing después); definir qué es Pro | 🟠 | Hecha sin bloqueos: enlace a Ko-fi en Ajustes, todo gratis. Candidatas a Pro: reglas y categorías propias, respaldo, widget y mosaico, estadísticas |
| 9 | **Publicación en Play**: declarar el uso de `READ_MEDIA_IMAGES` (organizador de fotos es un caso de uso aceptado), ficha de privacidad "sin recopilación de datos" | 🟡 | Más adelante |

Cada fase termina con un APK de prueba instalable y una entrada en el CHANGELOG. Las fases 1 y 4 se hacen en modo plan: la 1 fija el esquema de datos y la 4 borra archivos tuyos.

### Notas de implementación (fases 1–8)

- El APK de release incluye solo `arm64-v8a`: ML Kit trae ~23 MB de librerías nativas por arquitectura (93 MB con todas, 31 MB así).
- R8 quitaba los constructores que ML Kit carga por reflexión: hay reglas en `proguard-rules.pro`. Si se actualiza ML Kit, probar el análisis en el APK de release, no solo en debug.
- "Mano": con mano derecha, Atrás y las barras inferiores se ordenan de derecha a izquierda (`HandRow`).
- Probado en un emulador Pixel 9 (Android 16) con capturas de ejemplo: bienvenida, lectura, búsqueda sin tildes, categorías, detalle con fecha y enlace, temporales, duplicados, notificación con acciones, español y modo oscuro. Falta probar en el S24 real.

### 🔬 Por verificar al llegar a cada fase

- **Fase 1**: formato exacto del nombre de archivo en tu One UI actual (con capturas tuyas reales), qué pasa con apps de nombre largo o con guiones bajos, y si la captura con desplazamiento genera uno o varios archivos.
- **Fase 1**: que el disparador de content URI de WorkManager llegue con la app cerrada en One UI (Samsung es agresivo con el ahorro de batería). Plan B: pedir excluir de la optimización de batería.
- **Fase 3**: ML Kit Entity Extraction **descarga** su modelo la primera vez, lo que choca con no tener `INTERNET`. Alternativas: el `TextClassifier` del sistema (ya está en el teléfono, sin descarga; hay que medir su calidad en Samsung) o extractores propios (`Patterns.WEB_URL`, teléfonos, montos y un analizador de fechas ES/EN). Se decide midiendo con tus capturas.
- **Fase 4**: que `createTrashRequest` con `MANAGE_MEDIA` se salte el diálogo en One UI y que lo enviado aparezca en la papelera de la Galería de Samsung.
- **Fase 7**: si las APIs de Gemini Nano (ML Kit GenAI) están disponibles en el S24 Ultra.

## Riesgos

| Riesgo | Mitigación |
| --- | --- |
| La clasificación por reglas se equivoca seguido | Corregir es un deslizamiento y cada corrección puede volverse regla; confianza visible; "Otro" antes que adivinar mal |
| Borrar algo que querías | Siempre a la papelera (30 días), nunca borrado definitivo automático; "Mantener" gana a cualquier regla; aviso previo opcional |
| One UI cambia el formato del nombre | Lector con tests y patrón tolerante; si falla, app "Desconocida" sin romper nada |
| Batería y calor al indexar miles de capturas | Lotes, prioridad a lo nuevo, opción "solo cargando", WorkManager con restricciones |
| Tamaño del APK por los modelos incluidos | Solo el modelo Latin de OCR y el de etiquetas base (unos 10 MB en total); APK por ABI si hace falta |
| La Galería y la app se desincronizan | Reconciliación por `getGeneration()` al abrir y en cada disparo; las capturas borradas fuera se quitan del índice |
| Acceso parcial a fotos (Android 14) | Detectarlo y explicar cómo dar acceso completo |

## Después de 0.1.0: próximas versiones

Ordenado por prioridad. Cada versión termina con un APK probado en el S24 y una release. Nivel: 🟢 fácil · 🟡 medio · 🟠 grande · 🔴 delicado (toca tus archivos o los datos guardados).

### 0.2: base sólida (antes de agregar cosas)

Ya hay gente que puede tener 0.1.0 instalada: lo primero es poder cambiar la app sin romper lo que guardó.

| Qué | Por qué | Nivel |
| --- | --- | --- |
| ✅ **Migraciones de Room + test de migración** | El índice no tiene migraciones ni borrado de respaldo: el primer cambio de esquema haría fallar la app al actualizar. Test con el esquema v1 exportado en `app/schemas`. | 🔴 |
| ✅ **Versión del clasificador** | Si mejora el clasificador, las capturas ya ordenadas se quedan con la categoría vieja. Guardar `classifierVersion` y re-clasificar al actualizar (sin OCR, como `Reclassify`). | 🟡 |
| ✅ **Eventos mejor detectados** (también reuniones y citas) | En la prueba, una entrada de concierto (fecha + hora + dirección + "entradas") quedó en Web porque pesó más Chrome + enlace. Sumar la combinación fecha+hora+lugar a Evento y bajar el peso de la app cuando el texto es claro. Agregar el caso a `ClassifierTest`. | 🟢 |
| ⏳ **Probar en el S24 real** (pendiente: solo probado en emulador) | Formatos de nombre de One UI con capturas tuyas, captura con desplazamiento, carpetas reales, tiempo de lectura de un backlog grande, batería. | 🟡 |
| ✅ **Deshacer la papelera** | Tras mover a la papelera, un aviso con "Deshacer" (`createTrashRequest(…, false)`). Hoy no hay vuelta atrás desde la app. | 🟢 |
| ✅ **Carpetas extra en Ajustes** | El ajuste `extraFolders` existe pero no tiene pantalla: no se pueden sumar carpetas como `Pictures/Telegram`. | 🟢 |
| ✅ **Modelos de ML Kit desde Play Services** | El APK bajó de ~31 MB a 5,5 MB y ya no trae librerías nativas (sirve en cualquier procesador). Play Services descarga el modelo; la app sigue sin internet. Pedir la descarga al abrir la app y dejar pendientes las capturas hasta que esté. | 🟡 |
| ✅ **targetSdk 37 y dependencias al día** | Lint avisa OldTargetApi; Gradle 9.9.4 y core-ktx 1.20 disponibles. | 🟢 |

### 0.3: rendimiento con muchas capturas

| Qué | Por qué | Nivel |
| --- | --- | --- |
| **Paginar la cuadrícula** (Paging 3 con Room) | Inicio, categorías y temporales cargan la lista entera en memoria; con 10 000+ capturas se nota al abrir y al hacer scroll. | 🟠 |
| **Búsqueda sin tope oculto** | La búsqueda corta en 2000 resultados sin avisar. Paginarla igual que la cuadrícula y ordenar por relevancia (`bm25`) además de fecha. | 🟡 |
| **Duplicados por partes** | Hoy compara todos los hashes en memoria al abrir la pantalla. Calcularlo en segundo plano al analizar cada captura, guardando el grupo, para que la pantalla abra al instante. | 🟡 |
| **Baseline profile** | Perfil de arranque y scroll generado con Macrobenchmark: arranque y primeras animaciones más fluidas. | 🟡 |
| **Medir el backlog** | Capturas por minuto y batería al leer 5000 capturas; ajustar el lote y el tiempo máximo del worker con datos reales. | 🟢 |

### 0.4: organizar y encontrar mejor

| Qué | Por qué | Nivel |
| --- | --- | --- |
| **"Por revisar" en Inicio** | La consulta `justIn` existe pero no se usa: una fila arriba de la cuadrícula con lo nuevo sin revisar, para confirmar la categoría o marcar temporal con un toque. | 🟢 |
| **Códigos QR y de barras** (ML Kit Barcode, incluido en la app) | Capturas de QR de Wi-Fi, pases de abordar, entradas y pagos: mostrar la acción (conectar, abrir, copiar) y mejorar la categoría. | 🟡 |
| **Fechas en la búsqueda** | Escribir "diciembre", "ayer" o "la semana pasada" filtra por fecha; reutiliza el lector de fechas. Chips de rango de fecha en los filtros. | 🟡 |
| **Búsquedas recientes y sugerencias** | Mostrar las últimas búsquedas y las apps/categorías que coinciden mientras escribes. | 🟢 |
| **Mover a álbum** (opcional) | Decidido como acción opcional: copiar o mover a un álbum de la Galería con `createWriteRequest`. | 🔴 |
| **Densidad y disposición** | Tu guía pide personalizar densidad y disposición: compacta/cómoda (márgenes, tamaño de las tarjetas), y la barra de búsqueda o los filtros a la izquierda/derecha según la mano. | 🟢 |

### 0.5: acciones nuevas

| Qué | Por qué | Nivel |
| --- | --- | --- |
| **Recordarme esto** | En una captura: "recuérdame mañana / el sábado / cuando sea la fecha detectada". Notificación que abre la captura. Calza con entradas, reservas y cosas por hacer. | 🟡 |
| **Tapar datos antes de compartir** | Al compartir, ofrecer tapar correos, teléfonos, números de tarjeta y nombres detectados (cajas negras sobre el OCR), sin tocar el original. | 🟠 |
| **Gastos desde recibos** | De los recibos, sacar comercio, total y fecha a una pantalla "Gastos" con total por mes, corregir el monto a mano y exportar a CSV. | 🟠 |
| **Enlaces sin Obsidian** | Hoy "Guardar enlace" solo aparece con bóveda conectada. Una lista de enlaces dentro de la app, que se pueda mandar a Obsidian después. | 🟢 |
| **Compartir varias imágenes** | "Compartir → Shoebox" acepta solo una imagen; aceptar varias (`SEND_MULTIPLE`) y texto. | 🟢 |
| **Plantilla de nota de Obsidian** | Elegir el formato de la nota (frontmatter, etiquetas, dónde va el texto), con variables como `{{app}}`, `{{fecha}}`, `{{categoria}}`. | 🟡 |

### Calidad continua

- **Accesibilidad:** pasar TalkBack por todas las pantallas (hay 24 íconos sin descripción: revisar cuáles son decorativos), contraste en el modo oscuro, tamaños de toque de 48 dp, texto grande del sistema.
- **Tests:** tests de DAO y búsqueda con Room en memoria (Robolectric), test de migración, y un test de interfaz de la bienvenida y el flujo de temporal.
- **Obtainium:** el repo ya publica APK firmados por tags; documentar en el README cómo seguirlo con Obtainium para recibir actualizaciones sin Play (la app no puede buscar actualizaciones porque no tiene internet).

### Para más adelante (necesita investigar)

- **Búsqueda por significado:** encontrar "la captura del vuelo" aunque diga "boarding pass", con un modelo de texto pequeño en el teléfono. Pesa y hay que medirlo en el S24.
- **Gemini Nano** para clasificar o resumir, cuando haya una API estable de imágenes en el S24.
- **Fase 9 (Play)** sigue fuera hasta que lo pidas.

## Decidido después

- **Nombre: Shoebox** (2026-12-16), la caja donde guardas recibos, entradas y notas. Descartados por estar tomados: Snapsift, Shotbox, Tidyshot, ShotKeep, SnapSort, ScreenSift; Glean es una empresa conocida. Falta revisar Play e INAPI antes de publicar en Play.
- **Temporales: todo manual** (2026-12-16). Ninguna categoría nace temporal; se marca a mano, por categoría desde su pantalla o con el mosaico. Se descarta la sugerencia automática de 0.4.
- **"Mantener" no toca la Galería** (2026-12-16): no pone el favorito.
- **APK liviano con modelos de Play Services: sí** (2026-12-16). Entra en 0.2. Si Play Services no está o aún no baja el modelo, la captura queda pendiente y se reintenta, sin romper nada.
- **Gastos** (decidido por Claude, 2026-12-16): de cada recibo se sacan comercio, total y fecha. Van a una pantalla "Gastos" dentro de la app con el total por mes y la lista de recibos (tocar abre la captura, se puede corregir el monto), y se exportan a CSV para una planilla. Sin nota de Obsidian: el CSV sirve para cualquier herramienta y evita otra plantilla que mantener.

## Pendiente de decidir

- **Plantilla y carpetas de Obsidian** (en la Fase 5): ruta de `Enlaces.md`, carpeta de notas y de adjuntos, frontmatter.
- **Qué es Pro** (Fase 8).
