# Shoebox: hoja de ruta

> Estado: **0.6.0 publicada en GitHub** (reúne 0.3, 0.4, 0.5 y 0.6); próximo objetivo: 0.9, la candidata a 1.0 (ver "Camino a 1.0") · Creado: 2026-12-15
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
| Modelo | **Solo GitHub y gratis para siempre, con donaciones** (decidido 2026-12-18). Repo público GPL-3.0 (cuenta KbzonZito), APK firmado en GitHub Releases por tags. Sin Pro, sin anuncios, sin Play. |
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
| 8 | **Pro y propinas**: como Bookloft (Ko-fi en la versión de GitHub, Play Billing después); definir qué es Pro | 🟠 | Hecha: enlace a Ko-fi en Ajustes. Desde 2026-12-18 no hay Pro: todo es gratis para siempre |
| 9 | **Publicación en Play**: declarar el uso de `READ_MEDIA_IMAGES` (organizador de fotos es un caso de uso aceptado), ficha de privacidad "sin recopilación de datos" | 🟡 | Descartada: la app queda solo en GitHub |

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
| Perder la clave de firma | Sin ella no se puede actualizar ni Shoebox ni Bookloft: respaldo en dos lugares fuera del Mac (lista F de la 1.0) |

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

Hecho el 2026-12-28 y publicado en la 0.6.0. Probado en el emulador con 5000 capturas; falta el S24.

| Qué | Cómo quedó | Estado |
| --- | --- | --- |
| **Paginar la cuadrícula** | Paging 3 con Room en Inicio, categorías, temporales y búsqueda. Al volver del detalle se mantiene el lugar aunque la captura haya cambiado, y cada pestaña recuerda el suyo. | ✅ |
| **Búsqueda sin tope oculto** | Sin el corte en 2000. `bm25` no se puede usar: es de FTS5, y Room trabaja con FTS4. En su lugar, el filtro "Mejores primero" sube las que tienen la palabra completa. | ✅ |
| **Duplicados por partes** | El grupo se guarda en el índice (esquema 2, con migración) y se actualiza al leer, editar o borrar cada captura. Un test al azar comprueba que da lo mismo que comparar todo. | ✅ |
| **Baseline profile** | Módulo `:baselineprofile` y `scripts/baseline-profile.sh`. En el emulador la medición no es concluyente: según la prueba, abre de un 20 % más lento a un 8 % más rápido. | Quitado de la 0.6.0: no se pudo demostrar que ayude y era de la interfaz anterior. Quedan el módulo y el script para medirlo en el S24 |
| **Medir el backlog** | Entre 500 y 1200 capturas por minuto en el emulador, según lo cargado que esté: 5000 en 5 a 10 minutos. Leer 2 o 3 a la vez no mejora de forma clara, así que sigue de a una. Se guardan de a 10 para no recargar las listas con cada una. | ⏳ Ritmo y batería en el S24 |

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

## Estado tras la 0.6.0 (2026-12-29)

- **Hecho:** La caja (0.4), organizar (0.5), acciones (0.6), los modelos de ML Kit otra vez dentro del APK y casi toda la lista de privacidad, README y proyecto de la 1.0.
- **Falta para la 0.9:** probar en el S24 (nombres de One UI, batería, papelera de Samsung, perfil de arranque), TalkBack de punta a punta, Android 12, 14 y 17, tablet, versiones de prueba en `release.sh` y CI, imagen para compartir del repo, y revisar el nombre.
- **Solo lo puede hacer Martín:** activar GitHub Sponsors (después se agrega `github: KbzonZito` a `FUNDING.yml`) y respaldar la clave de firma fuera del Mac.
- **Shoebox AI** sigue sin empezar: es una app aparte, con su propio repo.

## Camino a 1.0 (solo GitHub, gratis, con donaciones)

> Planeado el 2026-12-18. La 1.0 no es "más funciones": es la versión que se puede recomendar a otra persona sin explicarle nada, y que promete no romper lo que guarda.

### Qué promete la 1.0

1. **Actualizar nunca pierde datos.** Cada versión publicada se abre con la siguiente (test de migración por versión) y el respaldo de cualquier versión 1.x se importa en las siguientes.
2. **La firma no cambia.** Toda 1.x se instala encima de la anterior. Perder la clave de Bookloft dejaría a todos sin actualizaciones: respaldarla (ver más abajo).
3. **La privacidad se puede comprobar, no solo prometer.** Ver la decisión 1: hoy no se cumple del todo.
4. **Todo gratis, sin anuncios ni rastreo.** Las donaciones no desbloquean nada.
5. **Se entiende sola.** Bienvenida, ayuda y textos claros en inglés y español, sin tener que leer el README.

### Decisiones antes de empezar

| # | Tema | Opciones | Recomendación |
| --- | --- | --- | --- |
| 1 | **Modelos de ML Kit** | (a) Volver a los modelos **dentro del APK** (31 MB, solo 64 bits). (b) Seguir con Play Services (5,5 MB). (c) Publicar los dos APK. | **(a)**. En 0.2 pasamos a Play Services por el tamaño, pero Google dice que ML Kit [manda métricas de uso](https://developers.google.com/ml-kit/android-data-disclosure) (info del dispositivo, nombre del paquete, errores; nunca las imágenes ni el texto). Con los modelos dentro del APK y sin permiso de internet, eso no puede salir del teléfono. Con Play Services sí puede, porque Play Services sí tiene internet. "Nada sale del teléfono" es la razón de ser de Shoebox, y 31 MB en GitHub no es problema. (c) confunde a quien instala y complica Obtainium. |
| 2 | **Dónde donar** | Ko-fi (ya está), GitHub Sponsors, PayPal | **Ko-fi + GitHub Sponsors.** Sponsors ya funciona en Chile, no cobra comisión en cuentas personales y aparece como botón "Sponsor" en el repo. PayPal sobra: Ko-fi ya lo acepta. |
| 3 | **Cómo pedir donaciones** | Solo en Acerca de · un aviso único después de un tiempo · avisos periódicos | **Solo en Acerca de + una tarjeta única** en Inicio a los 30 días de uso con ≥100 capturas leídas ("¿Te sirve Shoebox? Es gratis y sin anuncios. Apoyar · No, gracias"). Nunca vuelve a aparecer. Nada de avisos repetidos. |
| 4 | **Qué entra en la 1.0** | Todo lo de 0.3–0.5 · una selección | **Una selección** (ver "Alcance"). Lo demás sale en 1.1, 1.2… sin apuro. |
| 5 | **Tiendas alternativas** | Solo GitHub · también IzzyOnDroid | **Solo GitHub + Obtainium para la 1.0.** F-Droid no acepta ML Kit (es código cerrado). IzzyOnDroid [tolera partes cerradas si son esenciales](https://izzyondroid.org/docs/general/AppInclusionPolicy/) y las marca: se puede pedir después de la 1.0. |

### Alcance de la 1.0

Versiones intermedias, igual que hasta ahora (cada una probada en el S24 y publicada):

| Versión | Contenido |
| --- | --- |
| **0.3 rendimiento** | Todo lo de la tabla 0.3. Es requisito para la 1.0: quien la instale puede tener 20 000 capturas. |
| **0.4 estilo propio** | El rediseño (ver "Estilo propio"). Va antes que las funciones nuevas para no dibujar cada pantalla dos veces. |
| **0.5 organizar** | "Por revisar" con el modo Repaso, códigos QR, fechas en la búsqueda, seleccionar arrastrando, densidad. |
| **0.6 acciones** | Recordarme esto, Gastos, Enlaces sin Obsidian, compartir varias, Cofre, respaldo automático. |
| **0.7 colecciones y compartir** | Lo que estaba para 1.1 y "Después": colecciones, unir, recortar y tapar, búsquedas guardadas, envíos y cupones, buscar el original, resumen semanal, tablet, mover a álbum, plantilla de nota. |
| **Shoebox AI 0.1** | Complemento aparte con Haiku (ver "IA opcional"). Lleva su propia versión: no atrasa la 1.0. |
| **0.9 candidata** | Sin funciones nuevas: las listas de abajo. *Pre-release* en GitHub, una o dos semanas en el S24, solo arreglos. |
| **1.0.0** | La última 0.9.x sin errores abiertos que importen. |

Las tablas 0.4 y 0.5 de más arriba siguen siendo el detalle de cada función; **esta tabla manda en el orden**. Todo lo de "Funciones nuevas propuestas" ya está en la 0.7.

### Lista para la 1.0

**A. Privacidad y legal** 🟡
- [x] Aplicar la decisión 1. Si es (a): volver a los artefactos `com.google.mlkit:text-recognition` / `image-labeling`, el filtro `arm64-v8a` y las reglas de R8, y sacar `ModuleInstall` y la meta-data `DEPENDENCIES`. Probar el análisis en el APK de release.
- [x] `PRIVACY.md` (EN) y `PRIVACY.es.md`: qué lee la app, dónde queda (base de datos local), qué escribe en Obsidian (solo en la carpeta que eliges), qué se respalda (solo los ajustes van a la copia de Google, ya está así en `data_extraction_rules.xml`) y la ausencia de internet. Enlazada desde la app y el README.
- [x] Pantalla de **licencias de terceros** generada en la compilación (plugin AboutLibraries, sin internet) y aviso de los términos de ML Kit.
- [x] Revisar el nombre (2026-12-29): en GitHub y Google Play hay varias "Shoebox", ninguna de capturas. Las más cercanas son de recibos y contabilidad (Shoeboxed, "Shoebox — Easy bookkeeping"). Sirve para GitHub; para Play habría que volver a mirarlo, con marcas incluidas.

**B. Distribución en GitHub** 🟢
- [x] **README nuevo** en inglés (+ `README.es.md`): qué hace en una línea, 4–6 capturas de la app (claro y oscuro), funciones, "sin internet" explicado, instalación paso a paso (permitir fuentes desconocidas), Obtainium, verificación, donaciones, compilar, licencia.
- [x] **Obtainium:** enlace de "Agregar a Obtainium" (`obtainium://add/…`) y una sola APK por release para que no haya que filtrar.
- [x] **Verificar la descarga:** la huella SHA-256 del certificado (`d51e7975…91cc79`) en el README, el SHA-256 de cada APK en las notas de la release (CI) y la [procedencia firmada por GitHub](https://docs.github.com/en/actions/security-for-github-actions/using-artifact-attestations) (`actions/attest-build-provenance`, gratis en repos públicos) para que cualquiera compruebe que el APK salió de este código.
- [x] `release.sh` y CI aceptan versiones de prueba (`0.9.0-rc.1` → *pre-release* en GitHub, que Obtainium ignora salvo que el usuario quiera betas).
- [x] Descripción, temas (`android`, `screenshots`, `ocr`, `privacy`, `material-you`) e imagen para compartir del repo en GitHub.

**C. Donaciones** 🟢
- [ ] Activar GitHub Sponsors en la cuenta KbzonZito (lo haces tú: pide cuenta bancaria y datos fiscales).
- [x] `.github/FUNDING.yml` con `github: KbzonZito` y `ko_fi: kbzonzito` (botón "Sponsor" en el repo).
- [x] En la app: "Apoyar" en Acerca de (abre Ko-fi en el navegador) y la tarjeta única de la decisión 3. Falta sumar GitHub Sponsors cuando esté activo.
- [ ] Revisar que `ko-fi.com/kbzonzito` sea la misma página de Bookloft, o crear una propia de Shoebox.
- [x] Texto en el README y en Acerca de: "Gratis, sin anuncios y sin rastreo. Si te sirve, puedes apoyarla."

**D. Dentro de la app** 🟡
- [x] **Pantalla Acerca de:** versión, novedades, código fuente, privacidad, licencias, apoyar, "Buscar actualizaciones" (abre la página de releases en el navegador) y "Informar un problema".
- [x] **Novedades tras actualizar:** una hoja con la sección del CHANGELOG de esa versión, incluida en el APK (sin internet).
- [x] **Informar un problema sin internet:** si la app se cae, guardar el error en un archivo local. "Informar un problema" arma el texto (versión, Android, modelo, últimos errores; sin capturas ni texto OCR), lo muestra para revisarlo y abre un issue nuevo en GitHub o lo comparte.
- [x] **Ícono final:** adaptativo con versión monocromática (íconos temáticos de Android 13+), revisado en claro, oscuro y en tamaño chico.
- [x] Revisar todos los textos en inglés (que suenen naturales, no traducidos) y la bienvenida de punta a punta.

**E. Calidad** 🟠
- [ ] **S24 real** (sigue pendiente): nombres de One UI con tus capturas, captura con desplazamiento, carpetas reales, disparador con la app cerrada y ahorro de batería, `MANAGE_MEDIA` y papelera de la Galería de Samsung.
- [x] **Volumen:** `scripts/volume.py` carga 10 000 capturas inventadas y mide. En un emulador (Android 14, 2026-12-29): arranque en frío 0,2 s, 0,9 % de cuadros lentos al bajar aunque esté leyendo, 200 MB de memoria y unas 20 capturas leídas por segundo (todo, en menos de 10 min). Falta la batería y el ritmo en el S24.
- [x] **Versiones de Android:** probada en emuladores con API 31, 34, 36 y 37: bienvenida, permisos, acceso parcial, actualización desde la 0.6.0 (31 y 34), papelera, búsqueda y tapar al compartir.
- [ ] **Accesibilidad:** hecho en el emulador: texto al 200 %, contraste (con test), botones con nombre y toques de 48 dp. Falta recorrerla con TalkBack hablando en un teléfono.
- [x] **Tablet y plegable:** cuadrícula y detalle lado a lado.
- [x] **Tests:** DAO y búsqueda con Room en memoria, respaldo de ida y vuelta, y pruebas de interfaz de la bienvenida y del flujo de temporal.
- [x] **Datos 1.0:** esquema 4 de la base de datos y formato 3 del respaldo, congelados desde la 0.7. Desde aquí, solo migraciones y campos nuevos con valor por defecto.

**F. Repo y mantenimiento** 🟢
- [x] Plantillas de issues en inglés (error / idea) que piden versión, Android y modelo, y `SECURITY.md` (cómo avisar un problema de seguridad en privado).
- [x] `CONTRIBUTING.md` corto: compilar, estilo, traducciones (EN y ES a la par).
- [x] Renovate o Dependabot para dependencias, agrupadas y una vez al mes.
- [ ] **Respaldo de la clave de firma:** `release.p12` y su contraseña guardados fuera del Mac en dos lugares (por ejemplo, el gestor de contraseñas y un disco externo cifrado). Es la misma clave de Bookloft: sin ella, ninguna de las dos apps puede volver a actualizarse.

### Después de la 1.0

- Versiones semánticas: 1.x.y nunca rompe datos; los parches salen cuando haga falta.
- 1.1 y siguientes: "Para más adelante".
- Pedir la entrada en IzzyOnDroid (decisión 5).
- Traducciones de la comunidad con Hosted Weblate (gratis para proyectos libres), si alguien lo pide.
- Anunciarla (Reddit r/androidapps, XDA): solo si y cuando quieras.

## Estilo propio (0.4)

> **Elegido el 2026-12-28: A. La caja**, en su versión minimalista. Shoebox usa hoy el Material 3 de fábrica y se ve igual que otras apps. Igual que Inkvault pasó a Tinta, le toca un estilo que salga de lo que hace: guardar papelitos en una caja.

Las tres opciones tienen maquetas de dos pantallas cada una (fuera del repo). La primera versión resultó recargada; estas son las **versiones minimalistas**: una idea y un solo color por opción.

| Opción | Idea | A favor | En contra |
| --- | --- | --- | --- |
| **A. La caja** | Pantalla blanca y capturas rectas que se meten en un bloque de color liso: la caja. Ahí viven el buscador y las pestañas. Las categorías son carpetas dibujadas con una línea; solo la abierta lleva color. | Es el nombre de la app hecho pantalla. Lo principal queda abajo sin forzarlo. Se personaliza con una decisión: el color de tu caja. | El bloque de color ocupa la parte baja de la pantalla. |
| **B. La boleta** | Una lista en letra de máquina sobre blanco, con el total al final y un borde cortado como único adorno. | La más sobria. Perfecta para Gastos. Se lee mejor que una cuadrícula. | Muestra 6 capturas por pantalla. Necesita buenos títulos, que sin IA salen de la primera línea leída. |
| **C. Mesa de luz** | Capturas numeradas sobre gris claro. Un trazo rojo encierra lo guardado y tacha lo temporal; una lupa agranda lo detectado. | Muy densa. El estado se entiende de un vistazo. | Las marcas tapan un poco la captura, y tachar puede leerse como borrar. |

**Se hace A.** B y C quedan como referencia. Propuesto, sin confirmar: usar la pantalla de Gastos de B (total en grande) y la lupa de C en el detalle, con los colores y la letra de A.

### Reglas

- **Minimalista:** un solo color de acento, sin texturas, sombras ni giros. Lo más vistoso de cada pantalla son las capturas. Si un adorno no dice nada, se va.
- El estilo es solo de la app: no toca los archivos ni la Galería.
- No se pierde ninguna función ni ajuste. Material 3 sigue debajo (diálogos, hojas, campos, accesibilidad).
- Inglés y español; claro, oscuro y sistema; contraste de 4.5:1 en cada combinación, comprobado con un test.
- La captura se ve recta siempre, y entera al abrirla.
- Con las animaciones del sistema apagadas, todo cambia sin movimiento.

### Personalización (la pestaña Ajustes pasa a ser Estilo, con Ajustes al final)

| Ajuste | Opciones |
| --- | --- |
| Color de la caja | Mostaza, tomate, azul, verde, rosa, negra y "Del sistema" (Material You) |
| Interior | Blanco, gris claro, oscuro o negro |
| Capturas | Separadas o pegadas (la más densa) |
| Tamaño | 2, 3 o 4 por fila; compacta o cómoda |
| Mano | Izquierda o derecha (ya existe) |
| Conjuntos | 4 combinaciones listas y "Guardar la mía" |

### Movimiento con sentido

- Una captura nueva **cae dentro** de la caja; una temporal lleva una etiqueta con los días que le quedan.
- Mandar a la papelera la **saca de la caja**; "Deshacer" la devuelve a su lugar.
- Al abrir una categoría, su separador se adelanta y los demás bajan.
- Al bajar por la cuadrícula la caja se encoge y deja solo el buscador; al subir, vuelve.

### Pasos

| Paso | Contenido | Nivel |
| --- | --- | --- |
| 1 | **Base**: colores de caja, interior, letras y formas en el tema; ajustes nuevos y paso desde los actuales (el acento elegido va a la caja más cercana) | 🟠 |
| 2 | **Caja e inicio**: bloque con buscador y pestañas, cuadrícula, encogerse al bajar. Medir el scroll con 10 000 capturas | 🟠 |
| 3 | **Categorías, Temporales y Buscar** con carpetas y etiquetas de días | 🟠 |
| 4 | **Detalle, hojas, diálogos y bienvenida** | 🟠 |
| 5 | **Pestaña Estilo** con vista previa en vivo y conjuntos; incluida en el respaldo | 🟡 |
| 6 | **Cierre**: ícono, widget, mosaico, notificación, arranque, TalkBack, letra al 200 %, capturas del README | 🟡 |

Va en una rama, y "Shoebox Dev" se instala junto a la versión normal para compararlas.

## IA opcional con Haiku

> **Hecho en Shoebox AI 0.1** (2026-12-29), en su propio repo, [shoebox_ai](https://github.com/KbzonZito/shoebox_ai). Probado solo contra un servidor de mentira en el Mac. Falta el paso 1: comparar 50 capturas reales con una clave de verdad (aciertos, costo y tiempo).

> Propuesto el 2026-12-28. Usa **tu propia API key** de Anthropic, como en Bookloft. Nunca va una key dentro del APK ni en el repo: cualquiera podría sacarla y gastarla. Quien instale la app pone la suya, o no usa la IA.

### El problema: la app no tiene internet, y eso es lo mejor que tiene

| Opción | Qué pasa | Veredicto |
| --- | --- | --- |
| **(a) Complemento aparte, "Shoebox AI"** | Un segundo APK chico, el único con permiso de internet. Guarda la key y habla con Anthropic. Shoebox le pasa solo lo que corresponde, y solo se hablan entre ellas porque llevan la misma firma. | **Recomendada.** Quien no lo instala sigue con una app que no puede conectarse, y se puede comprobar. |
| (b) Internet en Shoebox, apagado por defecto | Más simple de hacer y de instalar. | La promesa pasa de "no puede" a "confía en mí". |
| (c) Dos versiones de Shoebox, con y sin IA | Un solo APK por persona. | Duplica pruebas y releases, y cambiar de una a otra confunde. |

El complemento va en su propio repo, para que Obtainium siga cada uno sin filtros. Esto refuerza la decisión 1 (modelos dentro del APK): Shoebox queda sin ninguna salida.

### Qué haría

| Función | Cómo ayuda | Qué se manda | Nivel |
| --- | --- | --- | --- |
| **Título y resumen** | "Entradas Los Bunkers, viernes 19" en vez de la primera línea leída. Mejora la búsqueda, las notas de Obsidian y las notificaciones. | Texto | 🟢 |
| **Clasificar lo dudoso** | Solo cuando las reglas locales tienen poca confianza. Lo corregido a mano no se toca. | Texto | 🟢 |
| **Leer recibos** | Comercio, total, moneda, fecha y rubro para Gastos, aunque la boleta venga desordenada. | Texto o imagen | 🟡 |
| **Eventos completos** | Título, lugar, inicio y fin listos para el calendario, que confirmas tú. | Texto | 🟢 |
| **Preguntarle a la caja** | "¿Cuánto pagué de luz en noviembre?". La búsqueda local elige unas pocas capturas, y la respuesta muestra de cuáles salió. | Texto de las elegidas | 🟠 |
| **Describir imágenes** | Memes, fotos y productos casi sin texto pasan a encontrarse por lo que muestran. | Imagen | 🟡 |
| **Pasar a Obsidian con formato** | Una tabla, receta o hilo capturado se vuelve Markdown limpio. | Texto o imagen | 🟡 |
| **Traducir** | La captura, al idioma de la app. | Texto | 🟢 |
| **Armar colecciones** | Propone juntar pasajes, hotel y mapas de un mismo viaje. | Títulos y fechas | 🟡 |

### Costo estimado

Con Haiku 5.5 (`claude-haiku-5-5`): US$ 0,10 por millón de tokens de entrada y US$ 0,50 de salida. Son cálculos, no mediciones: hay que confirmarlos con capturas reales.

| Uso | Supuesto | Costo |
| --- | --- | --- |
| 1000 capturas, solo texto | 1000 tokens de entrada y 250 de salida cada una | ~US$ 0,23 |
| 1000 capturas con imagen a 720 px de ancho | 2450 de entrada y 250 de salida | ~US$ 0,37 |
| Una pregunta a la caja | 15 000 de entrada y 600 de salida | ~US$ 0,002 |

Las capturas viejas van por lotes (Message Batches), a mitad de precio y sin apuro.

### Privacidad y seguridad

- **Apagado hasta que tú lo enciendas**, función por función, con una pantalla que muestra exactamente qué sale del teléfono.
- **Texto antes que imagen.** La imagen solo se manda en las funciones que la necesitan.
- **Nunca se manda:** el Cofre, las apps excluidas (bancos y gestores de contraseñas vienen excluidos) ni las capturas marcadas "no usar IA". Números de tarjeta, claves y códigos se tapan en el teléfono antes de enviar; el filtro puede fallar, y la pantalla de activación lo dice.
- **La key** va cifrada con el Keystore, dentro del complemento, y nunca en los respaldos.
- **Tope mensual** en dólares elegido por ti, con el gasto a la vista. Al llegar, la IA se detiene y la app sigue igual.
- **El texto de una captura es un dato, no una orden:** una captura puede traer instrucciones escritas para engañar a la IA. Haiku solo devuelve campos con formato fijo; nunca borra, comparte ni abre nada.
- **Si falla** (sin señal, sin saldo, respuesta rechazada), queda lo que hizo el análisis local.

### Pasos

| Paso | Contenido | Nivel |
| --- | --- | --- |
| 1 | **Prueba antes de construir**: 50 capturas de ejemplo, comparar las reglas locales con Haiku (aciertos, costo, tiempo). Si no mejora claramente, no se sigue | 🟡 |
| 2 | **Complemento**: app con la key, conexión por firma, tope de gasto, registro de lo enviado. SDK oficial de Anthropic y respuestas con esquema JSON | 🟠 |
| 3 | **Primeras funciones**: título y resumen, clasificar lo dudoso, recibos | 🟡 |
| 4 | **Capturas viejas por lotes** y **Preguntarle a la caja** | 🟠 |
| 5 | Lo demás, según lo que uses | 🟡 |

## Funciones nuevas propuestas (sin IA)

| Función | Qué hace | Cuándo | Nivel |
| --- | --- | --- | --- |
| **Repaso** | De a 10 capturas, como un mazo: derecha guardar, izquierda papelera, arriba temporal. Para vaciar lo acumulado con una mano. | 0.5 | 🟡 |
| **Seleccionar arrastrando** | Mantener pulsada una y arrastrar para marcar varias. | 0.5 | 🟢 |
| **Cofre** | Categoría que pide huella y no sale en Inicio, widget, búsqueda ni notificaciones. El archivo sigue en la Galería, y la app lo advierte. | 0.6 | 🟠 |
| **Respaldo automático** | Cada semana, en una carpeta elegida, conservando los últimos 4. | 0.6 | 🟢 |
| **Colecciones** | Juntar capturas de distintas categorías: un viaje, una compra, un proyecto. Una captura puede estar en varias. | 1.1 | 🟠 |
| **Unir capturas** | Juntar capturas seguidas de un mismo chat o página en una sola imagen, buscando dónde se repiten. | 1.1 | 🟠 |
| **Recortar al compartir** | Quitar la barra de estado y la de navegación. | 1.1 | 🟢 |
| **Búsquedas guardadas** | "Recibos de este mes con monto" como un separador más de la caja. | 1.1 | 🟢 |
| **Seguimientos y cupones** | Reconocer números de envío y códigos de descuento, copiarlos con un toque y avisar antes de que venzan. | 1.1 | 🟡 |
| **Buscar el original** | Manda el título leído al navegador, para volver a la página de la que sacaste la captura. No necesita internet en la app. | 1.1 | 🟢 |
| **Resumen semanal en Obsidian** | Una nota con lo guardado en la semana, por categoría. | Después | 🟡 |
| **Tablet a dos columnas** | Cuadrícula a un lado y detalle al otro. | Después | 🟠 |

## Decidido después

- **Estilo: La caja, minimalista** (2026-12-28). Se implementa en la 0.4.

- **Nombre: Shoebox** (2026-12-16), la caja donde guardas recibos, entradas y notas. Descartados por estar tomados: Snapsift, Shotbox, Tidyshot, ShotKeep, SnapSort, ScreenSift; Glean es una empresa conocida. Falta revisar Play e INAPI antes de publicar en Play.
- **Temporales: todo manual** (2026-12-16). Ninguna categoría nace temporal; se marca a mano, por categoría desde su pantalla o con el mosaico. Se descarta la sugerencia automática de 0.4.
- **"Mantener" no toca la Galería** (2026-12-16): no pone el favorito.
- **APK liviano con modelos de Play Services: sí** (2026-12-16). Entra en 0.2. Si Play Services no está o aún no baja el modelo, la captura queda pendiente y se reintenta, sin romper nada. **Se revisa para la 1.0** (decisión 1): Play Services manda métricas de uso de ML Kit a Google.
- **Solo GitHub, gratis para siempre, con donaciones** (2026-12-18). Sin Pro ni Play.
- **Gastos** (decidido por Claude, 2026-12-16): de cada recibo se sacan comercio, total y fecha. Van a una pantalla "Gastos" dentro de la app con el total por mes y la lista de recibos (tocar abre la captura, se puede corregir el monto), y se exportan a CSV para una planilla. Sin nota de Obsidian: el CSV sirve para cualquier herramienta y evita otra plantilla que mantener.

## Pendiente de decidir

- **Plantilla y carpetas de Obsidian** (en la Fase 5): ruta de `Enlaces.md`, carpeta de notas y de adjuntos, frontmatter.
- **Qué es Pro** (Fase 8).
