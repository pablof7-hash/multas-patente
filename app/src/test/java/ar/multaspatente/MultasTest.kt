package ar.multaspatente

import org.junit.Assert.*
import org.junit.Test

class MultasTest {
    @Test fun bloquesPorFecha() {
        val t = """
Acta: 123
Fecha: 12/03/2024
Infracción: Exceso de velocidad
Importe: $ 45.000,50
Vencimiento: 10/04/2024
Acta: 456
Fecha: 01/06/2024
Infracción: Estacionar en lugar prohibido
Importe: $ 30.000
Total a pagar: $ 75.000
"""
        val m = Multas.parsear(t)
        assertEquals(2, m.size)
        assertEquals("12/03/2024", m[0].fecha)
        assertEquals("Exceso de velocidad", m[0].detalle)
        assertEquals(45000.5, m[0].importe!!, 0.001)
        assertEquals("Estacionar en lugar prohibido", m[1].detalle)
        assertEquals(30000.0, m[1].importe!!, 0.001)
        assertEquals("2 multas · Total $ 75.000,50", Multas.resumen(m))
    }

    @Test fun lineaCompacta() {
        val m = Multas.parsear("15/01/2023 Exceso de velocidad en autopista $ 1.234,56\n20/02/2023 Semáforo en rojo $ 2.000")
        assertEquals(2, m.size)
        assertEquals("Exceso de velocidad en autopista", m[0].detalle)
        assertEquals(1234.56, m[0].importe!!, 0.001)
    }

    @Test fun sinFechas() {
        val m = Multas.parsear("Velocidad no permitida\n$ 5.000\nNo respetar semáforo\n$ 7.500")
        assertEquals(2, m.size)
        assertEquals("Velocidad no permitida", m[0].detalle)
    }

    @Test fun montosYFrases() {
        assertEquals(45000.0, Multas.parsearMonto("45.000")!!, 0.0)
        assertEquals(1234.5, Multas.parsearMonto("1234.50")!!, 0.0)
        assertEquals("$ 1.234,50", Multas.plata(1234.5))
        assertTrue(Multas.diceSinMultas("El dominio no posee infracciones"))
        assertTrue(Multas.diceSinMultas("No se encontraron actas para el dominio"))
        assertFalse(Multas.diceSinMultas("Acta 1 $ 100"))
    }
}
