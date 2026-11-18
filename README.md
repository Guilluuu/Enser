# EnSer

Backend Java 21 / Spring Boot y frontend React. El frontend conserva `/api` y lo redirige al backend en desarrollo. PUT y JSON-Patch de reseñas comparten autorización, validación y persistencia.

## Configuración local

Con Docker disponible, ejecuta `docker compose up -d` y `./gradlew bootRun`. PostgreSQL escucha en `localhost:15432/library` y Redis en `localhost:6379`; no hacen falta variables de entorno ni claves externas. `application.properties` incluye credenciales de desarrollo y utiliza `classpath:keys.p12` para JWT; el almacén se incluye también en el JAR.

Las variables `ENSER_DB_URL`, `ENSER_DB_USER`, `ENSER_DB_PASSWORD`, `ENSER_KEYSTORE_LOCATION`, `ENSER_KEYSTORE_PASSWORD`, `ENSER_KEY_PASSWORD` y `ENSER_KEY_ALIAS` son opcionales y sobrescriben los valores locales. Para Redis se admiten `ENSER_REDIS_HOST`, `ENSER_REDIS_PORT` y `ENSER_REDIS_PASSWORD`. Docker Compose comparte los valores locales de PostgreSQL y admite las mismas sobrescrituras de usuario y contraseña.

Los valores incluidos y `keys.p12` son de desarrollo; para un despliegue utiliza las sobrescrituras y un almacén externo (`ENSER_KEYSTORE_LOCATION=file:...`).

Al arrancar en local, Hibernate crea las tablas que faltan y después Spring ejecuta las semillas aditivas de `src/main/resources/sql`. Los conflictos se ignoran: los arranques posteriores conservan los datos existentes y no duplican las semillas. No se crean cuentas ni contraseñas predeterminadas; registra usuarios mediante la API. Para despliegues con esquema gestionado externamente puedes sobrescribir `SPRING_JPA_HIBERNATE_DDL_AUTO` y `SPRING_SQL_INIT_MODE`.

La cookie `__Secure-RefreshToken` requiere HTTPS, es HttpOnly, SameSite=Strict y usa `/` para funcionar con el proxy `/api`. Configura HTTPS en el acceso público; no desactives `auth.cookie.secure` para un despliegue. Logout revoca los tokens del usuario mediante Redis. La pérdida de su estado invalida las sesiones; el siguiente login crea una generación nueva. Las sesiones anteriores a esta actualización requieren volver a iniciar sesión.

## Verificación

- `./gradlew test`: suite Java sin arrancar la aplicación ni cargar semillas.
- `DatabaseInitializationTest` se activa con `ENSER_INIT_TEST_DB_URL=jdbc:postgresql://localhost:55439/enser_init_test`: requiere una base PostgreSQL desechable con usuario `init_test`, contraseña `init_test_only`, y Redis en `localhost:56379`. Crea un esquema vacío por ejecución, arranca la aplicación dos veces y comprueba permisos, semillas y conservación de los datos. No utiliza la base local `library` ni borra esquemas anteriores.
- `cd frontend` y `npm test`, `npm run build`, `npm run lint`.
- Las pruebas PostgreSQL requieren una base local desechable `enser_cursor_test` y `ENSER_TEST_DB_URL`. Nunca apuntarlas a una base de negocio.
