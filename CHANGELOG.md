# Cambios

## [Unreleased]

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
