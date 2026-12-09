# App de Android · Rancho Los Toros

Es la misma app de siempre (https://jhona79961080-maker.github.io/Rancho./) dentro de una app de Android,
con una sola cosa extra: **en Rutas y entregas, la ubicación del conductor sigue llegando aunque use
Google Maps, WhatsApp u otra app, o apague la pantalla.** Mientras está en ruta, el celular muestra
el aviso fijo «En ruta · Rancho Los Toros», con el botón «Terminar ruta».

No usa librerías de nadie: solo Android y el servidor de Apps Script.

## Cómo se compila
GitHub la compila solo (Actions → «App Android») cada vez que cambia algo en esta carpeta, y la publica en
Releases. Descarga directa de la última versión:

https://github.com/jhona79961080-maker/Rancho./releases/latest/download/RanchoLosToros.apk

También se puede compilar a mano: Actions → App Android → Run workflow.

## Cómo se instala en el celular
1. Abrir el enlace de arriba en el celular (Chrome) y descargar RanchoLosToros.apk.
2. Abrirlo. Android pide permitir «instalar apps de esta fuente»: permitir.
3. Abrir «Los Toros», entrar con el usuario de siempre.
4. Al tocar «Empezar ruta», permitir la ubicación y los avisos. La primera vez también pide
   «dejar que funcione en segundo plano» (ahorro de batería): aceptar.

En Xiaomi, Redmi, Oppo, Vivo y algunos Samsung, además: Ajustes → Apps → Los Toros → Batería →
«Sin restricciones», para que el celular no la cierre.

## Firma (opcional, para actualizar sin desinstalar)
Sin firma propia, cada compilación sale con una firma de prueba distinta: para pasar a una versión
nueva hay que desinstalar la anterior. Para evitarlo, se puede guardar una firma fija en
Settings → Secrets and variables → Actions:
- `FIRMA_B64`: el archivo .jks en base64 (alias `rancho`)
- `FIRMA_CLAVE`: su contraseña

## Los cambios de pantallas no necesitan una app nueva
La app carga las pantallas desde Apps Script. Lo único que vive aquí es el GPS en segundo plano,
el botón atrás y compartir archivos.
