# Cambios

## [Unreleased]

## [0.7.0] - 2026-12-29

- Colecciones: junta las capturas de un viaje, una compra o un proyecto. Una captura puede estar en varias.
- Unir: varias capturas hechas al ir bajando quedan en una sola imagen larga, sin repetir lo que se cruza.
- Recortar y tapar antes de compartir: quita las barras del teléfono y tapa tarjetas, claves, correos y teléfonos en una copia. La original no cambia.
- Lupa: mantén el dedo sobre una captura abierta para agrandarla, y suéltalo sobre un enlace o un código para copiarlo.
- Envíos y cupones: reconoce números de seguimiento y códigos de descuento, con filtros propios y un aviso el día antes de que venza un cupón.
- Búsquedas guardadas como separadores de la caja, búsquedas recientes y sugerencias de apps y categorías al escribir.
- Mover capturas a un álbum de la Galería y buscar en internet la página original de una captura.
- Obsidian: elige el formato de tus notas y recibe, si quieres, un resumen semanal por categoría.
- En tablet, la cuadrícula queda al lado de la captura abierta.
- Conexión con Shoebox AI, una app aparte y opcional que usa tu propia clave de Claude para títulos, resúmenes, traducción y preguntas. Shoebox sigue sin permiso de internet.
- El respaldo incluye colecciones, búsquedas guardadas, títulos y el formato de tus notas.
- Arreglado: si el teléfono cerraba la app muchas veces mientras leía capturas antiguas, cada intento esperaba el doble que el anterior.
- Con letra grande del sistema, los nombres de las acciones se leen completos.

## [0.6.0] - 2026-12-29

- Estilo propio, "La caja": una caja de color abajo con la búsqueda y las pestañas, y tus capturas sobre un interior liso. Eliges el color de la caja, el interior, las columnas, la densidad y si van pegadas o separadas. La pestaña Ajustes ahora es Estilo.
- Repaso: las capturas nuevas de a diez, con el pulgar. Derecha mantener, izquierda papelera, arriba temporal.
- Lee códigos QR y de barras: conectarte a una red Wi-Fi, abrir un enlace o copiar un código.
- Búsqueda por fecha: escribe "recibos diciembre", "ayer" o "la semana pasada", o elige un rango.
- Mantén pulsada una captura y arrastra para seleccionar varias.
- Gastos: suma tus recibos por mes, con correcciones a mano y exportación a CSV.
- Enlaces: una lista dentro de la app, sin necesitar Obsidian. También puedes compartir enlaces o varias imágenes con Shoebox desde otra app.
- Recordarme esto: esta noche, mañana, el sábado, por la fecha que aparece en la captura o cuando quieras.
- Cofre: capturas que solo se ven con tu huella, tu cara o el bloqueo del teléfono. No cifra los archivos: siguen en tu Galería.
- Respaldo semanal en una carpeta que elijas, que conserva los últimos cuatro. Ahora incluye enlaces, gastos corregidos, recordatorios, cofre y estilo.
- Los modelos que leen el texto vuelven a venir dentro del APK: pesa unos 38 MB, pero nada depende de Google Play Services ni le manda métricas. Requiere un teléfono ARM de 64 bits.
- Acerca de: novedades, privacidad, licencias e "Informar un problema", que te muestra el informe antes de enviarlo.
- Preparada para miles de capturas: Inicio, categorías, temporales y búsqueda cargan por partes al bajar, en vez de tener toda la lista en memoria.
- La búsqueda ya no se corta en 2000 resultados, y "Mejores primero" pone arriba las capturas con la palabra completa.
- Los duplicados se buscan al leer cada captura: la pantalla abre al instante y se actualiza sola.
- Arreglado: si marcabas una captura mientras la app la estaba leyendo, la categoría, la nota o el estado podían perderse.
- Cada pestaña recuerda hasta dónde habías bajado.

## [0.2.0] - 2026-12-16

- APK mucho más liviano (5,5 MB en vez de 31 MB): los modelos para leer texto y etiquetas los baja Google Play Services, y la app sigue sin permiso de internet. Mientras el modelo no esté, las capturas quedan pendientes.
- Mejor detección de eventos: entradas, reuniones y citas con fecha ya no quedan en Web aunque se vean en el navegador. Las capturas ya ordenadas se reclasifican solas al actualizar.
- Al mandar capturas a la papelera aparece "Deshacer", que las devuelve con su texto, categoría y estado.
- Ajustes → Otras carpetas: se pueden sumar carpetas como Pictures/Telegram o Download, además de las de capturas.
- Base para actualizar sin perder datos: migraciones del índice probadas contra la versión publicada, y app al día con Android 17 (targetSdk 37).

## [0.1.0] - 2026-12-16

- La app se llama Shoebox.
- Base de la app: pestañas abajo (Inicio, Categorías, Temporales, Ajustes), búsqueda abajo, tema claro, oscuro o del sistema, colores del fondo de pantalla o un color a elección, inglés y español, y vibración que se puede apagar.
- La app no tiene permiso de internet: nada sale del teléfono.
- Detecta cada captura nueva y la lee en el teléfono (texto y etiquetas), con la app de origen sacada del nombre del archivo.
- Búsqueda por el texto de las capturas, sin importar tildes, con filtros por categoría, app, temporales, enlaces, fechas y direcciones; resalta las palabras en la imagen.
- Clasificación automática en recibos, código, chats, lugares, memes, web, eventos y documentos; categorías y reglas propias, y al corregir una categoría ofrece crear una regla.
- Capturas temporales que van solas a la papelera del sistema tras los días elegidos (también por categoría), con aviso el día antes, y detección de duplicados y casi duplicados.
- Acciones rápidas en la notificación y en el detalle: guardar enlaces en una nota de Obsidian, mandar la captura a Obsidian con una nota, crear un evento, abrir direcciones, llamar o copiar.
- Extras: mosaico de Ajustes rápidos "la próxima es temporal", widget de capturas recientes, estadísticas, respaldo para exportar e importar, "Compartir → Obsidian" desde cualquier app y mano dominante para los botones de abajo.
