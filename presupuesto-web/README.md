# PRESUPUESTO web

Versión para navegador de [PRESUPUESTO](../presupuesto/): funciona en iPhone, Android, Mac, Chromebook y PC.
La web está en [`docs/`](../docs/) y se publica con GitHub Pages.

## Acceso

- Se entra con una cuenta de Google. Solo pueden usarla los correos que el propietario autoriza
  (pestaña Cuentas → «Personas con acceso»).
- El control lo hacen las reglas de seguridad de Firestore ([`firestore.rules`](firestore.rules)), no la web:
  aunque alguien copie el código, no puede leer ni escribir datos sin estar autorizado.
- Cada persona tiene sus propios datos, guardados en Firestore y sincronizados entre sus dispositivos.

Sin configuración de Firebase (`docs/js/config.js` vacío) la web funciona en **modo prueba**: guarda los datos
solo en el navegador. Con `?ejemplo` en la dirección carga datos de muestra.

## Puesta en marcha (gratis, plan Spark de Firebase)

1. Crear un proyecto en la consola de Firebase.
2. Authentication → Método de acceso → Google → Habilitar. Añadir el dominio de GitHub Pages en «Dominios autorizados».
3. Firestore → Crear base de datos (modo producción). En «Reglas», pegar `firestore.rules` con el correo del propietario.
4. Registrar una app web y copiar su `firebaseConfig` en `docs/js/config.js` (no es secreto).
5. GitHub → Settings → Pages → «Deploy from a branch», carpeta `/docs`.

## Pruebas

```bash
cd presupuesto-web && npm install
```

```bash
npm test
```

```bash
npm run test:reglas
```

`npm test` comprueba la lógica (las mismas pruebas que la app Android). `npm run test:reglas` comprueba las reglas
de seguridad contra el emulador de Firestore (necesita Java).
