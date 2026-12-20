# Mi Inicio: launcher para niños

Pantalla de inicio sencilla para el Samsung Galaxy S10+ del niño o niña:

- **Una sola pantalla**: reloj grande, saludo con su nombre y sus apps en tarjetas grandes de colores.
- **Solo las apps que tú elijas.** Si el niño logra abrir otra (desde notificaciones, recientes, Bixby, un enlace…), vuelve solo al inicio con el mensaje *"¡Ups! Esa app no está en tu inicio 🙂"*.
- **El panel de notificaciones se cierra solo**, así no llega a Ajustes, Wi-Fi ni modo avión.
- **Clave del adulto** (de 4 a 8 números, guardada cifrada). Todos los ajustes quedan detrás de ella y puedes cambiarla cuando quieras.
- **No se puede desinstalar** sin la clave.
- Las **compras dentro de apps y la Play Store quedan bloqueadas**, salvo que agregues la Play Store al inicio.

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
- **Personalizar**: nombre, colores (Cielo, Selva, Atardecer, Espacio) y tamaño de los íconos.
- **Cambiar clave** (primero pide la actual).
- **Usar el teléfono como adulto**: ver todas las apps o abrir los Ajustes de Android.
- Ver el **estado de la protección** y arreglar lo que falte.
- **Quitar Mi Inicio**.

**Modo adulto**: mientras está activo no se bloquea nada. Se cierra solo **al volver al inicio**, **al apagar la pantalla** o **al pasar el tiempo** que elijas (5, 15, 30 o 60 min).

5 claves incorrectas bloquean el teclado 30 s; si sigues fallando, la espera se duplica (hasta 15 min).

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

---

## Carpeta `codigo-fuente`

Proyecto Android completo (Java, sin librerías externas). Para recompilar: `gradle assembleRelease`.
**Guarda bien `keystore/`**: las actualizaciones futuras deben firmarse con esa misma llave, o Android no dejará instalarlas encima.
