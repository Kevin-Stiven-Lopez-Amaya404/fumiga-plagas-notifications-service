package co.fumigaplagas.notifications.application;

import co.fumigaplagas.notifications.domain.EmailTemplates;
import co.fumigaplagas.notifications.domain.EmailTemplates.Email;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Convierte cada evento en un correo y lo envia (ADR-007). Idempotente por id de evento. Si el envio falla, lanza la
 * excepcion: el listener reintenta y al final el mensaje queda en la cola .dlq (no se pierde) y la falla en la bitacora.
 */
public class Notify {
    /** Puertos de salida. */
    public interface Mailer { void send(Email email); }

    public interface ProcessedEvents { boolean markProcessed(UUID eventId); }

    public interface EmailLog { void record(UUID eventId, String type, String to, String subject, String status, String error); }

    /** Correos de los contactos del cliente (para eventos que solo traen customerId). */
    public interface CustomerContacts { List<String> emailsOf(UUID customerId); }

    /** HU-CLI-007: si la empresa cliente apago ese aviso, no se le envia. */
    public interface CustomerPreferences { boolean allows(UUID customerId, String eventType); }

    private final Mailer mailer;
    private final ProcessedEvents processed;
    private final EmailLog log;
    private final CustomerContacts contacts;
    private final CustomerPreferences preferences;

    public Notify(Mailer mailer, ProcessedEvents processed, EmailLog log, CustomerContacts contacts, CustomerPreferences preferences) {
        this.mailer = mailer;
        this.processed = processed;
        this.log = log;
        this.contacts = contacts;
        this.preferences = preferences;
    }

    public void handle(UUID eventId, String type, Map<String, Object> data) {
        if (!processed.markProcessed(eventId)) return;
        UUID customer = data.get("customerId") instanceof String c ? UUID.fromString(c) : null;
        if (customer != null && !preferences.allows(customer, type)) return;
        List<String> recipients = customer != null ? contacts.emailsOf(customer) : List.of();
        Optional<Email> email = EmailTemplates.render(type, data, recipients);
        if (email.isEmpty()) return;
        Email e = email.get();
        String to = String.join(", ", e.to());
        try {
            mailer.send(e);
            log.record(eventId, type, to, e.subject(), "sent", null);
        } catch (RuntimeException ex) {
            log.record(eventId, type, to, e.subject(), "failed", String.valueOf(ex.getMessage()));
            throw ex;
        }
    }
}
