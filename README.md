# EnSer

Backend Java 21 / Spring Boot y frontend React. En local Spring Boot sirve la web y la API en el mismo puerto. PUT y JSON-Patch de reseñas comparten autorización, validación y persistencia.

## Configuración local

Con Docker, Java 21 y Node.js con npm disponibles, ejecuta `./gradlew bootRun` o `./arrancar.sh` desde la raíz y abre **http://localhost:18080**. Gradle instala las dependencias de React y compila el frontend cuando hace falta. Spring Boot arranca PostgreSQL y Redis con Docker Compose y sirve la web en la interfaz local.

PostgreSQL escucha en `localhost:15432/library` y Redis en `localhost:6379`; no hacen falta variables de entorno ni claves externas. `application.properties` incluye credenciales de desarrollo y utiliza `classpath:keys.p12` para JWT; el almacén se incluye también en el JAR.

Las variables `ENSER_DB_URL`, `ENSER_DB_USER`, `ENSER_DB_PASSWORD`, `ENSER_KEYSTORE_LOCATION`, `ENSER_KEYSTORE_PASSWORD`, `ENSER_KEY_PASSWORD` y `ENSER_KEY_ALIAS` son opcionales y sobrescriben los valores locales. Para Redis se admiten `ENSER_REDIS_HOST`, `ENSER_REDIS_PORT` y `ENSER_REDIS_PASSWORD`. Docker Compose comparte los valores locales de PostgreSQL y admite las mismas sobrescrituras de usuario y contraseña.

Los valores incluidos y `keys.p12` son de desarrollo; para un despliegue utiliza las sobrescrituras y un almacén externo (`ENSER_KEYSTORE_LOCATION=file:...`).

Al arrancar en local, Hibernate crea las tablas que faltan y después Spring ejecuta las semillas aditivas de `src/main/resources/sql`. Los conflictos se ignoran: los arranques posteriores conservan los datos existentes y no duplican las semillas. No se crean cuentas ni contraseñas predeterminadas; registra usuarios mediante la API. Para despliegues con esquema gestionado externamente puedes sobrescribir `SPRING_JPA_HIBERNATE_DDL_AUTO` y `SPRING_SQL_INIT_MODE`.

En despliegues, configura HTTPS para la cookie `__Secure-RefreshToken`. El arranque local por HTTP usa una cookie de renovación separada, también HttpOnly y SameSite=Strict. Logout revoca los tokens del usuario mediante Redis. La pérdida de su estado invalida las sesiones; el siguiente login crea una generación nueva. Las sesiones anteriores a esta actualización requieren volver a iniciar sesión.

## Verificación

- `./gradlew test`: suite Java sin arrancar la aplicación ni cargar semillas.
- `DatabaseInitializationTest` se activa con `ENSER_INIT_TEST_DB_URL=jdbc:postgresql://localhost:55439/enser_init_test`: requiere una base PostgreSQL desechable con usuario `init_test`, contraseña `init_test_only`, y Redis en `localhost:56379`. Crea un esquema vacío por ejecución, arranca la aplicación dos veces y comprueba permisos, semillas y conservación de los datos. No utiliza la base local `library` ni borra esquemas anteriores.
- `cd frontend` y `npm test`, `npm run build`, `npm run lint`.
- Las pruebas PostgreSQL requieren una base local desechable `enser_cursor_test` y `ENSER_TEST_DB_URL`. Nunca apuntarlas a una base de negocio.

## Inicio de sesión con Google

Enser usa OpenID Connect para comprobar la identidad de Google. Spring intercambia el código de autorización en el backend y valida el ID token. El identificador estable `sub` identifica la cuenta de Enser. Tras el acceso, Enser emite su propia cookie de renovación y React recupera la sesión habitual. En el primer acceso, un alta pendiente en Redis permite elegir el nombre de usuario durante diez minutos.

1. En Google Cloud, configura la pantalla de consentimiento y crea un cliente OAuth de tipo **Aplicación web**. Si la aplicación está en modo de prueba, añade las cuentas que la probarán.
2. Registra la URI exacta `http://localhost:18080/auth/oauth2/callback/google` en Google Cloud para desarrollo local. En un despliegue público utiliza HTTPS y la ruta de retorno que exponga tu proxy.
3. Ejecuta `./configurar-google.sh` para crear el archivo local de credenciales. Si ya tenías un `.env`, actualiza `ENSER_GOOGLE_REDIRECT_URI` con la URI del paso anterior. El archivo está ignorado por Git y `./gradlew bootRun` lo carga desde la raíz. En un despliegue configura las variables en el entorno del backend. Google está deshabilitado por defecto.
4. Ejecuta `./gradlew bootRun`, abre `http://localhost:18080` y pulsa **Continuar con Google**.
5. Si PostgreSQL se gestiona externamente, aplica este cambio antes de desplegar. En desarrollo Hibernate lo aplica al arrancar.

```sql
ALTER TABLE users ADD COLUMN IF NOT EXISTS google_subject varchar(255);
CREATE UNIQUE INDEX IF NOT EXISTS users_google_subject_unique ON users (google_subject);
```

[Documentación de OpenID Connect de Google](https://developers.google.com/identity/openid-connect/openid-connect)
