# fumiga-plagas-notifications-service

Microservicio de **correo** de Fumiga Plagas ([ADR-007](https://github.com/Kevin-Stiven-Lopez-Amaya404/fumiga-plagas-docs/blob/main/05-architecture/decisions/ADR-007-correo-y-notifications.md)).
No expone API de negocio: escucha eventos de RabbitMQ (`fumiga.events` → cola `notifications.events`) y envía el correo por SMTP.

| Evento | Correo |
|---|---|
| `iam.user.invited` | Invitación con enlace para crear la clave (72 h) |
| `iam.password.reset-requested` | Enlace para restablecer la clave (1 h) |
| `documents.certificate.expiring` | Aviso de certificado por vencer a los contactos del cliente (RN-DOC-07) |

- Módulos: `notifications-core` (plantillas y caso de uso, sin Spring), `notifications-adapters` (SMTP, JDBC, RabbitMQ, customers), `notifications-app`.
- Esquema `notifications` en [fumiga-plagas-notifications-db](https://github.com/Kevin-Stiven-Lopez-Amaya404/fumiga-plagas-notifications-db).
- Puerto **8096**.

## Correr en local
```bash
# infra arriba (postgres, rabbitmq, mailpit) y migraciones aplicadas
set -a; . ../fumiga-plagas-infra/.env; set +a
mvn -q package -DskipTests && java -jar notifications-app/target/notifications-app-0.1.0.jar
```
Los correos se ven en **Mailpit: http://localhost:8025** (nada sale a internet).

## Producción con Gmail
`FUMIGA_SMTP_HOST=smtp.gmail.com`, `FUMIGA_SMTP_PORT=587`, `FUMIGA_SMTP_AUTH=true`, `FUMIGA_SMTP_STARTTLS=true`,
`FUMIGA_SMTP_USER=<cuenta>`, `FUMIGA_SMTP_PASSWORD=<contraseña de aplicación de Google>` (requiere verificación en 2 pasos; nunca la clave normal).
