# Banco de Preguntas - Arquitectura

## Descripción
El proyecto conserva la aplicación Java Desktop de la primera iteración y agrega microservicios REST ejecutables independientemente o mediante Docker Compose:

- **Preguntas**: creación, validación, estados y persistencia en `questions.db`.
- **Revisión**: asignaciones y evaluaciones; conserva sus datos en `reviews.db` y consulta/actualiza preguntas mediante HTTP.
- **Notificaciones**: recibe eventos HTTP, guarda avisos en `notifications.db` y los muestra en la bandeja del escritorio. También imprime en consola una simulación del correo; no envía correo real.
- **Identidad**: conserva endpoints heredados; la autenticación y los roles del modo distribuido se validan con Keycloak.

La comunicación entre Preguntas y Revisión es HTTP REST. Los eventos se envían por HTTP al servicio de Notificaciones; es una implementación didáctica para ejecutar localmente, no un broker durable ni una garantía de entrega de producción. Las bases SQLite de los servicios se montan en volúmenes Docker nombrados.

## Ejecutar con Docker Compose

Requiere Docker Compose y Java 21 para ejecutar la interfaz Swing en el host. Copia `.env.example` a `.env`, cambia la contraseña local de Keycloak y luego inicia los servicios:

```powershell
Copy-Item .env.example .env
docker compose up --build
```

Compose importa el realm `banco-preguntas`, publica Keycloak en `http://localhost:8080` y los microservicios en los puertos `8081`–`8084`. Keycloak crea los roles, el cliente público de escritorio y el mapper numérico `user_id`. Crea usuarios en la consola de Keycloak (`admin` y la contraseña de `.env`), asigna uno de los roles del realm y un atributo `user_id` entero, único y positivo. Después inicia el cliente Swing en otra terminal:

Para que el selector de asignación consulte los revisores reales de Keycloak, crea también un cliente confidencial llamado `reviewer-directory`, habilita **Service accounts roles**, y asigna a su cuenta de servicio los roles `query-users` y `view-users` de `realm-management`. Copia el secreto del cliente a `KEYCLOAK_DIRECTORY_CLIENT_SECRET` en `.env`. Después de editar `.env` o el código, aplica los cambios con `docker compose up --build -d identity`.

```powershell
mvn '-Dspring-boot.run.arguments=--app.service=desktop' spring-boot:run
```

Los datos persisten en los volúmenes `questions_data`, `reviews_data`, `notifications_data`, `identity_data` y `keycloak_data`. `docker compose down` conserva los datos; `docker compose down -v` los elimina. El realm se importa solo cuando aún no existe en el volumen de Keycloak.

La configuración usa Keycloak `start-dev` y HTTP para desarrollo local: no expongas estos puertos a una red pública. El grant de contraseña está habilitado únicamente para simplificar el cliente Swing académico; para producción usa Authorization Code con PKCE, HTTPS y una configuración de Keycloak endurecida.

## Ejecutar la demo distribuida

Como alternativa a Compose, desde la carpeta del proyecto abre cuatro terminales PowerShell y ejecuta un comando en cada una. No cierres las terminales mientras uses la demo. También debes iniciar Keycloak y configurar el realm como se describe en **Configuración de Keycloak**:

```powershell
mvn '-Dspring-boot.run.arguments=--app.service=notifications --spring.profiles.active=distributed --server.port=8083' spring-boot:run
```

```powershell
mvn '-Dspring-boot.run.arguments=--app.service=questions --spring.profiles.active=distributed --server.port=8081' spring-boot:run
```

```powershell
mvn '-Dspring-boot.run.arguments=--app.service=reviews --spring.profiles.active=distributed --server.port=8082' spring-boot:run
```

```powershell
mvn '-Dspring-boot.run.arguments=--app.service=identity --spring.profiles.active=distributed --server.port=8084' spring-boot:run
```

Inicia primero Notificaciones y Preguntas, después Revisión e Identidad. La documentación OpenAPI está en:

- Preguntas: `http://localhost:8081/swagger-ui/index.html`
- Revisión: `http://localhost:8082/swagger-ui/index.html`
- Notificaciones: `http://localhost:8083/swagger-ui/index.html`
- Identidad: `http://localhost:8084/swagger-ui/index.html`

Con los cuatro servicios arriba, inicia la interfaz Swing reutilizada desde una quinta terminal:

```powershell
mvn '-Dspring-boot.run.arguments=--app.service=desktop' spring-boot:run
```

La interfaz Swing consume Identidad, Preguntas, Revisión y Notificaciones por HTTP a través de `persistencia.remote`; no inicializa ni accede a las bases SQLite de la aplicación monolítica. El login se valida contra Keycloak. El botón **Buscar preguntas...** abre una ventana independiente con filtros de texto, competencia, tema, subtema, dificultad y estado, con paginación y selección de resultados. La asignación administrativa consulta en tiempo real los usuarios activos con rol `REVISOR` en Keycloak y muestra sus correos; permite seleccionar hasta tres. Para habilitar la consulta, configura un cliente confidencial de servicio `reviewer-directory` con el flujo de credenciales de cliente y asígnale los roles `query-users` y `view-users` del cliente `realm-management`. Copia su secreto a `KEYCLOAK_DIRECTORY_CLIENT_SECRET` en `.env`; cada revisor debe tener correo, el rol `REVISOR` y el atributo numérico positivo `user_id`. En el panel principal, el botón **Notificaciones** abre la bandeja del usuario: las asignaciones aparecen al revisor correspondiente y el resultado de una evaluación aparece al autor. Los avisos se conservan en `notifications.db` y se pueden marcar como leídos. Un usuario con rol `REVISOR` también verá el botón “Mis preguntas asignadas” para abrir la vista de evaluación. Las URLs se pueden cambiar con propiedades `banco.services.questions.url`, `banco.services.identity.url`, `banco.services.reviews.url`, `banco.services.notifications.url` o con variables de entorno `BANCO_QUESTIONS_URL`, `BANCO_IDENTITY_URL`, `BANCO_REVIEWS_URL`, `BANCO_NOTIFICATIONS_URL`.

Las APIs REST validan los JWT firmados por Keycloak y exigen roles. En Preguntas, los autores son los únicos que pueden crear y editar sus preguntas; los revisores solo tienen acceso a búsqueda y a su bandeja de preguntas asignadas, y únicamente pueden evaluar preguntas que les hayan asignado. Los cambios de estado se realizan mediante las transiciones del patrón State; no se permite modificarlos desde la edición general. El servicio de notificaciones también comprueba que la bandeja consultada pertenezca a la identidad del token. No se debe exponer una instalación local sin TLS ni endurecer la configuración de Keycloak.

## Configuración de Keycloak

Los cuatro servicios validan la firma y el emisor de los access tokens; la aplicación de escritorio obtiene un token de Keycloak y lo envía como `Authorization: Bearer <access_token>`. No se emiten tokens locales ni tokens de prueba.

1. Compose crea el realm `banco-preguntas`, los roles `ADMINISTRADOR`, `AUTOR_PREGUNTAS` y `REVISOR`, el cliente público `banco-preguntas-desktop` y un mapper que incluye `user_id` como claim numérico en el access token. Si configuras Keycloak manualmente, crea esos mismos roles y cliente; habilita Direct Access Grants para esta demo y configura el mapper del atributo de usuario `user_id` con tipo JSON `long`.
2. Crea usuarios en Keycloak, asigna un rol de aplicación y un atributo `user_id` entero, único y positivo. La aplicación requiere ese claim para relacionar autores, preguntas y notificaciones. Conserva los IDs ya usados por las bases existentes si necesitas mantener sus relaciones.
3. Configura estas variables antes de iniciar los servicios y la interfaz:

| Variable | Valor predeterminado | Uso |
|---|---|---|
| `KEYCLOAK_ISSUER_URI` | `http://localhost:8080/realms/banco-preguntas` | Validar `iss` en los servicios |
| `KEYCLOAK_JWK_SET_URI` | `http://localhost:8080/realms/banco-preguntas/protocol/openid-connect/certs` | Obtener las claves públicas para verificar firmas |
| `KEYCLOAK_TOKEN_URL` | `http://localhost:8080/realms/banco-preguntas/protocol/openid-connect/token` | Login de la interfaz Swing |
| `KEYCLOAK_CLIENT_ID` | `banco-preguntas-desktop` | Cliente de escritorio |
| `KEYCLOAK_CLIENT_SECRET` | vacío | Solo para un cliente confidencial; no usarlo en un cliente Swing público |

En Windows PowerShell, por ejemplo:

```powershell
$env:KEYCLOAK_ISSUER_URI = "http://localhost:8080/realms/banco-preguntas"
$env:KEYCLOAK_JWK_SET_URI = "http://localhost:8080/realms/banco-preguntas/protocol/openid-connect/certs"
$env:KEYCLOAK_TOKEN_URL = "http://localhost:8080/realms/banco-preguntas/protocol/openid-connect/token"
$env:KEYCLOAK_CLIENT_ID = "banco-preguntas-desktop"
```

La gestión de usuarios y roles se realiza directamente en Keycloak (consola o API de administración/Postman), no en la aplicación distribuida. Para probar endpoints desde Postman, solicita un access token al token endpoint de Keycloak y usa la pestaña **Bearer Token**. `/swagger-ui/index.html` documenta el esquema Bearer JWT. Cerrar sesión en Swing elimina el token de la memoria del cliente; no revoca el token antes de su expiración.

Para la demostración: crea una pregunta en Preguntas; envíala a revisión con `PATCH /api/questions/{id}/enviar-revision`; asígnale de 1 a 3 revisores desde Revisión con `POST /api/reviews/assign`; consulta `GET /api/reviews/assigned/{revisorEmail}` y evalúa con `POST /api/reviews/evaluate`. El autor puede consultar `GET /api/reviews/questions/{questionId}/history` o usar **Historial de revisiones** en la interfaz para ver las decisiones, fechas y observaciones. Cada evaluación queda en un historial acumulativo independiente de la asignación, por lo que las evaluaciones posteriores no eliminan las observaciones anteriores. En bases existentes, al iniciar el servicio se migra una vez al historial la última evaluación que estaba guardada en cada asignación. La bandeja obtiene los avisos con `GET /api/notifications/inbox?recipient=<correo-del-revisor>` para revisores o `GET /api/notifications/inbox?recipient=USER_ID:<id>` para autores; `PATCH /api/notifications/{id}/read` con `{"recipient":"..."}` marca un aviso como leído. Las notificaciones simuladas también se imprimen en la terminal del servicio Notificaciones. Las preguntas de ejemplo están en `questions.db`; usa una que esté en estado `PENDIENTE_REVISION` para probar la asignación.

## Estructura de paquetes

```text
com.taller2
├── Main.java
├── microservices
│   ├── identity
│   ├── questions
│   ├── review
│   ├── notification
│   └── runtime
├── presentacion
│   ├── controller
│   │   ├── QuestionController.java
│   │   └── UsuarioController.java
│   └── swing
├── negocio
│   ├── model
│   ├── service
│   └── validation
│       ├── PasswordPolicy.java
│       ├── PasswordValidator.java
│       ├── QuestionPolicy.java
│       └── QuestionValidator.java
├── persistencia
│   ├── database
│   ├── repository
│   └── remote
└── seguridad
```

### 1. Capa de presentación
`presentacion.swing` contiene las vistas implementadas con Swing. `presentacion.controller` contiene controladores que coordinan acciones de interfaz con los servicios. El flujo de preguntas pasa por `QuestionController`; el de usuarios usa `UsuarioController`.

### 2. Capa de negocio
`negocio.model` representa usuarios, preguntas y sus estados. `negocio.service` implementa casos de uso y reglas del negocio. `negocio.validation` contiene políticas de validación inyectadas en los servicios. Las preguntas nuevas quedan asociadas al ID del usuario autenticado; las preguntas preexistentes se conservan con autor desconocido. Los autores ven y editan solo las propias, y pueden dejarlas en borrador o enviarlas a revisión; administradores y revisores gestionan los estados de revisión.

### 3. Capa de persistencia
`persistencia.repository` define los contratos y las implementaciones SQLite. `persistencia.database` configura conexiones e inicializa las tablas.

`persistencia.remote` contiene los adaptadores HTTP que implementan los contratos de repositorio del frontend y delegan las operaciones en Identidad, Preguntas y Revisión. En el modo de escritorio, `Main` ensambla esos adaptadores y abre la vista de login; no inicializa las bases SQLite locales de la aplicación monolítica. Cada microservicio conserva su propia persistencia.

`persistencia.repository` y `persistencia.database` mantienen las implementaciones SQLite de la primera iteración, utilizadas por las pruebas y el modo monolítico. `seguridad` contiene abstracciones e implementaciones para el hashing de contraseñas.

## Patrón MVC
La aplicación usa el micro-patrón MVC de forma parcial:

- Modelo: entidades del dominio (`com.taller2.negocio.model`)
- Vista: ventanas Swing (`com.taller2.presentacion.swing`)
- Controlador: `QuestionController` y `UsuarioController` en `com.taller2.presentacion.controller`

La gestión local de usuarios pertenece al modo monolítico heredado; en el modo distribuido el inicio de sesión usa Keycloak y la aplicación Swing no ofrece registro ni administración de cuentas. Las reglas y validaciones de negocio permanecen en los servicios/políticas, no en las vistas.

## Principios SOLID

### SRP (Single Responsibility Principle)
La estructura separa las responsabilidades principales por clase:
- `UsuarioService`: gestión de usuarios.
- `QuestionService`: gestión de preguntas.
- `UsuarioRepositorySQLite`: acceso a usuarios en SQLite.
- `LoginView`: render de la vista de login.

### OCP (Open/Closed Principle)
La lógica está abstraída con interfaces como:
- `UsuarioRepository` y `QuestionRepository`, implementados por SQLite en el modo local y por adaptadores HTTP en el escritorio conectado a microservicios
- `PasswordPolicy`
- `PasswordHasher`
- `QuestionPolicy`

Esto permite cambiar implementaciones sin tocar la lógica central del servicio.

### LSP (Liskov Substitution Principle)
Las implementaciones deben respetar los contratos de sus interfaces. La existencia de interfaces por sí sola no garantiza este principio; sus comportamientos deben verificarse con pruebas.

### ISP (Interface Segregation Principle)
Se usan interfaces pequeñas y específicas para repositorios y políticas de validación.

### DIP (Dependency Inversion Principle)
Los servicios reciben abstracciones como `UsuarioRepository`, `PasswordPolicy` y `PasswordHasher`. Conviene que las vistas tampoco creen repositorios concretos; `Main` es el lugar apropiado para ensamblar esas dependencias.

## Patrones de diseño GoF usados

La parte de microservicios incluye al menos seis patrones GoF de las tres categorías solicitadas:

| Categoría | Patrón | Uso |
|---|---|---|
| Creacional | Builder (`QuestionBuilder`) | Construye preguntas con sus campos DCE. |
| Creacional | Factory Method (`NotificationFactory`) | Las fábricas concretas crean mensajes para asignaciones y evaluaciones. |
| Estructural | Facade (`StructuralValidationFacade`) | Expone la validación estructural DCE como una operación para el controlador de preguntas. |
| Estructural | Adapter (`EmailSenderAdapter` / `LogEmailSenderAdapter`) | Adapta la salida de notificaciones a la simulación por consola, sin depender de un proveedor de correo. |
| Comportamiento | State (`QuestionState`) | Encapsula transiciones y reglas del ciclo de vida de las preguntas. |
| Comportamiento | Observer (`DomainEventBus`) | En el modo combinado, los suscriptores reciben eventos de dominio; en modo distribuido se publican por HTTP. |

### Strategy
- `PasswordHasher` y `QuestionPolicy` permiten variar hashing y validación sin cambiar los servicios.

### Observer
- `QuestionService` usa `PropertyChangeSupport` para actualizar estadísticas cuando cambian las preguntas.

### Centralización de conexiones
- `DatabaseConnection` centraliza la creación de conexiones SQLite; no mantiene una única conexión compartida.

## Ventajas de esta estructura
- Código más mantenible.
- Menor acoplamiento entre UI y negocio.
- Posible extensión de nuevas funcionalidades.
- Mejor testabilidad por capas.

Todos los paquetes Java usan el espacio de nombres `com.taller2`. La interfaz Swing se ejecuta como un proceso de escritorio separado y accede a los servicios por HTTP; la demo REST muestra los contextos de servicio en procesos separados y mantiene bases SQLite separadas para preguntas, revisiones, identidad y notificaciones.
