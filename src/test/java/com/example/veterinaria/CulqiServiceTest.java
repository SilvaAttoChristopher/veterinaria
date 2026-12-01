
package com.example.veterinaria;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

import org.junit.jupiter.api.Test;

import com.example.veterinaria.service.CulqiService;

/**
 * Verificación de la autenticación de los webhooks de Culqi.
 *
 * Culqi no firma los eventos (no hay HMAC): el panel permite activar
 * "Autenticación" al crear el webhook y envía las credenciales como Basic Auth
 * en la cabecera Authorization.
 */
class CulqiServiceTest {

    private static final String USUARIO = "vetweb";
    private static final String CLAVE = "clave_secreta_123";

    @Test
    void autorizacionValidaAceptaElBasicAuthCorrecto() {
        CulqiService servicio = conCredenciales(USUARIO, CLAVE);

        assertTrue(servicio.autorizacionValida(basic(USUARIO, CLAVE)));
    }

    @Test
    void autorizacionValidaAceptaElValorSinElPrefijoBasic() {
        CulqiService servicio = conCredenciales(USUARIO, CLAVE);
        String sinPrefijo = Base64.getEncoder()
                .encodeToString((USUARIO + ":" + CLAVE).getBytes(StandardCharsets.UTF_8));

        assertTrue(servicio.autorizacionValida(sinPrefijo));
    }

    @Test
    void autorizacionValidaRechazaOtrasCredenciales() {
        CulqiService servicio = conCredenciales(USUARIO, CLAVE);

        assertFalse(servicio.autorizacionValida(basic(USUARIO, "otra_clave")));
        assertFalse(servicio.autorizacionValida(basic("otro_usuario", CLAVE)));
        assertFalse(servicio.autorizacionValida(basic("admin", "admin")));
    }

    @Test
    void autorizacionValidaRechazaSinCabecera() {
        CulqiService servicio = conCredenciales(USUARIO, CLAVE);

        assertFalse(servicio.autorizacionValida(null));
        assertFalse(servicio.autorizacionValida(""));
        assertFalse(servicio.autorizacionValida("   "));
    }

    @Test
    void sinAutenticacionConfiguradaSeAceptaCualquierLlamada() {
        /* webhook-user / webhook-password vacíos: el endpoint sigue operativo
           porque el pago sólo se confirma reconsultando la orden en Culqi. */
        CulqiService servicio = new CulqiService();

        assertTrue(servicio.autorizacionValida(null));
        assertTrue(servicio.autorizacionValida(basic("cualquiera", "cualquiera")));
    }

    @Test
    void formatearTelefonoNormalizaAlFormatoQueExigeCulqi() {
        /* Culqi acepta phone_number de 6 a 14 caracteres con prefijo +. */
        assertEquals("+51987654321", CulqiService.formatearTelefono("987654321"));
        assertEquals("+51987654321", CulqiService.formatearTelefono("0987654321"));
        assertEquals("+51987654321", CulqiService.formatearTelefono("+51 987 654 321"));
        assertEquals("+51987654321", CulqiService.formatearTelefono("0051987654321"));
        assertEquals("+51912345678", CulqiService.formatearTelefono("912 345 678"));
    }

    @Test
    void formatearTelefonoDescartaValoresInutiles() {
        assertNull(CulqiService.formatearTelefono(null));
        assertNull(CulqiService.formatearTelefono(""));
        assertNull(CulqiService.formatearTelefono("   "));
        assertNull(CulqiService.formatearTelefono("12"));      /* muy corto */
        assertNull(CulqiService.formatearTelefono("9".repeat(20))); /* muy largo */
    }

    // ------------------------------------------------------------ helpers

    private static CulqiService conCredenciales(String usuario, String clave) {
        CulqiService servicio = new CulqiService();
        try {
            Field usuarioCampo = CulqiService.class.getDeclaredField("webhookUser");
            usuarioCampo.setAccessible(true);
            usuarioCampo.set(servicio, usuario);

            Field claveCampo = CulqiService.class.getDeclaredField("webhookPassword");
            claveCampo.setAccessible(true);
            claveCampo.set(servicio, clave);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("No se pudieron inyectar las credenciales del webhook", e);
        }
        return servicio;
    }

    private static String basic(String usuario, String clave) {
        return "Basic " + Base64.getEncoder()
                .encodeToString((usuario + ":" + clave).getBytes(StandardCharsets.UTF_8));
    }
}
