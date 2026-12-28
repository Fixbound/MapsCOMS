package com.mapscoms.app.data

import com.mapscoms.shared.model.TransitData
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NotificationRedactorTest {

    @Test
    fun `stop names from transit data are masked with specific entity placeholders`() {
        val transitData = TransitData(
            currentStop = "Av. Santa Fe y Callao",
            nextStop = "Facultad de Medicina",
            destinationStop = "Retiro",
            transferStop = "Plaza Miserere"
        )

        val input = "Subiste en Av. Santa Fe y Callao. Próxima parada: Facultad de Medicina. Destino: Retiro. Combinación en Plaza Miserere."
        val redacted = NotificationRedactor.redact(input, transitData)

        assertEquals(
            "Subiste en [CURRENT_STOP]. Próxima parada: [NEXT_STOP]. Destino: [DESTINATION_STOP]. Combinación en [TRANSFER_STOP].",
            redacted
        )
    }

    @Test
    fun `gps coordinates are masked`() {
        val input = "Ubicación detectada: -34.603722, -58.381592 cerca de la estación."
        val redacted = NotificationRedactor.redact(input)

        assertEquals("Ubicación detectada: [COORDINATES] cerca de la estación.", redacted)
    }

    @Test
    fun `street addresses and intersections are masked`() {
        val input1 = "Caminar hacia Av. Corrientes 1234 para abordar el colectivo."
        val redacted1 = NotificationRedactor.redact(input1)
        assertEquals("Caminar hacia [STREET_ADDRESS] para abordar el colectivo.", redacted1)

        val input2 = "Parada ubicada en Av. Santa Fe y Callao."
        val redacted2 = NotificationRedactor.redact(input2)
        assertEquals("Parada ubicada en [INTERSECTION].", redacted2)
    }

    @Test
    fun `personal place aliases are masked`() {
        val input = "Ruta desde Casa hacia Trabajo pasando por Oficina y Gym."
        val redacted = NotificationRedactor.redact(input)
        assertEquals("Ruta desde [SAVED_PLACE] hacia [SAVED_PLACE] pasando por [SAVED_PLACE] y [SAVED_PLACE].", redacted)
    }

    @Test
    fun `contextual destination and alight clauses are masked when stops are not in transit data`() {
        val input1 = "Línea 152 hacia Retiro"
        val redacted1 = NotificationRedactor.redact(input1)
        assertEquals("Línea 152 hacia [DESTINATION]", redacted1)

        val input2 = "Bajate en Leandro N. Alem"
        val redacted2 = NotificationRedactor.redact(input2)
        assertEquals("Bajate en [TARGET_STOP]", redacted2)
    }

    @Test
    fun `transit line badges and ETA tokens are preserved`() {
        val input = "Línea 152 • Quedan 4 paradas (11 min)"
        val redacted = NotificationRedactor.redact(input)
        assertEquals("Línea 152 • Quedan 4 paradas (11 min)", redacted)
    }

    @Test
    fun `zero width spaces are preserved and correctly detected`() {
        val input = "Línea \u200b152\u200b hacia Retiro"
        assertTrue(NotificationRedactor.hasZeroWidthSpaces(input))
        assertFalse(NotificationRedactor.hasZeroWidthSpaces("Línea 152 hacia Retiro"))

        val redacted = NotificationRedactor.redact(input)
        assertTrue(redacted.contains("\u200b"))
        assertTrue(redacted.contains("Línea \u200b152\u200b hacia [DESTINATION]"))
    }

    @Test
    fun `emails and phone numbers are masked`() {
        val input = "Contacto: soporte@ejemplo.com o llamar al +54 11 4321-8765."
        val redacted = NotificationRedactor.redact(input)
        assertEquals("Contacto: [EMAIL] o llamar al [PHONE].", redacted)
    }
}
