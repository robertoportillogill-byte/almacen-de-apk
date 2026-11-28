"""
Monta el vídeo tutorial de PRESUPUESTO a partir de las capturas reales de la app.

1) Capturas:  ./gradlew testDebugUnitTest -Pcapturas --tests '*TutorialCapturas*'   (salen en tutorial/capturas)
2) Vídeo:     python3 tutorial/hacer_video.py salida.mp4
"""
import json
import math
import os
import subprocess
import sys

from PIL import Image, ImageDraw, ImageFilter, ImageFont

AQUI = os.path.dirname(os.path.abspath(__file__))
CAPTURAS = os.path.join(AQUI, "capturas")
ANCHO, ALTO, FPS = 1080, 1920, 25
FUNDIDO = 0.6  # segundos
FUENTE = "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf"
FUENTE_NEGRITA = "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf"
NARANJA = (255, 152, 0)

# (captura, capítulo, título, texto)
ESCENAS = [
    (None, "", "PRESUPUESTO", "Guía completa de la app\n\n"
     "• Activar en un móvil nuevo\n• Pantalla principal y saldos\n• Cuentas: caja, bancos y tarjetas\n"
     "• Añadir por voz, escaneo, foto o a mano\n• Cuotas, mensuales y traspasos\n"
     "• Previsión y mover gastos\n• Pasar la app a un amigo"),
    ("01_activacion", "1 · ACTIVAR", "En un móvil nuevo",
     "Al instalar la app sale el «Código de este móvil». Mándalo con «Compartir» a quien te pasó la app."),
    ("02_activar", "1 · ACTIVAR", "Escribe tu código",
     "Escribe el código de activación que te den y pulsa «Activar». Solo se pide una vez."),
    ("03_movimientos", "2 · PANTALLA PRINCIPAL", "Tu dinero de un vistazo",
     "Total general de hoy, lo que hay en Caja, Banco y Tarjetas, y lo previsto con lo programado. "
     "Ingresos del mes en verde y gastos en rojo."),
    ("19_proximos", "2 · PANTALLA PRINCIPAL", "Mes actual y próximos meses",
     "Cada línea muestra el saldo después del movimiento. Debajo del mes actual salen los próximos meses "
     "programados (nómina, alquiler, cuotas) y al final los anteriores."),
    ("07_cuentas", "3 · CUENTAS", "Caja, bancos y tarjetas",
     "En la pestaña «Cuentas» ves el saldo de cada cuenta, el subtotal de cada tipo y el total general."),
    ("08_nueva_cuenta", "3 · CUENTAS", "Crear una cuenta",
     "Pulsa «+ Añadir»: elige el tipo, el nombre de la entidad y el saldo inicial. "
     "En una tarjeta de crédito pon la deuda en negativo."),
    ("04_nuevo", "4 · AÑADIR MOVIMIENTOS", "Cuatro formas de cargar",
     "Pulsa «Nuevo». Puedes dictarlo por Voz, Escanear un ticket con la cámara, elegir una Foto "
     "o escribirlo a mano."),
    ("06_cuenta", "4 · AÑADIR MOVIMIENTOS", "¿Con qué se paga?",
     "En el desplegable eliges la cuenta: caja, bancos o tarjetas. Ingreso o gasto con los botones de arriba."),
    ("15_voz", "4 · AÑADIR MOVIMIENTOS", "Por voz",
     "Di, por ejemplo, «gasto 40 euros gasolina con tarjeta». La app rellena el concepto, el importe "
     "y la tarjeta. Revisa y pulsa «Guardar»."),
    ("16_escaneo", "4 · AÑADIR MOVIMIENTOS", "Escaneando un ticket",
     "Lee el comercio, la fecha y el TOTAL. Si el ticket dice «tarjeta», elige tu tarjeta. "
     "Siempre puedes corregirlo antes de guardar."),
    ("05_cuotas", "4 · AÑADIR MOVIMIENTOS", "Compras a plazos",
     "Marca «En cuotas» y el número de cuotas. La app reparte el total y crea una cuota cada mes."),
    ("17_mensual", "4 · AÑADIR MOVIMIENTOS", "Ingresos y gastos fijos",
     "Marca «Mensual» y durante cuántos meses: nómina, alquiler, pensión… Se crean todos de una vez."),
    ("18_editar", "4 · AÑADIR MOVIMIENTOS", "Cambiar o borrar",
     "Toca cualquier movimiento para cambiarlo. Si es de una serie, borras solo ese o toda la serie."),
    ("09_traspaso", "5 · TRASPASOS", "Mover dinero entre cuentas",
     "Con «⇄ Traspaso»: sacar del cajero, ingresar efectivo o pagar la tarjeta desde el banco. "
     "El total general no cambia."),
    ("10_prevision", "6 · PREVISIÓN", "¿Con cuánto contaré?",
     "En «Previsión» elige una fecha (o «Fin de mes», «+3 meses»…) y verás el dinero que tendrás ese día."),
    ("20_por_cuenta", "6 · PREVISIÓN", "Por cuenta",
     "También ves cada cuenta en esa fecha: así sabes qué banco o tarjeta se queda en negativo."),
    ("11_faltan", "6 · PREVISIÓN", "Si te quedas en negativo",
     "Te dice cuánto falta y cuál es el peor día, aunque al final del mes vuelvas a positivo."),
    ("12_mover", "6 · PREVISIÓN", "Mover gastos a otra fecha",
     "«Sugerir qué mover» marca los menos gastos posibles para no quedar en negativo y enseña cómo quedaría. "
     "Confirma con «Mover»."),
    ("13_amigo", "7 · PASAR LA APP", "Enviar la app por WhatsApp",
     "En «Cuentas», abajo del todo (solo en tu móvil): «Enviar la app por WhatsApp», con las instrucciones."),
    ("14_codigo", "7 · PASAR LA APP", "Generar su código",
     "Escribe el código de su móvil, pulsa «Generar» y mándale el código de activación con «Compartir». "
     "Solo vale para su móvil."),
    (None, "", "¡Listo!", "Tus datos se guardan solo en tu móvil.\n\n"
     "Revisa siempre lo que rellena la voz o el escaneo antes de guardar."),
]


def fuente(tam, negrita=False):
    return ImageFont.truetype(FUENTE_NEGRITA if negrita else FUENTE, tam)


def partir(texto, f, ancho, dibujo):
    lineas = []
    for parrafo in texto.split("\n"):
        palabras, actual = parrafo.split(" "), ""
        for p in palabras:
            prueba = (actual + " " + p).strip()
            if dibujo.textlength(prueba, font=f) <= ancho:
                actual = prueba
            else:
                lineas.append(actual)
                actual = p
        lineas.append(actual)
    return lineas


def fondo():
    img = Image.new("RGB", (ANCHO, ALTO))
    d = ImageDraw.Draw(img)
    a, b = (15, 118, 110), (14, 116, 144)
    for y in range(ALTO):
        t = y / ALTO
        d.line([(0, y), (ANCHO, y)], fill=tuple(int(a[i] + (b[i] - a[i]) * t) for i in range(3)))
    return img


def leer_marcas():
    marcas = {}
    ruta = os.path.join(CAPTURAS, "marcas.jsonl")
    for linea in open(ruta, encoding="utf-8"):
        m = json.loads(linea)
        if "x" in m:
            marcas.setdefault(m["img"], []).append(m)
    return marcas


def escena_base(captura, capitulo, titulo, texto, base):
    """Devuelve la imagen fija de la escena y los recuadros a resaltar (en coordenadas del vídeo)."""
    img = base.copy()
    d = ImageDraw.Draw(img)
    margen = 70
    if captura is None:  # portada o cierre
        f_t, f_x = fuente(96, True), fuente(44)
        y = 520
        d.text((ANCHO // 2, y), titulo, font=f_t, fill="white", anchor="mm")
        y += 130
        for linea in partir(texto, f_x, ANCHO - 2 * margen, d):
            d.text((margen + 20, y), linea, font=f_x, fill="white")
            y += 62
        return img, []

    # Cabecera de texto
    y = 70
    d.text((margen, y), capitulo, font=fuente(32, True), fill=(204, 251, 241))
    y += 52
    d.text((margen, y), titulo, font=fuente(56, True), fill="white")
    y += 82
    f_x = fuente(38)
    for linea in partir(texto, f_x, ANCHO - 2 * margen, d):
        d.text((margen, y), linea, font=f_x, fill=(240, 253, 250))
        y += 52

    # Móvil con la captura
    pantalla = Image.open(os.path.join(CAPTURAS, captura + ".png")).convert("RGB")
    alto_disp = ALTO - max(y + 40, 520) - 50
    escala = alto_disp / pantalla.height
    w, h = int(pantalla.width * escala), int(pantalla.height * escala)
    pantalla = pantalla.resize((w, h), Image.LANCZOS)
    x0, y0 = (ANCHO - w) // 2, ALTO - 50 - h
    borde = 14
    sombra = Image.new("L", (ANCHO, ALTO), 0)
    ImageDraw.Draw(sombra).rounded_rectangle([x0 - borde + 10, y0 - borde + 18, x0 + w + borde + 10, y0 + h + borde + 18], 60, fill=110)
    sombra = sombra.filter(ImageFilter.GaussianBlur(22))
    img.paste((0, 0, 0), mask=sombra)
    d = ImageDraw.Draw(img)
    d.rounded_rectangle([x0 - borde, y0 - borde, x0 + w + borde, y0 + h + borde], 60, fill=(17, 24, 39))
    mascara = Image.new("L", (w, h), 0)
    ImageDraw.Draw(mascara).rounded_rectangle([0, 0, w, h], 46, fill=255)
    img.paste(pantalla, (x0, y0), mascara)

    recuadros = [
        (x0 + m["x"] * escala, y0 + m["y"] * escala, x0 + (m["x"] + m["w"]) * escala, y0 + (m["y"] + m["h"]) * escala)
        for m in MARCAS.get(captura, [])
    ]
    return img, recuadros


def resaltar(img, recuadros, t):
    if not recuadros:
        return img
    img = img.copy()
    d = ImageDraw.Draw(img)
    pulso = (math.sin(t * 2 * math.pi * 1.1) + 1) / 2  # 0..1
    grosor = int(5 + 5 * pulso)
    holgura = 8 + 6 * pulso
    for (a, b, c, e) in recuadros:
        d.rounded_rectangle([a - holgura, b - holgura, c + holgura, e + holgura], 18, outline=NARANJA, width=grosor)
    return img


def duracion(texto):
    return max(5.5, min(9.0, 3.0 + len(texto) / 28))


def main(salida):
    global MARCAS
    MARCAS = leer_marcas()
    base = fondo()
    escenas = []
    for captura, cap, titulo, texto in ESCENAS:
        img, rec = escena_base(captura, cap, titulo, texto, base)
        escenas.append((img, rec, duracion(texto)))

    ff = subprocess.Popen(
        ["ffmpeg", "-y", "-loglevel", "error", "-f", "rawvideo", "-pix_fmt", "rgb24", "-s", f"{ANCHO}x{ALTO}",
         "-r", str(FPS), "-i", "-", "-c:v", "libx264", "-preset", "medium", "-crf", "24", "-pix_fmt", "yuv420p",
         "-movflags", "+faststart", salida],
        stdin=subprocess.PIPE,
    )
    total = 0
    for i, (img, rec, dur) in enumerate(escenas):
        n = int(dur * FPS)
        nf = int(FUNDIDO * FPS)
        siguiente = escenas[i + 1][0] if i + 1 < len(escenas) else None
        for k in range(n):
            t = k / FPS
            cuadro = resaltar(img, rec, t) if t > 0.4 else img
            if siguiente is not None and k >= n - nf:
                alfa = (k - (n - nf)) / nf
                cuadro = Image.blend(cuadro, siguiente, alfa)
            ff.stdin.write(cuadro.tobytes())
            total += 1
    ff.stdin.close()
    ff.wait()
    print(f"{salida}: {total / FPS:.0f} s, {len(escenas)} escenas")


MARCAS = {}

if __name__ == "__main__":
    main(sys.argv[1] if len(sys.argv) > 1 else "PRESUPUESTO_tutorial.mp4")
