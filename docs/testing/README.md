# Testing checklist

Run these commands from the repository root.

- **Backend tests** — With Java 21 and Maven installed, run `mvn -f backend-java/pom.xml test`. The Spring Boot tests use the `test` profile and an in-memory H2 database.
- **Web build** — Run `docker compose build frontend` to build the React production bundle and its Nginx image.
- **Manual checks** — Start the local stack following the [setup guide](../../HUONG_DAN_CHAY.md). Check [Backend health](http://localhost:5001/health). Open the [Web app](http://localhost:3000), enter each role's email from the [README](../../README.md) and its current password, and confirm the displayed role. Sign out between accounts.
- **API coverage** — On a disposable test database, verify registration, login, `/api/auth/me`, customer access to their own trays, progress, harvests and sensor readings, and rejection of an expired token.
