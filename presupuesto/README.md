# PRESUPUESTO

App Android para llevar los ingresos y gastos del mes, con saldo corrido.

## Qué hace

- **Campos por movimiento:** fecha, concepto, importe, tipo (ingreso o gasto) y saldo (calculado: lo que queda después de ese movimiento).
- **Cuentas (pestaña «Cuentas»):** Caja, Banco y Tarjetas. Dentro de cada tipo se crean las entidades que hagan falta (p. ej. «Efectivo», «Santander», «Visa BBVA»), cada una con su saldo inicial. En una tarjeta de crédito el saldo inicial puede ser negativo (lo que se debe). Cada movimiento va a una cuenta.
- **Resumen:** total general de hoy, subtotal de Caja, Banco y Tarjetas, saldo previsto (incluye lo programado) e ingresos y gastos del mes.
- **Traspasos entre cuentas** (botón «Traspaso»): sacar del cajero, ingresar efectivo, pagar la tarjeta desde el banco… Sale de una cuenta y entra en otra; el total general no cambia y no cuenta como ingreso ni gasto del mes. Se editan y se borran como una sola operación.
- **Previsión (pestaña «Previsión»):** con cuánto dinero contarás en una fecha, en total y por cuenta, y cuál es el punto más bajo hasta llegar a ella. Si en algún momento queda en negativo, lista los gastos pendientes hasta esa fecha para marcar cuáles mover a otra fecha; el botón «Sugerir qué mover» elige los menos gastos posibles que cubren lo que falta.
- **Activación (una copia, un móvil):** al instalar en un móvil nuevo, la app enseña el *código de este móvil* y pide un *código de activación*. Solo se pide esa vez. El propietario genera los códigos desde su propia app (pestaña Cuentas → «Activar otro móvil»). El código va ligado al móvil: si se copia la app o se restaura una copia de seguridad en otro teléfono, se vuelve a pedir. El móvil que ya tenía datos de una versión anterior queda activado y como propietario.
- **Repetir:**
  - *Una vez*.
  - *Mensual*: para ingresos o gastos. Se crea una fila por mes durante el número de meses que indiques (12 por defecto).
  - *En cuotas* (solo gastos): el importe total se reparte en N cuotas, una al mes. Si no divide exacto, las primeras cuotas suman un céntimo más para que el total cuadre.
- **Cuatro formas de cargar datos:**
  - Escribir a mano.
  - Dictar por voz («gasto 600 euros televisor en 6 cuotas», «ingreso 1.500 nómina mensual durante 3 meses», «gasto 20 luz el 3 de marzo»).
  - Escanear un documento con la cámara (ticket o factura): la app lee la fecha, el concepto y el total.
  - Elegir una foto de la galería, con el mismo lector.
- **Copia de seguridad** (pestaña Cuentas): «Exportar» guarda una copia de `presupuesto.json` donde elijas; «Importar» lee un archivo con ese mismo formato, lo comprueba entero (fechas, importes en céntimos positivos, cuentas que existen, ids únicos, traspasos completos) y, solo si es válido y confirmas «¿Reemplazar todos los datos actuales?», sustituye los datos. Si el archivo falla, avisa del motivo y no toca nada.
- **Sincronizar con Drive** (tarjeta «Copia de seguridad»): se pega el enlace de un archivo de Drive compartido como «Cualquier persona con el enlace» (`https://drive.google.com/file/d/ID/view`); la app lo descarga de `https://drive.google.com/uc?export=download&id=ID` con el botón «Sincronizar» y también al abrirse. El archivo se **combina por id** con los datos del móvil: lo nuevo se añade, lo que tiene el mismo id se actualiza con la versión de Drive y lo que solo está en el móvil no se toca. Para borrar desde Drive basta con `{"id": "...", "borrado": true}`. Todo se comprueba con las reglas de «Importar» antes de guardar; si falla (sin conexión, archivo no compartido, datos incorrectos) avisa y no cambia nada. Muestra la fecha y hora de la última sincronización.
- **Editar o borrar** un movimiento. En una serie se puede borrar solo la fila o toda la serie.
- Los datos se guardan solo en el móvil (`presupuesto.json` en el almacenamiento privado de la app).
- **Enviar la app** (tarjeta del propietario): comparte el propio APK por WhatsApp con las instrucciones de activación.
- El lector de texto es el de los servicios de Google Play: el APK pesa unos 2 MB. La primera vez el móvil descarga el modelo (hace falta internet una vez); después funciona sin conexión.

## Limitaciones conocidas

- El escaneo usa la foto de la cámara; no detecta los bordes del papel ni endereza la imagen. Conviene fotografiar el documento plano y con buena luz.
- La voz usa el reconocedor de voz de Android (en español). Tras dictar, revisa el formulario antes de guardar.
- Los movimientos no se sincronizan entre móviles ni se exportan todavía.
- Los traspasos son de una sola vez: no se pueden repetir cada mes.
- Los datos de la versión 1.0 pasan automáticamente a una caja llamada «Efectivo», que se puede renombrar.

## Activación: cómo funciona por dentro

- Código del móvil = 8 caracteres del SHA-256 del `ANDROID_ID`. Código de activación = 10 caracteres de HMAC-SHA256(clave, código del móvil).
- La clave **no está en el repositorio** (es público). Se lee del secreto de GitHub `ACTIVACION_SECRETO` o de `activacion.properties` (`secreto=` + 64 caracteres hex), que está en `.gitignore`. Si no hay ninguna, cada compilación genera una al azar y los códigos solo valen para ese APK.
- Los móviles activados no vuelven a comprobar la clave: si cambia en una versión nueva, siguen funcionando. Los códigos nuevos hay que generarlos con la app del propietario actualizada a esa misma versión.
- `propietarios.txt` lista los códigos de los móviles del propietario. No es secreto: solo da permisos en ese teléfono concreto, y sirve para no perder el permiso si se reinstala la app.
- Límite: la clave va dentro del APK. Frena a quien copia la app sin conocimientos técnicos; quien sepa descompilar un APK podría saltárselo.

## Vídeo tutorial

Se genera con la interfaz real de la app (Robolectric + Roborazzi, sin emulador) y datos de ejemplo:

```bash
./gradlew testDebugUnitTest -Pcapturas --tests '*TutorialCapturas*'
```

```bash
python3 tutorial/hacer_video.py PRESUPUESTO_tutorial.mp4
```

## Compilar

Requiere JDK 17 y el SDK de Android (plataforma 35).

```bash
./gradlew testDebugUnitTest
```

```bash
./gradlew assembleRelease
```

Sin `keystore.properties`, la versión release (optimizada con R8) se firma con la clave de depuración del equipo.

Para una versión firmada, pon `keystore.properties` (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`) junto a `build.gradle.kts` y ejecuta `./gradlew assembleRelease`. Ese fichero no se sube al repositorio. Usa siempre la misma clave: si cambia, Android no deja instalar la actualización encima de la anterior.
