
package com.example.veterinaria;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.Test;

import com.example.veterinaria.service.CulqiService;

/** Verificación de la firma de los webhooks de Culqi (x-culqi-signature). */
class CulqiServiceTest {

    private static final String SECRETO = "sk_test_1234567890";
    private static final String PAYLOAD =
            "{\"object\":\"event\",\"type\":\"order.status.changed\","
                    + "\"data\":\"{\\\"id\\\":\\\"ord_test_1\\\"}\"}";

    @Test
    void firmaValidaAceptaElHmacSha256DelPayload() {
        CulqiService servicio = conSecreto(SECRETO);

        assertTrue(servicio.firmaValida(PAYLOAD, hmac(SECRETO, PAYLOAD)));
    }

    @Test
    void firmaValidaAceptaElPrefijoSha256DelHeader() {
        CulqiService servicio = conSecreto(SECRETO);

        assertTrue(servicio.firmaValida(PAYLOAD, "sha256=" + hmac(SECRETO, PAYLOAD)));
    }

    @Test
    void firmaValidaRechazaUnaFirmaDeOtroSecreto() {
        CulqiService servicio = conSecreto(SECRETO);

        assertFalse(servicio.firmaValida(PAYLOAD, hmac("otro_secreto", PAYLOAD)));
    }

    @Test
    void firmaValidaRechazaUnPayloadModificado() {
        CulqiService servicio = conSecreto(SECRETO);
        String firma = hmac(SECRETO, PAYLOAD);

        assertFalse(servicio.firmaValida(PAYLOAD.replace("ord_test_1", "ord_test_2"), firma));
    }

    @Test
    void sinSecretoConfiguradoNingunaFirmaEsValida() {
        CulqiService servicio = new CulqiService(); /* webhook-secret vacío */

        assertFalse(servicio.firmaValida(PAYLOAD, hmac(SECRETO, PAYLOAD)));
        assertFalse(servicio.firmaValida(PAYLOAD, ""));
    }

    // ------------------------------------------------------------ helpers

    private static CulqiService conSecreto(String secreto) {
        CulqiService servicio = new CulqiService();
        try {
            Field campo = CulqiService.class.getDeclaredField("webhookSecret");
            campo.setAccessible(true);
            campo.set(servicio, secreto);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("No se pudo inyectar el secreto del webhook", e);
        }
        return servicio;
    }

    private static String hmac(String secreto, String datos) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secreto.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] digesto = mac.doFinal(datos.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(digesto.length * 2);
            for (byte b : digesto) {
                hex.append(Character.forDigit((b >> 4) & 0xF, 16));
                hex.append(Character.forDigit(b & 0xF, 16));
            }
            return hex.toString();
        } catch (Exception e) {
            throw new AssertionError("No se pudo calcular el HMAC", e);
        }
    }
}
