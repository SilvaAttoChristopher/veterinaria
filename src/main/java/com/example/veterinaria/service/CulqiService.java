package com.example.veterinaria.service;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Envoltorio del API de Culqi (v2). Toda llamada externa pasa por acá para
 * centralizar la llave y los parámetros, y para que PagoService se pueda probar
 * con un mock (sin red).
 *
 * El flujo de Yape con QR usa el medio "Billeteras moviles" de Culqi: se crea
 * una orden de pago y el checkout embebido muestra el codigo QR que el cliente
 * escanea con su app de Yape. La confirmacion definitiva llega por el webhook
 * <code>order.status.changed</code>.
 */
@Service
public class CulqiService {

    /** Moneda de Culqi: ISO 4217 en mayusculas ("PEN"). */
    public static final String MONEDA = "PEN";

    /** Limite inferior de las billeteras moviles (en soles). */
    public static final BigDecimal MINIMO_BILLETERA = new BigDecimal("6");

    /** Limite superior de las billeteras moviles (en soles). */
    public static final BigDecimal MAXIMO_BILLETERA = new BigDecimal("500");

    /** Estados de una orden de Culqi que interesan al negocio. */
    public static final String ESTADO_PAGADA = "paid";
    public static final String ESTADO_EXPIRADA = "expired";

    private static final String API_BASE = "https://api.culqi.com/v2";

    @Value("${culqi.api-key:}")
    private String apiKey;

    @Value("${culqi.public-key:}")
    private String publicKey;

    @Value("${culqi.webhook-secret:}")
    private String webhookSecret;

    @Value("${culqi.rsa-id:}")
    private String rsaId;

    @Value("${culqi.rsa-public-key:}")
    private String rsaPublicKey;

    private final ObjectMapper mapper = new ObjectMapper();

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15))
            .build();

    /** true si hay llave privada configurada (sin llave no se puede cobrar). */
    public boolean configurado() {
        return apiKey != null && !apiKey.isBlank();
    }

    /** true si hay secreto para verificar la firma de los webhooks. */
    public boolean webhookConfigurado() {
        return webhookSecret != null && !webhookSecret.isBlank();
    }

    /** Llave publica para el checkout embebido (nunca es secreta). */
    public String publicKey() {
        return publicKey == null ? "" : publicKey;
    }

    /** Id de la llave RSA del panel (opcional, para cifrar el payload). */
    public String rsaId() {
        return rsaId == null ? "" : rsaId;
    }

    /** Llave publica RSA del panel (opcional, para cifrar el payload). */
    public String rsaPublicKey() {
        return rsaPublicKey == null ? "" : rsaPublicKey;
    }

    /**
     * Crea una orden de pago en Culqi por el monto indicado (en soles) y
     * devuelve su id (ord_...) y estado.
     *
     * @param vigencia tiempo maximo de pago de la orden; si es null Culqi
     *                 aplica su valor por defecto (24 horas).
     */
    public OrdenInfo crearOrden(BigDecimal monto, String descripcion, String orderNumber,
            String correo, String nombres, String apellidos, Duration vigencia) {

        Map<String, Object> cuerpo = new LinkedHashMap<>();
        cuerpo.put("amount", StripeService.montoCents(monto));
        cuerpo.put("currency_code", MONEDA);
        cuerpo.put("description", recortar(descripcion, 80));
        cuerpo.put("order_number", recortar(orderNumber, 48));
        if (vigencia != null) {
            cuerpo.put("expiration_date", Instant.now().plus(vigencia).getEpochSecond());
        }

        Map<String, Object> cliente = new LinkedHashMap<>();
        if (correo != null && !correo.isBlank()) {
            cliente.put("email", correo);
        }
        if (nombres != null && !nombres.isBlank()) {
            cliente.put("first_name", nombres);
        }
        if (apellidos != null && !apellidos.isBlank()) {
            cliente.put("last_name", apellidos);
        }
        if (!cliente.isEmpty()) {
            cuerpo.put("client_details", cliente);
        }

        JsonNode respuesta = enviar("POST", "/orders", cuerpo);
        return new OrdenInfo(respuesta.path("id").asText(), respuesta.path("state").asText());
    }

    /** Consulta una orden de Culqi y devuelve su id y estado ("paid", "pending", "expired"). */
    public OrdenInfo consultarOrden(String orderId) {
        JsonNode respuesta = enviar("GET", "/orders/" + orderId, null);
        return new OrdenInfo(respuesta.path("id").asText(), respuesta.path("state").asText());
    }

    /**
     * Elimina una orden que ya no se va a usar (mejor esfuerzo, sin excepciones):
     * nadie podra pagarla despues de cancelar la reserva.
     */
    public void eliminarOrden(String orderId) {
        if (!configurado() || orderId == null || orderId.isBlank()) {
            return;
        }
        try {
            enviar("DELETE", "/orders/" + orderId, null);
        } catch (CulqiException e) {
            // La orden ya expiro o no existe: no hay nada que cerrar.
        }
    }

    /**
     * Verifica la firma del webhook (<code>x-culqi-signature</code>) con un
     * HMAC-SHA256 del payload usando la llave privada.
     */
    public boolean firmaValida(String payload, String firma) {
        if (!webhookConfigurado() || payload == null || firma == null || firma.isBlank()) {
            return false;
        }

        String recibida = firma.trim().toLowerCase();
        if (recibida.startsWith("sha256=")) {
            recibida = recibida.substring("sha256=".length());
        }

        byte[] esperada = hmacSha256(webhookSecret, payload).getBytes(StandardCharsets.UTF_8);
        byte[] recibidaBytes = recibida.getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(esperada, recibidaBytes);
    }

    private JsonNode enviar(String metodo, String path, Map<String, Object> cuerpo) {
        if (!configurado()) {
            throw new CulqiException("La pasarela de pago no esta configurada");
        }

        HttpRequest.Builder peticion = HttpRequest.newBuilder()
                .uri(URI.create(API_BASE + path))
                .timeout(Duration.ofSeconds(20))
                .header("Authorization", "Bearer " + apiKey)
                .header("Content-Type", "application/json")
                .header("Accept", "application/json");

        if ("POST".equals(metodo)) {
            peticion.POST(HttpRequest.BodyPublishers.ofString(
                    mapper.writeValueAsString(cuerpo), StandardCharsets.UTF_8));
        } else if ("DELETE".equals(metodo)) {
            peticion.DELETE();
        } else {
            peticion.GET();
        }

        try {
            HttpResponse<String> respuesta = httpClient.send(
                    peticion.build(), HttpResponse.BodyHandlers.ofString());

            JsonNode json = (respuesta.body() == null || respuesta.body().isBlank())
                    ? null
                    : mapper.readTree(respuesta.body());

            if (respuesta.statusCode() < 200 || respuesta.statusCode() >= 300) {
                throw new CulqiException(mensajeDeError(json, respuesta.statusCode()));
            }
            if (json == null) {
                throw new CulqiException("Culqi no devolvio informacion");
            }
            return json;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new CulqiException("La consulta a Culqi fue interrumpida", e);
        } catch (IOException | IllegalArgumentException e) {
            throw new CulqiException("No se pudo conectar con Culqi", e);
        }
    }

    /** Culqi devuelve errores del tipo {"message": ..., "user_message": ...}. */
    private static String mensajeDeError(JsonNode json, int status) {
        if (json != null) {
            String usuario = json.path("user_message").asText("");
            if (!usuario.isBlank()) {
                return usuario;
            }
            String interno = json.path("message").asText("");
            if (!interno.isBlank()) {
                return interno;
            }
        }
        return "Culqi rechazo la operacion (" + status + ")";
    }

    private static String hmacSha256(String secreto, String datos) {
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
        } catch (GeneralSecurityException e) {
            throw new CulqiException("No se pudo verificar la firma del webhook", e);
        }
    }

    private static String recortar(String texto, int maximo) {
        if (texto == null) {
            return "";
        }
        return texto.length() <= maximo ? texto : texto.substring(0, maximo);
    }

    /** id y estado de una orden de Culqi. */
    public record OrdenInfo(String id, String estado) {
    }

    /** Error del API de Culqi (red caida, llave invalida, orden inexistente...). */
    public static class CulqiException extends RuntimeException {
        public CulqiException(String mensaje) {
            super(mensaje);
        }

        public CulqiException(String mensaje, Throwable causa) {
            super(mensaje, causa);
        }
    }
}
