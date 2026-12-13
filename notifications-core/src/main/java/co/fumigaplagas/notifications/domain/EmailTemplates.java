package co.fumigaplagas.notifications.domain;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Plantillas de los correos (en español, HTML sencillo con version de solo texto). Cada evento conocido produce un correo;
 * un evento sin plantilla se ignora. Todo dato que viene del evento se escapa antes de ponerlo en el HTML.
 */
public final class EmailTemplates {
    private static final String BRAND = "#003060";

    private EmailTemplates() {}

    public record Email(List<String> to, String subject, String html, String text) {}

    public static Optional<Email> render(String type, Map<String, Object> d, List<String> recipients) {
        return switch (type) {
            case "iam.user.invited" -> Optional.of(button(List.of(s(d, "email")),
                    "Tu acceso a Fumiplagas Institucionales",
                    "Hola, " + s(d, "fullName") + ".",
                    "Fumiplagas Institucionales te dio acceso como " + role(s(d, "role")) + ". Para empezar, crea tu clave con este enlace (vence en "
                            + s(d, "expiresInHours") + " horas).",
                    "Crear mi clave", s(d, "link"),
                    "Si no esperabas este correo, ignóralo."));
            case "iam.password.reset-requested" -> Optional.of(button(List.of(s(d, "email")),
                    "Restablece tu clave de Fumiplagas Institucionales",
                    "Hola, " + s(d, "fullName") + ".",
                    "Recibimos una solicitud para cambiar tu clave. Usa este enlace (vence en " + s(d, "expiresInMinutes") + " minutos).",
                    "Cambiar mi clave", s(d, "link"),
                    "Si no lo pediste tú, ignora este correo: tu clave sigue igual."));
            case "documents.certificate.expiring" -> recipients.isEmpty() ? Optional.empty() : Optional.of(button(recipients,
                    "Su certificado " + s(d, "number") + " vence en " + s(d, "daysLeft") + " días",
                    "Estimado cliente:",
                    "El certificado de control de plagas " + s(d, "number") + " de la sede " + s(d, "siteName") + " vence el "
                            + s(d, "validUntil") + ". Para mantenerlo vigente en sus auditorías, programe su próximo servicio.",
                    "Ver el certificado", s(d, "verificationUrl"),
                    "Fumiplagas Institucionales · RN-DOC-07"));
            case "operations.order.en-route" -> recipients.isEmpty() ? Optional.empty() : Optional.of(note(recipients,
                    "El técnico va en camino a " + s(d, "siteName"),
                    "Estimado cliente:",
                    "Nuestro técnico salió hacia la sede " + s(d, "siteName") + " para el servicio " + s(d, "code") + " ("
                            + s(d, "serviceType") + "). Puede ver por dónde va en la app de Fumiplagas, en Servicios › Seguimiento en vivo.",
                    "Por su privacidad y la del técnico, la ubicación solo se comparte durante la visita."));
            case "operations.customer.monthly-summary" -> recipients.isEmpty() ? Optional.empty() : Optional.of(note(recipients,
                    "Resumen de " + month(s(d, "period")) + " · " + s(d, "customerName"),
                    "Estimado cliente:",
                    "En " + month(s(d, "period")) + " programamos " + s(d, "servicesScheduled") + " servicio(s) en sus sedes y completamos "
                            + s(d, "servicesFinalized") + ". En las inspecciones se registraron " + s(d, "insects") + " insectos capturados y "
                            + s(d, "rodents") + " roedor(es). Se abrieron " + s(d, "alertsOpened") + " alerta(s) y hoy quedan "
                            + s(d, "alertsOpen") + " abierta(s). El detalle por sede y especie está en la app de Fumiplagas, en Indicadores.",
                    "Puede dejar de recibir este resumen en la app: Perfil › Avisos por correo."));
            // Cliente 2026-12-12: encuesta al terminar el servicio (tambien sale por WhatsApp desde la app del tecnico)
            case "operations.order.finalized" -> recipients.isEmpty() ? Optional.empty() : Optional.of(button(recipients,
                    "¿Cómo le fue con el servicio " + s(d, "code") + "?",
                    "Estimado cliente:",
                    "Terminamos el servicio " + s(d, "code") + ". Su opinión nos ayuda a mejorar: califíquelo de 1 a 5 estrellas, toma menos de un minuto.",
                    "Calificar el servicio", s(d, "surveyUrl"),
                    "Puede calificar una sola vez, desde este enlace o desde la app de Fumiplagas."));
            default -> Optional.empty();
        };
    }

    private static Email button(List<String> to, String subject, String hello, String body, String cta, String url, String foot) {
        String html = """
                <div style="font-family:Arial,Helvetica,sans-serif;max-width:560px;margin:auto;color:#141d23">
                  <div style="background:%s;color:#fff;padding:16px 20px;font-weight:bold;font-size:18px">Fumiplagas Institucionales</div>
                  <div style="padding:20px;border:1px solid #c4d1dc;border-top:0">
                    <p>%s</p><p>%s</p>
                    <p style="margin:24px 0"><a href="%s" style="background:%s;color:#fff;padding:12px 20px;border-radius:6px;text-decoration:none;font-weight:bold">%s</a></p>
                    <p style="font-size:12px;color:#3d4a5c">Si el botón no funciona, copie este enlace:<br>%s</p>
                    <p style="font-size:12px;color:#3d4a5c">%s</p>
                  </div>
                </div>""".formatted(BRAND, esc(hello), esc(body), esc(url), BRAND, esc(cta), esc(url), esc(foot));
        String text = hello + "\n\n" + body + "\n\n" + cta + ": " + url + "\n\n" + foot;
        return new Email(to, subject, html, text);
    }

    /** Aviso sin boton (no hay enlace que abrir: el seguimiento se ve en la app). */
    private static Email note(List<String> to, String subject, String hello, String body, String foot) {
        String html = """
                <div style="font-family:Arial,Helvetica,sans-serif;max-width:560px;margin:auto;color:#141d23">
                  <div style="background:%s;color:#fff;padding:16px 20px;font-weight:bold;font-size:18px">Fumiplagas Institucionales</div>
                  <div style="padding:20px;border:1px solid #c4d1dc;border-top:0">
                    <p>%s</p><p>%s</p>
                    <p style="font-size:12px;color:#3d4a5c">%s</p>
                  </div>
                </div>""".formatted(BRAND, esc(hello), esc(body), esc(foot));
        return new Email(to, subject, html, hello + "\n\n" + body + "\n\n" + foot);
    }

    private static final String[] MONTHS = {"enero", "febrero", "marzo", "abril", "mayo", "junio", "julio", "agosto",
            "septiembre", "octubre", "noviembre", "diciembre"};

    /** "2026-11" -> "noviembre de 2026". */
    static String month(String period) {
        try {
            java.time.YearMonth m = java.time.YearMonth.parse(period);
            return MONTHS[m.getMonthValue() - 1] + " de " + m.getYear();
        } catch (RuntimeException e) {
            return period;
        }
    }

    private static String role(String role) {
        return switch (role) {
            case "ADMIN" -> "administrador (portal web)";
            case "TECHNICIAN" -> "técnico (app móvil)";
            case "CUSTOMER" -> "cliente (app móvil)";
            default -> "usuario";
        };
    }

    private static String s(Map<String, Object> d, String key) {
        Object v = d.get(key);
        return v == null ? "" : String.valueOf(v);
    }

    static String esc(String v) {
        return v.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&#39;");
    }
}
