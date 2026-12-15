# La Clave Video Web PC

Web de escritorio de La Clave Video. La aplicación Android original queda intacta.

## Funciones

- Buscar videos con la YouTube Data API v3 oficial (cada usuario ingresa su propia clave en la página).
- Abrir los resultados dentro de la misma página usando el reproductor oficial de YouTube; también admite pegar un enlace de YouTube.
- Reproducir archivos de audio y video de la PC sin subirlos.
- Reproducir enlaces HTTPS directos a archivos propios o autorizados. No ofrece descargas de archivos ni de videos de YouTube.
- Instalable como PWA en navegadores compatibles.

## Búsqueda API

Se necesita una clave de YouTube Data API v3 configurada por el titular de un proyecto Google Cloud. La app no incluye una clave compartida ni la escribe en el repositorio; se conserva en `sessionStorage` solo durante la sesión de la pestaña y se envía directamente a Google al buscar. Restringí la clave a YouTube Data API v3 y al dominio web. Google puede aplicar cuotas y restricciones al proyecto. Si no se configura la clave, no se pueden realizar búsquedas.

## Límites

La web no usa NewPipe Extractor ni un proxy para extraer o descargar streams de YouTube. YouTube se ve en el reproductor oficial; disponibilidad, edad, restricciones y permiso de inserción dependen del video y de YouTube. La reproducción web se limita a archivos locales o enlaces HTTPS directos. No ofrece descargas de medios. No se evitan DRM, restricciones de acceso ni autenticación.

## Publicación y pruebas

Publicar la carpeta `web-pc/` con alojamiento estático HTTPS; la PWA y el service worker necesitan HTTP(S). Probar búsqueda solo con una clave API propia, restringida al host donde se publica.
