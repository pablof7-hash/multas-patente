package ar.multaspatente

import kotlin.math.roundToLong

/** Una infracción leída del texto de la respuesta. [importe] es null si no se encontró un monto. */
data class Multa(val fecha: String, val detalle: String, val importe: Double?)

/**
 * Convierte el texto de la página de resultados (CABA o Provincia) en una lista de multas.
 * No depende del HTML de cada sitio: corta el texto en bloques que arrancan en cada fecha
 * (o, si no hay fechas, en cada monto) y de cada bloque saca fecha, descripción e importe.
 */
object Multas {
    private val FECHA = Regex("""\b\d{1,2}[/-]\d{1,2}[/-]\d{2,4}\b""")
    private val MONTO = Regex("""\$\s?(\d[\d.]*(?:,\d{1,2})?)""")
    private val FECHA_SECUNDARIA = Regex("vencim|pag[oó]|emisi|notific|prescrip|l[ií]mite", RegexOption.IGNORE_CASE)
    private val FIN = Regex("^(total|cantidad|suma|subtotal)\\b", RegexOption.IGNORE_CASE)
    private val ROTULO_DETALLE = Regex("^(infracci[oó]n|falta|descripci[oó]n|motivo|concepto|detalle|norma|causa|tipo de infracci[oó]n)\\s*[:\\-]\\s*(.+)$", RegexOption.IGNORE_CASE)
    private val ROTULO_META = Regex("^(acta|nro|n[°ºo.]|n[uú]mero|estado|vencim|lugar|dominio|patente|juzgado|importe|monto|total|fecha|hora|domicilio|direcci[oó]n|radar|condici|origen|tribunal|ver|pagar|descargar|imprimir)", RegexOption.IGNORE_CASE)
    private val ROTULO_IMPORTE = Regex("importe|monto|a pagar|valor|multa", RegexOption.IGNORE_CASE)

    fun parsear(texto: String): List<Multa> {
        val lineas = ArrayList<String>()
        for (l in texto.lines().map { it.trim() }.filter { it.isNotEmpty() }) {
            if (FIN.containsMatchIn(l)) break
            lineas += l
        }
        val inicios = lineas.indices.filter { i ->
            FECHA.containsMatchIn(lineas[i]) && !FECHA_SECUNDARIA.containsMatchIn(lineas[i].replace(FECHA, ""))
        }
        val bloques: List<List<String>> = if (inicios.isNotEmpty()) {
            inicios.mapIndexed { k, i -> lineas.subList(i, if (k + 1 < inicios.size) inicios[k + 1] else lineas.size) }
        } else {
            // Sin fechas: un bloque por cada línea con monto, con las líneas previas como descripción.
            val out = ArrayList<List<String>>()
            var desde = 0
            for (i in lineas.indices) if (MONTO.containsMatchIn(lineas[i])) { out += lineas.subList(desde, i + 1); desde = i + 1 }
            out
        }
        return bloques.mapNotNull { bloque(it) }
    }

    private fun bloque(b: List<String>): Multa? {
        val fecha = b.firstNotNullOfOrNull { FECHA.find(it)?.value } ?: ""
        val importe = importeDe(b)
        val detalle = detalleDe(b)
        if (importe == null && detalle.isEmpty()) return null
        return Multa(fecha, detalle.ifEmpty { "Infracción" }, importe)
    }

    private fun importeDe(b: List<String>): Double? {
        val conMonto = b.filter { MONTO.containsMatchIn(it) }
        val linea = conMonto.firstOrNull { ROTULO_IMPORTE.containsMatchIn(it) && !FECHA_SECUNDARIA.containsMatchIn(it) }
            ?: conMonto.firstOrNull { !FECHA_SECUNDARIA.containsMatchIn(it) }
            ?: conMonto.firstOrNull()
            ?: return null
        return parsearMonto(MONTO.find(linea)!!.groupValues[1])
    }

    private fun detalleDe(b: List<String>): String {
        for (l in b) ROTULO_DETALLE.find(l)?.let { return limpiar(it.groupValues[2]) }
        for (l in b) {
            val s = limpiar(l.replace(FECHA, "").replace(MONTO, ""))
            if (s.count { it.isLetter() } >= 8 && !ROTULO_META.containsMatchIn(s)) return s
        }
        return ""
    }

    private fun limpiar(s: String) = s.replace(Regex("\\s+"), " ").trim(' ', '-', '–', ':', '|', '·', '.').take(140)

    /** "1.234,56" → 1234.56; "1234.50" → 1234.5; "45.000" → 45000. */
    fun parsearMonto(s: String): Double? {
        val t = s.trim().trimEnd('.', ',')
        val n = if (t.contains(',')) t.replace(".", "").replace(',', '.')
        else if (Regex("""\.\d{1,2}$""").containsMatchIn(t) && t.count { it == '.' } == 1) t
        else t.replace(".", "")
        return n.toDoubleOrNull()
    }

    /** 1234.5 → "$ 1.234,50"; sin decimales si es entero: "$ 45.000". */
    fun plata(v: Double): String {
        val c = (v * 100).roundToLong()
        val ent = (c / 100).toString().reversed().chunked(3).joinToString(".").reversed()
        val dec = (c % 100).toInt()
        return "$ " + ent + if (dec == 0) "" else "," + dec.toString().padStart(2, '0')
    }

    fun total(l: List<Multa>) = l.sumOf { it.importe ?: 0.0 }
    fun sinImporte(l: List<Multa>) = l.count { it.importe == null }

    /** "3 multas · $ 120.000" (más aviso si alguna no trae importe). */
    fun resumen(l: List<Multa>): String {
        val n = if (l.size == 1) "1 multa" else "${l.size} multas"
        val extra = sinImporte(l).let { if (it > 0) " (+$it sin importe)" else "" }
        return "$n · Total ${plata(total(l))}$extra"
    }

    /** Frases con las que los sitios dicen que no hay nada. */
    private val SIN = Regex(
        "no (posee|registra|tiene|presenta|se registran|se encontr\\w+|existen|hay|figura\\w*|cuenta con)[^.\\n]{0,60}(infracci|acta|deuda|multa|registro)|libre de deuda|sin (infracciones|multas|deuda|actas)|no (se )?(encontr|hall)\\w+[^.\\n]{0,40}(infracci|acta|multa|resultado)",
        RegexOption.IGNORE_CASE)
    fun diceSinMultas(texto: String) = SIN.containsMatchIn(texto)
    fun tieneFechaOMonto(texto: String) = FECHA.containsMatchIn(texto) || MONTO.containsMatchIn(texto)
}
