"""
Nombre y explicación sencilla de cada parámetro del glass tuner, y el rango de su slider:
id ("Archivo.kt:NOMBRE") -> (título, explicación, mínimo, máximo, paso).
Las explicaciones dicen qué se ve en la app y qué pasa al subirlo o bajarlo, sin términos técnicos.
"""

INFO = {
    # ======================= GOTA · MOVIMIENTO =======================
    "GlassSelectionPill.kt:TRAVEL_STIFFNESS": (
        "Velocidad de la gota al soltar el dedo",
        "Qué tan rápido llega la gota a su pestaña cuando sueltas el dedo. Súbelo y llega más rápido; bájalo y se desliza más despacio.",
        50, 900, 5),
    "GlassSelectionPill.kt:TRAVEL_DAMPING": (
        "Rebote de la gota al soltar el dedo",
        "Cuánto se pasa de su pestaña y regresa al soltar. Bájalo y rebota más; súbelo y se detiene en seco. Con el valor actual casi no rebota.",
        5, 120, 0.5),
    "GlassSelectionPill.kt:LIFT_STIFFNESS": (
        "Velocidad con que la gota se levanta y baja",
        "Qué tan rápido crece la gota al levantarla y qué tan rápido vuelve a su tamaño. Súbelo y el cambio es casi instantáneo; bájalo y es más lento.",
        50, 900, 5),
    "GlassSelectionPill.kt:LIFT_DAMPING_X": (
        "Rebote del ancho al levantar la gota",
        "Cuánto se ensancha de más la gota al levantarla antes de asentarse. Bájalo y se ensancha y rebota como goma; súbelo y crece justo hasta su tamaño.",
        4, 60, 0.5),
    "GlassSelectionPill.kt:LIFT_DAMPING_Y": (
        "Rebote del alto al levantar la gota",
        "Igual que el anterior, pero con la altura: cuánto se estira de más hacia arriba y abajo al levantarla. Bájalo para más rebote.",
        4, 60, 0.5),
    "GlassSelectionPill.kt:MATERIAL_STIFFNESS": (
        "Rapidez con que aparece el efecto de vidrio",
        "Al levantar la gota se enciende el efecto de cristal. Súbelo y aparece al instante; bájalo y se va formando poco a poco.",
        100, 3000, 10),
    "GlassSelectionPill.kt:MATERIAL_DAMPING": (
        "Suavidad con que aparece el vidrio",
        "Si el efecto de cristal se enciende con un pequeño parpadeo o de forma suave. Bájalo y puede parpadear; súbelo y aparece más suave.",
        10, 150, 0.5),
    "GlassSelectionPill.kt:APPROACH_STIFFNESS": (
        "Velocidad hacia el dedo",
        "Qué tan rápido corre la gota, ya levantada, hacia la pestaña donde pones el dedo. Súbelo y salta casi al instante; bájalo y se ve el recorrido.",
        100, 1500, 10),
    "GlassSelectionPill.kt:APPROACH_DAMPING": (
        "Rebote al llegar al dedo",
        "Cuánto se pasa la gota del dedo y regresa. Bájalo y se pasa un poco; súbelo y se detiene justo en el dedo.",
        10, 120, 0.5),
    "GlassSelectionPill.kt:ARRIVE_EPS": (
        "Qué tan cerca debe estar para contar como «llegó»",
        "Cuando la gota se acerca al dedo, deja de correr hacia él y empieza a seguirlo. Este valor dice qué tan cerca debe estar para eso (medido en fracciones de pestaña). Súbelo y cambia a seguir al dedo antes; bájalo y espera a estar exactamente encima.",
        0.02, 0.5, 0.01),
    "GlassSelectionPill.kt:HANDOVER_START": (
        "Cuándo empieza a bajar la gota al aterrizar",
        "Qué tan avanzado va el viaje cuando la gota empieza a bajar y a posarse (0 = al empezar, 1 = ya llegó). Súbelo y baja casi al final; bájalo y empieza a bajar durante el recorrido.",
        0.5, 1.0, 0.01),
    "GlassSelectionPill.kt:HANDOVER_TAU": (
        "Lo que tarda el vidrio en volverse selector plano",
        "Al bajar la gota, el cristal se transforma en el selector plano de siempre. Súbelo y el cambio es más lento y gradual; bájalo y es más rápido.",
        0.01, 0.5, 0.01),
    "GlassSelectionPill.kt:GLASS_RETURN_TAU": (
        "Lo que tarda en volver el vidrio al levantar",
        "Si levantas la gota otra vez justo después de bajarla, cuánto tarda en volver el efecto de cristal. Súbelo y vuelve más despacio.",
        0.01, 0.5, 0.01),
    "GlassSelectionPill.kt:FOLLOW_TAU": (
        "Retraso al seguir el dedo",
        "Al arrastrar, cuánto se queda atrás la gota respecto al dedo. Bájalo y va pegada al dedo; súbelo y lo sigue con retraso, como flotando.",
        0.005, 0.3, 0.005),
    "GlassSelectionPill.kt:SIGN_TAU": (
        "Suavidad del cambio de forma al cambiar de dirección",
        "Cuando la gota cambia de sentido, su forma estirada también cambia. Súbelo y el cambio de forma es más lento y suave; bájalo y es más brusco.",
        0.02, 1.0, 0.01),

    # ======================= GOTA · ELASTICIDAD =======================
    "GlassSelectionPill.kt:SAMPLE_WINDOW": (
        "Cuánto tiempo mira hacia atrás para deformarse",
        "La gota se estira según cuánto acelera. Esto es cuánto tiempo de movimiento reciente toma en cuenta. Más corto: reacciona a cada arranque; más largo: la forma cambia de manera más lenta y suave.",
        0.05, 0.6, 0.01),
    "GlassSelectionPill.kt:SENSITIVITY": (
        "Cuánto se estira la gota al moverse",
        "Qué tanto se deforma la gota (se estira y se aplasta) cuando arranca o frena. Súbelo y se deforma mucho aunque el movimiento sea suave; bájalo y casi no se deforma.",
        0.00001, 0.0004, 0.000005),
    "GlassSelectionPill.kt:MAX_DEFORMATION": (
        "Límite de deformación de la gota",
        "Lo máximo que puede estirarse o aplastarse la gota, como porcentaje de su tamaño (0,17 = 17 %). Súbelo para un efecto más exagerado, pero si lo subes mucho la gota puede salirse de la barra.",
        0.02, 0.4, 0.005),
    "GlassSelectionPill.kt:RESPONSE_TIME": (
        "Rapidez con que se deforma",
        "Qué tan rápido cambia de forma la gota cuando se mueve. Bájalo y se deforma al instante (más elástica); súbelo y se deforma con calma.",
        0.02, 0.5, 0.005),

    # ======================= GOTA · VIDRIO INTERIOR =======================
    "GlassSelectionPill.kt:BAR_EDGE_DENT": (
        "Separación entre el borde de la barra y el de la gota",
        "Dentro de la gota se ve un trozo de la barra con su borde. Esto mide qué tan metido hacia dentro se ve ese borde. Súbelo y el borde de la barra se ve más lejos del borde de la gota.",
        0, 24, 0.5),
    "GlassSelectionPill.kt:BAR_GLASS_BOOST": (
        "Qué tan sólida se ve la barra dentro de la gota",
        "La parte de la barra que se ve dentro de la gota puede verse más opaca. 0 la deja como está; 1 la hace el doble de opaca. Súbelo para que se vea más sólida.",
        0, 1.0, 0.01),
    "GlassSelectionPill.kt:BAR_EDGE_LIGHT": (
        "Brillo suave del borde dentro de la gota",
        "Dentro de la gota, junto al borde de la barra, hay un brillo suave que se va apagando hacia dentro. Súbelo y ese brillo se nota más; bájalo (o ponlo en 0) y desaparece.",
        0, 0.04, 0.0005),
    "GlassSelectionPill.kt:LENS_HEIGHT": (
        "Ancho de la franja que distorsiona la gota",
        "El borde de la gota deforma lo que hay detrás, como una lupa. Esto es qué tan ancha es esa franja, contada desde el borde hacia dentro. Súbelo y la distorsión abarca más; bájalo y queda solo en la orilla.",
        0, 60, 0.5),
    "GlassSelectionPill.kt:LENS_AMOUNT": (
        "Fuerza de la distorsión del borde de la gota",
        "Qué tanto deforma el borde de la gota lo que hay detrás. Súbelo y se ve más curvado y torcido; bájalo y el cristal se ve más liso.",
        0, 60, 0.5),

    # ======================= GOTA · TAMAÑO Y AGARRE =======================
    "GlassSelectionPill.kt:PILL_GROW_HEIGHT": (
        "Cuánto crece la gota al levantarla",
        "Cuánto más alta que la barra queda la gota al levantarla. Súbelo y sobresale más por arriba y por abajo; bájalo y se queda casi del tamaño de la barra.",
        0, 30, 0.5),
    "FloatingTabBar.kt:HELD_BAR_SCALE": (
        "Cuánto se infla la barra al llevar la gota",
        "Mientras arrastras la gota, toda la barra se hace un poco más grande. 1,045 significa 4,5 % más grande. Súbelo para que se infle más; con 1 no cambia de tamaño.",
        1.0, 1.15, 0.001),
    "FloatingTabBar.kt:PILL_ASPECT": (
        "Qué tan ancha es la gota en reposo",
        "Qué tan alargada es la gota cuando está quieta. Un número más alto la hace más ancha y ovalada; uno más bajo, más redonda.",
        1.0, 3.0, 0.01),
    "FloatingTabBar.kt:PILL_REST_TRIM": (
        "Cuánto más chica que la barra es la gota en reposo",
        "Cuánto menos alta que la fila de pestañas es la gota cuando está quieta. Súbelo y la gota queda más pequeña y con más aire arriba y abajo.",
        0, 20, 0.5),
    "FloatingTabBar.kt:HELD_BAR_PULL": (
        "Cuánto se mueve la barra hacia el dedo",
        "Cuando arrastras, la barra entera se corre un poco hacia donde va el dedo. Esto es lo máximo que puede correrse. Súbelo y la barra se mueve más con el dedo.",
        0, 20, 0.5),
    "FloatingTabBar.kt:HELD_BAR_PULL_SHARE": (
        "Qué tan pronto sigue la barra al dedo",
        "Qué parte del recorrido del dedo acompaña la barra antes de llegar a su máximo. Súbelo y la barra se mueve casi desde el principio; bájalo y se mueve poco.",
        0, 0.4, 0.005),
    "FloatingTabBar.kt:TWO_PHASE_MS": (
        "Duración del cambio entre barra completa y barra plegada",
        "Cuando la barra pasa de su forma completa a la compacta (y viceversa), cuánto dura el cambio, en milisegundos. Súbelo y el cambio es más lento.",
        100, 1500, 10),

    # ======================= NAVBAR · MEDIDAS Y PLEGADO =======================
    "GlassNavBar.kt:NAV_END_PADDING": (
        "Margen de las pestañas en los extremos",
        "Espacio entre la primera y la última pestaña y los bordes de la barra. Súbelo y las pestañas se juntan hacia el centro; además la gota tiene más espacio en los extremos.",
        0, 40, 0.5),
    "GlassNavBar.kt:NAV_PILL_INSET": (
        "Espacio de la gota arriba y abajo",
        "Cuánto separa la gota del borde de arriba y del de abajo de la barra. Súbelo y la gota se ve más baja; con 0 toca los bordes.",
        0, 12, 0.5),
    "GlassNavBar.kt:INLINE_GUTTER": (
        "Margen lateral de la barra plegada",
        "Cuando la barra está plegada en una sola fila, cuánto espacio deja a cada lado de la pantalla.",
        0, 60, 0.5),
    "GlassNavBar.kt:INLINE_SPACING": (
        "Separación entre elementos de la barra plegada",
        "Espacio entre los elementos de la fila compacta (la pestaña y el mini reproductor).",
        0, 40, 0.5),
    "GlassNavBar.kt:INLINE_LIFT": (
        "Desnivel entre barra completa y plegada",
        "Ajuste interno para que, al plegarse, la barra completa y la compacta queden alineadas por el centro. Normalmente no hace falta tocarlo.",
        0, 20, 0.5),
    "GlassNavBar.kt:ACCESSORY_TITLE_SIZE": (
        "Tamaño del nombre de la canción en el mini reproductor",
        "Tamaño de la letra del título de la canción en el mini reproductor de la barra.",
        8, 22, 0.5),
    "GlassNavBar.kt:ACCESSORY_TITLE_TRACKING": (
        "Separación entre letras del título",
        "Qué tan separadas están las letras del título en el mini reproductor. Súbelo y el texto se ve más abierto; bájalo y más apretado.",
        -1, 2, 0.05),
    "GlassNavBar.kt:ACCESSORY_ARTIST_SIZE": (
        "Tamaño del nombre del artista en el mini reproductor",
        "Tamaño de la letra del artista en el mini reproductor.",
        8, 20, 0.5),
    "GlassNavBar.kt:ACCESSORY_ARTIST_TRACKING": (
        "Separación entre letras del artista",
        "Qué tan separadas están las letras del nombre del artista.",
        -1, 2, 0.05),
    "GlassNavBar.kt:ACCESSORY_ART_SIZE": (
        "Tamaño de la portada del mini reproductor",
        "Tamaño de la portada pequeña que aparece en el mini reproductor.",
        16, 56, 0.5),
    "GlassNavBar.kt:ACCESSORY_ART_CORNER": (
        "Redondeo de la portada del mini reproductor",
        "Qué tan redondeadas están las esquinas de esa portada. Súbelo para esquinas más redondas.",
        0, 28, 0.5),
    "GlassNavBar.kt:EXPANDED_GLYPH_SIZE": (
        "Tamaño del botón de reproducir (mini reproductor ampliado)",
        "Tamaño del ícono de reproducir/pausa cuando el mini reproductor está en su forma grande.",
        16, 48, 0.5),
    "GlassNavBar.kt:NAV_SPRING_DAMPING": (
        "Rebote de la barra al plegarse y desplegarse",
        "Cuánto se pasa la barra de su lugar y regresa al plegarse o desplegarse. Bájalo y rebota más; con 1 no rebota.",
        0.3, 1.2, 0.01),
    "GlassNavBar.kt:FOLD_IN_STIFFNESS": (
        "Velocidad al plegar la barra",
        "Qué tan rápido se pliega la barra completa hasta convertirse en la fila compacta. Súbelo y se pliega casi al instante.",
        100, 1500, 10),
    "GlassNavBar.kt:NARROW_IN_STIFFNESS": (
        "Velocidad con que se estrecha al plegar",
        "Qué tan rápido se hace más angosta la barra mientras se pliega.",
        100, 1500, 10),
    "GlassNavBar.kt:DROP_IN_STIFFNESS": (
        "Velocidad con que baja al plegar",
        "Qué tan rápido baja la barra de posición mientras se pliega. Súbelo y baja más rápido.",
        100, 1500, 10),
    "GlassNavBar.kt:DROP_IN_DELAY_MS": (
        "Espera antes de bajar al plegar",
        "Milisegundos que espera la barra, después de empezar a estrecharse, antes de empezar a bajar.",
        0, 400, 5),
    "GlassNavBar.kt:RISE_STIFFNESS": (
        "Velocidad con que sube al desplegar",
        "Qué tan rápido sube la barra cuando se vuelve a desplegar. Súbelo y sube más rápido.",
        100, 1500, 10),
    "GlassNavBar.kt:WIDEN_STIFFNESS": (
        "Velocidad con que se ensancha al desplegar",
        "Qué tan rápido se hace más ancha la barra al desplegarse. Súbelo y se abre más rápido.",
        100, 1500, 10),
    "GlassNavBar.kt:WIDEN_DELAY_MS": (
        "Espera antes de ensancharse al desplegar",
        "Milisegundos que espera la barra, después de empezar a subir, antes de empezar a ensancharse.",
        0, 400, 5),
    "GlassNavBar.kt:FOLD_OUT_STIFFNESS": (
        "Velocidad con que se abre desde el círculo",
        "Qué tan rápido se abre la barra de pestañas desde su forma de círculo. Bájalo y se abre más despacio, sin sentirse brusca.",
        100, 1500, 10),
    "GlassNavBar.kt:FOLD_OUT_DELAY_MS": (
        "Espera antes de abrirse desde el círculo",
        "Milisegundos de espera antes de que la barra empiece a abrirse desde el círculo.",
        0, 400, 5),
    "GlassNavBar.kt:ACCESSORY_SWELL": (
        "Cuánto se infla el mini reproductor al rebotar",
        "Cuando la barra rebota al subir, el cristal del mini reproductor se infla un poco. Súbelo y se infla más, como un globo.",
        0, 3, 0.05),
    "GlassNavBar.kt:CONTENT_SWELL": (
        "Cuánto se infla lo de adentro del mini reproductor",
        "Lo mismo que el anterior, pero para lo que hay dentro (portada y textos). Súbelo y se inflan más.",
        0, 4, 0.05),
    "GlassNavBar.kt:INLINE_ROW": (
        "Altura de la barra plegada",
        "Altura de la fila compacta de la barra.",
        32, 72, 0.5),
    "GlassNavBar.kt:ACCESSORY_HEIGHT": (
        "Altura del mini reproductor",
        "Altura del mini reproductor que va dentro de la barra.",
        32, 72, 0.5),
    "GlassNavBar.kt:ACCESSORY_GAP": (
        "Separación entre el mini reproductor y la barra",
        "Espacio entre el mini reproductor y la barra de pestañas.",
        0, 24, 0.5),
    "GlassNavBar.kt:GLASS_SPAN": (
        "Cuánto dura el vidrio de la barra al abrir el reproductor",
        "Al abrir el reproductor completo, qué parte del movimiento conserva todavía el cristal y las líneas de la barra (0 = nada, 1 = todo el movimiento).",
        0.02, 0.6, 0.01),
    "GlassNavBar.kt:MORPH_GLASS_SPAN": (
        "Cuánto dura el cristal estirado al abrir el reproductor",
        "Al abrir el reproductor, qué parte del movimiento se ve el cristal estirado debajo de él. Bájalo y el cristal desaparece antes.",
        0.1, 1.0, 0.01),
    "GlassNavBar.kt:MORPH_SHEET_CORNER": (
        "Redondeo del reproductor al abrirse",
        "Qué tan redondeadas están las esquinas del reproductor mientras se abre.",
        0, 80, 1),
    "GlassNavBar.kt:TRANSPORT_FADE_SPAN": (
        "Cuándo se desvanecen los botones al abrir el reproductor",
        "Qué parte del movimiento tardan en desaparecer los botones de reproducción del mini reproductor al abrir el reproductor.",
        0.05, 0.8, 0.01),

    # ======================= NAVBAR · MEDIDAS GENERALES =======================
    "FloatingBottomBar.kt:PILL_INSET": (
        "Espacio entre el selector y las pestañas",
        "Hueco entre el borde del selector de la pestaña activa y el ícono y texto que tiene dentro. Súbelo y el selector queda más holgado.",
        0, 12, 0.5),
    "FloatingBottomBar.kt:NAV_BAR_GUTTER": (
        "Margen lateral de la barra",
        "Espacio entre la barra de pestañas y los bordes de la pantalla. Súbelo y la barra queda más angosta.",
        0, 40, 0.5),
    "FloatingBottomBar.kt:NAV_BAR_LIFT": (
        "Qué tan arriba flota la barra",
        "Cuánto queda la barra por encima de la barra de gestos del sistema. Súbelo y la barra queda más arriba.",
        0, 30, 0.5),
    "FloatingBottomBar.kt:GESTURE_BAR_FLOOR": (
        "Margen inferior supuesto cuando no hay dato del sistema",
        "Espacio que se deja abajo cuando el teléfono no informa de la barra de gestos.",
        0, 40, 0.5),
    "FloatingBottomBar.kt:TAB_VERTICAL_PADDING": (
        "Espacio arriba y abajo de cada pestaña",
        "Aire arriba y abajo de cada pestaña. Súbelo y la barra se hace más alta.",
        0, 16, 0.25),
    "FloatingBottomBar.kt:TAB_ICON_LABEL_GAP": (
        "Separación entre el ícono y su nombre",
        "Espacio entre el ícono de cada pestaña y el texto que lleva debajo.",
        0, 10, 0.25),
    "FloatingBottomBar.kt:TAB_ICON_SIZE": (
        "Tamaño de los íconos de las pestañas",
        "Tamaño de cada ícono de la barra. Súbelo y los íconos (y la barra) se hacen más grandes.",
        16, 44, 0.5),
    "FloatingBottomBar.kt:STRETCH": (
        "Estiramiento del selector en la barra sencilla",
        "En la barra sin efecto de vidrio, cuánto se alarga el selector mientras viaja a otra pestaña. Súbelo para un efecto más líquido; con 0 es un rectángulo que solo se desliza.",
        0, 0.6, 0.01),
    "FloatingBottomBar.kt:SQUASH": (
        "Aplastamiento del selector en la barra sencilla",
        "Cuánto se aplasta el selector (se hace más bajo) cuando se estira. 0 = no se aplasta; 1 = se aplasta lo justo para conservar su tamaño, como una gota de agua.",
        0, 1.5, 0.01),

    # ======================= LIQUID GLASS · MATERIAL =======================
    "LiquidGlass.kt:VIBRANCY": (
        "Intensidad de los colores a través del vidrio (base)",
        "Qué tan vivos se ven los colores de lo que hay detrás del vidrio. 1 = normales; más alto: más intensos; 0 = en blanco y negro.",
        0, 3, 0.05),
    "LiquidGlass.kt:BLUR_RADIUS_DP": (
        "Desenfoque del vidrio (base)",
        "Qué tan borroso se ve lo que hay detrás del vidrio. Súbelo y se ve más borroso; con 0 se ve nítido.",
        0, 40, 0.5),
    "LiquidGlass.kt:LENS_HEIGHT": (
        "Ancho de la zona curvada del vidrio (base)",
        "El borde del vidrio curva lo que hay detrás, como una lupa. Esto es qué tan ancha es esa franja curvada, de 0 a 1 respecto a su altura. Súbelo y la curva llega más hacia el centro.",
        0, 1.5, 0.01),
    "LiquidGlass.kt:LENS_AMOUNT": (
        "Fuerza de la curva del borde del vidrio (base)",
        "Qué tanto se tuerce lo que hay detrás en el borde del vidrio. Súbelo y el borde se ve más curvado; bájalo y se ve más liso.",
        0, 1.5, 0.01),
    "LiquidGlass.kt:LENS_MAX_DP": (
        "Límite del borde curvado en vidrios grandes",
        "En vidrios muy grandes, evita que la franja curvada del borde se haga enorme. Es lo máximo que puede medir esa franja.",
        0, 120, 1),
    "LiquidGlass.kt:SURFACE_OPACITY": (
        "Qué tan lechoso es el vidrio (base)",
        "El vidrio lleva encima un velo claro u oscuro para que se lea lo que hay sobre él. Súbelo y el vidrio se ve más opaco y lechoso; bájalo y se ve más transparente.",
        0, 1, 0.01),
    "LiquidGlass.kt:GLASS_DESIGN_POINT": (
        "Valor del control de opacidad en que el vidrio está como se diseñó",
        "En Ajustes hay un control para la opacidad del vidrio. Este número es la posición de ese control (de 0 a 1) en la que el vidrio se ve como se diseñó. 0,6 = 60 %.",
        0, 1, 0.01),
    "LiquidGlass.kt:EDGE_TINT": (
        "Color del borde del vidrio",
        "Cuánto del color de la página toma la línea fina del borde del vidrio. Súbelo y el borde se tiñe más; bájalo y queda más neutro.",
        0, 1, 0.01),
    "LiquidGlass.kt:GLASS_MIDDLE_SHARE": (
        "Opacidad del centro comparada con los bordes",
        "El velo del vidrio no es igual en todo: en el centro suele ser más ligero que en los bordes. Con este número, el centro conserva esa parte de la opacidad de los bordes. Bájalo y el centro se ve más transparente.",
        0, 1.5, 0.01),
    "LiquidGlass.kt:GLASS_MIDDLE_SHARE_GAIN": (
        "Ajuste fino del centro según la opacidad",
        "Corrige un poco la opacidad del centro según el valor del control de opacidad de Ajustes. Normalmente no hace falta tocarlo.",
        0, 1, 0.005),
    "LiquidGlass.kt:GLASS_RESOLUTION_SCALE": (
        "Calidad del desenfoque del vidrio",
        "A qué resolución se procesa el fondo del vidrio. Bájalo y es más fluido y gasta menos batería, pero se ve más borroso; con 1 se ve lo mejor posible pero cuesta más.",
        0.1, 1, 0.01),
    "LiquidGlass.kt:GLASS_EDGE_WIDTH": (
        "Grosor de la línea fina del borde",
        "Grosor de la línea delgada que rodea a las barras y que hace de borde donde no se dibuja el vidrio.",
        0, 3, 0.05),
    "LiquidGlass.kt:DARK_INDICATOR_OPACITY": (
        "Oscuridad del selector en tema oscuro",
        "Qué tan oscuro es el selector de la pestaña activa cuando la app está en tema oscuro (se ve como un hueco hundido). Súbelo y se marca más.",
        0, 1, 0.01),
    "LiquidGlass.kt:ALERT_FILM_GAIN": (
        "Opacidad del vidrio en alertas y menús",
        "Qué tan opacos son los menús y las alertas comparados con la barra. Súbelo y se ven más sólidos.",
        0.5, 3, 0.02),
    "LiquidGlass.kt:NAV_GLASS_EDGE": (
        "Opacidad extra en los bordes de la barra",
        "El vidrio de la barra se vuelve más opaco del centro hacia los bordes. Súbelo y los bordes se ven más sólidos.",
        0, 1, 0.01),
    "LiquidGlass.kt:NAV_GLASS_DEPTH": (
        "Curvatura del borde de la barra",
        "Qué tanto curva el vidrio de la barra lo que hay detrás en sus extremos. Bájalo y la página casi no se tuerce.",
        0, 2, 0.01),
    "LiquidGlass.kt:NAV_GLASS_BLUR": (
        "Desenfoque de la barra",
        "Qué tan borroso se ve lo que hay detrás de la barra de pestañas. Bájalo y se ve casi nítido a través de la barra.",
        0, 1, 0.01),
    "LiquidGlass.kt:NAV_GLASS_VIBRANCY": (
        "Intensidad de los colores a través de la barra",
        "Qué tan vivos se ven los colores de la página a través de la barra. Súbelo y se ven más intensos.",
        0, 4, 0.05),
    "LiquidGlass.kt:GLASS_PRESS_GROW": (
        "Cuánto crece un botón de vidrio al presionarlo",
        "Cuánto se agranda un botón de vidrio mientras lo mantienes presionado. 1,14 = 14 % más grande; con 1 no cambia de tamaño.",
        1, 1.5, 0.005),
}
