## Imagen y cristal

- **La animación de inicio vuelve a ir fluida.** Mientras la app se construía bajo la animación del logo, esta daba tirones. Ahora se reproduce en su propia superficie, que el arranque de la app no puede frenar, y la app se construye por pasos para estar lista cuando la animación termina.

## Correcciones

- **Un arranque más ligero.** Los géneros de tu historial de escucha y la comprobación del token de YouTube ya no retienen la pantalla mientras la app se abre.
- **Buscar y cargar ya no dejan de funcionar hasta reiniciar la app.** Al cerrar la conexión de Discord (cuando la presencia se detiene o se consulta una cuenta) se apagaban los hilos de red que comparte toda la app, y cada petición posterior fallaba con «executor rejected». Ahora siguen vivos mientras la app lo esté.
- **La pantalla siempre coincide con el selector de la barra.** Un toque que movía el selector pero terminaba sin abrir su pestaña (una pulsación que se deslizaba fuera de la pestaña, un toque cancelado por el sistema) dejaba el selector en una pestaña y la pantalla en otra. Cuando el selector se posa, la pantalla pasa a ser su pestaña.
- **Las listas guardadas en tu dispositivo se pueden volver a reordenar.** Tras mover una canción, Guardar seguía en gris porque esas listas se comparaban como si nada hubiera cambiado.
