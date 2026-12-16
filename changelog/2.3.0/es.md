## Reproductor

- **La calidad Premium ya no retrasa una canción.** La canción empieza de inmediato con el stream normal, y la mejor calidad de YouTube Premium se cambia por debajo de la música cuando llega, en vez de hacer esperar a la canción.
- **Volumen en Chromecast.** Mientras transmites, los botones de volumen del móvil ahora mueven el volumen del Chromecast.
- **Videos como pistas.** *Reemplazar videos por pistas* (antes *Preferir versión solo música*) también busca el audio de un videoclip en tus addons instalados y reproduce el resultado más rápido; si no encuentra nada, el video conserva su imagen.
- **Dolby.** El AC-4 suena con el decodificador Dolby de Android y se etiqueta como Dolby Atmos igual que el E-AC-3.
- **Sugerencia de LDAC.** Si tus audífonos ofrecen un códec Bluetooth sin pérdida pero el teléfono eligió AAC, Auden te lo dice. Nunca cambia el códec por sí solo.
- **Reconectar y reanudar.** Un interruptor nuevo reanuda la música cuando se conecta un dispositivo de audio Bluetooth, junto al audio espacial.
- **Opciones de Reproduciendo.** *Mantener la pantalla encendida* mientras el reproductor está abierto, y *Ocultar el asa* de la parte de arriba del reproductor.
- **Háptica.** Un interruptor en Ajustes > Avanzado > Misceláneo enciende o apaga la vibración de los controles, de pausa y reanudar, y del reloj.
- **Letras.** Las etiquetas de dueto (v1:/v2:) ya no salen como letra, la puntuación con escapes se lee bien y una línea de la canción anterior ya no se queda mientras carga la letra de la siguiente. La tarjeta para compartir letras maneja escrituras de derecha a izquierda e índicas y mantiene el clip dentro de la canción.
- **Android Auto.** Cuatro pestañas en el coche, con portadas nítidas, búsqueda que también encuentra tu música descargada y local sin conexión, y un botón de Aleatorio en cualquier lista.
- **Reanuda donde te quedaste**, con las listas separadas por cuenta y por perfil.
- **Cola estable.** Ya no salta arriba mientras suena una canción, y el progreso sigue los saltos y Repetir uno.
- **Escuchar Juntos desde el coche:** inicia una fiesta con su QR y sal con dos toques. A un invitado bloqueado se le explica por qué se rechaza un control.

## Inicio

- **Animar portada.** El menú (tres puntos) de las listas hechas para ti tiene una fila nueva: **Animar portada** hace la animación de la portada, **Animando portada** muestra su progreso mientras se hace, y **Regenerar portada** la hace de nuevo y reemplaza la actual al terminar.

## Biblioteca

- **Elige qué muestra la cuadrícula.** Al editar las secciones de la Biblioteca, el título de la cuadrícula de debajo se vuelve una elección: lo añadido hace poco, lo reproducido, o todas las playlists.
- **Descarga cualquier lista.** Las listas de tu Biblioteca ahora tienen un botón de Descargar en el lugar de "Añadir". Muestra un círculo de progreso mientras descarga, se detiene donde va si lo pulsas, y pregunta antes de borrar cuando la lista ya está descargada. Descargar una lista también la añade a tu Biblioteca.
- **Los álbumes guardan toda su lista de pistas.** Un álbum descargado recuerda todas las pistas oficiales y su orden; sin conexión, las que no has descargado quedan bloqueadas. Un álbum de tu Biblioteca tiene la misma página que uno abierto desde fuera.
- **Fecha de adición.** Ordenar una playlist por "Fecha de adición" ahora usa el día en que cada canción entró a ella, no la fecha de su archivo.
- **Detección sin conexión.** Las listas encuentran con más fiabilidad las canciones que ya tienes descargadas o en tu música local, así que un álbum ya no aparece bloqueado sin conexión cuando sus canciones están en tu móvil.
- **Una canción, varias versiones.** Si descargaste una canción, sus otras versiones (el sencillo y la pista del álbum, por ejemplo) aparecen disponibles sin conexión con ese archivo, lo reproducen con la portada y los datos de la versión que abriste, y no se vuelven a descargar al descargar el álbum.
- **Las portadas se quedan en tu móvil.** Las portadas de tus playlists, álbumes, artistas seguidos y Recientes se guardan en el almacenamiento propio de la app y solo se borran cuando nada de la Biblioteca las usa, así que se ven sin conexión en cualquier momento.
- **Biblioteca más fluida.** Entrar a la Biblioteca abre solo las filas que ves, sin esperas ni marcadores de posición.

## Cuenta

- **Resonance.** Un scrobbler nuevo en *Cuenta y scrobbling*: servidor, usuario y clave API (oculta), y un umbral. Una reproducción cuenta una vez, tras escuchar de verdad el 45 %, y queda en cola si el servidor no responde. Un servidor con http:// solo se acepta en tu red local.

## Ajustes

- **Proxy para addons.** En *Fuentes*, un proxy global y uno por fuente. Si el proxy falla, la petición falla: nunca sale directa. Los addons con http:// solo se permiten en la red local.
- **Svenska y فارسی** se suman a los idiomas.

## Correcciones

- **Abrir artista y abrir álbum sin conexión.** Sin conexión, estos botones abren la página que tienes en el móvil en vez de mostrar un error.
- **Páginas de artista sin conexión.** Con el modo offline activo, un artista de tu música tiene la misma página que uno de internet: canciones descargadas, álbumes, sencillos y EPs, la descripción del artista y su firma, que se guardan para cada artista una vez que los has visto con conexión.
- **Jam.** Quitar o reordenar una canción puesta dos veces actúa sobre la copia siguiente, salir de una fiesta termina el control de ese dispositivo y el interruptor de AutoPlay de un invitado bloqueado se rechaza.
- **Importar de Spotify.** Un lote que falla se reintenta y se avisa; el total cuenta las canciones realmente agregadas. El inicio de sesión dentro de la app vuelve a pasar el paso del correo de Spotify.
- **Arreglos menores.** *Descargar todo* en una playlist baja la playlist completa, *Quitar del historial* encuentra su token, un botón de Discord con {song_name} ya no tumba la tarjeta, la descarga de actualizaciones se reanuda con un círculo de progreso y se aceptan enlaces de addon compartidos en base64.
