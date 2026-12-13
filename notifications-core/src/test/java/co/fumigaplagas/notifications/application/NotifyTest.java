package co.fumigaplagas.notifications.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import co.fumigaplagas.notifications.domain.EmailTemplates.Email;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class NotifyTest {
    final List<Email> sent = new ArrayList<>();
    final List<String> log = new ArrayList<>();
    final Set<UUID> seen = new HashSet<>();
    boolean smtpDown = false;
    final Set<String> off = new HashSet<>();
    final Notify notify = new Notify(e -> { if (smtpDown) throw new IllegalStateException("SMTP caido"); sent.add(e); }, seen::add,
            (id, type, to, subject, status, error) -> log.add(status + ":" + to), c -> List.of("compras@ee.co", "carlos@ee.co"),
            (c, type) -> !off.contains(type));

    @Test
    void laInvitacionLlegaUnaSolaVezConSuEnlace() {
        UUID event = UUID.randomUUID();
        Map<String, Object> data = Map.of("email", "ana@ee.co", "fullName", "Ana <Ruiz>", "role", "CUSTOMER",
                "link", "https://app.fp.co/activar/abc", "expiresInHours", 72);
        notify.handle(event, "iam.user.invited", data);
        notify.handle(event, "iam.user.invited", data); // reentrega del broker

        assertEquals(1, sent.size());
        Email e = sent.get(0);
        assertEquals(List.of("ana@ee.co"), e.to());
        assertTrue(e.html().contains("https://app.fp.co/activar/abc"));
        assertTrue(e.html().contains("Ana &lt;Ruiz&gt;")); // escapado
        assertFalse(e.html().contains("<Ruiz>"));
        assertTrue(e.text().contains("cliente (app móvil)"));
        assertEquals(List.of("sent:ana@ee.co"), log);
    }

    @Test
    void elAvisoDeVencimientoVaALosContactosDelCliente() {
        notify.handle(UUID.randomUUID(), "documents.certificate.expiring", Map.of("customerId", UUID.randomUUID().toString(),
                "number", "CERT-2026-0007", "daysLeft", 30, "siteName", "Sede Norte", "validUntil", "2027-05-28",
                "verificationUrl", "https://app.fp.co/verificar/X"));
        assertEquals(List.of("compras@ee.co", "carlos@ee.co"), sent.get(0).to());
        assertEquals("Su certificado CERT-2026-0007 vence en 30 días", sent.get(0).subject());
    }

    @Test
    void elResumenMensualVaALosContactosConElMesEnEspanol() {
        notify.handle(UUID.randomUUID(), "operations.customer.monthly-summary", Map.of("customerId", UUID.randomUUID().toString(),
                "customerName", "Empresa Ejemplo S.A.", "period", "2026-11", "servicesScheduled", 2, "servicesFinalized", 2,
                "insects", 37, "rodents", 1, "alertsOpened", 1, "alertsOpen", 0));
        assertEquals(List.of("compras@ee.co", "carlos@ee.co"), sent.get(0).to());
        assertEquals("Resumen de noviembre de 2026 · Empresa Ejemplo S.A.", sent.get(0).subject());
        assertTrue(sent.get(0).text().contains("37 insectos capturados"));
        assertTrue(sent.get(0).text().contains("Avisos por correo"));
    }

    @Test
    void siElClienteApagoElAvisoNoSeEnvia() {
        off.add("operations.order.en-route");
        UUID event = UUID.randomUUID();
        notify.handle(event, "operations.order.en-route", Map.of("customerId", UUID.randomUUID().toString(),
                "code", "OS-2026-128", "siteName", "Planta Neiva", "serviceType", "Control de roedores"));
        assertTrue(sent.isEmpty());
        assertTrue(seen.contains(event)); // queda atendido: no se reintenta
        // los demas avisos siguen llegando
        notify.handle(UUID.randomUUID(), "documents.certificate.expiring", Map.of("customerId", UUID.randomUUID().toString(),
                "number", "CERT-2026-0007", "daysLeft", 30, "siteName", "Sede Norte", "validUntil", "2027-05-28",
                "verificationUrl", "https://app.fp.co/verificar/X"));
        assertEquals(1, sent.size());
    }

    @Test
    void elTecnicoEnCaminoSeAvisaALosContactosDelCliente() {
        notify.handle(UUID.randomUUID(), "operations.order.en-route", Map.of("customerId", UUID.randomUUID().toString(),
                "code", "OS-2026-128", "siteName", "Planta Neiva", "serviceType", "Control de roedores"));
        assertEquals(List.of("compras@ee.co", "carlos@ee.co"), sent.get(0).to());
        assertEquals("El técnico va en camino a Planta Neiva", sent.get(0).subject());
        assertTrue(sent.get(0).text().contains("Seguimiento en vivo"));
    }

    @Test
    void alFinalizarLlegaLaEncuestaConSuEnlace() {
        notify.handle(UUID.randomUUID(), "operations.order.finalized", Map.of("customerId", UUID.randomUUID().toString(),
                "orderId", "o1", "code", "OS-2026-128", "surveyUrl", "https://app.fp.co/encuesta/o1.firma"));
        assertEquals(List.of("compras@ee.co", "carlos@ee.co"), sent.get(0).to());
        assertEquals("¿Cómo le fue con el servicio OS-2026-128?", sent.get(0).subject());
        assertTrue(sent.get(0).html().contains("https://app.fp.co/encuesta/o1.firma"));
    }

    @Test
    void unEventoSinPlantillaSeIgnoraYUnaFallaQuedaEnLaBitacora() {
        notify.handle(UUID.randomUUID(), "operations.order.started", Map.of());
        assertTrue(sent.isEmpty());

        smtpDown = true;
        assertThrows(IllegalStateException.class, () -> notify.handle(UUID.randomUUID(), "iam.password.reset-requested",
                Map.of("email", "roberto@fp.co", "fullName", "Roberto", "link", "https://x/restablecer/t", "expiresInMinutes", 60)));
        assertEquals(List.of("failed:roberto@fp.co"), log);
    }
}
