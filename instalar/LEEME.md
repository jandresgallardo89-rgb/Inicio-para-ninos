# Mi Inicio: launcher para niños

Pantalla de inicio sencilla para el teléfono o la tablet del niño o niña (Android 7 o más nuevo; probada pensando en un Samsung Galaxy S10+):

- **Una sola pantalla**: reloj grande, saludo con su nombre y sus apps en tarjetas grandes de colores.
- **Solo las apps que tú elijas.** Si el niño logra abrir otra (desde notificaciones, recientes, Bixby, un enlace…), vuelve solo al inicio con el mensaje *"¡Ups! Esa app no está en tu inicio 🙂"*.
- **El panel de notificaciones se cierra solo**, así no llega a Ajustes, Wi-Fi ni modo avión.
- **Clave del adulto** (de 4 a 8 números, guardada cifrada). Todos los ajustes quedan detrás de ella y puedes cambiarla cuando quieras.
- **No se puede desinstalar** sin la clave.
- Las **compras dentro de apps y la Play Store quedan bloqueadas**, salvo que agregues la Play Store al inicio.
- **Horario permitido y límite diario de tiempo.** Fuera del horario, o cuando se acaba el tiempo del día, las apps se cierran, la pantalla se bloquea y el inicio muestra *"Es hora de descansar"*.
- **Avisos por voz**: el teléfono dice *"Se abrió YouTube Kids"*, *"Se cerró Cámara"*, *"Quedan 5 minutos"*… para que puedas estar pendiente sin mirar.
- **Aviso cuando la pantalla lleva 1 hora encendida** (o el tiempo que elijas), por voz y con una notificación.
- **Tiempo de pantalla** de hoy y de los últimos 7 días, por app, con el registro de lo que pasó.
- **La pantalla no se apaga sola** mientras se puede usar (lo puedes desactivar).
- **Gira sola** a horizontal o vertical según la rotación automática del teléfono o la tablet.

---

## 1. Instalación (una sola vez, desde el computador)

Necesitas **adb** (Android Platform Tools): <https://developer.android.com/tools/releases/platform-tools>.
Descomprime la carpeta `platform-tools` **dentro de esta misma carpeta**, o ten `adb` instalado en el sistema.

1. En el teléfono: **Opciones de desarrollador → Depuración USB** (o **Depuración inalámbrica**) activada.
2. Comprueba que el computador ve el teléfono:
   ```
   adb devices
   ```
   Si lo conectas por Wi-Fi, primero `adb connect IP:PUERTO` (o pasa la IP al script, como se ve abajo).
3. Ejecuta el instalador:
   - **Windows**: doble clic en `instalar.bat` (o en una consola: `instalar.bat 192.168.1.50:5555`)
   - **macOS / Linux**: `./instalar.sh` (o `./instalar.sh 192.168.1.50:5555`)

El script hace todo esto y muestra ✅ o ⚠️ en cada paso:

| Paso | Qué hace |
|---|---|
| 1 | Instala la app y le otorga sus permisos |
| 2 | La deja como **pantalla de inicio principal** |
| 3 | Le da un permiso especial para que **reactive sola el bloqueo** si algo lo apaga |
| 4 | Activa el **bloqueo de apps no permitidas** (servicio de accesibilidad) |
| 5 | Activa la **protección contra desinstalación** (administrador del dispositivo) |
| 6 | Quita las **restricciones de batería** para que Android no la pause |

4. En el teléfono aparece el asistente: **crea tu clave**, escribe el **nombre** del niño, elige los **colores** y sus **apps**.

> Si un paso queda en ⚠️, abre el **Panel del adulto → Estado de la protección** y toca **Arreglar**.

---

## 2. Uso diario

**El niño** solo ve su pantalla de inicio. Toca una tarjeta y se abre la app. El botón Atrás no hace nada en el inicio, y el botón Inicio siempre lo trae de vuelta aquí.

**El adulto**: **mantén presionado el candado 🔒** (arriba a la derecha) por 1,5 segundos y escribe la clave. En el **Panel del adulto** puedes:

- **Elegir y ordenar apps**: toca una app para agregarla o quitarla; usa las flechas ↑ ↓ para cambiar el orden.
- **Tiempo de pantalla**: cuánto se usó hoy y botón **Ver detalle por día y por app**.
- **Horario y límite de uso**: horas y días permitidos, tiempo máximo por día, **tiempo extra solo por hoy**, mantener la pantalla encendida y cada cuánto avisar.
- **Avisos por voz**: decir qué app se abre o se cierra, avisos de tiempo, y **Probar la voz**.
- **Personalizar**: nombre, colores (Cielo, Selva, Atardecer, Espacio) y tamaño de los íconos.
- **Cambiar clave** (primero pide la actual).
- **Usar el teléfono como adulto**: ver todas las apps o abrir los Ajustes de Android.
- Ver el **estado de la protección** y arreglar lo que falte.
- **Quitar Mi Inicio**.

**Modo adulto**: mientras está activo no se bloquea nada. Se cierra solo **al volver al inicio**, **al apagar la pantalla** o **al pasar el tiempo** que elijas (5, 15, 30 o 60 min).

5 claves incorrectas bloquean el teclado 30 s; si sigues fallando, la espera se duplica (hasta 15 min).

### Horario, límite y avisos

- **Horario**: por ejemplo de 8:00 a 20:00, de lunes a viernes. También sirve un horario que pasa la medianoche (18:00 a 01:00).
- **Límite diario**: sin límite, 30 min, 1 h, 1 h 30, 2 h o 3 h. Se cuenta solo el tiempo con la pantalla **encendida y desbloqueada en modo niño**; lo que usas tú en modo adulto no cuenta. Vuelve a cero cada día a medianoche.
- **5 minutos antes** del final, el teléfono avisa *"Quedan 5 minutos de pantalla"*. Al terminar dice *"Se acabó el tiempo de pantalla de hoy"* (o *"Terminó el horario permitido"*), vuelve al inicio y **bloquea la pantalla** unos segundos después. Te llega también una notificación.
- **Tiempo extra**: +15 min, +30 min o +1 h, solo por hoy.
- **Pantalla encendida 1 hora**: si la pantalla lleva encendida 1 hora sin un descanso de al menos 5 minutos, el teléfono dice *"Atención: la pantalla lleva encendida una hora"*, muestra una notificación y le recuerda al niño descansar los ojos. Puedes elegir 30 min, 1 h, 2 h o Nunca.
- **Durante una llamada** no se interrumpe nada: el aviso espera a que cuelgue.
- **Registro**: en *Tiempo de pantalla* ves, para cada día, el tiempo por app y la lista de lo que pasó (qué se abrió, qué se cerró, qué se bloqueó y los avisos). Se guardan las últimas 2 semanas, solo en el teléfono.

---

## 3. Si olvidas la clave

Por seguridad, la clave **solo se borra desde un computador** con depuración autorizada:

- Windows: `restablecer_clave.bat` · macOS/Linux: `./restablecer_clave.sh`

Las apps elegidas se conservan; el teléfono te pedirá crear una clave nueva.

> Consejo: no desactives la depuración USB, o perderás esta forma de recuperar la clave. Si la desactivas y además olvidas la clave, la única salida es arrancar el teléfono en **modo seguro** y quitar la app desde Ajustes.

---

## 4. Desinstalar

- Desde el teléfono: **Panel del adulto → Quitar protección y desinstalar**.
- Desde el computador: `desinstalar.bat` o `./desinstalar.sh` (también devuelve el inicio original de Samsung).

---

## 5. Límites que debes conocer

- Un niño con mucha práctica podría arrancar en **modo seguro** (mantener Bajar volumen al encender). Ahí Android apaga todas las apps instaladas, incluida esta. Ninguna app normal puede impedirlo.
- Las **llamadas entrantes**, las **alarmas** y los **permisos que piden sus apps** siguen funcionando.
- Si una app permitida intenta abrir otra que no lo está (por ejemplo, la cámara que abre la Galería, o un anuncio que abre el navegador), esa otra se bloquea. Agrégala también si quieres permitirla.
- **La voz sale con el volumen de notificaciones.** Si el teléfono está en silencio o en vibración, no se oye (la notificación y el registro sí quedan). Usa el motor de voz del teléfono: si no habla en español, instala la voz en español en *Ajustes → Administración general → Texto a voz*.
- **Mantener la pantalla encendida gasta más batería.** Si el niño deja el teléfono sobre la mesa, la pantalla sigue encendida hasta que se acabe el tiempo o alguien la apague con el botón.
- En **Android 7 y 8**, para que la pantalla se bloquee sola al acabarse el tiempo, vuelve a ejecutar el instalador (paso 5); en Android 9 o más nuevo no hace falta.
- Si el teléfono tiene la **rotación automática** apagada, Mi Inicio se queda en la orientación en que está, igual que el resto del teléfono.

---

## 6. Actualizar a una versión nueva

Ejecuta otra vez `instalar.bat` (o `./instalar.sh`) con el `MiInicio.apk` nuevo en esta carpeta. Se conservan la clave, las apps elegidas y todos los ajustes. El APK nuevo tiene que estar firmado con la misma llave (`keystore/`); si no, Android se niega a instalarlo encima.

---

## Código fuente y llave de firma

El código está en GitHub: <https://github.com/jandresgallardo89-rgb/Inicio-para-ninos>. Para recompilar: `./gradlew assembleRelease`.
La llave de firma (`keystore/`) **no está en el repositorio**: venía en la carpeta `codigo-fuente/keystore` del ZIP de la versión 1.0. Guárdala en un lugar privado: las actualizaciones futuras deben firmarse con esa misma llave, o Android no dejará instalarlas encima.
