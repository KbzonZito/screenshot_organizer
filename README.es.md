# Shoebox

[English](README.md)

Un lugar para tus capturas de pantalla. Shoebox lee cada captura nueva en tu teléfono, la ordena y la encuentra después por las palabras que contiene. No tiene permiso de internet, así que nada de lo que lee puede salir del teléfono.

<p><img src="docs/img/home.png" width="19%"> <img src="docs/img/categories.png" width="19%"> <img src="docs/img/expenses.png" width="19%"> <img src="docs/img/review.png" width="19%"> <img src="docs/img/dark.png" width="19%"></p>

## Qué hace

- **Busca** el texto dentro de tus capturas, por app, por categoría o por fecha ("recibos diciembre", "la semana pasada").
- **Ordena sola** en recibos, código, chats, lugares, memes, web, eventos y documentos. Si corriges una, puede convertirlo en regla.
- **Repaso** de las capturas nuevas de a diez: derecha mantener, izquierda papelera, arriba temporal.
- **Las capturas temporales** van a la papelera del sistema tras los días que elijas. Se pueden recuperar durante 30 días.
- **Códigos QR y de barras**, enlaces, fechas, direcciones y teléfonos se vuelven botones: conectarte al Wi-Fi, crear el evento, abrir el mapa.
- **Gastos** suma tus recibos por mes, con correcciones a mano y exportación a CSV.
- **Enlaces**, **recordatorios** y un **cofre** que se abre con tu huella. El cofre esconde capturas dentro de Shoebox; no cifra los archivos.
- **Colecciones** para un viaje, una compra o un proyecto, y **búsquedas guardadas** como separadores de la caja.
- **Comparte con cuidado**: recorta las barras del teléfono y tapa tarjetas, claves, correos y teléfonos. La app los encuentra y tú revisas. Comparte una copia.
- **Une** capturas hechas al ir bajando en una sola imagen larga.
- **Envíos y cupones**: copia el número de seguimiento o el código, y recibe un aviso el día antes de que venza un cupón.
- **Duplicados** y casi duplicados, lado a lado.
- **Obsidian**: manda una captura con su texto y tu nota a tu bóveda, con tu propio formato de nota, y un resumen semanal si lo quieres.
- **Tablet**: la cuadrícula queda al lado de la captura abierta.
- **Tu estilo**: el color de la caja, interior claro u oscuro, columnas, densidad, mano derecha o izquierda. Español e inglés.

## Opcional: Shoebox AI

[Shoebox AI](https://github.com/KbzonZito/shoebox_ai) es una app aparte que usa tu propia clave de la API de Claude para agregar títulos, resúmenes, traducción y respuestas sobre tus capturas. Es la única de las dos con acceso a internet. Sin ella, Shoebox funciona igual y sigue sin conexión. Si la instalas, tú eliges qué puede hacer, los números de tarjeta y las claves se tapan antes de enviar, y puedes leer todo lo que se envió.

## Instalar

Android 12 o más nuevo, ARM de 64 bits (casi cualquier teléfono desde 2017).

1. Descarga el APK de [la última versión](https://github.com/KbzonZito/screenshot_organizer/releases/latest).
2. Ábrelo. La primera vez, Android te pide permitir instalaciones desde tu navegador o gestor de archivos.
3. Dale a Shoebox acceso a todas las fotos, para que pueda ver tus capturas.

**Actualizaciones.** La app no puede buscarlas, porque no puede conectarse. [Agrégala a Obtainium](https://apps.obtainium.imranr.dev/redirect?r=obtainium://app/%7B%22id%22%3A%22dev.martinvergara.capturas%22%2C%22url%22%3A%22https%3A//github.com/KbzonZito/screenshot_organizer%22%2C%22author%22%3A%22KbzonZito%22%2C%22name%22%3A%22Shoebox%22%7D) para recibirlas, o instala el APK nuevo encima del anterior. Tus datos se conservan.

## Compruébalo

**Sin internet.** Mira los permisos de la app en los ajustes de Android o en [el manifiesto](app/src/main/AndroidManifest.xml). Toda compilación falla si el APK pide `INTERNET`. Los modelos que leen el texto vienen dentro del APK, y por eso pesa unos 38 MB.

**El APK es el que se compiló de este código.** Cada versión publica su SHA-256, y GitHub firma dónde se compiló:

```bash
gh attestation verify shoebox-X.Y.Z.apk -R KbzonZito/screenshot_organizer
```

**La firma.** SHA-256 del certificado, el mismo en todas las versiones:

```
D5:1E:79:75:E4:F6:4E:63:F9:59:25:EB:8D:1F:C2:D8:54:02:F0:DF:E0:17:E1:51:8F:03:40:07:94:91:CC:79
```

[Política de privacidad](PRIVACY.es.md)

## Apoyar

Gratis, sin anuncios, sin rastreo y sin nada bloqueado. Si te sirve, puedes [apoyarla en Ko-fi](https://ko-fi.com/kbzonzito).

## Compilar

```bash
scripts/build-apk.sh
```

Necesita JDK 21 y el SDK de Android. Ver [CONTRIBUTING.md](CONTRIBUTING.md) (en inglés), la [hoja de ruta](PLAN.md) y los [cambios](CHANGELOG.md).

## Licencia

[GPL-3.0](LICENSE). Incluye Google ML Kit, que no es de código abierto y tiene [sus propios términos](https://developers.google.com/ml-kit/terms), y la tipografía Familjen Grotesk con licencia SIL Open Font License.
