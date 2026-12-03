# Notes app

A tiny Java 21 HTTP service: the thing we deploy with Terraform throughout the course.
No frameworks, no Maven: the Docker build compiles it with `javac`.

## Endpoints

| Method | Path      | What it does                                                         |
|--------|-----------|----------------------------------------------------------------------|
| GET    | `/`       | Info about this instance: version, environment, greeting, hostname, storage |
| GET    | `/health` | `200 {"status":"UP"}`, or `503` when the database is unreachable     |
| GET    | `/notes`  | All notes as JSON                                                    |
| POST   | `/notes`  | Request body (plain text) becomes a new note                         |

```bash
curl localhost:8080/
curl -X POST localhost:8080/notes -d 'learn terraform'
curl localhost:8080/notes
```

## Configuration (environment variables)

This is the app's contract with your Terraform code.

| Variable      | Default                              | Notes                                             |
|---------------|--------------------------------------|---------------------------------------------------|
| `PORT`        | `8080`                               | Port the app listens on **inside** the container  |
| `APP_VERSION` | `dev`                                | Also settable as Docker build arg `APP_VERSION`   |
| `APP_ENV`     | `local`                              | Free text, e.g. `dev`, `staging`, `prod`          |
| `GREETING`    | `Hello from the Terraform course!`   | Shown on `/`                                      |
| `DB_HOST`     | *(empty)*                            | **Empty = in-memory storage.** Set it to use PostgreSQL |
| `DB_PORT`     | `5432`                               |                                                   |
| `DB_NAME`     | `notes`                              |                                                   |
| `DB_USER`     | `notes`                              |                                                   |
| `DB_PASSWORD` | *(empty)*                            |                                                   |

With a database configured, the app retries the connection for ~60 seconds on startup
(the DB container may still be booting) and creates its table itself.

## Building by hand (optional — Terraform will do this for you from Lesson 2)

```bash
docker build -t notes-app:dev ./app
docker run --rm -p 8080:8080 notes-app:dev
```
