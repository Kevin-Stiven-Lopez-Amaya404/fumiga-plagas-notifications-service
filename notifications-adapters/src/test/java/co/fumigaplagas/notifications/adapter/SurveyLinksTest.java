package co.fumigaplagas.notifications.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class SurveyLinksTest {
    /** Mismo vector que operations-service (SurveyLink): si cambia uno, el enlace del correo deja de abrir. */
    @Test
    void elEnlaceCoincideConElQueVerificaOperations() {
        assertEquals("https://fp.co/encuesta/00000000-0000-0000-0000-000000000001." + EXPECTED,
                SurveyLinks.url("https://fp.co/", "secreto-de-prueba-de-32-caracteres!!", "00000000-0000-0000-0000-000000000001"));
    }

    static final String EXPECTED = "aKBfwwnKI79EzpIM9QO88w";
}
