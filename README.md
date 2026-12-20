# Inicio-para-ninos

**Mi Inicio** es una pantalla de inicio (launcher) sencilla para el teléfono de un niño o niña. Se probó pensando en un Samsung Galaxy S10+ y en tablet samsung S9+ (Android 12/16), pero funciona desde Android 7 en teléfonos y tablets, en vertical y en horizontal.

<p>
  <img src="capturas/7_inicio_tiempo_restante.png" width="200" alt="Inicio con el tiempo que queda">
  <img src="capturas/8_inicio_hora_de_descansar.png" width="200" alt="Fuera del horario: es hora de descansar">
  <img src="capturas/14_tiempo_de_pantalla.png" width="200" alt="Tiempo de pantalla por día y por app">
  <img src="capturas/4_clave.png" width="200" alt="Clave del adulto">
</p>
<p>
  <img src="capturas/10_inicio_horizontal.png" width="420" alt="Inicio en horizontal">
  <img src="capturas/12_inicio_tablet.png" width="200" alt="Inicio en una tablet">
</p>

## Qué hace

- **Una sola pantalla**: reloj, saludo con el nombre del niño y sus apps en tarjetas grandes de colores.
- **Solo las apps que elige el adulto**, en el orden que quiera; se pueden cambiar cuando se quiera.
- **Bloqueo de lo demás**: si se abre una app que no está en el inicio (desde Recientes, Bixby, un enlace…), el teléfono vuelve al inicio. El panel de notificaciones se cierra solo.
- **Clave del adulto** (4–8 números, guardada con PBKDF2 y sal). Todos los ajustes están detrás de ella. Tras 5 intentos fallidos, el teclado se bloquea un tiempo que va creciendo.
- **Protección contra desinstalación** (administrador del dispositivo).
- **Modo adulto** temporal: se cierra al volver al inicio, al apagar la pantalla o al pasar el tiempo elegido.
- 4 temas (Cielo, Selva, Atardecer, Espacio) y 3 tamaños de íconos.
- **Horario permitido** (horas y días) y **límite diario** de tiempo de pantalla, con tiempo extra solo por hoy. Al terminar, vuelve al inicio, muestra *"Es hora de descansar"* y bloquea la pantalla.
- **Avisos por voz**: dice qué app se abre, se cierra o se bloquea, y avisa cuando quedan 5 minutos.
- **Aviso tras 1 hora seguida** de pantalla encendida (configurable), por voz y con notificación.
- **Tiempo de pantalla**: hoy, últimos 7 días, por app y registro de actividad (2 semanas, solo en el teléfono).
- **Mantiene la pantalla encendida** mientras se puede usar (opcional).
- **Gira sola** según la rotación automática del equipo; en tablets las tarjetas y el reloj se agrandan.

## Instalar en el teléfono

1. Compila el APK (ver abajo) y cópialo como `instalar/MiInicio.apk`.
2. Activa la depuración USB o inalámbrica en el teléfono.
3. Ejecuta `instalar/instalar.bat` (Windows) o `instalar/instalar.sh` (macOS/Linux).

El script instala la app y la deja como inicio principal. Además le da sus permisos y activa el bloqueo, la protección contra desinstalación y la exención de batería. La guía completa, con la recuperación de la clave y la desinstalación, está en [`instalar/LEEME.md`](instalar/LEEME.md).

## Compilar

Requiere JDK 17+ y el Android SDK (plataforma 34).

```bash
./gradlew assembleDebug          # APK instalable firmado con la llave de depuración
./gradlew assembleRelease        # APK de release (firmado solo si existe keystore/)
./gradlew testReleaseUnitTest    # 119 pruebas (Robolectric, en Android 7 y 12); regenera capturas/
```

La llave de firma de release **no está en el repositorio**. Si tienes `keystore/miinicio.jks` y `keystore/keystore.properties`, ponlos en la carpeta `keystore/` y `assembleRelease` firmará con ellos. Las actualizaciones de una app ya instalada deben firmarse con la misma llave.

## Estructura

| Ruta | Contenido |
|---|---|
| `app/src/main/java/.../HomeActivity.java` | Pantalla de inicio del niño |
| `PinActivity.java` | Teclado de la clave (verificar, crear, cambiar) |
| `AdminActivity.java` | Panel del adulto |
| `AppPickerActivity.java` | Elegir y ordenar apps / abrir cualquier app en modo adulto |
| `SetupActivity.java` | Asistente de primera configuración |
| `GuardService.java` | Servicio de accesibilidad: bloquea apps no permitidas, cuenta el tiempo, aplica horario y límite, avisa por voz |
| `Schedule.java` | Reglas de horario, días y límite diario |
| `UsageStore.java` | Tiempo de pantalla por día y por app, y registro de actividad |
| `UsageActivity.java`, `BarChartView.java` | Pantalla de tiempo de pantalla y su gráfico de 7 días |
| `Speaker.java`, `Notifier.java` | Voz (TextToSpeech) y notificaciones para el adulto |
| `AdbCommandReceiver.java` | Comandos de mantenimiento solo para `adb` (restablecer clave, desproteger) |
| `Prefs.java`, `PinHash.java` | Ajustes guardados y hash de la clave |
| `app/src/test/` | Pruebas del guardián, del horario y del tiempo de pantalla, de la clave, y capturas |
| `instalar/` | Scripts de instalación, restablecimiento y desinstalación, y la guía |

Sin librerías externas en la app: solo el framework de Android. La fuente Nunito tiene licencia SIL Open Font License.
