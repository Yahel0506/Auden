## Imagen y cristal

- **La animación de inicio vuelve a ir fluida.** Mientras la app se construía bajo la animación del logo, esta daba tirones. Ahora se reproduce en su propia superficie, que el arranque de la app no puede frenar, y la app se construye por pasos para estar lista cuando la animación termina.

## Correcciones

- **Un arranque más ligero.** Los géneros de tu historial de escucha y la comprobación del token de YouTube ya no retienen la pantalla mientras la app se abre.
- **Buscar y cargar ya no dejan de funcionar hasta reiniciar la app.** Al cerrar la conexión de Discord (cuando la presencia se detiene o se consulta una cuenta) se apagaban los hilos de red que comparte toda la app, y cada petición posterior fallaba con «executor rejected». Ahora siguen vivos mientras la app lo esté.
