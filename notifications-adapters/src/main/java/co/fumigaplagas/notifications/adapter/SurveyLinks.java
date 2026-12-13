package co.fumigaplagas.notifications.adapter;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.Arrays;
import java.util.Base64;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Enlace firmado de la encuesta (cliente 2026-12-12). DEBE coincidir con SurveyLink de operations-service, que lo verifica:
 * "ordenId." + base64url(primeros 16 bytes de HMAC-SHA256(secreto, "survey:" + ordenId)).
 */
final class SurveyLinks {
    private SurveyLinks() {}

    static String url(String webUrl, String secret, String orderId) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] h = mac.doFinal(("survey:" + orderId).getBytes(StandardCharsets.UTF_8));
            return webUrl.replaceAll("/+$", "") + "/encuesta/" + orderId + "." + Base64.getUrlEncoder().withoutPadding().encodeToString(Arrays.copyOf(h, 16));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
