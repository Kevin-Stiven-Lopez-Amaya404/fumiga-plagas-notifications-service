package co.fumigaplagas.notifications.adapter;

import co.fumigaplagas.notifications.application.Notify;
import co.fumigaplagas.notifications.domain.EmailTemplates.Email;
import co.fumigaplagas.platform.events.EventEnvelope;
import co.fumigaplagas.platform.security.ServiceTokens;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

/** Wiring y adaptadores de notifications (ADR-007): SMTP, bitacora en BD, contactos del cliente y listener de eventos. */
@Configuration
public class NotificationsAdapters {
    public static final String QUEUE = "notifications.events";
    public static final String DLQ = QUEUE + ".dlq";
    /** Eventos que producen correo. Agregar aqui y en EmailTemplates. */
    static final List<String> EVENTS = List.of("iam.user.invited", "iam.password.reset-requested", "documents.certificate.expiring",
            "operations.order.en-route", "operations.customer.monthly-summary", "operations.order.finalized");
    private static final Logger log = LoggerFactory.getLogger(NotificationsAdapters.class);

    @Bean
    Notify notify(JavaMailSender smtp, JdbcTemplate jdbc, PreferencesController preferences, RestClient.Builder http, ObjectMapper json,
                  @Value("${fumiga.mail.from}") String from, @Value("${fumiga.jwt.secret}") String secret,
                  @Value("${fumiga.customers.url}") String customersUrl) {
        Notify.Mailer mailer = (Email e) -> {
            try {
                MimeMessage m = smtp.createMimeMessage();
                MimeMessageHelper h = new MimeMessageHelper(m, true, "UTF-8");
                h.setFrom(from);
                h.setTo(e.to().toArray(new String[0]));
                h.setSubject(e.subject());
                h.setText(e.text(), e.html());
                smtp.send(m);
            } catch (MessagingException ex) {
                throw new IllegalStateException("No se pudo armar el correo: " + ex.getMessage(), ex);
            }
        };
        Notify.ProcessedEvents processed = id ->
                jdbc.update("INSERT INTO notifications.processed_event (event_id) VALUES (?) ON CONFLICT DO NOTHING", id) == 1;
        Notify.EmailLog emailLog = (eventId, type, to, subject, status, error) ->
                jdbc.update("INSERT INTO notifications.email_log (id, event_id, event_type, to_address, subject, status, error) VALUES (?, ?, ?, ?, ?, ?, ?)",
                        UUID.randomUUID(), eventId, type, to.length() > 254 ? to.substring(0, 254) : to, subject, status,
                        error == null ? null : error.substring(0, Math.min(500, error.length())));
        ServiceTokens tokens = new ServiceTokens(secret, "notifications-service");
        RestClient customers = http.baseUrl(customersUrl)
                .requestInterceptor((req, body, exec) -> { req.getHeaders().set(HttpHeaders.AUTHORIZATION, tokens.bearer()); return exec.execute(req, body); })
                .build();
        Notify.CustomerContacts contacts = customerId -> {
            try {
                JsonNode d = customers.get().uri("/api/v1/customers/{id}", customerId).retrieve().body(JsonNode.class);
                List<String> emails = new ArrayList<>();
                if (d != null) d.path("contacts").forEach(c -> { if (c.hasNonNull("email")) emails.add(c.get("email").asText()); });
                return emails;
            } catch (HttpClientErrorException.NotFound e) {
                return List.of();
            }
        };
        return new Notify(mailer, processed, emailLog, contacts, preferences);
    }

    /** Una cola para todos los eventos con correo, con su cola de mensajes muertos (reintentos agotados). */
    @Bean
    Declarables notificationsQueues() {
        Queue queue = QueueBuilder.durable(QUEUE).deadLetterExchange("").deadLetterRoutingKey(DLQ).build();
        TopicExchange exchange = new TopicExchange(EventEnvelope.EXCHANGE, true, false);
        List<org.springframework.amqp.core.Declarable> all = new ArrayList<>(List.of(queue, QueueBuilder.durable(DLQ).build(), exchange));
        for (String type : EVENTS) all.add(BindingBuilder.bind(queue).to(exchange).with(type));
        return new Declarables(all);
    }

    @Bean
    Listener notificationsListener(Notify notify, ObjectMapper json, @Value("${fumiga.jwt.secret}") String secret,
                                   @Value("${fumiga.public-web-url:http://localhost:5173}") String webUrl) {
        return new Listener(notify, json, secret, webUrl);
    }

    public static class Listener {
        private final Notify notify;
        private final ObjectMapper json;
        private final String secret;
        private final String webUrl;

        Listener(Notify notify, ObjectMapper json, String secret, String webUrl) {
            this.notify = notify;
            this.json = json;
            this.secret = secret;
            this.webUrl = webUrl;
        }

        @RabbitListener(queues = QUEUE)
        public void on(Message message) throws IOException {
            EventEnvelope e = json.readValue(message.getBody(), EventEnvelope.class);
            Map<String, Object> data = e.data();
            if ("operations.order.finalized".equals(e.type())) { // la encuesta lleva su enlace firmado
                data = new HashMap<>(data);
                data.put("surveyUrl", SurveyLinks.url(webUrl, secret, String.valueOf(data.get("orderId"))));
            }
            notify.handle(e.id(), e.type(), data);
            log.info("Evento {} atendido ({})", e.type(), e.id());
        }
    }
}
