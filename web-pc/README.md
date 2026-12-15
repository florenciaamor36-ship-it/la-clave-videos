# La Clave Video Web PC

Primer prototipo de cliente web independiente, aislado en la carpeta `web-pc/` y en su propia rama. No reemplaza ni modifica el cliente Android.

## Funciones de esta versión

- Buscar en YouTube y abrir resultados en el sitio oficial.
- Pegar un enlace de video de YouTube y reproducirlo mediante el reproductor oficial embebido (youtube-nocookie). La disponibilidad de inserción depende de YouTube y del video.
- Reproducir video o audio seleccionado desde la PC, sin subirlo a un servidor.
- Abrir y descargar una URL HTTPS que apunte directamente a un archivo al que el usuario tenga derecho de acceso. La descarga la controla el navegador y puede depender de CORS, cabeceras y configuración del servidor de origen.
- Instalable como PWA en navegadores compatibles; recursos estáticos disponibles en caché una vez visitada con conexión.

## Límites deliberados

No extrae ni descarga contenido desde YouTube ni desde otras páginas de terceros, no evita DRM, anuncios, autenticación ni restricciones regionales. La pestaña de YouTube usa los métodos oficiales y conserva las condiciones del servicio. No hay API key ni backend.

La app no puede reproducir todos los formatos: depende de los codecs admitidos por el navegador. Para archivos locales, el usuario puede abrirlos directamente desde su equipo.

## Probar

Servir `web-pc/` con un servidor HTTP estático (por ejemplo, GitHub Pages). `file://` no permite instalar el service worker/PWA. Abrir `index.html`; las funciones de archivos locales funcionan en navegadores modernos.

## Próximos pasos posibles

- Validar el diseño con la identidad visual final de La Clave.
- Probar PWA en Chrome/Edge y Firefox en PC.
- Agregar biblioteca local persistente solo tras definir UX y límites de almacenamiento.
- Evaluar una API oficial de búsqueda si se decide usarla (requiere clave y gestión de cuota).