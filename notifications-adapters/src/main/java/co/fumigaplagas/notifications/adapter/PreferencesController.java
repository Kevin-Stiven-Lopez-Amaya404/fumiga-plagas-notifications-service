package co.fumigaplagas.notifications.adapter;

import co.fumigaplagas.notifications.application.Notify;
import co.fumigaplagas.platform.security.AuthUser;
import co.fumigaplagas.platform.web.ErrorEnvelope;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * HU-CLI-007: la empresa cliente elige que correos recibe. Una fila por empresa; sin fila, todo encendido.
 * El portal del cliente la lee y la cambia; Notify la consulta antes de enviar.
 */
@RestController
@RequestMapping("/api/v1/notifications/preferences")
public class PreferencesController implements Notify.CustomerPreferences {
    public record Preferences(boolean enRouteEmail, boolean certificateExpiringEmail, boolean monthlySummaryEmail) {}

    private static final Preferences DEFAULT = new Preferences(true, true, true);
    private final JdbcTemplate jdbc;

    public PreferencesController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping
    public ResponseEntity<?> get(@AuthenticationPrincipal AuthUser me) {
        if (me.customerId() == null) return forbidden();
        return ResponseEntity.ok(of(me.customerId()));
    }

    @PutMapping
    public ResponseEntity<?> put(@AuthenticationPrincipal AuthUser me, @RequestBody Preferences p) {
        if (me.customerId() == null) return forbidden();
        jdbc.update("""
                INSERT INTO notifications.customer_preference (customer_id, en_route_email, certificate_expiring_email, monthly_summary_email, updated_by)
                VALUES (?, ?, ?, ?, ?)
                ON CONFLICT (customer_id) DO UPDATE SET en_route_email = EXCLUDED.en_route_email,
                  certificate_expiring_email = EXCLUDED.certificate_expiring_email,
                  monthly_summary_email = EXCLUDED.monthly_summary_email, updated_by = EXCLUDED.updated_by, updated_at = now()""",
                me.customerId(), p.enRouteEmail(), p.certificateExpiringEmail(), p.monthlySummaryEmail(), me.userId());
        return ResponseEntity.ok(p);
    }

    @Override
    public boolean allows(UUID customerId, String eventType) {
        Preferences p = of(customerId);
        return switch (eventType) {
            case "operations.order.en-route" -> p.enRouteEmail();
            case "documents.certificate.expiring" -> p.certificateExpiringEmail();
            case "operations.customer.monthly-summary" -> p.monthlySummaryEmail();
            default -> true;
        };
    }

    private Preferences of(UUID customerId) {
        List<Preferences> rows = jdbc.query(
                "SELECT en_route_email, certificate_expiring_email, monthly_summary_email FROM notifications.customer_preference WHERE customer_id = ?",
                (rs, n) -> new Preferences(rs.getBoolean(1), rs.getBoolean(2), rs.getBoolean(3)), customerId);
        return rows.isEmpty() ? DEFAULT : rows.get(0);
    }

    // Solo el portal del cliente (el JWT trae customerId solo para el rol CUSTOMER, RN-IAM-02)
    private static ResponseEntity<ErrorEnvelope> forbidden() {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(ErrorEnvelope.of("FORBIDDEN", "Solo el cliente configura sus avisos"));
    }
}
